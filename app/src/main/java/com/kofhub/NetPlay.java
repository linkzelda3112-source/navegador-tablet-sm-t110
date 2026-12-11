package com.kofhub;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.zip.CRC32;

/**
 * Juego en linea por turnos sincronizados ("lockstep"): los dos aparatos emulan lo mismo y solo
 * viajan los botones. Cada entrada se aplica unos cuadros despues para absorber la latencia.
 */
final class NetPlay {
    static final int PORT = 7845;
    private static final int MAGIC = 0x4B4F4648, VERSION = 6;
    private static final int INPUT = 1, CHECK = 2, STATE = 3, SCORE = 4, PING = 5, PONG = 6;
    private static final int CHECK_EVERY = 600;           // unos 10 segundos
    private static final int MAX_STATE = 32 << 20;

    interface Machine {
        byte[] save();
        boolean load(byte[] state);
    }

    private final Socket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    private final boolean host;
    final int delay;
    private final BlockingQueue<Integer> remote = new LinkedBlockingQueue<>();
    private final BlockingQueue<Long> checks = new LinkedBlockingQueue<>();
    private final BlockingQueue<byte[]> states = new LinkedBlockingQueue<>();
    private final BlockingQueue<Integer> local = new LinkedBlockingQueue<>();
    private volatile String broken;
    final String rival;                     // nombre del otro jugador
    volatile Match.Wire scores;             // quien recibe las anotaciones
    private int frame;
    volatile int resyncs;
    volatile int ping = -1;                 // ida y vuelta en ms, -1 = sin medir
    private long pending = -1;              // huella propia por comparar
    private int compareAt;

    /** Saluda, comprueba que sea el mismo juego y fija el retraso segun la latencia. */
    NetPlay(Socket socket, boolean host, String game, String name) throws IOException {
        this.socket = socket;
        this.host = host;
        socket.setTcpNoDelay(true);
        socket.setSoTimeout(20000);
        in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
        out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));

        out.writeInt(MAGIC);
        out.writeInt(VERSION);
        out.writeUTF(game);
        out.writeUTF(name);
        out.flush();
        if (in.readInt() != MAGIC) throw new IOException("El otro lado no es KOF Hub.");
        if (in.readInt() != VERSION) throw new IOException("Actualicen los dos a la misma versión.");
        String other = in.readUTF();
        String theirName = in.readUTF().replaceAll("[\\p{Cntrl}]", " ").trim();
        if (theirName.length() > 16) theirName = theirName.substring(0, 16);
        rival = theirName.isEmpty() ? "Rival" : theirName;
        if (!other.equals(game)) throw new IOException("El otro jugador eligió otro juego: " + other);

        if (host) {
            long worst = 0;
            for (int i = 0; i < 5; i++) {
                long t = System.nanoTime();
                out.writeByte(i);
                out.flush();
                in.readByte();
                worst = Math.max(worst, System.nanoTime() - t);
            }
            // Por internet (relevo local) la latencia varia mucho: se deja mas colchon
            boolean relayed = socket.getInetAddress().isLoopbackAddress();
            delay = delayFor(worst / 1_000_000) + (relayed ? 3 : 0);
            out.writeInt(delay);
            out.flush();
        } else {
            for (int i = 0; i < 5; i++) {
                out.writeByte(in.readByte());
                out.flush();
            }
            delay = Math.max(1, Math.min(18, in.readInt()));
        }
    }

    static int delayFor(long roundTripMs) {
        return (int) Math.max(2, Math.min(15, Math.ceil(roundTripMs / 2.0 / 16.9) + 1));
    }

    /**
     * Deja a los dos con el mismo estado inicial. Si ya coinciden (mismos archivos) no se manda
     * nada pesado; si no, el anfitrion envia el suyo. Despues empieza la lectura.
     */
    void sync(Machine m, BooleanSupplier alive, Consumer<String> progress) throws IOException {
        // El invitado puede tardar en cargar los archivos del juego
        socket.setSoTimeout(90000);
        byte[] state = m.save();
        if (state == null) throw new IOException("El emulador no pudo crear el estado.");
        if (host) {
            progress.accept("Esperando a que tu amigo cargue el juego…");
            out.writeLong(crc(state));
            out.flush();
            if (in.readByte() == 0) {
                progress.accept("Enviando la partida a tu amigo…");
                sendState(state);
                if (in.readByte() != 1)
                    throw new IOException("El invitado no pudo cargar el estado. Revisen los archivos.");
            }
        } else {
            progress.accept("Esperando al anfitrión…");
            boolean same = in.readLong() == crc(state);
            out.writeByte(same ? 1 : 0);
            out.flush();
            if (!same) {
                if (in.readByte() != STATE) throw new IOException("Respuesta inesperada.");
                boolean ok = m.load(readState(percent -> progress.accept("Recibiendo la partida… " + percent + "%")));
                out.writeByte(ok ? 1 : 0);
                out.flush();
                if (!ok) throw new IOException("Tus archivos no coinciden con los del anfitrión.");
            }
        }
        socket.setSoTimeout(0);
        for (int i = 0; i < delay; i++) {
            local.add(0);
            remote.add(0);
        }
        Thread reader = new Thread(this::read, "red");
        reader.setDaemon(true);
        reader.start();
    }

    /**
     * Avanza un cuadro: envia tus botones y deja en players los de ambos jugadores.
     * Devuelve false si se cancelo la espera.
     */
    boolean step(int mine, int[] players, Machine m, BooleanSupplier alive, Consumer<Boolean> waiting)
            throws IOException {
        local.add(mine);
        synchronized (out) {
            out.writeByte(INPUT);
            out.writeInt(mine);
            out.flush();
        }

        if (frame % 120 == 30) stamp(PING, System.nanoTime());

        if (frame > 0 && frame % CHECK_EVERY == 0) {
            pending = crc(m.save());
            compareAt = frame + delay + 1;
            synchronized (out) {
                out.writeByte(CHECK);
                out.writeLong(pending);
                out.flush();
            }
        }

        Integer theirs = take(remote, alive, waiting);
        if (theirs == null) return false;
        // La huella del otro viaja antes que esta entrada, asi que ya llego: no hay pausa
        if (pending >= 0 && frame == compareAt && !verify(m, alive, waiting)) return false;
        int own = local.remove();
        players[0] = host ? own : theirs;
        players[1] = host ? theirs : own;
        frame++;
        return true;
    }

    private void stamp(int type, long time) throws IOException {
        synchronized (out) {
            out.writeByte(type);
            out.writeLong(time);
            out.flush();
        }
    }

    private static long crc(byte[] state) {
        CRC32 crc = new CRC32();
        if (state != null) crc.update(state);
        return crc.getValue();
    }

    /** Si las huellas difieren, el anfitrion manda su estado de este mismo cuadro. */
    private boolean verify(Machine m, BooleanSupplier alive, Consumer<Boolean> waiting) throws IOException {
        Long theirs = take(checks, alive, waiting);
        if (theirs == null) return false;
        boolean same = theirs == pending;
        pending = -1;
        if (same) return true;
        resyncs++;
        if (host) {
            byte[] state = m.save();
            if (state != null) sendState(state);
        } else {
            byte[] fresh = take(states, alive, waiting);
            if (fresh == null) return false;
            if (!m.load(fresh)) throw new IOException("No se pudo resincronizar.");
        }
        return true;
    }

    private <T> T take(BlockingQueue<T> queue, BooleanSupplier alive, Consumer<Boolean> waiting)
            throws IOException {
        boolean shown = false;
        long since = System.nanoTime();
        try {
            while (alive.getAsBoolean()) {
                T value = queue.poll(50, TimeUnit.MILLISECONDS);
                if (value != null) {
                    if (shown) waiting.accept(false);
                    return value;
                }
                if (broken != null) throw new IOException(broken);
                if (!shown && System.nanoTime() - since > 2_000_000_000L) {
                    shown = true;
                    waiting.accept(true);
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return null;
    }

    private void sendState(byte[] state) throws IOException {
        synchronized (out) {
            out.writeByte(STATE);
            out.writeInt(state.length);
            out.write(state);
            out.flush();
        }
    }

    /** Envia una anotacion del marcador (nunca desde el hilo de la interfaz). */
    void sendScore(int kind, boolean senderWon) {
        try {
            synchronized (out) {
                out.writeByte(SCORE);
                out.writeByte(kind);
                out.writeBoolean(senderWon);
                out.flush();
            }
        } catch (IOException ignored) { }
    }

    private byte[] readState(IntConsumer percent) throws IOException {
        int size = in.readInt();
        if (size <= 0 || size > MAX_STATE) throw new IOException("Estado inválido.");
        byte[] state = new byte[size];
        for (int got = 0, shown = -1; got < size; ) {
            int n = Math.min(16 * 1024, size - got);
            in.readFully(state, got, n);
            got += n;
            int now = (int) (got * 100L / size);
            if (percent != null && now != shown) percent.accept(shown = now);
        }
        return state;
    }

    private void read() {
        try {
            while (true) {
                int type = in.readByte();
                if (type == INPUT) remote.add(in.readInt() & 0xFFFF);
                else if (type == CHECK) checks.add(in.readLong());
                else if (type == STATE) states.add(readState(null));
                else if (type == PING) stamp(PONG, in.readLong());
                else if (type == PONG) ping = (int) ((System.nanoTime() - in.readLong()) / 1_000_000);
                else if (type == SCORE) {
                    int kind = in.readByte();
                    boolean won = in.readBoolean();
                    Match.Wire listener = scores;
                    if (listener != null) listener.send(kind, won);
                }
                else throw new IOException("Mensaje desconocido");
            }
        } catch (IOException e) {
            broken = "conexión cerrada";
        }
    }

    void close() {
        try { socket.close(); } catch (IOException ignored) { }
    }
}
