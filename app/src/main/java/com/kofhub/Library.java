package com.kofhub;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Catalogo de juegos de Neo Geo que corre el nucleo. Los .zip del usuario se reconocen por
 * nombre o por el CRC de su contenido. No contiene datos de ningun juego.
 */
final class Library {
    static final class Game {
        final String id, parent, title;
        final long[] crcs;
        Game(String id, String parent, String title, long[] crcs) {
            this.id = id; this.parent = parent; this.title = title; this.crcs = crcs;
        }
        /** Titulo sin la parte tecnica entre parentesis. */
        String name() {
            int i = title.indexOf(" (");
            return i > 0 ? title.substring(0, i) : title;
        }
    }

    private static final long BIOS_MVS = 0x91b64be3L, BIOS_Z80 = 0x94416d67L,
            BIOS_FIX = 0xc2ea0cfdL, BIOS_AES = 0xd27a71f1L;

    final Map<String, Game> games = new LinkedHashMap<>();
    private final Map<String, Set<Long>> cache = new HashMap<>();

    Library(InputStream list) throws IOException {
        try (BufferedReader r = new BufferedReader(new InputStreamReader(list, StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null; ) {
                String[] f = line.split("\t");
                if (f.length < 4) continue;
                String[] hex = f[3].split(",");
                long[] crcs = new long[hex.length];
                for (int i = 0; i < hex.length; i++) crcs[i] = Long.parseLong(hex[i], 16);
                games.put(f[0], new Game(f[0], f[1], f[2], crcs));
            }
        }
    }

    static Set<Long> crcs(File zip) throws IOException {
        Set<Long> out = new HashSet<>();
        try (ZipFile z = new ZipFile(zip)) {
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); )
                out.add(e.nextElement().getCrc());
        }
        return out;
    }

    private static int count(Game g, Set<Long> have) {
        int n = 0;
        for (long c : g.crcs)
            if (have.contains(c)) n++;
        return n;
    }

    /** Nombres (sin .zip) con los que debe guardarse el archivo. Vacio = no reconocido. */
    List<String> classify(Set<Long> have, String fileName) {
        String base = fileName.toLowerCase().replaceAll("( ?\\(\\d+\\))?\\.zip$", "");
        List<String> out = new ArrayList<>();
        Game main = games.get(base);
        if (main == null && !base.equals("neogeo")) {
            double best = 0.15;
            // Los archivos de la BIOS no sirven para reconocer un juego
            Set<Long> own = new HashSet<>(have);
            own.remove(BIOS_MVS);
            own.remove(BIOS_Z80);
            own.remove(BIOS_FIX);
            own.remove(BIOS_AES);
            for (Game g : games.values()) {
                int n = count(g, own);
                if (n == 0) continue;
                // Gana el set mas completo; en empate, el original antes que un clon
                double score = (double) n / g.crcs.length + n * 1e-4 + (g.parent.isEmpty() ? 1e-5 : 0);
                if (score > best) {
                    best = score;
                    main = g;
                }
            }
        }
        if (main != null) {
            out.add(main.id);
            // Zip combinado: registra tambien las versiones que vienen completas dentro
            Set<Long> parentCrcs = new HashSet<>();
            for (long c : main.crcs) parentCrcs.add(c);
            for (Game g : games.values()) {
                if (!g.parent.equals(main.id)) continue;
                int own = 0, present = 0;
                for (long c : g.crcs) {
                    if (parentCrcs.contains(c)) continue;
                    own++;
                    if (have.contains(c)) present++;
                }
                if (own > 0 && own == present) out.add(g.id);
            }
        }
        if (base.equals("neogeo") || have.contains(BIOS_Z80) || have.contains(BIOS_FIX) || have.contains(BIOS_MVS))
            out.add("neogeo");
        return out;
    }

    private Set<Long> read(File dir, String name) {
        File f = new File(dir, name + ".zip");
        if (name.isEmpty() || !f.exists()) return new HashSet<>();
        String key = f.getPath() + ':' + f.length() + ':' + f.lastModified();
        synchronized (cache) {
            Set<Long> known = cache.get(key);
            if (known != null) return known;
        }
        Set<Long> found;
        try { found = crcs(f); } catch (IOException e) { found = new HashSet<>(); }
        synchronized (cache) { cache.put(key, found); }
        return found;
    }

    /** Texto con lo que falta para jugar, o null si esta completo. */
    String missing(File dir, Game g) {
        Set<Long> have = new HashSet<>(read(dir, g.id));
        have.addAll(read(dir, g.parent));
        Set<Long> bios = read(dir, "neogeo");
        have.addAll(bios);
        List<String> out = new ArrayList<>();
        if (count(g, have) < g.crcs.length) {
            boolean needsParent = !g.parent.isEmpty() && !new File(dir, g.parent + ".zip").exists();
            out.add(needsParent ? g.parent + ".zip" : "partes del juego (set incompleto o de otra versión)");
        }
        Set<Long> all = new HashSet<>(bios);
        all.addAll(read(dir, g.id));
        if (!all.contains(BIOS_MVS) || !all.contains(BIOS_Z80) || !all.contains(BIOS_FIX))
            out.add("BIOS (neogeo.zip)");
        return out.isEmpty() ? null : "Falta: " + String.join(" y ", out);
    }

    /** Juegos que hay en la carpeta. Oculta los originales que solo sirven de apoyo a un clon. */
    List<Game> installed(File dir) {
        List<Game> out = new ArrayList<>();
        Set<String> support = new HashSet<>();
        for (Game g : games.values())
            if (!g.parent.isEmpty() && new File(dir, g.id + ".zip").exists()) support.add(g.parent);
        for (Game g : games.values()) {
            if (!new File(dir, g.id + ".zip").exists()) continue;
            if (support.contains(g.id) && missing(dir, g) != null) continue;
            out.add(g);
        }
        out.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
        return out;
    }

    boolean hasConsoleBios(File dir) {
        return read(dir, "neogeo").contains(BIOS_AES);
    }
}
