package com.safarifoto;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;

/** Marco de camara, contadores y botones encima de la escena 3D; tambien recibe los toques. */
final class HudView extends View {
    private final Game game;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path star = new Path();
    private final RectF rect = new RectF();
    private final float dp;
    private int lookId = -1;
    private float lx, ly;

    HudView(Context c, Game game) {
        super(c);
        this.game = game;
        dp = c.getResources().getDisplayMetrics().density;
        p.setTypeface(Typeface.DEFAULT_BOLD);
    }

    private float shutterX() { return getWidth() - 86 * dp; }
    private float shutterY() { return getHeight() - 86 * dp; }
    private float zoomX() { return getWidth() - 200 * dp; }
    private float zoomY() { return getHeight() - 62 * dp; }

    private static boolean hit(float x, float y, float cx, float cy, float r) {
        return Math.hypot(x - cx, y - cy) <= r;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked(), idx = e.getActionIndex();
        switch (a) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                float x = e.getX(idx), y = e.getY(idx);
                if (hit(x, y, shutterX(), shutterY(), 62 * dp)) {
                    game.snap = true;
                } else if (hit(x, y, zoomX(), zoomY(), 44 * dp)) {
                    game.zoom = !game.zoom;
                } else if (lookId < 0) {
                    lookId = e.getPointerId(idx);
                    lx = x;
                    ly = y;
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                for (int i = 0; i < e.getPointerCount(); i++) {
                    if (e.getPointerId(i) != lookId) continue;
                    float x = e.getX(i), y = e.getY(i);
                    float k = .12f * (game.fov / 60f);
                    game.yawOff = Math.max(-80, Math.min(80, game.yawOff - (x - lx) * k));
                    game.pitchOff = Math.max(-28, Math.min(28, game.pitchOff + (y - ly) * k));
                    lx = x;
                    ly = y;
                }
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP:
                if (e.getPointerId(idx) == lookId) lookId = -1;
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                lookId = -1;
                return true;
            default:
                return true;
        }
    }

    private void text(Canvas c, String s, float x, float y, float size, int color, Paint.Align al) {
        p.setStyle(Paint.Style.FILL);
        p.setTextSize(size);
        p.setTextAlign(al);
        p.setColor(0xAA000000);
        c.drawText(s, x + 1.5f * dp, y + 1.5f * dp, p);
        p.setColor(color);
        c.drawText(s, x, y, p);
    }

    private void drawStar(Canvas c, float cx, float cy, float r, boolean on) {
        star.reset();
        for (int i = 0; i < 10; i++) {
            double ang = -Math.PI / 2 + i * Math.PI / 5;
            float rr = i % 2 == 0 ? r : r * .45f;
            float x = cx + rr * (float) Math.cos(ang), y = cy + rr * (float) Math.sin(ang);
            if (i == 0) star.moveTo(x, y); else star.lineTo(x, y);
        }
        star.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(on ? 0xFFFFD83A : 0x66FFFFFF);
        c.drawPath(star, p);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        long now = System.nanoTime();

        // marco del visor
        float fx = w * .18f, fy = h * .16f, fw = w * .64f, fh = h * .68f, L = 34 * dp;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3 * dp);
        p.setColor(0xDDFFFFFF);
        float[][] corners = {{fx, fy, 1, 1}, {fx + fw, fy, -1, 1}, {fx, fy + fh, 1, -1}, {fx + fw, fy + fh, -1, -1}};
        for (float[] k : corners) {
            c.drawLine(k[0], k[1], k[0] + k[2] * L, k[1], p);
            c.drawLine(k[0], k[1], k[0], k[1] + k[3] * L, p);
        }
        p.setStrokeWidth(2 * dp);
        c.drawLine(w / 2f - 12 * dp, h / 2f, w / 2f + 12 * dp, h / 2f, p);
        c.drawLine(w / 2f, h / 2f - 12 * dp, w / 2f, h / 2f + 12 * dp, p);

        // contadores
        text(c, "FOTOS " + Math.max(0, game.film) + "/" + Game.FILM, 16 * dp, 30 * dp, 20 * dp, 0xFFFFFFFF, Paint.Align.LEFT);
        text(c, "PUNTOS " + game.total, w - 16 * dp, 30 * dp, 20 * dp, 0xFFFFE680, Paint.Align.RIGHT);
        float bw = w * .30f, bx = (w - bw) / 2f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x66000000);
        rect.set(bx, 14 * dp, bx + bw, 24 * dp);
        c.drawRoundRect(rect, 5 * dp, 5 * dp, p);
        p.setColor(0xFF7CE06A);
        rect.set(bx, 14 * dp, bx + bw * game.progress, 24 * dp);
        c.drawRoundRect(rect, 5 * dp, 5 * dp, p);
        if (game.zoom) text(c, "ZOOM", w / 2f, h - 18 * dp, 16 * dp, 0xFFFFFFFF, Paint.Align.CENTER);

        // resultado de la ultima foto
        float since = (now - game.lastTime) / 1e9f;
        if (game.lastTime != 0 && since < 3f) {
            int alpha = since < 2.2f ? 255 : (int) (255 * (3f - since) / .8f);
            String t = game.lastPoints > 0 ? "+" + game.lastPoints : "Sin criaturas";
            text(c, t, w / 2f, h * .30f, 40 * dp, (alpha << 24) | 0xFFFFFF, Paint.Align.CENTER);
            for (int i = 0; i < 5; i++) drawStar(c, w / 2f + (i - 2) * 30 * dp, h * .30f + 28 * dp, 12 * dp, i < game.lastStars);
            if (game.lastNames.length() > 0)
                text(c, game.lastNames, w / 2f, h * .30f + 62 * dp, 16 * dp, (alpha << 24) | 0xFFFFFF, Paint.Align.CENTER);
        }

        // botones
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x88000000);
        c.drawCircle(shutterX(), shutterY(), 52 * dp, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(4 * dp);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(shutterX(), shutterY(), 52 * dp, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(game.film > 0 ? 0xFFE53935 : 0xFF777777);
        c.drawCircle(shutterX(), shutterY(), 38 * dp, p);
        p.setColor(0x88000000);
        c.drawCircle(zoomX(), zoomY(), 34 * dp, p);
        p.setStyle(Paint.Style.STROKE);
        p.setColor(game.zoom ? 0xFFFFD83A : 0xFFFFFFFF);
        c.drawCircle(zoomX(), zoomY(), 34 * dp, p);
        text(c, "ZOOM", zoomX(), zoomY() + 6 * dp, 15 * dp, game.zoom ? 0xFFFFD83A : 0xFFFFFFFF, Paint.Align.CENTER);

        // destello al sacar la foto
        float fl = (now - game.flashTime) / 1e9f;
        if (game.flashTime != 0 && fl < .25f) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(((int) (200 * (1 - fl / .25f)) << 24) | 0xFFFFFF);
            c.drawRect(0, 0, w, h, p);
        }
        postInvalidateOnAnimation();
    }
}
