package javax.microedition.lcdui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Rect;
import com.j2meplay.rt.RuntimeEnv;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

public class Image {
    private Bitmap bitmap;
    private final boolean mutable;

    Image(Bitmap bmp, boolean mutable) {
        this.bitmap = bmp;
        this.mutable = mutable;
    }

    /** Uso interno: bitmap real. */
    public Bitmap getBitmap() { return bitmap; }

    // ---------------------------------------------------------------- fabricas

    public static Image createImage(int width, int height) {
        if (width <= 0 || height <= 0) throw new IllegalArgumentException();
        Bitmap b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        b.eraseColor(0xFFFFFFFF); // las imagenes mutables empiezan en blanco
        return new Image(b, true);
    }

    public static Image createImage(String name) throws IOException {
        InputStream in = RuntimeEnv.openResource(name);
        if (in == null) throw new IOException("Recurso no encontrado: " + name);
        try {
            return createImage(in);
        } finally {
            try { in.close(); } catch (IOException ignored) {}
        }
    }

    public static Image createImage(InputStream stream) throws IOException {
        if (stream == null) throw new NullPointerException();
        ByteArrayOutputStream bos = new ByteArrayOutputStream(4096);
        byte[] buf = new byte[4096];
        int n;
        while ((n = stream.read(buf)) > 0) bos.write(buf, 0, n);
        byte[] data = bos.toByteArray();
        return createImage(data, 0, data.length);
    }

    public static Image createImage(byte[] imageData, int imageOffset, int imageLength) {
        if (imageData == null) throw new NullPointerException();
        if (imageOffset < 0 || imageLength < 0 || imageOffset + imageLength > imageData.length)
            throw new ArrayIndexOutOfBoundsException();
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        o.inDither = false;
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap b = BitmapFactory.decodeByteArray(imageData, imageOffset, imageLength, o);
        if (b == null) throw new IllegalArgumentException("Imagen no valida");
        if (b.getConfig() != Bitmap.Config.ARGB_8888) {
            Bitmap c = b.copy(Bitmap.Config.ARGB_8888, false);
            if (c != null) b = c;
        }
        return new Image(b, false);
    }

    public static Image createImage(Image source) {
        if (source == null) throw new NullPointerException();
        if (!source.mutable) return source;
        Bitmap c = source.bitmap.copy(Bitmap.Config.ARGB_8888, false);
        return new Image(c, false);
    }

    public static Image createImage(Image image, int x, int y, int width, int height, int transform) {
        if (image == null) throw new NullPointerException();
        if (width <= 0 || height <= 0 || x < 0 || y < 0
                || x + width > image.getWidth() || y + height > image.getHeight())
            throw new IllegalArgumentException();
        if (transform < 0 || transform > 7) throw new IllegalArgumentException();
        boolean swap = transform >= 4;
        int ow = swap ? height : width;
        int oh = swap ? width : height;
        Bitmap out = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Graphics.drawRegionOn(c, null, image.bitmap, x, y, width, height, transform, 0, 0);
        return new Image(out, false);
    }

    public static Image createRGBImage(int[] rgb, int width, int height, boolean processAlpha) {
        if (rgb == null) throw new NullPointerException();
        if (width <= 0 || height <= 0) throw new IllegalArgumentException();
        if (rgb.length < width * height) throw new ArrayIndexOutOfBoundsException();
        int[] px = rgb;
        if (!processAlpha) {
            px = new int[width * height];
            for (int i = 0; i < px.length; i++) px[i] = rgb[i] | 0xFF000000;
        }
        Bitmap b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        b.setPixels(px, 0, width, 0, 0, width, height);
        return new Image(b, false);
    }

    // ---------------------------------------------------------------- API

    public Graphics getGraphics() {
        if (!mutable) throw new IllegalStateException("Imagen inmutable");
        return new Graphics(this);
    }

    public boolean isMutable() { return mutable; }
    public int getWidth() { return bitmap.getWidth(); }
    public int getHeight() { return bitmap.getHeight(); }

    public void getRGB(int[] rgbData, int offset, int scanlength, int x, int y, int width, int height) {
        if (rgbData == null) throw new NullPointerException();
        if (width <= 0 || height <= 0) return;
        if (x < 0 || y < 0 || x + width > getWidth() || y + height > getHeight())
            throw new IllegalArgumentException();
        bitmap.getPixels(rgbData, offset, scanlength, x, y, width, height);
    }
}
