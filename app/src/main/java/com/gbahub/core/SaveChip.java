package com.gbahub.core;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;

/** Memoria de guardado del cartucho: SRAM, Flash (64/128 KB) o EEPROM (512 B / 8 KB). */
final class SaveChip {
    static final int NONE = 0, SRAM = 1, FLASH64 = 2, FLASH128 = 3, EEPROM = 4;

    int type = SRAM;
    byte[] data = new byte[0x8000];
    boolean dirty;

    // Flash
    private int fState;
    private boolean idMode, eraseArmed, writeNext, bankNext;
    private int bank;

    // EEPROM
    private int addrBits; // 0 = aún desconocido
    private final int[] eBuf = new int[100];
    private int eCount;
    private int eReadPos = -1;
    private long eReadData;

    SaveChip() {
        Arrays.fill(data, (byte) 0xFF);
    }

    static SaveChip detect(byte[] rom) {
        int type = SRAM;
        boolean found = false;
        int n = rom.length - 12;
        for (int i = 0; i < n && !found; i += 1) {
            byte c = rom[i];
            if (c == 'E' && match(rom, i, "EEPROM_V")) { type = EEPROM; found = true; }
            else if (c == 'S' && (match(rom, i, "SRAM_V") || match(rom, i, "SRAM_F_V"))) { type = SRAM; found = true; }
            else if (c == 'F') {
                if (match(rom, i, "FLASH1M_V")) { type = FLASH128; found = true; }
                else if (match(rom, i, "FLASH512_V") || match(rom, i, "FLASH_V")) { type = FLASH64; found = true; }
            }
        }
        SaveChip s = new SaveChip();
        s.type = type;
        switch (type) {
            case FLASH64: s.data = new byte[0x10000]; break;
            case FLASH128: s.data = new byte[0x20000]; break;
            case EEPROM: s.data = new byte[0x2000]; break;
            default: s.data = new byte[0x8000]; break;
        }
        Arrays.fill(s.data, (byte) 0xFF);
        return s;
    }

    private static boolean match(byte[] b, int at, String s) {
        if (at + s.length() > b.length) return false;
        for (int i = 0; i < s.length(); i++) if (b[at + i] != s.charAt(i)) return false;
        return true;
    }

    String typeName() {
        switch (type) {
            case FLASH64: return "Flash 64 KB";
            case FLASH128: return "Flash 128 KB";
            case EEPROM: return "EEPROM";
            default: return "SRAM";
        }
    }

    // ------------------------------------------------------------------ importar / exportar

    byte[] export() {
        if (type == EEPROM) {
            int size = addrBits == 6 ? 0x200 : 0x2000;
            return Arrays.copyOf(data, size);
        }
        return data.clone();
    }

    void importData(byte[] b) {
        if (b == null || b.length == 0) return;
        if (type == EEPROM) {
            if (b.length <= 0x200) addrBits = 6; else addrBits = 14;
        }
        System.arraycopy(b, 0, data, 0, Math.min(b.length, data.length));
    }

    boolean takeDirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    // ------------------------------------------------------------------ SRAM / Flash

    int read8(int a) {
        switch (type) {
            case SRAM: return data[a & 0x7FFF] & 0xFF;
            case FLASH64: case FLASH128: {
                int off = a & 0xFFFF;
                if (idMode && off < 2) {
                    if (type == FLASH64) return off == 0 ? 0x32 : 0x1B;
                    return off == 0 ? 0x62 : 0x13;
                }
                return data[(bank << 16) + off] & 0xFF;
            }
            default: return 0xFF;
        }
    }

    void write8(int a, int v) {
        v &= 0xFF;
        switch (type) {
            case SRAM:
                data[a & 0x7FFF] = (byte) v;
                dirty = true;
                break;
            case FLASH64: case FLASH128: flashWrite(a & 0xFFFF, v); break;
            default: break;
        }
    }

    private void flashWrite(int off, int v) {
        if (writeNext) {
            data[(bank << 16) + off] &= (byte) v;
            writeNext = false;
            dirty = true;
            return;
        }
        if (bankNext && off == 0 && type == FLASH128) {
            bank = v & 1;
            bankNext = false;
            return;
        }
        switch (fState) {
            case 0:
                if (off == 0x5555 && v == 0xAA) fState = 1;
                else if (v == 0xF0) idMode = false;
                break;
            case 1:
                fState = (off == 0x2AAA && v == 0x55) ? 2 : 0;
                break;
            default:
                if (off == 0x5555) {
                    switch (v) {
                        case 0x90: idMode = true; break;
                        case 0xF0: idMode = false; break;
                        case 0x80: eraseArmed = true; break;
                        case 0xA0: writeNext = true; break;
                        case 0xB0: bankNext = true; break;
                        case 0x10:
                            if (eraseArmed) { Arrays.fill(data, (byte) 0xFF); dirty = true; }
                            eraseArmed = false;
                            break;
                        default: break;
                    }
                } else if (eraseArmed && v == 0x30) {
                    int base = (bank << 16) + (off & 0xF000);
                    Arrays.fill(data, base, base + 0x1000, (byte) 0xFF);
                    dirty = true;
                    eraseArmed = false;
                }
                fState = 0;
                break;
        }
    }

    // ------------------------------------------------------------------ EEPROM

    boolean isEeprom(int a, int romSize) {
        return type == EEPROM && (romSize <= 0x1000000 || (a & 0x1FFFF00) == 0x1FFFF00);
    }

    /** Indica el tamaño de la transferencia DMA para deducir si la EEPROM es de 512 B o de 8 KB. */
    void eepromDmaHint(int count, boolean toChip) {
        if (!toChip) return;
        eCount = 0;
        if (addrBits == 0) {
            if (count == 9 || count == 73) addrBits = 6;
            else if (count == 17 || count == 81) addrBits = 14;
        }
    }

    void eepromWrite(int bit) {
        if (eCount >= eBuf.length) eCount = 0;
        eBuf[eCount++] = bit & 1;
        if (eCount < 2) return;
        boolean read = eBuf[0] == 1 && eBuf[1] == 1;
        boolean write = eBuf[0] == 1 && eBuf[1] == 0;
        if (!read && !write) { eCount = 0; return; }
        int bits = addrBits == 0 ? 14 : addrBits;
        int total = read ? 2 + bits + 1 : 2 + bits + 64 + 1;
        if (eCount != total) return;
        int addr = 0;
        for (int i = 0; i < bits; i++) addr = (addr << 1) | eBuf[2 + i];
        addr &= 0x3FF;
        int base = addr * 8;
        if (base + 8 > data.length) base = 0;
        if (read) {
            long v = 0;
            for (int i = 0; i < 8; i++) v = (v << 8) | (data[base + i] & 0xFF);
            eReadData = v;
            eReadPos = 0;
        } else {
            for (int i = 0; i < 8; i++) {
                int b = 0;
                for (int k = 0; k < 8; k++) b = (b << 1) | eBuf[2 + bits + i * 8 + k];
                data[base + i] = (byte) b;
            }
            dirty = true;
        }
        eCount = 0;
    }

    int eepromRead() {
        if (eReadPos < 0) return 1;
        int bit;
        if (eReadPos < 4) bit = 0;
        else bit = (int) ((eReadData >>> (63 - (eReadPos - 4))) & 1);
        eReadPos++;
        if (eReadPos >= 68) eReadPos = -1;
        return bit;
    }

    // ------------------------------------------------------------------ estados

    void saveState(DataOutputStream o) throws IOException {
        o.writeInt(data.length);
        o.write(data);
        o.writeInt(fState);
        o.writeBoolean(idMode);
        o.writeBoolean(eraseArmed);
        o.writeBoolean(writeNext);
        o.writeBoolean(bankNext);
        o.writeInt(bank);
        o.writeInt(addrBits);
        o.writeInt(eCount);
        for (int i = 0; i < eBuf.length; i++) o.writeInt(eBuf[i]);
        o.writeInt(eReadPos);
        o.writeLong(eReadData);
    }

    void loadState(DataInputStream in) throws IOException {
        int len = in.readInt();
        byte[] d = new byte[len];
        in.readFully(d);
        System.arraycopy(d, 0, data, 0, Math.min(len, data.length));
        fState = in.readInt();
        idMode = in.readBoolean();
        eraseArmed = in.readBoolean();
        writeNext = in.readBoolean();
        bankNext = in.readBoolean();
        bank = in.readInt();
        addrBits = in.readInt();
        eCount = in.readInt();
        for (int i = 0; i < eBuf.length; i++) eBuf[i] = in.readInt();
        eReadPos = in.readInt();
        eReadData = in.readLong();
        dirty = true;
    }
}
