package com.cubimundo;

/** Cámara en tercera persona. yaw = hacia dónde mira. */
final class Camera {
    float yaw = (float) Math.PI, pitch = 0.42f, dist = 8f;
    final float[] proj = new float[16], view = new float[16], vp = new float[16];

    void update(float tx, float ty, float tz, float aspect) {
        float flat = (float) Math.cos(pitch) * dist;
        float ex = tx - (float) Math.sin(yaw) * flat;
        float ey = ty + (float) Math.sin(pitch) * dist;
        float ez = tz - (float) Math.cos(yaw) * flat;
        M4.perspective(proj, 58, aspect, 0.5f, 140);
        M4.lookAt(view, ex, ey, ez, tx, ty, tz);
        M4.mul(vp, proj, view);
    }
}
