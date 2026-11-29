package com.gbahub;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Utilidades de interfaz: todo se dibuja por código, sin librerías. */
final class Ui {
    private Ui() {}

    static final int BG = 0xFF0E0B1A, SURFACE = 0xFF191530, SURFACE2 = 0xFF251F45, ACCENT = 0xFF7C5CFF,
            ACCENT2 = 0xFFFF5C8A, TEXT = 0xFFF2EEFF, MUTED = 0xFF9A93BF;

    private static float density = 3f;

    static void init(Context c) {
        density = c.getResources().getDisplayMetrics().density;
    }

    static int dp(float v) {
        return Math.round(v * density);
    }

    static GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    /** Degradado diagonal con esquinas redondeadas (botones principales, tarjetas destacadas). */
    static GradientDrawable grad(int from, int to, float radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{from, to});
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    /** Superficie con borde fino luminoso, para dar relieve sobre el fondo oscuro. */
    static GradientDrawable panel(int color, float radiusDp) {
        GradientDrawable g = round(color, radiusDp);
        g.setStroke(Math.max(1, dp(1)), 0x1FFFFFFF);
        return g;
    }

    static TextView text(Context c, CharSequence s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        t.setIncludeFontPadding(false);
        return t;
    }

    static void pressFx(View v) {
        v.setOnTouchListener((x, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                x.animate().scaleX(0.96f).scaleY(0.96f).setDuration(80).start();
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                x.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
            }
            return false;
        });
    }

    static TextView button(Context c, String label, boolean filled, View.OnClickListener l) {
        TextView t = text(c, label, 15, filled ? 0xFFFFFFFF : TEXT, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(20), dp(13), dp(20), dp(13));
        t.setBackground(filled ? grad(ACCENT, 0xFF4E7BFF, 28) : panel(SURFACE2, 28));
        t.setOnClickListener(l);
        pressFx(t);
        return t;
    }

    /** Fila de lista para menús (tarjeta redondeada con texto). */
    static TextView row(Context c, String label, int textColor, View.OnClickListener l) {
        TextView t = text(c, label, 16, textColor, true);
        t.setPadding(dp(18), dp(15), dp(18), dp(15));
        t.setBackground(panel(SURFACE2, 16));
        t.setOnClickListener(l);
        pressFx(t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        t.setLayoutParams(lp);
        return t;
    }

    /** Ventana flotante con esquinas redondeadas y título opcional. */
    static Dialog sheet(Context c, String title, View body) {
        Dialog d = new Dialog(c);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(20), dp(20), dp(14));
        box.setBackground(panel(SURFACE, 26));
        if (title != null) {
            TextView t = text(c, title, 20, TEXT, true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(14);
            lp.leftMargin = dp(4);
            box.addView(t, lp);
        }
        ScrollView sv = new ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(body);
        box.addView(sv);
        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int maxW = (int) (c.getResources().getDisplayMetrics().widthPixels * 0.9f);
            w.setLayout(Math.min(dp(380), maxW), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        return d;
    }

    static String relTime(long ms) {
        if (ms <= 0) return "Sin jugar";
        long d = System.currentTimeMillis() - ms;
        long min = d / 60000;
        if (min < 1) return "Hace un momento";
        if (min < 60) return "Hace " + min + " min";
        long h = min / 60;
        if (h < 24) return "Hace " + h + (h == 1 ? " hora" : " horas");
        long days = h / 24;
        if (days == 1) return "Ayer";
        if (days < 30) return "Hace " + days + " días";
        return "Hace más de un mes";
    }

    static String playTime(long ms) {
        long min = ms / 60000;
        if (min < 1) return "menos de 1 min";
        if (min < 60) return min + " min";
        return (min / 60) + " h " + (min % 60) + " min";
    }
}
