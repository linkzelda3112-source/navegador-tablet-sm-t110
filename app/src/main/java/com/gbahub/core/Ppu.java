package com.gbahub.core;

/** Renderizador por líneas: fondos de texto/afines, modos bitmap, sprites, ventanas y mezcla de colores. */
final class Ppu {
    static final int W = 240, H = 160;

    final Bus bus;
    final int[] io, pal, vram, oam;
    /** Imagen final en ARGB8888. */
    final int[] frame = new int[W * H];

    private final int[][] bgLine = new int[4][W];
    private final int[] objLine = new int[W];
    private final int[] objPrio = new int[W];
    private final boolean[] objSemi = new boolean[W];
    private final boolean[] objWin = new boolean[W];
    private final int[] refX = new int[2];
    private final int[] refY = new int[2];
    private final int[] order = new int[4];

    private static final int[] RGB = new int[32768];

    static {
        for (int c = 0; c < 32768; c++) {
            int r = c & 31, g = (c >> 5) & 31, b = (c >> 10) & 31;
            r = (r << 3) | (r >> 2);
            g = (g << 3) | (g >> 2);
            b = (b << 3) | (b >> 2);
            RGB[c] = 0xFF000000 | (r << 16) | (g << 8) | b;
        }
    }

    private static final int[] SPR_W = {8, 16, 32, 64, 16, 32, 32, 64, 8, 8, 16, 32, 0, 0, 0, 0};
    private static final int[] SPR_H = {8, 16, 32, 64, 8, 8, 16, 32, 16, 32, 32, 64, 0, 0, 0, 0};

    Ppu(Bus bus) {
        this.bus = bus;
        this.io = bus.io;
        this.pal = bus.pal;
        this.vram = bus.vram;
        this.oam = bus.oam;
    }

    // ------------------------------------------------------------------ accesos a memoria de video

    private int vram8(int a) {
        a &= 0x1FFFF;
        if (a >= 0x18000) a -= 0x8000;
        return (vram[a >> 2] >>> ((a & 3) << 3)) & 0xFF;
    }

    private int vram16(int a) {
        a &= 0x1FFFE;
        if (a >= 0x18000) a -= 0x8000;
        return (vram[a >> 2] >>> ((a & 2) << 3)) & 0xFFFF;
    }

    private int pal16(int i) {
        return (pal[i >> 1] >>> ((i & 1) << 4)) & 0x7FFF;
    }

    private int oam16(int a) {
        return (oam[a >> 2] >>> ((a & 2) << 3)) & 0xFFFF;
    }

    // ------------------------------------------------------------------ puntos de referencia afines

    void refChanged(int off) {
        int n = off >= 0x38 ? 1 : 0;
        int base = (off >= 0x38 ? 0x38 : 0x28) >> 1;
        refX[n] = ((io[base] | (io[base + 1] << 16)) << 4) >> 4;
        refY[n] = ((io[base + 2] | (io[base + 3] << 16)) << 4) >> 4;
    }

    void vblankStart() {
        refChanged(0x28);
        refChanged(0x38);
    }

    // ------------------------------------------------------------------ línea

    void renderLine(int y) {
        int dispcnt = io[0];
        int base = y * W;
        if ((dispcnt & 0x80) != 0) {
            for (int x = 0; x < W; x++) frame[base + x] = 0xFFFFFFFF;
            advanceRefs();
            return;
        }
        int mode = dispcnt & 7;
        int nOrder = 0;
        boolean[] on = new boolean[4];
        for (int i = 0; i < 4; i++) on[i] = (dispcnt & (0x100 << i)) != 0;
        switch (mode) {
            case 0:
                for (int i = 0; i < 4; i++) if (on[i]) textBg(i, y);
                break;
            case 1:
                if (on[0]) textBg(0, y);
                if (on[1]) textBg(1, y);
                on[3] = false;
                if (on[2]) affineBg(2, y);
                break;
            case 2:
                on[0] = on[1] = false;
                if (on[2]) affineBg(2, y);
                if (on[3]) affineBg(3, y);
                break;
            case 3: case 4: case 5:
                on[0] = on[1] = on[3] = false;
                if (on[2]) bitmapBg(mode, y, (dispcnt & 0x10) != 0 ? 0xA000 : 0);
                break;
            default:
                on[0] = on[1] = on[2] = on[3] = false;
                break;
        }
        // orden de los fondos por prioridad (y por índice en empates)
        for (int p = 0; p < 4; p++) {
            for (int i = 0; i < 4; i++) {
                if (on[i] && (io[(8 >> 1) + i] & 3) == p) order[nOrder++] = i;
            }
        }
        boolean objOn = (dispcnt & 0x1000) != 0;
        if (objOn) renderSprites(y, mode, (dispcnt & 0x40) != 0);
        compose(y, dispcnt, on, nOrder, objOn);
        advanceRefs();
    }

    private void advanceRefs() {
        refX[0] += (short) io[0x22 >> 1];
        refY[0] += (short) io[0x26 >> 1];
        refX[1] += (short) io[0x32 >> 1];
        refY[1] += (short) io[0x36 >> 1];
    }

    // ------------------------------------------------------------------ fondos

    private void textBg(int n, int y) {
        int cnt = io[(8 >> 1) + n];
        int hofs = io[(0x10 >> 1) + 2 * n] & 0x1FF;
        int vofs = io[(0x12 >> 1) + 2 * n] & 0x1FF;
        int charBase = ((cnt >> 2) & 3) * 0x4000;
        int screenBase = ((cnt >> 8) & 0x1F) * 0x800;
        boolean c256 = (cnt & 0x80) != 0;
        int size = cnt >> 14;
        int w = (size & 1) != 0 ? 512 : 256;
        int h = (size & 2) != 0 ? 512 : 256;
        int sy = (y + vofs) & (h - 1);
        int ty = sy >> 3, py = sy & 7;
        int[] line = bgLine[n];
        int lastTx = -1;
        int tile = 0, palBank = 0;
        boolean hf = false;
        int rowBase = 0;
        for (int x = 0; x < W; x++) {
            int sx = (x + hofs) & (w - 1);
            int tx = sx >> 3;
            if (tx != lastTx) {
                lastTx = tx;
                int blk = 0;
                if (w == 512 && tx >= 32) blk = 1;
                if (h == 512 && ty >= 32) blk += (w == 512 ? 2 : 1);
                int e = vram16(screenBase + blk * 0x800 + ((ty & 31) * 32 + (tx & 31)) * 2);
                tile = e & 0x3FF;
                hf = (e & 0x400) != 0;
                palBank = e >> 12;
                int row = (e & 0x800) != 0 ? 7 - py : py;
                rowBase = charBase + tile * (c256 ? 64 : 32) + row * (c256 ? 8 : 4);
            }
            int px = sx & 7;
            if (hf) px = 7 - px;
            int idx;
            if (c256) {
                idx = vram8(rowBase + px);
                line[x] = idx != 0 ? pal16(idx) | 0x8000 : 0;
            } else {
                int b = vram8(rowBase + (px >> 1));
                idx = (px & 1) != 0 ? b >> 4 : b & 15;
                line[x] = idx != 0 ? pal16(palBank * 16 + idx) | 0x8000 : 0;
            }
        }
    }

    private void affineBg(int n, int y) {
        int cnt = io[(8 >> 1) + n];
        int charBase = ((cnt >> 2) & 3) * 0x4000;
        int screenBase = ((cnt >> 8) & 0x1F) * 0x800;
        boolean wrap = (cnt & 0x2000) != 0;
        int dim = 128 << (cnt >> 14);
        int mask = dim - 1;
        int pbase = (n == 2 ? 0x20 : 0x30) >> 1;
        int pa = (short) io[pbase], pc = (short) io[pbase + 2];
        int x = refX[n - 2], yy = refY[n - 2];
        int[] line = bgLine[n];
        int tilesPerRow = dim >> 3;
        for (int sx = 0; sx < W; sx++) {
            int tx = x >> 8, ty = yy >> 8;
            x += pa;
            yy += pc;
            if (!wrap && (tx < 0 || tx >= dim || ty < 0 || ty >= dim)) {
                line[sx] = 0;
                continue;
            }
            tx &= mask;
            ty &= mask;
            int tile = vram8(screenBase + (ty >> 3) * tilesPerRow + (tx >> 3));
            int idx = vram8(charBase + tile * 64 + (ty & 7) * 8 + (tx & 7));
            line[sx] = idx != 0 ? pal16(idx) | 0x8000 : 0;
        }
    }

    private void bitmapBg(int mode, int y, int frameBase) {
        int pa = (short) io[0x20 >> 1], pc = (short) io[0x24 >> 1];
        int x = refX[0], yy = refY[0];
        int[] line = bgLine[2];
        for (int sx = 0; sx < W; sx++) {
            int tx = x >> 8, ty = yy >> 8;
            x += pa;
            yy += pc;
            int c = 0;
            switch (mode) {
                case 3:
                    if (tx >= 0 && tx < 240 && ty >= 0 && ty < 160) c = (vram16((ty * 240 + tx) * 2) & 0x7FFF) | 0x8000;
                    break;
                case 4:
                    if (tx >= 0 && tx < 240 && ty >= 0 && ty < 160) {
                        int idx = vram8(frameBase + ty * 240 + tx);
                        if (idx != 0) c = pal16(idx) | 0x8000;
                    }
                    break;
                default:
                    if (tx >= 0 && tx < 160 && ty >= 0 && ty < 128) c = (vram16(frameBase + (ty * 160 + tx) * 2) & 0x7FFF) | 0x8000;
                    break;
            }
            line[sx] = c;
        }
    }

    // ------------------------------------------------------------------ sprites

    private void renderSprites(int y, int mode, boolean oneD) {
        java.util.Arrays.fill(objLine, 0);
        java.util.Arrays.fill(objPrio, 4);
        java.util.Arrays.fill(objSemi, false);
        java.util.Arrays.fill(objWin, false);
        for (int i = 0; i < 128; i++) {
            int a0 = oam16(i * 8), a1 = oam16(i * 8 + 2), a2 = oam16(i * 8 + 4);
            boolean affine = (a0 & 0x100) != 0;
            if (!affine && (a0 & 0x200) != 0) continue;
            int omode = (a0 >> 10) & 3;
            if (omode == 3) continue;
            int shape = (a0 >> 14) & 3, size = (a1 >> 14) & 3;
            int w = SPR_W[shape * 4 + size], h = SPR_H[shape * 4 + size];
            if (w == 0) continue;
            boolean dbl = affine && (a0 & 0x200) != 0;
            int boxW = dbl ? w * 2 : w, boxH = dbl ? h * 2 : h;
            int dy = (y - (a0 & 0xFF)) & 0xFF;
            if (dy >= boxH) continue;
            int sx0 = a1 & 0x1FF;
            if (sx0 >= 256) sx0 -= 512;
            if (sx0 >= W || sx0 + boxW <= 0) continue;
            int tileNum = a2 & 0x3FF;
            if (mode >= 3 && tileNum < 512) continue;
            int prio = (a2 >> 10) & 3;
            int palBank = a2 >> 12;
            boolean c256 = (a0 & 0x2000) != 0;
            int wT = w >> 3;
            int pa = 0, pb = 0, pc = 0, pd = 0;
            boolean hflip = false, vflip = false;
            if (affine) {
                int g = ((a1 >> 9) & 31) * 32;
                pa = (short) oam16(g + 6);
                pb = (short) oam16(g + 14);
                pc = (short) oam16(g + 22);
                pd = (short) oam16(g + 30);
            } else {
                hflip = (a1 & 0x1000) != 0;
                vflip = (a1 & 0x2000) != 0;
            }
            for (int dx = 0; dx < boxW; dx++) {
                int sx = sx0 + dx;
                if (sx < 0 || sx >= W) continue;
                int tx, ty;
                if (affine) {
                    int cx = dx - boxW / 2, cy = dy - boxH / 2;
                    tx = ((pa * cx + pb * cy) >> 8) + w / 2;
                    ty = ((pc * cx + pd * cy) >> 8) + h / 2;
                    if (tx < 0 || tx >= w || ty < 0 || ty >= h) continue;
                } else {
                    tx = hflip ? w - 1 - dx : dx;
                    ty = vflip ? h - 1 - dy : dy;
                }
                int color;
                if (c256) {
                    int t = oneD ? tileNum + ((ty >> 3) * wT + (tx >> 3)) * 2 : tileNum + (ty >> 3) * 32 + (tx >> 3) * 2;
                    int idx = vram8(0x10000 + (t & 0x3FF) * 32 + (ty & 7) * 8 + (tx & 7));
                    if (idx == 0) continue;
                    color = pal16(256 + idx);
                } else {
                    int t = oneD ? tileNum + (ty >> 3) * wT + (tx >> 3) : tileNum + (ty >> 3) * 32 + (tx >> 3);
                    int b = vram8(0x10000 + (t & 0x3FF) * 32 + (ty & 7) * 4 + ((tx & 7) >> 1));
                    int idx = (tx & 1) != 0 ? b >> 4 : b & 15;
                    if (idx == 0) continue;
                    color = pal16(256 + palBank * 16 + idx);
                }
                if (omode == 2) { // ventana de objetos: sólo marca la máscara
                    objWin[sx] = true;
                    continue;
                }
                if (objLine[sx] == 0 || prio < objPrio[sx]) {
                    objLine[sx] = color | 0x8000;
                    objPrio[sx] = prio;
                    objSemi[sx] = omode == 1;
                }
            }
        }
    }

    // ------------------------------------------------------------------ composición

    private void compose(int y, int dispcnt, boolean[] on, int nOrder, boolean objOn) {
        int base = y * W;
        boolean win0 = (dispcnt & 0x2000) != 0, win1 = (dispcnt & 0x4000) != 0, winObj = (dispcnt & 0x8000) != 0;
        boolean winAny = win0 || win1 || winObj;
        int winin = io[0x48 >> 1], winout = io[0x4A >> 1];
        int w0x1 = 0, w0x2 = 0, w1x1 = 0, w1x2 = 0;
        boolean w0y = false, w1y = false;
        if (win0) {
            int h = io[0x40 >> 1], v = io[0x44 >> 1];
            w0x1 = h >> 8;
            w0x2 = h & 0xFF;
            if (w0x2 > W) w0x2 = W;
            w0y = inRange(y, v >> 8, v & 0xFF, H);
        }
        if (win1) {
            int h = io[0x42 >> 1], v = io[0x46 >> 1];
            w1x1 = h >> 8;
            w1x2 = h & 0xFF;
            if (w1x2 > W) w1x2 = W;
            w1y = inRange(y, v >> 8, v & 0xFF, H);
        }
        int bld = io[0x50 >> 1];
        int bmode = (bld >> 6) & 3;
        int first = bld & 0x3F, second = (bld >> 8) & 0x3F;
        int alpha = io[0x52 >> 1];
        int eva = Math.min(16, alpha & 31), evb = Math.min(16, (alpha >> 8) & 31);
        int evy = Math.min(16, io[0x54 >> 1] & 31);
        int backdrop = pal16(0);

        for (int x = 0; x < W; x++) {
            int mask = 0x3F;
            if (winAny) {
                if (win0 && w0y && inRangeX(x, w0x1, w0x2)) mask = winin & 0x3F;
                else if (win1 && w1y && inRangeX(x, w1x1, w1x2)) mask = (winin >> 8) & 0x3F;
                else if (winObj && objWin[x]) mask = (winout >> 8) & 0x3F;
                else mask = winout & 0x3F;
            }
            int c1 = 0, l1 = 5, c2 = 0, l2 = 5;
            boolean got1 = false, got2 = false;
            int oc = objOn && (mask & 0x10) != 0 ? objLine[x] : 0;
            int op = objPrio[x];
            boolean objUsed = oc == 0;
            for (int k = 0; k < nOrder && !got2; k++) {
                int bi = order[k];
                if (!objUsed && op <= (io[(8 >> 1) + bi] & 3)) {
                    objUsed = true;
                    if (!got1) { c1 = oc; l1 = 4; got1 = true; } else { c2 = oc; l2 = 4; got2 = true; break; }
                }
                if ((mask & (1 << bi)) == 0) continue;
                int c = bgLine[bi][x];
                if (c == 0) continue;
                if (!got1) { c1 = c; l1 = bi; got1 = true; } else { c2 = c; l2 = bi; got2 = true; }
            }
            if (!got2 && !objUsed) {
                if (!got1) { c1 = oc; l1 = 4; got1 = true; } else { c2 = oc; l2 = 4; got2 = true; }
            }
            if (!got1) { c1 = backdrop; l1 = 5; got1 = true; }
            if (!got2) { c2 = backdrop; l2 = 5; }
            int out = c1 & 0x7FFF;
            if ((mask & 0x20) != 0) {
                if (l1 == 4 && objSemi[x] && (second & (1 << l2)) != 0) {
                    out = blend(c1, c2, eva, evb);
                } else if ((first & (1 << l1)) != 0) {
                    switch (bmode) {
                        case 1:
                            if ((second & (1 << l2)) != 0) out = blend(c1, c2, eva, evb);
                            break;
                        case 2: out = brighten(c1, evy); break;
                        case 3: out = darken(c1, evy); break;
                        default: break;
                    }
                }
            }
            frame[base + x] = RGB[out & 0x7FFF];
        }
    }

    private static boolean inRange(int v, int lo, int hi, int limit) {
        if (hi > limit || lo > hi) hi = limit;
        return v >= lo && v < hi;
    }

    private static boolean inRangeX(int x, int x1, int x2) {
        if (x1 <= x2) return x >= x1 && x < x2;
        return x >= x1 || x < x2;
    }

    private static int blend(int a, int b, int eva, int evb) {
        int r = Math.min(31, ((a & 31) * eva + (b & 31) * evb) >> 4);
        int g = Math.min(31, (((a >> 5) & 31) * eva + ((b >> 5) & 31) * evb) >> 4);
        int bl = Math.min(31, (((a >> 10) & 31) * eva + ((b >> 10) & 31) * evb) >> 4);
        return r | (g << 5) | (bl << 10);
    }

    private static int brighten(int c, int y) {
        int r = c & 31, g = (c >> 5) & 31, b = (c >> 10) & 31;
        r += ((31 - r) * y) >> 4;
        g += ((31 - g) * y) >> 4;
        b += ((31 - b) * y) >> 4;
        return r | (g << 5) | (b << 10);
    }

    private static int darken(int c, int y) {
        int r = c & 31, g = (c >> 5) & 31, b = (c >> 10) & 31;
        r -= (r * y) >> 4;
        g -= (g * y) >> 4;
        b -= (b * y) >> 4;
        return r | (g << 5) | (b << 10);
    }

    // ------------------------------------------------------------------ estados

    void saveState(java.io.DataOutputStream o) throws java.io.IOException {
        for (int i = 0; i < 2; i++) { o.writeInt(refX[i]); o.writeInt(refY[i]); }
    }

    void loadState(java.io.DataInputStream in) throws java.io.IOException {
        for (int i = 0; i < 2; i++) { refX[i] = in.readInt(); refY[i] = in.readInt(); }
    }
}
