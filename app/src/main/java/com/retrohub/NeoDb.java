package com.retrohub;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Catalogo de juegos de Neo Geo (nombre del zip, original del que depende, titulo y CRC de sus
 * archivos), el mismo de KOF Hub. No contiene datos de ningun juego.
 */
final class NeoDb {
    static final class Entry {
        final String id, parent, title;
        final long[] crcs;

        Entry(String id, String parent, String title, long[] crcs) {
            this.id = id;
            this.parent = parent;
            this.title = title;
            this.crcs = crcs;
        }

        /** Titulo sin la parte tecnica entre parentesis. */
        String name() {
            int i = title.indexOf(" (");
            return i > 0 ? title.substring(0, i) : title;
        }
    }

    // archivos de la BIOS: no sirven para reconocer un juego
    private static final long[] BIOS = {0x91b64be3L, 0x94416d67L, 0xc2ea0cfdL, 0xd27a71f1L};

    private static NeoDb instance;

    final Map<String, Entry> games = new LinkedHashMap<String, Entry>();

    private NeoDb(Context c) {
        try {
            InputStream in = c.getAssets().open("neogeo.tsv");
            BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"));
            try {
                for (String line; (line = r.readLine()) != null; ) {
                    String[] f = line.split("\t");
                    if (f.length < 4) continue;
                    String[] hex = f[3].split(",");
                    long[] crcs = new long[hex.length];
                    for (int i = 0; i < hex.length; i++) crcs[i] = Long.parseLong(hex[i], 16);
                    games.put(f[0], new Entry(f[0], f[1], f[2], crcs));
                }
            } finally {
                r.close();
            }
        } catch (Exception ignored) {
        }
    }

    static synchronized NeoDb get(Context c) {
        if (instance == null) instance = new NeoDb(c.getApplicationContext());
        return instance;
    }

    /** Nombre del zip (sin .zip ni " (1)") en minusculas. */
    static String base(String fileName) {
        return fileName.toLowerCase().replaceAll("( ?\\(\\d+\\))?\\.zip$", "");
    }

    Entry byName(String fileName) {
        return games.get(base(fileName));
    }

    /** Reconoce un zip con otro nombre por los CRC de lo que trae; null si no parece de Neo Geo. */
    Entry byCrc(Set<Long> have) {
        Set<Long> own = new HashSet<Long>(have);
        for (long b : BIOS) own.remove(b);
        Entry best = null;
        double bestScore = 0.6;
        for (Entry e : games.values()) {
            int n = 0;
            for (long c : e.crcs) if (own.contains(c)) n++;
            if (n == 0) continue;
            // gana el set mas completo; en empate, el original antes que un clon
            double score = (double) n / e.crcs.length + n * 1e-4 + (e.parent.length() == 0 ? 1e-5 : 0);
            if (score > bestScore) {
                bestScore = score;
                best = e;
            }
        }
        return best;
    }
}
