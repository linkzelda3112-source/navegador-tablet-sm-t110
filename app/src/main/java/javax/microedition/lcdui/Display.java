package javax.microedition.lcdui;

import android.graphics.Bitmap;
import com.j2meplay.rt.GameLog;
import com.j2meplay.rt.Host;
import javax.microedition.midlet.MIDlet;

public class Display {
    public static final int LIST_ELEMENT = 1, CHOICE_GROUP_ELEMENT = 2, ALERT = 3;
    public static final int COLOR_BACKGROUND = 0, COLOR_FOREGROUND = 1, COLOR_HIGHLIGHTED_BACKGROUND = 2,
            COLOR_HIGHLIGHTED_FOREGROUND = 3, COLOR_BORDER = 4, COLOR_HIGHLIGHTED_BORDER = 5;

    /** Tamano logico de pantalla del telefono emulado. */
    public static volatile int screenWidth = 240, screenHeight = 320;
    public static volatile boolean hasTouch = true;
    /** Diagnostico: cuantas veces se llamo a paint() y cuantos cuadros se presentaron. */
    public static volatile int paintCalls, framesDone;
    public static String currentName() { Displayable d = current; return d == null ? "(ninguno)" : d.getClass().getName(); }
    /** Bloqueo del cuadro: el hilo de dibujo de Android lo toma al copiar el bitmap. */
    public static final Object frameLock = new Object();

    private static Host host;
    private static volatile Displayable current;
    private static Image screenImage;
    private static Graphics screenGfx;
    private static final Display instance = new Display();
    private static volatile boolean fullScreen;

    private Display() {}

    // ------------------------------------------------------------ API para el motor

    public static void init(Host h, int w, int hgt) {
        host = h;
        screenWidth = w;
        screenHeight = hgt;
        screenImage = Image.createImage(w, hgt);
        screenGfx = screenImage.getGraphics();
        EventQueue.start();
    }

    public static Bitmap getScreenBitmap() { Image i = screenImage; return i == null ? null : i.getBitmap(); }

    static Graphics screenGraphics() { return screenGfx; }

    static Image screenImage() { return screenImage; }

    public static Displayable getCurrentDisplayable() { return current; }

    static void frameDone() { framesDone++; Host h = host; if (h != null) h.frameReady(); }

    static void notifyChanged(Displayable d) {
        Host h = host;
        if (h != null && d == current) h.displayableChanged(d);
    }

    static void notifyFullScreen(boolean full) {
        fullScreen = full;
        Host h = host;
        if (h != null) h.setFullScreen(full);
    }

    public static boolean isFullScreen() { return fullScreen; }

    public static void dispatchKey(final int type, final int code) {
        final Displayable d = current;
        if (!(d instanceof Canvas)) return;
        final Canvas c = (Canvas) d;
        EventQueue.post(new Runnable() { public void run() { c.dispatchKey(type, code); } });
    }

    public static void dispatchPointer(final int type, final int x, final int y) {
        final Displayable d = current;
        if (!(d instanceof Canvas)) return;
        final Canvas c = (Canvas) d;
        EventQueue.post(new Runnable() { public void run() { c.dispatchPointer(type, x, y); } });
    }

    /** El Activity pasa a segundo plano / vuelve. */
    public static void setForeground(final boolean fg) {
        final Displayable d = current;
        if (!(d instanceof Canvas)) return;
        final Canvas c = (Canvas) d;
        EventQueue.post(new Runnable() {
            public void run() {
                if (fg) { c.dispatchShow(); c.repaint(); } else c.dispatchHide();
            }
        });
    }

    public static void shutdown() {
        EventQueue.stop();
        current = null;
    }

    // ------------------------------------------------------------ API MIDP

    public static Display getDisplay(MIDlet m) {
        if (m == null) throw new NullPointerException("MIDlet instance can't be null");
        return instance;
    }

    public Displayable getCurrent() { return current; }

    /** Uso interno de la interfaz nativa (cerrar alertas, etc.). */
    public static void show(Displayable d) { instance.setCurrent(d); }

    public void setCurrent(Displayable next) {
        if (next == null) return;
        final Displayable prev = current;
        current = next;
        if (prev instanceof Canvas && prev != next) {
            final Canvas pc = (Canvas) prev;
            EventQueue.post(new Runnable() { public void run() { pc.dispatchHide(); } });
        }
        Host h = host;
        if (h != null) h.showDisplayable(next);
        if (next instanceof Canvas) {
            final Canvas c = (Canvas) next;
            EventQueue.post(new Runnable() {
                public void run() {
                    c.dispatchSize(screenWidth, screenHeight);
                    c.dispatchShow();
                    c.repaint();
                }
            });
        }
    }

    public void setCurrent(Alert alert, Displayable next) {
        if (alert == null || next == null) throw new NullPointerException();
        alert.setNext(next);
        setCurrent(alert);
    }

    public void setCurrentItem(Item item) { /* sin soporte: se queda en el formulario actual */ }

    public boolean isColor() { return true; }
    public int numColors() { return 1 << 24; }
    public int numAlphaLevels() { return 256; }

    public int getColor(int colorSpecifier) {
        switch (colorSpecifier) {
            case COLOR_BACKGROUND: return 0xFFFFFF;
            case COLOR_FOREGROUND: return 0x000000;
            case COLOR_HIGHLIGHTED_BACKGROUND: return 0x0000AA;
            case COLOR_HIGHLIGHTED_FOREGROUND: return 0xFFFFFF;
            case COLOR_BORDER: return 0x000000;
            default: return 0x0000AA;
        }
    }

    public int getBorderStyle(boolean highlighted) { return Graphics.SOLID; }

    public boolean flashBackLight(int duration) { return true; }

    public boolean vibrate(int duration) {
        Host h = host;
        if (h != null) h.vibrate(duration);
        return true;
    }

    public void callSerially(Runnable r) {
        if (r == null) throw new NullPointerException();
        EventQueue.post(r);
    }

    public int getBestImageWidth(int imageType) { return 32; }
    public int getBestImageHeight(int imageType) { return 32; }

    // ------------------------------------------------------------ salida

    public static void exitRequested() {
        GameLog.info("El juego pidio cerrar (notifyDestroyed)");
        Host h = host;
        if (h != null) h.exit();
    }

    public static boolean platformRequest(String url) {
        Host h = host;
        return h != null && h.platformRequest(url);
    }
}
