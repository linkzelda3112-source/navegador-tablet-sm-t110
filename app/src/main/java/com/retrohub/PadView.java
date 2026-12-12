package com.retrohub;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.concurrent.atomic.AtomicInteger;

/** Controles tactiles: cruceta, botones de la consola, L, R, Select, Start y el boton de menu. */
final class PadView extends View {
    private static final class Btn {
        final String label;
        final int mask, color;
        final boolean pill;
        float x, y, r, w, h;      // circulo (x, y, r) o pastilla (x, y centro; w, h)

        Btn(String label, int mask, int color, boolean pill) {
            this.label = label;
            this.mask = mask;
            this.color = color;
            this.pill = pill;
        }

        boolean hit(float px, float py) {
            if (pill) return Math.abs(px - x) <= w * .6f && Math.abs(py - y) <= h * 1.0f;
            return Math.hypot(px - x, py - y) <= r * 1.25f;
        }
    }

    private final int system;
    private final Btn[] btns;
    private final Btn menu = new Btn("≡", 0, 0xFFB0B0C0, false);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final AtomicInteger latched = new AtomicInteger();
    private volatile int held;
    private final Runnable onMenu;
    private float dx, dy, dr;
    private float scale = 1f;
    private int alpha = 0x80;
    private boolean vibrate = true;

    PadView(Context context, int system, Runnable onMenu) {
        super(context);
        this.system = system;
        this.onMenu = onMenu;
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        if (system == Game.NEO) {
            // Neo Geo: A, B, C, D y atajos de varios botones (como en KOF Hub); COIN mete la moneda
            btns = new Btn[]{
                    new Btn("A", Core.B, 0xFFE53935, false),
                    new Btn("B", Core.A, 0xFFFDD835, false),
                    new Btn("C", Core.Y, 0xFF43A047, false),
                    new Btn("D", Core.X, 0xFF1E88E5, false),
                    new Btn("A+B", Core.B | Core.A, 0xFF8C6CA8, true),
                    new Btn("C+D", Core.Y | Core.X, 0xFF8C6CA8, true),
                    new Btn("A+B+C", Core.B | Core.A | Core.Y, 0xFF8C6CA8, true),
                    new Btn("COIN", Core.SELECT, 0xFF9E9E9E, true),
                    new Btn("START", Core.START, 0xFF9E9E9E, true),
            };
        } else if (system == Game.SNES) {
            btns = new Btn[]{
                    new Btn("A", Core.A, 0xFFE53935, false),
                    new Btn("B", Core.B, 0xFFFDD835, false),
                    new Btn("X", Core.X, 0xFF1E88E5, false),
                    new Btn("Y", Core.Y, 0xFF43A047, false),
                    new Btn("L", Core.L, 0xFF8C8CA8, true),
                    new Btn("R", Core.R, 0xFF8C8CA8, true),
                    new Btn("SELECT", Core.SELECT, 0xFF9E9E9E, true),
                    new Btn("START", Core.START, 0xFF9E9E9E, true),
            };
        } else {
            btns = new Btn[]{
                    new Btn("A", Core.A, 0xFFE53935, false),
                    new Btn("B", Core.B, 0xFFFDD835, false),
                    new Btn("L", Core.L, 0xFF8C8CA8, true),
                    new Btn("R", Core.R, 0xFF8C8CA8, true),
                    new Btn("SELECT", Core.SELECT, 0xFF9E9E9E, true),
                    new Btn("START", Core.START, 0xFF9E9E9E, true),
            };
        }
    }

    void apply(Settings s) {
        scale = new float[]{.85f, 1f, 1.2f}[s.size()];
        vibrate = s.vibrate();
        release();
        if (getWidth() > 0) layoutButtons(getWidth(), getHeight());
        invalidate();
    }

    /** Botones pulsados; incluye toques mas cortos que un cuadro. */
    int read() {
        return held | latched.getAndSet(0);
    }

    void release() {
        held = 0;
        latched.set(0);
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        layoutButtons(w, h);
    }

    private Btn find(String label) {
        for (Btn b : btns) if (b.label.equals(label)) return b;
        return null;
    }

    private void circle(Btn b, float x, float y, float r) {
        b.x = x;
        b.y = y;
        b.r = r;
    }

    private void pill(Btn b, float x, float y, float w, float h) {
        b.x = x;
        b.y = y;
        b.w = w;
        b.h = h;
    }

    private void layoutButtons(int w, int h) {
        float u = h / 9f * scale;
        dr = 1.9f * u;
        dx = 2.7f * u;
        dy = h - 2.9f * u;
        float cx = w - 3.0f * u, cy = h - 2.9f * u;
        if (system == Game.NEO) {
            float s = 1.2f * u, r = .85f * u;
            circle(find("C"), cx - s, cy - s * .95f, r);
            circle(find("D"), cx + s, cy - s * .95f, r);
            circle(find("A"), cx - s, cy + s * .75f, r);
            circle(find("B"), cx + s, cy + s * .75f, r);
            pill(find("A+B"), cx - 2.4f * u, cy - 3.3f * u, 2.0f * u, .5f * u);
            pill(find("C+D"), cx, cy - 3.3f * u, 2.0f * u, .5f * u);
            pill(find("A+B+C"), cx + 2.4f * u, cy - 3.3f * u, 2.4f * u, .5f * u);
            pill(find("COIN"), w / 2f - 1.5f * u, h - .8f * u, 2.2f * u, .38f * u);
            pill(find("START"), w / 2f + 1.5f * u, h - .8f * u, 2.2f * u, .38f * u);
            circle(menu, w / 2f, .7f * u, .42f * u);
            return;
        }
        if (system == Game.SNES) {
            float s = 1.25f * u, r = .8f * u;
            circle(find("X"), cx, cy - s, r);
            circle(find("B"), cx, cy + s, r);
            circle(find("Y"), cx - s, cy, r);
            circle(find("A"), cx + s, cy, r);
        } else {
            circle(find("A"), cx + .8f * u, cy - .6f * u, .95f * u);
            circle(find("B"), cx - .95f * u, cy + .55f * u, .95f * u);
        }
        pill(find("L"), 2.0f * u, .9f * u, 3.2f * u, .55f * u);
        pill(find("R"), w - 2.0f * u, .9f * u, 3.2f * u, .55f * u);
        pill(find("SELECT"), w / 2f - 1.5f * u, h - .8f * u, 2.2f * u, .38f * u);
        pill(find("START"), w / 2f + 1.5f * u, h - .8f * u, 2.2f * u, .38f * u);
        circle(menu, w / 2f, .7f * u, .42f * u);
    }

    private static int fade(int color, int a) {
        return (color & 0x00FFFFFF) | (a << 24);
    }

    @Override
    protected void onDraw(Canvas c) {
        // cruceta
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(fade(0x101020, alpha));
        c.drawCircle(dx, dy, dr, paint);
        float arm = dr * .36f, len = dr * .92f;
        paint.setColor(fade(0xD8D8EE, alpha));
        rect.set(dx - len, dy - arm, dx + len, dy + arm);
        c.drawRoundRect(rect, arm * .4f, arm * .4f, paint);
        rect.set(dx - arm, dy - len, dx + arm, dy + len);
        c.drawRoundRect(rect, arm * .4f, arm * .4f, paint);
        int h = held;
        paint.setColor(fade(0xFFD23F, Math.min(255, alpha + 0x60)));
        if ((h & Core.UP) != 0) c.drawCircle(dx, dy - len * .66f, arm * .42f, paint);
        if ((h & Core.DOWN) != 0) c.drawCircle(dx, dy + len * .66f, arm * .42f, paint);
        if ((h & Core.LEFT) != 0) c.drawCircle(dx - len * .66f, dy, arm * .42f, paint);
        if ((h & Core.RIGHT) != 0) c.drawCircle(dx + len * .66f, dy, arm * .42f, paint);

        for (Btn b : btns) drawBtn(c, b, (h & b.mask) == b.mask);
        drawBtn(c, menu, false);
    }

    private void drawBtn(Canvas c, Btn b, boolean on) {
        paint.setStyle(Paint.Style.FILL);
        if (b.pill) {
            rect.set(b.x - b.w / 2, b.y - b.h, b.x + b.w / 2, b.y + b.h);
            paint.setColor(fade(b.color, on ? 0xF0 : alpha));
            c.drawRoundRect(rect, b.h, b.h, paint);
            paint.setColor(fade(0xFFFFFF, Math.min(255, alpha + 0x70)));
            paint.setTextSize(b.h * 1.15f);
            c.drawText(b.label, b.x, b.y + paint.getTextSize() * .35f, paint);
            return;
        }
        float sink = on ? b.r * .08f : 0;
        paint.setColor(fade(0x000000, alpha));
        c.drawCircle(b.x, b.y + b.r * .1f, b.r, paint);
        paint.setColor(fade(b.color, on ? 0xF0 : alpha));
        c.drawCircle(b.x, b.y + sink, b.r * .93f, paint);
        paint.setColor(fade(0xFFFFFF, Math.min(255, alpha + 0x70)));
        paint.setTextSize(b.r * .85f);
        c.drawText(b.label, b.x, b.y + paint.getTextSize() * .35f + sink, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        int mask = 0;
        for (int i = 0; i < e.getPointerCount(); i++) {
            if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP) break;
            if (action == MotionEvent.ACTION_POINTER_UP && i == e.getActionIndex()) continue;
            float x = e.getX(i), y = e.getY(i);
            float ddx = x - dx, ddy = y - dy;
            float dist = (float) Math.hypot(ddx, ddy);
            if (dist < dr * 1.55f && x < getWidth() / 2f) {
                if (dist > dr * .24f) {
                    double a = Math.atan2(ddy, ddx);
                    int s = (int) Math.floor((a + Math.PI / 8) / (Math.PI / 4)) & 7;
                    if (s == 7 || s == 0 || s == 1) mask |= Core.RIGHT;
                    if (s >= 1 && s <= 3) mask |= Core.DOWN;
                    if (s >= 3 && s <= 5) mask |= Core.LEFT;
                    if (s >= 5 && s <= 7) mask |= Core.UP;
                }
                continue;
            }
            if (menu.hit(x, y)) {
                if ((action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN)
                        && i == e.getActionIndex()) {
                    release();
                    post(onMenu);
                    return true;
                }
                continue;
            }
            for (Btn b : btns) if (b.hit(x, y)) mask |= b.mask;
        }
        int fresh = mask & ~held;
        if (vibrate && (fresh & ~Core.DPAD) != 0) performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        if (fresh != 0) {
            int v;
            do {
                v = latched.get();
            } while (!latched.compareAndSet(v, v | fresh));
        }
        held = mask;
        invalidate();
        return true;
    }
}
