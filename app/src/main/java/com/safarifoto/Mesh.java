package com.safarifoto;

import java.util.Arrays;
import java.util.Random;

/** Malla de triangulos con color por vertice y sombreado plano (estilo de pocos poligonos). */
final class Mesh {
    float[] v = new float[9 * 3 * 4096];
    int n;                       // cantidad de floats usados
    float jit = .06f;            // variacion de color por triangulo
    private final Random rnd = new Random(11);
    private int mode;            // 1 = normal hacia afuera del centro, 2 = normal hacia arriba
    private float ox, oy, oz;

    int vertices() { return n / 9; }

    void out(float x, float y, float z) { mode = 1; ox = x; oy = y; oz = z; }
    void up() { mode = 2; }

    void tri(float[] a, float[] b, float[] c, float r, float g, float bl) {
        float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
        float wx = c[0] - a[0], wy = c[1] - a[1], wz = c[2] - a[2];
        float nx = uy * wz - uz * wy, ny = uz * wx - ux * wz, nz = ux * wy - uy * wx;
        float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1e-6f) return;
        nx /= l; ny /= l; nz /= l;
        if (mode == 2) {
            if (ny < 0) { nx = -nx; ny = -ny; nz = -nz; }
        } else if (mode == 1) {
            float mx = (a[0] + b[0] + c[0]) / 3 - ox, my = (a[1] + b[1] + c[1]) / 3 - oy, mz = (a[2] + b[2] + c[2]) / 3 - oz;
            if (nx * mx + ny * my + nz * mz < 0) { nx = -nx; ny = -ny; nz = -nz; }
        }
        float k = 1 + jit * (rnd.nextFloat() * 2 - 1);
        r = clamp(r * k); g = clamp(g * k); bl = clamp(bl * k);
        if (n + 27 > v.length) v = Arrays.copyOf(v, v.length * 2);
        put(a, nx, ny, nz, r, g, bl);
        put(b, nx, ny, nz, r, g, bl);
        put(c, nx, ny, nz, r, g, bl);
    }

    private static float clamp(float x) { return x < 0 ? 0 : x > 1 ? 1 : x; }

    private void put(float[] p, float nx, float ny, float nz, float r, float g, float b) {
        v[n++] = p[0]; v[n++] = p[1]; v[n++] = p[2];
        v[n++] = nx; v[n++] = ny; v[n++] = nz;
        v[n++] = r; v[n++] = g; v[n++] = b;
    }

    static float[] p(float x, float y, float z) { return new float[]{x, y, z}; }

    void quad(float[] a, float[] b, float[] c, float[] d, float r, float g, float bl) {
        tri(a, b, c, r, g, bl);
        tri(a, c, d, r, g, bl);
    }

    void ellipsoid(float cx, float cy, float cz, float rx, float ry, float rz, int lon, int lat,
                   float r, float g, float b) {
        out(cx, cy, cz);
        for (int j = 0; j < lat; j++) {
            double p0 = -Math.PI / 2 + Math.PI * j / lat, p1 = -Math.PI / 2 + Math.PI * (j + 1) / lat;
            for (int i = 0; i < lon; i++) {
                double t0 = 2 * Math.PI * i / lon, t1 = 2 * Math.PI * (i + 1) / lon;
                float[] a = pt(cx, cy, cz, rx, ry, rz, t0, p0), bb = pt(cx, cy, cz, rx, ry, rz, t1, p0);
                float[] c = pt(cx, cy, cz, rx, ry, rz, t1, p1), d = pt(cx, cy, cz, rx, ry, rz, t0, p1);
                tri(a, bb, c, r, g, b);
                tri(a, c, d, r, g, b);
            }
        }
    }

    private static float[] pt(float cx, float cy, float cz, float rx, float ry, float rz, double th, double ph) {
        return p(cx + rx * (float) (Math.cos(ph) * Math.cos(th)), cy + ry * (float) Math.sin(ph),
                cz + rz * (float) (Math.cos(ph) * Math.sin(th)));
    }

    /** Cono con la base en y = cy. */
    void cone(float cx, float cy, float cz, float r, float h, int seg, float cr, float cg, float cb) {
        out(cx, cy + h * .35f, cz);
        float[] apex = p(cx, cy + h, cz), base = p(cx, cy, cz);
        for (int i = 0; i < seg; i++) {
            double a0 = 2 * Math.PI * i / seg, a1 = 2 * Math.PI * (i + 1) / seg;
            float[] p0 = p(cx + r * (float) Math.cos(a0), cy, cz + r * (float) Math.sin(a0));
            float[] p1 = p(cx + r * (float) Math.cos(a1), cy, cz + r * (float) Math.sin(a1));
            tri(apex, p0, p1, cr, cg, cb);
            tri(base, p0, p1, cr * .7f, cg * .7f, cb * .7f);
        }
    }

    /** Cilindro con la base en y = cy. */
    void cylinder(float cx, float cy, float cz, float r, float h, int seg, float cr, float cg, float cb) {
        out(cx, cy + h / 2, cz);
        float[] top = p(cx, cy + h, cz), base = p(cx, cy, cz);
        for (int i = 0; i < seg; i++) {
            double a0 = 2 * Math.PI * i / seg, a1 = 2 * Math.PI * (i + 1) / seg;
            float x0 = cx + r * (float) Math.cos(a0), z0 = cz + r * (float) Math.sin(a0);
            float x1 = cx + r * (float) Math.cos(a1), z1 = cz + r * (float) Math.sin(a1);
            quad(p(x0, cy, z0), p(x1, cy, z1), p(x1, cy + h, z1), p(x0, cy + h, z0), cr, cg, cb);
            tri(top, p(x0, cy + h, z0), p(x1, cy + h, z1), cr * 1.1f, cg * 1.1f, cb * 1.1f);
            tri(base, p(x0, cy, z0), p(x1, cy, z1), cr * .6f, cg * .6f, cb * .6f);
        }
    }
}
