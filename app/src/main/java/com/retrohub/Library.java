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
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Busca los juegos del tablet y recuerda favoritos, ocultos y cuando jugaste cada uno. */
final class Library {
    private static final String[] SNES_EXT = {"smc", "sfc", "swc", "fig"};
    private static final String[] GBA_EXT = {"gba", "agb"};

    private final Context ctx;
    private final Prefs prefs;
    // zips de Neo Geo encontrados por nombre (para buscar el original de un clon) y la BIOS
    private final Map<String, File> neoZips = new LinkedHashMap<String, File>();
    private File neoBios;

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
        neoZips.clear();
        neoBios = null;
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
                } else if (ext(name).equals("zip") && f.length() < 250L * 1024 * 1024) {
                    File zf = new File(key);
                    String base = NeoDb.base(name);
                    if (base.equals("neogeo")) {
                        if (neoBios == null) neoBios = zf;
                        continue;
                    }
                    Game g = fromZip(zf);
                    if (g != null) out.put(key, g);
                }
            } catch (Exception ignored) {
            }
        }
    }

    private Game fromZip(File f) {
        ZipFile z = null;
        try {
            NeoDb db = NeoDb.get(ctx);
            NeoDb.Entry named = db.byName(f.getName());
            if (named != null) {
                String b = NeoDb.base(f.getName());
                if (!neoZips.containsKey(b)) neoZips.put(b, f);
                return new Game(f, named);
            }
            z = new ZipFile(f);
            Set<String> names = new HashSet<String>();
            Set<Long> crcs = new HashSet<Long>();
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                int sys = systemOf(e.getName());
                if (sys >= 0) return new Game(f, sys, e.getName());
                names.add(e.getName().toLowerCase());
                long c = e.getCrc();
                if (c > 0) crcs.add(c);
            }
            // la BIOS de Neo Geo con otro nombre (trae sp-s2.sp1 o similares)
            if (((names.contains("sp-s2.sp1") || names.contains("sp-s.sp1") || names.contains("sp-u2.sp1"))
                    && names.contains("000-lo.lo"))
                    || (names.contains("neo-geo.rom") && names.contains("ng-lo.rom"))) {
                if (neoBios == null) neoBios = f;
                return null;
            }
            // un zip de Neo Geo con otro nombre: se reconoce por lo que trae adentro
            NeoDb.Entry e = db.byCrc(crcs);
            if (e != null) {
                neoZips.put(NeoDb.base(f.getName()), f);
                return new Game(f, e);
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
        if (g.system == Game.NEO) return prepareNeo(g);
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

    /** Carpeta de sistema del nucleo de Neo Geo, donde van la BIOS y el original de los clones. */
    File neoSystemDir() {
        File d = new File(new File(ctx.getFilesDir(), "system"), "fbneo");
        d.mkdirs();
        return d;
    }

    /**
     * Neo Geo necesita neogeo.zip (BIOS) y, si el juego es un clon, el zip del original.
     * Se copian a la carpeta del nucleo; el juego se carga directo del zip.
     */
    private File prepareNeo(Game g) throws Exception {
        File sys = neoSystemDir();
        File bios = new File(sys, "neogeo.zip");
        if (neoBios == null || !neoBios.exists()) {
            // el escaneo no corrio en este proceso: buscar al lado del juego
            File near = new File(g.file.getParentFile(), "neogeo.zip");
            if (near.exists()) neoBios = near;
        }
        if (neoBios != null && neoBios.exists()
                && (!bios.exists() || bios.lastModified() < neoBios.lastModified())) {
            installBios(neoBios, bios);
        }
        if (!bios.exists()) throw new Exception("Falta la BIOS de Neo Geo (neogeo.zip). Toca X Agregar y elige ese archivo, o ponlo en la misma carpeta que los juegos.");
        NeoDb.Entry e = NeoDb.get(ctx).games.get(g.neoId);
        if (e != null && e.parent.length() > 0) {
            File par = neoZips.get(e.parent);
            if (par == null) {
                File near = new File(g.file.getParentFile(), e.parent + ".zip");
                if (near.exists()) par = near;
            }
            File dst = new File(sys, e.parent + ".zip");
            if (par != null && (!dst.exists() || dst.length() != par.length())) {
                copy(new java.io.FileInputStream(par), dst);
            }
            if (!dst.exists() && (par == null || !par.exists())) {
                // tambien vale si esta junto al juego: el nucleo lo busca en esa carpeta
                if (!new File(g.file.getParentFile(), e.parent + ".zip").exists())
                    throw new Exception("Falta " + e.parent + ".zip (el juego original del que depende este)");
            }
        }
        return g.file;
    }

    /**
     * Deja la BIOS como la pide el nucleo. Si el zip trae los nombres antiguos (neo-geo.rom, ng-lo.rom,
     * ng-sfix.rom, ng-sm1.rom) se renombran a los actuales (sp-s2.sp1, 000-lo.lo, sfix.sfix, sm1.sm1).
     */
    private void installBios(File src, File dst) throws Exception {
        String[][] map = {{"neo-geo.rom", "sp-s2.sp1"}, {"ng-lo.rom", "000-lo.lo"},
                {"ng-sfix.rom", "sfix.sfix"}, {"ng-sm1.rom", "sm1.sm1"}};
        ZipFile z = new ZipFile(src);
        try {
            boolean legacy = false;
            for (String[] m : map) if (z.getEntry(m[0]) != null) legacy = true;
            if (!legacy) {
                copy(new java.io.FileInputStream(src), dst);
                return;
            }
            File tmp = new File(dst.getPath() + ".part");
            java.util.zip.ZipOutputStream zo = new java.util.zip.ZipOutputStream(new FileOutputStream(tmp));
            try {
                Enumeration<? extends ZipEntry> en = z.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    if (e.isDirectory()) continue;
                    String name = e.getName();
                    String lower = name.toLowerCase();
                    for (String[] m : map) if (lower.equals(m[0])) name = m[1];
                    java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                    InputStream in = z.getInputStream(e);
                    byte[] buf = new byte[32 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                    in.close();
                    byte[] data = bo.toByteArray();
                    // la tabla de zoom (000-lo.lo) mide 64 KB; si viene duplicada a 128 KB se deja una copia
                    if (name.equals("000-lo.lo") && data.length == 131072) {
                        boolean same = true;
                        for (int i = 0; i < 65536 && same; i++) same = data[i] == data[i + 65536];
                        if (same) data = java.util.Arrays.copyOf(data, 65536);
                    }
                    zo.putNextEntry(new ZipEntry(name));
                    zo.write(data);
                    zo.closeEntry();
                }
            } finally {
                zo.close();
            }
            if (dst.exists()) dst.delete();
            if (!tmp.renameTo(dst)) throw new Exception("No se pudo preparar la BIOS");
        } finally {
            z.close();
        }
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
