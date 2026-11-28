package com.gbahub.core;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/** Sonido: 4 canales PSG (2 cuadrados, onda, ruido) y 2 canales de sonido directo (FIFO A/B). Salida 32768 Hz estéreo. */
final class Apu {
    static final int RATE = 32768;
    private static final int CYC = 512; // ciclos de CPU por muestra (16777216 / 32768)

    final Bus bus;
    long nextSample;
    final short[] out = new short[8192 * 2];
    int outLen;

    private int seqCounter, seqStep;
    private int cntL, cntH, cntX;

    private static final int[][] DUTY = {
            {0, 0, 0, 0, 0, 0, 0, 1}, {1, 0, 0, 0, 0, 0, 0, 1}, {1, 0, 0, 0, 0, 1, 1, 1}, {0, 1, 1, 1, 1, 1, 1, 0}};
    private static final float[] PSG_VOL = {0.25f, 0.5f, 1f, 1f};

    private static final class Square {
        boolean enabled, dac, lenEn, sweepOn;
        int duty, vol, initVol, envDir, envStep, envTimer, len, freq, pos, acc;
        int shadow, sweepTimer, sweepShift, sweepDir, sweepTime;

        void save(DataOutputStream o) throws IOException {
            o.writeBoolean(enabled); o.writeBoolean(dac); o.writeBoolean(lenEn); o.writeBoolean(sweepOn);
            int[] v = {duty, vol, initVol, envDir, envStep, envTimer, len, freq, pos, acc, shadow, sweepTimer, sweepShift, sweepDir, sweepTime};
            for (int x : v) o.writeInt(x);
        }

        void load(DataInputStream in) throws IOException {
            enabled = in.readBoolean(); dac = in.readBoolean(); lenEn = in.readBoolean(); sweepOn = in.readBoolean();
            duty = in.readInt(); vol = in.readInt(); initVol = in.readInt(); envDir = in.readInt(); envStep = in.readInt();
            envTimer = in.readInt(); len = in.readInt(); freq = in.readInt(); pos = in.readInt(); acc = in.readInt();
            shadow = in.readInt(); sweepTimer = in.readInt(); sweepShift = in.readInt(); sweepDir = in.readInt(); sweepTime = in.readInt();
        }
    }

    private final Square sq1 = new Square(), sq2 = new Square();

    // canal 3 (onda)
    private boolean waveEnabled, waveDac, waveLenEn, wave64, waveForce75;
    private int waveBank, waveVolCode, waveLen, waveFreq, wavePos, waveAcc;
    private final int[][] waveRam = new int[2][16];

    // canal 4 (ruido)
    private boolean noiseEnabled, noiseLenEn, noiseWidth7;
    private int noiseVol, noiseInit, noiseEnvDir, noiseEnvStep, noiseEnvTimer, noiseLen, noiseR, noiseS, noiseAcc, lfsr = 0x7FFF;

    // FIFOs de sonido directo
    private final byte[][] fifo = new byte[2][32];
    private final int[] fHead = new int[2], fCount = new int[2];
    private final byte[] fOut = new byte[2];

    Apu(Bus bus) {
        this.bus = bus;
    }

    void reset() {
        nextSample = bus.cycles;
        outLen = 0;
        seqCounter = seqStep = 0;
        cntL = cntH = cntX = 0;
        sq1.enabled = sq2.enabled = false;
        waveEnabled = noiseEnabled = false;
        fHead[0] = fHead[1] = fCount[0] = fCount[1] = 0;
        fOut[0] = fOut[1] = 0;
    }

    // ------------------------------------------------------------------ registros

    int status() {
        return (sq1.enabled ? 1 : 0) | (sq2.enabled ? 2 : 0) | (waveEnabled ? 4 : 0) | (noiseEnabled ? 8 : 0);
    }

    void write(int off, int v) {
        switch (off) {
            case 0x60:
                sq1.sweepShift = v & 7;
                sq1.sweepDir = (v >> 3) & 1;
                sq1.sweepTime = (v >> 4) & 7;
                break;
            case 0x62: squareEnv(sq1, v); break;
            case 0x64: squareFreq(sq1, v, true); break;
            case 0x68: squareEnv(sq2, v); break;
            case 0x6C: squareFreq(sq2, v, false); break;
            case 0x70:
                wave64 = (v & 0x20) != 0;
                waveBank = (v >> 6) & 1;
                waveDac = (v & 0x80) != 0;
                if (!waveDac) waveEnabled = false;
                break;
            case 0x72:
                waveLen = 256 - (v & 0xFF);
                waveVolCode = (v >> 13) & 3;
                waveForce75 = (v & 0x8000) != 0;
                break;
            case 0x74:
                waveFreq = v & 0x7FF;
                waveLenEn = (v & 0x4000) != 0;
                if ((v & 0x8000) != 0 && waveDac) {
                    waveEnabled = true;
                    if (waveLen == 0) waveLen = 256;
                    wavePos = 0;
                    waveAcc = 0;
                }
                break;
            case 0x78:
                noiseLen = 64 - (v & 63);
                noiseEnvStep = (v >> 8) & 7;
                noiseEnvDir = (v >> 11) & 1;
                noiseInit = (v >> 12) & 15;
                if ((v & 0xF800) == 0) noiseEnabled = false;
                break;
            case 0x7C:
                noiseR = v & 7;
                noiseWidth7 = (v & 8) != 0;
                noiseS = (v >> 4) & 15;
                noiseLenEn = (v & 0x4000) != 0;
                if ((v & 0x8000) != 0 && (io(0x78) & 0xF800) != 0) {
                    noiseEnabled = true;
                    if (noiseLen == 0) noiseLen = 64;
                    noiseVol = noiseInit;
                    noiseEnvTimer = noiseEnvStep == 0 ? 8 : noiseEnvStep;
                    lfsr = noiseWidth7 ? 0x7F : 0x7FFF;
                    noiseAcc = 0;
                }
                break;
            case 0x80: cntL = v; break;
            case 0x82:
                cntH = v;
                if ((v & 0x800) != 0) { fCount[0] = 0; fHead[0] = 0; fOut[0] = 0; }
                if ((v & 0x8000) != 0) { fCount[1] = 0; fHead[1] = 0; fOut[1] = 0; }
                break;
            case 0x84:
                cntX = v & 0x80;
                if (cntX == 0) {
                    sq1.enabled = sq2.enabled = waveEnabled = noiseEnabled = false;
                }
                break;
            default:
                break;
        }
    }

    private int io(int off) {
        return bus.io[off >> 1];
    }

    private void squareEnv(Square s, int v) {
        s.len = 64 - (v & 63);
        s.duty = (v >> 6) & 3;
        s.envStep = (v >> 8) & 7;
        s.envDir = (v >> 11) & 1;
        s.initVol = (v >> 12) & 15;
        s.dac = (v & 0xF800) != 0;
        if (!s.dac) s.enabled = false;
    }

    private void squareFreq(Square s, int v, boolean sweep) {
        s.freq = v & 0x7FF;
        s.lenEn = (v & 0x4000) != 0;
        if ((v & 0x8000) != 0 && s.dac) {
            s.enabled = true;
            if (s.len == 0) s.len = 64;
            s.vol = s.initVol;
            s.envTimer = s.envStep == 0 ? 8 : s.envStep;
            s.acc = 0;
            if (sweep) {
                s.shadow = s.freq;
                s.sweepTimer = s.sweepTime == 0 ? 8 : s.sweepTime;
                s.sweepOn = s.sweepTime != 0 || s.sweepShift != 0;
                if (s.sweepShift != 0) {
                    int nf = s.sweepDir == 1 ? s.shadow - (s.shadow >> s.sweepShift) : s.shadow + (s.shadow >> s.sweepShift);
                    if (nf > 2047) s.enabled = false;
                }
            }
        }
    }

    int readWave(int off) {
        int b = waveBank ^ 1;
        int i = (off - 0x90) & 14;
        return waveRam[b][i] | (waveRam[b][i + 1] << 8);
    }

    void writeWave(int off, int v) {
        int b = waveBank ^ 1;
        int i = (off - 0x90) & 14;
        waveRam[b][i] = v & 0xFF;
        waveRam[b][i + 1] = (v >> 8) & 0xFF;
    }

    // ------------------------------------------------------------------ FIFO

    void fifoWrite32(int w, int v) {
        for (int i = 0; i < 4; i++) push(w, (byte) (v >> (8 * i)));
    }

    void fifoWrite8(int w, int v) {
        push(w, (byte) v);
    }

    private void push(int w, byte b) {
        if (fCount[w] < 32) {
            fifo[w][(fHead[w] + fCount[w]) & 31] = b;
            fCount[w]++;
        }
    }

    /** Un temporizador desbordó n veces. Devuelve una máscara con los FIFO que necesitan datos (bit0=A, bit1=B). */
    int timerOverflow(int t, int n) {
        int req = 0;
        for (int w = 0; w < 2; w++) {
            if (((cntH >> (10 + 4 * w)) & 1) != t) continue;
            for (int k = 0; k < n; k++) {
                if (fCount[w] > 0) {
                    fOut[w] = fifo[w][fHead[w]];
                    fHead[w] = (fHead[w] + 1) & 31;
                    fCount[w]--;
                }
            }
            if (fCount[w] <= 16) req |= 1 << w;
        }
        return req;
    }

    // ------------------------------------------------------------------ generación

    void sync(long now) {
        while (nextSample <= now) {
            genSample();
            nextSample += CYC;
        }
    }

    private void clockLength() {
        if (sq1.lenEn && sq1.len > 0 && --sq1.len == 0) sq1.enabled = false;
        if (sq2.lenEn && sq2.len > 0 && --sq2.len == 0) sq2.enabled = false;
        if (waveLenEn && waveLen > 0 && --waveLen == 0) waveEnabled = false;
        if (noiseLenEn && noiseLen > 0 && --noiseLen == 0) noiseEnabled = false;
    }

    private void clockEnvelope() {
        envTick(sq1);
        envTick(sq2);
        if (noiseEnvStep != 0 && noiseEnabled && --noiseEnvTimer <= 0) {
            noiseEnvTimer = noiseEnvStep;
            if (noiseEnvDir == 1 && noiseVol < 15) noiseVol++;
            else if (noiseEnvDir == 0 && noiseVol > 0) noiseVol--;
        }
    }

    private void envTick(Square s) {
        if (s.envStep == 0 || !s.enabled) return;
        if (--s.envTimer <= 0) {
            s.envTimer = s.envStep;
            if (s.envDir == 1 && s.vol < 15) s.vol++;
            else if (s.envDir == 0 && s.vol > 0) s.vol--;
        }
    }

    private void clockSweep() {
        Square s = sq1;
        if (!s.sweepOn || !s.enabled) return;
        if (--s.sweepTimer > 0) return;
        s.sweepTimer = s.sweepTime == 0 ? 8 : s.sweepTime;
        if (s.sweepTime == 0) return;
        int delta = s.shadow >> s.sweepShift;
        int nf = s.sweepDir == 1 ? s.shadow - delta : s.shadow + delta;
        if (nf > 2047) { s.enabled = false; return; }
        if (s.sweepShift != 0 && nf >= 0) {
            s.shadow = nf;
            s.freq = nf;
        }
    }

    private float square(Square s) {
        if (!s.enabled) return 0f;
        int period = 16 * (2048 - s.freq);
        s.acc += CYC;
        int steps = s.acc / period;
        s.acc -= steps * period;
        s.pos = (s.pos + steps) & 7;
        float a = s.vol / 15f;
        return DUTY[s.duty][s.pos] != 0 ? a : -a;
    }

    private void genSample() {
        if (++seqCounter >= 64) {
            seqCounter = 0;
            seqStep = (seqStep + 1) & 7;
            if ((seqStep & 1) == 0) clockLength();
            if (seqStep == 2 || seqStep == 6) clockSweep();
            if (seqStep == 7) clockEnvelope();
        }
        float l = 0f, r = 0f;
        if (cntX != 0) {
            float c1 = square(sq1), c2 = square(sq2), c3 = 0f, c4 = 0f;
            if (waveEnabled) {
                int period = 8 * (2048 - waveFreq);
                waveAcc += CYC;
                int steps = waveAcc / period;
                waveAcc -= steps * period;
                wavePos = (wavePos + steps) % (wave64 ? 64 : 32);
                int bank = wave64 ? (wavePos >> 5) : waveBank;
                int idx = wavePos & 31;
                int by = waveRam[bank][idx >> 1];
                int nib = (idx & 1) == 0 ? by >> 4 : by & 15;
                float vol = waveForce75 ? 0.75f : (waveVolCode == 0 ? 0f : waveVolCode == 1 ? 1f : waveVolCode == 2 ? 0.5f : 0.25f);
                c3 = (nib / 7.5f - 1f) * vol;
            }
            if (noiseEnabled) {
                int base = noiseR == 0 ? 16 : 32 * noiseR;
                int period = base << (noiseS + 1);
                noiseAcc += CYC;
                int steps = noiseAcc / period;
                noiseAcc -= steps * period;
                for (int i = 0; i < steps && i < 64; i++) {
                    int x = (lfsr & 1) ^ ((lfsr >> 1) & 1);
                    lfsr = (lfsr >> 1) | (x << 14);
                    if (noiseWidth7) lfsr = (lfsr & ~0x40) | (x << 6);
                }
                float a = noiseVol / 15f;
                c4 = (lfsr & 1) == 0 ? a : -a;
            }
            float[] c = {c1, c2, c3, c4};
            float pl = 0f, pr = 0f;
            for (int i = 0; i < 4; i++) {
                if (((cntL >> (8 + i)) & 1) != 0) pr += c[i];
                if (((cntL >> (12 + i)) & 1) != 0) pl += c[i];
            }
            float scale = PSG_VOL[cntH & 3] * 0.25f;
            pl *= ((cntL >> 4) & 7) + 1;
            pr *= (cntL & 7) + 1;
            pl = pl / 8f * scale;
            pr = pr / 8f * scale;
            float a = fOut[0] / 128f * ((cntH & 4) != 0 ? 1f : 0.5f);
            float b = fOut[1] / 128f * ((cntH & 8) != 0 ? 1f : 0.5f);
            l = (pl * 0.5f + ((cntH & 0x200) != 0 ? a : 0f) + ((cntH & 0x2000) != 0 ? b : 0f)) * 0.5f;
            r = (pr * 0.5f + ((cntH & 0x100) != 0 ? a : 0f) + ((cntH & 0x1000) != 0 ? b : 0f)) * 0.5f;
        }
        if (outLen + 2 <= out.length) {
            out[outLen++] = (short) (Math.max(-1f, Math.min(1f, l)) * 30000f);
            out[outLen++] = (short) (Math.max(-1f, Math.min(1f, r)) * 30000f);
        }
    }

    // ------------------------------------------------------------------ estados

    void saveState(DataOutputStream o) throws IOException {
        o.writeLong(nextSample);
        o.writeInt(seqCounter); o.writeInt(seqStep); o.writeInt(cntL); o.writeInt(cntH); o.writeInt(cntX);
        sq1.save(o);
        sq2.save(o);
        o.writeBoolean(waveEnabled); o.writeBoolean(waveDac); o.writeBoolean(waveLenEn); o.writeBoolean(wave64); o.writeBoolean(waveForce75);
        o.writeInt(waveBank); o.writeInt(waveVolCode); o.writeInt(waveLen); o.writeInt(waveFreq); o.writeInt(wavePos); o.writeInt(waveAcc);
        for (int b = 0; b < 2; b++) for (int i = 0; i < 16; i++) o.writeInt(waveRam[b][i]);
        o.writeBoolean(noiseEnabled); o.writeBoolean(noiseLenEn); o.writeBoolean(noiseWidth7);
        int[] n = {noiseVol, noiseInit, noiseEnvDir, noiseEnvStep, noiseEnvTimer, noiseLen, noiseR, noiseS, noiseAcc, lfsr};
        for (int x : n) o.writeInt(x);
        for (int w = 0; w < 2; w++) {
            o.write(fifo[w]);
            o.writeInt(fHead[w]);
            o.writeInt(fCount[w]);
            o.writeByte(fOut[w]);
        }
    }

    void loadState(DataInputStream in) throws IOException {
        nextSample = in.readLong();
        seqCounter = in.readInt(); seqStep = in.readInt(); cntL = in.readInt(); cntH = in.readInt(); cntX = in.readInt();
        sq1.load(in);
        sq2.load(in);
        waveEnabled = in.readBoolean(); waveDac = in.readBoolean(); waveLenEn = in.readBoolean(); wave64 = in.readBoolean(); waveForce75 = in.readBoolean();
        waveBank = in.readInt(); waveVolCode = in.readInt(); waveLen = in.readInt(); waveFreq = in.readInt(); wavePos = in.readInt(); waveAcc = in.readInt();
        for (int b = 0; b < 2; b++) for (int i = 0; i < 16; i++) waveRam[b][i] = in.readInt();
        noiseEnabled = in.readBoolean(); noiseLenEn = in.readBoolean(); noiseWidth7 = in.readBoolean();
        noiseVol = in.readInt(); noiseInit = in.readInt(); noiseEnvDir = in.readInt(); noiseEnvStep = in.readInt();
        noiseEnvTimer = in.readInt(); noiseLen = in.readInt(); noiseR = in.readInt(); noiseS = in.readInt();
        noiseAcc = in.readInt(); lfsr = in.readInt();
        for (int w = 0; w < 2; w++) {
            in.readFully(fifo[w]);
            fHead[w] = in.readInt();
            fCount[w] = in.readInt();
            fOut[w] = in.readByte();
        }
        outLen = 0;
    }
}
