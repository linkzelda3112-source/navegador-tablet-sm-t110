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
