package com.gbahub;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Biblioteca de juegos: las ROM se copian a la carpeta privada de la app (no hace falta ningún permiso). */
final class Library {
    private Library() {}

    static final class Game {
        String id, name, sub, code;
        File rom;
        long size, last, playMs;
    }

    private static final int MAX_ROM = 0x2000000; // 32 MB, el máximo de un cartucho GBA

    // ------------------------------------------------------------------ rutas

    static File dir(Context c, String sub) {
        File d = new File(c.getFilesDir(), sub);
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        return d;
    }

    static File saveFile(Context c, Game g) {
        return new File(dir(c, "saves"), g.id + ".sav");
    }

    /** Ranura 0 = estado automático (para "Reanudar"); 1..3 = ranuras manuales. */
    static File stateFile(Context c, Game g, int slot) {
        return new File(dir(c, "states"), g.id + "." + slot + ".state");
    }

    static File thumbFile(Context c, String id) {
        return new File(dir(c, "thumbs"), id + ".png");
    }

    static File coverFile(Context c, String id) {
        return new File(dir(c, "covers"), id + ".jpg");
    }

    private static SharedPreferences meta(Context c) {
        return c.getSharedPreferences("library", Context.MODE_PRIVATE);
    }

    // ------------------------------------------------------------------ listado

    static List<Game> list(Context c) {
        List<Game> out = new ArrayList<>();
        File[] files = dir(c, "roms").listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.getName().toLowerCase(Locale.ROOT).endsWith(".gba")) out.add(make(c, f));
            }
        }
        Collections.sort(out, (a, b) -> a.last != b.last ? Long.compare(b.last, a.last) : a.name.compareToIgnoreCase(b.name));
        return out;
    }

    static Game find(Context c, String id) {
        if (id == null) return null;
        File f = new File(dir(c, "roms"), id + ".gba");
        return f.exists() ? make(c, f) : null;
    }

    private static Game make(Context c, File f) {
        Game g = new Game();
        String n = f.getName();
        g.id = n.substring(0, n.length() - 4);
        g.rom = f;
        g.size = f.length();
        // "Pokemon - Emerald (USA, Europe) [!]" -> título "Pokemon - Emerald", subtítulo "USA, Europe"
        String clean = g.id.replaceAll("\\s*[\\(\\[][^\\)\\]]*[\\)\\]]", "").trim();
        g.name = clean.isEmpty() ? g.id : clean;
        int a = g.id.indexOf('('), b = g.id.indexOf(')', a + 1);
        g.code = readCode(f);
        g.sub = (a >= 0 && b > a) ? g.id.substring(a + 1, b) : (g.code.isEmpty() ? "GBA" : g.code);
        SharedPreferences m = meta(c);
        g.last = m.getLong("last:" + g.id, 0);
        g.playMs = m.getLong("time:" + g.id, 0);
        return g;
    }

    private static String readCode(File f) {
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            byte[] b = new byte[4];
            r.seek(0xAC);
            r.readFully(b);
            StringBuilder sb = new StringBuilder();
            for (byte x : b) sb.append(x >= 32 && x < 127 ? (char) x : '?');
            return sb.toString();
        } catch (IOException e) {
            return "";
        }
    }

    static void touch(Context c, Game g, long playedMs) {
        SharedPreferences m = meta(c);
        m.edit().putLong("last:" + g.id, System.currentTimeMillis())
                .putLong("time:" + g.id, m.getLong("time:" + g.id, 0) + Math.max(0, playedMs)).apply();
    }

    static boolean hasState(Context c, Game g) {
        return stateFile(c, g, 0).exists();
    }

    static void deleteSaves(Context c, Game g) {
        //noinspection ResultOfMethodCallIgnored
        saveFile(c, g).delete();
        for (int i = 0; i <= 3; i++) {
            //noinspection ResultOfMethodCallIgnored
            stateFile(c, g, i).delete();
        }
    }

    static void delete(Context c, Game g) {
        deleteSaves(c, g);
        //noinspection ResultOfMethodCallIgnored
        g.rom.delete();
        //noinspection ResultOfMethodCallIgnored
        thumbFile(c, g.id).delete();
        //noinspection ResultOfMethodCallIgnored
        coverFile(c, g.id).delete();
        meta(c).edit().remove("last:" + g.id).remove("time:" + g.id).apply();
    }

    // ------------------------------------------------------------------ importación

    /** Copia las ROM elegidas (.gba, .agb o .zip con una ROM dentro). Devuelve cuántas se agregaron. Llamar fuera del hilo de UI. */
    static int importUris(Context c, List<Uri> uris) {
        int ok = 0;
        for (Uri u : uris) {
            try {
                if (importOne(c, u)) ok++;
            } catch (IOException | RuntimeException e) {
                // se omite el archivo dañado
            }
        }
        return ok;
    }

    /** Busca ROM dentro de una carpeta elegida con el selector del sistema (hasta 3 niveles). */
    static List<Uri> scanTree(Context c, Uri tree) {
        List<Uri> out = new ArrayList<>();
        try {
            walk(c, tree, DocumentsContract.getTreeDocumentId(tree), 0, out);
        } catch (RuntimeException e) {
            // carpeta no accesible
        }
        return out;
    }

    private static void walk(Context c, Uri tree, String docId, int depth, List<Uri> out) {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId);
        String[] cols = {DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE};
        List<String[]> dirs = new ArrayList<>();
        try (Cursor q = c.getContentResolver().query(children, cols, null, null, null)) {
            if (q == null) return;
            while (q.moveToNext()) {
                String id = q.getString(0), name = q.getString(1), mime = q.getString(2);
                if (DocumentsContract.Document.MIME_TYPE_DIR.equals(mime)) {
                    dirs.add(new String[]{id});
                } else if (name != null) {
                    String l = name.toLowerCase(Locale.ROOT);
                    if (l.endsWith(".gba") || l.endsWith(".agb") || l.endsWith(".zip")) {
                        out.add(DocumentsContract.buildDocumentUriUsingTree(tree, id));
                    }
                }
            }
        }
        if (depth < 3) for (String[] d : dirs) walk(c, tree, d[0], depth + 1, out);
    }

    private static boolean importOne(Context c, Uri u) throws IOException {
        String name = displayName(c, u);
        String low = name.toLowerCase(Locale.ROOT);
        byte[] data;
        try (InputStream in = c.getContentResolver().openInputStream(u)) {
            if (in == null) return false;
            data = readAll(in, low.endsWith(".zip") ? 80 << 20 : MAX_ROM);
        }
        if (low.endsWith(".zip")) {
            try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(data))) {
                ZipEntry e;
                while ((e = z.getNextEntry()) != null) {
                    String en = e.getName().toLowerCase(Locale.ROOT);
                    if (e.isDirectory() || !(en.endsWith(".gba") || en.endsWith(".agb") || en.endsWith(".bin"))) continue;
                    byte[] rom = readAll(z, MAX_ROM);
                    if (valid(rom)) {
                        write(c, baseName(e.getName()), rom);
                        return true;
                    }
                }
            }
            return false;
        }
        if (!valid(data)) return false;
        write(c, baseName(name), data);
        return true;
    }

    /** Agrega la ROM de autotest incluida en la app. */
    static boolean importAsset(Context c, String asset, String name) {
        try (InputStream in = c.getAssets().open(asset)) {
            write(c, name, readAll(in, MAX_ROM));
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private static void write(Context c, String base, byte[] rom) throws IOException {
        try (FileOutputStream o = new FileOutputStream(new File(dir(c, "roms"), base + ".gba"))) {
            o.write(rom);
        }
    }

    static boolean valid(byte[] rom) {
        return rom.length >= 0x200 && rom.length <= MAX_ROM && (rom[0xB2] & 0xFF) == 0x96;
    }

    private static String baseName(String path) {
        String n = path;
        int s = Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\'));
        if (s >= 0) n = n.substring(s + 1);
        int dot = n.lastIndexOf('.');
        if (dot > 0) n = n.substring(0, dot);
        n = n.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        return n.isEmpty() ? "juego" : n;
    }

    private static String displayName(Context c, Uri u) {
        try (Cursor q = c.getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (q != null && q.moveToFirst() && q.getString(0) != null) return q.getString(0);
        } catch (RuntimeException e) {
            // se usa el último segmento de la ruta
        }
        String p = u.getLastPathSegment();
        return p == null ? "juego.gba" : p;
    }

    static byte[] readAll(InputStream in, int limit) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream(1 << 20);
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) {
            bo.write(buf, 0, n);
            if (bo.size() > limit) throw new IOException("Archivo demasiado grande");
        }
        return bo.toByteArray();
    }
}
