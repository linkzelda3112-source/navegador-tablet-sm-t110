package com.retrohub;

import android.content.Context;

/** Ajustes compartidos entre el launcher y el juego (que corre en otro proceso). */
final class Settings {
    static final String[] SCREEN = {"AJUSTAR", "ESTIRAR", "PÍXEL EXACTO"};
    static final String[] SIZE = {"PEQUEÑOS", "NORMALES", "GRANDES"};
    static final String[] GBA_CORE = {"RÁPIDO (gpSP)", "COMPATIBLE (VBA)"};
    static final String[] VOLUME = {"MUDO", "BAJO", "MEDIO", "ALTO", "MÁXIMO"};

    private final Prefs p;

    Settings(Context c) {
        p = new Prefs(c, "ajustes");
    }

    int screen() { return p.num("screen", 0); }
    boolean smooth() { return p.flag("smooth", true); }   // SI = la GPU escala la imagen (rapido)
    int gbaCore() { return p.num("gbacore", 0); }
    boolean frameskip() { return p.flag("frameskip", true); }
    int volume() { return p.num("volume", 4); }
    int size() { return p.num("size", 1); }
    boolean vibrate() { return p.flag("vibrate", true); }
    boolean onlineCovers() { return p.flag("online", true); }

    void cycleScreen() { p.set("screen", (screen() + 1) % SCREEN.length); }
    void toggleSmooth() { p.set("smooth", !smooth()); }
    void setGbaCore(int v) { p.set("gbacore", v); }
    void cycleGbaCore() { p.set("gbacore", (gbaCore() + 1) % GBA_CORE.length); }
    void toggleFrameskip() { p.set("frameskip", !frameskip()); }
    void cycleVolume() { p.set("volume", (volume() + 1) % VOLUME.length); }
    void cycleSize() { p.set("size", (size() + 1) % SIZE.length); }
    void toggleVibrate() { p.set("vibrate", !vibrate()); }
    void toggleOnline() { p.set("online", !onlineCovers()); }
}
