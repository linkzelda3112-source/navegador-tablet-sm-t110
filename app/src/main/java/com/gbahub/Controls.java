package com.gbahub;

import android.content.Context;
import android.view.KeyEvent;

import com.gbahub.core.Gba;

/** Asignación de botones del mando/teclado. Cada acción tiene una tecla propia que el usuario puede cambiar en Ajustes. */
final class Controls {
    private Controls() {}

    /** Acciones asignables. FAST es el avance rápido (no es un botón de la GBA). */
    static final int FAST = 0x10000;
    static final int[] ACTIONS = {Gba.KEY_UP, Gba.KEY_DOWN, Gba.KEY_LEFT, Gba.KEY_RIGHT, Gba.KEY_A, Gba.KEY_B,
            Gba.KEY_L, Gba.KEY_R, Gba.KEY_START, Gba.KEY_SELECT, FAST};
    static final String[] NAMES = {"Arriba", "Abajo", "Izquierda", "Derecha", "Botón A", "Botón B",
            "Botón L", "Botón R", "Start", "Select", "Avance rápido"};
    // teclas por omisión (el A de la GBA va en el botón derecho del mando, como en la consola)
    private static final int[] DEFAULT = {KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_L1,
            KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_R2};

    private static String key(int i) {
        return "pad_" + i;
    }

    /** Tecla asignada a la acción i (la de fábrica si no se cambió). */
    static int get(Context c, int i) {
        return Prefs.getInt(c, key(i), DEFAULT[i]);
    }

    static void set(Context c, int i, int keyCode) {
        Prefs.putInt(c, key(i), keyCode);
    }

    static void reset(Context c) {
        for (int i = 0; i < ACTIONS.length; i++) Prefs.remove(c, key(i));
    }

    static String keyName(int keyCode) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_BUTTON_A: return "A del mando";
            case KeyEvent.KEYCODE_BUTTON_B: return "B del mando";
            case KeyEvent.KEYCODE_BUTTON_X: return "X del mando";
            case KeyEvent.KEYCODE_BUTTON_Y: return "Y del mando";
            case KeyEvent.KEYCODE_BUTTON_L1: return "L1";
            case KeyEvent.KEYCODE_BUTTON_R1: return "R1";
            case KeyEvent.KEYCODE_BUTTON_L2: return "L2";
            case KeyEvent.KEYCODE_BUTTON_R2: return "R2";
            case KeyEvent.KEYCODE_BUTTON_START: return "Start del mando";
            case KeyEvent.KEYCODE_BUTTON_SELECT: return "Select del mando";
            case KeyEvent.KEYCODE_BUTTON_THUMBL: return "Stick izq. (clic)";
            case KeyEvent.KEYCODE_BUTTON_THUMBR: return "Stick der. (clic)";
            case KeyEvent.KEYCODE_DPAD_UP: return "Cruceta arriba";
            case KeyEvent.KEYCODE_DPAD_DOWN: return "Cruceta abajo";
            case KeyEvent.KEYCODE_DPAD_LEFT: return "Cruceta izquierda";
            case KeyEvent.KEYCODE_DPAD_RIGHT: return "Cruceta derecha";
            case KeyEvent.KEYCODE_DPAD_CENTER: return "Centro de la cruceta";
            default:
                String s = KeyEvent.keyCodeToString(keyCode);
                return s.startsWith("KEYCODE_") ? s.substring(8).replace('_', ' ') : s;
        }
    }

    /** Tabla de teclas ya cargada, para consultar rápido desde el hilo de entrada. */
    static final class Map {
        private final int[] keys = new int[ACTIONS.length];

        Map(Context c) {
            for (int i = 0; i < keys.length; i++) keys[i] = get(c, i);
        }

        /** Acción (bit de la GBA o FAST) de una tecla, o 0 si no está asignada. */
        int action(int keyCode) {
            for (int i = 0; i < keys.length; i++) if (keys[i] == keyCode) return ACTIONS[i];
            return 0;
        }
    }
}
