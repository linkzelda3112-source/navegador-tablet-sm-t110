package com.motor3d.engine;

import android.view.MotionEvent;

/** Joystick virtual en la mitad izquierda y botón de acción en la derecha. */
public class Input {
    public volatile float stickX, stickY;   // -1..1 (stickY positivo = hacia abajo)
    private final boolean[] pressed = new boolean[3];
    volatile float originX = -1, originY, knobX, knobY;
    private int stickId = -1;

    /** true una sola vez por cada toque del botón i. */
    public synchronized boolean take(int i) {
        boolean p = pressed[i];
        pressed[i] = false;
        return p;
    }

    private synchronized void press(int i) { pressed[i] = true; }

    /** Centro x, centro y, radio de cada botón. El primero es el grande. */
    static float[] button(int i, int w, int h, float r) {
        if (i == 0) return new float[]{w - r * 1.4f, h - r * 1.4f, r * 0.85f};
        if (i == 1) return new float[]{w - r * 3.2f, h - r * 1.0f, r * 0.65f};
        return new float[]{w - r * 1.1f, h - r * 3.3f, r * 0.65f};
    }

    boolean touch(MotionEvent e, int width, int height, float radius, int buttons) {
        int action = e.getActionMasked(), i = e.getActionIndex();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            if (e.getX(i) < width / 2f && stickId == -1) {
                stickId = e.getPointerId(i);
                originX = knobX = e.getX(i);
                originY = knobY = e.getY(i);
            } else {
                int hit = 0; // tocar fuera de los botones también ataca
                for (int b = 1; b < buttons; b++) {
                    float[] p = button(b, width, height, radius);
                    if (Math.hypot(e.getX(i) - p[0], e.getY(i) - p[1]) < p[2] * 1.2f) hit = b;
                }
                press(hit);
            }
        } else if (action == MotionEvent.ACTION_MOVE) {
            int p = e.findPointerIndex(stickId);
            if (p >= 0) {
                float dx = e.getX(p) - originX, dy = e.getY(p) - originY;
                float len = (float) Math.hypot(dx, dy);
                if (len > radius) { dx *= radius / len; dy *= radius / len; }
                knobX = originX + dx;
                knobY = originY + dy;
                stickX = dx / radius;
                stickY = dy / radius;
            }
        } else if (action == MotionEvent.ACTION_CANCEL || e.getPointerId(i) == stickId) {
            reset();
        }
        return true;
    }

    void reset() {
        stickId = -1;
        originX = -1;
        stickX = stickY = 0;
    }
}
