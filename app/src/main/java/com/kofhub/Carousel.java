package com.kofhub;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.List;

/** Carrusel de caratulas: se desliza con el dedo; la del centro se ve mas grande. */
final class Carousel extends View {
    interface Listener {
        void selected(int index);
        void launch(int index);
        void details(int index);
    }

    private final List<Library.Game> items = new ArrayList<>();
    private final Covers covers;
    private final Listener listener;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF rect = new RectF();
    private final GestureDetector gestures;
    private float position;          // posicion animada, en caratulas
    private int target;
    private boolean dragging;

    Carousel(Context context, Covers covers, Listener listener) {
        super(context);
        this.covers = covers;
        this.listener = listener;
        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }

            @Override public boolean onScroll(MotionEvent a, MotionEvent b, float dx, float dy) {
                dragging = true;
                position = Math.max(-.4f, Math.min(items.size() - .6f, position + dx / step()));
                invalidate();
                return true;
            }

            @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                dragging = false;
                select(Math.round(position - vx / step() * .22f));
                return true;
            }

            @Override public boolean onSingleTapUp(MotionEvent e) {
                int hit = at(e.getX());
                if (hit < 0) return true;
                if (hit == target) listener.launch(hit);
                else select(hit);
                return true;
            }

            @Override public void onLongPress(MotionEvent e) {
                int hit = at(e.getX());
                if (hit < 0) return;
                select(hit);
                listener.details(hit);
            }
        });
        setFocusable(true);
    }

    void show(List<Library.Game> games, int index) {
        items.clear();
        items.addAll(games);
        target = Math.max(0, Math.min(items.size() - 1, index));
        position = target;
        listener.selected(items.isEmpty() ? -1 : target);
        invalidate();
    }

    int index() { return items.isEmpty() ? -1 : target; }

    void move(int delta) { select(target + delta); }

    private void select(int index) {
        if (items.isEmpty()) return;
        int next = Math.max(0, Math.min(items.size() - 1, index));
        if (next != target) {
            target = next;
            listener.selected(target);
        }
        invalidate();
    }

    private float centerHeight() { return getHeight() * .74f; }

    private float step() {
        return Math.max(1, centerHeight() * Covers.W / Covers.H * .82f);
    }

    private float xOf(float offset) {
        // La del centro deja mas espacio a sus lados
        float extra = Math.max(-1, Math.min(1, offset)) * step() * .28f;
        return getWidth() / 2f + offset * step() + extra;
    }

    private int at(float x) {
        float half = step() / 2;
        for (int i = 0; i < items.size(); i++)
            if (Math.abs(x - xOf(i - position)) <= half) return i;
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
        int span = (int) (getWidth() / step()) / 2 + 2;
        int middle = Math.round(position);
        // De fuera hacia dentro, para que la central quede encima
        for (int d = span; d >= 0; d--) {
            draw(canvas, middle - d);
            if (d != 0) draw(canvas, middle + d);
        }
    }

    private void draw(Canvas canvas, int i) {
        if (i < 0 || i >= items.size()) return;
        float offset = i - position;
        float near = Math.max(0, 1 - Math.abs(offset));
        float h = centerHeight() * (.72f + .28f * near);
        float w = h * Covers.W / Covers.H;
        float x = xOf(offset);
        float top = centerHeight() - h + getHeight() * .04f - (1 - near) * centerHeight() * .06f;
        rect.set(x - w / 2, top, x + w / 2, top + h * (Covers.H + Covers.MIRROR) / Covers.H);
        canvas.drawBitmap(covers.get(items.get(i)), null, rect, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Retro.dp(getContext(), near > .5f ? 3 : 1));
        paint.setColor(near > .5f ? Retro.YELLOW : 0x80FFFFFF);
        RectF art = covers.bounds(items.get(i).id);
        float k = w / Covers.W;
        canvas.drawRect(x - w / 2 + art.left * k, top + art.top * k,
                x - w / 2 + art.right * k, top + art.bottom * k, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFFFFF);
    }
}
