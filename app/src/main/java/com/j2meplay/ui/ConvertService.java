package com.j2meplay.ui;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.os.Process;
import com.j2meplay.rt.Converter;
import com.j2meplay.rt.GameInfo;
import com.j2meplay.rt.GameLog;
import java.io.File;

/** Corre en su propio proceso (:convert): dx puede llamar a System.exit() sin llevarse la app. */
public class ConvertService extends Service {
    public static final String RESULT_FILE = "convert.result";
    public static final String ACTION_DONE = "com.j2meplay.CONVERT_DONE";
    public static final String EXTRA_ID = "id";
    public static final String EXTRA_OK = "ok";
    public static final String EXTRA_ERROR = "error";

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        final String id = intent == null ? null : intent.getStringExtra(EXTRA_ID);
        final String root = intent == null ? null : intent.getStringExtra("root");
        if (id == null || root == null) { stopSelf(); return START_NOT_STICKY; }
        Thread t = new Thread(new Runnable() {
            public void run() {
                String error;
                File dir = new File(root, id);
                GameInfo g = GameInfo.load(dir);
                if (g == null) {
                    error = "No se encontro el juego";
                } else {
                    GameLog.init(g.logFile());
                    GameLog.info("Convirtiendo " + g.name + " (" + g.jarFile().length() + " bytes)");
                    error = Converter.convert(g.jarFile(), g.dexFile());
                    if (error == null) {
                        g.dexFile().setReadOnly();
                        GameLog.info("Conversion terminada");
                    } else {
                        GameLog.error("Conversion fallida: " + error, null);
                    }
                }
                // el resultado se entrega por archivo (si dx llama a System.exit no hay broadcast)
                try {
                    java.io.FileOutputStream out = new java.io.FileOutputStream(new File(dir, RESULT_FILE));
                    out.write((error == null ? "OK" : error).getBytes("UTF-8"));
                    out.close();
                } catch (Throwable ignored) {}
                // el proceso de conversion no se necesita mas
                try { Thread.sleep(300); } catch (InterruptedException ignored) {}
                Process.killProcess(Process.myPid());
            }
        }, "convert");
        t.start();
        return START_NOT_STICKY;
    }
}
