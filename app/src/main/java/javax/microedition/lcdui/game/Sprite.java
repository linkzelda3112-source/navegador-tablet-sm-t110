package javax.microedition.lcdui.game;

import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

public class Sprite extends Layer {
    public static final int TRANS_NONE = 0, TRANS_ROT90 = 5, TRANS_ROT180 = 3, TRANS_ROT270 = 6,
            TRANS_MIRROR = 2, TRANS_MIRROR_ROT90 = 7, TRANS_MIRROR_ROT180 = 1, TRANS_MIRROR_ROT270 = 4;

    private Image image;
    private int frameW, frameH, numFrames;
    private int[] sequence;
    private int seqIndex;
    private int refX, refY;
    private int cx, cy, cw, ch;   // rectangulo de colision (sin transformar)
    private int transform;

    public Sprite(Image image) { super(image.getWidth(), image.getHeight()); init(image, image.getWidth(), image.getHeight()); }
    public Sprite(Image image, int frameWidth, int frameHeight) { super(frameWidth, frameHeight); init(image, frameWidth, frameHeight); }
    public Sprite(Sprite s) {
        super(s.width, s.height);
        image = s.image; frameW = s.frameW; frameH = s.frameH; numFrames = s.numFrames;
        sequence = s.sequence.clone(); seqIndex = s.seqIndex; refX = s.refX; refY = s.refY;
        cx = s.cx; cy = s.cy; cw = s.cw; ch = s.ch; transform = s.transform;
        x = s.x; y = s.y; visible = s.visible;
    }

    private void init(Image img, int fw, int fh) {
        if (img == null) throw new NullPointerException();
        if (fw <= 0 || fh <= 0 || img.getWidth() % fw != 0 || img.getHeight() % fh != 0) throw new IllegalArgumentException();
        image = img; frameW = fw; frameH = fh;
        numFrames = (img.getWidth() / fw) * (img.getHeight() / fh);
        sequence = new int[numFrames];
        for (int i = 0; i < numFrames; i++) sequence[i] = i;
        cx = 0; cy = 0; cw = fw; ch = fh;
        width = fw; height = fh;
    }

    public void setImage(Image img, int fw, int fh) {
        int oldW = width, oldH = height, oldFrames = numFrames;
        init(img, fw, fh);
        if (numFrames < oldFrames) { seqIndex = 0; }
        else sequence = identity(numFrames);
        // mantener el punto de referencia visualmente fijo
        x += (oldW - width) / 2 - 0; y += (oldH - height) / 2 - 0;
        applyTransformSize();
    }

    private static int[] identity(int n) { int[] a = new int[n]; for (int i = 0; i < n; i++) a[i] = i; return a; }

    public void defineReferencePixel(int inx, int iny) { refX = inx; refY = iny; }
    public void setRefPixelPosition(int px, int py) {
        int[] r = transformedRef();
        x = px - r[0]; y = py - r[1];
    }
    public int getRefPixelX() { return x + transformedRef()[0]; }
    public int getRefPixelY() { return y + transformedRef()[1]; }

    private int[] transformedRef() { return mapPoint(refX, refY); }

    private int[] mapPoint(int px, int py) {
        int w = frameW, h = frameH, rx, ry;
        switch (transform) {
            case TRANS_MIRROR_ROT180: rx = px; ry = h - 1 - py; break;
            case TRANS_MIRROR: rx = w - 1 - px; ry = py; break;
            case TRANS_ROT180: rx = w - 1 - px; ry = h - 1 - py; break;
            case TRANS_MIRROR_ROT270: rx = py; ry = px; break;
            case TRANS_ROT90: rx = h - 1 - py; ry = px; break;
            case TRANS_ROT270: rx = py; ry = w - 1 - px; break;
            case TRANS_MIRROR_ROT90: rx = h - 1 - py; ry = w - 1 - px; break;
            default: rx = px; ry = py;
        }
        return new int[]{rx, ry};
    }

    public void setFrame(int i) {
        if (i < 0 || i >= sequence.length) throw new IndexOutOfBoundsException();
        seqIndex = i;
    }
    public final int getFrame() { return seqIndex; }
    public int getFrameSequenceLength() { return sequence.length; }
    public void nextFrame() { seqIndex = (seqIndex + 1) % sequence.length; }
    public void prevFrame() { seqIndex = (seqIndex + sequence.length - 1) % sequence.length; }
    public int getRawFrameCount() { return numFrames; }

    public void setFrameSequence(int[] seq) {
        if (seq == null) { sequence = identity(numFrames); seqIndex = 0; return; }
        if (seq.length < 1) throw new IllegalArgumentException();
        for (int i = 0; i < seq.length; i++) if (seq[i] < 0 || seq[i] >= numFrames) throw new ArrayIndexOutOfBoundsException();
        sequence = seq.clone(); seqIndex = 0;
    }

    public void defineCollisionRectangle(int rx, int ry, int w, int h) {
        if (w < 0 || h < 0) throw new IllegalArgumentException();
        cx = rx; cy = ry; cw = w; ch = h;
    }

    public void setTransform(int t) {
        if (t < 0 || t > 7) throw new IllegalArgumentException();
        int[] before = transformedRef();
        int rpx = x + before[0], rpy = y + before[1];
        transform = t;
        applyTransformSize();
        int[] after = transformedRef();
        x = rpx - after[0]; y = rpy - after[1];
    }

    private void applyTransformSize() {
        if (transform >= 4) { width = frameH; height = frameW; } else { width = frameW; height = frameH; }
    }

    /** Rectangulo de colision transformado, en coordenadas del sprite: {x,y,w,h}. */
    private int[] colRect() {
        int[] a = mapPoint(cx, cy), b = mapPoint(cx + cw - 1, cy + ch - 1);
        int l = Math.min(a[0], b[0]), t = Math.min(a[1], b[1]);
        int r = Math.max(a[0], b[0]), bt = Math.max(a[1], b[1]);
        return new int[]{l, t, r - l + 1, bt - t + 1};
    }

    public final void paint(Graphics g) {
        if (!visible) return;
        int f = sequence[seqIndex];
        int perRow = image.getWidth() / frameW;
        int sx = (f % perRow) * frameW, sy = (f / perRow) * frameH;
        g.drawRegion(image, sx, sy, frameW, frameH, transform, x, y, Graphics.TOP | Graphics.LEFT);
    }

    public final boolean collidesWith(Sprite s, boolean pixelLevel) {
        if (!visible || !s.visible) return false;
        int[] a = colRect(), b = s.colRect();
        int ax0 = x + a[0], ay0 = y + a[1], ax1 = ax0 + a[2], ay1 = ay0 + a[3];
        int bx0 = s.x + b[0], by0 = s.y + b[1], bx1 = bx0 + b[2], by1 = by0 + b[3];
        int ix0 = Math.max(ax0, bx0), iy0 = Math.max(ay0, by0), ix1 = Math.min(ax1, bx1), iy1 = Math.min(ay1, by1);
        if (ix0 >= ix1 || iy0 >= iy1) return false;
        if (!pixelLevel) return true;
        for (int py = iy0; py < iy1; py++) {
            for (int px = ix0; px < ix1; px++) {
                if (opaqueAt(this, px, py) && opaqueAt(s, px, py)) return true;
            }
        }
        return false;
    }

    /** Opaco en coordenadas de mundo (px,py)? */
    private static boolean opaqueAt(Sprite s, int px, int py) {
        int lx = px - s.x, ly = py - s.y;
        if (lx < 0 || ly < 0 || lx >= s.width || ly >= s.height) return false;
        int fx, fy;
        int w = s.frameW, h = s.frameH;
        switch (s.transform) {
            case TRANS_MIRROR_ROT180: fx = lx; fy = h - 1 - ly; break;
            case TRANS_MIRROR: fx = w - 1 - lx; fy = ly; break;
            case TRANS_ROT180: fx = w - 1 - lx; fy = h - 1 - ly; break;
            case TRANS_MIRROR_ROT270: fx = ly; fy = lx; break;
            case TRANS_ROT90: fx = ly; fy = h - 1 - lx; break;
            case TRANS_ROT270: fx = w - 1 - ly; fy = lx; break;
            case TRANS_MIRROR_ROT90: fx = w - 1 - ly; fy = h - 1 - lx; break;
            default: fx = lx; fy = ly;
        }
        // dentro del rectangulo de colision del sprite
        if (fx < s.cx || fy < s.cy || fx >= s.cx + s.cw || fy >= s.cy + s.ch) return false;
        int f = s.sequence[s.seqIndex];
        int perRow = s.image.getWidth() / w;
        int sx = (f % perRow) * w + fx, sy = (f / perRow) * h + fy;
        int[] px1 = new int[1];
        s.image.getRGB(px1, 0, 1, sx, sy, 1, 1);
        return (px1[0] >>> 24) != 0;
    }

    public final boolean collidesWith(TiledLayer t, boolean pixelLevel) {
        if (!visible || !t.isVisible()) return false;
        int[] a = colRect();
        int ax0 = x + a[0], ay0 = y + a[1], ax1 = ax0 + a[2], ay1 = ay0 + a[3];
        int tw = t.getCellWidth(), th = t.getCellHeight();
        int c0 = Math.max(0, (ax0 - t.getX()) / tw), c1 = Math.min(t.getColumns() - 1, (ax1 - 1 - t.getX()) / tw);
        int r0 = Math.max(0, (ay0 - t.getY()) / th), r1 = Math.min(t.getRows() - 1, (ay1 - 1 - t.getY()) / th);
        if (ax0 - t.getX() < 0) c0 = 0;
        if (ay0 - t.getY() < 0) r0 = 0;
        for (int r = r0; r <= r1; r++) {
            for (int c = c0; c <= c1; c++) {
                if (t.getCell(c, r) == 0) continue;
                if (!pixelLevel) return true;
                // a nivel de pixel: aproximamos con la celda completa ocupada
                int tx0 = t.getX() + c * tw, ty0 = t.getY() + r * th;
                int ix0 = Math.max(ax0, tx0), iy0 = Math.max(ay0, ty0), ix1 = Math.min(ax1, tx0 + tw), iy1 = Math.min(ay1, ty0 + th);
                for (int py = iy0; py < iy1; py++) for (int px = ix0; px < ix1; px++) if (opaqueAt(this, px, py)) return true;
            }
        }
        return false;
    }

    public final boolean collidesWith(Image img, int ix, int iy, boolean pixelLevel) {
        if (!visible) return false;
        int[] a = colRect();
        int ax0 = x + a[0], ay0 = y + a[1], ax1 = ax0 + a[2], ay1 = ay0 + a[3];
        int bx1 = ix + img.getWidth(), by1 = iy + img.getHeight();
        int x0 = Math.max(ax0, ix), y0 = Math.max(ay0, iy), x1 = Math.min(ax1, bx1), y1 = Math.min(ay1, by1);
        if (x0 >= x1 || y0 >= y1) return false;
        if (!pixelLevel) return true;
        int[] p = new int[1];
        for (int py = y0; py < y1; py++) for (int px = x0; px < x1; px++) {
            img.getRGB(p, 0, 1, px - ix, py - iy, 1, 1);
            if ((p[0] >>> 24) != 0 && opaqueAt(this, px, py)) return true;
        }
        return false;
    }
}
