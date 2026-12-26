package com.modojuego;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.zip.Inflater;

/** Saca la carátula (PSP_GAME/ICON0.PNG) de un ISO o CSO. */
final class Portada implements AutoCloseable {
    private final RandomAccessFile f;
    private int bloque, alinear;
    private int[] indice;

    private Portada(File archivo) throws IOException {
        f = new RandomAccessFile(archivo, "r");
        byte[] c = new byte[24];
        f.readFully(c);
        if (c[0] == 'C' && c[1] == 'I' && c[2] == 'S' && c[3] == 'O') {
            ByteBuffer b = ByteBuffer.wrap(c).order(ByteOrder.LITTLE_ENDIAN);
            long total = b.getLong(8);
            bloque = b.getInt(16);
            alinear = c[21] & 0xff;
            if (c[20] > 1 || bloque != 2048 || total <= 0 || total > 4L << 30) {
                throw new IOException("CSO no compatible");
            }
            byte[] t = new byte[(int) (total / bloque + 1) * 4];
            f.readFully(t);
            indice = new int[t.length / 4];
            ByteBuffer.wrap(t).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(indice);
        }
    }

    private byte[] sector(long n) throws IOException {
        byte[] s = new byte[2048];
        if (indice == null) {
            f.seek(n * 2048);
            f.readFully(s);
            return s;
        }
        int a = indice[(int) n], z = indice[(int) n + 1];
        long inicio = (a & 0x7fffffffL) << alinear, fin = (z & 0x7fffffffL) << alinear;
        f.seek(inicio);
        if (a < 0) {
            f.readFully(s);
            return s;
        }
        byte[] comprimido = new byte[(int) Math.min(fin - inicio, 4096)];
        f.readFully(comprimido);
        Inflater i = new Inflater(true);
        try {
            i.setInput(comprimido);
            i.inflate(s);
        } catch (java.util.zip.DataFormatException e) {
            throw new IOException(e);
        } finally {
            i.end();
        }
        return s;
    }

    /** Busca una entrada en un directorio ISO9660; devuelve {sector, tamaño} o null. */
    private long[] buscar(long[] dir, String nombre) throws IOException {
        for (long i = 0; i < Math.min(dir[1] / 2048, 64); i++) {
            ByteBuffer b = ByteBuffer.wrap(sector(dir[0] + i)).order(ByteOrder.LITTLE_ENDIAN);
            for (int p = 0; p < 2048 && b.get(p) != 0; p += b.get(p) & 0xff) {
                int largo = b.get(p + 32) & 0xff;
                String n = new String(b.array(), p + 33, largo).split(";")[0];
                if (n.equalsIgnoreCase(nombre)) {
                    return new long[]{b.getInt(p + 2) & 0xffffffffL, b.getInt(p + 10) & 0xffffffffL};
                }
            }
        }
        return null;
    }

    /** Devuelve la ruta del PNG guardado, o "" si el juego no tiene o el formato no se lee. */
    static String sacar(File juego, File carpeta) {
        try (Portada p = new Portada(juego)) {
            ByteBuffer v = ByteBuffer.wrap(p.sector(16)).order(ByteOrder.LITTLE_ENDIAN);
            long[] e = {v.getInt(158) & 0xffffffffL, v.getInt(166) & 0xffffffffL};
            e = p.buscar(e, "PSP_GAME");
            if (e == null) return "";
            e = p.buscar(e, "ICON0.PNG");
            if (e == null || e[1] <= 0 || e[1] > 2_000_000) return "";
            carpeta.mkdirs();
            File png = new File(carpeta, juego.getName() + ".png");
            try (FileOutputStream out = new FileOutputStream(png)) {
                for (int i = 0; i * 2048L < e[1]; i++) {
                    out.write(p.sector(e[0] + i), 0, (int) Math.min(2048, e[1] - i * 2048L));
                }
            }
            return png.getAbsolutePath();
        } catch (IOException | RuntimeException ex) {
            return "";
        }
    }

    @Override
    public void close() throws IOException {
        f.close();
    }
}
