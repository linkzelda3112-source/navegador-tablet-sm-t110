package com.kofhub;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.text.InputFilter;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.IntConsumer;

/** Piezas de la interfaz retro: letra de pixeles, cajas de arcade, fondo y dialogos. */
final class Retro {
    static final int NIGHT = 0xFF120C2B, PANEL = 0xFF2A1F63, CYAN = 0xFF5CE1E6, PINK = 0xFFFF3D8B,
            YELLOW = 0xFFFFD23F, WHITE = 0xFFF4F1FF, DIM = 0xFFB3A9E0, RED = 0xFFE63950, GREEN = 0xFF4ADE80;

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** Texto dibujado en pequeño sin suavizado y ampliado sin filtro. */
    static final class Text extends View {
        private static final int BASE = 11, LINE = 14;
        private final Paint paint = new Paint();
        private final Paint blit = new Paint();
        private final int color, shadow;
        private final boolean centered;
        private final int wanted;
        private String text;
        private int scale = 1;
        private final List<String> lines = new ArrayList<>();
        private Bitmap bitmap;

        Text(Context c, String text, float sizeDp, int color, int shadow, boolean centered) {
            super(c);
            this.text = text;
            this.color = color;
            this.shadow = shadow;
            this.centered = centered;
            wanted = Math.max(1, Math.round(dp(c, sizeDp) / (float) BASE));
            paint.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
            paint.setTextSize(BASE);
            paint.setAntiAlias(false);
            blit.setFilterBitmap(false);
        }

        void setText(String value) {
            if (value.equals(text)) return;
            text = value;
            bitmap = null;
            requestLayout();
            invalidate();
        }

        private void wrap(int columnsWidth) {
            lines.clear();
            for (String paragraph : text.split("\n", -1)) {
                StringBuilder line = new StringBuilder();
                for (String word : paragraph.split(" ")) {
                    String next = line.length() == 0 ? word : line + " " + word;
                    if (line.length() > 0 && paint.measureText(next) > columnsWidth) {
                        lines.add(line.toString());
                        line = new StringBuilder(word);
                    } else {
                        line = new StringBuilder(next);
                    }
                }
                lines.add(line.toString());
            }
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int mode = MeasureSpec.getMode(widthSpec);
            int max = mode == MeasureSpec.UNSPECIFIED ? Integer.MAX_VALUE / 2 : MeasureSpec.getSize(widthSpec);
            // Si una palabra no cabe, se reduce el tamaño
            float longest = 1;
            for (String w : text.split("[ \n]")) longest = Math.max(longest, paint.measureText(w) + 2);
            scale = Math.max(1, Math.min(wanted, (int) (max / longest)));
            wrap(max / scale - 2);
            float widest = 1;
            for (String l : lines) widest = Math.max(widest, paint.measureText(l));
            int width = ((int) Math.ceil(widest) + 2) * scale;
            if (mode == MeasureSpec.EXACTLY) width = max;
            bitmap = null;
            setMeasuredDimension(Math.min(width, max), (lines.size() * LINE + 2) * scale);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = Math.max(1, getWidth() / scale), h = Math.max(1, getHeight() / scale);
            if (bitmap == null || bitmap.getWidth() != w || bitmap.getHeight() != h) {
                bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(bitmap);
                for (int i = 0; i < lines.size(); i++) {
                    String l = lines.get(i);
                    float x = centered ? Math.max(0, (int) ((w - paint.measureText(l)) / 2)) : 0;
                    float y = i * LINE + BASE;
                    if (shadow != 0) {
                        paint.setColor(shadow);
                        c.drawText(l, x + 1, y + 1, paint);
                    }
                    paint.setColor(color);
                    c.drawText(l, x, y, paint);
                }
            }
            canvas.drawBitmap(bitmap, null, new Rect(0, 0, w * scale, h * scale), blit);
        }
    }

    /** Caja con borde de esquinas escalonadas y sombra, como un boton de arcade. */
    static final class Box extends Drawable {
        private final Paint paint = new Paint();
        private final int fill, border, u;
        private boolean pressed;

        Box(Context c, int fill, int border) {
            this.fill = fill;
            this.border = border;
            u = Math.max(2, dp(c, 3));
        }

        private void block(Canvas c, int l, int t, int r, int b, int color) {
            paint.setColor(color);
            c.drawRect(l + u, t, r - u, b, paint);
            c.drawRect(l, t + u, r, b - u, paint);
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            int d = pressed ? u : 0;
            if (!pressed) block(c, b.left + u, b.top + u, b.right, b.bottom, 0xA0000000);
            block(c, b.left + d, b.top + d, b.right - u + d, b.bottom - u + d, border);
            paint.setColor(fill);
            c.drawRect(b.left + u + d, b.top + u + d, b.right - 2 * u + d, b.bottom - 2 * u + d, paint);
            paint.setColor(0x28FFFFFF);
            c.drawRect(b.left + u + d, b.top + u + d, b.right - 2 * u + d, b.top + 2 * u + d, paint);
        }

        @Override public boolean isStateful() { return true; }

        @Override
        protected boolean onStateChange(int[] state) {
            boolean now = false;
            for (int s : state)
                if (s == android.R.attr.state_pressed || s == android.R.attr.state_focused) now = true;
            if (now == pressed) return false;
            pressed = now;
            invalidateSelf();
            return true;
        }

        @Override public void setAlpha(int alpha) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams gap(Context c, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(c, top);
        return p;
    }

    static LinearLayout button(Context c, String title, String detail, int fill, int border, Runnable click) {
        LinearLayout box = column(c);
        box.setBackground(new Box(c, fill, border));
        box.setPadding(dp(c, 16), dp(c, 12), dp(c, 18), dp(c, 14));
        box.addView(new Text(c, title, 20, WHITE, 0xFF000000, true), new LinearLayout.LayoutParams(-1, -2));
        if (detail != null)
            box.addView(new Text(c, detail, 12, DIM, 0, true), new LinearLayout.LayoutParams(-1, -2));
        box.setClickable(true);
        box.setFocusable(true);
        box.setContentDescription(detail == null ? title : title + ". " + detail);
        box.setOnClickListener(v -> click.run());
        return box;
    }

    static EditText field(Context c, String value, String hint, int maxLength) {
        EditText e = new EditText(c);
        e.setSingleLine(true);
        e.setText(value);
        e.setHint(hint);
        e.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        e.setTextColor(YELLOW);
        e.setHintTextColor(0xFF7D73B0);
        e.setBackground(new Box(c, 0xFF0B0720, CYAN));
        e.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 14));
        e.setFilters(new InputFilter[] {new InputFilter.LengthFilter(maxLength)});
        return e;
    }

    /** Dialogo retro con opciones. onPick recibe el indice elegido; onClose se llama siempre. */
    static Dialog dialog(Activity a, String title, View body, String[] options, IntConsumer onPick,
                         Runnable onClose) {
        Dialog d = new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel = column(a);
        panel.setBackground(new Box(a, PANEL, PINK));
        panel.setPadding(dp(a, 16), dp(a, 14), dp(a, 18), dp(a, 18));
        panel.addView(new Text(a, title, 20, YELLOW, PINK, true), new LinearLayout.LayoutParams(-1, -2));
        if (body != null) panel.addView(body, gap(a, 10));
        for (int i = 0; i < options.length; i++) {
            final int index = i;
            panel.addView(button(a, options[i], null, 0xFF3B2D86, CYAN, () -> {
                d.dismiss();
                if (onPick != null) onPick.accept(index);
            }), gap(a, 8));
        }
        ScrollView scroll = new ScrollView(a);
        scroll.addView(panel);
        d.setContentView(scroll);
        Window w = d.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0));
        if (onClose != null) d.setOnDismissListener(x -> onClose.run());
        d.show();
        int screen = a.getResources().getDisplayMetrics().widthPixels;
        w.setLayout(Math.min(screen - dp(a, 32), dp(a, 420)), -2);
        return d;
    }

    static Dialog message(Activity a, String title, String text) {
        return dialog(a, title, new Text(a, text, 13, WHITE, 0, false), new String[] {"OK"}, null, null);
    }

    /** Cielo con estrellas, rejilla en perspectiva y lineas de monitor. */
    static final class Backdrop extends View {
        private final Paint paint = new Paint();
        private final float[] stars = new float[210];
        private float t;

        Backdrop(Context c) {
            super(c);
            Random r = new Random(7);
            for (int i = 0; i < stars.length; i++) stars[i] = r.nextFloat();
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight(), u = Math.max(2, dp(getContext(), 2));
            paint.setShader(new LinearGradient(0, 0, 0, h, new int[] {NIGHT, 0xFF1D1047, 0xFF3A1257},
                    null, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);
            paint.setShader(null);
            for (int i = 0; i < stars.length; i += 3) {
                float y = (stars[i + 1] + t * (.002f + stars[i + 2] * .006f)) % 1f * h * .75f;
                paint.setColor(stars[i + 2] > .8f ? CYAN : 0x90FFFFFF);
                c.drawRect(stars[i] * w, y, stars[i] * w + u, y + u, paint);
            }
            float horizon = h * .76f;
            paint.setColor(0x70FF3D8B);
            paint.setStrokeWidth(u / 2f);
            for (int i = 0; i < 9; i++) {
                float k = (i + (t * .05f) % 1f) / 9f;
                float y = horizon + k * k * (h - horizon);
                c.drawLine(0, y, w, y, paint);
            }
            for (int i = -8; i <= 8; i++) c.drawLine(w / 2f + i * w * .04f, horizon, w / 2f + i * w * .22f, h, paint);
            paint.setColor(0x22000000);
            for (int y = 0; y < h; y += u * 3) c.drawRect(0, y, w, y + u, paint);
            t += 1;
            postInvalidateDelayed(60);
        }
    }
}
