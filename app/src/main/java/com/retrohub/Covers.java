package com.retrohub;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.util.LruCache;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Caratulas. Orden: imagen propia o ya bajada (disco) -> busqueda en internet (si esta activada)
 * -> una caratula generada con el titulo, para que siempre haya algo que elegir.
 */
final class Covers {
    static final int W = 200, H = 280;
    private static final long MISS_DAYS = 7L * 24 * 3600 * 1000;

    interface Listener { void changed(); }
    interface Result { void done(boolean ok); }

    private final Settings settings;
    private final File dir;
    private final LruCache<String, Bitmap> real = new LruCache<String, Bitmap>(36);
    private final LruCache<String, Bitmap> fake = new LruCache<String, Bitmap>(36);
    private final Set<String> pending = new HashSet<String>();
    private final ExecutorService pool = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Listener listener;

    Covers(Context c, Settings settings) {
        this.settings = settings;
        dir = new File(c.getApplicationContext().getFilesDir(), "covers");
        dir.mkdirs();
    }

    void setListener(Listener l) { listener = l; }

    /** Devuelve ya una caratula (la real si esta lista, si no una generada) y pide la real en segundo plano. */
    /** Proporcion ancho/alto de la tarjeta: se adapta a la imagen (sin cargarla si aun no esta). */
    float aspect(Game g) {
        Bitmap b = real.get(g.id);
        float a = b == null ? (float) W / H : (float) b.getWidth() / b.getHeight();
        return Math.max(.55f, Math.min(1.5f, a));
    }

    Bitmap get(final Game g) {
        Bitmap b = real.get(g.id);
        if (b != null) return b;
        synchronized (pending) {
            if (pending.add(g.id)) {
                pool.execute(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            load(g);
                        } finally {
                            synchronized (pending) {
                                pending.remove(g.id);
                            }
                        }
                    }
                });
            }
        }
        Bitmap f = fake.get(g.id);
        if (f == null) {
            f = placeholder(g);
            fake.put(g.id, f);
        }
        return f;
    }

    boolean isReal(Game g) { return real.get(g.id) != null; }

    private File file(Game g) { return new File(dir, g.id + ".png"); }
    private File miss(Game g) { return new File(dir, g.id + ".miss"); }

    private void load(Game g) {
        File f = file(g);
        Bitmap b = f.exists() ? decode(f) : null;
        if (b == null && settings.onlineCovers()) {
            File m = miss(g);
            boolean recentMiss = m.exists() && System.currentTimeMillis() - m.lastModified() < MISS_DAYS;
            if (!recentMiss) {
                if (fetch(g)) b = decode(f);
                else try {
                    m.createNewFile();
                    m.setLastModified(System.currentTimeMillis());
                } catch (Exception ignored) {
                }
            }
        }
        if (b != null) {
            real.put(g.id, b);
            changed();
        }
    }

    /** "Buscar caratula en linea" a mano: ignora que antes no se haya encontrado. */
    void searchNow(final Game g, final Result cb) {
        pool.execute(new Runnable() {
            @Override
            public void run() {
                miss(g).delete();
                final boolean ok = fetch(g);
                if (ok) {
                    Bitmap b = decode(file(g));
                    if (b != null) real.put(g.id, b);
                }
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (cb != null) cb.done(ok);
                        if (ok) changed();
                    }
                });
            }
        });
    }

    /** Pone una imagen elegida por el usuario. */
    boolean setCustom(Game g, InputStream in) {
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[32 * 1024];
            int n, total = 0;
            while ((n = in.read(buf)) > 0 && total < 12 * 1024 * 1024) {
                bo.write(buf, 0, n);
                total += n;
            }
            byte[] data = bo.toByteArray();
            Bitmap b = decodeBytes(data);
            if (b == null) return false;
            save(g, b);
            miss(g).delete();
            real.put(g.id, b);
            changed();
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            try {
                in.close();
            } catch (Exception ignored) {
            }
        }
    }

    void clearCustom(Game g) {
        file(g).delete();
        real.remove(g.id);
        changed();
    }

    private void changed() {
        main.post(new Runnable() {
            @Override
            public void run() {
                if (listener != null) listener.changed();
            }
        });
    }

    // ---------- decodificar y guardar ----------

    private Bitmap decode(File f) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getPath(), o);
            o.inSampleSize = sample(o.outWidth, o.outHeight);
            o.inJustDecodeBounds = false;
            return BitmapFactory.decodeFile(f.getPath(), o);
        } catch (Throwable t) {
            return null;
        }
    }

    private Bitmap decodeBytes(byte[] data) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(data, 0, data.length, o);
            o.inSampleSize = sample(o.outWidth, o.outHeight);
            o.inJustDecodeBounds = false;
            return BitmapFactory.decodeByteArray(data, 0, data.length, o);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Una imagen de a lo mas ~2x el tamano de la tarjeta: sobra para la pantalla y cuida la memoria. */
    private static int sample(int w, int h) {
        int s = 1;
        while (w / (s * 2) >= W * 2 && h / (s * 2) >= H * 2) s *= 2;
        return s;
    }

    private void save(Game g, Bitmap b) throws Exception {
        FileOutputStream fo = new FileOutputStream(file(g));
        try {
            b.compress(Bitmap.CompressFormat.PNG, 100, fo);
        } finally {
            fo.close();
        }
    }

    // ---------- internet ----------

    private boolean fetch(Game g) {
        try {
            String sys = g.system == Game.SNES ? "Nintendo - Super Nintendo Entertainment System"
                    : g.system == Game.NEO ? "FBNeo - Arcade Games" : "Nintendo - Game Boy Advance";
            String name = g.rawName.replaceAll("[&*/:`<>?\\\\|\"]", "_");
            String[] kinds = g.system == Game.NEO
                    ? new String[]{"Named_Boxarts", "Named_Titles", "Named_Snaps"}
                    : new String[]{"Named_Boxarts"};
            for (String kind : kinds) {
                String path = enc(sys) + "/" + kind + "/" + enc(name) + ".png";
                byte[] data = download("http://thumbnails.libretro.com/" + path, 0);
                if (data == null) data = download("https://thumbnails.libretro.com/" + path, 0);
                if (data == null) continue;
                Bitmap b = decodeBytes(data);
                if (b == null) continue;
                save(g, b);
                return true;
            }
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    private static String enc(String s) throws Exception {
        return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
    }

    private byte[] download(String url, int hops) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(7000);
            c.setReadTimeout(9000);
            int code = c.getResponseCode();
            if (code >= 301 && code <= 307 && code != 304 && hops < 4) {
                String to = c.getHeaderField("Location");
                if (to == null) return null;
                return download(new URL(new URL(url), to).toString(), hops + 1);
            }
            if (code != 200) return null;
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16 * 1024];
            int n, total = 0;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
                total += n;
                if (total > 4 * 1024 * 1024) return null;
            }
            return bo.toByteArray();
        } catch (Throwable t) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    // ---------- caratula generada ----------

    private Bitmap placeholder(Game g) {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        int hue = (g.system == Game.SNES ? 250 : g.system == Game.NEO ? 350 : 215) + Math.abs(g.title.hashCode()) % 70;
        float[] top = {hue % 360, .50f, .62f};
        float[] bot = {hue % 360, .70f, .20f};
        p.setShader(new LinearGradient(0, 0, 0, H, Color.HSVToColor(top), Color.HSVToColor(bot),
                Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, p);
        p.setShader(null);

        // franja de la consola
        p.setColor(g.system == Game.SNES ? 0xFFC9C5D9 : 0xFF3A3F9E);
        c.drawRect(0, 0, W, 34, p);
        TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        tp.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        tp.setColor(g.system == Game.SNES ? 0xFF2B2B44 : 0xFFFFFFFF);
        tp.setTextSize(17);
        String sys = Game.SYSTEM_LONG[g.system].toUpperCase();
        c.drawText(sys, (W - tp.measureText(sys)) / 2f, 23, tp);

        // marco fino
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2);
        p.setColor(0x66FFFFFF);
        c.drawRect(9, 44, W - 9, H - 9, p);
        p.setStyle(Paint.Style.FILL);

        // titulo, lo mas grande que quepa
        tp.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        tp.setColor(0xFFFFFFFF);
        tp.setShadowLayer(3, 0, 2, 0xAA000000);
        int tw = W - 40;
        StaticLayout sl = null;
        for (float size = 30; size >= 14; size -= 2) {
            tp.setTextSize(size);
            sl = new StaticLayout(g.title, tp, tw, Layout.Alignment.ALIGN_CENTER, 1f, 0f, false);
            if (sl.getHeight() <= (H - 70) * 0.78f && sl.getLineCount() <= 6) break;
        }
        c.save();
        c.translate(20, 44 + (H - 44 - 9 - sl.getHeight()) / 2f);
        sl.draw(c);
        c.restore();
        return b;
    }
}
