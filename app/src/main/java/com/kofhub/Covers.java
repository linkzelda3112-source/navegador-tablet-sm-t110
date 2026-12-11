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
import java.util.function.Consumer;
import java.util.Map;
import java.util.List;
import java.util.HashMap;
import java.util.ArrayList;
import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashSet;
import java.util.Set;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Caratulas: imagen propia, descargada de libretro-thumbnails o dibujada por la app. */
final class Covers {
    static final int W = 300, H = 420, MIRROR = 130;
    static final String[] FIT = {"ADAPTADA", "RELLENAR", "ESTIRAR"};
    private static final int MAX_BYTES = 8 << 20;

    static final class Found {
        final String name, url;
        Bitmap thumb;
        Found(String name, String url) { this.name = name; this.url = url; }
    }
    private static final String SITE = "https://thumbnails.libretro.com/FBNeo%20-%20Arcade%20Games/";

    private final Context context;
    private final Library library;
    private final Runnable changed;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ExecutorService finder = Executors.newSingleThreadExecutor();
    private final Map<String, RectF> bounds = new HashMap<>();
    private final Map<String, List<String>> index = new HashMap<>();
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

    private File packFile(String id) {
        File dir = new File(context.getFilesDir(), "covers/pack");
        dir.mkdirs();
        return new File(dir, id + ".png");
    }

    /** La caratula del paquete importado para este juego (o su original); null si no hay. */
    private File packed(Library.Game g) {
        if (packFile(g.id).exists()) return packFile(g.id);
        return !g.parent.isEmpty() && packFile(g.parent).exists() ? packFile(g.parent) : null;
    }

    boolean inPack(Library.Game g) {
        return packed(g) != null;
    }

    /**
     * Importa un .zip con imagenes nombradas como los juegos (kof2002.png). Devuelve cuantas sirvieron.
     * Se llama fuera del hilo de la interfaz; despues hay que llamar a reload().
     */
    int importPack(Uri uri) throws IOException {
        int count = 0;
        try (InputStream raw = context.getContentResolver().openInputStream(uri);
             ZipInputStream zip = new ZipInputStream(raw)) {
            byte[] buf = new byte[1 << 15];
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                String name = e.getName().substring(e.getName().lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
                if (e.isDirectory() || !name.matches(".+\\.(png|jpe?g)")) continue;
                String id = name.substring(0, name.lastIndexOf('.'));
                if (!library.games.containsKey(id)) continue;    // solo nombres de juegos conocidos
                ByteArrayOutputStream data = new ByteArrayOutputStream();
                for (int n; (n = zip.read(buf)) > 0 && data.size() <= MAX_BYTES; ) data.write(buf, 0, n);
                if (data.size() > MAX_BYTES) continue;
                if (write(packFile(id), decode(data.toByteArray(), 1200))) count++;
            }
        }
        // El paquete sustituye a lo que se habia descargado antes
        for (Library.Game g : library.games.values())
            if (packed(g) != null) file(g.id).delete();
        return count;
    }

    /** Carpeta publica de Drive con las portadas; se revisa sola al abrir la app. */
    static final String DRIVE_FOLDER = "1-AmBHnmuZUzOdzIvFtogF3UPWokbpHzb";
    private volatile boolean syncing;

    private static String norm(String s, boolean keepNotes) {
        int dot = s.lastIndexOf('.');
        if (dot > 0 && s.length() - dot <= 5) s = s.substring(0, dot);
        if (!keepNotes) s = s.replaceAll("\\(.*?\\)", "");
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /** Baja de la carpeta las portadas de tus juegos que aun no tienen la del paquete. */
    void syncDrive() {
        if (syncing) return;
        syncing = true;
        finder.execute(() -> {
            int got = 0;
            try {
                String page = new String(bytes("https://drive.google.com/embeddedfolderview?id=" + DRIVE_FOLDER
                        + "#list", 4 << 20), "UTF-8");
                // Cada archivo: id="entry-<ID>" ... class="flip-entry-title">nombre<
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("id=\"entry-([\\w-]{20,})\"[\\s\\S]*?flip-entry-title\">([^<]+)<").matcher(page);
                // Primero coincide el nombre completo (con "(Magic Plus)"), luego sin la nota entre parentesis
                Map<String, Library.Game> exact = new HashMap<>(), loose = new HashMap<>();
                for (Library.Game g : library.installed(new File(context.getFilesDir(), "roms"))) {
                    exact.put(norm(g.title, true), g);
                    exact.put(norm(g.id, true), g);
                    if (!loose.containsKey(norm(g.title, false))) loose.put(norm(g.title, false), g);
                }
                Settings done = new Settings(context, "caratulas-drive.properties");
                while (m.find()) {
                    String driveId = m.group(1), name = android.text.Html.fromHtml(m.group(2)).toString();
                    Library.Game g = exact.get(norm(name, true));
                    if (g == null) g = loose.get(norm(name, false));
                    if (g == null || done.number(driveId, 0) == 1) continue;
                    try {
                        Bitmap art = fetch("https://drive.google.com/uc?export=download&id=" + driveId, 1200);
                        if (art == null || !write(packFile(g.id), art)) continue;
                        file(g.id).delete();
                        done.set(driveId, 1);
                        got++;
                    } catch (IOException | RuntimeException ignored) { }
                }
            } catch (IOException | RuntimeException ignored) {
                // sin internet o carpeta no disponible: se intenta en la proxima apertura
            }
            syncing = false;
            if (got > 0) main.post(this::reload);
        });
    }

    void reload() {
        cache.evictAll();
        changed.run();
    }

    /** Caratula con su reflejo debajo (W x H+MIRROR). */
    Bitmap get(Library.Game g) {
        Bitmap done = cache.get(g.id);
        if (done != null) return done;
        File own = file(g.id);
        File source = own.exists() || packed(g) == null ? own : packed(g);
        Bitmap art = BitmapFactory.decodeFile(source.getPath());
        done = compose(g, art);
        cache.put(g.id, done);
        if (art == null && tried.add(g.id)) download(g, false);
        return done;
    }

    /** Zona que ocupa la caratula dentro de la caja de W x H. */
    RectF bounds(String id) {
        RectF r = bounds.get(id);
        return r != null ? r : new RectF(0, 0, W, H);
    }

    int fit(String id) {
        return Math.floorMod(new Settings(context, "caratulas.properties").number(id, 0), FIT.length);
    }

    void nextFit(String id) {
        new Settings(context, "caratulas.properties").set(id, (fit(id) + 1) % FIT.length);
        forget(id);
    }

    private Bitmap compose(Library.Game g, Bitmap art) {
        Bitmap box = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(box);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        RectF area = new RectF(0, 0, W, H);
        if (art != null) {
            int mode = fit(g.id);
            float aw = art.getWidth(), ah = art.getHeight();
            if (mode == 0) {
                // La caja toma la forma de la imagen: sin recortes ni franjas
                float k = Math.min(W / aw, H / ah);
                area.set((W - aw * k) / 2, H - ah * k, (W + aw * k) / 2, H);
                c.drawBitmap(art, null, area, p);
            } else if (mode == 1) {
                float k = Math.max(W / aw, H / ah);
                c.drawBitmap(art, null, new RectF((W - aw * k) / 2, (H - ah * k) / 2,
                        (W + aw * k) / 2, (H + ah * k) / 2), p);
            } else {
                c.drawBitmap(art, null, area, p);
            }
            bounds.put(g.id, area);
            return mirrored(box);
        }
        bounds.put(g.id, area);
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

        {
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

        return mirrored(box);
    }

    private static Bitmap mirrored(Bitmap box) {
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

    /** Descarga una imagen (solo https, con limite de tamaño). */
    private static Bitmap fetch(String url, int maxSide) throws IOException {
        return decode(bytes(url, MAX_BYTES), maxSide);
    }

    private static Bitmap decode(byte[] data, int maxSide) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, o);
        o.inSampleSize = 1;
        while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > maxSide) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeByteArray(data, 0, data.length, o);
    }

    private static byte[] bytes(String url, int limit) throws IOException {
        if (!url.startsWith("https://")) throw new IOException("El enlace debe empezar con https://");
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        h.setConnectTimeout(8000);
        h.setReadTimeout(10000);
        h.setRequestProperty("User-Agent", "KOFHub/2.2");
        if (h.getResponseCode() != 200) throw new IOException("El sitio respondió " + h.getResponseCode());
        try (InputStream in = h.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[1 << 15];
            for (int n; (n = in.read(buf)) > 0; ) {
                out.write(buf, 0, n);
                if (out.size() > limit) throw new IOException("El archivo es demasiado grande");
            }
            return out.toByteArray();
        }
    }

    /** Busca por palabras en libretro-thumbnails y entrega miniaturas; null = sin conexion. */
    void search(String query, Consumer<List<Found>> done) {
        finder.execute(() -> {
            List<Found> out = new ArrayList<>();
            boolean reached = false;
            for (String folder : new String[] {"Named_Boxarts/", "Named_Titles/"}) {
                try {
                    List<String> names = index.get(folder);
                    if (names == null) {
                        names = Thumbnails.names(new String(bytes(SITE + folder, 6 << 20), "UTF-8"));
                        index.put(folder, names);
                    }
                    reached = true;
                    for (String name : Thumbnails.match(names, query, 12 - out.size()))
                        out.add(new Found(name, SITE + folder + Uri.encode(name) + ".png"));
                } catch (IOException ignored) { }
                if (out.size() >= 12) break;
            }
            for (Found f : out) {
                try { f.thumb = fetch(f.url, 240); } catch (IOException ignored) { }
            }
            List<Found> result = reached ? out : null;
            main.post(() -> done.accept(result));
        });
    }

    /** Pone como caratula la imagen de un enlace; done recibe null o el motivo del fallo. */
    void fromUrl(String id, String url, Consumer<String> done) {
        finder.execute(() -> {
            String error = null;
            try {
                if (!save(id, fetch(url, 1200))) error = "Ese enlace no es una imagen.";
            } catch (IOException | RuntimeException e) {
                error = e.getMessage() == null ? "No se pudo descargar." : e.getMessage();
            }
            String message = error;
            main.post(() -> {
                if (message == null) forget(id);
                done.accept(message);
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
        return write(file(id), art);
    }

    private boolean write(File dest, Bitmap art) throws IOException {
        if (art == null) return false;
        float k = Math.min(1f, 600f / Math.max(art.getWidth(), art.getHeight()));
        Bitmap small = Bitmap.createScaledBitmap(art, Math.max(1, Math.round(art.getWidth() * k)),
                Math.max(1, Math.round(art.getHeight() * k)), true);
        File tmp = new File(dest.getPath() + ".tmp");
        try (OutputStream out = new FileOutputStream(tmp)) {
            small.compress(Bitmap.CompressFormat.PNG, 100, out);
        }
        return tmp.renameTo(dest);
    }

    void delete(String id) {
        file(id).delete();
        tried.remove(id);
        cache.remove(id);
    }
}
