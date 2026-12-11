package com.kofhub;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Process;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.List;

/** Corre en su propio proceso (:game) para que el nucleo arranque siempre limpio. */
public class GameActivity extends Activity implements SurfaceHolder.Callback {
    private SurfaceView screen;
    private PadView pad;
    private Settings settings;
    private Thread thread;
    private volatile boolean running = true, resumed, surfaceReady;
    private volatile int dialogs;           // dialogos abiertos: el juego se pausa

    // Marcador en linea
    private TextView score;
    private volatile Match match;
    private volatile String rival;
    private String link = "";               // estado de la conexion, bajo el marcador
    private final java.util.concurrent.ExecutorService sender =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private volatile boolean smooth, scanlines;
    private volatile int screenMode;
    private volatile float volume = 1f;
    private volatile int saveSlot, loadSlot;
    private String game;

    // Juego en linea: null, "host" o "join"
    private String online;
    private TextView status;
    private volatile ServerSocket server;
    private volatile Socket socket;
    private volatile boolean connecting;

    private final List<Integer> gamepads = new ArrayList<>();
    private final int[] keys = new int[2], axes = new int[2];
    private volatile int pad1, pad2;
    private final java.util.concurrent.atomic.AtomicInteger tap1 = new java.util.concurrent.atomic.AtomicInteger(),
            tap2 = new java.util.concurrent.atomic.AtomicInteger();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        game = getIntent().getStringExtra("game");
        online = getIntent().getStringExtra("online");
        connecting = online != null;
        settings = new Settings(this);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        screen = new SurfaceView(this);
        screen.getHolder().addCallback(this);
        pad = new PadView(this, this::showMenu);
        applySettings();
        root.addView(screen);
        root.addView(pad);
        status = new TextView(this);
        status.setTextColor(0xFFFFFFFF);
        status.setTextSize(18);
        status.setGravity(android.view.Gravity.CENTER);
        status.setBackgroundColor(0xB0000000);
        status.setPadding(32, 24, 32, 24);
        status.setVisibility(View.GONE);
        root.addView(status, new FrameLayout.LayoutParams(-2, -2, android.view.Gravity.CENTER));
        score = new TextView(this);
        score.setTextColor(Retro.YELLOW);
        score.setTextSize(14);
        score.setGravity(android.view.Gravity.CENTER);
        score.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        score.setBackgroundColor(0x90120C2B);
        score.setPadding(28, 12, 28, 12);
        score.setVisibility(View.GONE);
        score.setOnClickListener(v -> askResult());
        root.addView(score, new FrameLayout.LayoutParams(-2, -2,
                android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL));
        setContentView(root);

        thread = new Thread(this::emulate, "emulador");
        thread.start();
    }

    private void applySettings() {
        screenMode = settings.screen();
        smooth = settings.flag("smooth", false);
        scanlines = settings.flag("scanlines", false);
        volume = settings.volume() / 4f;
        pad.apply(settings);
    }

    private File dir(String name) {
        File f = new File(getFilesDir(), name);
        f.mkdirs();
        return f;
    }

    private void toast(final String text) {
        runOnUiThread(() -> Toast.makeText(this, text, Toast.LENGTH_SHORT).show());
    }

    private void status(final String text) {
        runOnUiThread(() -> {
            status.setText(text);
            status.setVisibility(text == null ? View.GONE : View.VISIBLE);
        });
    }

    /** Muestra el motivo y cierra el juego al aceptar. */
    private void fail(final String text) {
        runOnUiThread(() -> {
            if (isFinishing()) return;
            status.setVisibility(View.GONE);
            Retro.dialog(this, "ERROR", new Retro.Text(this, text, 13, Retro.WHITE, 0, false),
                    new String[] {"SALIR"}, null, this::finish);
        });
    }

    /** Espera al otro jugador (anfitrion) o se conecta a el (invitado). */
    private NetPlay connect() throws IOException {
        boolean host = online.startsWith("host");
        Intent intent = getIntent();
        String password = intent.getStringExtra("password");
        if (online.equals("host-net")) {
            status("Sala “" + intent.getStringExtra("room") + "” en internet\n" + (password.isEmpty() ? "Abierta, sin contraseña" : "Contraseña: " + password)
                    + "\n\nEsperando a tu amigo…\nAtrás para cancelar");
            socket = Relay.host(intent.getStringExtra("room"), game, password, () -> running);
        } else if (online.equals("join-net")) {
            status("Entrando a la sala…");
            socket = Relay.join(intent.getStringExtra("server"), intent.getStringExtra("room"), password,
                    () -> running);
        } else if (host) {
            status("Sala “" + getIntent().getStringExtra("room") + "” abierta\nEsperando al jugador 2…\n\n" + NetInfo.addresses()
                    + "\n\nAtrás para cancelar");
            server = new ServerSocket();
            server.setReuseAddress(true);
            server.bind(new InetSocketAddress(NetPlay.PORT));
            server.setSoTimeout(500);
            // Anuncia la sala; si falla, todavia se puede entrar por IP
            WifiManager wifi = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
            WifiManager.MulticastLock lock = wifi.createMulticastLock("kofhub");
            lock.acquire();
            Lobby room = null;
            try {
                try { room = Lobby.announce(game, getIntent().getStringExtra("room")); }
                catch (IOException ignored) { }
                while (running && socket == null) {
                    try { socket = server.accept(); } catch (SocketTimeoutException ignored) { }
                }
            } finally {
                if (room != null) room.close();
                lock.release();
                server.close();
            }
        } else {
            String address = getIntent().getStringExtra("address");
            status("Conectando con " + address + "…");
            socket = new Socket();
            socket.connect(new InetSocketAddress(address, NetPlay.PORT), 10000);
        }
        if (!running) throw new IOException("cancelado");
        status("Saludando al otro jugador…");
        String me = new Profile(this).name();
        return new NetPlay(socket, host, game, me.isEmpty() ? (host ? "Jugador 1" : "Jugador 2") : me);
    }

    private static void wipe(File dir) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) wipe(f);
            else f.delete();
        }
    }

    private void emulate() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
        NetPlay net = null;
        if (online != null) {
            try {
                net = connect();
            } catch (IOException e) {
                if (running) fail("No se pudo conectar.\n" + e.getMessage());
                return;
            }
        }

        if (net != null) status("Cargando el juego…");
        // En linea los dos parten de una memoria limpia y no tocan tus partidas
        File saves = dir(net == null ? "saves" : "saves_net");
        if (net != null) wipe(saves);
        new File(saves, "fbneo").mkdirs();
        Core.setNetplay(net != null);
        boolean ok = Core.load("libfbneo.so", new File(dir("roms"), game + ".zip").getPath(),
                dir("system").getPath(), saves.getPath(),
                net == null && settings.flag("console", false) ? "AES_EUR" : "DIPSWITCH");
        if (!ok) {
            fail("No se pudo cargar el juego. Revisa los archivos.");
            return;
        }

        NetPlay.Machine machine = new NetPlay.Machine() {
            @Override public byte[] save() { return Core.getState(); }
            @Override public boolean load(byte[] state) { return Core.setState(state); }
        };
        if (net != null) {
            startMatch(net);
            try {
                net.sync(machine, () -> running, this::status);
            } catch (IOException e) {
                if (running) fail("No se pudo sincronizar.\n" + (e instanceof SocketTimeoutException
                        || e instanceof java.io.EOFException ? "Se cortó la conexión con el otro jugador." : e.getMessage()));
                Core.unload();
                return;
            }
            connecting = false;
            status(null);
            toast("Juegas contra " + net.rival);
            runOnUiThread(() -> {
                showScore();
                score.setVisibility(View.VISIBLE);
            });
        }

        int rate = (int) Math.round(Core.sampleRate());
        int min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
        AudioTrack track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                .setBufferSizeInBytes(Math.max(min, rate / 10 * 4))
                .build();
        track.play();

        short[] audio = new short[16384];
        Bitmap bitmap = null;
        Paint paint = new Paint();
        RectF dst = new RectF();
        long next = System.nanoTime();
        float applied = -1;
        int[] both = new int[2];
        int counted = 0;
        long since = System.nanoTime();

        while (running) {
            if (!resumed || dialogs > 0) {
                try { Thread.sleep(30); } catch (InterruptedException e) { break; }
                next = System.nanoTime();
                since = next;
                counted = 0;
                continue;
            }
            if (saveSlot > 0) {
                toast(Core.saveState(slot(saveSlot)) ? "Estado guardado" : "No se pudo guardar");
                saveSlot = 0;
            }
            if (loadSlot > 0) {
                toast(Core.loadState(slot(loadSlot)) ? "Estado cargado" : "Ranura vacía o incompatible");
                loadSlot = 0;
            }

            int p1 = pad.read() | pad1 | tap1.getAndSet(0);
            int p2 = pad2 | tap2.getAndSet(0);
            if (net != null) {
                try {
                    // Cada telefono maneja un jugador: anfitrion el 1, invitado el 2
                    if (!net.step(p1 | p2, both, machine, () -> running,
                            waiting -> status(waiting ? "Esperando al otro jugador…" : null))) break;
                } catch (IOException e) {
                    if (running) fail("Se perdió la conexión con el otro jugador.");
                    break;
                }
                p1 = both[0];
                p2 = both[1];
            }
            if (net != null && ++counted == 120) {
                long now = System.nanoTime();
                long speed = Math.min(100, Math.round(counted / ((now - since) / 1e9) / Core.fps() * 100));
                String text = "\n" + (net.ping < 0 ? "" : "ping " + net.ping + " ms · ") + "velocidad " + speed + "%"
                        + (net.resyncs > 0 ? " · ajustes " + net.resyncs : "");
                since = now;
                counted = 0;
                runOnUiThread(() -> {
                    link = text;
                    if (match != null && !isFinishing()) showScore();
                });
            }
            int n = Core.run(p1, p2, audio);
            if (applied != volume) track.setVolume(applied = volume);

            int size = Core.size(), w = size >> 16, h = size & 0xFFFF;
            if (bitmap == null || bitmap.getWidth() != w || bitmap.getHeight() != h)
                bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Core.draw(bitmap);
            if (surfaceReady) draw(bitmap, paint, dst);

            // El sonido marca el ritmo; el reloj evita ir acelerado si el audio no bloquea
            if (n > 0) track.write(audio, 0, n);
            next += (long) (1e9 / Core.fps());
            long wait = next - System.nanoTime();
            if (wait > 25_000_000L) {
                try { Thread.sleep((wait - 25_000_000L) / 1_000_000L); } catch (InterruptedException e) { break; }
            } else if (wait < -100_000_000L) {
                next = System.nanoTime();
            }
        }
        track.release();
        if (net != null) net.close();
        Core.unload();
    }

    private final Paint shade = new Paint();
    { shade.setColor(0x66000000); }

    private void draw(Bitmap bitmap, Paint paint, RectF dst) {
        SurfaceHolder holder = screen.getHolder();
        Canvas canvas;
        try { canvas = holder.lockHardwareCanvas(); } catch (RuntimeException e) { return; }
        if (canvas == null) return;
        float cw = canvas.getWidth(), ch = canvas.getHeight();
        float w = cw, h = ch;
        int mode = screenMode;
        if (mode != 1) {
            float aspect = Core.aspect();
            if (cw / ch > aspect) w = ch * aspect; else h = cw / aspect;
        }
        if (mode == 2) {
            // Cada pixel del juego ocupa el mismo numero entero de pixeles
            int k = Math.max(1, (int) Math.min(cw / bitmap.getWidth(), ch / bitmap.getHeight()));
            w = bitmap.getWidth() * k;
            h = bitmap.getHeight() * k;
        }
        dst.set((cw - w) / 2, (ch - h) / 2, (cw + w) / 2, (ch + h) / 2);
        paint.setFilterBitmap(smooth);
        canvas.drawColor(0xFF000000);
        canvas.drawBitmap(bitmap, null, dst, paint);
        if (scanlines) {
            float row = dst.height() / bitmap.getHeight();
            for (int y = 0; y < bitmap.getHeight(); y++) {
                float top = dst.top + y * row;
                canvas.drawRect(dst.left, top + row * .6f, dst.right, top + row, shade);
            }
        }
        holder.unlockCanvasAndPost(canvas);
    }

    private String slot(int n) {
        return new File(dir("saves"), game + "_" + n + ".state").getPath();
    }

    private void showMenu() {
        if (connecting) { finish(); return; }
        if (dialogs > 0 || isFinishing()) return;
        List<String> items = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        // Las opciones de imagen y sonido vuelven a abrir el menu
        boolean[] again = {false};
        items.add("CONTINUAR");
        actions.add(() -> { });
        if (match != null) {
            items.add("ANOTAR RESULTADO");
            actions.add(() -> screen.post(this::askResult));
        }
        // En linea no hay estados: desincronizarian a los dos jugadores
        if (online == null) {
            items.add("GUARDAR PARTIDA");
            actions.add(() -> slots(true));
            items.add("CARGAR PARTIDA");
            actions.add(() -> slots(false));
        }
        items.add("PANTALLA: " + Settings.SCREEN[screenMode]);
        actions.add(() -> change("screen", (screenMode + 1) % Settings.SCREEN.length, again));
        items.add("SUAVIZADO: " + (smooth ? "SÍ" : "NO"));
        actions.add(() -> change("smooth", !smooth, again));
        items.add("LÍNEAS CRT: " + (scanlines ? "SÍ" : "NO"));
        actions.add(() -> change("scanlines", !scanlines, again));
        items.add("BOTONES: " + Settings.SIZE[settings.size()]);
        actions.add(() -> change("size", (settings.size() + 1) % Settings.SIZE.length, again));
        items.add("VOLUMEN: " + Settings.VOLUME[settings.volume()]);
        actions.add(() -> change("volume", (settings.volume() + 1) % Settings.VOLUME.length, again));
        items.add("SALIR DEL JUEGO");
        actions.add(this::finish);
        pause("PAUSA", null, items.toArray(new String[0]), i -> actions.get(i).run(), () -> {
            if (again[0]) screen.post(this::showMenu);
        });
    }

    private void change(String key, Object value, boolean[] again) {
        settings.set(key, value);
        applySettings();
        again[0] = true;
    }

    private void slots(boolean save) {
        screen.post(() -> pause(save ? "GUARDAR EN" : "CARGAR DE", null,
                new String[] {"RANURA 1", "RANURA 2", "RANURA 3", "CANCELAR"}, i -> {
                    if (i > 2) return;
                    if (save) saveSlot = i + 1; else loadSlot = i + 1;
                }, null));
    }

    /** Dialogo que pausa el juego mientras esta abierto. */
    private void pause(String title, String text, String[] options, java.util.function.IntConsumer pick,
                       Runnable closed) {
        if (isFinishing()) return;
        dialogs++;
        pad.release();
        Retro.dialog(this, title,
                text == null ? null : new Retro.Text(this, text, 13, Retro.WHITE, 0, false), options, pick, () -> {
                    dialogs--;
                    hideBars();
                    if (closed != null) closed.run();
                });
    }

    // ---------- Marcador ----------

    private void startMatch(NetPlay net) {
        rival = net.rival;
        Match m = new Match((kind, won) -> sender.execute(() -> net.sendScore(kind, won)));
        net.scores = (kind, won) -> runOnUiThread(() -> onScore(m.receive(kind, won)));
        match = m;
    }

    private void showScore() {
        Profile.Rival total = new Profile(this).rival(rival);
        score.setText("TÚ " + match.wins + " - " + match.losses + " " + rival + "  🏆" + link);
        score.setContentDescription("Marcador. Historial: " + total.wins + " ganadas, " + total.losses + " perdidas");
    }

    private void askResult() {
        if (match == null || dialogs > 0) return;
        pause("¿QUIÉN GANÓ?", rival + " tendrá que confirmarlo.",
                new String[] {"GANÉ YO", "GANÓ " + rival, "CANCELAR"}, i -> {
                    if (i < 2) onScore(match.propose(i == 0));
                }, null);
    }

    private void onScore(Match.Event event) {
        if (isFinishing()) return;
        switch (event) {
            case ASK:
                pause("RESULTADO", rival + " anotó el resultado. Toca CONFIRMAR si es correcto:\n\n"
                                + (match.peek() ? "GANASTE TÚ" : "GANÓ " + rival),
                        new String[] {"CONFIRMAR", "NO ES CIERTO"}, i -> onScore(match.answer(i == 0)), null);
                break;
            case WIN:
            case LOSS:
                new Profile(this).record(rival, event == Match.Event.WIN);
                toast(event == Match.Event.WIN ? "¡Victoria anotada!" : "Derrota anotada");
                showScore();
                break;
            case WAIT:
                toast("Esperando que " + rival + " confirme…");
                break;
            case REJECTED:
                toast(rival + " no confirmó el resultado");
                break;
            case CONFLICT:
                toast("No coinciden: no se anotó nada");
                break;
            default:
                break;
        }
    }

    // ---------- Mando físico (hasta 2 jugadores) ----------

    private int player(int device) {
        if (!gamepads.contains(device)) gamepads.add(device);
        return Math.min(gamepads.indexOf(device), 1);
    }

    private static int map(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_X: return Core.A;
            case KeyEvent.KEYCODE_BUTTON_A: return Core.B;
            case KeyEvent.KEYCODE_BUTTON_Y: return Core.C;
            case KeyEvent.KEYCODE_BUTTON_B: return Core.D;
            case KeyEvent.KEYCODE_BUTTON_L1: return Core.A | Core.B;
            case KeyEvent.KEYCODE_BUTTON_R1: return Core.C | Core.D;
            case KeyEvent.KEYCODE_BUTTON_R2: return Core.A | Core.B | Core.C;
            case KeyEvent.KEYCODE_BUTTON_L2: return Core.B | Core.C | Core.D;
            case KeyEvent.KEYCODE_BUTTON_START: return Core.START;
            case KeyEvent.KEYCODE_BUTTON_SELECT: return Core.COIN;
            case KeyEvent.KEYCODE_DPAD_UP: return Core.UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return Core.DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT: return Core.LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return Core.RIGHT;
            default: return 0;
        }
    }

    private void publish(int p, int fresh) {
        if (p == 0) {
            pad1 = keys[0] | axes[0];
            tap1.getAndUpdate(v -> v | fresh);
        } else {
            pad2 = keys[1] | axes[1];
            tap2.getAndUpdate(v -> v | fresh);
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_UP) showMenu();
            return true;
        }
        int bit = map(e.getKeyCode());
        if (bit == 0 || dialogs > 0) return super.dispatchKeyEvent(e);
        int p = player(e.getDeviceId());
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (down) keys[p] |= bit; else keys[p] &= ~bit;
        publish(p, down ? bit : 0);
        pad.release();
        pad.setVisibility(View.INVISIBLE);
        return true;
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (!e.isFromSource(InputDevice.SOURCE_JOYSTICK) || dialogs > 0) return super.dispatchGenericMotionEvent(e);
        float x = e.getAxisValue(MotionEvent.AXIS_X) + e.getAxisValue(MotionEvent.AXIS_HAT_X);
        float y = e.getAxisValue(MotionEvent.AXIS_Y) + e.getAxisValue(MotionEvent.AXIS_HAT_Y);
        int mask = (x < -.5f ? Core.LEFT : 0) | (x > .5f ? Core.RIGHT : 0)
                | (y < -.5f ? Core.UP : 0) | (y > .5f ? Core.DOWN : 0);
        if (e.getAxisValue(MotionEvent.AXIS_RTRIGGER) > .5f) mask |= Core.A | Core.B | Core.C;
        if (e.getAxisValue(MotionEvent.AXIS_LTRIGGER) > .5f) mask |= Core.B | Core.C | Core.D;
        int p = player(e.getDeviceId());
        int fresh = mask & ~axes[p];
        axes[p] = mask;
        publish(p, fresh);
        if (mask != 0) pad.setVisibility(View.INVISIBLE);
        return true;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        if (pad.getVisibility() != View.VISIBLE) {
            pad.setVisibility(View.VISIBLE);
            return true;
        }
        return super.dispatchTouchEvent(e);
    }

    // ---------- Ciclo de vida ----------

    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) hideBars();
    }

    @Override protected void onResume() { super.onResume(); resumed = true; }

    @Override protected void onPause() {
        resumed = false;
        pad.release();
        keys[0] = keys[1] = axes[0] = axes[1] = 0;
        pad1 = pad2 = 0;
        super.onPause();
    }

    @Override protected void onDestroy() {
        running = false;
        // Desbloquea al hilo si esta esperando la red
        try { if (connecting && socket != null) socket.close(); } catch (IOException ignored) { }
        try { thread.join(3000); } catch (InterruptedException ignored) { }
        sender.shutdown();
        super.onDestroy();
        Process.killProcess(Process.myPid());
    }

    @Override public void surfaceCreated(SurfaceHolder h) { surfaceReady = true; }
    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int ht) { }
    @Override public void surfaceDestroyed(SurfaceHolder h) { surfaceReady = false; }
}
