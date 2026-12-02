package com.j2meplay.rt;

import java.io.File;
import java.io.InputStream;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Estado global del proceso del juego (cada juego corre en su propio proceso). */
public final class RuntimeEnv {
    private RuntimeEnv() {}

    /** Carpeta de datos del juego (RMS, registro, etc.). */
    public static volatile File dataDir;
    /** ClassLoader que carga las clases del juego. */
    public static volatile ClassLoader loader;
    /** Atributos del manifiesto (MIDlet-Name, etc.). */
    public static final Map<String, String> appProps = new ConcurrentHashMap<String, String>();
    /** Contexto Android (aplicación). */
    public static volatile android.content.Context context;

    /** Abre un recurso del .jar del juego. Acepta rutas con o sin "/" inicial. */
    public static InputStream openResource(String name) {
        if (name == null) return null;
        String n = name.startsWith("/") ? name.substring(1) : name;
        ClassLoader l = loader;
        if (l == null) return null;
        return l.getResourceAsStream(n);
    }

    /** Sustituye a Class.getResourceAsStream en el bytecode del juego (ver ClassPatcher). */
    public static InputStream classResource(Class<?> c, String name) {
        if (name == null) throw new NullPointerException();
        return openResource(name);
    }

    public static File rmsDir() {
        File d = new File(dataDir, "rms");
        if (!d.exists()) d.mkdirs();
        return d;
    }
}
