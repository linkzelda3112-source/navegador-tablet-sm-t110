package com.retrohub;

import java.io.File;

/** Un juego de la lista: un archivo ROM (o un .zip que trae una). */
final class Game {
    static final int SNES = 0, GBA = 1;
    static final String[] SYSTEM_NAME = {"SNES", "GBA"};
    static final String[] SYSTEM_LONG = {"Super Nintendo", "Game Boy Advance"};

    final File file;
    final int system;
    final String entry;      // nombre del archivo dentro del .zip (null si no es zip)
    final String id;
    final String title;      // para mostrar
    final String rawName;    // nombre del archivo sin extension
    final long size;

    Game(File file, int system, String entry) {
        this.file = file;
        this.system = system;
        this.entry = entry;
        this.id = Integer.toHexString(file.getAbsolutePath().hashCode());
        this.size = file.length();
        String n = file.getName();
        int dot = n.lastIndexOf('.');
        if (dot > 0) n = n.substring(0, dot);
        this.rawName = n;
        String t = n.replace('_', ' ').replaceAll("\\s*[\\(\\[][^\\)\\]]*[\\)\\]]", "").trim();
        this.title = t.length() == 0 ? n : t;
    }

    boolean zip() { return entry != null; }

    String systemName() { return SYSTEM_NAME[system]; }

    String coreLib() { return system == SNES ? "libsnes9x.so" : "libvba.so"; }
}
