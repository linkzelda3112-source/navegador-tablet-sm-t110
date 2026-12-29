package com.motor3d.engine;

import android.opengl.GLES20;
import java.nio.*;
import java.util.*;

/** Malla de triángulos: posición(3), normal(3), uv(2) por vértice. */
public class Mesh {
    private static final int STRIDE = 8 * 4;
    private final float[] data;
    private int vbo, generation = -1;

    float r = 1, g = 1, b = 1;          // color del material
    Texture texture;
    boolean doubleSided, glow;         // glow: brilla, no le afectan las sombras
    String part = "";                   // pieza articulada a la que pertenece
    float px, py, pz;                    // punto sobre el que gira
    float w = 1, h = 1, d = 1;          // tamaño de la figura completa, para colisiones

    public Mesh(float[] data) { this.data = data; }

    void bind(int gen, int aPos, int aNormal, int aUv) {
        if (generation != gen) { // primera vez, o Android destruyó el contexto OpenGL
            int[] id = new int[1];
            GLES20.glGenBuffers(1, id, 0);
            vbo = id[0];
            FloatBuffer buf = ByteBuffer.allocateDirect(data.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
            buf.put(data).position(0);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo);
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, data.length * 4, buf, GLES20.GL_STATIC_DRAW);
            generation = gen;
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, STRIDE, 0);
        if (aNormal >= 0) GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, STRIDE, 12);
        if (aUv >= 0) GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, STRIDE, 24);
    }

    int count() { return data.length / 8; }

    static void vertex(List<Float> out, float[] p, float[] n, float u, float v) {
        for (float f : p) out.add(f);
        for (float f : n) out.add(f);
        out.add(u);
        out.add(v);
    }

    static float[] array(List<Float> l) {
        float[] a = new float[l.size()];
        for (int i = 0; i < a.length; i++) a[i] = l.get(i);
        return a;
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
        return new Mesh(array(out));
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
        return new Mesh(array(out));
    }
}
