package com.retrohub;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Piezas de interfaz del launcher: fondo, icono de arcade y botones redondos con letra. */
final class Ui {
    static final Typeface LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);
    static final Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);
    static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);

    static final int GREEN = 0xFF1FA463, GOLD = 0xFFC8960C, BLUE = 0xFF1E6FD0, RED = 0xFFC8323C,
            GRAY = 0xFF555566, PURPLE = 0xFF8A3FC9, YELLOW = 0xFFFFCB2E;

    static float dp(Context c, float v) {
        return v * c.getResources().getDisplayMetrics().density;
    }

    static int dpi(Context c, float v) {
        return Math.round(dp(c, v));
    }

    /** Fondo azul noche con brillos morados y turquesa, dibujado una sola vez en un bitmap. */
    static final class Background extends View {
        private Bitmap bmp;

        Background(Context c) {
            super(c);
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            if (w <= 0 || h <= 0) return;
            if (bmp != null) bmp.recycle();
            bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bmp);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setShader(new LinearGradient(0, 0, 0, h, new int[]{0xFF090A2C, 0xFF16134A, 0xFF2A2272},
                    new float[]{0f, .55f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            glow(c, p, w * .52f, h * .80f, w * .42f, 0xCC8A4FD0);
            glow(c, p, w * .12f, h * .88f, w * .30f, 0xAA1C9AC0);
            glow(c, p, w * .90f, h * .70f, w * .32f, 0x9A2A66D6);
            glow(c, p, w * .70f, h * .30f, w * .25f, 0x33407AE0);
        }

        private void glow(Canvas c, Paint p, float x, float y, float r, int color) {
            p.setShader(new RadialGradient(x, y, r, color, color & 0x00FFFFFF, Shader.TileMode.CLAMP));
            c.drawCircle(x, y, r, p);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (bmp != null) canvas.drawBitmap(bmp, 0, 0, null);
        }
    }

    /** Maquina de arcade en pixel art, dibujada con rectangulos. */
    static final class ArcadeIcon extends View {
        private final Paint p = new Paint();

        ArcadeIcon(Context c) {
            super(c);
        }

        private void r(Canvas c, float u, float x, float y, float w, float h, int color) {
            p.setColor(color);
            c.drawRect(x * u, y * u, (x + w) * u, (y + h) * u, p);
        }

        @Override
        protected void onDraw(Canvas c) {
            float u = Math.min(getWidth(), getHeight()) / 16f;
            r(c, u, 3, 0, 10, 2, 0xFF3F9DE0);      // rotulo
            r(c, u, 2, 2, 12, 14, 0xFF6C4BC1);     // cuerpo
            r(c, u, 1, 3, 1, 13, 0xFF4A3394);
            r(c, u, 14, 3, 1, 13, 0xFF4A3394);
            r(c, u, 4, 3, 8, 6, 0xFF101230);       // pantalla
            r(c, u, 5, 4, 6, 4, 0xFF2B8A6B);
            r(c, u, 6, 5, 1, 1, 0xFFFFD23F);
            r(c, u, 9, 5, 1, 1, 0xFFFFD23F);
            r(c, u, 4, 10, 8, 2, 0xFF3F9DE0);      // panel de control
            r(c, u, 5, 10, 1, 1, 0xFFE63950);
            r(c, u, 8, 10, 1, 1, 0xFFFFD23F);
            r(c, u, 10, 10, 1, 1, 0xFF4ADE80);
            r(c, u, 6, 13, 4, 3, 0xFF2D2260);      // hueco de monedas
        }
    }

    /** Circulo con aro de color y una letra o un icono adentro. */
    static final class Badge extends View {
        static final int LETTER = 0, GEAR = 1, STAR = 2;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int kind, color;
        private final String letter;
        private final Path path = new Path();

        Badge(Context c, int kind, String letter, int color) {
            super(c);
            this.kind = kind;
            this.letter = letter;
            this.color = color;
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float r = Math.min(w, h) / 2f - dp(getContext(), 2);
            float cx = w / 2f, cy = h / 2f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(getContext(), 2.2f));
            p.setColor(color);
            c.drawCircle(cx, cy, r, p);
            p.setStyle(Paint.Style.FILL);
            if (kind == LETTER) {
                p.setTextAlign(Paint.Align.CENTER);
                p.setTypeface(BOLD);
                p.setTextSize(r * 1.05f);
                c.drawText(letter, cx, cy + r * .37f, p);
            } else if (kind == GEAR) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(getContext(), 2f));
                c.drawCircle(cx, cy, r * .30f, p);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    c.drawLine(cx + (float) Math.cos(a) * r * .46f, cy + (float) Math.sin(a) * r * .46f,
                            cx + (float) Math.cos(a) * r * .62f, cy + (float) Math.sin(a) * r * .62f, p);
                }
                c.drawCircle(cx, cy, r * .48f, p);
                p.setStyle(Paint.Style.FILL);
            } else {
                path.reset();
                for (int i = 0; i < 10; i++) {
                    double a = -Math.PI / 2 + i * Math.PI / 5;
                    float rr = (i % 2 == 0) ? r * .62f : r * .26f;
                    float x = cx + (float) Math.cos(a) * rr, y = cy + (float) Math.sin(a) * rr + r * .04f;
                    if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                }
                path.close();
                c.drawPath(path, p);
            }
        }
    }

    /** Un boton de la barra de abajo: circulo + etiqueta. */
    static LinearLayout action(Context c, Badge badge, String label, View.OnClickListener click) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER);
        l.addView(badge, new LinearLayout.LayoutParams(dpi(c, 40), dpi(c, 40)));
        TextView t = new TextView(c);
        t.setText(label);
        t.setTextColor(0xFF4A4A58);
        t.setTextSize(19);
        t.setTypeface(LIGHT);
        t.setPadding(dpi(c, 12), 0, 0, 0);
        l.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        l.setClickable(true);
        l.setOnClickListener(click);
        return l;
    }
}
