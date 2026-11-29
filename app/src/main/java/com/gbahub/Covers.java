package com.gbahub;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Carátulas desde internet: usa el catálogo público libretro-thumbnails (GitHub) de Game Boy Advance.
 * Se descarga una sola vez la lista de nombres (queda guardada en el teléfono) y luego solo la imagen elegida.
 * Todo debe llamarse fuera del hilo de UI.
 */
final class Covers {
    private Covers() {}

    private static final String TREE = "https://api.github.com/repos/libretro-thumbnails/Nintendo_-_Game_Boy_Advance/git/trees/master?recursive=1";
    private static final String RAW = "https://raw.githubusercontent.com/libretro-thumbnails/Nintendo_-_Game_Boy_Advance/master/Named_Boxarts/";
    private static final String PREFIX = "Named_Boxarts/";
    private static final long INDEX_TTL = 30L * 24 * 3600 * 1000;
    private static final int MAX_PX = 640;

    private static List<String> cache;

    // ------------------------------------------------------------------ red

    static byte[] http(String url, int limit) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(12000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", "GBAHub/1.1 (Android)");
        c.setRequestProperty("Accept", "*/*");
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);
            try (InputStream in = c.getInputStream()) {
                return Library.readAll(in, limit);
            }
        } finally {
            c.disconnect();
        }
    }

    // ------------------------------------------------------------------ catálogo

    /** Lista de nombres de carátulas disponibles (guardada en caché 30 días). */
    static synchronized List<String> names(Context ctx) throws IOException {
        if (cache != null) return cache;
        File f = new File(ctx.getFilesDir(), "covers_index.txt");
        if (f.exists() && System.currentTimeMillis() - f.lastModified() < INDEX_TTL && f.length() > 1000) {
            try {
                cache = readLines(f);
                if (!cache.isEmpty()) return cache;
            } catch (IOException ignored) {
                // se vuelve a descargar
            }
        }
        List<String> out = new ArrayList<>();
        try {
            byte[] raw = http(TREE, 16 << 20);
            JSONArray tree = new JSONObject(new String(raw, StandardCharsets.UTF_8)).getJSONArray("tree");
            for (int i = 0; i < tree.length(); i++) {
                String p = tree.getJSONObject(i).optString("path", "");
                if (p.startsWith(PREFIX) && p.toLowerCase(Locale.ROOT).endsWith(".png")) {
                    out.add(p.substring(PREFIX.length(), p.length() - 4));
                }
            }
        } catch (org.json.JSONException e) {
            throw new IOException("Respuesta inesperada del servidor");
        }
        if (out.isEmpty()) {
            if (f.exists()) {
                cache = readLines(f); // mejor un catálogo viejo que ninguno
                return cache;
            }
            throw new IOException("Catálogo vacío");
        }
        StringBuilder sb = new StringBuilder();
        for (String s : out) sb.append(s).append('\n');
        try (FileOutputStream fo = new FileOutputStream(f)) {
            fo.write(sb.toString().getBytes(StandardCharsets.UTF_8));
        }
        cache = out;
        return out;
    }

    private static List<String> readLines(File f) throws IOException {
        List<String> out = new ArrayList<>();
        try (java.io.InputStream in = new java.io.FileInputStream(f)) {
            for (String s : new String(Library.readAll(in, 16 << 20), StandardCharsets.UTF_8).split("\n")) {
                if (!s.isEmpty()) out.add(s);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ búsqueda difusa

    private static String stripParens(String s) {
        return s.replaceAll("\\([^)]*\\)", " ").replaceAll("\\[[^]]*]", " ");
    }

    private static Set<String> tokens(String s) {
        Set<String> t = new HashSet<>();
        String n = java.text.Normalizer.normalize(stripParens(s).toLowerCase(Locale.ROOT), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace("&", " and ")
                .replaceAll("[^a-z0-9]+", " ").trim();
        for (String w : n.split(" ")) {
            if (w.isEmpty() || w.equals("the") || w.equals("a") || w.equals("of")) continue;
            t.add(w);
        }
        return t;
    }

    /** Mejores coincidencias para un título (por ejemplo «Super Mario Advance 2»), de mayor a menor parecido. */
    static List<String> search(List<String> names, String query, int limit, double minScore) {
        Set<String> q = tokens(query);
        List<String> out = new ArrayList<>();
        if (q.isEmpty()) return out;
        final List<double[]> scored = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            String n = names.get(i);
            Set<String> t = tokens(n);
            if (t.isEmpty()) continue;
            int inter = 0;
            for (String w : q) if (t.contains(w)) inter++;
            if (inter == 0) continue;
            double score = inter / (double) (q.size() + t.size() - inter);
            if (inter == q.size() && inter == t.size()) score += 0.15; // título idéntico
            String low = n.toLowerCase(Locale.ROOT);
            if (low.contains("(europe") || low.contains("(spain") || low.contains("(usa")) score += 0.03;
            if (low.contains("(beta") || low.contains("(proto") || low.contains("(demo") || low.contains("(sample")) score -= 0.05;
            if (score >= minScore) scored.add(new double[]{i, score});
        }
        scored.sort((a, b) -> Double.compare(b[1], a[1]));
        for (int i = 0; i < scored.size() && out.size() < limit; i++) out.add(names.get((int) scored.get(i)[0]));
        return out;
    }

    // ------------------------------------------------------------------ imágenes

    static String url(String name) {
        return RAW + Uri.encode(name) + ".png";
    }

    /** Descarga una carátula del catálogo (ya reducida a un tamaño razonable). */
    static Bitmap download(String name, int maxPx) throws IOException {
        byte[] raw = http(url(name), 8 << 20);
        Bitmap b = decode(raw, maxPx);
        if (b == null) throw new IOException("Imagen no válida");
        return b;
    }

    private static Bitmap decode(byte[] raw, int maxPx) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
        if (o.outWidth <= 0) return null;
        int sample = 1;
        while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= maxPx) sample *= 2;
        BitmapFactory.Options d = new BitmapFactory.Options();
        d.inSampleSize = sample;
        Bitmap b = BitmapFactory.decodeByteArray(raw, 0, raw.length, d);
        if (b == null) return null;
        int m = Math.max(b.getWidth(), b.getHeight());
        if (m > maxPx) {
            float k = maxPx / (float) m;
            Bitmap s = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)), Math.max(1, Math.round(b.getHeight() * k)), true);
            if (s != b) b.recycle();
            b = s;
        }
        return b;
    }

    /** Guarda la imagen como carátula del juego. */
    static void save(Context ctx, String id, Bitmap b) throws IOException {
        File f = Library.coverFile(ctx, id);
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream fo = new FileOutputStream(tmp)) {
            // fondo negro por si el PNG tiene transparencia
            Bitmap flat = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
            android.graphics.Canvas c = new android.graphics.Canvas(flat);
            c.drawColor(0xFF000000);
            c.drawBitmap(b, 0, 0, null);
            flat.compress(Bitmap.CompressFormat.JPEG, 90, fo);
            flat.recycle();
        }
        if (!tmp.renameTo(f)) throw new IOException("No se pudo guardar");
    }

    /** Usa una imagen de la galería como carátula. */
    static boolean importImage(Context ctx, String id, Uri uri) {
        try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
            if (in == null) return false;
            Bitmap b = decode(Library.readAll(in, 24 << 20), MAX_PX);
            if (b == null) return false;
            save(ctx, id, b);
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** Busca y guarda la mejor carátula de un nombre elegido a mano. */
    static void apply(Context ctx, String id, String catalogName) throws IOException {
        save(ctx, id, download(catalogName, MAX_PX));
    }

    /** Intenta poner carátula a todos los juegos que no tienen. Devuelve cuántas consiguió. */
    static int auto(Context ctx, List<Library.Game> games) throws IOException {
        List<String> names = names(ctx);
        int ok = 0;
        for (Library.Game g : games) {
            if (Library.coverFile(ctx, g.id).exists()) continue;
            List<String> r = search(names, g.name, 1, 0.55);
            if (r.isEmpty()) continue;
            try {
                apply(ctx, g.id, r.get(0));
                ok++;
            } catch (IOException ignored) {
                // se sigue con el resto
            }
        }
        return ok;
    }
}
