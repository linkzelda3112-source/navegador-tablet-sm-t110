package com.j2meplay.rt;

import dalvik.system.DexClassLoader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Carga las clases convertidas (dex) y sirve los recursos desde el .jar original. */
public final class GameClassLoader extends DexClassLoader {
    private final ZipFile jar;

    public GameClassLoader(String dexPath, String optimizedDir, ClassLoader parent, File originalJar) throws IOException {
        super(dexPath, optimizedDir, null, parent);
        jar = new ZipFile(originalJar);
    }

    @Override
    public InputStream getResourceAsStream(String name) {
        if (name == null) return null;
        String n = name;
        while (n.startsWith("/")) n = n.substring(1);
        try {
            ZipEntry e = jar.getEntry(n);
            if (e == null) return null;
            InputStream in = jar.getInputStream(e);
            ByteArrayOutputStream bos = new ByteArrayOutputStream((int) Math.max(32, e.getSize()));
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) > 0) bos.write(buf, 0, r);
            in.close();
            return new ByteArrayInputStream(bos.toByteArray());
        } catch (IOException ex) {
            GameLog.error("No se pudo leer el recurso " + name, ex);
            return null;
        }
    }
}
