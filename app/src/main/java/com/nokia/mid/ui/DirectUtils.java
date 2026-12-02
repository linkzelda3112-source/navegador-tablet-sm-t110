package com.nokia.mid.ui;

import android.graphics.Bitmap;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;

public class DirectUtils {
    private DirectUtils() {}

    public static DirectGraphics getDirectGraphics(final Graphics g) {
        return new DirectGraphics() {
            private int argb = 0xFF000000;
            public void setARGBColor(int c) { argb = c; g.setColorARGB(c); }
            public int getAlphaComponent() { return argb >>> 24; }
            public int getNativePixelFormat() { return TYPE_INT_8888_ARGB; }

            public void drawImage(Image img, int x, int y, int anchor, int manip) {
                int t = 0;
                boolean fh = (manip & FLIP_HORIZONTAL) != 0, fv = (manip & FLIP_VERTICAL) != 0;
                int rot = manip & 0xFF;
                // combinacion de rotacion + espejos -> transformacion MIDP
                int base = rot == 90 ? 5 : rot == 180 ? 3 : rot == 270 ? 6 : 0;
                t = base;
                if (fh) t = mirror(t);
                if (fv) t = mirror(rotate180(t));
                g.drawRegion(img, 0, 0, img.getWidth(), img.getHeight(), t, x, y, anchor);
            }

            private int mirror(int t) {
                switch (t) { case 0: return 2; case 2: return 0; case 3: return 1; case 1: return 3;
                    case 5: return 4; case 4: return 5; case 6: return 7; default: return 6; }
            }
            private int rotate180(int t) {
                switch (t) { case 0: return 3; case 3: return 0; case 2: return 1; case 1: return 2;
                    case 5: return 6; case 6: return 5; case 4: return 7; default: return 4; }
            }

            public void drawPixels(int[] pixels, boolean transparency, int offset, int scanlength, int x, int y, int w, int h, int manip, int format) {
                g.drawRGB(pixels, offset, scanlength, x, y, w, h, transparency);
            }
            public void drawPolygon(int[] xs, int xo, int[] ys, int yo, int n, int c) {
                int[] a = new int[n], b = new int[n];
                System.arraycopy(xs, xo, a, 0, n); System.arraycopy(ys, yo, b, 0, n);
                int old = g.getColor(); g.setColorARGB(c); g.drawPolygonPts(a, b, n); g.setColor(old);
            }
            public void drawTriangle(int x1, int y1, int x2, int y2, int x3, int y3, int c) {
                drawPolygon(new int[]{x1, x2, x3}, 0, new int[]{y1, y2, y3}, 0, 3, c);
            }
            public void fillPolygon(int[] xs, int xo, int[] ys, int yo, int n, int c) {
                int[] a = new int[n], b = new int[n];
                System.arraycopy(xs, xo, a, 0, n); System.arraycopy(ys, yo, b, 0, n);
                int old = g.getColor(); g.setColorARGB(c); g.fillPolygonPts(a, b, n); g.setColor(old);
            }
            public void fillTriangle(int x1, int y1, int x2, int y2, int x3, int y3, int c) {
                fillPolygon(new int[]{x1, x2, x3}, 0, new int[]{y1, y2, y3}, 0, 3, c);
            }
            public void getPixels(int[] pixels, int offset, int scanlength, int x, int y, int w, int h, int format) {
                Bitmap b = g.getBitmap();
                b.getPixels(pixels, offset, scanlength, x + g.getTranslateX(), y + g.getTranslateY(), w, h);
            }
        };
    }

    public static Image createImage(int width, int height, int argbColor) {
        Image img = Image.createImage(width, height);
        Graphics g = img.getGraphics();
        g.getBitmap().eraseColor(argbColor);
        return img;
    }

    public static boolean isStarted() { return true; }
}
