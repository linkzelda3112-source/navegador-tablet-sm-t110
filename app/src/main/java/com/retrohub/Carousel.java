package com.retrohub;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Carrusel de caratulas: se desliza con el dedo; la del centro es mas grande, con marco amarillo y reflejo. */
final class Carousel extends View {
    interface Listener {
        void selected(int index);
        void launch(int index);
        void details(int index);
    }

    private static final int STRIPS = 9;

    private final List<Game> items = new ArrayList<Game>();
    private final Covers covers;
    private final Listener listener;
    private final android.graphics.Rect src = new android.graphics.Rect();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint fill = new Paint();
    private final RectF card = new RectF(), art = new RectF();
    private final GestureDetector gestures;
    private float position;
    private int target;
    private boolean dragging;

    Carousel(Context context, Covers covers, Listener listener) {
        super(context);
        this.covers = covers;
        this.listener = listener;
        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                dragging = true;
                position = Math.max(-.4f, Math.min(items.size() - .6f, position + dx / step()));
                invalidate();
                return true;
            }

            @Override
            public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                dragging = false;
                select(Math.round(position - vx / step() * .22f));
                return true;
            }

            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                int hit = at(e.getX());
                if (hit < 0) return true;
                if (hit == target) Carousel.this.listener.launch(hit);
                else select(hit);
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                int hit = at(e.getX());
                if (hit < 0) return;
                select(hit);
                Carousel.this.listener.details(hit);
            }
        });
        setFocusable(true);
    }

    void show(List<Game> games, int index) {
        items.clear();
        items.addAll(games);
        target = Math.max(0, Math.min(items.size() - 1, index));
        position = target;
        listener.selected(items.isEmpty() ? -1 : target);
        invalidate();
    }

    int index() {
        return items.isEmpty() ? -1 : target;
    }

    void move(int delta) {
        select(target + delta);
    }

    private void select(int index) {
        if (items.isEmpty()) return;
        int next = Math.max(0, Math.min(items.size() - 1, index));
        if (next != target) {
            target = next;
            listener.selected(target);
        }
        invalidate();
    }

    private float centerHeight() {
        return getHeight() * .66f;
    }

    private float step() {
        return Math.max(1, centerHeight() * Covers.W / Covers.H * .84f);
    }

    private float[] cum = new float[0];   // posicion de cada tarjeta (cada una mide segun su imagen)

    private float cardW(int i, float scale) {
        return centerHeight() * scale * covers.aspect(items.get(i));
    }

    private void layout() {
        int n = items.size();
        if (cum.length != n) cum = new float[n];
        for (int i = 1; i < n; i++)
            cum[i] = cum[i - 1] + (cardW(i - 1, 1f) + cardW(i, 1f)) / 2f * .84f;
    }

    private float xAt(int i) {
        int n = items.size();
        float p = Math.max(0, Math.min(n - 1, position));
        int f = (int) p;
        float dp = cum[f] + (f + 1 < n ? (cum[f + 1] - cum[f]) * (p - f) : 0);
        dp += (position - p) * step();
        float extra = Math.max(-1, Math.min(1, i - position)) * step() * .30f;
        return getWidth() / 2f + cum[i] - dp + extra;
    }

    private int at(float x) {
        layout();
        for (int i = 0; i < items.size(); i++)
            if (Math.abs(x - xAt(i)) <= cardW(i, .87f) / 2) return i;
        return -1;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        gestures.onTouchEvent(e);
        int a = e.getActionMasked();
        if ((a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) && dragging) {
            dragging = false;
            select(Math.round(position));
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!dragging && position != target) {
            position += (target - position) * .22f;
            if (Math.abs(target - position) < .005f) position = target;
            else postInvalidateOnAnimation();
        }
        if (items.isEmpty()) return;
        layout();
        int middle = Math.max(0, Math.min(items.size() - 1, Math.round(position)));
        int lo = middle, hi = middle;
        while (lo > 0 && xAt(lo - 1) + cardW(lo - 1, 1f) / 2 > 0) lo--;
        while (hi < items.size() - 1 && xAt(hi + 1) - cardW(hi + 1, 1f) / 2 < getWidth()) hi++;
        int span = Math.max(middle - lo, hi - middle);
        // de fuera hacia dentro, para que la del centro quede encima
        for (int d = span; d >= 0; d--) {
            drawCard(canvas, middle - d);
            if (d != 0) drawCard(canvas, middle + d);
        }
    }

    private void drawCard(Canvas canvas, int i) {
        if (i < 0 || i >= items.size()) return;
        float offset = i - position;
        float near = Math.max(0, 1 - Math.abs(offset));
        float h = centerHeight() * (.74f + .26f * near);
        float w = h * covers.aspect(items.get(i));
        float x = xAt(i);
        float bottom = getHeight() * .06f + centerHeight() - (1 - near) * Ui.dp(getContext(), 8);
        float top = bottom - h;
        card.set(x - w / 2, top, x + w / 2, bottom);
        Bitmap bmp = covers.get(items.get(i));

        // la imagen llena toda la tarjeta (se recorta lo que sobra de los bordes, sin franjas negras)
        fill.setColor(0xFF0B0A22);
        canvas.drawRect(card, fill);
        float br = (float) bmp.getWidth() / bmp.getHeight(), cr = w / h;
        int bw = bmp.getWidth(), bh = bmp.getHeight();
        if (br > cr) {
            int sw = Math.round(bh * cr);
            src.set((bw - sw) / 2, 0, (bw + sw) / 2, bh);
        } else {
            int sh = Math.round(bw / cr);
            src.set(0, (bh - sh) / 2, bw, (bh + sh) / 2);
        }
        art.set(card);
        paint.setAlpha(255);
        canvas.drawBitmap(bmp, src, art, paint);

        // reflejo
        float stripH = h * .22f / STRIPS;
        for (int k = 0; k < STRIPS; k++) {
            int alpha = Math.round((1f - (k + .5f) / STRIPS) * 120 * (.35f + .65f * near));
            if (alpha < 4) continue;
            canvas.save();
            canvas.clipRect(card.left, bottom + k * stripH, card.right, bottom + (k + 1) * stripH);
            canvas.scale(1, -1, x, bottom);
            paint.setAlpha(alpha);
            canvas.drawBitmap(bmp, src, art, paint);
            canvas.restore();
        }
        paint.setAlpha(255);

        // marco
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Ui.dp(getContext(), near > .5f ? 3 : 1));
        paint.setColor(near > .5f ? Ui.YELLOW : 0x80FFFFFF);
        canvas.drawRect(card, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
    }
}
