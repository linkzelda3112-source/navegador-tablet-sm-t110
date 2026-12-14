package com.cubimundo;

/** Caja sólida (plataforma, pared, bloque). Las móviles oscilan en un eje. */
final class Box {
    static final int SOLID = 0, LAVA = 1, CHECK = 2, GOAL = 3;

    float x0, y0, z0, x1, y1, z1;
    final int color, kind;
    int axis = -1;              // 0 = x, 2 = z
    private float amp, speed, phase, base;
    float dx, dz;               // desplazamiento del último paso

    Box(float x0, float y0, float z0, float x1, float y1, float z1, int color, int kind) {
        this.x0 = x0; this.y0 = y0; this.z0 = z0;
        this.x1 = x1; this.y1 = y1; this.z1 = z1;
        this.color = color;
        this.kind = kind;
    }

    Box moving(int axis, float amp, float speed, float phase) {
        this.axis = axis;
        this.amp = amp;
        this.speed = speed;
        this.phase = phase;
        this.base = axis == 0 ? x0 : z0;
        return this;
    }

    void update(float time) {
        dx = dz = 0;
        if (axis < 0) return;
        float p = base + amp * (float) Math.sin(time * speed + phase);
        if (axis == 0) {
            dx = p - x0;
            x0 += dx;
            x1 += dx;
        } else {
            dz = p - z0;
            z0 += dz;
            z1 += dz;
        }
    }
}
