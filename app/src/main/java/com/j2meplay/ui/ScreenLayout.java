package com.j2meplay.ui;

import android.graphics.RectF;
import com.j2meplay.rt.GameSettings;

/** Calcula donde se dibuja la pantalla del juego y la zona de controles. Lo comparten GameView y KeypadView. */
public final class ScreenLayout {
    public int viewW, viewH;
    public boolean portrait;
    public final RectF game = new RectF();
    /** Zona libre debajo del juego (vertical) o toda la pantalla (horizontal). */
    public final RectF controls = new RectF();
    public float scale = 1f;

    public void compute(int w, int h, int gw, int gh, GameSettings s, boolean keypadVisible, float topInset) {
        viewW = w; viewH = h;
        portrait = h >= w;
        float availL = 0, availT, availR = w, availB;
        if (portrait) {
            availT = topInset;
            availB = keypadVisible ? Math.min(h, topInset + (h - topInset) * 0.60f) : h;
        } else {
            availT = 0;
            availB = h;
        }
        float aw = availR - availL, ah = availB - availT;
        float sc = Math.min(aw / gw, ah / gh);
        float gwScaled, ghScaled;
        switch (s.scaleMode) {
            case GameSettings.SCALE_STRETCH:
                gwScaled = aw; ghScaled = ah; sc = Math.min(aw / gw, ah / gh);
                break;
            case GameSettings.SCALE_INTEGER:
                float is = (float) Math.floor(sc);
                if (is >= 1f) sc = is;
                gwScaled = gw * sc; ghScaled = gh * sc;
                break;
            default:
                gwScaled = gw * sc; ghScaled = gh * sc;
        }
        float left = availL + (aw - gwScaled) / 2f;
        float top;
        if (portrait && keypadVisible) top = availT;
        else top = availT + (ah - ghScaled) / 2f;
        game.set(left, top, left + gwScaled, top + ghScaled);
        scale = gwScaled / gw;
        if (portrait) controls.set(0, game.bottom, w, h);
        else controls.set(0, 0, w, h);
    }

    /** Convierte un punto de pantalla en coordenadas del juego; devuelve false si cae fuera. */
    public boolean toGame(float x, float y, int gw, int gh, int[] out) {
        if (!game.contains(x, y)) return false;
        out[0] = Math.max(0, Math.min(gw - 1, (int) ((x - game.left) / game.width() * gw)));
        out[1] = Math.max(0, Math.min(gh - 1, (int) ((y - game.top) / game.height() * gh)));
        return true;
    }
}
