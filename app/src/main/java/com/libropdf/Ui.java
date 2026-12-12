package com.libropdf;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

/** Utilidades de interfaz compartidas. */
public class Ui {

    public static final Typeface SERIF = Typeface.create(Typeface.SERIF, Typeface.NORMAL);
    public static final Typeface SERIF_BOLD = Typeface.create(Typeface.SERIF, Typeface.BOLD);
    public static final Typeface SERIF_ITALIC = Typeface.create(Typeface.SERIF, Typeface.ITALIC);

    public static float dp(Context c, float v) {
        return v * c.getResources().getDisplayMetrics().density;
    }

    public static int dpi(Context c, float v) {
        return Math.round(dp(c, v));
    }

    /** Botón de texto con forma de píldora, al estilo cuero/dorado de la app. */
    public static TextView pill(Context c, String text) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextColor(Color.parseColor("#F4E9CF"));
        t.setTextSize(14);
        t.setTypeface(SERIF_BOLD);
        t.setGravity(Gravity.CENTER);
        int ph = dpi(c, 14), pv = dpi(c, 8);
        t.setPadding(ph, pv, ph, pv);
        setPillBg(c, t, false);
        t.setClickable(true);
        return t;
    }

    public static void setPillBg(Context c, View v, boolean active) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                active ? new int[]{0xFFC79A4B, 0xFF8C6224} : new int[]{0xFF6B3E24, 0xFF47250F});
        g.setCornerRadius(dp(c, 18));
        g.setStroke(Math.max(1, dpi(c, 1)), active ? 0xFFE8C77A : 0xFF9A6A3A);
        v.setBackgroundDrawable(g);
    }
}
