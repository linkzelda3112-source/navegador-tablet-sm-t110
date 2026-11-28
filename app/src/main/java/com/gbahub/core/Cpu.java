package com.gbahub.core;

/**
 * ARM7TDMI: conjunto ARM y Thumb. El tiempo se cuenta de forma aproximada (ciclos por región de memoria),
 * suficiente para que los juegos corran bien sin emular el pipeline.
 */
final class Cpu {
    // Ciclos aproximados por acceso, según la región (a >>> 24) & 15
    static final int[] F16 = {1, 1, 3, 1, 1, 1, 1, 1, 2, 2, 2, 2, 2, 2, 1, 1};
    static final int[] F32 = {1, 1, 6, 1, 1, 2, 2, 1, 4, 4, 4, 4, 4, 4, 1, 1};
    static final int[] D16 = {1, 1, 3, 1, 1, 1, 1, 1, 4, 4, 4, 4, 4, 4, 5, 5};
    static final int[] D32 = {1, 1, 6, 1, 1, 2, 2, 1, 6, 6, 6, 6, 6, 6, 5, 5};

    final Bus bus;
    final int[] r = new int[16];

    // Registros con banco (usr/sys=0, fiq=1, irq=2, svc=3, abt=4, und=5)
    final int[] bankR13 = new int[6];
    final int[] bankR14 = new int[6];
    final int[] spsr = new int[6];
    final int[] fiqHi = new int[5];
    final int[] usrHi = new int[5];

    int mode = 0x1F;
    boolean fN, fZ, fC, fV, fI, fF, fT;
    boolean sc; // carry del desplazador

    Cpu(Bus bus) {
        this.bus = bus;
    }

    // ------------------------------------------------------------------ estado

    static int modeIndex(int m) {
        switch (m & 0x1F) {
            case 0x11: return 1;
            case 0x12: return 2;
            case 0x13: return 3;
            case 0x17: return 4;
            case 0x1B: return 5;
            default: return 0;
        }
    }

    int getCpsr() {
        return (fN ? 0x80000000 : 0) | (fZ ? 0x40000000 : 0) | (fC ? 0x20000000 : 0) | (fV ? 0x10000000 : 0)
                | (fI ? 0x80 : 0) | (fF ? 0x40 : 0) | (fT ? 0x20 : 0) | mode;
    }

    void setCpsr(int v) {
        fN = v < 0;
        fZ = (v & 0x40000000) != 0;
        fC = (v & 0x20000000) != 0;
        fV = (v & 0x10000000) != 0;
        fI = (v & 0x80) != 0;
        fF = (v & 0x40) != 0;
        fT = (v & 0x20) != 0;
        switchMode(v & 0x1F);
    }

    void switchMode(int nm) {
        nm &= 0x1F;
        if (nm == mode) return;
        int oi = modeIndex(mode), ni = modeIndex(nm);
        if (oi != ni) {
            bankR13[oi] = r[13];
            bankR14[oi] = r[14];
            if (oi == 1) {
                for (int i = 0; i < 5; i++) { fiqHi[i] = r[8 + i]; r[8 + i] = usrHi[i]; }
            }
            if (ni == 1) {
                for (int i = 0; i < 5; i++) { usrHi[i] = r[8 + i]; r[8 + i] = fiqHi[i]; }
            }
            r[13] = bankR13[ni];
            r[14] = bankR14[ni];
        }
        mode = nm;
    }

    private int getSpsr() {
        int i = modeIndex(mode);
        return i == 0 ? getCpsr() : spsr[i];
    }

    void reset() {
        for (int i = 0; i < 16; i++) r[i] = 0;
        for (int i = 0; i < 6; i++) { bankR13[i] = 0; bankR14[i] = 0; spsr[i] = 0; }
        mode = 0x1F;
        fN = fZ = fC = fV = fI = fF = fT = false;
        bankR13[2] = 0x03007FA0;
        bankR13[3] = 0x03007FE0;
        r[13] = 0x03007F00;
        r[15] = 0x08000000;
    }

    /** SWI 0x00: reinicia la CPU sin borrar la memoria. */
    void softReset() {
        boolean ewram = bus.read8(0x03007FFA) != 0;
        for (int i = 0x7E00; i < 0x8000; i += 4) bus.iwram[i >> 2] = 0;
        reset();
        if (ewram) r[15] = 0x02000000;
    }

    private boolean cond(int c) {
        switch (c) {
            case 0: return fZ;
            case 1: return !fZ;
            case 2: return fC;
            case 3: return !fC;
            case 4: return fN;
            case 5: return !fN;
            case 6: return fV;
            case 7: return !fV;
            case 8: return fC && !fZ;
            case 9: return !fC || fZ;
            case 10: return fN == fV;
            case 11: return fN != fV;
            case 12: return !fZ && fN == fV;
            case 13: return fZ || fN != fV;
            case 14: return true;
            default: return false;
        }
    }

    // ------------------------------------------------------------------ bucle

    /** Ejecuta instrucciones hasta que el reloj llegue a limit. */
    void run(long limit) {
        final Bus b = bus;
        while (b.cycles < limit) {
            if (b.waitMask != 0 && r[15] == b.waitPc && mode != 0x12) {
                if (Bios.waitSatisfied(this)) {
                    b.waitMask = 0;
                } else if (b.irqLine && !fI) {
                    enterIrq();
                    continue;
                } else {
                    b.cycles = limit;
                    return;
                }
            }
            if (b.halted) {
                if (b.irqLine && !fI) {
                    b.halted = false;
                } else {
                    b.cycles = limit;
                    return;
                }
            }
            if (b.irqLine && !fI) enterIrq();
            if (fT) stepThumb(); else stepArm();
        }
    }

    void enterIrq() {
        int old = getCpsr();
        switchMode(0x12);
        spsr[2] = old;
        r[14] = r[15] + 4;
        fI = true;
        fT = false;
        r[15] = 0x18;
        bus.cycles += 3;
    }

    private void flush() {
        bus.cycles += 2 * (fT ? F16 : F32)[(r[15] >>> 24) & 15];
    }

    private void bx(int addr) {
        if ((addr & 1) != 0) { fT = true; r[15] = addr & ~1; } else { fT = false; r[15] = addr & ~3; }
        flush();
    }

    // ------------------------------------------------------------------ memoria

    private int ld32(int a) {
        bus.cycles += D32[(a >>> 24) & 15];
        int v = bus.read32(a);
        int rot = (a & 3) << 3;
        return rot == 0 ? v : Integer.rotateRight(v, rot);
    }

    private int ld16(int a) {
        bus.cycles += D16[(a >>> 24) & 15];
        int v = bus.read16(a);
        return (a & 1) != 0 ? Integer.rotateRight(v, 8) : v;
    }

    private int ld8(int a) {
        bus.cycles += D16[(a >>> 24) & 15];
        return bus.read8(a);
    }

    private void st32(int a, int v) {
        bus.cycles += D32[(a >>> 24) & 15];
        bus.write32(a & ~3, v);
    }

    private void st16(int a, int v) {
        bus.cycles += D16[(a >>> 24) & 15];
        bus.write16(a & ~1, v);
    }

    private void st8(int a, int v) {
        bus.cycles += D16[(a >>> 24) & 15];
        bus.write8(a, v);
    }

    // ------------------------------------------------------------------ ALU

    private int add(int a, int b) {
        int res = a + b;
        fN = res < 0;
        fZ = res == 0;
        fC = Integer.compareUnsigned(res, a) < 0;
        fV = ((a ^ res) & (b ^ res)) < 0;
        return res;
    }

    private int sub(int a, int b) {
        int res = a - b;
        fN = res < 0;
        fZ = res == 0;
        fC = Integer.compareUnsigned(a, b) >= 0;
        fV = ((a ^ b) & (a ^ res)) < 0;
        return res;
    }

    private int adc(int a, int b) {
        long sum = (a & 0xFFFFFFFFL) + (b & 0xFFFFFFFFL) + (fC ? 1 : 0);
        int res = (int) sum;
        fN = res < 0;
        fZ = res == 0;
        fC = (sum >>> 32) != 0;
        fV = ((a ^ res) & (b ^ res)) < 0;
        return res;
    }

    private int sbc(int a, int b) {
        int borrow = fC ? 0 : 1;
        int res = a - b - borrow;
        fN = res < 0;
        fZ = res == 0;
        fC = (a & 0xFFFFFFFFL) >= (b & 0xFFFFFFFFL) + borrow;
        fV = ((a ^ b) & (a ^ res)) < 0;
        return res;
    }

    private void nz(int v) {
        fN = v < 0;
        fZ = v == 0;
    }

    /** Desplazamiento por registro (cantidad en el byte bajo de Rs). Actualiza sc. */
    private int shiftReg(int type, int v, int amt) {
        if (amt == 0) return v;
        switch (type) {
            case 0:
                if (amt < 32) { sc = ((v >>> (32 - amt)) & 1) != 0; return v << amt; }
                if (amt == 32) { sc = (v & 1) != 0; return 0; }
                sc = false;
                return 0;
            case 1:
                if (amt < 32) { sc = ((v >>> (amt - 1)) & 1) != 0; return v >>> amt; }
                if (amt == 32) { sc = v < 0; return 0; }
                sc = false;
                return 0;
            case 2:
                if (amt < 32) { sc = ((v >> (amt - 1)) & 1) != 0; return v >> amt; }
                sc = v < 0;
                return v >> 31;
            default:
                amt &= 31;
                if (amt == 0) { sc = v < 0; return v; }
                sc = ((v >>> (amt - 1)) & 1) != 0;
                return Integer.rotateRight(v, amt);
        }
    }

    /** Desplazamiento con cantidad inmediata (0 significa 32 / RRX). Actualiza sc. */
    private int shiftImm(int type, int v, int amt) {
        switch (type) {
            case 0:
                if (amt == 0) return v;
                sc = ((v >>> (32 - amt)) & 1) != 0;
                return v << amt;
            case 1:
                if (amt == 0) { sc = v < 0; return 0; }
                sc = ((v >>> (amt - 1)) & 1) != 0;
                return v >>> amt;
            case 2:
                if (amt == 0) { sc = v < 0; return v >> 31; }
                sc = ((v >> (amt - 1)) & 1) != 0;
                return v >> amt;
            default:
                if (amt == 0) {
                    sc = (v & 1) != 0;
                    return (v >>> 1) | (fC ? 0x80000000 : 0);
                }
                sc = ((v >>> (amt - 1)) & 1) != 0;
                return Integer.rotateRight(v, amt);
        }
    }

    private static int mulCycles(int rs) {
        if ((rs >>> 8) == 0 || (rs >>> 8) == 0xFFFFFF) return 1;
        if ((rs >>> 16) == 0 || (rs >>> 16) == 0xFFFF) return 2;
        if ((rs >>> 24) == 0 || (rs >>> 24) == 0xFF) return 3;
        return 4;
    }

    // ------------------------------------------------------------------ ARM

    void stepArm() {
        final Bus b = bus;
        int pc = r[15];
        int op = b.fetch32(pc);
        b.cycles += F32[(pc >>> 24) & 15];
        r[15] = pc + 4;
        int c = op >>> 28;
        if (c != 14 && !cond(c)) return;
        switch ((op >>> 25) & 7) {
            case 0:
                if ((op & 0x0FFFFFF0) == 0x012FFF10) {
                    int rm = op & 15;
                    bx(rm == 15 ? r[15] + 4 : r[rm]);
                    return;
                }
                if ((op & 0x90) == 0x90) {
                    if ((op & 0x60) == 0) {
                        if ((op & 0x0FC000F0) == 0x00000090) mul(op);
                        else if ((op & 0x0F8000F0) == 0x00800090) mulLong(op);
                        else if ((op & 0x0FB00FF0) == 0x01000090) swp(op);
                    } else {
                        halfword(op);
                    }
                } else if ((op & 0x01900000) == 0x01000000) {
                    psr(op, false);
                } else {
                    dataProc(op, false);
                }
                return;
            case 1:
                if ((op & 0x01900000) == 0x01000000) psr(op, true);
                else dataProc(op, true);
                return;
            case 2: ldrstr(op, false); return;
            case 3:
                if ((op & 0x10) == 0) ldrstr(op, true);
                return;
            case 4: block(op); return;
            case 5: {
                int off = (op << 8) >> 6;
                if ((op & 0x01000000) != 0) r[14] = r[15];
                r[15] = r[15] + 4 + off;
                flush();
                return;
            }
            case 7:
                if ((op & 0x01000000) != 0) {
                    b.cycles += 3;
                    Bios.swi(this, (op >>> 16) & 0xFF);
                }
                return;
            default:
                return;
        }
    }

    private void dataProc(int op, boolean imm) {
        int opc = (op >>> 21) & 15;
        boolean s = (op & 0x100000) != 0;
        int rn = (op >>> 16) & 15, rd = (op >>> 12) & 15;
        int a, bv;
        sc = fC;
        if (imm) {
            a = rn == 15 ? r[15] + 4 : r[rn];
            int rot = (op >>> 7) & 0x1E;
            bv = Integer.rotateRight(op & 0xFF, rot);
            if (rot != 0) sc = bv < 0;
        } else {
            int rm = op & 15;
            int type = (op >>> 5) & 3;
            if ((op & 0x10) != 0) {
                bus.cycles += 1;
                a = rn == 15 ? r[15] + 8 : r[rn];
                int v = rm == 15 ? r[15] + 8 : r[rm];
                bv = shiftReg(type, v, r[(op >>> 8) & 15] & 0xFF);
            } else {
                a = rn == 15 ? r[15] + 4 : r[rn];
                int v = rm == 15 ? r[15] + 4 : r[rm];
                bv = shiftImm(type, v, (op >>> 7) & 31);
            }
        }
        int res;
        boolean logical = false, tc = false, tv = false;
        switch (opc) {
            case 0: case 8: res = a & bv; logical = true; break;
            case 1: case 9: res = a ^ bv; logical = true; break;
            case 2: case 10:
                res = a - bv;
                tc = Integer.compareUnsigned(a, bv) >= 0;
                tv = ((a ^ bv) & (a ^ res)) < 0;
                break;
            case 3:
                res = bv - a;
                tc = Integer.compareUnsigned(bv, a) >= 0;
                tv = ((bv ^ a) & (bv ^ res)) < 0;
                break;
            case 4: case 11:
                res = a + bv;
                tc = Integer.compareUnsigned(res, a) < 0;
                tv = ((a ^ res) & (bv ^ res)) < 0;
                break;
            case 5: {
                long sum = (a & 0xFFFFFFFFL) + (bv & 0xFFFFFFFFL) + (fC ? 1 : 0);
                res = (int) sum;
                tc = (sum >>> 32) != 0;
                tv = ((a ^ res) & (bv ^ res)) < 0;
                break;
            }
            case 6: {
                int borrow = fC ? 0 : 1;
                res = a - bv - borrow;
                tc = (a & 0xFFFFFFFFL) >= (bv & 0xFFFFFFFFL) + borrow;
                tv = ((a ^ bv) & (a ^ res)) < 0;
                break;
            }
            case 7: {
                int borrow = fC ? 0 : 1;
                res = bv - a - borrow;
                tc = (bv & 0xFFFFFFFFL) >= (a & 0xFFFFFFFFL) + borrow;
                tv = ((bv ^ a) & (bv ^ res)) < 0;
                break;
            }
            case 12: res = a | bv; logical = true; break;
            case 13: res = bv; logical = true; break;
            case 14: res = a & ~bv; logical = true; break;
            default: res = ~bv; logical = true; break;
        }
        boolean test = opc >= 8 && opc <= 11;
        if (test) {
            fN = res < 0;
            fZ = res == 0;
            if (logical) fC = sc; else { fC = tc; fV = tv; }
            return;
        }
        if (rd == 15) {
            if (s) {
                int i = modeIndex(mode);
                if (i != 0) setCpsr(spsr[i]);
            }
            r[15] = res & (fT ? ~1 : ~3);
            flush();
            return;
        }
        r[rd] = res;
        if (s) {
            fN = res < 0;
            fZ = res == 0;
            if (logical) fC = sc; else { fC = tc; fV = tv; }
        }
    }

    private void psr(int op, boolean imm) {
        boolean useSpsr = (op & 0x400000) != 0;
        if ((op & 0x00200000) == 0) { // MRS
            int rd = (op >>> 12) & 15;
            r[rd] = useSpsr ? getSpsr() : getCpsr();
            return;
        }
        int val;
        if (imm) val = Integer.rotateRight(op & 0xFF, ((op >>> 8) & 15) * 2);
        else { int rm = op & 15; val = rm == 15 ? r[15] + 4 : r[rm]; }
        int mask = 0;
        if ((op & 0x10000) != 0) mask |= 0x000000FF;
        if ((op & 0x20000) != 0) mask |= 0x0000FF00;
        if ((op & 0x40000) != 0) mask |= 0x00FF0000;
        if ((op & 0x80000) != 0) mask |= 0xFF000000;
        if (useSpsr) {
            int i = modeIndex(mode);
            if (i != 0) spsr[i] = (spsr[i] & ~mask) | (val & mask);
        } else {
            if (mode == 0x10) mask &= 0xFF000000;
            setCpsr((getCpsr() & ~mask) | (val & mask));
        }
    }

    private void mul(int op) {
        int rd = (op >>> 16) & 15, rn = (op >>> 12) & 15, rs = (op >>> 8) & 15, rm = op & 15;
        int rsv = r[rs];
        int res = r[rm] * rsv;
        bus.cycles += mulCycles(rsv);
        if ((op & 0x200000) != 0) { res += r[rn]; bus.cycles += 1; }
        r[rd] = res;
        if ((op & 0x100000) != 0) nz(res);
    }

    private void mulLong(int op) {
        int rdHi = (op >>> 16) & 15, rdLo = (op >>> 12) & 15, rs = (op >>> 8) & 15, rm = op & 15;
        boolean signed = (op & 0x400000) != 0;
        boolean acc = (op & 0x200000) != 0;
        long a = r[rm], b = r[rs];
        long res;
        if (signed) res = a * b;
        else res = (a & 0xFFFFFFFFL) * (b & 0xFFFFFFFFL);
        if (acc) res += ((long) r[rdHi] << 32) | (r[rdLo] & 0xFFFFFFFFL);
        r[rdLo] = (int) res;
        r[rdHi] = (int) (res >>> 32);
        bus.cycles += mulCycles(r[rs]) + 1 + (acc ? 1 : 0);
        if ((op & 0x100000) != 0) {
            fN = res < 0;
            fZ = res == 0;
        }
    }

    private void swp(int op) {
        int rn = (op >>> 16) & 15, rd = (op >>> 12) & 15, rm = op & 15;
        int addr = r[rn];
        int tmp;
        if ((op & 0x400000) != 0) {
            tmp = ld8(addr);
            st8(addr, r[rm] & 0xFF);
        } else {
            tmp = ld32(addr);
            st32(addr, r[rm]);
        }
        r[rd] = tmp;
        bus.cycles += 1;
    }

    private void halfword(int op) {
        boolean pre = (op & 0x01000000) != 0, up = (op & 0x00800000) != 0;
        boolean immOff = (op & 0x00400000) != 0, wb = (op & 0x00200000) != 0, load = (op & 0x00100000) != 0;
        int rn = (op >>> 16) & 15, rd = (op >>> 12) & 15;
        int sh = (op >>> 5) & 3;
        int off;
        if (immOff) off = ((op >>> 4) & 0xF0) | (op & 0xF);
        else { int rm = op & 15; off = rm == 15 ? r[15] + 4 : r[rm]; }
        int base = rn == 15 ? r[15] + 4 : r[rn];
        int target = up ? base + off : base - off;
        int addr = pre ? target : base;
        if (load) {
            int v;
            switch (sh) {
                case 1: v = ld16(addr); break;
                case 2: v = (byte) ld8(addr); break;
                default:
                    if ((addr & 1) != 0) v = (byte) ld8(addr);
                    else v = (short) ld16(addr);
                    break;
            }
            bus.cycles += 1;
            if (!pre || wb) r[rn] = target;
            if (rd == 15) {
                r[15] = v & ~3;
                flush();
            } else {
                r[rd] = v;
            }
        } else {
            int v = rd == 15 ? r[15] + 8 : r[rd];
            if (sh == 1) st16(addr, v);
            if (!pre || wb) r[rn] = target;
        }
    }

    private void ldrstr(int op, boolean regOff) {
        boolean pre = (op & 0x01000000) != 0, up = (op & 0x00800000) != 0;
        boolean byteOp = (op & 0x00400000) != 0, wb = (op & 0x00200000) != 0, load = (op & 0x00100000) != 0;
        int rn = (op >>> 16) & 15, rd = (op >>> 12) & 15;
        int off;
        if (!regOff) {
            off = op & 0xFFF;
        } else {
            int rm = op & 15;
            int v = rm == 15 ? r[15] + 4 : r[rm];
            boolean saved = fC;
            off = shiftImm((op >>> 5) & 3, v, (op >>> 7) & 31);
            fC = saved;
        }
        int base = rn == 15 ? r[15] + 4 : r[rn];
        int target = up ? base + off : base - off;
        int addr = pre ? target : base;
        if (load) {
            int v = byteOp ? ld8(addr) : ld32(addr);
            bus.cycles += 1;
            if (!pre || wb) r[rn] = target;
            if (rd == 15) {
                r[15] = v & ~3;
                flush();
            } else {
                r[rd] = v;
            }
        } else {
            int v = rd == 15 ? r[15] + 8 : r[rd];
            if (byteOp) st8(addr, v & 0xFF); else st32(addr, v);
            if (!pre || wb) r[rn] = target;
        }
    }

    private void block(int op) {
        boolean pre = (op & 0x01000000) != 0, up = (op & 0x00800000) != 0;
        boolean sbit = (op & 0x00400000) != 0, wb = (op & 0x00200000) != 0, load = (op & 0x00100000) != 0;
        int rn = (op >>> 16) & 15;
        int list = op & 0xFFFF;
        int base = rn == 15 ? r[15] + 4 : r[rn];
        int n = Integer.bitCount(list);
        int span = n;
        if (list == 0) { list = 0x8000; span = 16; }
        int total = span * 4;
        int start = up ? (pre ? base + 4 : base) : (pre ? base - total : base - total + 4);
        int newBase = up ? base + total : base - total;
        int addr = start;
        bus.cycles += 1;
        if (load) {
            for (int i = 0; i < 16; i++) {
                if ((list & (1 << i)) == 0) continue;
                bus.cycles += D32[(addr >>> 24) & 15];
                int v = bus.read32(addr & ~3);
                addr += 4;
                if (i == 15) {
                    if (sbit) {
                        int mi = modeIndex(mode);
                        if (mi != 0) setCpsr(spsr[mi]);
                    }
                    r[15] = v & (fT ? ~1 : ~3);
                    flush();
                } else {
                    r[i] = v;
                }
            }
            if (wb && (list & (1 << rn)) == 0) r[rn] = newBase;
        } else {
            boolean first = true;
            for (int i = 0; i < 16; i++) {
                if ((list & (1 << i)) == 0) continue;
                int v;
                if (i == 15) v = r[15] + 8;
                else if (i == rn && wb && !first) v = newBase;
                else v = r[i];
                bus.cycles += D32[(addr >>> 24) & 15];
                bus.write32(addr & ~3, v);
                addr += 4;
                if (first && wb) r[rn] = newBase;
                first = false;
            }
            if (wb) r[rn] = newBase;
        }
    }

    // ------------------------------------------------------------------ Thumb

    void stepThumb() {
        final Bus b = bus;
        int pc = r[15];
        int op = b.fetch16(pc);
        b.cycles += F16[(pc >>> 24) & 15];
        r[15] = pc + 2;
        switch (op >>> 11) {
            case 0: case 1: case 2: { // desplazamientos con inmediato
                int rd = op & 7, rs = (op >>> 3) & 7, off = (op >>> 6) & 31;
                int v = r[rs];
                switch (op >>> 11) {
                    case 0:
                        if (off != 0) { fC = ((v >>> (32 - off)) & 1) != 0; v <<= off; }
                        break;
                    case 1:
                        if (off == 0) { fC = v < 0; v = 0; }
                        else { fC = ((v >>> (off - 1)) & 1) != 0; v >>>= off; }
                        break;
                    default:
                        if (off == 0) { fC = v < 0; v >>= 31; }
                        else { fC = ((v >> (off - 1)) & 1) != 0; v >>= off; }
                        break;
                }
                r[rd] = v;
                nz(v);
                return;
            }
            case 3: { // suma / resta
                int rd = op & 7, a = r[(op >>> 3) & 7];
                int n = (op >>> 6) & 7;
                int v = (op & 0x400) != 0 ? n : r[n];
                r[rd] = (op & 0x200) != 0 ? sub(a, v) : add(a, v);
                return;
            }
            case 4: case 5: case 6: case 7: { // MOV/CMP/ADD/SUB con inmediato de 8 bits
                int rd = (op >>> 8) & 7, imm = op & 0xFF;
                switch ((op >>> 11) & 3) {
                    case 0: r[rd] = imm; nz(imm); break;
                    case 1: sub(r[rd], imm); break;
                    case 2: r[rd] = add(r[rd], imm); break;
                    default: r[rd] = sub(r[rd], imm); break;
                }
                return;
            }
            case 8: // ALU o registros altos
                if ((op & 0x400) == 0) thumbAlu(op); else thumbHi(op);
                return;
            case 9: { // LDR relativo a PC
                int rd = (op >>> 8) & 7;
                int addr = ((r[15] + 2) & ~3) + ((op & 0xFF) << 2);
                r[rd] = ld32(addr);
                b.cycles += 1;
                return;
            }
            case 10: case 11: { // carga/almacenamiento con registro
                int rd = op & 7;
                int addr = r[(op >>> 3) & 7] + r[(op >>> 6) & 7];
                if ((op & 0x200) == 0) {
                    switch ((op >>> 10) & 3) {
                        case 0: st32(addr, r[rd]); break;
                        case 1: st8(addr, r[rd] & 0xFF); break;
                        case 2: r[rd] = ld32(addr); b.cycles += 1; break;
                        default: r[rd] = ld8(addr); b.cycles += 1; break;
                    }
                } else {
                    switch ((op >>> 10) & 3) {
                        case 0: st16(addr, r[rd]); break;
                        case 1: r[rd] = (byte) ld8(addr); b.cycles += 1; break;
                        case 2: r[rd] = ld16(addr); b.cycles += 1; break;
                        default:
                            if ((addr & 1) != 0) r[rd] = (byte) ld8(addr);
                            else r[rd] = (short) ld16(addr);
                            b.cycles += 1;
                            break;
                    }
                }
                return;
            }
            case 12: case 13: case 14: case 15: { // LDR/STR con inmediato (palabra y byte)
                int rd = op & 7, rb = r[(op >>> 3) & 7], off = (op >>> 6) & 31;
                switch ((op >>> 11) & 3) {
                    case 0: st32(rb + (off << 2), r[rd]); break;
                    case 1: r[rd] = ld32(rb + (off << 2)); b.cycles += 1; break;
                    case 2: st8(rb + off, r[rd] & 0xFF); break;
                    default: r[rd] = ld8(rb + off); b.cycles += 1; break;
                }
                return;
            }
            case 16: st16(r[(op >>> 3) & 7] + (((op >>> 6) & 31) << 1), r[op & 7]); return;
            case 17: r[op & 7] = ld16(r[(op >>> 3) & 7] + (((op >>> 6) & 31) << 1)); b.cycles += 1; return;
            case 18: st32(r[13] + ((op & 0xFF) << 2), r[(op >>> 8) & 7]); return;
            case 19: r[(op >>> 8) & 7] = ld32(r[13] + ((op & 0xFF) << 2)); b.cycles += 1; return;
            case 20: r[(op >>> 8) & 7] = ((r[15] + 2) & ~3) + ((op & 0xFF) << 2); return;
            case 21: r[(op >>> 8) & 7] = r[13] + ((op & 0xFF) << 2); return;
            case 22: case 23: thumbMisc(op); return;
            case 24: case 25: thumbBlock(op); return;
            case 26: case 27: thumbCond(op); return;
            case 28: // B incondicional
                r[15] = r[15] + 2 + ((op << 21) >> 20);
                flush();
                return;
            case 30: // BL, primera mitad
                r[14] = r[15] + 2 + (((op & 0x7FF) << 21) >> 9);
                return;
            case 31: { // BL, segunda mitad
                int next = r[15];
                r[15] = r[14] + ((op & 0x7FF) << 1);
                r[14] = next | 1;
                flush();
                return;
            }
            default:
                return;
        }
    }

    private void thumbAlu(int op) {
        int rd = op & 7, rs = (op >>> 3) & 7;
        int a = r[rd], bv = r[rs];
        switch ((op >>> 6) & 15) {
            case 0: a &= bv; r[rd] = a; nz(a); break;
            case 1: a ^= bv; r[rd] = a; nz(a); break;
            case 2: bus.cycles += 1; sc = fC; a = shiftReg(0, a, bv & 0xFF); fC = sc; r[rd] = a; nz(a); break;
            case 3: bus.cycles += 1; sc = fC; a = shiftReg(1, a, bv & 0xFF); fC = sc; r[rd] = a; nz(a); break;
            case 4: bus.cycles += 1; sc = fC; a = shiftReg(2, a, bv & 0xFF); fC = sc; r[rd] = a; nz(a); break;
            case 5: r[rd] = adc(a, bv); break;
            case 6: r[rd] = sbc(a, bv); break;
            case 7: bus.cycles += 1; sc = fC; a = shiftReg(3, a, bv & 0xFF); fC = sc; r[rd] = a; nz(a); break;
            case 8: nz(a & bv); break;
            case 9: r[rd] = sub(0, bv); break;
            case 10: sub(a, bv); break;
            case 11: add(a, bv); break;
            case 12: a |= bv; r[rd] = a; nz(a); break;
            case 13: bus.cycles += mulCycles(a); a = bv * a; r[rd] = a; nz(a); break;
            case 14: a &= ~bv; r[rd] = a; nz(a); break;
            default: a = ~bv; r[rd] = a; nz(a); break;
        }
    }

    private void thumbHi(int op) {
        int rd = (op & 7) | ((op >>> 4) & 8);
        int rs = (op >>> 3) & 15;
        int bv = rs == 15 ? r[15] + 2 : r[rs];
        switch ((op >>> 8) & 3) {
            case 0: {
                int a = rd == 15 ? r[15] + 2 : r[rd];
                int res = a + bv;
                if (rd == 15) { r[15] = res & ~1; flush(); } else r[rd] = res;
                break;
            }
            case 1: sub(rd == 15 ? r[15] + 2 : r[rd], bv); break;
            case 2:
                if (rd == 15) { r[15] = bv & ~1; flush(); } else r[rd] = bv;
                break;
            default: bx(bv); break;
        }
    }

    private void thumbMisc(int op) {
        if ((op & 0xFF00) == 0xB000) { // ADD SP, #imm
            int imm = (op & 0x7F) << 2;
            r[13] += (op & 0x80) != 0 ? -imm : imm;
            return;
        }
        if ((op & 0x0600) != 0x0400) return; // sólo PUSH/POP
        int list = op & 0xFF;
        boolean pcLr = (op & 0x100) != 0;
        int n = Integer.bitCount(list) + (pcLr ? 1 : 0);
        if ((op & 0x0800) == 0) { // PUSH
            int addr = r[13] - 4 * n;
            r[13] = addr;
            for (int i = 0; i < 8; i++) {
                if ((list & (1 << i)) == 0) continue;
                st32(addr, r[i]);
                addr += 4;
            }
            if (pcLr) st32(addr, r[14]);
            bus.cycles += 1;
        } else { // POP
            int addr = r[13];
            for (int i = 0; i < 8; i++) {
                if ((list & (1 << i)) == 0) continue;
                bus.cycles += D32[(addr >>> 24) & 15];
                r[i] = bus.read32(addr & ~3);
                addr += 4;
            }
            if (pcLr) {
                bus.cycles += D32[(addr >>> 24) & 15];
                r[15] = bus.read32(addr & ~3) & ~1;
                addr += 4;
                flush();
            }
            r[13] = addr;
            bus.cycles += 1;
        }
    }

    private void thumbBlock(int op) {
        int rb = (op >>> 8) & 7;
        int list = op & 0xFF;
        int addr = r[rb];
        int n = Integer.bitCount(list);
        boolean ld = (op & 0x0800) != 0;
        if (list == 0) {
            // lista vacía: transfiere R15 y suma 0x40
            if (ld) { r[15] = bus.read32(addr & ~3) & ~1; flush(); }
            else bus.write32(addr & ~3, r[15] + 4);
            r[rb] = addr + 0x40;
            return;
        }
        int newBase = addr + 4 * n;
        bus.cycles += 1;
        if (ld) {
            for (int i = 0; i < 8; i++) {
                if ((list & (1 << i)) == 0) continue;
                bus.cycles += D32[(addr >>> 24) & 15];
                r[i] = bus.read32(addr & ~3);
                addr += 4;
            }
            if ((list & (1 << rb)) == 0) r[rb] = newBase;
        } else {
            boolean first = true;
            for (int i = 0; i < 8; i++) {
                if ((list & (1 << i)) == 0) continue;
                int v = (i == rb && !first) ? newBase : r[i];
                bus.cycles += D32[(addr >>> 24) & 15];
                bus.write32(addr & ~3, v);
                addr += 4;
                first = false;
            }
            r[rb] = newBase;
        }
    }

    private void thumbCond(int op) {
        int c = (op >>> 8) & 15;
        if (c == 15) {
            bus.cycles += 3;
            Bios.swi(this, op & 0xFF);
            return;
        }
        if (c == 14 || !cond(c)) return;
        r[15] = r[15] + 2 + (((byte) op) << 1);
        flush();
    }
}
