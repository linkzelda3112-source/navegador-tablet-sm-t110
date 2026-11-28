package com.gbahub.core;

/** Mapa de memoria, registros de E/S, DMA, temporizadores e interrupciones. */
final class Bus {
    final int[] bios = new int[0x4000 >> 2];
    final int[] ewram = new int[0x40000 >> 2];
    final int[] iwram = new int[0x8000 >> 2];
    final int[] pal = new int[0x400 >> 2];
    final int[] vram = new int[0x18000 >> 2];
    final int[] oam = new int[0x400 >> 2];
    final int[] io = new int[0x200]; // un valor de 16 bits por entrada

    int[] rom = new int[0];
    int romSize;

    Cpu cpu;
    Ppu ppu;
    Apu apu;
    SaveChip save = new SaveChip();

    long cycles;
    int keys; // bits pulsados: A,B,Select,Start,Der,Izq,Arr,Abj,R,L
    boolean halted;
    boolean irqLine;
    boolean ime;
    int ie, iff;
    int waitMask; // IntrWait pendiente (máscara de interrupciones)
    int waitPc;   // dirección a la que vuelve el SWI de espera

    int vcount;
    int dispstatFlags;

    // DMA
    final int[] dmaSrc = new int[4];
    final int[] dmaDst = new int[4];
    final int[] dmaCnt = new int[4];

    // Temporizadores
    final int[] tReload = new int[4];
    final int[] tCounter = new int[4];
    final int[] tCtrl = new int[4];
    final long[] tLast = new long[4];
    final int[] tShift = new int[4];
    long timerNext = Long.MAX_VALUE;
    private static final int[] PRESCALE = {0, 6, 8, 10};

    Bus() {
        Bios.installStubs(this);
    }

    // ------------------------------------------------------------------ ROM

    void loadRom(byte[] data) {
        romSize = data.length;
        int words = (data.length + 3) >> 2;
        rom = new int[words];
        for (int i = 0; i < data.length; i++) {
            rom[i >> 2] |= (data[i] & 0xFF) << ((i & 3) << 3);
        }
        save = SaveChip.detect(data);
    }

    // ------------------------------------------------------------------ interrupciones

    void raiseIrq(int bit) {
        iff |= bit;
        updateIrq();
    }

    void updateIrq() {
        boolean pending = (ie & iff) != 0;
        irqLine = ime && pending;
        if (pending) halted = false;
    }

    void setKeys(int k) {
        keys = k;
        keyIrqCheck();
    }

    private void keyIrqCheck() {
        int cnt = io[0x132 >> 1];
        if ((cnt & 0x4000) == 0) return;
        int mask = cnt & 0x3FF;
        boolean hit = (cnt & 0x8000) != 0 ? (keys & mask) == mask : (keys & mask) != 0;
        if (hit && mask != 0) raiseIrq(0x1000);
    }

    // ------------------------------------------------------------------ lectura

    int fetch32(int a) {
        switch (a >>> 24) {
            case 8: case 9: case 10: case 11: case 12: case 13: {
                int off = a & 0x1FFFFFC;
                return off < romSize ? rom[off >> 2] : openBus32(a);
            }
            case 3: return iwram[(a & 0x7FFC) >> 2];
            case 2: return ewram[(a & 0x3FFFC) >> 2];
            case 0: return a < 0x4000 ? bios[(a & 0x3FFC) >> 2] : 0;
            default: return read32(a);
        }
    }

    int fetch16(int a) {
        switch (a >>> 24) {
            case 8: case 9: case 10: case 11: case 12: case 13: {
                int off = a & 0x1FFFFFE;
                return off < romSize ? (rom[off >> 2] >>> ((off & 2) << 3)) & 0xFFFF : (a >> 1) & 0xFFFF;
            }
            case 3: return (iwram[(a & 0x7FFC) >> 2] >>> ((a & 2) << 3)) & 0xFFFF;
            case 2: return (ewram[(a & 0x3FFFC) >> 2] >>> ((a & 2) << 3)) & 0xFFFF;
            case 0: return a < 0x4000 ? (bios[(a & 0x3FFC) >> 2] >>> ((a & 2) << 3)) & 0xFFFF : 0;
            default: return read16(a);
        }
    }

    private static int openBus32(int a) {
        int b = a & ~3;
        return ((b >> 1) & 0xFFFF) | ((((b + 2) >> 1) & 0xFFFF) << 16);
    }

    int read32(int a) {
        switch (a >>> 24) {
            case 0: return a < 0x4000 ? bios[(a & 0x3FFC) >> 2] : 0;
            case 2: return ewram[(a & 0x3FFFC) >> 2];
            case 3: return iwram[(a & 0x7FFC) >> 2];
            case 4: return (a & 0xFFFFFF) < 0x400 ? ioRead16(a & 0x3FC) | (ioRead16((a & 0x3FC) + 2) << 16) : 0;
            case 5: return pal[(a & 0x3FC) >> 2];
            case 6: {
                int o = a & 0x1FFFC;
                if (o >= 0x18000) o -= 0x8000;
                return vram[o >> 2];
            }
            case 7: return oam[(a & 0x3FC) >> 2];
            case 8: case 9: case 10: case 11: case 12: {
                int off = a & 0x1FFFFFC;
                return off < romSize ? rom[off >> 2] : openBus32(a);
            }
            case 13:
                if (save.isEeprom(a, romSize)) return save.eepromRead() | (save.eepromRead() << 16);
                {
                    int off = a & 0x1FFFFFC;
                    return off < romSize ? rom[off >> 2] : openBus32(a);
                }
            case 14: case 15: return save.read8(a) * 0x01010101;
            default: return 0;
        }
    }

    int read16(int a) {
        switch (a >>> 24) {
            case 4: return (a & 0xFFFFFF) < 0x400 ? ioRead16(a & 0x3FE) : 0;
            case 13:
                if (save.isEeprom(a, romSize)) return save.eepromRead();
                return (read32(a & ~3) >>> ((a & 2) << 3)) & 0xFFFF;
            case 14: case 15: return save.read8(a) * 0x0101;
            default: return (read32(a & ~3) >>> ((a & 2) << 3)) & 0xFFFF;
        }
    }

    int read8(int a) {
        switch (a >>> 24) {
            case 4: return (a & 0xFFFFFF) < 0x400 ? (ioRead16(a & 0x3FE) >>> ((a & 1) << 3)) & 0xFF : 0;
            case 14: case 15: return save.read8(a);
            default: return (read32(a & ~3) >>> ((a & 3) << 3)) & 0xFF;
        }
    }

    private int ioRead16(int off) {
        switch (off) {
            case 0x004: return (io[2] & 0xFFF8) | dispstatFlags;
            case 0x006: return vcount;
            case 0x100: case 0x104: case 0x108: case 0x10C:
                timersUpdate();
                return tCounter[(off - 0x100) >> 2];
            case 0x130: return ~keys & 0x3FF;
            case 0x200: return ie;
            case 0x202: return iff;
            case 0x208: return ime ? 1 : 0;
            case 0x084: return (io[0x84 >> 1] & 0x80) | apu.status();
            default:
                if (off >= 0x90 && off < 0xA0) return apu.readWave(off);
                if (off >= 0xB0 && off < 0xE0) {
                    int r = (off - 0xB0) % 12;
                    return r == 10 ? io[off >> 1] : 0; // sólo CNT_H se puede leer
                }
                return io[off >> 1];
        }
    }

    // ------------------------------------------------------------------ escritura

    void write32(int a, int v) {
        switch (a >>> 24) {
            case 2: ewram[(a & 0x3FFFC) >> 2] = v; break;
            case 3: iwram[(a & 0x7FFC) >> 2] = v; break;
            case 4:
                if ((a & 0xFFFFFF) < 0x400) ioWrite32(a & 0x3FC, v);
                break;
            case 5: pal[(a & 0x3FC) >> 2] = v; break;
            case 6: {
                int o = a & 0x1FFFC;
                if (o >= 0x18000) o -= 0x8000;
                vram[o >> 2] = v;
                break;
            }
            case 7: oam[(a & 0x3FC) >> 2] = v; break;
            case 13:
                if (save.isEeprom(a, romSize)) save.eepromWrite(v & 1);
                break;
            case 14: case 15: save.write8(a, v >>> ((a & 3) << 3)); break;
            default: break;
        }
    }

    void write16(int a, int v) {
        v &= 0xFFFF;
        switch (a >>> 24) {
            case 2: {
                int i = (a & 0x3FFFC) >> 2, sh = (a & 2) << 3;
                ewram[i] = (ewram[i] & ~(0xFFFF << sh)) | (v << sh);
                break;
            }
            case 3: {
                int i = (a & 0x7FFC) >> 2, sh = (a & 2) << 3;
                iwram[i] = (iwram[i] & ~(0xFFFF << sh)) | (v << sh);
                break;
            }
            case 4:
                if ((a & 0xFFFFFF) < 0x400) ioWrite16(a & 0x3FE, v);
                break;
            case 5: {
                int i = (a & 0x3FC) >> 2, sh = (a & 2) << 3;
                pal[i] = (pal[i] & ~(0xFFFF << sh)) | (v << sh);
                break;
            }
            case 6: {
                int o = a & 0x1FFFC;
                if (o >= 0x18000) o -= 0x8000;
                int i = o >> 2, sh = (a & 2) << 3;
                vram[i] = (vram[i] & ~(0xFFFF << sh)) | (v << sh);
                break;
            }
            case 7: {
                int i = (a & 0x3FC) >> 2, sh = (a & 2) << 3;
                oam[i] = (oam[i] & ~(0xFFFF << sh)) | (v << sh);
                break;
            }
            case 13:
                if (save.isEeprom(a, romSize)) save.eepromWrite(v & 1);
                break;
            case 14: case 15: save.write8(a, v >>> ((a & 1) << 3)); break;
            default: break;
        }
    }

    void write8(int a, int v) {
        v &= 0xFF;
        switch (a >>> 24) {
            case 2: {
                int i = (a & 0x3FFFC) >> 2, sh = (a & 3) << 3;
                ewram[i] = (ewram[i] & ~(0xFF << sh)) | (v << sh);
                break;
            }
            case 3: {
                int i = (a & 0x7FFC) >> 2, sh = (a & 3) << 3;
                iwram[i] = (iwram[i] & ~(0xFF << sh)) | (v << sh);
                break;
            }
            case 4:
                if ((a & 0xFFFFFF) < 0x400) ioWrite8(a & 0x3FF, v);
                break;
            case 5:
                write16(a & ~1, v * 0x0101);
                break;
            case 6: {
                int o = a & 0x1FFFF;
                int limit = (io[0] & 7) >= 3 ? 0x14000 : 0x10000;
                if (o < limit) write16(a & ~1, v * 0x0101);
                break;
            }
            case 14: case 15: save.write8(a, v); break;
            default: break; // OAM y ROM ignoran escrituras de 8 bits
        }
    }

    private void ioWrite8(int off, int v) {
        if (off == 0x301) { // HALTCNT
            halted = (ie & iff) == 0;
            return;
        }
        if (off == 0x300) return;
        if (off >= 0xA0 && off < 0xA8) {
            apu.fifoWrite8((off >= 0xA4) ? 1 : 0, v);
            return;
        }
        if (off == 0x202 || off == 0x203) {
            iff &= ~(v << ((off & 1) << 3));
            updateIrq();
            return;
        }
        int idx = off >> 1;
        int old = io[idx];
        int nv = (off & 1) == 0 ? (old & 0xFF00) | v : (old & 0x00FF) | (v << 8);
        ioWrite16(off & ~1, nv);
    }

    private void ioWrite32(int off, int v) {
        if (off >= 0xA0 && off < 0xA8) {
            apu.fifoWrite32(off >= 0xA4 ? 1 : 0, v);
            return;
        }
        ioWrite16(off, v & 0xFFFF);
        ioWrite16(off + 2, v >>> 16);
    }

    private void ioWrite16(int off, int v) {
        int idx = off >> 1;
        switch (off) {
            case 0x004:
                io[idx] = v & 0xFFF8;
                return;
            case 0x006:
                return;
            case 0x028: case 0x02A: case 0x02C: case 0x02E:
            case 0x038: case 0x03A: case 0x03C: case 0x03E:
                io[idx] = v;
                ppu.refChanged(off);
                return;
            case 0x100: case 0x104: case 0x108: case 0x10C:
                tReload[(off - 0x100) >> 2] = v;
                io[idx] = v;
                return;
            case 0x102: case 0x106: case 0x10A: case 0x10E:
                timerControlWrite((off - 0x102) >> 2, v);
                return;
            case 0x132:
                io[idx] = v;
                keyIrqCheck();
                return;
            case 0x200:
                ie = v & 0x3FFF;
                io[idx] = ie;
                updateIrq();
                return;
            case 0x202:
                iff &= ~v;
                updateIrq();
                return;
            case 0x208:
                ime = (v & 1) != 0;
                updateIrq();
                return;
            case 0x300:
                halted = (ie & iff) == 0;
                return;
            default:
                break;
        }
        if (off >= 0xB0 && off < 0xE0) {
            int ch = (off - 0xB0) / 12, r = (off - 0xB0) % 12;
            io[idx] = v;
            if (r == 10) dmaControlWrite(ch, v);
            return;
        }
        if (off >= 0x60 && off < 0xB0) {
            apu.sync(cycles);
            io[idx] = v;
            if (off >= 0x90 && off < 0xA0) apu.writeWave(off, v);
            else if (off >= 0xA0) {
                apu.fifoWrite8(off >= 0xA4 ? 1 : 0, v & 0xFF);
                apu.fifoWrite8(off >= 0xA4 ? 1 : 0, v >>> 8);
            }
            else apu.write(off, v);
            return;
        }
        io[idx] = v;
    }

    // ------------------------------------------------------------------ DMA

    private void dmaControlWrite(int ch, int v) {
        int baseIdx = (0xB0 + 12 * ch) >> 1;
        // el bit de habilitación pasó de 0 a 1 ya se decidió antes de guardar; recalculamos con latch propio
        if ((v & 0x8000) != 0 && !dmaActive[ch]) {
            dmaActive[ch] = true;
            int src = io[baseIdx] | (io[baseIdx + 1] << 16);
            int dst = io[baseIdx + 2] | (io[baseIdx + 3] << 16);
            dmaSrc[ch] = src & (ch == 0 ? 0x07FFFFFF : 0x0FFFFFFF);
            dmaDst[ch] = dst & (ch == 3 ? 0x0FFFFFFF : 0x07FFFFFF);
            dmaCnt[ch] = dmaCount(ch);
            if (((v >> 12) & 3) == 0) dmaRun(ch);
        } else if ((v & 0x8000) == 0) {
            dmaActive[ch] = false;
        }
    }

    private final boolean[] dmaActive = new boolean[4];

    private int dmaCount(int ch) {
        int baseIdx = (0xB0 + 12 * ch) >> 1;
        int c = io[baseIdx + 4] & (ch == 3 ? 0xFFFF : 0x3FFF);
        if (c == 0) c = ch == 3 ? 0x10000 : 0x4000;
        return c;
    }

    void dmaTrigger(int timing) {
        for (int ch = 0; ch < 4; ch++) {
            if (!dmaActive[ch]) continue;
            int ctrl = io[((0xB0 + 12 * ch) >> 1) + 5];
            if (((ctrl >> 12) & 3) == timing) dmaRun(ch);
        }
    }

    /** Pide datos al FIFO A (0) o B (1): dispara el DMA de sonido que escribe en él. */
    void fifoRequest(int which) {
        int target = 0x040000A0 + 4 * which;
        for (int ch = 1; ch <= 2; ch++) {
            if (!dmaActive[ch]) continue;
            int ctrl = io[((0xB0 + 12 * ch) >> 1) + 5];
            if (((ctrl >> 12) & 3) == 3 && (dmaDst[ch] & ~3) == target) dmaRun(ch);
        }
    }

    private void dmaRun(int ch) {
        int baseIdx = (0xB0 + 12 * ch) >> 1;
        int ctrl = io[baseIdx + 5];
        int timing = (ctrl >> 12) & 3;
        boolean fifo = timing == 3 && (ch == 1 || ch == 2);
        int cnt = fifo ? 4 : dmaCnt[ch];
        boolean w32 = fifo || (ctrl & 0x400) != 0;
        int dctl = fifo ? 2 : (ctrl >> 5) & 3;
        int sctl = (ctrl >> 7) & 3;
        int step = w32 ? 4 : 2;
        int sinc = sctl == 1 ? -step : sctl == 2 ? 0 : step;
        int dinc = dctl == 1 ? -step : dctl == 2 ? 0 : step;
        int src = dmaSrc[ch], dst = dmaDst[ch];
        if (ch == 3 && !fifo) {
            if ((dst >>> 24) == 13 && save.isEeprom(dst, romSize)) save.eepromDmaHint(cnt, true);
        }
        if (w32) {
            for (int i = 0; i < cnt; i++) {
                write32(dst & ~3, read32(src & ~3));
                src += sinc;
                dst += dinc;
            }
        } else {
            for (int i = 0; i < cnt; i++) {
                write16(dst & ~1, read16(src & ~1));
                src += sinc;
                dst += dinc;
            }
        }
        cycles += 4 + cnt * (w32 ? 3 : 2);
        dmaSrc[ch] = src;
        dmaDst[ch] = dst;
        if ((ctrl & 0x4000) != 0) raiseIrq(0x100 << ch);
        if ((ctrl & 0x200) != 0 && timing != 0) {
            dmaCnt[ch] = dmaCount(ch);
            if (dctl == 3) {
                int d = io[baseIdx + 2] | (io[baseIdx + 3] << 16);
                dmaDst[ch] = d & (ch == 3 ? 0x0FFFFFFF : 0x07FFFFFF);
            }
        } else {
            dmaActive[ch] = false;
            io[baseIdx + 5] &= ~0x8000;
        }
    }

    // ------------------------------------------------------------------ temporizadores

    private void timerControlWrite(int t, int v) {
        timersUpdate();
        boolean was = (tCtrl[t] & 0x80) != 0;
        tCtrl[t] = v & 0xC7;
        io[(0x102 + t * 4) >> 1] = v & 0xC7;
        tShift[t] = PRESCALE[v & 3];
        if (!was && (v & 0x80) != 0) {
            tCounter[t] = tReload[t];
            tLast[t] = cycles;
        }
        timerSchedule();
    }

    void timersUpdate() {
        long now = cycles;
        for (int t = 0; t < 4; t++) {
            if ((tCtrl[t] & 0x80) == 0) continue;
            if (t > 0 && (tCtrl[t] & 4) != 0) continue;
            long ticks = (now - tLast[t]) >> tShift[t];
            if (ticks > 0) {
                tLast[t] += ticks << tShift[t];
                tickTimer(t, ticks);
            }
        }
        timerSchedule();
    }

    void timerSchedule() {
        long nx = Long.MAX_VALUE;
        for (int t = 0; t < 4; t++) {
            if ((tCtrl[t] & 0x80) == 0) continue;
            if (t > 0 && (tCtrl[t] & 4) != 0) continue;
            long ov = tLast[t] + ((long) (0x10000 - tCounter[t]) << tShift[t]);
            if (ov < nx) nx = ov;
        }
        timerNext = nx;
    }

    private void tickTimer(int t, long ticks) {
        long total = tCounter[t] + ticks;
        if (total < 0x10000) {
            tCounter[t] = (int) total;
            return;
        }
        long period = 0x10000 - tReload[t];
        long over = total - 0x10000;
        long n = 1 + over / period;
        tCounter[t] = (int) (tReload[t] + over % period);
        overflow(t, (int) n);
    }

    private void overflow(int t, int n) {
        if (t < 2) {
            apu.sync(cycles);
            int req = apu.timerOverflow(t, n);
            if ((req & 1) != 0) fifoRequest(0);
            if ((req & 2) != 0) fifoRequest(1);
        }
        if ((tCtrl[t] & 0x40) != 0) raiseIrq(0x08 << t);
        if (t < 3 && (tCtrl[t + 1] & 0x80) != 0 && (tCtrl[t + 1] & 4) != 0) tickTimer(t + 1, n);
    }

    // ------------------------------------------------------------------ restauración

    void resetIo() {
        java.util.Arrays.fill(io, 0);
        java.util.Arrays.fill(dmaActive, false);
        for (int i = 0; i < 4; i++) { tReload[i] = tCounter[i] = tCtrl[i] = 0; tShift[i] = 0; tLast[i] = 0; }
        timerNext = Long.MAX_VALUE;
        io[0] = 0x0080;
        io[0x88 >> 1] = 0x200;
        io[0x20 >> 1] = io[0x26 >> 1] = 0x100;
        io[0x30 >> 1] = io[0x36 >> 1] = 0x100;
        ie = iff = 0;
        ime = false;
        halted = false;
        irqLine = false;
        waitMask = 0;
        keys = 0;
    }

    void saveState(java.io.DataOutputStream o) throws java.io.IOException {
        for (int x : ewram) o.writeInt(x);
        for (int x : iwram) o.writeInt(x);
        for (int x : pal) o.writeInt(x);
        for (int x : vram) o.writeInt(x);
        for (int x : oam) o.writeInt(x);
        for (int x : io) o.writeInt(x);
        o.writeLong(cycles);
        o.writeBoolean(halted);
        o.writeBoolean(ime);
        o.writeInt(ie);
        o.writeInt(iff);
        o.writeInt(waitMask);
        o.writeInt(waitPc);
        o.writeInt(vcount);
        o.writeInt(dispstatFlags);
        for (int i = 0; i < 4; i++) {
            o.writeInt(dmaSrc[i]);
            o.writeInt(dmaDst[i]);
            o.writeInt(dmaCnt[i]);
            o.writeBoolean(dmaActive[i]);
            o.writeInt(tReload[i]);
            o.writeInt(tCounter[i]);
            o.writeInt(tCtrl[i]);
            o.writeLong(tLast[i]);
            o.writeInt(tShift[i]);
        }
        save.saveState(o);
    }

    void loadState(java.io.DataInputStream in) throws java.io.IOException {
        for (int i = 0; i < ewram.length; i++) ewram[i] = in.readInt();
        for (int i = 0; i < iwram.length; i++) iwram[i] = in.readInt();
        for (int i = 0; i < pal.length; i++) pal[i] = in.readInt();
        for (int i = 0; i < vram.length; i++) vram[i] = in.readInt();
        for (int i = 0; i < oam.length; i++) oam[i] = in.readInt();
        for (int i = 0; i < io.length; i++) io[i] = in.readInt();
        cycles = in.readLong();
        halted = in.readBoolean();
        ime = in.readBoolean();
        ie = in.readInt();
        iff = in.readInt();
        waitMask = in.readInt();
        waitPc = in.readInt();
        vcount = in.readInt();
        dispstatFlags = in.readInt();
        for (int i = 0; i < 4; i++) {
            dmaSrc[i] = in.readInt();
            dmaDst[i] = in.readInt();
            dmaCnt[i] = in.readInt();
            dmaActive[i] = in.readBoolean();
            tReload[i] = in.readInt();
            tCounter[i] = in.readInt();
            tCtrl[i] = in.readInt();
            tLast[i] = in.readLong();
            tShift[i] = in.readInt();
        }
        save.loadState(in);
        timerSchedule();
        updateIrq();
    }
}
