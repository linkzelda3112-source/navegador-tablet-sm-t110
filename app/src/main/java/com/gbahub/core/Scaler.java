package com.gbahub.core;

/**
 * Rescaladores de imagen para los 240×160 de la GBA (Java puro, sin Android, para poder probarlos en cualquier JVM).
 * Los modos 2 a 4 amplían ×3 (720×480) y luego la pantalla los reduce/ajusta con filtro bilineal:
 * así se ve nítido sin el "temblor" de los píxeles que da el escalado por un factor no entero.
 */
public final class Scaler {
    private Scaler() {}

    public static final int W = 240, H = 160, K = 3, OW = W * K, OH = H * K;

    /** 0 vecino más cercano (píxeles nítidos), 1 bilineal (suave), 2 píxel nítido, 3 bordes suavizados, 4 pantalla LCD. */
    public static final int NEAREST = 0, BILINEAR = 1, SHARP = 2, SCALE3X = 3, LCD = 4;

    /** True si el modo necesita la imagen ampliada ×3. */
    public static boolean needsBig(int mode) {
        return mode >= SHARP && mode <= LCD;
    }

    /** Amplía src (240×160) a dst (720×480). Solo para los modos 2, 3 y 4. */
    public static void scale(int mode, int[] src, int[] dst) {
        switch (mode) {
            case SCALE3X: scale3x(src, dst); break;
            case LCD: nearest3(src, dst); lcdGrid(dst); break;
            default: nearest3(src, dst); break;
        }
    }

    private static void nearest3(int[] src, int[] dst) {
        for (int y = 0; y < H; y++) {
            int row0 = y * K * OW;
            int si = y * W;
            for (int x = 0; x < W; x++) {
                int p = src[si + x];
                int o = row0 + x * K;
                dst[o] = p;
                dst[o + 1] = p;
                dst[o + 2] = p;
            }
            System.arraycopy(dst, row0, dst, row0 + OW, OW);
            System.arraycopy(dst, row0, dst, row0 + 2 * OW, OW);
        }
    }

    /** AdvMAME Scale3x: redondea diagonales y esquinas sin mezclar colores (conserva el arte de píxeles). */
    private static void scale3x(int[] s, int[] d) {
        for (int y = 0; y < H; y++) {
            int ym = y > 0 ? y - 1 : 0, yp = y < H - 1 ? y + 1 : H - 1;
            for (int x = 0; x < W; x++) {
                int xm = x > 0 ? x - 1 : 0, xp = x < W - 1 ? x + 1 : W - 1;
                int a = s[ym * W + xm], b = s[ym * W + x], c = s[ym * W + xp];
                int dd = s[y * W + xm], e = s[y * W + x], f = s[y * W + xp];
                int g = s[yp * W + xm], h = s[yp * W + x], i = s[yp * W + xp];
                int e0 = e, e1 = e, e2 = e, e3 = e, e5 = e, e6 = e, e7 = e, e8 = e;
                if (b != h && dd != f) {
                    e0 = dd == b ? dd : e;
                    e1 = (dd == b && e != c) || (b == f && e != a) ? b : e;
                    e2 = b == f ? f : e;
                    e3 = (dd == b && e != g) || (dd == h && e != a) ? dd : e;
                    e5 = (b == f && e != i) || (h == f && e != c) ? f : e;
                    e6 = dd == h ? dd : e;
                    e7 = (dd == h && e != i) || (h == f && e != g) ? h : e;
                    e8 = h == f ? f : e;
                }
                int o = y * K * OW + x * K;
                d[o] = e0;
                d[o + 1] = e1;
                d[o + 2] = e2;
                d[o + OW] = e3;
                d[o + OW + 1] = e;
                d[o + OW + 2] = e5;
                d[o + 2 * OW] = e6;
                d[o + 2 * OW + 1] = e7;
                d[o + 2 * OW + 2] = e8;
            }
        }
    }

    // atenuación de cada sub-píxel del bloque 3×3 (en /256): deja una rejilla fina, como la pantalla de la GBA
    private static final int[] ROW_F = {256, 256, 236};
    private static final int[] COL_F = {256, 256, 242};

    private static void lcdGrid(int[] d) {
        for (int y = 0; y < OH; y++) {
            int rf = ROW_F[y % K];
            int base = y * OW;
            for (int x = 0; x < OW; x++) {
                int f = rf * COL_F[x % K] >> 8;
                if (f == 256) continue;
                int p = d[base + x];
                int r = ((p >> 16) & 255) * f >> 8;
                int g = ((p >> 8) & 255) * f >> 8;
                int b = (p & 255) * f >> 8;
                d[base + x] = 0xFF000000 | (r << 16) | (g << 8) | b;
            }
        }
    }

    // ------------------------------------------------------------------ colores de la pantalla de la GBA

    private static final float[] TO_LIN = new float[256];
    private static final int[] FROM_LIN = new int[4096];

    static {
        for (int i = 0; i < 256; i++) TO_LIN[i] = (float) Math.pow(i / 255.0, 2.2);
        for (int i = 0; i < 4096; i++) FROM_LIN[i] = (int) Math.round(255.0 * Math.pow(i / 4095.0, 1 / 2.2));
    }

    // Matriz (en luz lineal) que imita cómo la pantalla original sin luz propia mezcla y apaga los colores,
    // aplicada a medias (50 %) para que no se vea exagerada en pantallas modernas. Cada fila suma 1: el blanco sigue siendo blanco.
    private static final float M00 = 0.860f, M01 = 0.055f, M02 = 0.085f;
    private static final float M10 = 0.122f, M11 = 0.840f, M12 = 0.038f;
    private static final float M20 = -0.034f, M21 = 0.120f, M22 = 0.914f;

    /** Colores "como en la consola": menos saturados y con el contraste de la pantalla original. */
    public static void colorCorrect(int[] src, int[] dst) {
        for (int i = 0; i < src.length; i++) {
            int p = src[i];
            float r = TO_LIN[(p >> 16) & 255], g = TO_LIN[(p >> 8) & 255], b = TO_LIN[p & 255];
            float rr = M00 * r + M01 * g + M02 * b;
            float gg = M10 * r + M11 * g + M12 * b;
            float bb = M20 * r + M21 * g + M22 * b;
            dst[i] = 0xFF000000 | (lut(rr) << 16) | (lut(gg) << 8) | lut(bb);
        }
    }

    private static int lut(float v) {
        int i = (int) (v * 4095f + 0.5f);
        return FROM_LIN[i < 0 ? 0 : (i > 4095 ? 4095 : i)];
    }
}
