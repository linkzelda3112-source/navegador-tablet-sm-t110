package com.j2meplay.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.SparseArray;
import android.util.SparseIntArray;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import com.j2meplay.rt.GameSettings;
import java.util.ArrayList;
import java.util.HashSet;

/**
 * Teclado tactil: D-pad con 8 direcciones, boton de disparo grande, 4 botones extra configurables,
 * soft keys, teclado numerico desplegable y boton de menu. Soporta multitoque.
 */
public class KeypadView extends View {
    public interface Listener {
        void keyDown(int code);
        void keyUp(int code);
        void softKey(boolean left, boolean down);
        void menu();
        /** type: 0 = down, 1 = up, 2 = move; coordenadas de pantalla. */
        void gameTouch(int type, float x, float y);
    }

    private static final int C_NONE = 0, C_DPAD = 1, C_FIRE = 2, C_A = 3, C_B = 4, C_C = 5, C_D = 6,
            C_SOFTL = 7, C_SOFTR = 8, C_MENU = 9, C_NUM = 10, C_NUMKEY = 100, C_GAME = -1;

    private static final int[] NUMPAD_CODES = {49, 50, 51, 52, 53, 54, 55, 56, 57, 42, 48, 35};
    private static final String[] NUMPAD_LABELS = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#"};

    private static final class Ctl {
        int id;
        boolean round;
        float cx, cy, r;      // redondo
        final RectF rect = new RectF(); // rectangular
        String label = "";
        int key;
    }

    private final ScreenLayout layout;
    private final GameSettings s;
    private final float dp;
    private Listener listener;

    private final ArrayList<Ctl> ctls = new ArrayList<Ctl>();
    private final SparseArray<Ctl> byId = new SparseArray<Ctl>();
    private final SparseIntArray owner = new SparseIntArray();
    private final HashSet<Integer> pressed = new HashSet<Integer>();
    private final HashSet<Integer> dpadKeys = new HashSet<Integer>();
    private int dpadSectorMask;   // 1 arriba, 2 abajo, 4 izquierda, 8 derecha
    private int dpadPointer = -1;
    private boolean numpadOpen;
    private String softL = "Izq", softR = "Der";
    private boolean gameTouchActive;
    private int gameTouchPointer = -1;
    private int lastW, lastH;

    private final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint strokeP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint accentP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF tmp = new RectF();

    public KeypadView(Context ctx, ScreenLayout layout, GameSettings settings) {
        super(ctx);
        this.layout = layout;
        this.s = settings;
        this.dp = ctx.getResources().getDisplayMetrics().density;
        strokeP.setStyle(Paint.Style.STROKE);
        strokeP.setStrokeWidth(1.5f * dp);
        textP.setTextAlign(Paint.Align.CENTER);
        textP.setFakeBoldText(true);
        accentP.setStyle(Paint.Style.FILL);
        setHapticFeedbackEnabled(true);
    }

    public void setListener(Listener l) { listener = l; }

    public boolean isNumpadOpen() { return numpadOpen; }

    public void setNumpadOpen(boolean open) {
        if (numpadOpen == open) return;
        releaseEverything();
        numpadOpen = open;
        relayout();
        invalidate();
    }

    public void setSoftLabels(String left, String right) {
        softL = left == null || left.length() == 0 ? "Izq" : left;
        softR = right == null || right.length() == 0 ? "Der" : right;
        Ctl l = byId.get(C_SOFTL), r = byId.get(C_SOFTR);
        if (l != null) l.label = softL;
        if (r != null) r.label = softR;
        invalidate();
    }

    public void relayout() {
        buildControls(getWidth(), getHeight());
        invalidate();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        buildControls(w, h);
    }

    // ------------------------------------------------------------------ geometria

    private Ctl add(int id) {
        Ctl c = new Ctl();
        c.id = id;
        ctls.add(c);
        byId.put(id, c);
        return c;
    }

    private void round(int id, float cx, float cy, float r, String label, int key) {
        Ctl c = add(id);
        c.round = true; c.cx = cx; c.cy = cy; c.r = r; c.label = label; c.key = key;
    }

    private void rect(int id, float l, float t, float r, float b, String label, int key) {
        Ctl c = add(id);
        c.round = false; c.rect.set(l, t, r, b); c.label = label; c.key = key;
    }

    private void buildControls(int w, int h) {
        lastW = w; lastH = h;
        ctls.clear();
        byId.clear();
        if (w <= 0 || h <= 0) return;
        float u = Math.max(0.6f, Math.min(1.35f, s.keypadSize / 100f));
        float m = 14 * dp;
        boolean lh = s.leftHanded;

        if (!s.showKeypad) {
            float r = 22 * dp;
            round(C_MENU, w - m - r, layout.portrait ? Math.max(layout.game.top, 0) + m + r : m + r, r, "", 0);
            return;
        }

        if (layout.portrait) buildPortrait(w, h, u, m, lh);
        else buildLandscape(w, h, u, m, lh);
    }

    private void buildPortrait(int w, int h, float u, float m, boolean lh) {
        float top = layout.game.bottom;
        float ch = h - top;
        float rowH = Math.max(44 * dp, Math.min(64 * dp, ch * 0.12f));
        float rowTop = top + 6 * dp;

        // fila superior: soft keys y botones centrales
        float softW = Math.min(w * 0.30f, 150 * dp);
        float softH = rowH * 0.8f;
        float ly = rowTop;
        float leftX = lh ? w - m - softW : m, rightX = lh ? m : w - m - softW;
        rect(C_SOFTL, leftX, ly, leftX + softW, ly + softH, softL, -6);
        rect(C_SOFTR, rightX, ly, rightX + softW, ly + softH, softR, -7);
        float cr = softH * 0.5f;
        float mid = w / 2f;
        round(C_NUM, mid - cr * 1.25f, ly + softH / 2f, cr, "123", 0);
        round(C_MENU, mid + cr * 1.25f, ly + softH / 2f, cr, "", 0);

        float main0 = rowTop + rowH + 4 * dp;
        float mainH = h - m - main0;
        if (numpadOpen) { buildNumpad(w / 2f, main0 + mainH / 2f, w - 2 * m, mainH); return; }

        float rd = Math.min(w * 0.215f, mainH * 0.47f) * u;
        float rf = Math.min(w * 0.125f, mainH / 4.3f) * u;
        rd = Math.min(rd, w * 0.25f);
        float cyMain = main0 + mainH * 0.54f;
        float dCx = lh ? w - m - rd - 6 * dp : m + rd + 6 * dp;
        float dCy = Math.min(cyMain, h - m - rd);
        round(C_DPAD, dCx, dCy, rd, "", 0);

        float fCx = lh ? m + rf * 1.15f : w - m - rf * 1.15f;
        float fCy = Math.min(h - m - rf * 1.15f, main0 + mainH - rf * 1.4f);
        buildActions(fCx, fCy, rf, lh);
    }

    private void buildLandscape(int w, int h, float u, float m, boolean lh) {
        float rd = Math.min(h * 0.26f, w * 0.14f) * u;
        float rf = Math.min(h * 0.155f, w * 0.085f) * u;
        float dCx = lh ? w - m - rd - 4 * dp : m + rd + 4 * dp;
        float fCx = lh ? m + rf * 1.15f + 4 * dp : w - m - rf * 1.15f - 4 * dp;

        float softW = Math.min(w * 0.13f, 120 * dp);
        float softH = Math.min(44 * dp, h * 0.1f);
        float leftX = lh ? w - m - softW : m, rightX = lh ? m : w - m - softW;
        rect(C_SOFTL, leftX, m, leftX + softW, m + softH, softL, -6);
        rect(C_SOFTR, rightX, m, rightX + softW, m + softH, softR, -7);
        float cr = softH * 0.5f;
        round(C_NUM, leftX + cr, m + softH + cr + 8 * dp, cr, "123", 0);
        round(C_MENU, rightX + softW - cr, m + softH + cr + 8 * dp, cr, "", 0);

        if (numpadOpen) { buildNumpad(w / 2f, h / 2f, Math.min(w * 0.4f, h * 0.95f), h * 0.92f); return; }

        round(C_DPAD, dCx, h - m - rd, rd, "", 0);
        buildActions(fCx, h - m - rf * 1.15f, rf, lh);
    }

    private void buildActions(float cx, float cy, float rf, boolean lh) {
        round(C_FIRE, cx, cy, rf, "OK", -5);
        float rs = Math.max(rf * 0.52f, 20 * dp);
        float sgn = lh ? -1 : 1; // a la derecha el arco abre hacia la izquierda; zurdos al reves
        double[] ang = {180, 135, 90, 45};
        float[] dist = {1.80f, 1.9f, 1.8f, 1.9f};
        int[] ids = {C_A, C_B, C_C, C_D};
        int[] keys = {s.keyA, s.keyB, s.keyC, s.keyD};
        for (int i = 0; i < 4; i++) {
            double a = Math.toRadians(ang[i]);
            float dx = (float) Math.cos(a) * dist[i] * rf * sgn;
            float dy = -(float) Math.sin(a) * dist[i] * rf;
            // los zurdos usan el arco espejado, pero la etiqueta/orden se mantiene
            round(ids[i], cx + dx, cy + dy, rs, GameSettings.keyLabel(keys[i]), keys[i]);
        }
    }

    private void buildNumpad(float cx, float cy, float totalW, float totalH) {
        float gap = 8 * dp;
        float kw = Math.min((totalW - 4 * gap) / 3f, (totalH - 5 * gap) / 4f);
        kw = Math.min(kw, 90 * dp * 1.6f);
        float gridW = 3 * kw + 2 * gap, gridH = 4 * kw + 3 * gap;
        float x0 = cx - gridW / 2f, y0 = cy - gridH / 2f;
        for (int i = 0; i < 12; i++) {
            int col = i % 3, row = i / 3;
            float l = x0 + col * (kw + gap), t = y0 + row * (kw + gap);
            rect(C_NUMKEY + i, l, t, l + kw, t + kw, NUMPAD_LABELS[i], NUMPAD_CODES[i]);
        }
    }

    // ------------------------------------------------------------------ dibujo

    private int a(float f) { return Math.max(0, Math.min(255, Math.round(f * 255f * s.keypadAlpha / 100f))); }

    private void paintBase(boolean down) {
        fillP.setStyle(Paint.Style.FILL);
        fillP.setColor(down ? Color.argb(a(1.25f), 70, 130, 255) : Color.argb(a(1f), 28, 32, 40));
        strokeP.setColor(Color.argb(a(1.4f), 205, 214, 228));
    }

    @Override protected void onDraw(Canvas c) {
        if (lastW != getWidth() || lastH != getHeight()) buildControls(getWidth(), getHeight());
        for (Ctl k : ctls) {
            boolean down = pressed.contains(k.id);
            switch (k.id) {
                case C_DPAD: drawDpad(c, k); break;
                case C_MENU: drawMenu(c, k, down); break;
                default:
                    if (k.round) drawRound(c, k, down); else drawRect(c, k, down);
            }
        }
    }

    private void drawRound(Canvas c, Ctl k, boolean down) {
        paintBase(down);
        c.drawCircle(k.cx, k.cy, k.r, fillP);
        c.drawCircle(k.cx, k.cy, k.r, strokeP);
        drawLabel(c, k.label, k.cx, k.cy, k.r * (k.id == C_FIRE ? 0.7f : 0.9f), k.r);
    }

    private void drawRect(Canvas c, Ctl k, boolean down) {
        paintBase(down);
        float rad = Math.min(k.rect.width(), k.rect.height()) * 0.22f;
        c.drawRoundRect(k.rect, rad, rad, fillP);
        c.drawRoundRect(k.rect, rad, rad, strokeP);
        float size = Math.min(k.rect.height() * 0.42f, k.rect.width() * 0.34f);
        drawLabel(c, k.label, k.rect.centerX(), k.rect.centerY(), size, Math.min(k.rect.width(), k.rect.height()));
    }

    private void drawLabel(Canvas c, String label, float cx, float cy, float size, float maxW) {
        if (label == null || label.length() == 0) return;
        textP.setColor(Color.argb(a(2.2f), 255, 255, 255));
        textP.setTextSize(Math.max(10 * dp, size * 0.8f));
        float w = textP.measureText(label);
        float lim = maxW * 1.9f;
        if (w > lim) textP.setTextSize(textP.getTextSize() * lim / w);
        Paint.FontMetrics fm = textP.getFontMetrics();
        c.drawText(label, cx, cy - (fm.ascent + fm.descent) / 2f, textP);
    }

    private void drawMenu(Canvas c, Ctl k, boolean down) {
        paintBase(down);
        c.drawCircle(k.cx, k.cy, k.r, fillP);
        c.drawCircle(k.cx, k.cy, k.r, strokeP);
        textP.setColor(Color.argb(a(2.2f), 255, 255, 255));
        float lw = k.r * 0.9f, gap = k.r * 0.32f, th = Math.max(2f * dp, k.r * 0.12f);
        for (int i = -1; i <= 1; i++) {
            tmp.set(k.cx - lw / 2f, k.cy + i * gap - th / 2f, k.cx + lw / 2f, k.cy + i * gap + th / 2f);
            c.drawRoundRect(tmp, th, th, textP);
        }
    }

    private void drawDpad(Canvas c, Ctl k) {
        paintBase(false);
        c.drawCircle(k.cx, k.cy, k.r, fillP);
        c.drawCircle(k.cx, k.cy, k.r, strokeP);
        // sectores activos
        accentP.setColor(Color.argb(a(1.5f), 70, 130, 255));
        if (dpadSectorMask != 0) {
            float start;
            switch (dpadSectorMask) {
                case 8: start = -30; break;
                case 8 | 2: start = 30; break;          // abajo-derecha (en pantalla, y crece hacia abajo)
                case 2: start = 60; break;
                case 2 | 4: start = 120; break;
                case 4: start = 150; break;
                case 4 | 1: start = 210; break;
                case 1: start = 240; break;
                case 1 | 8: start = 300; break;
                default: start = 0;
            }
            float sweep = (dpadSectorMask == 1 || dpadSectorMask == 2 || dpadSectorMask == 4 || dpadSectorMask == 8) ? 60 : 30;
            tmp.set(k.cx - k.r, k.cy - k.r, k.cx + k.r, k.cy + k.r);
            c.drawArc(tmp, start, sweep, true, accentP);
        }
        // anillo interior
        strokeP.setColor(Color.argb(a(0.9f), 205, 214, 228));
        c.drawCircle(k.cx, k.cy, k.r * 0.30f, strokeP);
        // flechas
        textP.setColor(Color.argb(a(2.2f), 255, 255, 255));
        float d = k.r * 0.64f, t = k.r * 0.17f;
        arrow(c, k.cx, k.cy - d, 0, t);
        arrow(c, k.cx, k.cy + d, 2, t);
        arrow(c, k.cx - d, k.cy, 3, t);
        arrow(c, k.cx + d, k.cy, 1, t);
    }

    /** dir: 0 arriba, 1 derecha, 2 abajo, 3 izquierda */
    private void arrow(Canvas c, float x, float y, int dir, float t) {
        path.reset();
        switch (dir) {
            case 0: path.moveTo(x, y - t); path.lineTo(x - t, y + t); path.lineTo(x + t, y + t); break;
            case 2: path.moveTo(x, y + t); path.lineTo(x - t, y - t); path.lineTo(x + t, y - t); break;
            case 3: path.moveTo(x - t, y); path.lineTo(x + t, y - t); path.lineTo(x + t, y + t); break;
            default: path.moveTo(x + t, y); path.lineTo(x - t, y - t); path.lineTo(x - t, y + t); break;
        }
        path.close();
        c.drawPath(path, textP);
    }

    // ------------------------------------------------------------------ tactil

    private int hit(float x, float y) {
        int best = C_NONE;
        float bestScore = 1e9f;
        for (Ctl k : ctls) {
            float score;
            if (k.round) {
                float d = (float) Math.hypot(x - k.cx, y - k.cy);
                float lim = k.r * (k.id == C_DPAD ? 1.12f : 1.18f);
                if (d > lim) continue;
                score = d / k.r;
            } else {
                float pad = 6 * dp;
                if (x < k.rect.left - pad || x > k.rect.right + pad || y < k.rect.top - pad || y > k.rect.bottom + pad) continue;
                score = (float) Math.hypot(x - k.rect.centerX(), y - k.rect.centerY()) / Math.max(1f, k.rect.width());
            }
            if (score < bestScore) { bestScore = score; best = k.id; }
        }
        return best;
    }

    private void haptic() {
        if (s.haptics) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY,
                HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int act = e.getActionMasked();
        switch (act) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                int idx = e.getActionIndex();
                down(e.getPointerId(idx), e.getX(idx), e.getY(idx));
                break;
            }
            case MotionEvent.ACTION_MOVE: {
                for (int i = 0; i < e.getPointerCount(); i++) move(e.getPointerId(i), e.getX(i), e.getY(i));
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: {
                int idx = e.getActionIndex();
                up(e.getPointerId(idx), e.getX(idx), e.getY(idx), false);
                break;
            }
            case MotionEvent.ACTION_CANCEL: {
                for (int i = 0; i < e.getPointerCount(); i++) up(e.getPointerId(i), e.getX(i), e.getY(i), true);
                break;
            }
            default: break;
        }
        return true;
    }

    private void down(int pid, float x, float y) {
        int id = hit(x, y);
        if (id == C_NONE) {
            if (s.touchToPointer && layout.game.contains(x, y) && gameTouchPointer < 0) {
                gameTouchPointer = pid;
                owner.put(pid, C_GAME);
                if (listener != null) listener.gameTouch(0, x, y);
            }
            return;
        }
        owner.put(pid, id);
        Ctl k = byId.get(id);
        haptic();
        switch (id) {
            case C_DPAD:
                dpadPointer = pid;
                updateDpad(k, x, y);
                break;
            case C_SOFTL:
            case C_SOFTR:
                pressed.add(id);
                if (listener != null) listener.softKey(id == C_SOFTL, true);
                break;
            case C_MENU:
            case C_NUM:
                pressed.add(id);
                break;
            default:
                pressed.add(id);
                if (listener != null && k != null && k.key != 0) listener.keyDown(k.key);
        }
        invalidate();
    }

    private void move(int pid, float x, float y) {
        int id = owner.get(pid, C_NONE);
        if (id == C_DPAD) {
            updateDpad(byId.get(C_DPAD), x, y);
            invalidate();
        } else if (id == C_GAME) {
            if (listener != null) listener.gameTouch(2, x, y);
        }
    }

    private void up(int pid, float x, float y, boolean cancel) {
        int id = owner.get(pid, C_NONE);
        owner.delete(pid);
        if (id == C_NONE) return;
        Ctl k = byId.get(id);
        switch (id) {
            case C_GAME:
                gameTouchPointer = -1;
                if (listener != null) listener.gameTouch(1, x, y);
                break;
            case C_DPAD:
                dpadPointer = -1;
                releaseDpad();
                break;
            case C_SOFTL:
            case C_SOFTR:
                pressed.remove(id);
                if (listener != null) listener.softKey(id == C_SOFTL, false);
                break;
            case C_MENU:
                pressed.remove(id);
                if (!cancel && k != null && inside(k, x, y) && listener != null) listener.menu();
                break;
            case C_NUM:
                pressed.remove(id);
                if (!cancel && k != null && inside(k, x, y)) setNumpadOpen(!numpadOpen);
                break;
            default:
                pressed.remove(id);
                if (listener != null && k != null && k.key != 0) listener.keyUp(k.key);
        }
        invalidate();
    }

    private boolean inside(Ctl k, float x, float y) {
        if (k.round) return Math.hypot(x - k.cx, y - k.cy) <= k.r * 1.6f;
        return k.rect.contains(x, y);
    }

    private void updateDpad(Ctl k, float x, float y) {
        if (k == null) return;
        float dx = x - k.cx, dy = y - k.cy;
        float dist = (float) Math.hypot(dx, dy);
        int mask = 0;
        if (dist > k.r * 0.20f) {
            float ang = (float) Math.toDegrees(Math.atan2(-dy, dx)); // 0 = derecha, 90 = arriba
            if (ang < 0) ang += 360f;
            if (ang < 30 || ang >= 330) mask = 8;
            else if (ang < 60) mask = 8 | 1;
            else if (ang < 120) mask = 1;
            else if (ang < 150) mask = 1 | 4;
            else if (ang < 210) mask = 4;
            else if (ang < 240) mask = 4 | 2;
            else if (ang < 300) mask = 2;
            else mask = 2 | 8;
        }
        dpadSectorMask = mask;
        HashSet<Integer> want = new HashSet<Integer>();
        boolean diag = (mask == (8 | 1)) || (mask == (1 | 4)) || (mask == (4 | 2)) || (mask == (2 | 8));
        if (diag && s.diagMode == GameSettings.DIAG_NUMERIC) {
            if (mask == (1 | 4)) want.add(49);       // arriba-izquierda: 1
            else if (mask == (8 | 1)) want.add(51);  // arriba-derecha: 3
            else if (mask == (4 | 2)) want.add(55);  // abajo-izquierda: 7
            else want.add(57);                       // abajo-derecha: 9
        } else {
            if ((mask & 1) != 0) want.add(-1);
            if ((mask & 2) != 0) want.add(-2);
            if ((mask & 4) != 0) want.add(-3);
            if ((mask & 8) != 0) want.add(-4);
        }
        // soltar lo que ya no esta y pulsar lo nuevo
        for (Integer code : new ArrayList<Integer>(dpadKeys)) {
            if (!want.contains(code)) { dpadKeys.remove(code); if (listener != null) listener.keyUp(code); }
        }
        for (Integer code : want) {
            if (!dpadKeys.contains(code)) {
                dpadKeys.add(code);
                if (listener != null) listener.keyDown(code);
                haptic();
            }
        }
        pressed.remove(C_DPAD);
    }

    private void releaseDpad() {
        for (Integer code : new ArrayList<Integer>(dpadKeys)) { if (listener != null) listener.keyUp(code); }
        dpadKeys.clear();
        dpadSectorMask = 0;
    }

    /** Suelta todo lo que esta pulsado (por ejemplo al abrir el menu). */
    public void releaseEverything() {
        releaseDpad();
        for (Integer id : new ArrayList<Integer>(pressed)) {
            Ctl k = byId.get(id);
            if (id == C_SOFTL || id == C_SOFTR) { if (listener != null) listener.softKey(id == C_SOFTL, false); }
            else if (k != null && k.key != 0 && listener != null) listener.keyUp(k.key);
        }
        pressed.clear();
        owner.clear();
        gameTouchPointer = -1;
        invalidate();
    }
}
