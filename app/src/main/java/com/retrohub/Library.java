package com.retrohub;

import android.content.Context;
import android.os.Environment;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Busca los juegos del tablet y recuerda favoritos, ocultos y cuando jugaste cada uno. */
final class Library {
    private static final String[] SNES_EXT = {"smc", "sfc", "swc", "fig"};
    private static final String[] GBA_EXT = {"gba", "agb"};

    private final Context ctx;
    private final Prefs prefs;

    Library(Context c) {
        ctx = c.getApplicationContext();
        prefs = new Prefs(ctx, "biblioteca");
    }

    File romsDir() {
        File d = new File(ctx.getFilesDir(), "roms");
        d.mkdirs();
        return d;
    }

    static String ext(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase();
    }

    /** SNES, GBA o -1 si el nombre no es de un juego compatible. */
    static int systemOf(String name) {
        String e = ext(name);
        for (String s : SNES_EXT) if (s.equals(e)) return Game.SNES;
        for (String s : GBA_EXT) if (s.equals(e)) return Game.GBA;
        return -1;
    }

    // ---------- favoritos, ocultos, ultimo juego ----------

    boolean favorite(Game g) { return prefs.inSet("fav", g.id); }
    void setFavorite(Game g, boolean on) { prefs.setMember("fav", g.id, on); }
    void hide(Game g) { prefs.setMember("hidden", g.id, true); }
    long lastPlayed(Game g) { return prefs.lng("last_" + g.id, 0); }
    void played(Game g) { prefs.set("last_" + g.id, System.currentTimeMillis()); }

    // ---------- busqueda ----------

    List<Game> scan() {
        Map<String, Game> found = new LinkedHashMap<String, Game>();
        List<File> roots = new ArrayList<File>();
        roots.add(romsDir());
        roots.add(Environment.getExternalStorageDirectory());
        String[] extra = {"/storage/extSdCard", "/storage/sdcard1", "/mnt/extSdCard",
                "/mnt/sdcard/external_sd", "/storage/usbdisk"};
        for (String s : extra) roots.add(new File(s));
        for (File r : roots) walk(r, 0, found);

        List<Game> list = new ArrayList<Game>();
        for (Game g : found.values()) if (!prefs.inSet("hidden", g.id)) list.add(g);
        Collections.sort(list, new Comparator<Game>() {
            @Override
            public int compare(Game a, Game b) {
                long ta = lastPlayed(a), tb = lastPlayed(b);
                if (ta != tb) return ta < tb ? 1 : -1;
                return a.title.compareToIgnoreCase(b.title);
            }
        });
        return list;
    }

    private void walk(File dir, int depth, Map<String, Game> out) {
        if (dir == null || depth > 5 || !dir.isDirectory()) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            String name = f.getName();
            if (f.isDirectory()) {
                if (name.startsWith(".") || name.equals("Android") || name.equals("LOST.DIR")
                        || name.equals("zipcache")) continue;
                walk(f, depth + 1, out);
                continue;
            }
            if (f.length() == 0) continue;
            try {
                String key = f.getCanonicalPath();
                if (out.containsKey(key)) continue;
                int sys = systemOf(name);
                if (sys >= 0) {
                    out.put(key, new Game(new File(key), sys, null));
                } else if (ext(name).equals("zip") && f.length() < 80L * 1024 * 1024) {
                    Game g = fromZip(new File(key));
                    if (g != null) out.put(key, g);
                }
            } catch (Exception ignored) {
            }
        }
    }

    private Game fromZip(File f) {
        ZipFile z = null;
        try {
            z = new ZipFile(f);
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                int sys = systemOf(e.getName());
                if (sys >= 0) return new Game(f, sys, e.getName());
            }
        } catch (Exception ignored) {
        } finally {
            try {
                if (z != null) z.close();
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    /** El archivo ROM listo para el nucleo; si viene en .zip se saca a la memoria interna. */
    File romFile(Game g) throws Exception {
        if (!g.zip()) return g.file;
        File dir = new File(ctx.getFilesDir(), "zipcache");
        dir.mkdirs();
        File out = new File(dir, g.id + "." + ext(g.entry));
        if (out.exists() && out.length() > 0) return out;
        ZipFile z = new ZipFile(g.file);
        try {
            ZipEntry e = z.getEntry(g.entry);
            if (e == null) throw new Exception("El zip no trae el juego");
            copy(z.getInputStream(e), out);
        } finally {
            z.close();
        }
        return out;
    }

    /** Copia un juego elegido con el selector de archivos a la carpeta propia de la app. */
    File importRom(InputStream in, String name) throws Exception {
        File out = new File(romsDir(), name.replaceAll("[\\\\/:*?\"<>|]", "_"));
        copy(in, out);
        return out;
    }

    static void copy(InputStream in, File out) throws Exception {
        File tmp = new File(out.getPath() + ".part");
        OutputStream os = new FileOutputStream(tmp);
        try {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
        } finally {
            os.close();
            in.close();
        }
        if (out.exists()) out.delete();
        if (!tmp.renameTo(out)) throw new Exception("No se pudo guardar el archivo");
    }
}
