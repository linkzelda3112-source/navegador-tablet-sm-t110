package com.j2meplay.rt;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Properties;

/** Ajustes por juego, guardados en un archivo propio (se leen frescos en cada proceso). */
public final class GameSettings {
    public static final int SCALE_FIT = 0, SCALE_INTEGER = 1, SCALE_STRETCH = 2;
    public static final int ORI_AUTO = 0, ORI_PORTRAIT = 1, ORI_LANDSCAPE = 2, ORI_SENSOR = 3;
    public static final int DIAG_TWO_ARROWS = 0, DIAG_NUMERIC = 1;

    public int width = 240, height = 320;
    public int scaleMode = SCALE_FIT;
    public boolean smooth = true;
    public boolean showKeypad = true;
    public int keypadSize = 100;      // %
    public int keypadAlpha = 55;      // %
    public boolean leftHanded = false;
    public boolean haptics = true;
    public int diagMode = DIAG_TWO_ARROWS;
    public boolean sound = true;
    public boolean vibration = true;
    public boolean keyRepeat = true;
    public boolean touchToPointer = true;
    public boolean showFps = false;
    public int orientation = ORI_AUTO;
    public int fpsCap = 60;
    public String platform = "SonyEricssonK800i/R1JG";
    public String locale = "en-US";
    // teclas de los 4 botones de accion (codigo MIDP)
    public int keyA = 49;   // 1
    public int keyB = 51;   // 3
    public int keyC = 55;   // 7
    public int keyD = 57;   // 9

    private final File file;

    public GameSettings(File file) { this.file = file; }

    public static GameSettings load(GameInfo g) {
        GameSettings s = new GameSettings(g.settingsFile());
        Properties p = new Properties();
        if (g.settingsFile().exists()) {
            try {
                FileInputStream in = new FileInputStream(g.settingsFile());
                try { p.load(in); } finally { in.close(); }
            } catch (IOException ignored) {}
        }
        s.width = geti(p, "width", s.width);
        s.height = geti(p, "height", s.height);
        s.scaleMode = geti(p, "scaleMode", s.scaleMode);
        s.smooth = getb(p, "smooth", s.smooth);
        s.showKeypad = getb(p, "showKeypad", s.showKeypad);
        s.keypadSize = geti(p, "keypadSize", s.keypadSize);
        s.keypadAlpha = geti(p, "keypadAlpha", s.keypadAlpha);
        s.leftHanded = getb(p, "leftHanded", s.leftHanded);
        s.haptics = getb(p, "haptics", s.haptics);
        s.diagMode = geti(p, "diagMode", s.diagMode);
        s.sound = getb(p, "sound", s.sound);
        s.vibration = getb(p, "vibration", s.vibration);
        s.keyRepeat = getb(p, "keyRepeat", s.keyRepeat);
        s.touchToPointer = getb(p, "touchToPointer", s.touchToPointer);
        s.showFps = getb(p, "showFps", s.showFps);
        s.orientation = geti(p, "orientation", s.orientation);
        s.fpsCap = geti(p, "fpsCap", s.fpsCap);
        s.platform = p.getProperty("platform", guessPlatform(g));
        s.locale = p.getProperty("locale", s.locale);
        s.keyA = geti(p, "keyA", s.keyA);
        s.keyB = geti(p, "keyB", s.keyB);
        s.keyC = geti(p, "keyC", s.keyC);
        s.keyD = geti(p, "keyD", s.keyD);
        return s;
    }

    private static String guessPlatform(GameInfo g) {
        String n = (g.jarFileName == null ? "" : g.jarFileName).toLowerCase();
        if (n.contains("sonyericsson") || n.contains("k800")) return "SonyEricssonK800i/R1JG";
        if (n.contains("nokia")) return "Nokia6230i";
        if (n.contains("samsung")) return "SAMSUNG-SGH-D900";
        if (n.contains("motorola")) return "MotoV3";
        return "SonyEricssonK800i/R1JG";
    }

    private static int geti(Properties p, String k, int d) {
        try { return Integer.parseInt(p.getProperty(k, String.valueOf(d)).trim()); } catch (Exception e) { return d; }
    }
    private static boolean getb(Properties p, String k, boolean d) {
        String v = p.getProperty(k);
        return v == null ? d : "true".equalsIgnoreCase(v.trim());
    }

    public void save() {
        Properties p = new Properties();
        p.setProperty("width", String.valueOf(width));
        p.setProperty("height", String.valueOf(height));
        p.setProperty("scaleMode", String.valueOf(scaleMode));
        p.setProperty("smooth", String.valueOf(smooth));
        p.setProperty("showKeypad", String.valueOf(showKeypad));
        p.setProperty("keypadSize", String.valueOf(keypadSize));
        p.setProperty("keypadAlpha", String.valueOf(keypadAlpha));
        p.setProperty("leftHanded", String.valueOf(leftHanded));
        p.setProperty("haptics", String.valueOf(haptics));
        p.setProperty("diagMode", String.valueOf(diagMode));
        p.setProperty("sound", String.valueOf(sound));
        p.setProperty("vibration", String.valueOf(vibration));
        p.setProperty("keyRepeat", String.valueOf(keyRepeat));
        p.setProperty("touchToPointer", String.valueOf(touchToPointer));
        p.setProperty("showFps", String.valueOf(showFps));
        p.setProperty("orientation", String.valueOf(orientation));
        p.setProperty("fpsCap", String.valueOf(fpsCap));
        p.setProperty("platform", platform);
        p.setProperty("locale", locale);
        p.setProperty("keyA", String.valueOf(keyA));
        p.setProperty("keyB", String.valueOf(keyB));
        p.setProperty("keyC", String.valueOf(keyC));
        p.setProperty("keyD", String.valueOf(keyD));
        try {
            FileOutputStream out = new FileOutputStream(file);
            try { p.store(out, null); } finally { out.close(); }
        } catch (IOException e) {
            GameLog.error("No se pudieron guardar los ajustes", e);
        }
    }

    /** Nombre legible de un codigo de tecla MIDP. */
    public static String keyLabel(int code) {
        switch (code) {
            case -1: return "↑";
            case -2: return "↓";
            case -3: return "←";
            case -4: return "→";
            case -5: return "OK";
            case -6: return "S1";
            case -7: return "S2";
            case 42: return "*";
            case 35: return "#";
            default: return code >= 48 && code <= 57 ? String.valueOf((char) code) : "?";
        }
    }
}
