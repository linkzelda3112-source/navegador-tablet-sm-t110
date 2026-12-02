package javax.microedition.lcdui;

public class Spacer extends Item {
    private int w, h;
    public Spacer(int minWidth, int minHeight) { super(null); w = minWidth; h = minHeight; }
    public void setMinimumSize(int minWidth, int minHeight) { w = minWidth; h = minHeight; }
    public int getMinimumWidth() { return w; }
    public int getMinimumHeight() { return h; }
}
