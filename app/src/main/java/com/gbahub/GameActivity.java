package com.gbahub;

import android.app.Activity;
import android.app.Dialog;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

/** Pantalla de juego: la vista del emulador y el menú de pausa. */
public final class GameActivity extends Activity implements GameView.Host {
    private GameView view;
    private FrameLayout root;
    private View menu;
    private TextView fastRow;
    private Library.Game game;
    private boolean menuOpen;
    private long startMs;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        game = Library.find(this, getIntent().getStringExtra("id"));
        if (game == null) {
            finish();
            return;
        }
        int o = Prefs.getInt(this, Prefs.ORIENT, 0);
        setRequestedOrientation(o == 1 ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : o == 2 ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT : ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        view = new GameView(this, game, this, getIntent().getBooleanExtra("resume", false));
        root.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        buildMenu();
        setContentView(root);
        view.start();
    }

    // ------------------------------------------------------------------ ciclo de vida

    @Override
    protected void onResume() {
        super.onResume();
        if (view == null) return;
        goImmersive();
        startMs = System.currentTimeMillis();
        if (!menuOpen) view.resumeEmu();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (view == null) return;
        view.pauseEmu();
        Library.touch(this, game, System.currentTimeMillis() - startMs);
        startMs = System.currentTimeMillis();
        view.flushSave();
        view.saveThumb();
        view.saveState(0);
        showMenu();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (view != null) {
            view.stop();
            view.flushSave();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) goImmersive();
    }

    @SuppressWarnings("deprecation")
    private void goImmersive() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    // ------------------------------------------------------------------ teclas

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE || k == KeyEvent.KEYCODE_BUTTON_MODE) {
            if (e.getAction() == KeyEvent.ACTION_UP) toggleMenu();
            return true;
        }
        if (!menuOpen && view != null) {
            int act = e.getAction();
            if ((act == KeyEvent.ACTION_DOWN || act == KeyEvent.ACTION_UP) && view.onGameKey(k, act == KeyEvent.ACTION_DOWN)) {
                return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public void onBackPressed() {
        toggleMenu();
    }

    // ------------------------------------------------------------------ GameView.Host

    @Override
    public void onMenu() {
        showMenu();
    }

    @Override
    public void onFastChanged(boolean on) {
        if (fastRow != null) fastRow.setText(on ? "Avance rápido: activado" : "Avance rápido: desactivado");
    }

    @Override
    public void onFatal(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        finish();
    }

    // ------------------------------------------------------------------ menú de pausa

    private void buildMenu() {
        FrameLayout scrim = new FrameLayout(this);
        scrim.setBackgroundColor(0xD9090611);
        scrim.setClickable(true);
        scrim.setVisibility(View.GONE);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.dp(20), Ui.dp(20), Ui.dp(20), Ui.dp(12));
        card.setBackground(Ui.round(Ui.SURFACE, 26));

        TextView t = Ui.text(this, game.name, 20, Ui.TEXT, true);
        t.setMaxLines(2);
        card.addView(t);
        TextView s = Ui.text(this, "En pausa", 13, Ui.MUTED, false);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = Ui.dp(4);
        sp.bottomMargin = Ui.dp(14);
        card.addView(s, sp);

        card.addView(Ui.row(this, "Continuar", Ui.ACCENT, v -> hideMenu()));
        card.addView(Ui.row(this, "Guardar estado", Ui.TEXT, v -> pickSlot(true)));
        card.addView(Ui.row(this, "Cargar estado", Ui.TEXT, v -> pickSlot(false)));
        fastRow = Ui.row(this, "Avance rápido: desactivado", Ui.TEXT, v -> view.setFast(!view.isFast()));
        card.addView(fastRow);
        card.addView(Ui.row(this, "Logros", Ui.TEXT, v -> Achievements.show(this, game)));
        card.addView(Ui.row(this, "Pantalla y calidad", Ui.TEXT, v -> showDisplay()));
        card.addView(Ui.row(this, "Reiniciar juego", Ui.TEXT, v -> {
            view.resetGame();
            hideMenu();
        }));
        card.addView(Ui.row(this, "Salir al hub", Ui.ACCENT2, v -> finish()));

        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(card);
        int maxW = Math.min(Ui.dp(340), (int) (getResources().getDisplayMetrics().widthPixels * 0.9f));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(maxW, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        scrim.addView(sv, lp);
        menu = scrim;
        root.addView(menu, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void toggleMenu() {
        if (menuOpen) hideMenu(); else showMenu();
    }

    private void showMenu() {
        if (menu == null) return;
        menuOpen = true;
        view.pauseEmu();
        view.setFast(false);
        menu.setVisibility(View.VISIBLE);
    }

    private void hideMenu() {
        menuOpen = false;
        menu.setVisibility(View.GONE);
        view.resumeEmu();
    }

    private static final String[] FILTERS = {"Píxeles nítidos (sin filtro)", "Suave (bilineal)", "Nítido ×3",
            "Bordes suavizados (Scale3x)", "Pantalla LCD (rejilla)"};
    private static final String[] FITS = {"Proporción original", "Escala entera (píxeles perfectos)", "Estirar (llenar el espacio)"};

    /** Cambia calidad de imagen, ajuste y colores sin salir del juego; el cambio se ve de inmediato y queda guardado. */
    private void showDisplay() {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(section("Calidad de imagen"));
        final TextView[] fr = new TextView[FILTERS.length];
        for (int i = 0; i < FILTERS.length; i++) {
            final int idx = i;
            fr[i] = chip(FILTERS[i], view.getFilter() == i);
            fr[i].setOnClickListener(v -> {
                view.setFilter(idx);
                for (int k = 0; k < fr.length; k++) fr[k].setBackground(Ui.round(k == idx ? Ui.ACCENT : Ui.SURFACE2, 12));
            });
            body.addView(fr[i], chipLp());
        }
        body.addView(section("Tamaño de la pantalla"));
        final TextView[] tr = new TextView[FITS.length];
        for (int i = 0; i < FITS.length; i++) {
            final int idx = i;
            tr[i] = chip(FITS[i], view.getFit() == i);
            tr[i].setOnClickListener(v -> {
                view.setFit(idx);
                for (int k = 0; k < tr.length; k++) tr[k].setBackground(Ui.round(k == idx ? Ui.ACCENT : Ui.SURFACE2, 12));
            });
            body.addView(tr[i], chipLp());
        }
        body.addView(section("Colores"));
        final TextView col = chip(colorLabel(view.getColorFix()), view.getColorFix());
        col.setOnClickListener(v -> {
            boolean on = !view.getColorFix();
            view.setColorFix(on);
            col.setText(colorLabel(on));
            col.setBackground(Ui.round(on ? Ui.ACCENT : Ui.SURFACE2, 12));
        });
        body.addView(col, chipLp());
        Dialog d = Ui.sheet(this, "Pantalla y calidad", body);
        d.show();
    }

    private static String colorLabel(boolean on) {
        return on ? "Colores de la consola: activados" : "Colores de la consola: desactivados";
    }

    private TextView section(String text) {
        TextView t = Ui.text(this, text.toUpperCase(), 11, Ui.ACCENT, true);
        t.setLetterSpacing(0.12f);
        t.setPadding(Ui.dp(4), Ui.dp(14), 0, Ui.dp(2));
        return t;
    }

    private TextView chip(String label, boolean on) {
        TextView t = Ui.text(this, label, 13, Color.WHITE, true);
        t.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
        t.setBackground(Ui.round(on ? Ui.ACCENT : Ui.SURFACE2, 12));
        return t;
    }

    private LinearLayout.LayoutParams chipLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(6);
        return lp;
    }

    private void pickSlot(boolean save) {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] dlg = new Dialog[1];
        for (int i = 1; i <= 3; i++) {
            final int slot = i;
            File f = Library.stateFile(this, game, slot);
            String when = f.exists() ? DateFormat.format("d MMM, HH:mm", f.lastModified()).toString() : "vacía";
            body.addView(Ui.row(this, "Ranura " + slot + "  ·  " + when, Ui.TEXT, v -> {
                dlg[0].dismiss();
                if (save) {
                    boolean ok = view.saveState(slot);
                    Toast.makeText(this, ok ? "Estado guardado en la ranura " + slot : "No se pudo guardar", Toast.LENGTH_SHORT).show();
                    if (ok) hideMenu();
                } else if (!f.exists()) {
                    Toast.makeText(this, "La ranura " + slot + " está vacía", Toast.LENGTH_SHORT).show();
                } else {
                    boolean ok = view.loadState(slot);
                    Toast.makeText(this, ok ? "Estado cargado" : "No se pudo cargar ese estado", Toast.LENGTH_SHORT).show();
                    if (ok) hideMenu();
                }
            }));
        }
        dlg[0] = Ui.sheet(this, save ? "Guardar estado" : "Cargar estado", body);
        dlg[0].show();
    }
}
