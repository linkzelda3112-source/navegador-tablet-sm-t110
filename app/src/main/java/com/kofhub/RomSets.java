package com.kofhub;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Reconoce los .zip del usuario por el CRC de su contenido, no por el nombre.
 * Los CRC salen de las tablas de d_neogeo.cpp de FinalBurn Neo. No contiene datos del juego.
 */
final class RomSets {
    static final class Game {
        final String id, title;
        final long[] own;       // archivos propios de la version
        final boolean shared;   // ademas usa graficos y sonido de KOF 2002
        Game(String id, String title, boolean shared, long... own) {
            this.id = id; this.title = title; this.shared = shared; this.own = own;
        }
    }

    static final Game[] GAMES = {
        new Game("kf2k2mp", "KOF 2002 Magic Plus", true, 0xff7c6ec0L, 0x91584716L, 0x348d6f2cL),
        new Game("kf2k2mp2", "KOF 2002 Magic Plus II", true, 0x1016806cL, 0x432fdf53L, 0x446e74c5L),
        new Game("kf2k2mpl", "KOF 2002 Magic Plus (variante L)", true, 0xaba169feL, 0x29c0693eL, 0x327266b8L),
        new Game("kf2k2mp3", "KOF 2002 Magic Plus III", false, 0x0cdbe99cL, 0xde6ffd21L, 0x4d0c4e77L),
        new Game("kof2002", "KOF 2002 (original)", true, 0x9ede7323L),
    };

    /** Graficos, musica y voces de KOF 2002. */
    private static final long[] SHARED = {
        0x2b65a656L, 0xadf18983L, 0x875e9fd7L, 0x2da13947L, 0x61bd165dL, 0x03fdd1ebL,
        0x1a2749d8L, 0xab0bb549L, 0x85aaa632L, 0x15e8f3f5L, 0xda41d6f9L,
    };
    private static final long BIOS_MVS = 0x91b64be3L, BIOS_Z80 = 0x94416d67L,
            BIOS_FIX = 0xc2ea0cfdL, BIOS_AES = 0xd27a71f1L;

    static Set<Long> crcs(File zip) throws IOException {
        Set<Long> out = new HashSet<>();
        try (ZipFile z = new ZipFile(zip)) {
            for (Enumeration<? extends ZipEntry> e = z.entries(); e.hasMoreElements(); )
                out.add(e.nextElement().getCrc());
        }
        return out;
    }

    /** Nombres (sin .zip) con los que debe guardarse este archivo. Vacio = no reconocido. */
    static List<String> classify(Set<Long> c, String fileName) {
        List<String> out = new ArrayList<>();
        for (Game g : GAMES)
            if (c.contains(g.own[0])) out.add(g.id);
        // zip de KOF 2002 que solo trae graficos/sonido
        if (!out.contains("kof2002") && out.isEmpty() && c.contains(SHARED[0])) out.add("kof2002");
        if (c.contains(BIOS_Z80) || c.contains(BIOS_FIX) || c.contains(BIOS_MVS)) out.add("neogeo");
        if (out.isEmpty()) {
            // Otra revision del volcado: se respeta el nombre si es uno conocido
            String base = fileName.toLowerCase().replaceAll("( ?\\(\\d+\\))?\\.zip$", "");
            if (base.equals("neogeo")) out.add(base);
            for (Game g : GAMES)
                if (base.equals(g.id)) out.add(base);
        }
        return out;
    }

    private static Set<Long> all(File dir, String... names) {
        Set<Long> out = new HashSet<>();
        for (String n : names) {
            File f = new File(dir, n + ".zip");
            if (!f.exists()) continue;
            try { out.addAll(crcs(f)); } catch (IOException ignored) { }
        }
        return out;
    }

    /** Texto con lo que falta para jugar, o null si esta completo. */
    static String missing(File dir, Game g) {
        Set<Long> c = all(dir, g.id, "kof2002", "neogeo");
        List<String> out = new ArrayList<>();
        for (long crc : g.own)
            if (!c.contains(crc)) { out.add("archivos del juego (" + g.id + ".zip)"); break; }
        if (g.shared)
            for (long crc : SHARED)
                if (!c.contains(crc)) { out.add("graficos y sonido (kof2002.zip)"); break; }
        if (!c.contains(BIOS_MVS) || !c.contains(BIOS_Z80) || !c.contains(BIOS_FIX))
            out.add("BIOS (neogeo.zip)");
        return out.isEmpty() ? null : "Falta: " + String.join(", ", out);
    }

    static boolean hasConsoleBios(File dir) {
        return all(dir, "neogeo").contains(BIOS_AES);
    }
}
