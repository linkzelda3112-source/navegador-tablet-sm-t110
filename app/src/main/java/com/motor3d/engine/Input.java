package com.motor3d.engine;

import android.view.MotionEvent;

/** Joystick virtual en la mitad izquierda y botón de acción en la derecha. */
public class Input {
    public volatile float stickX, stickY;   // -1..1 (stickY positivo = hacia abajo)
    private volatile boolean pressed;
    volatile float originX = -1, originY, knobX, knobY;
    private int stickId = -1;

    /** true una sola vez por cada toque del botón. */
    public boolean takeAction() {
        boolean p = pressed;
        pressed = false;
        return p;
    }

    boolean touch(MotionEvent e, int width, float radius) {
        int action = e.getActionMasked(), i = e.getActionIndex();
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
            if (e.getX(i) < width / 2f && stickId == -1) {
                stickId = e.getPointerId(i);
                originX = knobX = e.getX(i);
                originY = knobY = e.getY(i);
            } else pressed = true;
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
