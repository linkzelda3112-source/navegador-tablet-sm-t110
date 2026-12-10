package com.kofhub;

import android.content.Context;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Properties;

/**
 * Ajustes en un archivo propio: el menu corre en un proceso y el juego en otro, y las
 * SharedPreferences no se sincronizan entre procesos.
 */
final class Settings {
    static final String[] SCREEN = {"ORIGINAL 4:3", "ESTIRADA", "PÍXEL EXACTO"};
    static final String[] SIZE = {"CHICOS", "NORMALES", "GRANDES"};
    static final String[] OPACITY = {"TENUES", "NORMALES", "FUERTES"};
    static final String[] VOLUME = {"APAGADO", "25%", "50%", "75%", "100%"};

    private final File file;
    private final Properties values = new Properties();

    Settings(Context context) {
        this(context, "ajustes.properties");
    }

    Settings(Context context, String name) {
        file = new File(context.getFilesDir(), name);
        load();
    }

    private void load() {
        values.clear();
        try (InputStream in = new FileInputStream(file)) {
            values.load(in);
        } catch (IOException ignored) { }
    }

    java.util.Set<String> keys() {
        return values.stringPropertyNames();
    }

    String get(String key, String fallback) {
        return values.getProperty(key, fallback);
    }

    int number(String key, int fallback) {
        try {
            return Integer.parseInt(get(key, String.valueOf(fallback)));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    boolean flag(String key, boolean fallback) {
        return Boolean.parseBoolean(get(key, String.valueOf(fallback)));
    }

    void set(String key, Object value) {
        load();
        values.setProperty(key, String.valueOf(value));
        File tmp = new File(file.getPath() + ".tmp");
        try (OutputStream out = new FileOutputStream(tmp)) {
            values.store(out, null);
        } catch (IOException e) {
            return;
        }
        tmp.renameTo(file);
    }

    int screen()  { return Math.floorMod(number("screen", 0), SCREEN.length); }
    int size()    { return Math.floorMod(number("size", 1), SIZE.length); }
    int opacity() { return Math.floorMod(number("opacity", 1), OPACITY.length); }
    int volume()  { return Math.floorMod(number("volume", 4), VOLUME.length); }
}
