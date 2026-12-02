package javax.microedition.lcdui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;

public class Graphics {
    public static final int HCENTER = 1, VCENTER = 2, LEFT = 4, RIGHT = 8, TOP = 16, BOTTOM = 32, BASELINE = 64;
    public static final int SOLID = 0, DOTTED = 1;

    private final Bitmap bitmap;
    private final Canvas canvas;
    private final int baseSave;
    private final Paint fill = new Paint();
    private final Paint line = new Paint();
    private final Paint img = new Paint();
    private final Rect srcRect = new Rect();
    private final Rect dstRect = new Rect();
    private final Path path = new Path();

    private int tx, ty;
    // recorte en coordenadas del dispositivo
    private int clipL, clipT, clipR, clipB;
    private int color = 0xFF000000;
    private Font font = Font.getDefaultFont();
    private int stroke = SOLID;

    Graphics(Image image) { this(image.getBitmap()); }

    public Graphics(Bitmap bmp) {
        bitmap = bmp;
        canvas = new Canvas(bmp);
        baseSave = canvas.save();
        fill.setStyle(Paint.Style.FILL);
        fill.setAntiAlias(false);
        fill.setDither(false);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(1f);
        line.setAntiAlias(false);
        img.setFilterBitmap(false);
        img.setAntiAlias(false);
        img.setDither(false);
        reset();
    }

    /** Restablece estado (lo hace el motor antes de cada paint). */
    public void reset() {
        tx = 0; ty = 0;
        clipL = 0; clipT = 0; clipR = bitmap.getWidth(); clipB = bitmap.getHeight();
        setColor(0);
        font = Font.getDefaultFont();
        stroke = SOLID;
        applyClip();
    }

    public Bitmap getBitmap() { return bitmap; }

    private void applyClip() {
        canvas.restoreToCount(baseSave);
        canvas.save();
        canvas.clipRect(clipL, clipT, Math.max(clipL, clipR), Math.max(clipT, clipB));
        if (clipR <= clipL || clipB <= clipT) canvas.clipRect(0, 0, 0, 0);
    }

    // ---------------------------------------------------------------- estado

    public void translate(int x, int y) { tx += x; ty += y; }
    public int getTranslateX() { return tx; }
    public int getTranslateY() { return ty; }

    public void setColor(int rgb) {
        color = 0xFF000000 | rgb;
        fill.setColor(color);
        line.setColor(color);
        img.setAlpha(255);
    }

    public void setColor(int r, int g, int b) {
        if (r < 0 || r > 255 || g < 0 || g > 255 || b < 0 || b > 255) throw new IllegalArgumentException();
        setColor((r << 16) | (g << 8) | b);
    }

    /** Extension para DirectGraphics: color con alfa. */
    public void setColorARGB(int argb) {
        color = argb;
        fill.setColor(argb);
        line.setColor(argb);
    }

    public int getColor() { return color & 0xFFFFFF; }
    public int getRedComponent() { return (color >> 16) & 255; }
    public int getGreenComponent() { return (color >> 8) & 255; }
    public int getBlueComponent() { return color & 255; }
    public int getGrayScale() { return (getRedComponent() * 30 + getGreenComponent() * 59 + getBlueComponent() * 11) / 100; }

    public void setGrayScale(int value) {
        if (value < 0 || value > 255) throw new IllegalArgumentException();
        setColor(value, value, value);
    }

    public void setFont(Font f) { font = f == null ? Font.getDefaultFont() : f; }
    public Font getFont() { return font; }
    public void setStrokeStyle(int style) {
        if (style != SOLID && style != DOTTED) throw new IllegalArgumentException();
        stroke = style;
    }
    public int getStrokeStyle() { return stroke; }

    // ---------------------------------------------------------------- recorte

    public void setClip(int x, int y, int w, int h) {
        if (w < 0) w = 0;
        if (h < 0) h = 0;
        clipL = x + tx; clipT = y + ty; clipR = clipL + w; clipB = clipT + h;
        // el recorte nunca sale del bitmap
        if (clipL < 0) clipL = 0;
        if (clipT < 0) clipT = 0;
        if (clipR > bitmap.getWidth()) clipR = bitmap.getWidth();
        if (clipB > bitmap.getHeight()) clipB = bitmap.getHeight();
        applyClip();
    }

    public void clipRect(int x, int y, int w, int h) {
        if (w < 0) w = 0;
        if (h < 0) h = 0;
        int l = x + tx, t = y + ty, r = l + w, b = t + h;
        if (l > clipL) clipL = l;
        if (t > clipT) clipT = t;
        if (r < clipR) clipR = r;
        if (b < clipB) clipB = b;
        if (clipR < clipL) clipR = clipL;
        if (clipB < clipT) clipB = clipT;
        applyClip();
    }

    public int getClipX() { return clipL - tx; }
    public int getClipY() { return clipT - ty; }
    public int getClipWidth() { return Math.max(0, clipR - clipL); }
    public int getClipHeight() { return Math.max(0, clipB - clipT); }

    // ---------------------------------------------------------------- primitivas

    public void drawLine(int x1, int y1, int x2, int y2) {
        x1 += tx; x2 += tx; y1 += ty; y2 += ty;
        if (y1 == y2) {
            int a = Math.min(x1, x2), b = Math.max(x1, x2);
            canvas.drawRect(a, y1, b + 1, y1 + 1, fill);
        } else if (x1 == x2) {
            int a = Math.min(y1, y2), b = Math.max(y1, y2);
            canvas.drawRect(x1, a, x1 + 1, b + 1, fill);
        } else {
            canvas.drawLine(x1 + 0.5f, y1 + 0.5f, x2 + 0.5f, y2 + 0.5f, line);
        }
    }

    public void drawRect(int x, int y, int w, int h) {
        if (w < 0 || h < 0) return;
        x += tx; y += ty;
        canvas.drawRect(x, y, x + w + 1, y + 1, fill);
        if (h > 0) canvas.drawRect(x, y + h, x + w + 1, y + h + 1, fill);
        if (h > 1) {
            canvas.drawRect(x, y + 1, x + 1, y + h, fill);
            if (w > 0) canvas.drawRect(x + w, y + 1, x + w + 1, y + h, fill);
        }
    }

    public void fillRect(int x, int y, int w, int h) {
        if (w <= 0 || h <= 0) return;
        x += tx; y += ty;
        canvas.drawRect(x, y, x + w, y + h, fill);
    }

    public void drawRoundRect(int x, int y, int w, int h, int aw, int ah) {
        if (w < 0 || h < 0) return;
        x += tx; y += ty;
        canvas.drawRoundRect(new RectF(x + 0.5f, y + 0.5f, x + w + 0.5f, y + h + 0.5f), aw / 2f, ah / 2f, line);
    }

    public void fillRoundRect(int x, int y, int w, int h, int aw, int ah) {
        if (w <= 0 || h <= 0) return;
        x += tx; y += ty;
        canvas.drawRoundRect(new RectF(x, y, x + w, y + h), aw / 2f, ah / 2f, fill);
    }

    public void drawArc(int x, int y, int w, int h, int startAngle, int arcAngle) {
        if (w < 0 || h < 0) return;
        x += tx; y += ty;
        canvas.drawArc(new RectF(x + 0.5f, y + 0.5f, x + w + 0.5f, y + h + 0.5f), -startAngle, -arcAngle, false, line);
    }

    public void fillArc(int x, int y, int w, int h, int startAngle, int arcAngle) {
        if (w <= 0 || h <= 0) return;
        x += tx; y += ty;
        canvas.drawArc(new RectF(x, y, x + w, y + h), -startAngle, -arcAngle, true, fill);
    }

    public void fillTriangle(int x1, int y1, int x2, int y2, int x3, int y3) {
        path.reset();
        path.moveTo(x1 + tx + 0.5f, y1 + ty + 0.5f);
        path.lineTo(x2 + tx + 0.5f, y2 + ty + 0.5f);
        path.lineTo(x3 + tx + 0.5f, y3 + ty + 0.5f);
        path.close();
        canvas.drawPath(path, fill);
        // los bordes tambien se pintan en MIDP
        drawLine(x1, y1, x2, y2);
        drawLine(x2, y2, x3, y3);
        drawLine(x3, y3, x1, y1);
    }

    // ---------------------------------------------------------------- texto

    private int textBaseline(int y, int anchor) {
        if ((anchor & BOTTOM) != 0) return y + ty - font.getDescent();
        if ((anchor & BASELINE) != 0) return y + ty;
        return y + ty + font.getBaselinePosition();
    }

    private float textLeft(int x, int anchor, float width) {
        if ((anchor & RIGHT) != 0) return x + tx - width;
        if ((anchor & HCENTER) != 0) return x + tx - width / 2f;
        return x + tx;
    }

    private void drawTextInternal(String s, int x, int y, int anchor) {
        Paint p = font.paint;
        p.setColor(color);
        float w = p.measureText(s);
        canvas.drawText(s, textLeft(x, anchor, w), textBaseline(y, anchor), p);
    }

    public void drawString(String str, int x, int y, int anchor) {
        if (str == null) throw new NullPointerException();
        drawTextInternal(str, x, y, anchor);
    }

    public void drawSubstring(String str, int offset, int len, int x, int y, int anchor) {
        if (offset < 0 || len < 0 || offset + len > str.length()) throw new StringIndexOutOfBoundsException();
        drawTextInternal(str.substring(offset, offset + len), x, y, anchor);
    }

    public void drawChar(char character, int x, int y, int anchor) {
        drawTextInternal(String.valueOf(character), x, y, anchor);
    }

    public void drawChars(char[] data, int offset, int length, int x, int y, int anchor) {
        if (offset < 0 || length < 0 || offset + length > data.length) throw new ArrayIndexOutOfBoundsException();
        drawTextInternal(new String(data, offset, length), x, y, anchor);
    }

    // ---------------------------------------------------------------- imagenes

    private int anchorX(int x, int anchor, int w) {
        if ((anchor & RIGHT) != 0) return x - w;
        if ((anchor & HCENTER) != 0) return x - w / 2;
        return x;
    }

    private int anchorY(int y, int anchor, int h) {
        if ((anchor & BOTTOM) != 0) return y - h;
        if ((anchor & VCENTER) != 0) return y - h / 2;
        return y;
    }

    public void drawImage(Image image, int x, int y, int anchor) {
        if (image == null) throw new NullPointerException();
        Bitmap b = image.getBitmap();
        int dx = anchorX(x, anchor, b.getWidth()) + tx;
        int dy = anchorY(y, anchor, b.getHeight()) + ty;
        canvas.drawBitmap(b, dx, dy, img);
    }

    public void drawRegion(Image src, int xSrc, int ySrc, int width, int height,
                           int transform, int xDest, int yDest, int anchor) {
        if (src == null) throw new NullPointerException();
        if (transform < 0 || transform > 7) throw new IllegalArgumentException();
        if (width <= 0 || height <= 0) return;
        Bitmap b = src.getBitmap();
        if (xSrc < 0 || ySrc < 0 || xSrc + width > b.getWidth() || ySrc + height > b.getHeight()) return;
        boolean swap = transform >= 4;
        int ow = swap ? height : width, oh = swap ? width : height;
        int dx = anchorX(xDest, anchor, ow) + tx;
        int dy = anchorY(yDest, anchor, oh) + ty;
        drawRegionOn(canvas, img, b, xSrc, ySrc, width, height, transform, dx, dy);
    }

    /** Dibuja una region de un bitmap con una de las 8 transformaciones MIDP. (dx,dy) = esquina sup. izq. de la salida. */
    static void drawRegionOn(Canvas c, Paint p, Bitmap b, int xs, int ys, int w, int h, int transform, int dx, int dy) {
        Rect s = new Rect(xs, ys, xs + w, ys + h);
        if (transform == 0) {
            c.drawBitmap(b, s, new Rect(dx, dy, dx + w, dy + h), p);
            return;
        }
        float a = 1, bb = 0, tx = 0, cc = 0, d = 1, ty = 0;
        switch (transform) {
            case 1: d = -1; ty = h; break;                          // espejo + 180
            case 2: a = -1; tx = w; break;                          // espejo
            case 3: a = -1; tx = w; d = -1; ty = h; break;          // 180
            case 4: a = 0; bb = 1; cc = 1; d = 0; break;            // espejo + 270
            case 5: a = 0; bb = -1; tx = h; cc = 1; d = 0; break;   // 90
            case 6: a = 0; bb = 1; cc = -1; d = 0; ty = w; break;   // 270
            case 7: a = 0; bb = -1; tx = h; cc = -1; d = 0; ty = w; break; // espejo + 90
            default: break;
        }
        Matrix m = new Matrix();
        m.setValues(new float[]{a, bb, tx, cc, d, ty, 0, 0, 1});
        int save = c.save();
        c.translate(dx, dy);
        c.concat(m);
        c.drawBitmap(b, s, new Rect(0, 0, w, h), p);
        c.restoreToCount(save);
    }

    public void drawRGB(int[] rgbData, int offset, int scanlength, int x, int y, int width, int height, boolean processAlpha) {
        if (rgbData == null) throw new NullPointerException();
        if (width <= 0 || height <= 0) return;
        if (scanlength == 0) scanlength = width;
        canvas.drawBitmap(rgbData, offset, scanlength, x + tx, y + ty, width, height, processAlpha, null);
    }

    public void copyArea(int xSrc, int ySrc, int width, int height, int xDest, int yDest, int anchor) {
        if (width <= 0 || height <= 0) return;
        int sx = xSrc + tx, sy = ySrc + ty;
        if (sx < 0 || sy < 0 || sx + width > bitmap.getWidth() || sy + height > bitmap.getHeight()) return;
        Bitmap tmp = Bitmap.createBitmap(bitmap, sx, sy, width, height);
        int dx = anchorX(xDest, anchor, width) + tx;
        int dy = anchorY(yDest, anchor, height) + ty;
        canvas.drawBitmap(tmp, dx, dy, null);
        tmp.recycle();
    }

    // ---------------------------------------------------------------- extensiones para Nokia DirectGraphics

    public void fillPolygonPts(int[] xs, int[] ys, int n) {
        path.reset();
        for (int i = 0; i < n; i++) {
            float px = xs[i] + tx + 0.5f, py = ys[i] + ty + 0.5f;
            if (i == 0) path.moveTo(px, py); else path.lineTo(px, py);
        }
        path.close();
        canvas.drawPath(path, fill);
    }

    public void drawPolygonPts(int[] xs, int[] ys, int n) {
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            drawLine(xs[i], ys[i], xs[j], ys[j]);
        }
    }
}
