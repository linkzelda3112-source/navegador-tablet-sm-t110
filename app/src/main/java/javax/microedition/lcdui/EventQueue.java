package javax.microedition.lcdui;

import android.util.Log;
import java.util.concurrent.LinkedBlockingQueue;

/** Hilo único de eventos del MIDlet (teclas, repintado, comandos, callSerially). */
final class EventQueue {
    private static final LinkedBlockingQueue<Runnable> queue = new LinkedBlockingQueue<Runnable>();
    private static Thread thread;

    static synchronized void start() {
        if (thread != null) return;
        thread = new Thread(new Runnable() {
            public void run() {
                while (true) {
                    Runnable r;
                    try { r = queue.take(); } catch (InterruptedException e) { return; }
                    try { r.run(); } catch (Throwable t) {
                        Log.e("J2ME", "Error en el hilo de eventos", t);
                        com.j2meplay.rt.GameLog.error("Excepcion en el hilo de eventos", t);
                    }
                }
            }
        }, "MIDlet-Events");
        thread.setDaemon(true);
        thread.start();
    }

    static void post(Runnable r) {
        start();
        queue.add(r);
    }

    static synchronized void stop() {
        if (thread != null) { thread.interrupt(); thread = null; }
        queue.clear();
    }
}
