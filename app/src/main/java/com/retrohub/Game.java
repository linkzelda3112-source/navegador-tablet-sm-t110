package com.retrohub;

import java.io.File;

/** Un juego de la lista: un archivo ROM (o un .zip que trae una, o un set de Neo Geo). */
final class Game {
    static final int SNES = 0, GBA = 1, NEO = 2;
    static final String[] SYSTEM_NAME = {"SNES", "GBA", "NEO GEO"};
    static final String[] SYSTEM_LONG = {"Super Nintendo", "Game Boy Advance", "Neo Geo"};

    final File file;
    final int system;
    final String entry;      // nombre del archivo dentro del .zip (null si no es zip)
    final String neoId;      // nombre del set de Neo Geo (kof2002, kf2k2mp...), null si no es Neo Geo
    final String id;
    final String title;      // para mostrar
    final String rawName;    // nombre para buscar caratulas (archivo sin extension; en Neo Geo, el titulo completo)
    final long size;

    Game(File file, int system, String entry) {
        this.file = file;
        this.system = system;
        this.entry = entry;
        this.neoId = null;
        this.id = Integer.toHexString(file.getAbsolutePath().hashCode());
        this.size = file.length();
        String n = file.getName();
        int dot = n.lastIndexOf('.');
        if (dot > 0) n = n.substring(0, dot);
        this.rawName = n;
        String t = n.replace('_', ' ').replaceAll("\\s*[\\(\\[][^\\)\\]]*[\\)\\]]", "").trim();
        this.title = t.length() == 0 ? n : t;
    }

    /** Un set de Neo Geo reconocido en el catalogo. */
    Game(File file, NeoDb.Entry e) {
        this.file = file;
        this.system = NEO;
        this.entry = null;
        this.neoId = e.id;
        this.id = Integer.toHexString(file.getAbsolutePath().hashCode());
        this.size = file.length();
        this.rawName = e.title;
        this.title = e.name();
    }

    /** Los zip de SNES/GBA se sacan a la memoria interna; los de Neo Geo se leen tal cual. */
    boolean zip() { return entry != null; }

    String systemName() { return SYSTEM_NAME[system]; }

    /** Archivo del nucleo: SNES snes9x; GBA gpSP (rapido, compilador dinamico) o VBA; Neo Geo FinalBurn Neo. */
    String coreLib(int gbaCore) {
        if (system == SNES) return "libsnes9x.so";
        if (system == NEO) return "libfbneo.so";
        return gbaCore == 0 ? "libgpsp.so" : "libvba.so";
    }
}
