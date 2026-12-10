package com.kofhub;

import android.content.Context;
import java.util.ArrayList;
import java.util.List;

/** Tu nombre y el historial contra cada rival (guardado en este telefono). */
final class Profile {
    static final class Rival {
        final String name;
        final int wins, losses;
        Rival(String name, int wins, int losses) {
            this.name = name; this.wins = wins; this.losses = losses;
        }
    }

    private final Settings data;

    Profile(Context context) {
        data = new Settings(context, "perfil.properties");
    }

    String name() { return data.get("name", ""); }

    void rename(String name) { data.set("name", clean(name)); }

    static String clean(String name) {
        String s = name.replaceAll("[\\p{Cntrl}]", " ").trim();
        return s.length() > 16 ? s.substring(0, 16).trim() : s;
    }

    Rival rival(String name) {
        String[] f = data.get("vs." + name, "0,0").split(",");
        try {
            return new Rival(name, Integer.parseInt(f[0]), Integer.parseInt(f[1]));
        } catch (RuntimeException e) {
            return new Rival(name, 0, 0);
        }
    }

    void record(String rival, boolean won) {
        Rival r = rival(rival);
        data.set("vs." + rival, (r.wins + (won ? 1 : 0)) + "," + (r.losses + (won ? 0 : 1)));
    }

    /** Rivales, primero con quien mas has jugado. */
    List<Rival> rivals() {
        List<Rival> out = new ArrayList<>();
        for (String key : data.keys())
            if (key.startsWith("vs.")) out.add(rival(key.substring(3)));
        out.sort((a, b) -> (b.wins + b.losses) - (a.wins + a.losses));
        return out;
    }
}
