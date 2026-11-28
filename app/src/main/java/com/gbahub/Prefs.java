package com.gbahub;

import android.content.Context;
import android.content.SharedPreferences;

/** Ajustes del usuario (se guardan en SharedPreferences). */
final class Prefs {
    private Prefs() {}

    static final String VOLUME = "volume";       // 0..100
    static final String SMOOTH = "smooth";       // filtro suave
    static final String HAPTIC = "haptic";       // vibración al tocar
    static final String PAD_SCALE = "padScale";  // 70..130 (%)
    static final String PAD_ALPHA = "padAlpha";  // 20..100 (%)
    static final String FPS = "showFps";
    static final String ORIENT = "orient";       // 0 automática, 1 horizontal, 2 vertical

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("gbahub", Context.MODE_PRIVATE);
    }

    static int getInt(Context c, String k, int def) {
        return sp(c).getInt(k, def);
    }

    static boolean getBool(Context c, String k, boolean def) {
        return sp(c).getBoolean(k, def);
    }

    static void putInt(Context c, String k, int v) {
        sp(c).edit().putInt(k, v).apply();
    }

    static void putBool(Context c, String k, boolean v) {
        sp(c).edit().putBoolean(k, v).apply();
    }
}
