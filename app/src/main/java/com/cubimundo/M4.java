package com.cubimundo;

/** Matrices 4x4 en orden de columnas (igual que OpenGL). */
final class M4 {
    private M4() {}

    static void perspective(float[] m, float fovY, float aspect, float near, float far) {
        float f = (float) (1.0 / Math.tan(Math.toRadians(fovY) / 2));
        for (int i = 0; i < 16; i++) m[i] = 0;
        m[0] = f / aspect;
        m[5] = f;
        m[10] = (far + near) / (near - far);
        m[11] = -1;
        m[14] = 2 * far * near / (near - far);
    }

    static void lookAt(float[] m, float ex, float ey, float ez, float cx, float cy, float cz) {
        float fx = cx - ex, fy = cy - ey, fz = cz - ez;
        float l = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
        fx /= l; fy /= l; fz /= l;
        float sx = -fz, sz = fx;
        l = (float) Math.sqrt(sx * sx + sz * sz);
        sx /= l; sz /= l;
        float ux = -sz * fy, uy = sz * fx - sx * fz, uz = sx * fy;
        m[0] = sx; m[4] = 0;  m[8] = sz;   m[12] = -(sx * ex + sz * ez);
        m[1] = ux; m[5] = uy; m[9] = uz;   m[13] = -(ux * ex + uy * ey + uz * ez);
        m[2] = -fx; m[6] = -fy; m[10] = -fz; m[14] = fx * ex + fy * ey + fz * ez;
        m[3] = 0;  m[7] = 0;  m[11] = 0;   m[15] = 1;
    }

    /**
     * Matriz de una pieza: base + giroY(yaw) * (pivote + giroX(swing) * (centro + escala * v)).
     * Sirve para que brazos y piernas se balanceen desde el hombro y la cadera.
     */
    static void part(float[] m, float bx, float by, float bz, float yaw,
                     float px, float py, float pz, float swing,
                     float cx, float cy, float cz, float sx, float sy, float sz) {
        float s = (float) Math.sin(yaw), c = (float) Math.cos(yaw);
        float ss = (float) Math.sin(swing), cs = (float) Math.cos(swing);
        // ejes
        set(m, 0, c * sx, 0, -s * sx, 0);
        set(m, 4, s * ss * sy, cs * sy, c * ss * sy, 0);
        set(m, 8, s * cs * sz, -ss * sz, c * cs * sz, 0);
        // posición
        float y = py + cy * cs - cz * ss;
        float z = pz + cy * ss + cz * cs;
        float x = px + cx;
        set(m, 12, bx + x * c + z * s, by + y, bz - x * s + z * c, 1);
    }

    private static void set(float[] m, int i, float x, float y, float z, float w) {
        m[i] = x;
        m[i + 1] = y;
        m[i + 2] = z;
        m[i + 3] = w;
    }

    /** out = a * b (out no puede ser a ni b). */
    static void mul(float[] out, float[] a, float[] b) {
        for (int c = 0; c < 4; c++)
            for (int r = 0; r < 4; r++)
                out[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1]
                        + a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3];
    }
}
