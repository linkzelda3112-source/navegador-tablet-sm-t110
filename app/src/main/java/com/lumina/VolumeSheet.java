package com.lumina;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Hoja de volumen de 0 a 300 %: lo que pasa de 100 se amplifica. */
final class VolumeSheet extends Dialog {
    private final MusicService svc;
    private TextView value, hint;
    private SeekView bar;

    VolumeSheet(Context c, MusicService svc) {
        super(c);
        this.svc = svc;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        Context c = getContext();
        LinearLayout root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Ui.DK_SURFACE2);
        float r = Ui.dp(28);
        g.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        root.setBackground(g);
        root.setPadding(Ui.dpi(22), Ui.dpi(22), Ui.dpi(22), Ui.dpi(36));
        setContentView(root);
        Window w = getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        root.addView(Ui.label(c, "Volumen", 24, Ui.DK_TEXT, Ui.SERIF));
        value = Ui.label(c, "", 46, Ui.ACCENT, Ui.LIGHT);
        value.setGravity(Gravity.CENTER);
        value.setPadding(0, Ui.dpi(14), 0, Ui.dpi(8));
        root.addView(value, new LinearLayout.LayoutParams(-1, -2));

        bar = new SeekView(c);
        bar.setListener(new SeekView.Listener() {
            @Override public void onScrub(float f) { apply(Math.round(f * 300)); }
            @Override public void onSeek(float f) { apply(Math.round(f * 300)); }
        });
        root.addView(bar, new LinearLayout.LayoutParams(-1, Ui.dpi(48)));

        LinearLayout marks = new LinearLayout(c);
        String[] names = {"0 %", "100 %", "200 %", "300 %"};
        // las marcas de en medio quedan a 1/3 y 2/3 de la barra
        int[] gravity = {Gravity.START, Gravity.CENTER_HORIZONTAL, Gravity.CENTER_HORIZONTAL, Gravity.END};
        float[] weight = {1f, 2f, 2f, 1f};
        for (int i = 0; i < names.length; i++) {
            TextView t = Ui.label(c, names[i], 12, Ui.DK_TEXT2, Ui.REGULAR);
            t.setGravity(gravity[i]);
            marks.addView(t, new LinearLayout.LayoutParams(0, -2, weight[i]));
        }
        marks.setPadding(Ui.dpi(6), 0, Ui.dpi(6), 0);
        root.addView(marks);

        hint = Ui.label(c, "", 13, Ui.DK_TEXT2, Ui.REGULAR);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, Ui.dpi(16), 0, 0);
        root.addView(hint, new LinearLayout.LayoutParams(-1, -2));
        refresh();
    }

    private void apply(int pct) {
        if (Math.abs(pct - 100) <= 3) pct = 100; // se "pega" en el 100 %
        boolean ok = svc.setVolumePercent(pct);
        show(svc.getVolumePercent());
        if (!ok) hint.setText("El teléfono no dejó pasar del 100 %. Si salió un aviso de volumen alto, acéptalo y vuelve a subir.");
    }

    private void refresh() {
        int pct = svc.getVolumePercent();
        bar.setProgress(pct / 300f);
        show(pct);
    }

    private void show(int pct) {
        value.setText(pct + " %");
        hint.setText(pct > 200 ? "Volumen al límite: va a distorsionar y puede dañar tus oídos o la bocina."
                : pct > 100 ? "Volumen extra. Muy alto puede distorsionar y dañar tus oídos o la bocina."
                : "Arriba de 100 % se activa el volumen extra.");
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        // los botones físicos también mueven la barra
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            bar.postDelayed(this::refresh, 100);
        }
        return super.onKeyUp(keyCode, event);
    }
}
