package com.j2meplay.rt;

import android.content.Context;
import java.io.File;
import java.util.Map;
import javax.microedition.lcdui.Display;
import javax.microedition.midlet.MIDlet;

/** Arranca el MIDlet dentro del proceso del juego. */
public final class GameRuntime {
    private final Context context;
    private final GameInfo game;
    private final GameSettings settings;
    private final Host host;
    private MIDlet midlet;
    private volatile boolean started;

    public GameRuntime(Context ctx, GameInfo game, GameSettings settings, Host host) {
        this.context = ctx.getApplicationContext();
        this.game = game;
        this.settings = settings;
        this.host = host;
    }

    public MIDlet getMidlet() { return midlet; }
    public boolean isStarted() { return started; }

    /** Prepara el entorno y lanza startApp() en un hilo propio. Los errores se informan por el callback. */
    public void start(final ErrorCallback onError) {
        Thread t = new Thread(new Runnable() {
            public void run() {
                try {
                    boot();
                } catch (Throwable th) {
                    GameLog.error("No se pudo iniciar el juego", th);
                    onError.onError(describe(th), th);
                }
            }
        }, "MIDlet-Main");
        t.start();
    }

    public interface ErrorCallback { void onError(String message, Throwable t); }

    private void boot() throws Throwable {
        GameLog.info("Iniciando '" + game.name + "' clase=" + game.mainClass + " pantalla=" + settings.width + "x" + settings.height);
        File dex = game.dexFile();
        if (!dex.exists()) throw new IllegalStateException("El juego aun no esta convertido");
        // Android 14+: los archivos cargados dinamicamente deben ser de solo lectura
        dex.setReadOnly();
        File opt = new File(context.getCodeCacheDir(), "dex-" + game.id);
        opt.mkdirs();

        File data = game.dataDir();
        data.mkdirs();
        RuntimeEnv.context = context;
        RuntimeEnv.dataDir = data;
        RuntimeEnv.appProps.clear();
        RuntimeEnv.appProps.putAll(game.loadManifestProps());

        setSystemProperties();

        GameClassLoader loader = new GameClassLoader(dex.getAbsolutePath(), opt.getAbsolutePath(),
                GameRuntime.class.getClassLoader(), game.jarFile());
        RuntimeEnv.loader = loader;

        AudioPlayer.soundEnabled = settings.sound;
        Display.hasTouch = settings.touchToPointer;
        Display.init(host, settings.width, settings.height);

        String cls = game.mainClass;
        if (cls == null || cls.length() == 0) throw new IllegalStateException("No se encontro la clase principal (MIDlet-1) en el manifiesto");
        Class<?> c = Class.forName(cls, true, loader);
        java.lang.reflect.Constructor<?> k = c.getDeclaredConstructor();
        k.setAccessible(true);
        midlet = (MIDlet) k.newInstance();
        startWatchdog();
        GameLog.info("MIDlet creado, llamando a startApp()");
        started = true;
        midlet.engineStart();
        GameLog.info("startApp() termino");
    }

    private void startWatchdog() {
        Thread w = new Thread(new Runnable() {
            public void run() {
                for (int i = 1; i <= 8; i++) {
                    try { Thread.sleep(2500); } catch (InterruptedException e) { return; }
                    GameLog.info("estado +" + (i * 2.5) + "s: pantalla=" + Display.currentName()
                            + " paint()=" + Display.paintCalls + " cuadros=" + Display.framesDone);
                }
            }
        }, "watchdog");
        w.setDaemon(true);
        w.start();
    }

    private void setSystemProperties() {
        System.setProperty("microedition.platform", settings.platform);
        System.setProperty("microedition.encoding", "ISO-8859-1");
        System.setProperty("microedition.configuration", "CLDC-1.1");
        System.setProperty("microedition.profiles", "MIDP-2.0");
        System.setProperty("microedition.locale", settings.locale);
        System.setProperty("microedition.hostname", "localhost");
        System.setProperty("microedition.commports", "");
        System.setProperty("microedition.media.version", "1.1");
        System.setProperty("supports.mixing", "true");
        System.setProperty("supports.audio.capture", "false");
        System.setProperty("supports.video.capture", "false");
        System.setProperty("supports.recording", "false");
        System.setProperty("audio.encodings", "encoding=audio/midi encoding=audio/wav encoding=audio/mpeg");
        System.setProperty("video.snapshot.encodings", "");
        System.setProperty("microedition.sensor.version", "1.0");
        System.setProperty("fileconn.dir.photos", "");
    }

    public void pause() {
        final MIDlet m = midlet;
        if (m == null) return;
        new Thread(new Runnable() {
            public void run() { try { m.enginePause(); } catch (Throwable t) { GameLog.error("pauseApp", t); } }
        }, "MIDlet-Pause").start();
    }

    public void resume() {
        final MIDlet m = midlet;
        if (m == null) return;
        new Thread(new Runnable() {
            public void run() { try { m.engineStart(); } catch (Throwable t) { GameLog.error("startApp (reanudar)", t); } }
        }, "MIDlet-Resume").start();
    }

    public void destroy() {
        final MIDlet m = midlet;
        try { if (m != null) m.engineDestroy(); } catch (Throwable ignored) {}
        AudioPlayer.releaseAll();
        Display.shutdown();
    }

    public static String describe(Throwable t) {
        Throwable root = t;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        String msg = root.getClass().getSimpleName() + ": " + root.getMessage();
        if (root instanceof NoClassDefFoundError || root instanceof ClassNotFoundException)
            msg += "\n(el juego usa una API que este emulador aun no incluye)";
        return msg;
    }
}
