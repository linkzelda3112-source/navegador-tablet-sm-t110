package javax.microedition.lcdui.game;

import java.util.ArrayList;
import javax.microedition.lcdui.Graphics;

public class LayerManager {
    private final ArrayList<Layer> layers = new ArrayList<Layer>();
    private int vx, vy, vw = Integer.MAX_VALUE, vh = Integer.MAX_VALUE;

    public LayerManager() {}
    public void append(Layer l) { if (l == null) throw new NullPointerException(); layers.remove(l); layers.add(l); }
    public void insert(Layer l, int index) { if (l == null) throw new NullPointerException(); layers.remove(l); layers.add(index, l); }
    public Layer getLayerAt(int i) { return layers.get(i); }
    public int getSize() { return layers.size(); }
    public void remove(Layer l) { layers.remove(l); }
    public void setViewWindow(int x, int y, int width, int height) {
        if (width < 0 || height < 0) throw new IllegalArgumentException();
        vx = x; vy = y; vw = width; vh = height;
    }
    public void paint(Graphics g, int x, int y) {
        int ox = g.getTranslateX(), oy = g.getTranslateY();
        int cx = g.getClipX(), cy = g.getClipY(), cw = g.getClipWidth(), ch = g.getClipHeight();
        g.translate(x - vx, y - vy);
        g.clipRect(vx, vy, vw == Integer.MAX_VALUE ? cw + 100000 : vw, vh == Integer.MAX_VALUE ? ch + 100000 : vh);
        for (int i = layers.size() - 1; i >= 0; i--) {
            Layer l = layers.get(i);
            if (l.isVisible()) l.paint(g);
        }
        g.translate(ox - g.getTranslateX(), oy - g.getTranslateY());
        g.setClip(cx, cy, cw, ch);
    }
}
