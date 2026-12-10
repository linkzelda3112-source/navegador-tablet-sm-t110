package com.kofhub;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import java.util.concurrent.atomic.AtomicInteger;

/** Controles tactiles: palanca de 8 direcciones, A B C D y botones de combinacion. */
final class PadView extends View {
    private static final class Button {
        final String label;
        final int mask, color;
        float x, y, r;
        Button(String label, int mask, int color) {
            this.label = label; this.mask = mask; this.color = color;
        }
    }

    private final Button[] buttons = {
        new Button("A", Core.A, 0xFFE53935),
        new Button("B", Core.B, 0xFFFDD835),
        new Button("C", Core.C, 0xFF43A047),
        new Button("D", Core.D, 0xFF1E88E5),
        new Button("AB", Core.A | Core.B, 0xFFFB8C00),
        new Button("CD", Core.C | Core.D, 0xFF00ACC1),
        new Button("ABC", Core.A | Core.B | Core.C, 0xFF8E24AA),
        new Button("BCD", Core.B | Core.C | Core.D, 0xFF6D4C41),
        new Button("MONEDA", Core.COIN, 0xFF9E9E9E),
        new Button("START", Core.START, 0xFF9E9E9E),
        new Button("MENÚ", 0, 0xFF9E9E9E),
    };
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final AtomicInteger latched = new AtomicInteger();
    private volatile int held;
    private float stickX, stickY, stickR, knobX, knobY;
    private final Runnable onMenu;
    private float scale = 1f;
    private int alpha = 0x78;
    private boolean macros = true, vibrate = true;

    PadView(Context context, Runnable onMenu) {
        super(context);
        this.onMenu = onMenu;
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setFakeBoldText(true);
        paint.setTypeface(android.graphics.Typeface.MONOSPACE);
    }

    /** Aplica los ajustes de controles. */
    void apply(Settings s) {
        scale = new float[] {.85f, 1f, 1.15f}[s.size()];
        alpha = new int[] {0x48, 0x80, 0xC0}[s.opacity()];
        macros = s.flag("macros", true);
        vibrate = s.flag("vibrate", true);
        release();
        if (getWidth() > 0) layoutButtons(getWidth(), getHeight());
        invalidate();
    }

    private boolean visible(int i) {
        return macros || i < 4 || i > 7;
    }

    /** Botones pulsados; incluye toques mas cortos que un cuadro. */
    int read() { return held | latched.getAndSet(0); }

    void release() { held = 0; latched.set(0); }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        layoutButtons(w, h);
    }

    private void layoutButtons(int w, int h) {
        float top = h / 10f, u = top * scale;
        stickR = 1.9f * u;
        stickX = knobX = 2.6f * u;
        stickY = knobY = h - 2.8f * u;
        place(0, w - 5.6f * u, h - 1.7f * u, .85f * u);
        place(1, w - 3.7f * u, h - 2.7f * u, .85f * u);
        place(2, w - 1.7f * u, h - 3.0f * u, .85f * u);
        place(3, w - 1.7f * u, h - 1.1f * u, .85f * u);
        place(4, w - 5.6f * u, h - 3.7f * u, .6f * u);
        place(5, w - 3.7f * u, h - 4.7f * u, .6f * u);
        place(6, w - 1.7f * u, h - 5.0f * u, .6f * u);
        place(7, w - 1.7f * u, h - 6.5f * u, .6f * u);
        place(8, 1.2f * top, 1.0f * top, .6f * top);
        place(9, w - 1.2f * top, 1.0f * top, .6f * top);
        place(10, 1.2f * top, 2.5f * top, .55f * top);
    }

    private void place(int i, float x, float y, float r) {
        buttons[i].x = x; buttons[i].y = y; buttons[i].r = r;
    }

    private int fade(int color, int a) {
        return (color & 0x00FFFFFF) | (a << 24);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        boolean moving = (held & (Core.UP | Core.DOWN | Core.LEFT | Core.RIGHT)) != 0;
        // Palanca de arcade: base oscura, aro cian y bola roja
        paint.setColor(fade(Retro.CYAN, alpha / 2));
        canvas.drawCircle(stickX, stickY, stickR, paint);
        paint.setColor(fade(Retro.NIGHT, alpha));
        canvas.drawCircle(stickX, stickY, stickR * .9f, paint);
        paint.setColor(fade(Retro.RED, moving ? 0xF0 : alpha + 0x20));
        canvas.drawCircle(knobX, knobY, stickR * .45f, paint);
        paint.setColor(fade(0xFFFFFF, alpha));
        canvas.drawCircle(knobX - stickR * .14f, knobY - stickR * .14f, stickR * .1f, paint);
        for (int i = 0; i < buttons.length; i++) {
            if (!visible(i)) continue;
            Button b = buttons[i];
            boolean on = b.mask != 0 && (held & b.mask) == b.mask;
            float sink = on ? b.r * .1f : 0;
            paint.setColor(fade(0x000000, alpha));
            canvas.drawCircle(b.x, b.y + b.r * .12f, b.r, paint);
            paint.setColor(fade(b.color, on ? 0xF0 : alpha));
            canvas.drawCircle(b.x, b.y + sink, b.r * .92f, paint);
            paint.setColor(fade(0xFFFFFF, alpha / 3));
            canvas.drawCircle(b.x - b.r * .3f, b.y - b.r * .38f + sink, b.r * .18f, paint);
            paint.setColor(fade(0xFFFFFF, Math.min(255, alpha + 0x70)));
            paint.setTextSize(b.label.length() > 3 ? b.r * .42f : b.r * .7f);
            canvas.drawText(b.label, b.x, b.y + paint.getTextSize() * .35f + sink, paint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        int mask = 0;
        knobX = stickX;
        knobY = stickY;
        for (int i = 0; i < e.getPointerCount(); i++) {
            if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP) break;
            if (action == MotionEvent.ACTION_POINTER_UP && i == e.getActionIndex()) continue;
            float x = e.getX(i), y = e.getY(i);
            float dx = x - stickX, dy = y - stickY;
            float dist = (float) Math.hypot(dx, dy);
            if (dist < stickR * 1.7f && x < getWidth() / 2f) {
                if (dist > stickR * .22f) {
                    // 8 sectores de 45 grados
                    double a = Math.atan2(dy, dx);
                    int s = (int) Math.floor((a + Math.PI / 8) / (Math.PI / 4)) & 7;
                    if (s == 7 || s == 0 || s == 1) mask |= Core.RIGHT;
                    if (s >= 1 && s <= 3) mask |= Core.DOWN;
                    if (s >= 3 && s <= 5) mask |= Core.LEFT;
                    if (s >= 5 && s <= 7) mask |= Core.UP;
                }
                float k = Math.min(1f, stickR * .8f / Math.max(dist, 1f));
                knobX = stickX + dx * k;
                knobY = stickY + dy * k;
                continue;
            }
            for (int n = 0; n < buttons.length; n++) {
                Button b = buttons[n];
                if (!visible(n) || Math.hypot(x - b.x, y - b.y) > b.r * 1.2f) continue;
                if (b.mask != 0) {
                    mask |= b.mask;
                } else if ((action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN)
                        && i == e.getActionIndex()) {
                    release();
                    post(onMenu);
                    return true;
                }
            }
        }
        int fresh = mask & ~held;
        if (vibrate && (fresh & ~(Core.UP | Core.DOWN | Core.LEFT | Core.RIGHT)) != 0)
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        latched.getAndUpdate(v -> v | fresh);
        held = mask;
        invalidate();
        return true;
    }
}
