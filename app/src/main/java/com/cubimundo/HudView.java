package com.cubimundo;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

/** Controles táctiles y marcadores encima del juego. */
final class HudView extends View {
    interface Actions {
        void exit();
        void again();
    }

    private final Game game;
    private final Input input;
    private final Actions actions;
    private final Paint p = Ui.paint();
    private final float dp;

    private int stickId = -1, jumpId = -1, lookId = -1;
    private float baseX, baseY, knobX, knobY, lookX, lookY;

    private final RectF exit = new RectF(), jump = new RectF(), put = new RectF(), del = new RectF(),
            color = new RectF(), againBtn = new RectF(), menuBtn = new RectF(), bar = new RectF();

    HudView(Context c, Game game, Input input, Actions actions) {
        super(c);
        this.game = game;
        this.input = input;
        this.actions = actions;
        dp = getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        float u = h / 10f;
        exit.set(u * 0.3f, u * 0.3f, u * 2.3f, u * 1.3f);
        jump.set(w - u * 2.9f, h - u * 2.9f, w - u * 0.5f, h - u * 0.5f);
        put.set(w - u * 5.3f, h - u * 2.2f, w - u * 3.3f, h - u * 0.6f);
        del.set(w - u * 2.5f, h - u * 4.9f, w - u * 0.5f, h - u * 3.3f);
        color.set(w - u * 5.3f, h - u * 4.2f, w - u * 3.3f, h - u * 2.6f);
        againBtn.set(w / 2f - u * 4, h * 0.62f, w / 2f - u * 0.3f, h * 0.62f + u * 1.4f);
        menuBtn.set(w / 2f + u * 0.3f, h * 0.62f, w / 2f + u * 4, h * 0.62f + u * 1.4f);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int act = e.getActionMasked();
        int i = e.getActionIndex();
        if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_POINTER_DOWN) {
            down(e.getPointerId(i), e.getX(i), e.getY(i));
        } else if (act == MotionEvent.ACTION_MOVE) {
            for (int k = 0; k < e.getPointerCount(); k++) move(e.getPointerId(k), e.getX(k), e.getY(k));
        } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
            release();
        } else if (act == MotionEvent.ACTION_POINTER_UP) {
            up(e.getPointerId(i));
        }
        invalidate();
        return true;
    }

    private void down(int id, float x, float y) {
        if (exit.contains(x, y)) {
            actions.exit();
            return;
        }
        if (game.over) {
            if (againBtn.contains(x, y)) actions.again();
            else if (menuBtn.contains(x, y)) actions.exit();
            return;
        }
        boolean build = game.world.type == World.BUILD;
        if (jump.contains(x, y)) {
            jumpId = id;
            input.jumpHeld = input.jumpTap = true;
        } else if (build && put.contains(x, y)) {
            input.place++;
        } else if (build && del.contains(x, y)) {
            input.remove++;
        } else if (build && color.contains(x, y)) {
            input.color = (input.color + 1) % World.PALETTE.length;
        } else if (x < getWidth() * 0.4f && stickId < 0) {
            stickId = id;
            baseX = knobX = x;
            baseY = knobY = y;
        } else if (lookId < 0) {
            lookId = id;
            lookX = x;
            lookY = y;
        }
    }

    private void move(int id, float x, float y) {
        if (id == stickId) {
            float max = getHeight() * 0.14f;
            float dx = x - baseX, dy = y - baseY;
            float l = (float) Math.sqrt(dx * dx + dy * dy);
            if (l > max) {
                dx *= max / l;
                dy *= max / l;
            }
            knobX = baseX + dx;
            knobY = baseY + dy;
            boolean dead = l < max * 0.18f;
            input.stickX = dead ? 0 : dx / max;
            input.stickY = dead ? 0 : -dy / max;
        } else if (id == lookId) {
            input.camYaw -= (x - lookX) * 0.0065f / dp * 1.3f;
            float pitch = input.camPitch + (y - lookY) * 0.004f / dp * 1.3f;
            input.camPitch = Math.max(0.05f, Math.min(1.25f, pitch));
            lookX = x;
            lookY = y;
        }
    }

    private void up(int id) {
        if (id == stickId) {
            stickId = -1;
            input.stickX = input.stickY = 0;
        } else if (id == jumpId) {
            jumpId = -1;
            input.jumpHeld = false;
        } else if (id == lookId) {
            lookId = -1;
        }
    }

    void release() {
        up(stickId);
        up(jumpId);
        up(lookId);
        input.stickX = input.stickY = 0;
        input.jumpHeld = false;
    }

    private void button(Canvas c, RectF r, String label, int argb, float size) {
        Ui.panel(c, p, r, argb);
        Ui.text(c, p, label, r.centerX(), r.centerY() + size * 0.35f, size, 0xFFFFFFFF, Paint.Align.CENTER);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        float u = h / 10f;
        button(c, exit, "SALIR", 0x99000000, u * 0.45f);

        String info;
        if (game.world.type == World.OBBY) {
            info = "Tiempo " + (int) game.time + " s    Caídas " + game.deaths + "    Monedas " + game.me.score;
        } else if (game.world.type == World.COINS) {
            info = "Quedan " + Math.max(0, (int) (Game.COIN_TIME - game.time)) + " s    Tú " + game.me.score;
            for (Game.Body b : game.bots) info += "    " + b.name + " " + b.score;
        } else {
            info = "Construye lo que quieras — se guarda al salir";
        }
        p.setTextSize(u * 0.42f);
        float half = p.measureText(info) / 2 + u * 0.3f;
        bar.set(w / 2f - half, u * 0.3f, w / 2f + half, u * 1.15f);
        Ui.panel(c, p, bar, 0x77000000);
        Ui.text(c, p, info, w / 2f, u * 0.88f, u * 0.42f, 0xFFFFFFFF, Paint.Align.CENTER);

        if (game.over) {
            end(c, w, h, u);
            return;
        }
        if (stickId >= 0) {
            p.setColor(0x44FFFFFF);
            c.drawCircle(baseX, baseY, h * 0.14f, p);
            p.setColor(0xBBFFFFFF);
            c.drawCircle(knobX, knobY, h * 0.065f, p);
        } else {
            p.setColor(0x33FFFFFF);
            c.drawCircle(u * 2.2f, h - u * 2.2f, h * 0.14f, p);
            Ui.text(c, p, "MOVER", u * 2.2f, h - u * 2.05f, u * 0.4f, 0xCCFFFFFF, Paint.Align.CENTER);
        }
        p.setColor(jumpId >= 0 ? 0xCCFFFFFF : 0x77000000);
        c.drawCircle(jump.centerX(), jump.centerY(), jump.width() / 2, p);
        Ui.text(c, p, "SALTAR", jump.centerX(), jump.centerY() + u * 0.16f, u * 0.45f, 0xFFFFFFFF,
                Paint.Align.CENTER);
        if (game.world.type == World.BUILD) {
            button(c, put, "PONER", 0xCC27AE60, u * 0.42f);
            button(c, del, "QUITAR", 0xCCC0392B, u * 0.42f);
            button(c, color, "COLOR", 0xFF000000 | World.PALETTE[input.color], u * 0.42f);
        }
    }

    private void end(Canvas c, int w, int h, float u) {
        c.drawColor(0x88000000);
        String title = game.won ? "¡GANASTE!" : "Ganaron los bots";
        Ui.text(c, p, title, w / 2f, h * 0.36f, u * 1.3f, 0xFFFFD21F, Paint.Align.CENTER);
        String sub = game.world.type == World.OBBY
                ? "Tiempo: " + (int) game.time + " s   Caídas: " + game.deaths
                : "Juntaste " + game.me.score + " monedas";
        Ui.text(c, p, sub, w / 2f, h * 0.47f, u * 0.55f, 0xFFFFFFFF, Paint.Align.CENTER);
        Ui.text(c, p, "+" + game.earned + " monedas para la tienda", w / 2f, h * 0.55f, u * 0.5f,
                0xFF9CF29C, Paint.Align.CENTER);
        button(c, againBtn, "OTRA VEZ", 0xFF27AE60, u * 0.5f);
        button(c, menuBtn, "MENÚ", 0xFF2980B9, u * 0.5f);
    }
}
