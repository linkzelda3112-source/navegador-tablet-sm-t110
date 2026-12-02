package com.j2meplay.rt;

import android.os.Handler;
import android.os.Looper;
import java.util.HashMap;
import javax.microedition.lcdui.Display;

/** Reune las pulsaciones (tactil, teclado fisico, mando) y las entrega al juego sin duplicar eventos. */
public final class InputRouter {
    private final HashMap<Integer, Integer> held = new HashMap<Integer, Integer>();
    private final HashMap<Integer, Runnable> repeaters = new HashMap<Integer, Runnable>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private volatile boolean repeat = true;

    public void setRepeat(boolean r) { repeat = r; }

    public void press(final int code) {
        boolean first;
        synchronized (this) {
            Integer c = held.get(code);
            first = c == null || c == 0;
            held.put(code, c == null ? 1 : c + 1);
        }
        if (!first) return;
        Display.dispatchKey(0, code);
        if (!repeat) return;
        Runnable r = new Runnable() {
            public void run() {
                synchronized (InputRouter.this) {
                    Integer c = held.get(code);
                    if (c == null || c == 0) return;
                }
                Display.dispatchKey(2, code);
                handler.postDelayed(this, 90);
            }
        };
        synchronized (this) { repeaters.put(code, r); }
        handler.postDelayed(r, 450);
    }

    public void release(int code) {
        boolean last = false;
        Runnable r = null;
        synchronized (this) {
            Integer c = held.get(code);
            if (c == null || c <= 0) return;
            if (c == 1) { held.remove(code); last = true; r = repeaters.remove(code); }
            else held.put(code, c - 1);
        }
        if (r != null) handler.removeCallbacks(r);
        if (last) Display.dispatchKey(1, code);
    }

    public void releaseAll() {
        Integer[] codes;
        synchronized (this) { codes = held.keySet().toArray(new Integer[0]); }
        for (int code : codes) {
            Runnable r;
            synchronized (this) { held.remove(code); r = repeaters.remove(code); }
            if (r != null) handler.removeCallbacks(r);
            Display.dispatchKey(1, code);
        }
    }

    /** Pulsacion rapida (toque) de una tecla. */
    public void tap(final int code) {
        press(code);
        handler.postDelayed(new Runnable() { public void run() { release(code); } }, 80);
    }
}
