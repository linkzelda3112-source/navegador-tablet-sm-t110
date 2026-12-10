package com.kofhub;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Caratulas: imagen propia, descargada de libretro-thumbnails o dibujada por la app. */
final class Covers {
    static final int W = 300, H = 420, MIRROR = 130;
    private static final String SITE = "https://thumbnails.libretro.com/FBNeo%20-%20Arcade%20Games/";

    private final Context context;
    private final Library library;
    private final Runnable changed;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Set<String> tried = new HashSet<>();
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(24 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getByteCount() / 1024; }
    };

    Covers(Context context, Library library, Runnable changed) {
        this.context = context;
        this.library = library;
        this.changed = changed;
    }

    private File file(String id) {
        File dir = new File(context.getFilesDir(), "covers");
        dir.mkdirs();
        return new File(dir, id + ".png");
    }

    /** Caratula con su reflejo debajo (W x H+MIRROR). */
    Bitmap get(Library.Game g) {
        Bitmap done = cache.get(g.id);
        if (done != null) return done;
        Bitmap art = BitmapFactory.decodeFile(file(g.id).getPath());
        done = compose(g, art);
        cache.put(g.id, done);
        if (art == null && tried.add(g.id)) download(g, false);
        return done;
    }

    private Bitmap compose(Library.Game g, Bitmap art) {
        Bitmap box = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(box);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        int hue = Math.floorMod((g.parent.isEmpty() ? g.id : g.parent).hashCode(), 360);
        int color = android.graphics.Color.HSVToColor(new float[] {hue, .75f, .55f});
        p.setShader(new LinearGradient(0, 0, W, H, color, 0xFF120C2B, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, p);
        p.setShader(null);
        // Franja superior de la caja
        p.setColor(0xFFF4F1FF);
        c.drawRect(0, 0, W, 46, p);
        p.setColor(0xFF2A1F63);
        p.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC));
        p.setTextSize(24);
        p.setTextAlign(Paint.Align.CENTER);
        c.drawText("KOF HUB · ARCADE", W / 2f, 32, p);

        if (art != null) {
            // La imagen entera, sin recortarla; un fondo ampliado rellena los huecos
            float fill = Math.max((float) W / art.getWidth(), (H - 46f) / art.getHeight());
            float fit = Math.min((float) W / art.getWidth(), (H - 46f) / art.getHeight());
            c.save();
            c.clipRect(0, 46, W, H);
            p.setAlpha(90);
            c.drawBitmap(art, null, centered(art, fill), p);
            p.setAlpha(255);
            c.drawBitmap(art, null, centered(art, fit), p);
            c.restore();
        } else {
            p.setColor(0xFFFFFFFF);
            p.setTextSize(38);
            p.setShadowLayer(6, 3, 3, 0xFF000000);
            String line = "";
            float y = 140;
            for (String word : g.name().split(" ")) {
                String next = line.isEmpty() ? word : line + " " + word;
                if (!line.isEmpty() && p.measureText(next) > W - 30) {
                    c.drawText(line, W / 2f, y, p);
                    y += 44;
                    line = word;
                } else {
                    line = next;
                }
            }
            c.drawText(line, W / 2f, y, p);
            p.clearShadowLayer();
            p.setTextSize(20);
            p.setColor(0xC0FFFFFF);
            c.drawText(g.id, W / 2f, H - 24, p);
        }

        Bitmap out = Bitmap.createBitmap(W, H + MIRROR, Bitmap.Config.ARGB_8888);
        Canvas o = new Canvas(out);
        o.drawBitmap(box, 0, 0, null);
        o.save();
        o.translate(0, H * 2 + 4);
        o.scale(1, -1);
        o.drawBitmap(box, 0, 0, null);
        o.restore();
        Paint fade = new Paint();
        fade.setShader(new LinearGradient(0, H, 0, H + MIRROR, 0x70FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        fade.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        o.drawRect(0, H, W, H + MIRROR, fade);
        return out;
    }

    private static RectF centered(Bitmap art, float k) {
        float w = art.getWidth() * k, h = art.getHeight() * k;
        float x = (W - w) / 2, y = 46 + (H - 46 - h) / 2;
        return new RectF(x, y, x + w, y + h);
    }

    private void forget(String id) {
        cache.remove(id);
        changed.run();
    }

    /** Busca la caratula en linea; con aviso = true informa si no la encuentra. */
    void download(Library.Game g, boolean report) {
        worker.execute(() -> {
            boolean ok = false;
            Library.Game parent = library.games.get(g.parent);
            String[] titles = parent == null ? new String[] {g.title} : new String[] {g.title, parent.title};
            search:
            for (String folder : new String[] {"Named_Boxarts/", "Named_Titles/", "Named_Snaps/"}) {
                for (String title : titles) {
                    String name = title.replaceAll("[&*/:`<>?\\\\|\"]", "_");
                    String url = SITE + folder + Uri.encode(name) + ".png";
                    try {
                        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
                        h.setConnectTimeout(6000);
                        h.setReadTimeout(8000);
                        if (h.getResponseCode() != 200) continue;
                        try (InputStream in = h.getInputStream()) {
                            if (save(g.id, BitmapFactory.decodeStream(in))) {
                                ok = true;
                                break search;
                            }
                        }
                    } catch (IOException e) {
                        break search;                         // sin internet
                    }
                }
            }
            final boolean found = ok;
            main.post(() -> {
                if (found) forget(g.id);
                if (report) android.widget.Toast.makeText(context,
                        found ? "Carátula descargada" : "No encontré carátula en línea",
                        android.widget.Toast.LENGTH_SHORT).show();
            });
        });
    }

    /** Usa una imagen elegida del telefono. */
    boolean set(String id, Uri uri) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try {
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, o);
            }
            o.inSampleSize = 1;
            while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 1200) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                if (!save(id, BitmapFactory.decodeStream(in, null, o))) return false;
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
        forget(id);
        return true;
    }

    private boolean save(String id, Bitmap art) throws IOException {
        if (art == null) return false;
        float k = Math.min(1f, 600f / Math.max(art.getWidth(), art.getHeight()));
        Bitmap small = Bitmap.createScaledBitmap(art, Math.max(1, Math.round(art.getWidth() * k)),
                Math.max(1, Math.round(art.getHeight() * k)), true);
        File tmp = new File(file(id).getPath() + ".tmp");
        try (OutputStream out = new FileOutputStream(tmp)) {
            small.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        return tmp.renameTo(file(id));
    }

    void delete(String id) {
        file(id).delete();
        tried.remove(id);
        cache.remove(id);
    }
}
