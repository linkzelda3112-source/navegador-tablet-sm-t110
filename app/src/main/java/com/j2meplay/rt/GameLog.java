package com.j2meplay.rt;

import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Registro simple en archivo para diagnosticar juegos que no arrancan. */
public final class GameLog {
    private static volatile File file;
    private static final Object lock = new Object();

    private GameLog() {}

    public static void init(File f) {
        file = f;
        try {
            if (f.exists() && f.length() > 200 * 1024) f.delete();
        } catch (Throwable ignored) {}
    }

    public static void info(String msg) { write("INFO", msg, null); }

    public static void error(String msg, Throwable t) { write("ERROR", msg, t); }

    private static void write(String level, String msg, Throwable t) {
        Log.i("J2MEPlay", level + " " + msg);
        File f = file;
        if (f == null) return;
        synchronized (lock) {
            FileOutputStream out = null;
            try {
                out = new FileOutputStream(f, true);
                StringBuilder sb = new StringBuilder();
                sb.append(new SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(new Date()))
                  .append(' ').append(level).append(' ').append(msg).append('\n');
                if (t != null) {
                    StringWriter sw = new StringWriter();
                    t.printStackTrace(new PrintWriter(sw));
                    sb.append(sw).append('\n');
                }
                out.write(sb.toString().getBytes("UTF-8"));
            } catch (Throwable ignored) {
            } finally {
                if (out != null) try { out.close(); } catch (Throwable ignored) {}
            }
        }
    }
}
