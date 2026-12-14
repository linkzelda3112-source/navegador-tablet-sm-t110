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

    /** out = a * b (out no puede ser a ni b). */
    static void mul(float[] out, float[] a, float[] b) {
        for (int c = 0; c < 4; c++)
            for (int r = 0; r < 4; r++)
                out[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1]
                        + a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3];
    }
}
