package com.j2meplay.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import com.j2meplay.rt.GameSettings;
import javax.microedition.lcdui.Display;

/** Dibuja el cuadro del juego escalado en un SurfaceView con su propio hilo. */
public class GameView extends SurfaceView implements SurfaceHolder.Callback {
    private final ScreenLayout layout;
    private final GameSettings settings;
    private final Paint bmpPaint = new Paint();
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect src = new Rect();
    private final RectF dst = new RectF();
    private final Object wake = new Object();
    private volatile boolean dirty = true;
    private volatile boolean running;
    private volatile boolean paused;
    private volatile boolean surfaceReady;
    private Thread thread;
    private int frames;
    private long fpsStart;
    private int fps;
    private final long created = System.currentTimeMillis();

    private void requestFrameLater() {
        postDelayed(new Runnable() { public void run() { requestFrame(); } }, 700);
    }

    public GameView(Context ctx, ScreenLayout layout, GameSettings settings) {
        super(ctx);
        this.layout = layout;
        this.settings = settings;
        getHolder().addCallback(this);
        textPaint.setColor(Color.YELLOW);
        textPaint.setTextSize(36f);
        textPaint.setShadowLayer(3f, 1f, 1f, Color.BLACK);
    }

    public void requestFrame() {
        dirty = true;
        synchronized (wake) { wake.notifyAll(); }
    }

    public void setPaused(boolean p) {
        paused = p;
        if (!p) requestFrame();
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        surfaceReady = true;
        running = true;
        thread = new Thread(new Runnable() { public void run() { loop(); } }, "GameView-render");
        thread.start();
    }

    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) { requestFrame(); }

    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        surfaceReady = false;
        running = false;
        requestFrame();
        try { if (thread != null) thread.join(500); } catch (InterruptedException ignored) {}
        thread = null;
    }

    private void loop() {
        long minFrameNs = 1000000000L / Math.max(10, Math.min(120, settings.fpsCap <= 0 ? 60 : settings.fpsCap));
        long last = 0;
        while (running) {
            synchronized (wake) {
                if (!dirty) {
                    try { wake.wait(250); } catch (InterruptedException e) { return; }
                }
            }
            if (!running) return;
            if (paused) { dirty = false; continue; }
            long now = System.nanoTime();
            long wait = minFrameNs - (now - last);
            if (dirty && wait > 0) {
                try { Thread.sleep(wait / 1000000L, (int) (wait % 1000000L)); } catch (InterruptedException e) { return; }
            }
            dirty = false;
            last = System.nanoTime();
            drawFrame();
        }
    }

    private void drawFrame() {
        SurfaceHolder h = getHolder();
        Canvas c = null;
        try {
            c = h.lockCanvas();
            if (c == null) return;
            c.drawColor(Color.BLACK);
            Bitmap bmp = Display.getScreenBitmap();
            if (bmp == null || Display.framesDone == 0) {
                long el = System.currentTimeMillis() - created;
                String l1 = bmp == null ? "Iniciando el juego..." : "Cargando el juego...";
                textPaint.setTextAlign(Paint.Align.CENTER);
                c.drawText(l1, c.getWidth() / 2f, c.getHeight() * 0.25f, textPaint);
                if (el > 6000) {
                    textPaint.setTextSize(30f);
                    c.drawText("Si sigue en negro: boton Atras > Ver registro", c.getWidth() / 2f, c.getHeight() * 0.25f + 56, textPaint);
                    c.drawText("pantalla=" + Display.currentName().replaceAll(".*\\.", "") + " paint=" + Display.paintCalls,
                            c.getWidth() / 2f, c.getHeight() * 0.25f + 100, textPaint);
                    textPaint.setTextSize(36f);
                }
                textPaint.setTextAlign(Paint.Align.LEFT);
                requestFrameLater();
                return;
            }
            bmpPaint.setFilterBitmap(settings.smooth && layout.scale != Math.floor(layout.scale));
            dst.set(layout.game);
            src.set(0, 0, bmp.getWidth(), bmp.getHeight());
            synchronized (Display.frameLock) {
                c.drawBitmap(bmp, src, dst, bmpPaint);
            }
            if (settings.showFps) {
                frames++;
                long t = System.currentTimeMillis();
                if (t - fpsStart >= 1000) { fps = frames; frames = 0; fpsStart = t; }
                c.drawText(fps + " FPS", dst.left + 12, dst.top + 44, textPaint);
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) {
                try { h.unlockCanvasAndPost(c); } catch (Throwable ignored) {}
            }
        }
    }
}
