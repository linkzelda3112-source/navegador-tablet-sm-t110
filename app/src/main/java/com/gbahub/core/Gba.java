package com.gbahub.core;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** Consola Game Boy Advance completa. Uso: loadRom → (setKeys, runFrame, frame, pullAudio) en cada cuadro. */
public final class Gba {
    public static final int W = 240, H = 160;
    public static final int KEY_A = 1, KEY_B = 2, KEY_SELECT = 4, KEY_START = 8, KEY_RIGHT = 16, KEY_LEFT = 32,
            KEY_UP = 64, KEY_DOWN = 128, KEY_R = 256, KEY_L = 512;
    public static final int AUDIO_RATE = Apu.RATE;

    private static final int LINE = 1232, HDRAW = 960, LINES = 228;
    private static final int STATE_MAGIC = 0x47424133; // "GBA3"

    private final Bus bus = new Bus();
    private final Cpu cpu;
    private final Ppu ppu;
    private final Apu apu;
    private boolean loaded;
    private String title = "", code = "";

    public Gba() {
        cpu = new Cpu(bus);
        ppu = new Ppu(bus);
        apu = new Apu(bus);
        bus.cpu = cpu;
        bus.ppu = ppu;
        bus.apu = apu;
    }

    // ------------------------------------------------------------------ cartucho

    /** Carga la ROM (.gba) y reinicia. Devuelve false si el archivo no parece una ROM de GBA. */
    public boolean loadRom(byte[] data) {
        if (data == null || data.length < 0x200 || data.length > 0x2000000) return false;
        bus.loadRom(data);
        title = ascii(data, 0xA0, 12);
        code = ascii(data, 0xAC, 4);
        loaded = true;
        reset();
        return true;
    }

    private static String ascii(byte[] d, int off, int len) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < len && off + i < d.length; i++) {
            int c = d[off + i] & 0xFF;
            if (c == 0) break;
            sb.append(c >= 32 && c < 127 ? (char) c : '?');
        }
        return sb.toString().trim();
    }

    public String title() { return title; }

    public String gameCode() { return code; }

    public String saveType() { return bus.save.typeName(); }

    /** Lee un byte de la RAM del juego (EWRAM 0x02…, IWRAM 0x03…) sin efectos secundarios; sirve para los logros. */
    public int peek8(int addr) {
        int region = addr >>> 24;
        int[] m = region == 3 ? bus.iwram : region == 2 ? bus.ewram : null;
        if (m == null) return 0;
        int a = addr & (region == 3 ? 0x7FFF : 0x3FFFF);
        return (m[a >> 2] >>> ((a & 3) << 3)) & 0xFF;
    }

    /** Escribe un byte en la RAM del juego (solo para pruebas de logros en el ordenador). */
    public void poke8(int addr, int v) {
        int region = addr >>> 24;
        int[] m = region == 3 ? bus.iwram : region == 2 ? bus.ewram : null;
        if (m == null) return;
        int a = addr & (region == 3 ? 0x7FFF : 0x3FFFF);
        int sh = (a & 3) << 3;
        m[a >> 2] = (m[a >> 2] & ~(0xFF << sh)) | ((v & 0xFF) << sh);
    }

    public boolean isLoaded() { return loaded; }

    /** Resumen del estado interno para diagnosticar cuelgues (lo muestra la opción "FPS y datos"). */
    public String debugInfo() {
        return String.format(java.util.Locale.US, "PC=%08X %s modo=%02X DISP=%04X IE=%04X IF=%04X IME=%d BLD=%04X/%02X%s%s",
                cpu.r[15], cpu.fT ? "T" : "A", cpu.mode, bus.io[0], bus.ie, bus.iff, bus.ime ? 1 : 0, bus.io[0x50 >> 1],
                bus.io[0x54 >> 1] & 31, bus.waitMask != 0 ? " ESPERA=" + Integer.toHexString(bus.waitMask) : "", bus.halted ? " HALT" : "");
    }

    public void reset() {
        java.util.Arrays.fill(bus.ewram, 0);
        java.util.Arrays.fill(bus.iwram, 0);
        java.util.Arrays.fill(bus.pal, 0);
        java.util.Arrays.fill(bus.vram, 0);
        java.util.Arrays.fill(bus.oam, 0);
        bus.resetIo();
        bus.cycles = 0;
        bus.vcount = 0;
        bus.dispstatFlags = 0;
        cpu.reset();
        apu.reset();
        java.util.Arrays.fill(ppu.frame, 0xFF000000);
    }

    // ------------------------------------------------------------------ guardado en batería

    public byte[] saveData() { return bus.save.export(); }

    public void loadSave(byte[] d) { bus.save.importData(d); }

    /** True (una sola vez) si el juego escribió en su memoria de guardado desde la última consulta. */
    public boolean takeSaveDirty() { return bus.save.takeDirty(); }

    // ------------------------------------------------------------------ estados rápidos

    public byte[] saveState() {
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream(300 * 1024);
            DataOutputStream o = new DataOutputStream(bo);
            o.writeInt(STATE_MAGIC);
            o.writeInt(romChecksum());
            for (int i = 0; i < 16; i++) o.writeInt(cpu.r[i]);
            for (int i = 0; i < 6; i++) { o.writeInt(cpu.bankR13[i]); o.writeInt(cpu.bankR14[i]); o.writeInt(cpu.spsr[i]); }
            for (int i = 0; i < 5; i++) { o.writeInt(cpu.fiqHi[i]); o.writeInt(cpu.usrHi[i]); }
            o.writeInt(cpu.mode);
            o.writeInt(cpu.getCpsr() & 0xF00000E0);
            bus.saveState(o);
            ppu.saveState(o);
            apu.saveState(o);
            o.flush();
            return bo.toByteArray();
        } catch (IOException e) {
            return null;
        }
    }

    public boolean loadState(byte[] data) {
        if (data == null || !loaded) return false;
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
            if (in.readInt() != STATE_MAGIC || in.readInt() != romChecksum()) return false;
            for (int i = 0; i < 16; i++) cpu.r[i] = in.readInt();
            for (int i = 0; i < 6; i++) { cpu.bankR13[i] = in.readInt(); cpu.bankR14[i] = in.readInt(); cpu.spsr[i] = in.readInt(); }
            for (int i = 0; i < 5; i++) { cpu.fiqHi[i] = in.readInt(); cpu.usrHi[i] = in.readInt(); }
            cpu.mode = in.readInt();
            int flags = in.readInt();
            cpu.fN = flags < 0;
            cpu.fZ = (flags & 0x40000000) != 0;
            cpu.fC = (flags & 0x20000000) != 0;
            cpu.fV = (flags & 0x10000000) != 0;
            cpu.fI = (flags & 0x80) != 0;
            cpu.fF = (flags & 0x40) != 0;
            cpu.fT = (flags & 0x20) != 0;
            bus.loadState(in);
            ppu.loadState(in);
            apu.loadState(in);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    private int romChecksum() {
        int h = bus.romSize;
        for (int i = 0; i < 64 && i < bus.rom.length; i++) h = h * 31 + bus.rom[i];
        return h;
    }

    // ------------------------------------------------------------------ entrada / salida

    public void setKeys(int keys) { bus.setKeys(keys & 0x3FF); }

    /** Imagen actual (240×160, ARGB8888). El arreglo es el mismo en cada cuadro. */
    public int[] frame() { return ppu.frame; }

    /** Copia el audio generado desde la última llamada (estéreo intercalado, 32768 Hz). Devuelve cuántos shorts copió. */
    public int pullAudio(short[] dst) {
        int n = Math.min(dst.length & ~1, apu.outLen);
        System.arraycopy(apu.out, 0, dst, 0, n);
        apu.outLen = 0;
        return n;
    }

    // ------------------------------------------------------------------ ejecución

    private void runUntil(long target) {
        while (bus.cycles < target) {
            long limit = Math.min(target, bus.timerNext);
            if (limit <= bus.cycles) limit = bus.cycles + 1;
            cpu.run(limit);
            if (bus.cycles >= bus.timerNext) bus.timersUpdate();
        }
    }

    /** Emula un cuadro completo (~16.74 ms de la consola). */
    public void runFrame() {
        if (!loaded) return;
        final int[] io = bus.io;
        long frameStart = bus.cycles;
        for (int line = 0; line < LINES; line++) {
            long ls = frameStart + (long) line * LINE;
            bus.vcount = line;
            int flags = bus.dispstatFlags & ~0x2; // sin HBlank
            int lyc = io[2] >> 8;
            if (line == lyc) {
                flags |= 4;
                if ((io[2] & 0x20) != 0) bus.raiseIrq(0x4);
            } else {
                flags &= ~4;
            }
            if (line == 160) {
                flags |= 1;
                if ((io[2] & 0x08) != 0) bus.raiseIrq(0x1);
                ppu.vblankStart();
                bus.dmaTrigger(1);
            } else if (line == 227) {
                flags &= ~1;
            }
            bus.dispstatFlags = flags;

            runUntil(ls + HDRAW);

            bus.dispstatFlags |= 2;
            if ((io[2] & 0x10) != 0) bus.raiseIrq(0x2);
            if (line < 160) {
                ppu.renderLine(line);
                bus.dmaTrigger(2);
            }
            runUntil(ls + LINE);
        }
        apu.sync(bus.cycles);
    }
}
