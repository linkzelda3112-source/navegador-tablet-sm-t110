package com.gbahub.core;

/** BIOS emulado por software (HLE): vector de IRQ y llamadas SWI más usadas por los juegos. */
final class Bios {
    private Bios() {}

    static void installStubs(Bus bus) {
        int[] b = bus.bios;
        b[0x00 >> 2] = 0xEA00001E;       // reset: b 0x80
        b[0x18 >> 2] = 0xEA000042;       // IRQ: b 0x128
        b[0x128 >> 2] = 0xE92D500F;      // stmfd sp!, {r0-r3, r12, lr}
        b[0x12C >> 2] = 0xE3A00301;      // mov r0, #0x04000000
        b[0x130 >> 2] = 0xE28FE000;      // add lr, pc, #0
        b[0x134 >> 2] = 0xE510F004;      // ldr pc, [r0, #-4]
        b[0x138 >> 2] = 0xE8BD500F;      // ldmfd sp!, {r0-r3, r12, lr}
        b[0x13C >> 2] = 0xE25EF004;      // subs pc, lr, #4
    }

    /** IntrWait / VBlankIntrWait: termina cuando el manejador marcó alguna de las interrupciones esperadas. */
    static boolean waitSatisfied(Cpu c) {
        Bus b = c.bus;
        int flags = b.read16(0x03007FF8);
        if ((flags & b.waitMask) != 0) {
            b.write16(0x03007FF8, flags & ~b.waitMask);
            return true;
        }
        return false;
    }

    static void swi(Cpu c, int n) {
        final int[] r = c.r;
        final Bus b = c.bus;
        switch (n) {
            case 0x00: c.softReset(); break;
            case 0x01: ramReset(c, r[0]); break;
            case 0x02: case 0x03: b.halted = (b.ie & b.iff) == 0; break;
            case 0x04: intrWait(c, r[0], r[1]); break;
            case 0x05: intrWait(c, 1, 1); break;
            case 0x06: div(c, r[0], r[1]); break;
            case 0x07: div(c, r[1], r[0]); break;
            case 0x08: r[0] = (int) Math.sqrt(r[0] & 0xFFFFFFFFL); break;
            case 0x09: r[0] = arcTan(r[0]); break;
            case 0x0A: r[0] = arcTan2(r[0], r[1]); r[1] = 0; r[3] = 0; break;
            case 0x0B: cpuSet(c, false); break;
            case 0x0C: cpuSet(c, true); break;
            case 0x0D: r[0] = 0xBAAE187F; break;
            case 0x0E: bgAffine(c); break;
            case 0x0F: objAffine(c); break;
            case 0x10: bitUnPack(c); break;
            case 0x11: lz77(c, false); break;
            case 0x12: lz77(c, true); break;
            case 0x13: huffman(c); break;
            case 0x14: rl(c, false); break;
            case 0x15: rl(c, true); break;
            case 0x16: diff(c, false, false); break;
            case 0x17: diff(c, true, false); break;
            case 0x18: diff(c, false, true); break;
            case 0x1F: midiKey2Freq(c); break;
            default: break;
        }
    }

    private static void intrWait(Cpu c, int discard, int mask) {
        Bus b = c.bus;
        if (discard != 0) {
            int f = b.read16(0x03007FF8);
            b.write16(0x03007FF8, f & ~mask);
        }
        b.ime = true;
        b.updateIrq();
        b.waitMask = mask;
        b.waitPc = c.r[15];
    }

    private static void div(Cpu c, int num, int den) {
        int[] r = c.r;
        if (den == 0) {
            r[0] = num < 0 ? -1 : 1;
            r[1] = num;
            r[3] = 1;
            return;
        }
        int q, m;
        if (num == Integer.MIN_VALUE && den == -1) { q = Integer.MIN_VALUE; m = 0; }
        else { q = num / den; m = num % den; }
        r[0] = q;
        r[1] = m;
        r[3] = q < 0 ? -q : q;
    }

    private static int arcTan(int i) {
        int a = -((i * i) >> 14);
        int b = ((0xA9 * a) >> 14) + 0x390;
        b = ((a * b) >> 14) + 0x91C;
        b = ((a * b) >> 14) + 0xFB6;
        b = ((a * b) >> 14) + 0x16AA;
        b = ((a * b) >> 14) + 0x2081;
        b = ((a * b) >> 14) + 0x3651;
        b = ((a * b) >> 14) + 0xA2F9;
        return (i * b) >> 16;
    }

    private static int arcTan2(int x, int y) {
        int res;
        if (y == 0) return x >= 0 ? 0 : 0x8000;
        if (x == 0) return y >= 0 ? 0x4000 : 0xC000;
        if (y >= 0) {
            if (x >= 0) {
                if (x >= y) return arcTan((y << 14) / x) & 0xFFFF;
            } else if (-x >= y) {
                return (arcTan((y << 14) / x) + 0x8000) & 0xFFFF;
            }
            res = 0x4000 - arcTan((x << 14) / y);
        } else {
            if (x <= 0) {
                if (-x > -y) return (arcTan((y << 14) / x) + 0x8000) & 0xFFFF;
            } else if (x >= -y) {
                return (arcTan((y << 14) / x) + 0x10000) & 0xFFFF;
            }
            res = 0xC000 - arcTan((x << 14) / y);
        }
        return res & 0xFFFF;
    }

    private static void ramReset(Cpu c, int flags) {
        Bus b = c.bus;
        if ((flags & 1) != 0) java.util.Arrays.fill(b.ewram, 0);
        if ((flags & 2) != 0) for (int i = 0; i < (0x7E00 >> 2); i++) b.iwram[i] = 0;
        if ((flags & 4) != 0) java.util.Arrays.fill(b.pal, 0);
        if ((flags & 8) != 0) java.util.Arrays.fill(b.vram, 0);
        if ((flags & 16) != 0) java.util.Arrays.fill(b.oam, 0);
        if ((flags & 0x80) != 0) {
            for (int i = 0; i < 0x30; i++) if (i != 2) b.io[i] = 0;
            b.io[0x20 >> 1] = b.io[0x26 >> 1] = 0x100;
            b.io[0x30 >> 1] = b.io[0x36 >> 1] = 0x100;
        }
        b.io[0] = 0x80;
    }

    private static void cpuSet(Cpu c, boolean fast) {
        Bus b = c.bus;
        int src = c.r[0], dst = c.r[1], ctl = c.r[2];
        int count = ctl & 0x1FFFFF;
        boolean fill = (ctl & (1 << 24)) != 0;
        boolean w32 = fast || (ctl & (1 << 26)) != 0;
        if (fast) count = (count + 7) & ~7;
        if (w32) {
            src &= ~3;
            dst &= ~3;
            int v = b.read32(src);
            for (int i = 0; i < count; i++) {
                if (!fill) v = b.read32(src + i * 4);
                b.write32(dst + i * 4, v);
            }
        } else {
            src &= ~1;
            dst &= ~1;
            int v = b.read16(src);
            for (int i = 0; i < count; i++) {
                if (!fill) v = b.read16(src + i * 2);
                b.write16(dst + i * 2, v);
            }
        }
        b.cycles += count * 2L;
    }

    private static void bgAffine(Cpu c) {
        Bus b = c.bus;
        int src = c.r[0], dst = c.r[1], n = c.r[2];
        for (int i = 0; i < n; i++) {
            int ox = b.read32(src), oy = b.read32(src + 4);
            int cx = (short) b.read16(src + 8), cy = (short) b.read16(src + 10);
            double sx = (short) b.read16(src + 12) / 256.0, sy = (short) b.read16(src + 14) / 256.0;
            double th = (b.read16(src + 16) >> 8) * Math.PI / 128.0;
            double cs = Math.cos(th), sn = Math.sin(th);
            int pa = (int) (cs * sx * 256), pb = (int) (-sn * sx * 256);
            int pc = (int) (sn * sy * 256), pd = (int) (cs * sy * 256);
            b.write16(dst, pa);
            b.write16(dst + 2, pb);
            b.write16(dst + 4, pc);
            b.write16(dst + 6, pd);
            int sxo = ox - (pa * cx + pb * cy);
            int syo = oy - (pc * cx + pd * cy);
            b.write32(dst + 8, sxo);
            b.write32(dst + 12, syo);
            src += 20;
            dst += 16;
        }
    }

    private static void objAffine(Cpu c) {
        Bus b = c.bus;
        int src = c.r[0], dst = c.r[1], n = c.r[2], stride = c.r[3];
        for (int i = 0; i < n; i++) {
            double sx = (short) b.read16(src) / 256.0, sy = (short) b.read16(src + 2) / 256.0;
            double th = (b.read16(src + 4) >> 8) * Math.PI / 128.0;
            double cs = Math.cos(th), sn = Math.sin(th);
            b.write16(dst, (int) (cs * sx * 256));
            b.write16(dst + stride, (int) (-sn * sx * 256));
            b.write16(dst + stride * 2, (int) (sn * sy * 256));
            b.write16(dst + stride * 3, (int) (cs * sy * 256));
            src += 8;
            dst += stride * 4;
        }
    }

    // ------------------------------------------------------------------ descompresión

    private static void emit(Bus b, int dst, byte[] out, int len, boolean vram) {
        if (!vram) {
            for (int i = 0; i < len; i++) b.write8(dst + i, out[i] & 0xFF);
        } else {
            for (int i = 0; i + 1 < len + 1; i += 2) {
                int lo = out[i] & 0xFF, hi = i + 1 < len ? out[i + 1] & 0xFF : 0;
                b.write16(dst + i, lo | (hi << 8));
            }
        }
    }

    private static void lz77(Cpu c, boolean vram) {
        Bus b = c.bus;
        int src = c.r[0], dst = c.r[1];
        int hdr = b.read32(src);
        int size = hdr >>> 8;
        src += 4;
        byte[] out = new byte[size + 2];
        int o = 0;
        while (o < size) {
            int flags = b.read8(src++);
            for (int i = 0; i < 8 && o < size; i++, flags <<= 1) {
                if ((flags & 0x80) == 0) {
                    out[o++] = (byte) b.read8(src++);
                } else {
                    int b1 = b.read8(src++), b2 = b.read8(src++);
                    int len = (b1 >> 4) + 3;
                    int disp = (((b1 & 15) << 8) | b2) + 1;
                    for (int k = 0; k < len && o < size; k++) {
                        out[o] = o - disp >= 0 ? out[o - disp] : 0;
                        o++;
                    }
                }
            }
        }
        emit(b, dst, out, size, vram);
    }

    private static void rl(Cpu c, boolean vram) {
        Bus b = c.bus;
        int src = c.r[0], dst = c.r[1];
        int size = b.read32(src) >>> 8;
        src += 4;
        byte[] out = new byte[size + 2];
        int o = 0;
        while (o < size) {
            int f = b.read8(src++);
            if ((f & 0x80) != 0) {
                int len = (f & 0x7F) + 3;
                int v = b.read8(src++);
                for (int i = 0; i < len && o < size; i++) out[o++] = (byte) v;
            } else {
                int len = (f & 0x7F) + 1;
                for (int i = 0; i < len && o < size; i++) out[o++] = (byte) b.read8(src++);
            }
        }
        emit(b, dst, out, size, vram);
    }

    private static void bitUnPack(Cpu c) {
        Bus b = c.bus;
        int src = c.r[0], dst = c.r[1], info = c.r[2];
        int len = b.read16(info), sw = b.read8(info + 2), dw = b.read8(info + 3), off = b.read32(info + 4);
        boolean zero = off < 0;
        off &= 0x7FFFFFFF;
        if (sw == 0 || dw == 0) return;
        int word = 0, pos = 0;
        for (int i = 0; i < len; i++) {
            int by = b.read8(src + i);
            for (int j = 0; j < 8; j += sw) {
                int v = (by >> j) & ((1 << sw) - 1);
                if (v != 0 || zero) v += off;
                word |= v << pos;
                pos += dw;
                if (pos >= 32) {
                    b.write32(dst, word);
                    dst += 4;
                    word = 0;
                    pos = 0;
                }
            }
        }
    }

    /** Diff8bitUnFilter (WRAM / VRAM) y Diff16bitUnFilter. */
    private static void diff(Cpu c, boolean vram, boolean w16) {
        Bus b = c.bus;
        int src = c.r[0], dst = c.r[1];
        int size = b.read32(src) >>> 8;
        src += 4;
        byte[] out = new byte[size + 4];
        if (!w16) {
            int acc = 0;
            for (int i = 0; i < size; i++) {
                acc = (acc + b.read8(src + i)) & 0xFF;
                out[i] = (byte) acc;
            }
        } else {
            int acc = 0;
            for (int i = 0; i + 1 < size; i += 2) {
                acc = (acc + b.read16(src + i)) & 0xFFFF;
                out[i] = (byte) acc;
                out[i + 1] = (byte) (acc >> 8);
            }
        }
        emit(b, dst, out, size, vram || w16);
    }

    private static void midiKey2Freq(Cpu c) {
        Bus b = c.bus;
        int[] r = c.r;
        double freq = b.read32(r[0] + 4) & 0xFFFFFFFFL;
        double e = (180.0 - (r[1] & 0xFF) - (r[2] & 0xFF) / 256.0) / 12.0;
        r[0] = (int) (long) (freq / Math.pow(2.0, e));
    }

    private static void huffman(Cpu c) {
        Bus b = c.bus;
        int src = c.r[0], dst = c.r[1];
        int hdr = b.read32(src);
        int bits = hdr & 15;
        int size = hdr >>> 8;
        int treeSize = (b.read8(src + 4) + 1) * 2;
        int tree = src + 4;
        int data = src + 4 + treeSize;
        data = (data + 3) & ~3;
        int node = tree + 1;
        int out = 0, outBits = 0, written = 0;
        byte[] buf = new byte[size + 4];
        while (written < size) {
            int word = b.read32(data);
            data += 4;
            for (int i = 31; i >= 0 && written < size; i--) {
                int bit = (word >>> i) & 1;
                int nodeVal = b.read8(node);
                int child = (node & ~1) + (nodeVal & 0x3F) * 2 + 2 + bit;
                boolean leaf = (nodeVal & (0x80 >> bit)) != 0;
                if (leaf) {
                    int v = b.read8(child);
                    out |= v << outBits;
                    outBits += bits;
                    if (outBits >= 32) {
                        for (int k = 0; k < 4 && written < size; k++) buf[written++] = (byte) (out >>> (8 * k));
                        out = 0;
                        outBits = 0;
                    }
                    node = tree + 1;
                } else {
                    node = child;
                }
            }
        }
        for (int i = 0; i + 3 < size + 4 && i < size; i += 4) {
            b.write32(dst + i, (buf[i] & 0xFF) | ((buf[i + 1] & 0xFF) << 8) | ((buf[i + 2] & 0xFF) << 16) | ((buf[i + 3] & 0xFF) << 24));
        }
    }
}
