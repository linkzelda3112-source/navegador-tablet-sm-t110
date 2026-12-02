package javax.microedition.lcdui;

public abstract class Canvas extends Displayable {
    public static final int UP = 1, LEFT = 2, RIGHT = 5, DOWN = 6, FIRE = 8, GAME_A = 9, GAME_B = 10, GAME_C = 11, GAME_D = 12;
    public static final int KEY_NUM0 = 48, KEY_NUM1 = 49, KEY_NUM2 = 50, KEY_NUM3 = 51, KEY_NUM4 = 52,
            KEY_NUM5 = 53, KEY_NUM6 = 54, KEY_NUM7 = 55, KEY_NUM8 = 56, KEY_NUM9 = 57,
            KEY_STAR = 42, KEY_POUND = 35;

    private boolean paintPending;
    private int dx, dy, dw, dh;
    private boolean fullScreen;

    protected Canvas() {}

    protected abstract void paint(Graphics g);

    public boolean isDoubleBuffered() { return true; }
    public boolean hasPointerEvents() { return Display.hasTouch; }
    public boolean hasPointerMotionEvents() { return Display.hasTouch; }
    public boolean hasRepeatEvents() { return true; }

    public void setFullScreenMode(boolean mode) {
        fullScreen = mode;
        Display.notifyFullScreen(mode);
    }
    public boolean isFullScreenMode() { return fullScreen; }

    public int getGameAction(int keyCode) {
        switch (keyCode) {
            case -1: case KEY_NUM2: return UP;
            case -2: case KEY_NUM8: return DOWN;
            case -3: case KEY_NUM4: return LEFT;
            case -4: case KEY_NUM6: return RIGHT;
            case -5: case KEY_NUM5: return FIRE;
            case KEY_NUM1: return GAME_A;
            case KEY_NUM3: return GAME_B;
            case KEY_STAR: return GAME_C;
            case KEY_POUND: return GAME_D;
            default: return 0;
        }
    }

    public int getKeyCode(int gameAction) {
        switch (gameAction) {
            case UP: return -1;
            case DOWN: return -2;
            case LEFT: return -3;
            case RIGHT: return -4;
            case FIRE: return -5;
            case GAME_A: return KEY_NUM1;
            case GAME_B: return KEY_NUM3;
            case GAME_C: return KEY_STAR;
            case GAME_D: return KEY_POUND;
            default: throw new IllegalArgumentException();
        }
    }

    public String getKeyName(int keyCode) {
        switch (keyCode) {
            case -1: return "UP";
            case -2: return "DOWN";
            case -3: return "LEFT";
            case -4: return "RIGHT";
            case -5: return "SELECT";
            case -6: return "SOFT1";
            case -7: return "SOFT2";
            default:
                if (keyCode >= 32 && keyCode < 127) return String.valueOf((char) keyCode);
                return "KEY" + keyCode;
        }
    }

    protected void keyPressed(int keyCode) {}
    protected void keyRepeated(int keyCode) {}
    protected void keyReleased(int keyCode) {}
    protected void pointerPressed(int x, int y) {}
    protected void pointerReleased(int x, int y) {}
    protected void pointerDragged(int x, int y) {}
    protected void showNotify() {}
    protected void hideNotify() {}
    protected void sizeChanged(int w, int h) {}

    /** Despacho interno (visible para el motor). */
    public final void dispatchKey(int type, int code) {
        try {
            if (type == 0) keyPressed(code);
            else if (type == 1) keyReleased(code);
            else keyRepeated(code);
        } catch (Throwable t) { com.j2meplay.rt.GameLog.error("keyEvent", t); }
    }

    public final void dispatchPointer(int type, int x, int y) {
        try {
            if (type == 0) pointerPressed(x, y);
            else if (type == 1) pointerReleased(x, y);
            else pointerDragged(x, y);
        } catch (Throwable t) { com.j2meplay.rt.GameLog.error("pointerEvent", t); }
    }

    public final void dispatchShow() { try { showNotify(); } catch (Throwable t) { com.j2meplay.rt.GameLog.error("showNotify", t); } }
    public final void dispatchHide() { try { hideNotify(); } catch (Throwable t) { com.j2meplay.rt.GameLog.error("hideNotify", t); } }
    public final void dispatchSize(int w, int h) { try { sizeChanged(w, h); } catch (Throwable t) { com.j2meplay.rt.GameLog.error("sizeChanged", t); } }

    // ---------------------------------------------------------------- repintado

    private final Runnable paintTask = new Runnable() { public void run() { doPaint(); } };

    public final void repaint() { repaint(0, 0, Display.screenWidth, Display.screenHeight); }

    public final void repaint(int x, int y, int w, int h) {
        boolean post;
        synchronized (this) {
            if (w <= 0 || h <= 0) return;
            if (paintPending) {
                int r = Math.max(dx + dw, x + w), b = Math.max(dy + dh, y + h);
                dx = Math.min(dx, x); dy = Math.min(dy, y);
                dw = r - dx; dh = b - dy;
                post = false;
            } else {
                paintPending = true;
                dx = x; dy = y; dw = w; dh = h;
                post = true;
            }
        }
        if (post) EventQueue.post(paintTask);
    }

    public final void serviceRepaints() { doPaint(); }

    final void doPaint() {
        int x, y, w, h;
        synchronized (this) {
            if (!paintPending) return;
            paintPending = false;
            x = dx; y = dy; w = dw; h = dh;
        }
        if (Display.getCurrentDisplayable() != this) return;
        Graphics g = Display.screenGraphics();
        synchronized (Display.frameLock) {
            g.reset();
            g.setClip(x, y, w, h);
            Display.paintCalls++;
            try {
                paint(g);
            } catch (Throwable t) {
                com.j2meplay.rt.GameLog.error("Excepcion en paint()", t);
            }
        }
        Display.frameDone();
    }

    /** Fuerza un repintado completo (por ejemplo al volver a primer plano). */
    final void forceFullRepaint() { repaint(); }
}
