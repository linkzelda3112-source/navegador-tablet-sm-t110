package com.cubimundo;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;

/** Ayudas de dibujo compartidas. */
final class Ui {
    private Ui() {}

    static void fullscreen(Activity a) {
        a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        a.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LOW_PROFILE);
    }

    static Paint paint() {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        return p;
    }

    static void panel(Canvas c, Paint p, RectF r, int argb) {
        p.setColor(argb);
        c.drawRoundRect(r, r.height() * 0.18f, r.height() * 0.18f, p);
    }

    static void text(Canvas c, Paint p, String s, float x, float y, float size, int argb, Paint.Align al) {
        p.setTextAlign(al);
        p.setTextSize(size);
        p.setColor(0x99000000);
        c.drawText(s, x + size * 0.06f, y + size * 0.06f, p);
        p.setColor(argb);
        c.drawText(s, x, y, p);
    }

    static void style(Button b, int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(18);
        b.setBackgroundDrawable(d);
        b.setTextColor(0xFFFFFFFF);
        b.setTypeface(Typeface.DEFAULT_BOLD);
    }
}
