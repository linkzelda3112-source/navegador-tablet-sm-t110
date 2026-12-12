package com.libropdf;

import android.animation.Animator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LightingColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.LruCache;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.AccelerateDecelerateInterpolator;

import java.util.Random;

/**
 * El libro: dos páginas abiertas (tablet horizontal) o una sola (vertical), con tapas de cuero,
 * canto de hojas, sombra del lomo y la hoja que se curva de verdad al pasarla con el dedo.
 *
 * La hoja se dibuja con drawBitmapMesh: la textura de la página se deforma sobre un cilindro que
 * recorre la hoja, y por el reverso se ve la página siguiente, como en un libro de papel.
 */
public class BookView extends View {

    public interface Listener {
        /** Cambió lo que se ve: first/last son índices de página (base 0), total = páginas del PDF. */
        void onPage(int first, int last, int total);

        /** Tocaron el centro: mostrar u ocultar los menús. */
        void onCenterTap();

        /** Empieza a pasarse una hoja (para el sonido). */
        void onFlip();
    }

    private static final int MW = 44;
    private static final int MH = 10;
    private static final int END_PAPER = -2;

    private static class Turn {
        boolean forward;
        int front, back, staticLeft, staticRight;
        float p;
        float tilt;
    }

    private BookDoc doc;
    private int count;
    private Listener listener;

    private int theme = 0;
    private boolean forceSingle = false;
    private boolean two = true;

    // geometría
    private float spineX, leafL, pageT, leafHf, bookL, bookR, bookT, bookB, edgeMax;
    private int leafW, leafH;
    private boolean laidOut;

    // posición: en dos páginas es el índice de "pliego" (k); en una página es la página
    private int pos;

    private Turn turn;
    private ValueAnimator anim;

    // páginas ya dibujadas
    private final LruCache<Integer, Bitmap> leaves = new LruCache<Integer, Bitmap>(12);
    private Bitmap blankLeft, blankRight, endPaper;
    private Bitmap bg;

    // trabajo en segundo plano
    private final Object wlock = new Object();
    private int[] wanted = new int[0];
    private int gen = 0;
    private Thread worker;
    private volatile boolean running;

    // dibujo
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint meshPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint shadePaint = new Paint();
    private final float[] verts = new float[(MW + 1) * (MH + 1) * 2];
    private final int[] cols = new int[(MW + 1) * (MH + 1)];
    private final RectF rf = new RectF();

    // toques
    private final int slop;
    private float downX, downY, curX, curY;
    private boolean dragging, moved;
    private long downTime;
    private VelocityTracker vt;

    public BookView(Context c) {
        super(c);
        setLayerType(LAYER_TYPE_SOFTWARE, null);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setKeepScreenOn(true);
    }

    // ------------------------------------------------------------------ API

    public void setListener(Listener l) {
        listener = l;
    }

    public void setDoc(BookDoc d, int startPage) {
        doc = d;
        count = d.pageCount();
        startPage = Math.max(0, Math.min(count - 1, startPage));
        pos = two ? (startPage + 1) / 2 : startPage;
        pendingStart = startPage;
        clearCache();
        if (laidOut) {
            computeGeometry();
            pos = two ? (startPage + 1) / 2 : startPage;
            pageChanged();
        }
        startWorker();
        invalidate();
    }

    private int pendingStart = 0;

    public void setTheme(int t) {
        theme = t;
        clearCache();
        requestAround();
        invalidate();
    }

    public void setForceSingle(boolean v) {
        if (forceSingle == v) return;
        int cur = firstPage();
        forceSingle = v;
        if (laidOut) {
            computeGeometry();
            pos = two ? (cur + 1) / 2 : cur;
            clearCache();
            pageChanged();
            invalidate();
        }
    }

    public boolean isTwoPages() {
        return two;
    }

    public int totalPages() {
        return count;
    }

    /** Primera página visible (base 0). */
    public int firstPage() {
        if (count == 0) return 0;
        if (two) return pos == 0 ? 0 : Math.min(count - 1, 2 * pos - 1);
        return pos;
    }

    private int lastPage() {
        if (count == 0) return 0;
        if (two) {
            int r = 2 * pos;
            return r < count ? r : Math.min(count - 1, 2 * pos - 1);
        }
        return pos;
    }

    public void goToPage(int page) {
        if (count == 0) return;
        cancelAnim();
        turn = null;
        page = Math.max(0, Math.min(count - 1, page));
        pos = two ? (page + 1) / 2 : page;
        pageChanged();
        invalidate();
    }

    public void next() {
        if (turn == null && canForward()) autoTurn(true);
    }

    public void prev() {
        if (turn == null && canBackward()) autoTurn(false);
    }

    public void release() {
        running = false;
        synchronized (wlock) {
            wlock.notifyAll();
        }
        cancelAnim();
    }

    // ------------------------------------------------------------ geometría

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (w <= 0 || h <= 0) return;
        int cur = count > 0 ? (laidOut ? firstPage() : pendingStart) : 0;
        laidOut = true;
        cancelAnim();
        turn = null;
        computeGeometry();
        if (count > 0) pos = two ? (cur + 1) / 2 : cur;
        clearCache();
        pageChanged();
    }

    private float dp(float v) {
        return Ui.dp(getContext(), v);
    }

    private void computeGeometry() {
        int w = getWidth(), h = getHeight();
        two = !forceSingle && w >= h * 1.15f;
        float pad = dp(10);
        bookL = pad;
        bookR = w - pad;
        bookT = pad;
        bookB = h - pad;
        float cov = dp(7);
        edgeMax = dp(14);
        pageT = bookT + cov;
        leafHf = (bookB - cov) - pageT;
        leafH = Math.round(leafHf);
        if (two) {
            spineX = w / 2f;
            leafL = spineX - bookL - edgeMax;
        } else {
            spineX = bookL + dp(10);
            leafL = (bookR - edgeMax) - spineX;
        }
        leafW = Math.round(leafL);
        buildBackground();
    }

    private void buildBackground() {
        int w = getWidth(), h = getHeight();
        if (bg != null) bg.recycle();
        bg = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bg);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        // escritorio de madera
        p.setShader(new LinearGradient(0, 0, 0, h, 0xFF4E301B, 0xFF2B190D, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);
        Random rnd = new Random(7);
        for (int i = 0; i < 110; i++) {
            float y = rnd.nextFloat() * h;
            float x = rnd.nextFloat() * w;
            float len = w * (0.2f + rnd.nextFloat() * 0.7f);
            p.setColor(((8 + rnd.nextInt(22)) << 24) | (rnd.nextBoolean() ? 0xFFFFFF : 0x000000));
            p.setStrokeWidth(1f + rnd.nextFloat() * 2f);
            c.drawLine(x, y, x + len, y + rnd.nextFloat() * 3f - 1.5f, p);
        }
        p.setShader(new RadialGradient(w / 2f, h / 2f, (float) Math.hypot(w, h) * 0.62f,
                0x00000000, 0xB0000000, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        // sombra del libro
        Paint sh = new Paint(Paint.ANTI_ALIAS_FLAG);
        sh.setColor(0xBB000000);
        sh.setMaskFilter(new BlurMaskFilter(dp(12), BlurMaskFilter.Blur.NORMAL));
        c.drawRoundRect(new RectF(bookL + dp(2), bookT + dp(7), bookR + dp(2), bookB + dp(9)), dp(8), dp(8), sh);

        // tapas de cuero
        p.setShader(new LinearGradient(0, bookT, 0, bookB, 0xFF74321D, 0xFF3F1A0E, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(bookL, bookT, bookR, bookB), dp(8), dp(8), p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1));
        p.setColor(0x66E8C77A);
        c.drawRoundRect(new RectF(bookL + dp(2), bookT + dp(2), bookR - dp(2), bookB - dp(2)), dp(6), dp(6), p);
        p.setColor(0xAA000000);
        c.drawRoundRect(new RectF(bookL, bookT, bookR, bookB), dp(8), dp(8), p);
        p.setStyle(Paint.Style.FILL);
    }

    // ------------------------------------------------------- páginas (caché)

    private void clearCache() {
        synchronized (wlock) {
            gen++;
        }
        leaves.evictAll();
        blankLeft = null;
        blankRight = null;
        endPaper = null;
        requestAround();
    }

    private int paperColor() {
        return theme == 1 ? 0xFFFFFFFF : theme == 2 ? 0xFF262219 : 0xFFF3E7C9;
    }

    private ColorFilter pdfFilter() {
        if (theme == 0) return new LightingColorFilter(0xFFF3E7C9, 0);
        if (theme == 2) {
            return new ColorMatrixColorFilter(new ColorMatrix(new float[]{
                    -0.69f, 0, 0, 0, 214,
                    0, -0.69f, 0, 0, 210,
                    0, 0, -0.72f, 0, 209,
                    0, 0, 0, 1, 0}));
        }
        return null;
    }

    /** Hoja completa: papel + página del PDF + número + sombra del lomo. */
    private Bitmap composeLeaf(int page, Bitmap content, boolean leftType, boolean endpaper) {
        Bitmap b = Bitmap.createBitmap(Math.max(1, leafW), Math.max(1, leafH), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        int paper = endpaper ? 0xFF6B2F2A : paperColor();
        c.drawColor(paper);
        if (!endpaper) {
            // un poco de veta en el papel
            p.setShader(new LinearGradient(0, 0, 0, leafH, 0x10FFFFFF, 0x12000000, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, leafW, leafH, p);
            p.setShader(null);
        }
        if (content != null) {
            float x = (leafW - content.getWidth()) / 2f;
            float y = dp(10) + (leafH - dp(10) - dp(26) - content.getHeight()) / 2f;
            p.setColorFilter(pdfFilter());
            c.drawBitmap(content, x, y, p);
            p.setColorFilter(null);
        }
        if (page >= 0 && page < count) {
            p.setTypeface(Ui.SERIF_ITALIC);
            p.setTextSize(dp(12));
            p.setColor(theme == 2 ? 0xFF8E8060 : theme == 1 ? 0xFF888888 : 0xFF8A7650);
            String s = String.valueOf(page + 1);
            c.drawText(s, (leafW - p.measureText(s)) / 2f, leafH - dp(9), p);
        }
        // sombra del lomo
        float gw = leafW * 0.16f;
        if (leftType) {
            p.setShader(new LinearGradient(leafW, 0, leafW - gw, 0, 0x70000000, 0x00000000, Shader.TileMode.CLAMP));
            c.drawRect(leafW - gw, 0, leafW, leafH, p);
        } else {
            p.setShader(new LinearGradient(0, 0, gw, 0, 0x70000000, 0x00000000, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, gw, leafH, p);
        }
        p.setShader(null);
        // canto exterior más claro
        p.setColor(0x14FFFFFF);
        if (leftType) c.drawRect(0, 0, 1, leafH, p);
        else c.drawRect(leafW - 1, 0, leafW, leafH, p);
        return b;
    }

    private Bitmap blank(boolean leftType) {
        if (leftType) {
            if (blankLeft == null) blankLeft = composeLeaf(-1, null, true, false);
            return blankLeft;
        }
        if (blankRight == null) blankRight = composeLeaf(-1, null, false, false);
        return blankRight;
    }

    private Bitmap endPaperLeaf() {
        if (endPaper == null) endPaper = composeLeaf(-1, null, true, true);
        return endPaper;
    }

    private Bitmap leafFor(int page, boolean leftType) {
        if (page == END_PAPER) return endPaperLeaf();
        if (page < 0 || page >= count) return blank(leftType);
        Bitmap b = leaves.get(page);
        return b != null ? b : blank(leftType);
    }

    private boolean pageIsLeft(int page) {
        return two && (page % 2 == 1);
    }

    // ---------------------------------------------------- hilo que dibuja PDF

    private void startWorker() {
        if (running) return;
        running = true;
        worker = new Thread(new Runnable() {
            @Override
            public void run() {
                loop();
            }
        }, "book-render");
        worker.setDaemon(true);
        worker.setPriority(Thread.NORM_PRIORITY - 1);
        worker.start();
    }

    private void loop() {
        while (running) {
            int page = -1;
            int g;
            int lw, lh;
            boolean left;
            synchronized (wlock) {
                for (int i = 0; i < wanted.length; i++) {
                    int pg = wanted[i];
                    if (pg >= 0 && pg < count && leaves.get(pg) == null) {
                        page = pg;
                        break;
                    }
                }
                if (page < 0) {
                    try {
                        wlock.wait();
                    } catch (InterruptedException e) {
                        return;
                    }
                    continue;
                }
                g = gen;
                lw = leafW;
                lh = leafH;
                left = pageIsLeft(page);
            }
            if (lw <= 0 || lh <= 0 || doc == null) {
                try {
                    Thread.sleep(80);
                } catch (InterruptedException e) {
                    return;
                }
                continue;
            }
            Bitmap leaf;
            try {
                int boxW = Math.max(16, lw - Math.round(dp(18)));
                int boxH = Math.max(16, lh - Math.round(dp(10 + 26)));
                Bitmap pdf = doc.render(page, boxW, boxH);
                leaf = composeLeaf(page, pdf, left, false);
                if (pdf != null) pdf.recycle();
            } catch (Throwable t) {
                leaf = composeLeaf(page, null, left, false);
            }
            synchronized (wlock) {
                if (g == gen) leaves.put(page, leaf);
            }
            postInvalidate();
        }
    }

    private void request(int... pages) {
        synchronized (wlock) {
            wanted = pages;
            wlock.notifyAll();
        }
    }

    private void requestAround() {
        if (count == 0) return;
        if (two) {
            int k = pos;
            request(2 * k - 1, 2 * k, 2 * k + 1, 2 * k + 2, 2 * k - 3, 2 * k - 2, 2 * k + 3, 2 * k + 4);
        } else {
            request(pos, pos + 1, pos - 1, pos + 2, pos - 2);
        }
    }

    // --------------------------------------------------------------- estado

    private int spreads() {
        return (count + 2) / 2; // ceil((count + 1) / 2)
    }

    private boolean canForward() {
        return two ? pos < spreads() - 1 : pos < count - 1;
    }

    private boolean canBackward() {
        return pos > 0;
    }

    private void pageChanged() {
        requestAround();
        if (listener != null && count > 0) listener.onPage(firstPage(), lastPage(), count);
    }

    private Turn makeTurn(boolean forward) {
        Turn t = new Turn();
        t.forward = forward;
        if (two) {
            int k = pos;
            if (forward) {
                t.front = 2 * k;
                t.back = 2 * k + 1;
                t.staticLeft = k >= 1 ? 2 * k - 1 : END_PAPER;
                t.staticRight = 2 * k + 2;
            } else {
                t.front = 2 * k - 2;
                t.back = 2 * k - 1;
                t.staticLeft = k >= 2 ? 2 * k - 3 : END_PAPER;
                t.staticRight = 2 * k;
            }
        } else {
            t.back = -1;
            t.staticLeft = -1;
            if (forward) {
                t.front = pos;
                t.staticRight = pos + 1;
            } else {
                t.front = pos - 1;
                t.staticRight = pos;
            }
        }
        t.p = forward ? 0f : 1f;
        t.tilt = 0.10f;
        return t;
    }

    // ----------------------------------------------------------- animación

    private void cancelAnim() {
        if (anim != null) {
            anim.removeAllListeners();
            anim.cancel();
            anim = null;
        }
    }

    private void autoTurn(boolean forward) {
        turn = makeTurn(forward);
        animateTo(forward ? 1f : 0f);
    }

    private void animateTo(final float target) {
        final Turn t = turn;
        if (t == null) return;
        cancelAnim();
        boolean commit = (t.forward && target >= 0.5f) || (!t.forward && target <= 0.5f);
        if (commit && listener != null) listener.onFlip();
        float dist = Math.abs(target - t.p);
        anim = ValueAnimator.ofFloat(t.p, target);
        anim.setDuration(Math.max(180, Math.round(dist * 620)));
        anim.setInterpolator(new AccelerateDecelerateInterpolator());
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                t.p = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        final boolean doCommit = commit;
        anim.addListener(new Animator.AnimatorListener() {
            @Override
            public void onAnimationStart(Animator a) {
            }

            @Override
            public void onAnimationEnd(Animator a) {
                anim = null;
                finishTurn(t, doCommit);
            }

            @Override
            public void onAnimationCancel(Animator a) {
            }

            @Override
            public void onAnimationRepeat(Animator a) {
            }
        });
        anim.start();
    }

    private void finishTurn(Turn t, boolean commit) {
        if (turn != t) return;
        turn = null;
        if (commit) pos += t.forward ? 1 : -1;
        pageChanged();
        invalidate();
    }

    // ---------------------------------------------------------------- toques

    private float travelTarget(boolean forward) {
        if (two) return forward ? spineX - 0.85f * leafL : spineX + 0.85f * leafL;
        return forward ? spineX + 0.05f * leafL : spineX + 0.95f * leafL;
    }

    private void updateDrag(float x, float y) {
        if (turn == null) return;
        float target = travelTarget(turn.forward);
        float travel = Math.max(dp(120), Math.abs(downX - target));
        float p;
        if (turn.forward) p = (downX - x) / travel;
        else p = 1f - (x - downX) / travel;
        turn.p = Math.max(0f, Math.min(1f, p));
        float mid = pageT + leafHf / 2f;
        turn.tilt = 0.28f * Math.max(-1f, Math.min(1f, (y - mid) / (leafHf / 2f)));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (count == 0) return true;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (anim != null) return true; // se está pasando una hoja
                downX = curX = e.getX();
                downY = curY = e.getY();
                downTime = e.getEventTime();
                dragging = false;
                moved = false;
                if (vt != null) vt.recycle();
                vt = VelocityTracker.obtain();
                vt.addMovement(e);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (vt == null) return true;
                vt.addMovement(e);
                curX = e.getX();
                curY = e.getY();
                float dx = curX - downX;
                float dy = curY - downY;
                if (!dragging && anim == null) {
                    if (Math.abs(dx) > slop * 1.5f && Math.abs(dx) > Math.abs(dy) * 0.5f) {
                        moved = true;
                        boolean fwd = dx < 0;
                        if (fwd ? canForward() : canBackward()) {
                            turn = makeTurn(fwd);
                            dragging = true;
                        }
                    } else if (Math.abs(dx) > slop || Math.abs(dy) > slop) {
                        moved = true;
                    }
                }
                if (dragging) {
                    updateDrag(curX, curY);
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (vt == null) return true;
                vt.addMovement(e);
                vt.computeCurrentVelocity(1000);
                float vx = vt.getXVelocity();
                vt.recycle();
                vt = null;
                if (dragging && turn != null) {
                    dragging = false;
                    boolean forward = turn.forward;
                    float p = turn.p;
                    boolean commit;
                    if (forward) commit = p > 0.35f || vx < -dp(700);
                    else commit = p < 0.65f || vx > dp(700);
                    if (forward && vx > dp(700)) commit = false;
                    if (!forward && vx < -dp(700)) commit = false;
                    animateTo(forward ? (commit ? 1f : 0f) : (commit ? 0f : 1f));
                } else if (!moved && e.getActionMasked() == MotionEvent.ACTION_UP
                        && e.getEventTime() - downTime < 600 && anim == null) {
                    float w = getWidth();
                    if (downX < w * 0.28f) {
                        if (canBackward()) autoTurn(false);
                    } else if (downX > w * 0.72f) {
                        if (canForward()) autoTurn(true);
                    } else if (listener != null) {
                        listener.onCenterTap();
                    }
                }
                return true;
        }
        return true;
    }

    // ---------------------------------------------------------------- dibujo

    @Override
    protected void onDraw(Canvas c) {
        if (bg != null) c.drawBitmap(bg, 0, 0, null);
        if (count == 0 || !laidOut) return;

        drawStacks(c);

        Turn t = turn;
        if (t == null) {
            drawStatic(c);
        } else {
            drawStaticFor(c, t.staticLeft, t.staticRight, two);
            drawTurn(c, t);
        }
        if (two) {
            // línea del lomo
            paint.setColor(0x88000000);
            c.drawRect(spineX - 1, pageT, spineX + 1, pageT + leafHf, paint);
        }
    }

    private void drawStatic(Canvas c) {
        if (two) {
            int k = pos;
            drawStaticFor(c, k >= 1 ? 2 * k - 1 : END_PAPER, 2 * k, true);
        } else {
            drawStaticFor(c, -1, pos, false);
        }
    }

    private void drawStaticFor(Canvas c, int leftPage, int rightPage, boolean drawLeft) {
        if (two && drawLeft) {
            c.drawBitmap(leafFor(leftPage, true), spineX - leafW, pageT, null);
        }
        c.drawBitmap(leafFor(rightPage, false), spineX, pageT, null);
    }

    private void drawStacks(Canvas c) {
        float frac = count <= 1 ? 0f : (float) firstPage() / (count - 1);
        Paint p = paint;
        float top = pageT + dp(1), bot = pageT + leafHf - dp(1);
        // derecha: lo que falta por leer
        float wr = Math.max(dp(2), edgeMax * (1f - frac));
        float rx = spineX + leafL;
        for (float x = 0; x < wr; x += dp(1.5f)) {
            p.setColor(((int) (x / dp(1.5f)) % 2 == 0) ? 0xFFEBDFC2 : 0xFFCDBE9A);
            c.drawRect(rx + x, top + x * 0.15f, rx + x + dp(1.5f), bot - x * 0.15f, p);
        }
        // izquierda: lo ya leído
        if (two && pos > 0) {
            float wl = Math.max(dp(2), edgeMax * frac);
            float lx = spineX - leafL;
            for (float x = 0; x < wl; x += dp(1.5f)) {
                p.setColor(((int) (x / dp(1.5f)) % 2 == 0) ? 0xFFEBDFC2 : 0xFFCDBE9A);
                c.drawRect(lx - x - dp(1.5f), top + x * 0.15f, lx - x, bot - x * 0.15f, p);
            }
        }
    }

    private void drawBand(Canvas c, float sA, float sB, int colA, int colB, float alpha, float ay) {
        c.save();
        float x0 = two ? spineX - leafL : spineX;
        c.clipRect(x0, pageT, spineX + leafL, pageT + leafHf);
        c.translate(spineX, ay);
        c.rotate((float) Math.toDegrees(alpha));
        shadePaint.setShader(new LinearGradient(sA, 0, sB, 0, colA, colB, Shader.TileMode.CLAMP));
        float lo = Math.min(sA, sB), hi = Math.max(sA, sB);
        c.drawRect(lo, -leafHf * 1.5f, hi, leafHf * 1.5f, shadePaint);
        shadePaint.setShader(null);
        c.restore();
    }

    private void drawTurn(Canvas c, Turn t) {
        float p = Math.max(0.004f, Math.min(0.996f, t.p));
        float sinPi = (float) Math.sin(Math.PI * p);
        float r0 = 0.13f * leafL;
        float r = Math.max(dp(3), r0 * (float) Math.pow(sinPi, 0.6));
        float cc = leafL * (1f - p); // dónde empieza la curva
        float alpha = t.tilt * sinPi;
        float cosA = (float) Math.cos(alpha), sinA = (float) Math.sin(alpha);
        float ay = pageT + leafHf / 2f;

        Bitmap front = leafFor(t.front, false);
        Bitmap back = leafFor(t.back, true);

        // sombras que la hoja proyecta (se dibujan antes que la hoja)
        float smax = cc;
        float smin = cc;
        // primer pase: calcular extremos
        float[] ext = new float[2];
        extents(t, cc, r, cosA, sinA, ay, ext);
        smax = ext[0];
        smin = ext[1];

        float sw = dp(10) + 1.4f * r;
        drawBand(c, smax, smax + sw, 0x99000000, 0x00000000, alpha, ay);
        if (smin < cc - dp(2)) {
            drawBand(c, smin, smin - dp(14), 0x70000000, 0x00000000, alpha, ay);
        }

        // cara de adelante
        fillMesh(t, true, cc, r, cosA, sinA, ay);
        c.drawBitmapMesh(front, MW, MH, verts, 0, cols, 0, meshPaint);
        // reverso
        fillMesh(t, false, cc, r, cosA, sinA, ay);
        c.drawBitmapMesh(back, MW, MH, verts, 0, cols, 0, meshPaint);
    }

    /** Extremos (en el eje de la hoja): out[0] = borde más lejano de la curva, out[1] = punta libre. */
    private void extents(Turn t, float cc, float r, float cosA, float sinA, float ay, float[] out) {
        final float HALF = (float) Math.PI / 2f;
        final float PI = (float) Math.PI;
        float smax = cc, smin = cc;
        for (int j = 0; j <= MH; j += MH) {
            float dy = (pageT + leafHf * j / MH) - ay;
            for (int i = 0; i <= MW; i++) {
                float d = leafL * i / MW;
                float s = d * cosA + dy * sinA;
                float th = (s - cc) / r;
                if (th <= 0) continue;
                if (th < HALF) smax = Math.max(smax, cc + r * (float) Math.sin(th));
                else smax = Math.max(smax, cc + r);
                if (th > PI) smin = Math.min(smin, cc - (s - cc - PI * r));
            }
        }
        out[0] = smax;
        out[1] = smin;
    }

    /**
     * Rellena verts/cols con la malla de la hoja. front=true: cara de adelante (hasta el punto más
     * alto del rollo); front=false: reverso (desde ahí hasta la punta libre).
     */
    private void fillMesh(Turn t, boolean front, float cc, float r, float cosA, float sinA, float ay) {
        final float HALF = (float) Math.PI / 2f;
        final float PI = (float) Math.PI;
        int idx = 0, cidx = 0;
        for (int j = 0; j <= MH; j++) {
            float y = pageT + leafHf * j / MH;
            float dy = y - ay;
            for (int i = 0; i <= MW; i++) {
                float d = front ? leafL * i / MW : leafL * (MW - i) / MW;
                float s = d * cosA + dy * sinA;
                float tt = -d * sinA + dy * cosA;
                float th = (s - cc) / r;
                float sp;
                float shade;
                if (front) {
                    if (th <= 0) {
                        sp = s;
                        shade = 1f;
                    } else if (th < HALF) {
                        sp = cc + r * (float) Math.sin(th);
                        shade = 0.62f + 0.38f * (float) Math.cos(th);
                    } else {
                        sp = cc + r;
                        shade = 0.62f;
                    }
                } else {
                    if (th < HALF) {
                        sp = cc + r;
                        shade = 0.62f;
                    } else if (th <= PI) {
                        sp = cc + r * (float) Math.sin(th);
                        shade = 0.62f + 0.38f * (-(float) Math.cos(th));
                    } else {
                        sp = cc - (s - cc - PI * r);
                        shade = 0.97f;
                    }
                }
                verts[idx++] = spineX + sp * cosA - tt * sinA;
                verts[idx++] = ay + sp * sinA + tt * cosA;
                int g = Math.max(0, Math.min(255, Math.round(shade * 255f)));
                cols[cidx++] = 0xFF000000 | (g << 16) | (g << 8) | g;
            }
        }
    }
}
