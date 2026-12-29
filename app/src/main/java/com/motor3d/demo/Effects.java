package com.motor3d.demo;

import com.motor3d.engine.*;
import java.util.Random;

/** Partículas de luz reutilizables: llamas, chispas y energía. */
class Effects {
    private static final int MAX = 180;
    private final Node[] node = new Node[MAX];
    private final float[] vx = new float[MAX], vy = new float[MAX], vz = new float[MAX];
    private final float[] life = new float[MAX], total = new float[MAX], size = new float[MAX];
    private final Random random = new Random();
    private int next;

    Effects(Scene scene) {
        Mesh ball = Mesh.sphere(6, 4);
        for (int i = 0; i < MAX; i++) {
            node[i] = scene.add(new Node(ball));
            node[i].additive = true;
            node[i].visible = false;
        }
    }

    void spawn(float x, float y, float z, float dx, float dy, float dz, float s, float seconds, int color) {
        int i = next = (next + 1) % MAX;
        node[i].at(x, y, z).color(color).visible = true;
        vx[i] = dx; vy[i] = dy; vz[i] = dz;
        size[i] = s;
        life[i] = total[i] = seconds;
    }

    /** Estallido en todas direcciones. */
    void burst(float x, float y, float z, int count, float speed, float s, int color) {
        for (int k = 0; k < count; k++)
            spawn(x, y, z, around() * speed, around() * speed * 0.6f + speed * 0.3f, around() * speed,
                s * (0.5f + random.nextFloat()), 0.25f + random.nextFloat() * 0.35f, color);
    }

    float around() { return random.nextFloat() * 2 - 1; }

    void update(float dt) {
        for (int i = 0; i < MAX; i++) {
            if (life[i] <= 0) continue;
            life[i] -= dt;
            if (life[i] <= 0) { node[i].visible = false; continue; }
            float k = life[i] / total[i];
            node[i].x += vx[i] * dt;
            node[i].y += vy[i] * dt;
            node[i].z += vz[i] * dt;
            node[i].alpha = k * 0.85f;
            node[i].size(size[i] * (0.4f + 0.6f * k));
        }
    }
}
