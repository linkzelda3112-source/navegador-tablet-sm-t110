package com.retrohub;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

/** Un archivo de preferencias con atajos. */
final class Prefs {
    private final SharedPreferences sp;

    Prefs(Context c, String name) {
        sp = c.getSharedPreferences(name, Context.MODE_PRIVATE);
    }

    boolean flag(String k, boolean d) { return sp.getBoolean(k, d); }
    int num(String k, int d) { return sp.getInt(k, d); }
    long lng(String k, long d) { return sp.getLong(k, d); }

    void set(String k, boolean v) { sp.edit().putBoolean(k, v).commit(); }
    void set(String k, int v) { sp.edit().putInt(k, v).commit(); }
    void set(String k, long v) { sp.edit().putLong(k, v).commit(); }

    boolean inSet(String set, String item) {
        return sp.getStringSet(set, new HashSet<String>()).contains(item);
    }

    void setMember(String set, String item, boolean on) {
        Set<String> s = new HashSet<String>(sp.getStringSet(set, new HashSet<String>()));
        if (on) s.add(item); else s.remove(item);
        sp.edit().putStringSet(set, s).commit();
    }
}
