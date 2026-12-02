package javax.microedition.lcdui.game;

import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

public abstract class GameCanvas extends Canvas {
    public static final int UP_PRESSED = 1 << Canvas.UP, DOWN_PRESSED = 1 << Canvas.DOWN,
            LEFT_PRESSED = 1 << Canvas.LEFT, RIGHT_PRESSED = 1 << Canvas.RIGHT, FIRE_PRESSED = 1 << Canvas.FIRE,
            GAME_A_PRESSED = 1 << Canvas.GAME_A, GAME_B_PRESSED = 1 << Canvas.GAME_B,
            GAME_C_PRESSED = 1 << Canvas.GAME_C, GAME_D_PRESSED = 1 << Canvas.GAME_D;

    private final boolean suppress;
    private Image buffer;
    private Graphics bufferG;
    private int keyState;      // estado actual
    private int latched;       // teclas pulsadas desde la ultima lectura

    protected GameCanvas(boolean suppressKeyEvents) {
        suppress = suppressKeyEvents;
    }

    private void ensureBuffer() {
        if (buffer == null) {
            buffer = Image.createImage(Display.screenWidth, Display.screenHeight);
            bufferG = buffer.getGraphics();
            bufferG.setColor(0xFFFFFF);
            bufferG.fillRect(0, 0, buffer.getWidth(), buffer.getHeight());
            bufferG.setColor(0);
        }
    }

    protected Graphics getGraphics() {
        ensureBuffer();
        return bufferG;
    }

    public void paint(Graphics g) {
        ensureBuffer();
        g.drawImage(buffer, 0, 0, Graphics.TOP | Graphics.LEFT);
    }

    public void flushGraphics() { flushGraphics(0, 0, Display.screenWidth, Display.screenHeight); }

    public void flushGraphics(int x, int y, int width, int height) {
        ensureBuffer();
        if (Display.getCurrentDisplayable() != this) return;
        repaint(x, y, width, height);
        serviceRepaints();
    }

    public int getKeyStates() {
        int s = keyState | latched;
        latched = keyState;
        return s;
    }

    private int bit(int keyCode) {
        int a = getGameAction(keyCode);
        return a == 0 ? 0 : (1 << a);
    }

    /** Intercepta los eventos antes de entregarlos para mantener el estado de teclas. */
    @Override
    protected void keyPressed(int keyCode) {
        int b = bit(keyCode);
        keyState |= b; latched |= b;
        if (!suppress) super.keyPressed(keyCode);
    }

    @Override
    protected void keyReleased(int keyCode) {
        keyState &= ~bit(keyCode);
        if (!suppress) super.keyReleased(keyCode);
    }
}
