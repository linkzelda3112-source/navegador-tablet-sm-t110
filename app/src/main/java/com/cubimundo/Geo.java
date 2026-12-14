package com.cubimundo;

import java.util.Arrays;

/** Acumula cubos de color con la luz ya calculada por cara: x,y,z,r,g,b por vértice. */
final class Geo {
    float[] v = new float[4096];
    int n;

    private static final float[] LIGHT = {0.80f, 0.68f, 1.0f, 0.45f, 0.90f, 0.60f};
    // +x, -x, +y, -y, +z, -z
    private static final int[][] FACE = {
            {1,0,1, 1,0,0, 1,1,0, 1,1,1}, {0,0,0, 0,0,1, 0,1,1, 0,1,0},
            {0,1,1, 1,1,1, 1,1,0, 0,1,0}, {0,0,0, 1,0,0, 1,0,1, 0,0,1},
            {0,0,1, 1,0,1, 1,1,1, 0,1,1}, {1,0,0, 0,0,0, 0,1,0, 1,1,0}};
    private static final int[] TRI = {0, 1, 2, 0, 2, 3};

    void clear() { n = 0; }

    int vertices() { return n / 6; }

    /** Cilindro de bordes redondeados, de tamaño 1: la cabeza. */
    void head() {
        float[][] ring = {{0, -0.5f}, {0.38f, -0.5f}, {0.48f, -0.44f}, {0.5f, -0.33f},
                {0.5f, 0.33f}, {0.48f, 0.44f}, {0.38f, 0.5f}, {0, 0.5f}};
        int seg = 16;
        for (int i = 0; i < seg; i++) {
            double a = 2 * Math.PI * i / seg, b = 2 * Math.PI * (i + 1) / seg;
            for (int k = 0; k + 1 < ring.length; k++) {
                float[] p = ring[k], q = ring[k + 1];
                vertex(p, a); vertex(p, b); vertex(q, b);
                vertex(p, a); vertex(q, b); vertex(q, a);
            }
        }
    }

    private void vertex(float[] r, double a) {
        if (n + 6 > v.length) v = Arrays.copyOf(v, v.length * 2);
        float x = (float) Math.sin(a), z = (float) Math.cos(a);
        float side = r[0] / 0.5f;
        float up = r[1] > 0.4f ? (r[1] - 0.4f) * 10 : 0;
        float l = side * (0.74f + 0.16f * Math.max(0, z) - 0.12f * Math.max(0, -z) + 0.06f * x)
                + (1 - side) * 0.9f;
        l = Math.min(1, l + up * 0.1f);
        if (r[1] < -0.4f) l *= 0.7f;
        v[n++] = x * r[0];
        v[n++] = r[1];
        v[n++] = z * r[0];
        v[n++] = l;
        v[n++] = l;
        v[n++] = l;
    }

    void box(float x0, float y0, float z0, float x1, float y1, float z1, int rgb) {
        for (int f = 0; f < 6; f++) face(f, x0, y0, z0, x1, y1, z1, rgb);
    }

    void face(int f, float x0, float y0, float z0, float x1, float y1, float z1, int rgb) {
        if (n + 36 > v.length) v = Arrays.copyOf(v, v.length * 2);
        float l = LIGHT[f] / 255f;
        float r = ((rgb >> 16) & 255) * l, g = ((rgb >> 8) & 255) * l, b = (rgb & 255) * l;
        for (int t : TRI) {
            v[n++] = FACE[f][t * 3] == 0 ? x0 : x1;
            v[n++] = FACE[f][t * 3 + 1] == 0 ? y0 : y1;
            v[n++] = FACE[f][t * 3 + 2] == 0 ? z0 : z1;
            v[n++] = r;
            v[n++] = g;
            v[n++] = b;
        }
    }
}
