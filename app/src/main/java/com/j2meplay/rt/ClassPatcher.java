package com.j2meplay.rt;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Reescribe llamadas Class.getResourceAsStream(String) a RuntimeEnv.classResource(Class,String).
 * En J2ME muchos juegos hacen "algunString.getClass().getResourceAsStream(...)", que en Android
 * busca en el cargador del sistema y devuelve null. El cambio es invokevirtual -> invokestatic
 * con la misma forma de pila, asi que no hace falta tocar nada mas del metodo.
 */
public final class ClassPatcher {
    private ClassPatcher() {}

    private static final String OWNER = "com/j2meplay/rt/RuntimeEnv";
    private static final String NAME = "classResource";
    private static final String DESC = "(Ljava/lang/Class;Ljava/lang/String;)Ljava/io/InputStream;";

    /** Copia inJar a outJar parcheando las clases. Devuelve cuantas llamadas se cambiaron. */
    public static int patchJar(File inJar, File outJar) throws IOException {
        int total = 0;
        ZipFile zf = new ZipFile(inJar);
        ZipOutputStream zo = new ZipOutputStream(new FileOutputStream(outJar));
        try {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                InputStream in = zf.getInputStream(e);
                ByteArrayOutputStream bos = new ByteArrayOutputStream(4096);
                byte[] buf = new byte[8192];
                int r;
                while ((r = in.read(buf)) > 0) bos.write(buf, 0, r);
                in.close();
                byte[] data = bos.toByteArray();
                if (e.getName().endsWith(".class")) {
                    int[] count = new int[1];
                    try { data = patchClass(data, count); } catch (RuntimeException ex) { count[0] = 0; }
                    total += count[0];
                }
                ZipEntry ne = new ZipEntry(e.getName());
                zo.putNextEntry(ne);
                zo.write(data);
                zo.closeEntry();
            }
        } finally {
            zo.close();
            zf.close();
        }
        return total;
    }

    private static int u1(byte[] b, int p) { return b[p] & 0xFF; }
    private static int u2(byte[] b, int p) { return ((b[p] & 0xFF) << 8) | (b[p + 1] & 0xFF); }
    private static int s4(byte[] b, int p) {
        return ((b[p] & 0xFF) << 24) | ((b[p + 1] & 0xFF) << 16) | ((b[p + 2] & 0xFF) << 8) | (b[p + 3] & 0xFF);
    }

    static byte[] patchClass(byte[] in, int[] count) {
        byte[] b = in.clone();
        if (s4(b, 0) != 0xCAFEBABE) return in;
        int cpCount = u2(b, 8);
        int[] off = new int[cpCount];
        int[] tag = new int[cpCount];
        int p = 10;
        for (int i = 1; i < cpCount; i++) {
            off[i] = p;
            int t = u1(b, p);
            tag[i] = t;
            switch (t) {
                case 1: p += 3 + u2(b, p + 1); break;
                case 3: case 4: case 9: case 10: case 11: case 12: case 17: case 18: p += 5; break;
                case 5: case 6: p += 9; i++; break;
                case 7: case 8: case 16: case 19: case 20: p += 3; break;
                case 15: p += 4; break;
                default: throw new IllegalStateException("tag " + t);
            }
        }
        int cpEnd = p;

        // Methodref(es) de Class.getResourceAsStream
        boolean[] target = new boolean[cpCount];
        boolean[] gcStatic = new boolean[cpCount];
        boolean[] gcVirtual = new boolean[cpCount];
        boolean any = false;
        for (int i = 1; i < cpCount; i++) {
            if (tag[i] != 10) continue;
            String cls = className(b, off, tag, u2(b, off[i] + 1));
            int nat = u2(b, off[i] + 3);
            if (nat <= 0 || nat >= cpCount || tag[nat] != 12) continue;
            String name = utf(b, off, tag, u2(b, off[nat] + 1));
            String desc = utf(b, off, tag, u2(b, off[nat] + 3));
            if ("java/lang/Class".equals(cls) && "getResourceAsStream".equals(name)
                    && "(Ljava/lang/String;)Ljava/io/InputStream;".equals(desc)) {
                target[i] = true;
                any = true;
            } else if ("java/lang/System".equals(cls) && "gc".equals(name) && "()V".equals(desc)) {
                gcStatic[i] = true;
            } else if ("java/lang/Runtime".equals(cls) && "gc".equals(name) && "()V".equals(desc)) {
                gcVirtual[i] = true;
            }
        }

        // indices de las nuevas entradas
        int iOwnerUtf = cpCount, iOwnerCls = cpCount + 1, iName = cpCount + 2, iDesc = cpCount + 3,
                iNat = cpCount + 4, iRef = cpCount + 5;
        if (iRef > 0xFFFF) return in;

        // recorrer el cuerpo: access,this,super,interfaces,fields,methods
        int q = cpEnd + 6;
        int ni = u2(b, q); q += 2 + ni * 2;
        int changed = 0;
        for (int pass = 0; pass < 2; pass++) { // 0 = campos, 1 = metodos
            int n = u2(b, q); q += 2;
            for (int k = 0; k < n; k++) {
                q += 6;
                int na = u2(b, q); q += 2;
                for (int a = 0; a < na; a++) {
                    int nameIdx = u2(b, q);
                    int len = s4(b, q + 2);
                    int body = q + 6;
                    if (pass == 1 && "Code".equals(utf(b, off, tag, nameIdx))) {
                        int codeLen = s4(b, body + 4);
                        changed += patchCode(b, body + 8, codeLen, target, gcStatic, gcVirtual, iRef);
                    }
                    q = body + len;
                }
            }
        }
        if (changed == 0) return in;
        count[0] += changed;
        if (!any) return b; // solo se quitaron llamadas a gc(): no hace falta tocar la tabla de constantes

        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream(b.length + 128);
            DataOutputStream out = new DataOutputStream(bos);
            out.write(b, 0, 8);
            out.writeShort(cpCount + 6);
            out.write(b, 10, cpEnd - 10);
            out.writeByte(1); out.writeUTF(OWNER);
            out.writeByte(7); out.writeShort(iOwnerUtf);
            out.writeByte(1); out.writeUTF(NAME);
            out.writeByte(1); out.writeUTF(DESC);
            out.writeByte(12); out.writeShort(iName); out.writeShort(iDesc);
            out.writeByte(10); out.writeShort(iOwnerCls); out.writeShort(iNat);
            out.write(b, cpEnd, b.length - cpEnd);
            out.flush();
            return bos.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int patchCode(byte[] b, int start, int len, boolean[] target,
                                 boolean[] gcStatic, boolean[] gcVirtual, int newRef) {
        int changed = 0;
        int pc = 0;
        while (pc < len) {
            int at = start + pc;
            int op = u1(b, at);
            int size;
            if (op == 0xB6) {
                int idx = u2(b, at + 1);
                if (idx < target.length && target[idx]) {
                    b[at] = (byte) 0xB8;
                    b[at + 1] = (byte) (newRef >> 8);
                    b[at + 2] = (byte) newRef;
                    changed++;
                } else if (idx < gcVirtual.length && gcVirtual[idx]) {
                    // Runtime.getRuntime().gc(): descartar la referencia y no hacer nada
                    b[at] = (byte) 0x57; b[at + 1] = 0; b[at + 2] = 0;
                    changed++;
                }
                size = 3;
            } else if (op == 0xB8) {
                int idx = u2(b, at + 1);
                if (idx < gcStatic.length && gcStatic[idx]) {
                    b[at] = 0; b[at + 1] = 0; b[at + 2] = 0; // System.gc() -> nop nop nop
                    changed++;
                }
                size = 3;
            } else if (op == 0xAA) {
                int pad = (4 - ((pc + 1) & 3)) & 3;
                int base = at + 1 + pad;
                int lo = s4(b, base + 4), hi = s4(b, base + 8);
                size = 1 + pad + 12 + (hi - lo + 1) * 4;
            } else if (op == 0xAB) {
                int pad = (4 - ((pc + 1) & 3)) & 3;
                int base = at + 1 + pad;
                int np = s4(b, base + 4);
                size = 1 + pad + 8 + np * 8;
            } else if (op == 0xC4) {
                size = u1(b, at + 1) == 0x84 ? 6 : 4;
            } else {
                size = opLen(op);
            }
            pc += size;
        }
        return changed;
    }

    private static int opLen(int op) {
        if (op == 0x10 || op == 0x12 || (op >= 0x15 && op <= 0x19) || (op >= 0x36 && op <= 0x3a)
                || op == 0xA9 || op == 0xBC) return 2;
        if (op == 0x11 || op == 0x13 || op == 0x14 || op == 0x84 || (op >= 0x99 && op <= 0xA8)
                || (op >= 0xB2 && op <= 0xB8) || op == 0xBB || op == 0xBD || op == 0xC0 || op == 0xC1
                || op == 0xC6 || op == 0xC7) return 3;
        if (op == 0xC5) return 4;
        if (op == 0xB9 || op == 0xBA || op == 0xC8 || op == 0xC9) return 5;
        return 1;
    }

    private static String utf(byte[] b, int[] off, int[] tag, int idx) {
        if (idx <= 0 || idx >= off.length || tag[idx] != 1) return "";
        int p = off[idx];
        int len = u2(b, p + 1);
        return new String(b, p + 3, len); // los nombres son ASCII
    }

    private static String className(byte[] b, int[] off, int[] tag, int idx) {
        if (idx <= 0 || idx >= off.length || tag[idx] != 7) return "";
        return utf(b, off, tag, u2(b, off[idx] + 1));
    }
}
