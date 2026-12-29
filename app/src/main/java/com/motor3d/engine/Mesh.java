package com.motor3d.engine;

import android.opengl.GLES20;
import java.io.*;
import java.nio.*;
import java.util.*;

/** Malla de triángulos: posición(3), normal(3), uv(2) por vértice. */
public class Mesh {
    static final int STRIDE = 8 * 4;
    private final float[] data;
    private int vbo;
    private int generation = -1;

    public Mesh(float[] data) { this.data = data; }

    void bind(int gen, int aPos, int aNormal) {
        if (generation != gen) { // primera vez, o Android destruyó el contexto OpenGL
            int[] id = new int[1];
            GLES20.glGenBuffers(1, id, 0);
            vbo = id[0];
            FloatBuffer b = ByteBuffer.allocateDirect(data.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            b.put(data).position(0);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo);
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, data.length * 4, b, GLES20.GL_STATIC_DRAW);
            generation = gen;
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, STRIDE, 0);
        GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, STRIDE, 12);
    }

    int count() { return data.length / 8; }

    private static void vertex(List<Float> out, float[] p, float[] n, float u, float v) {
        for (float f : p) out.add(f);
        for (float f : n) out.add(f);
        out.add(u);
        out.add(v);
    }

    private static Mesh of(List<Float> l) {
        float[] a = new float[l.size()];
        for (int i = 0; i < a.length; i++) a[i] = l.get(i);
        return new Mesh(a);
    }

    /** Cubo de lado 1 centrado en el origen. */
    public static Mesh cube() {
        float[][][] faces = { // normal, eje u, eje v
            {{0,0,1},{1,0,0},{0,1,0}}, {{0,0,-1},{-1,0,0},{0,1,0}},
            {{1,0,0},{0,0,-1},{0,1,0}}, {{-1,0,0},{0,0,1},{0,1,0}},
            {{0,1,0},{1,0,0},{0,0,-1}}, {{0,-1,0},{1,0,0},{0,0,1}}};
        int[][] corners = {{-1,-1},{1,-1},{1,1},{-1,-1},{1,1},{-1,1}};
        List<Float> out = new ArrayList<>();
        for (float[][] f : faces)
            for (int[] c : corners) {
                float[] p = new float[3];
                for (int i = 0; i < 3; i++) p[i] = (f[0][i] + f[1][i] * c[0] + f[2][i] * c[1]) * 0.5f;
                vertex(out, p, f[0], (c[0] + 1) / 2f, (1 - c[1]) / 2f);
            }
        return of(out);
    }

    /** Esfera de diámetro 1. */
    public static Mesh sphere(int slices, int stacks) {
        List<Float> out = new ArrayList<>();
        int[][] quad = {{0,0},{1,1},{1,0},{0,0},{0,1},{1,1}};
        for (int j = 0; j < stacks; j++)
            for (int i = 0; i < slices; i++)
                for (int[] q : quad) {
                    float u = (i + q[0]) / (float) slices, v = (j + q[1]) / (float) stacks;
                    double a = u * Math.PI * 2, b = v * Math.PI;
                    float[] n = {(float) (Math.sin(b) * Math.cos(a)), (float) Math.cos(b), (float) (-Math.sin(b) * Math.sin(a))};
                    vertex(out, new float[]{n[0] / 2, n[1] / 2, n[2] / 2}, n, u, v);
                }
        return of(out);
    }

    /** Carga un .obj (v, vt, vn, f). Las caras de más de 3 lados se triangulan. */
    public static Mesh obj(InputStream in) throws IOException {
        List<float[]> v = new ArrayList<>(), vt = new ArrayList<>(), vn = new ArrayList<>();
        List<Float> out = new ArrayList<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"))) {
            String line;
            while ((line = r.readLine()) != null) {
                String[] t = line.trim().split("\\s+");
                if (t[0].equals("v")) v.add(floats(t, 3));
                else if (t[0].equals("vt")) vt.add(floats(t, 2));
                else if (t[0].equals("vn")) vn.add(floats(t, 3));
                else if (t[0].equals("f"))
                    for (int i = 2; i < t.length - 1; i++) {
                        String[] tri = {t[1], t[i], t[i + 1]};
                        float[][] p = new float[3][];
                        for (int k = 0; k < 3; k++) p[k] = v.get(index(tri[k].split("/")[0], v.size()));
                        float[] flat = normal(p[0], p[1], p[2]);
                        for (int k = 0; k < 3; k++) {
                            String[] s = tri[k].split("/");
                            float[] uv = s.length > 1 && !s[1].isEmpty() ? vt.get(index(s[1], vt.size())) : new float[]{0, 0};
                            float[] n = s.length > 2 ? vn.get(index(s[2], vn.size())) : flat;
                            vertex(out, p[k], n, uv[0], 1 - uv[1]);
                        }
                    }
            }
        }
        return of(out);
    }

    private static int index(String s, int size) {
        int i = Integer.parseInt(s);
        return i < 0 ? size + i : i - 1;
    }

    private static float[] floats(String[] t, int n) {
        float[] f = new float[n];
        for (int i = 0; i < n; i++) f[i] = Float.parseFloat(t[i + 1]);
        return f;
    }

    private static float[] normal(float[] a, float[] b, float[] c) {
        float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
        float vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
        float x = uy * vz - uz * vy, y = uz * vx - ux * vz, z = ux * vy - uy * vx;
        float l = (float) Math.sqrt(x * x + y * y + z * z);
        if (l == 0) l = 1;
        return new float[]{x / l, y / l, z / l};
    }
}
