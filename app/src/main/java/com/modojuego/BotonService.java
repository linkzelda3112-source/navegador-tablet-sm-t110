package com.modojuego;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

import java.util.HashSet;
import java.util.Set;

/** Vigila la combinación del control y regresa al menú. */
public class BotonService extends AccessibilityService {
    /** Verdadero mientras se está eligiendo la combinación en el menú. */
    static volatile boolean capturando;

    private final Set<Integer> presionados = new HashSet<>();

    static Set<Integer> combo(android.content.Context c) {
        String s = Datos.prefs(c).getString("combo",
                KeyEvent.KEYCODE_BUTTON_SELECT + "," + KeyEvent.KEYCODE_BUTTON_START);
        Set<Integer> r = new HashSet<>();
        for (String n : s.split(",")) r.add(Integer.parseInt(n));
        return r;
    }

    @Override
    protected boolean onKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (e.getAction() == KeyEvent.ACTION_UP) {
            presionados.remove(k);
            return false;
        }
        if (capturando || !Datos.activo(this) || e.getRepeatCount() > 0) return false;
        presionados.add(k);
        Set<Integer> combo = combo(this);
        if (combo.contains(k) && presionados.containsAll(combo)) {
            presionados.clear();
            startActivity(new Intent(this, HomeActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
            return true;
        }
        return false;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Al cambiar de ventana se olvidan las teclas, por si se perdió algún "soltar".
        presionados.clear();
    }

    @Override
    public void onInterrupt() {
    }
}
