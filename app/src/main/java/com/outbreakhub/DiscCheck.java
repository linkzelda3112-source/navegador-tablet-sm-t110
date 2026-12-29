package com.outbreakhub;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Lee SYSTEM.CNF de un ISO de PS2 (sectores de 2048 bytes) para saber qué disco es. */
public final class DiscCheck {
    public static final String FILE1 = "SLUS-20765";
    public static final String FILE2 = "SLUS-20984";
    private static final int SECTOR = 2048;

    public static final class Disc {
        public final String serial;
        public final String version;
        Disc(String serial, String version) { this.serial = serial; this.version = version; }
    }

    public static Disc read(FileChannel ch) throws IOException {
        byte[] pvd = bytes(ch, 16L * SECTOR, SECTOR);
        if (!"CD001".equals(new String(pvd, 1, 5, StandardCharsets.US_ASCII)))
            throw new IOException("No es un ISO de PS2 válido (usa .iso, no .chd ni .bin)");
        long dirAt = le(pvd, 156 + 2) * SECTOR;
        long dirLen = le(pvd, 156 + 10);
        if (dirLen <= 0 || dirLen > 1 << 20) throw new IOException("Directorio del disco dañado");
        byte[] dir = bytes(ch, dirAt, (int) dirLen);
        for (int i = 0; i < dir.length; ) {
            int len = dir[i] & 0xff;
            if (len == 0) { i = (i / SECTOR + 1) * SECTOR; continue; }
            if (len < 34 || i + len > dir.length) break;
            int nameLen = dir[i + 32] & 0xff;
            if (33 + nameLen > len) break;
            String name = new String(dir, i + 33, nameLen, StandardCharsets.US_ASCII);
            if (name.equalsIgnoreCase("SYSTEM.CNF;1")) {
                long size = Math.min(le(dir, i + 10), SECTOR);
                return parse(new String(bytes(ch, le(dir, i + 2) * SECTOR, (int) size),
                        StandardCharsets.US_ASCII));
            }
            i += len;
        }
        throw new IOException("El disco no tiene SYSTEM.CNF: no parece de PS2");
    }

    static Disc parse(String cnf) throws IOException {
        Matcher m = Pattern.compile("BOOT2\\s*=\\s*cdrom0:\\\\?([A-Z]{4})_(\\d{3})\\.(\\d{2})").matcher(cnf);
        if (!m.find()) throw new IOException("No se pudo leer el número de serie");
        Matcher v = Pattern.compile("VER\\s*=\\s*([0-9.]+)").matcher(cnf);
        return new Disc(m.group(1) + "-" + m.group(2) + m.group(3), v.find() ? v.group(1) : "?");
    }

    private static long le(byte[] b, int at) {
        return ByteBuffer.wrap(b, at, 4).order(ByteOrder.LITTLE_ENDIAN).getInt() & 0xffffffffL;
    }

    private static byte[] bytes(FileChannel ch, long at, int n) throws IOException {
        ByteBuffer buf = ByteBuffer.allocate(n);
        while (buf.hasRemaining())
            if (ch.read(buf, at + buf.position()) < 0) throw new IOException("Archivo incompleto");
        return buf.array();
    }
}
