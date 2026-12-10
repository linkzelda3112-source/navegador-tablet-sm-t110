package com.kofhub;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Salas por internet a traves de un servidor MQTT publico. Hacia el resto de la app se comporta
 * como un Socket: lo que se escribe en el sale cifrado con la contraseña de la sala.
 */
final class Relay {
    /** Servidores publicos de pruebas, en orden de preferencia. */
    static String[] SERVERS = {
        "tls://broker.emqx.io:8883",
        "tls://broker.hivemq.com:8883",
        "tls://test.mosquitto.org:8886",
    };
    private static final String ROOT = "kofhub/v1/";
    private static final int CHUNK = 16 * 1024;
    private static final byte[] BYE = {0};

    static final class Room {
        final String server, id, game, name;
        volatile long seen;
        Room(String server, String id, String game, String name) {
            this.server = server; this.id = id; this.game = game; this.name = name;
        }
    }

    private static String randomId() {
        byte[] b = new byte[8];
        new SecureRandom().nextBytes(b);
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format("%02x", x & 255));
        return s.toString();
    }

    /** PBKDF2-HMAC-SHA256 de un bloque (Android 7 no lo trae). */
    private static SecretKeySpec key(String password, String salt) throws IOException {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(password.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update(salt.getBytes(StandardCharsets.UTF_8));
            byte[] u = mac.doFinal(new byte[] {0, 0, 0, 1});
            byte[] t = u.clone();
            for (int i = 1; i < 20000; i++) {
                u = mac.doFinal(u);
                for (int j = 0; j < t.length; j++) t[j] ^= u[j];
            }
            return new SecretKeySpec(t, "AES");
        } catch (GeneralSecurityException e) {
            throw new IOException(e);
        }
    }

    private static byte[] crypt(int mode, SecretKeySpec key, int direction, long seq, byte[] data, int off, int len)
            throws GeneralSecurityException {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        byte[] nonce = ByteBuffer.allocate(12).putInt(direction).putLong(seq).array();
        c.init(mode, key, new GCMParameterSpec(128, nonce));
        return c.doFinal(data, off, len);
    }

    // ---------- Anfitrion ----------

    /**
     * Publica la sala hasta que alguien con la contraseña entre. Devuelve null si se cancela.
     */
    static Socket host(String name, String game, String password, BooleanSupplier alive) throws IOException {
        String id = randomId();
        String room = ROOT + "room/" + id;
        BlockingQueue<Object[]> inbox = new LinkedBlockingQueue<>();
        Tunnel tunnel = new Tunnel();
        Mqtt mqtt = null;
        IOException last = null;
        for (String server : SERVERS) {
            try {
                mqtt = new Mqtt(server, "kof" + id, room + "/bye", BYE, new Mqtt.Listener() {
                    @Override public void message(String topic, byte[] payload) {
                        if (!tunnel.deliver(topic, payload)) inbox.add(new Object[] {topic, payload});
                    }
                    @Override public void closed() { tunnel.fail(); }
                });
                break;
            } catch (IOException e) {
                last = e;
            }
        }
        if (mqtt == null) throw new IOException("No hay servidor de salas disponible", last);

        boolean linked = false;
        try {
            mqtt.subscribe(room + "/knock");
            byte[] ad = (game + "\n" + name.replace('\n', ' ')).getBytes(StandardCharsets.UTF_8);
            long next = 0;
            while (alive.getAsBoolean()) {
                if (tunnel.dead) throw new IOException("Se perdió el servidor de salas");
                if (System.currentTimeMillis() >= next) {
                    mqtt.publish(ROOT + "list/" + id, ad);
                    next = System.currentTimeMillis() + 2000;
                }
                Object[] msg = inbox.poll(200, TimeUnit.MILLISECONDS);
                if (msg == null) continue;
                byte[] knock = (byte[]) msg[1];
                if (knock.length < 17) continue;
                String session = new String(knock, 0, 16, StandardCharsets.US_ASCII);
                if (!session.matches("[0-9a-f]{16}")) continue;
                SecretKeySpec key = key(password, id + session);
                String base = room + "/" + session;
                try {
                    crypt(Cipher.DECRYPT_MODE, key, 0, 0, knock, 16, knock.length - 16);
                } catch (GeneralSecurityException wrong) {
                    mqtt.publish(base + "/h2g", BYE);         // contraseña equivocada
                    continue;
                }
                mqtt.subscribe(base + "/g2h");
                mqtt.subscribe(base + "/bye");
                Socket s = tunnel.open(mqtt, key, base + "/g2h", base + "/bye", base + "/h2g", 1, 2);
                Thread.sleep(150);                            // que la suscripcion este activa
                mqtt.publish(base + "/h2g", crypt(Cipher.ENCRYPT_MODE, key, 3, 0, BYE, 0, 1));
                tunnel.start();
                linked = true;
                return s;
            }
            return null;
        } catch (InterruptedException | GeneralSecurityException e) {
            throw new IOException(e);
        } finally {
            if (!linked) mqtt.close();
        }
    }

    // ---------- Invitado ----------

    static Socket join(String server, String roomId, String password, BooleanSupplier alive) throws IOException {
        String session = randomId();
        String base = ROOT + "room/" + roomId + "/" + session;
        String hostBye = ROOT + "room/" + roomId + "/bye";
        SecretKeySpec key = key(password, roomId + session);
        BlockingQueue<byte[]> answer = new LinkedBlockingQueue<>();
        Tunnel tunnel = new Tunnel();
        Mqtt mqtt = new Mqtt(server, "kof" + session, base + "/bye", BYE, new Mqtt.Listener() {
            @Override public void message(String topic, byte[] payload) {
                if (!tunnel.deliver(topic, payload)) answer.add(payload);
            }
            @Override public void closed() { tunnel.fail(); }
        });
        boolean linked = false;
        try {
            mqtt.subscribe(base + "/h2g");
            mqtt.subscribe(hostBye);
            Thread.sleep(300);
            ByteArrayOutputStream knock = new ByteArrayOutputStream();
            knock.write(session.getBytes(StandardCharsets.US_ASCII));
            knock.write(crypt(Cipher.ENCRYPT_MODE, key, 0, 0, BYE, 0, 1));
            mqtt.publish(ROOT + "room/" + roomId + "/knock", knock.toByteArray());

            long until = System.currentTimeMillis() + 12000;
            byte[] reply = null;
            while (reply == null && alive.getAsBoolean() && System.currentTimeMillis() < until)
                reply = answer.poll(200, TimeUnit.MILLISECONDS);
            if (reply == null) throw new IOException("La sala no contesta");
            try {
                crypt(Cipher.DECRYPT_MODE, key, 3, 0, reply, 0, reply.length);
            } catch (GeneralSecurityException e) {
                throw new IOException("Contraseña equivocada");
            }
            Socket s = tunnel.open(mqtt, key, base + "/h2g", hostBye, base + "/g2h", 2, 1);
            tunnel.start();
            linked = true;
            return s;
        } catch (InterruptedException | GeneralSecurityException e) {
            throw new IOException(e);
        } finally {
            if (!linked) mqtt.close();
        }
    }

    // ---------- Tunel: Socket local <-> temas MQTT ----------

    private static final class Tunnel {
        volatile boolean dead;
        private Mqtt mqtt;
        private SecretKeySpec key;
        private String inTopic, byeTopic, outTopic;
        private int outDir, inDir;
        private Socket inner;
        private final BlockingQueue<byte[]> incoming = new LinkedBlockingQueue<>();
        private static final byte[] END = new byte[0];

        /** Crea el par de sockets locales y recuerda los temas de entrada, despedida y salida. */
        Socket open(Mqtt m, SecretKeySpec k, String in, String bye, String out, int outD, int inD)
                throws IOException {
            mqtt = m;
            key = k;
            inTopic = in;
            byeTopic = bye;
            outTopic = out;
            outDir = outD;
            inDir = inD;
            try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
                Socket outer = new Socket(server.getInetAddress(), server.getLocalPort());
                inner = server.accept();
                inner.setTcpNoDelay(true);
                outer.setTcpNoDelay(true);
                return outer;
            }
        }

        /** Mensajes del otro jugador; false si el mensaje no es del tunel. */
        boolean deliver(String topic, byte[] payload) {
            if (inTopic == null) return false;
            if (topic.equals(byeTopic)) incoming.add(END);
            else if (topic.equals(inTopic) && payload.length > 16) incoming.add(payload);
            else return topic.endsWith("/knock");             // sala ocupada: se ignora
            return true;
        }

        void fail() {
            dead = true;
            incoming.add(END);
        }

        void start() {
            Thread down = new Thread(() -> {
                long expected = 0;
                Inflater inflater = new Inflater();
                byte[] plain = new byte[CHUNK];
                try {
                    OutputStream out = inner.getOutputStream();
                    while (true) {
                        byte[] msg = incoming.take();
                        if (msg == END) break;
                        // Si el servidor perdio un mensaje, la huella no cuadra y se corta
                        byte[] packed = crypt(Cipher.DECRYPT_MODE, key, inDir, expected++, msg, 0, msg.length);
                        inflater.reset();
                        inflater.setInput(packed);
                        int n = inflater.inflate(plain);
                        out.write(plain, 0, n);
                        out.flush();
                    }
                } catch (IOException | GeneralSecurityException | DataFormatException | InterruptedException ignored) {
                } finally {
                    inflater.end();
                    shutdown();
                }
            }, "relevo-baja");

            Thread up = new Thread(() -> {
                long seq = 0;
                byte[] buf = new byte[CHUNK];
                byte[] packed = new byte[CHUNK + 512];
                Deflater deflater = new Deflater(Deflater.BEST_SPEED);
                try {
                    InputStream in = inner.getInputStream();
                    for (int n; (n = in.read(buf)) > 0; ) {
                        deflater.reset();
                        deflater.setInput(buf, 0, n);
                        deflater.finish();
                        int size = deflater.deflate(packed);
                        mqtt.publish(outTopic, crypt(Cipher.ENCRYPT_MODE, key, outDir, seq++, packed, 0, size));
                    }
                } catch (IOException | GeneralSecurityException ignored) {
                } finally {
                    deflater.end();
                    shutdown();
                }
            }, "relevo-sube");

            down.setDaemon(true);
            up.setDaemon(true);
            down.start();
            up.start();
        }

        private synchronized void shutdown() {
            try { inner.close(); } catch (IOException ignored) { }
            mqtt.close();                                     // sin DISCONNECT: el servidor avisa al otro
            incoming.add(END);
        }
    }

    // ---------- Lista de salas ----------

    private final List<Mqtt> connections = new ArrayList<>();
    private volatile boolean closed;

    /** Escucha las salas abiertas en todos los servidores y entrega la lista cada segundo. */
    static Relay browse(Consumer<List<Room>> onRooms) {
        Relay relay = new Relay();
        Map<String, Room> rooms = new LinkedHashMap<>();
        for (String server : SERVERS) {
            Thread t = new Thread(() -> {
                try {
                    Mqtt m = new Mqtt(server, "kofl" + randomId(), null, null, new Mqtt.Listener() {
                        @Override public void message(String topic, byte[] payload) {
                            String id = topic.substring(topic.lastIndexOf('/') + 1);
                            String[] f = new String(payload, StandardCharsets.UTF_8).split("\n", 2);
                            if (f.length < 2 || !id.matches("[0-9a-f]{16}") || f[1].length() > 40) return;
                            synchronized (rooms) {
                                if (rooms.size() > 50 && !rooms.containsKey(id)) return;
                                Room r = new Room(server, id, f[0], f[1]);
                                r.seen = System.currentTimeMillis();
                                rooms.put(id, r);
                            }
                        }
                        @Override public void closed() { }
                    });
                    synchronized (relay.connections) {
                        if (relay.closed) { m.close(); return; }
                        relay.connections.add(m);
                    }
                    m.subscribe(ROOT + "list/+");
                } catch (IOException ignored) { }
            }, "salas-internet");
            t.setDaemon(true);
            t.start();
        }
        Thread tick = new Thread(() -> {
            try {
                while (!relay.closed) {
                    Thread.sleep(1000);
                    List<Room> now;
                    synchronized (rooms) {
                        long old = System.currentTimeMillis() - 7000;
                        rooms.values().removeIf(r -> r.seen < old);
                        now = new ArrayList<>(rooms.values());
                    }
                    boolean online;
                    synchronized (relay.connections) { online = !relay.connections.isEmpty(); }
                    if (!relay.closed) onRooms.accept(online ? now : null);
                }
            } catch (InterruptedException ignored) { }
        }, "salas-lista");
        tick.setDaemon(true);
        tick.start();
        return relay;
    }

    void close() {
        closed = true;
        synchronized (connections) {
            for (Mqtt m : connections) m.close();
        }
    }
}
