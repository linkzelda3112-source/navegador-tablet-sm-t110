package com.cubimundo;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.MotionEvent;
import android.view.View;

/** Portada: tres tarjetas de mundos y el botón del avatar. */
final class MenuView extends View {
    interface Pick { void pick(int what); }     // 0..2 = mundo, 3 = avatar

    private final Paint p = Ui.paint();
    private final Pick pick;
    private final Profile profile;
    private final RectF[] r = {new RectF(), new RectF(), new RectF(), new RectF()};
    private int pressed = -1;
    private LinearGradient bg;

    MenuView(Context c, Profile profile, Pick pick) {
        super(c);
        this.profile = profile;
        this.pick = pick;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        bg = new LinearGradient(0, 0, 0, h, 0xFF4FC3F7, 0xFF5E35B1, Shader.TileMode.CLAMP);
        float gap = w * 0.03f, cw = (w - gap * 4) / 3;
        for (int i = 0; i < 3; i++)
            r[i].set(gap + i * (cw + gap), h * 0.25f, gap + i * (cw + gap) + cw, h * 0.76f);
        r[3].set(w * 0.33f, h * 0.81f, w * 0.67f, h * 0.95f);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int hit = -1;
        for (int i = 0; i < 4; i++) if (r[i].contains(e.getX(), e.getY())) hit = i;
        if (e.getAction() == MotionEvent.ACTION_DOWN) {
            pressed = hit;
        } else if (e.getAction() == MotionEvent.ACTION_UP) {
            if (hit >= 0 && hit == pressed) pick.pick(hit);
            pressed = -1;
        } else if (e.getAction() == MotionEvent.ACTION_CANCEL) {
            pressed = -1;
        }
        invalidate();
        return true;
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        float u = h / 10f;
        p.setShader(bg);
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        Ui.text(c, p, "CUBIMUNDO", w / 2f, u * 1.7f, u * 1.4f, 0xFFFFFFFF, Paint.Align.CENTER);
        Ui.text(c, p, profile.coins() + " monedas", w - u * 0.4f, u * 0.8f, u * 0.45f, 0xFFFFE066,
                Paint.Align.RIGHT);

        String[] name = {"Torre de Lava", "Pueblo Monedas", "Mi Mundo"};
        float best = profile.best();
        String[] sub = {best > 0 ? "Récord: " + (int) best + " s" : "Parkour con puntos de control",
                "Carrera contra 3 bots", "Construye con bloques"};
        int[] col = {0xFFE8501E, 0xFF2E9E45, 0xFF2471A3};
        for (int i = 0; i < 3; i++) {
            RectF k = r[i];
            Ui.panel(c, p, k, pressed == i ? 0xFFFFFFFF : col[i]);
            float s = k.width() / 8;
            icon(c, i, k.centerX(), k.top + k.height() * 0.38f, s);
            Ui.text(c, p, name[i], k.centerX(), k.bottom - k.height() * 0.2f, u * 0.55f, 0xFFFFFFFF,
                    Paint.Align.CENTER);
            Ui.text(c, p, sub[i], k.centerX(), k.bottom - k.height() * 0.07f, u * 0.3f, 0xFFFFFFFF,
                    Paint.Align.CENTER);
        }
        Ui.panel(c, p, r[3], pressed == 3 ? 0xFFFFFFFF : 0xFFFFB300);
        Ui.text(c, p, "MI AVATAR", r[3].centerX(), r[3].centerY() + u * 0.2f, u * 0.55f, 0xFFFFFFFF,
                Paint.Align.CENTER);
    }

    private void block(Canvas c, float x, float y, float w, float h, int argb) {
        p.setColor(argb);
        c.drawRect(x, y, x + w, y + h, p);
    }

    private void icon(Canvas c, int i, float x, float y, float s) {
        if (i == 0) {                       // escalones
            for (int k = 0; k < 4; k++)
                block(c, x - s * 2.6f + k * s * 1.4f, y + s - k * s * 0.8f, s, s * 0.45f, 0xFFFFF176);
        } else if (i == 1) {                // moneda cuadrada
            block(c, x - s * 1.4f, y - s * 1.4f, s * 2.8f, s * 2.8f, 0xFFFFD21F);
            block(c, x - s * 0.55f, y - s * 0.85f, s * 1.1f, s * 1.7f, 0xFFFFF2A0);
        } else {                            // pila de bloques
            block(c, x - s * 1.6f, y + s * 0.2f, s * 1.5f, s * 1.5f, 0xFFF1C40F);
            block(c, x + s * 0.1f, y + s * 0.2f, s * 1.5f, s * 1.5f, 0xFFE74C3C);
            block(c, x - s * 0.75f, y - s * 1.5f, s * 1.5f, s * 1.5f, 0xFF2ECC71);
        }
    }
}
