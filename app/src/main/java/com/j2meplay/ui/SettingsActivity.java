package com.j2meplay.ui;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.j2meplay.rt.GameInfo;
import com.j2meplay.rt.GameSettings;
import java.io.File;

/** Ajustes por juego: pantalla, controles y compatibilidad. Se guardan al salir. */
public class SettingsActivity extends Activity {
    private GameInfo info;
    private GameSettings s;
    private LinearLayout col;
    private float dp;

    private static final String[] RES_LABELS = {"128 x 128", "128 x 160", "176 x 208", "176 x 220", "240 x 320 (la mas comun)",
            "240 x 400", "320 x 240 (horizontal)", "320 x 480", "360 x 640 (nHD)", "480 x 640", "480 x 800"};
    private static final int[][] RES = {{128, 128}, {128, 160}, {176, 208}, {176, 220}, {240, 320},
            {240, 400}, {320, 240}, {320, 480}, {360, 640}, {480, 640}, {480, 800}};
    private static final String[] KEY_LABELS = {"Flecha arriba", "Flecha abajo", "Flecha izquierda", "Flecha derecha", "OK / Disparo",
            "Soft izquierda", "Soft derecha", "0", "1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "#"};
    private static final int[] KEY_CODES = {-1, -2, -3, -4, -5, -6, -7, 48, 49, 50, 51, 52, 53, 54, 55, 56, 57, 42, 35};

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        String id = getIntent().getStringExtra(EmulatorActivity.EXTRA_ID);
        info = GameInfo.load(new File(new File(getFilesDir(), "games"), id == null ? "?" : id));
        if (info == null) { finish(); return; }
        s = GameSettings.load(info);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF0F1217);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding((int) (16 * dp), (int) (32 * dp), (int) (16 * dp), (int) (32 * dp));
        sv.addView(col);
        setContentView(sv);

        title(info.name, 24);
        header("Pantalla");
        spinner("Resolucion del juego", RES_LABELS, resIndex(), new Sel() { public void on(int i) { s.width = RES[i][0]; s.height = RES[i][1]; } });
        spinner("Orientacion", new String[]{"Automatica segun el juego", "Vertical", "Horizontal", "Libre (sensor)"}, s.orientation,
                new Sel() { public void on(int i) { s.orientation = i; } });
        spinner("Escala", new String[]{"Ajustar (mantiene proporcion)", "Entera (pixeles nitidos)", "Estirar a todo el espacio"}, s.scaleMode,
                new Sel() { public void on(int i) { s.scaleMode = i; } });
        sw("Filtro suave al escalar", s.smooth, new Chg() { public void on(boolean v) { s.smooth = v; } });
        spinner("Limite de cuadros por segundo", new String[]{"30", "60", "90"}, s.fpsCap <= 30 ? 0 : s.fpsCap >= 90 ? 2 : 1,
                new Sel() { public void on(int i) { s.fpsCap = i == 0 ? 30 : i == 1 ? 60 : 90; } });
        sw("Mostrar contador de FPS", s.showFps, new Chg() { public void on(boolean v) { s.showFps = v; } });

        header("Controles en pantalla");
        sw("Mostrar controles tactiles", s.showKeypad, new Chg() { public void on(boolean v) { s.showKeypad = v; } });
        seek("Tamano de los botones", 60, 135, s.keypadSize, "%", new Num() { public void on(int v) { s.keypadSize = v; } });
        seek("Opacidad de los botones", 15, 95, s.keypadAlpha, "%", new Num() { public void on(int v) { s.keypadAlpha = v; } });
        sw("Modo zurdo (invierte los lados)", s.leftHanded, new Chg() { public void on(boolean v) { s.leftHanded = v; } });
        sw("Vibracion al tocar un boton", s.haptics, new Chg() { public void on(boolean v) { s.haptics = v; } });
        spinner("Diagonales del D-pad", new String[]{"Dos flechas a la vez", "Teclas 1 / 3 / 7 / 9"}, s.diagMode,
                new Sel() { public void on(int i) { s.diagMode = i; } });
        keySpinner("Boton extra A", s.keyA, new Num() { public void on(int v) { s.keyA = v; } });
        keySpinner("Boton extra B", s.keyB, new Num() { public void on(int v) { s.keyB = v; } });
        keySpinner("Boton extra C", s.keyC, new Num() { public void on(int v) { s.keyC = v; } });
        keySpinner("Boton extra D", s.keyD, new Num() { public void on(int v) { s.keyD = v; } });
        sw("Tocar la pantalla del juego (para juegos tactiles)", s.touchToPointer, new Chg() { public void on(boolean v) { s.touchToPointer = v; } });
        sw("Repetir tecla al mantener pulsada", s.keyRepeat, new Chg() { public void on(boolean v) { s.keyRepeat = v; } });

        header("Sonido y vibracion");
        sw("Sonido", s.sound, new Chg() { public void on(boolean v) { s.sound = v; } });
        sw("Vibracion del juego", s.vibration, new Chg() { public void on(boolean v) { s.vibration = v; } });

        header("Compatibilidad");
        note("Identidad del telefono que ve el juego. Algunos juegos eligen sus controles segun esta marca "
                + "(por ejemplo, los de Sony Ericsson buscan \"SonyEricsson\").");
        EditText et = new EditText(this);
        et.setText(s.platform);
        et.setSingleLine(true);
        et.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence c, int a, int b, int d) {}
            public void onTextChanged(CharSequence c, int a, int b, int d) {}
            public void afterTextChanged(Editable e) { s.platform = e.toString().trim(); }
        });
        col.addView(et);

        Button reset = new Button(this);
        reset.setText("Restablecer ajustes");
        reset.setAllCaps(false);
        reset.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                info.settingsFile().delete();
                Toast.makeText(SettingsActivity.this, "Ajustes restablecidos", Toast.LENGTH_SHORT).show();
                finishNoSave = true;
                finish();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = (int) (20 * dp);
        col.addView(reset, lp);
    }

    private boolean finishNoSave;

    @Override protected void onPause() {
        super.onPause();
        if (!finishNoSave && s != null) {
            if (s.platform.length() == 0) s.platform = "SonyEricssonK800i/R1JG";
            s.save();
        }
    }

    // ------------------------------------------------------------------ constructores de filas

    private interface Sel { void on(int index); }
    private interface Chg { void on(boolean v); }
    private interface Num { void on(int v); }

    private int resIndex() {
        for (int i = 0; i < RES.length; i++) if (RES[i][0] == s.width && RES[i][1] == s.height) return i;
        return 4;
    }

    private void title(String t, int sp) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(0xFFE8ECF2);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        col.addView(v);
    }

    private void header(String t) {
        TextView v = new TextView(this);
        v.setText(t.toUpperCase());
        v.setTextSize(12);
        v.setTextColor(0xFF4F8CFF);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setPadding(0, (int) (22 * dp), 0, (int) (4 * dp));
        col.addView(v);
    }

    private void note(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(12);
        v.setTextColor(0xFF8E99A8);
        v.setPadding(0, 0, 0, (int) (6 * dp));
        col.addView(v);
    }

    private void sw(String label, boolean value, final Chg c) {
        Switch w = new Switch(this);
        w.setText(label);
        w.setTextSize(15);
        w.setChecked(value);
        w.setMinHeight((int) (48 * dp));
        w.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            public void onCheckedChanged(CompoundButton b, boolean v) { c.on(v); }
        });
        col.addView(w);
    }

    private void spinner(String label, String[] items, int sel, final Sel c) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(13);
        t.setTextColor(0xFF8E99A8);
        t.setPadding(0, (int) (8 * dp), 0, 0);
        col.addView(t);
        Spinner sp = new Spinner(this);
        sp.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, items));
        sp.setSelection(Math.max(0, Math.min(items.length - 1, sel)));
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { c.on(pos); }
            public void onNothingSelected(AdapterView<?> p) {}
        });
        col.addView(sp);
    }

    private void keySpinner(String label, int current, final Num c) {
        int idx = 8;
        for (int i = 0; i < KEY_CODES.length; i++) if (KEY_CODES[i] == current) idx = i;
        spinner(label, KEY_LABELS, idx, new Sel() { public void on(int i) { c.on(KEY_CODES[i]); } });
    }

    private void seek(String label, final int min, int max, int value, final String unit, final Num c) {
        final TextView t = new TextView(this);
        t.setText(label + ": " + value + unit);
        t.setTextSize(15);
        t.setTextColor(0xFFE8ECF2);
        t.setPadding(0, (int) (10 * dp), 0, 0);
        col.addView(t);
        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(Math.max(0, value - min));
        final String l = label;
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s2, int p, boolean user) { c.on(p + min); t.setText(l + ": " + (p + min) + unit); }
            public void onStartTrackingTouch(SeekBar s2) {}
            public void onStopTrackingTouch(SeekBar s2) {}
        });
        col.addView(sb);
    }
}
