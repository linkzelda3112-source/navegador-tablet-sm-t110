package com.gbahub;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.hardware.input.InputManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowInsets;

import com.gbahub.core.Gba;
import com.gbahub.core.Scaler;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.locks.LockSupport;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Pantalla del juego: dibuja el cuadro, los controles táctiles y corre el emulador en su propio hilo. */
final class GameView extends SurfaceView implements SurfaceHolder.Callback {

    interface Host {
        void onMenu();

        void onFastChanged(boolean on);

        void onFatal(String message);
    }

    /** Posición de cada elemento en pantalla (se recalcula al cambiar el tamaño/orientación). */
    private static final class Layout {
        final RectF screen = new RectF();
        float dx, dy, dr;           // cruceta
        float ax, ay, bx, by, br;   // botones A y B
        final RectF lb = new RectF(), rb = new RectF(), sel = new RectF(), start = new RectF();
        final RectF menu = new RectF(), ff = new RectF();
        int w, h;
    }

    private final Context ctx;
    private final Host host;
    private final Library.Game game;
    private final Handler ui = new Handler(Looper.getMainLooper());

    private final Gba gba = new Gba();
    private final Object gbaLock = new Object();
    private final Object drawLock = new Object();
    private final Object pauseLock = new Object();
    private final Bitmap bmp = Bitmap.createBitmap(Gba.W, Gba.H, Bitmap.Config.ARGB_8888);

    private final Paint screenPaint = new Paint();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    private volatile Layout layout;
    private volatile int touchMask, keyMask, joyMask;
    private volatile boolean running, paused = true, fast, padHidden, hasFrame;
    private volatile int fps;
    private volatile String crash, debug = "";
    private Thread thread;
    private volatile Achievements ach;
    private volatile String toastText;
    private volatile int toastColor;
    private volatile long toastUntil;

    private volatile int filterMode, fitMode;
    private volatile boolean colorFix, gamepadHide, bigValid;
    private final boolean haptic, showFps;
    private int lastW, lastH;
    private final Controls.Map keymap;
    private boolean hidePadPref, gamepadOn;
    // imágenes intermedias del rescalador (solo se reservan si el modo las necesita)
    private final int[] snap = new int[Gba.W * Gba.H];     // última imagen terminada (la escribe el hilo del emulador)
    private final int[] work = new int[Gba.W * Gba.H];     // copia que procesa el hilo de dibujo
    private final Object snapLock = new Object();
    private volatile boolean newFrame;
    private Thread drawThread;
    private final int[] corrected = new int[Gba.W * Gba.H];
    private int[] big;
    private Bitmap bigBmp;
    private final float padScale, padAlpha;
    private final int volume;
    private final boolean resumeState;

    GameView(Context c, Library.Game game, Host host, boolean resumeState) {
        super(c);
        this.ctx = c;
        this.game = game;
        this.host = host;
        this.resumeState = resumeState;
        filterMode = Prefs.getInt(c, Prefs.FILTER, Scaler.SHARP);
        fitMode = Prefs.getInt(c, Prefs.FIT, 0);
        colorFix = Prefs.getBool(c, Prefs.COLORFIX, false);
        keymap = new Controls.Map(c);
        hidePadPref = Prefs.getBool(c, Prefs.HIDEPAD, true);
        gamepadOn = hasGamepad();
        gamepadHide = hidePadPref && gamepadOn;
        haptic = Prefs.getBool(c, Prefs.HAPTIC, true);
        showFps = Prefs.getBool(c, Prefs.FPS, false);
        padScale = Prefs.getInt(c, Prefs.PAD_SCALE, 100) / 100f;
        padAlpha = Prefs.getInt(c, Prefs.PAD_ALPHA, 60) / 100f;
        volume = Prefs.getInt(c, Prefs.VOLUME, 80);
        screenPaint.setFilterBitmap(filterMode != Scaler.NEAREST);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);
        line.setStyle(Paint.Style.STROKE);
        getHolder().addCallback(this);
        setFocusable(true);
        setFocusableInTouchMode(true);
    }

    // ------------------------------------------------------------------ ciclo de vida

    void start() {
        running = true;
        thread = new Thread(this::loop, "gba-emu");
        thread.start();
        // el rescalado y el dibujo van en otro hilo: así el emulador y el audio nunca esperan a la pantalla
        drawThread = new Thread(this::drawLoop, "gba-draw");
        drawThread.start();
    }

    void pauseEmu() {
        paused = true;
    }

    void resumeEmu() {
        synchronized (pauseLock) {
            paused = false;
            pauseLock.notifyAll();
        }
    }

    boolean isFast() {
        return fast;
    }

    void setFast(boolean on) {
        if (fast == on) return;
        fast = on;
        if (on && ach != null) ach.assisted = true;
        ui.post(() -> host.onFastChanged(on));
        redraw();
    }

    void stop() {
        running = false;
        synchronized (pauseLock) {
            pauseLock.notifyAll();
        }
        if (drawThread != null) LockSupport.unpark(drawThread);
        if (thread != null) {
            try {
                if (drawThread != null) drawThread.join(500);
                thread.join(1500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    // ------------------------------------------------------------------ hilo del emulador

    private AudioTrack makeAudio() {
        try {
            int rate = Gba.AUDIO_RATE;
            int min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
            int size = Math.max(min, rate / 5 * 4); // ~200 ms: aguanta tirones sin cortar el sonido
            AudioTrack t = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(rate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                    .setBufferSizeInBytes(size)
                    .setTransferMode(AudioTrack.MODE_STREAM).build();
            t.setVolume(volume / 100f);
            return t;
        } catch (Throwable e) {
            return null;
        }
    }

    private void loop() {
        try {
            byte[] rom = readFile(game.rom);
            synchronized (gbaLock) {
                if (!gba.loadRom(rom)) {
                    fatal("Este archivo no es una ROM válida de GBA.");
                    return;
                }
                File sv = Library.saveFile(ctx, game);
                if (sv.exists()) gba.loadSave(readFile(sv));
                if (resumeState) {
                    File st = Library.stateFile(ctx, game, 0);
                    if (st.exists()) gba.loadState(readGzip(st));
                }
                gba.takeSaveDirty();
                ach = new Achievements(ctx, game, gba.gameCode());
            }
        } catch (IOException | RuntimeException e) {
            fatal("No se pudo abrir el juego: " + e.getMessage());
            return;
        }

        AudioTrack audio = makeAudio();
        boolean playing = false;
        short[] abuf = new short[4096];
        final long frameNs = 16_743_000L; // 280896 ciclos / 16.78 MHz
        long next = System.nanoTime();
        long fpsT = next;
        int fpsN = 0, sinceSave = 0, frameNo = 0;

        try {
            while (running) {
                if (paused) {
                    if (audio != null && playing) {
                        try {
                            audio.pause();
                            audio.flush();
                        } catch (IllegalStateException ignored) {
                            // el audio dejó de ser válido; se sigue sin sonido
                        }
                        playing = false;
                    }
                    synchronized (pauseLock) {
                        while (paused && running) {
                            try {
                                pauseLock.wait();
                            } catch (InterruptedException e) {
                                return;
                            }
                        }
                    }
                    if (!running) break;
                    next = System.nanoTime();
                    fpsT = next;
                    fpsN = 0;
                }
                if (audio != null && !playing) {
                    try {
                        audio.play();
                        playing = true;
                    } catch (IllegalStateException e) {
                        audio = null;
                    }
                }

                boolean isFast = fast;
                int n;
                try {
                    synchronized (gbaLock) {
                        gba.setKeys(touchMask | keyMask | joyMask);
                        gba.runFrame();
                        n = gba.pullAudio(abuf);
                        Achievements a = ach;
                        if (a != null && a.enabled() && (frameNo % 10) == 0) {
                            if (fast) a.assisted = true;
                            for (Achievements.Def d : a.check(gba)) announce(d);
                        }
                        if (showFps && (frameNo & 7) == 0) debug = gba.debugInfo();
                    }
                } catch (RuntimeException e) {
                    StackTraceElement[] st = e.getStackTrace();
                    String where = st.length > 0 ? st[0].getClassName().replace("com.gbahub.core.", "") + "." + st[0].getMethodName() + ":" + st[0].getLineNumber() : "";
                    String info;
                    synchronized (gbaLock) {
                        info = gba.debugInfo();
                    }
                    crash = "Error del emulador: " + e.getClass().getSimpleName() + " " + e.getMessage() + " en " + where + "\n" + info;
                    synchronized (drawLock) {
                        drawFrame();
                    }
                    return;
                }
                frameNo++;
                synchronized (snapLock) {
                    System.arraycopy(gba.frame(), 0, snap, 0, snap.length);
                }
                newFrame = true;
                if (drawThread != null) LockSupport.unpark(drawThread);
                if (++fpsN >= 30) {
                    long now = System.nanoTime();
                    fps = Math.round(fpsN * 1e9f / (now - fpsT));
                    fpsT = now;
                    fpsN = 0;
                }
                if (++sinceSave >= 120) {
                    sinceSave = 0;
                    flushSave();
                }

                // ritmo: el audio (escritura bloqueante) marca el tiempo; sin audio o en avance rápido se usa el reloj
                if (audio != null && playing && !isFast) {
                    audio.write(abuf, 0, n);
                    next = System.nanoTime();
                } else {
                    next += isFast ? frameNs / 4 : frameNs;
                    long now = System.nanoTime();
                    if (next - now > 0) LockSupport.parkNanos(next - now);
                    else if (now - next > 100_000_000L) next = now;
                }
            }
        } finally {
            if (audio != null) {
                try {
                    audio.stop();
                } catch (IllegalStateException ignored) {
                    // ya estaba detenido
                }
                audio.release();
            }
        }
    }

    /** Hilo de dibujo: toma siempre la última imagen lista (si va lento, salta cuadros sin frenar el juego ni el sonido). */
    private void drawLoop() {
        while (running) {
            if (!newFrame) {
                LockSupport.parkNanos(20_000_000L);
                continue;
            }
            newFrame = false;
            synchronized (snapLock) {
                System.arraycopy(snap, 0, work, 0, work.length);
            }
            try {
                synchronized (drawLock) {
                    int[] px = work;
                    if (colorFix) {
                        Scaler.colorCorrect(work, corrected);
                        px = corrected;
                    }
                    bmp.setPixels(px, 0, Gba.W, 0, 0, Gba.W, Gba.H);
                    int fm = filterMode;
                    if (Scaler.needsBig(fm)) {
                        if (big == null) {
                            big = new int[Scaler.OW * Scaler.OH];
                            bigBmp = Bitmap.createBitmap(Scaler.OW, Scaler.OH, Bitmap.Config.ARGB_8888);
                        }
                        Scaler.scale(fm, px, big);
                        bigBmp.setPixels(big, 0, Scaler.OW, 0, 0, Scaler.OW, Scaler.OH);
                        bigValid = fm == filterMode;
                    } else {
                        bigValid = false;
                    }
                    hasFrame = true;
                    drawFrame();
                }
            } catch (RuntimeException e) {
                // un fallo al dibujar no debe detener el juego
            }
        }
    }

    private void fatal(String m) {
        ui.post(() -> host.onFatal(m));
    }

    // ------------------------------------------------------------------ guardado

    /** Escribe la memoria de guardado del cartucho (.sav) si el juego la modificó. */
    void flushSave() {
        byte[] data = null;
        synchronized (gbaLock) {
            if (gba.isLoaded() && gba.takeSaveDirty()) data = gba.saveData();
        }
        if (data == null) return;
        File f = Library.saveFile(ctx, game);
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream o = new FileOutputStream(tmp)) {
            o.write(data);
        } catch (IOException e) {
            return;
        }
        //noinspection ResultOfMethodCallIgnored
        tmp.renameTo(f);
    }

    boolean saveState(int slot) {
        byte[] st;
        synchronized (gbaLock) {
            if (!gba.isLoaded()) return false;
            st = gba.saveState();
        }
        if (st == null) return false;
        try (GZIPOutputStream o = new GZIPOutputStream(new FileOutputStream(Library.stateFile(ctx, game, slot)))) {
            o.write(st);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    boolean loadState(int slot) {
        File f = Library.stateFile(ctx, game, slot);
        if (!f.exists()) return false;
        try {
            byte[] st = readGzip(f);
            synchronized (gbaLock) {
                boolean ok = gba.loadState(st);
                if (ok && ach != null) ach.assisted = true;
                return ok;
            }
        } catch (IOException e) {
            return false;
        }
    }

    void resetGame() {
        synchronized (gbaLock) {
            gba.reset();
        }
    }

    /** Guarda una captura del último cuadro para mostrarla en el hub. */
    void saveThumb() {
        if (!hasFrame) return;
        synchronized (drawLock) {
            try (FileOutputStream o = new FileOutputStream(Library.thumbFile(ctx, game.id))) {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, o);
            } catch (IOException ignored) {
                // la miniatura es opcional
            }
        }
    }

    private static byte[] readFile(File f) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            return Library.readAll(in, 0x2400000);
        }
    }

    private static byte[] readGzip(File f) throws IOException {
        try (GZIPInputStream in = new GZIPInputStream(new FileInputStream(f))) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream(1 << 19);
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        }
    }

    // ------------------------------------------------------------------ superficie

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        redraw();
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {
        lastW = w;
        lastH = h;
        layout = makeLayout(w, h);
        redraw();
    }

    /** Aplica un cambio de ajustes de pantalla (filtro, ajuste, color) mientras se juega. */
    void setFilter(int m) {
        Prefs.putInt(ctx, Prefs.FILTER, m);
        bigValid = false;
        filterMode = m;
        screenPaint.setFilterBitmap(m != Scaler.NEAREST);
        newFrame = true;
        relayout();
    }

    void setFit(int m) {
        Prefs.putInt(ctx, Prefs.FIT, m);
        fitMode = m;
        relayout();
    }

    void setColorFix(boolean on) {
        Prefs.putBool(ctx, Prefs.COLORFIX, on);
        colorFix = on;
        newFrame = true;
        redraw();
    }

    int getFilter() { return filterMode; }

    int getFit() { return fitMode; }

    boolean getColorFix() { return colorFix; }

    private void relayout() {
        if (lastW > 0) layout = makeLayout(lastW, lastH);
        redraw();
    }

    // ------------------------------------------------------------------ mando conectado

    private boolean hasGamepad() {
        for (int id : InputDevice.getDeviceIds()) {
            InputDevice d = InputDevice.getDevice(id);
            if (d == null || d.isVirtual()) continue;
            int src = d.getSources();
            if ((src & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                    || (src & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK) return true;
        }
        return false;
    }

    private final InputManager.InputDeviceListener deviceListener = new InputManager.InputDeviceListener() {
        @Override
        public void onInputDeviceAdded(int id) {
            gamepadChanged();
        }

        @Override
        public void onInputDeviceRemoved(int id) {
            gamepadChanged();
        }

        @Override
        public void onInputDeviceChanged(int id) {
            gamepadChanged();
        }
    };

    private void gamepadChanged() {
        boolean now = hasGamepad();
        gamepadOn = now;
        boolean hide = hidePadPref && now;
        if (hide != gamepadHide) {
            gamepadHide = hide;
            if (hide) touchMask = 0;
            relayout();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        InputManager im = (InputManager) ctx.getSystemService(Context.INPUT_SERVICE);
        if (im != null) im.registerInputDeviceListener(deviceListener, null);
        gamepadChanged();
    }

    @Override
    protected void onDetachedFromWindow() {
        InputManager im = (InputManager) ctx.getSystemService(Context.INPUT_SERVICE);
        if (im != null) im.unregisterInputDeviceListener(deviceListener);
        super.onDetachedFromWindow();
    }

    private boolean padOff() {
        return padHidden || gamepadHide;
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        // el hilo deja de dibujar solo: lockCanvas devuelve null sin superficie
    }

    private void redraw() {
        synchronized (drawLock) {
            drawFrame();
        }
    }

    private int topInset() {
        if (Build.VERSION.SDK_INT >= 28) {
            WindowInsets in = getRootWindowInsets();
            if (in != null && in.getDisplayCutout() != null) return in.getDisplayCutout().getSafeInsetTop();
        }
        return 0;
    }

    /** Ajuste de la pantalla: 1 escala entera (píxeles perfectos), 2 estirar para llenar el espacio. */
    private void applyFit(Layout l, boolean portrait) {
        if (fitMode == 2) {
            if (!portrait) {
                l.screen.set(0, 0, l.w, l.h);
            } else {
                float bottom = gamepadHide ? l.h - Ui.dp(8) : l.screen.top + l.screen.height() * 1.2f;
                l.screen.set(0, l.screen.top, l.w, bottom);
            }
            return;
        }
        if (fitMode != 1) return;
        float k = (float) Math.floor(Math.min(l.screen.width() / Gba.W, l.screen.height() / Gba.H));
        if (k < 1f) return;
        float sw = Gba.W * k, sh = Gba.H * k;
        float cx = l.screen.centerX();
        float top = portrait ? l.screen.top : l.screen.centerY() - sh / 2f;
        l.screen.set(cx - sw / 2f, top, cx + sw / 2f, top + sh);
    }

    private Layout makeLayout(int w, int h) {
        Layout l = new Layout();
        l.w = w;
        l.h = h;
        float s = padScale;
        float m = Ui.dp(22);
        boolean land = w > h;
        if (land) {
            float sh = h, sw = h * 1.5f;
            if (sw > w) {
                sw = w;
                sh = w / 1.5f;
            }
            l.screen.set((w - sw) / 2f, (h - sh) / 2f, (w + sw) / 2f, (h + sh) / 2f);
            applyFit(l, false);
            float r = h * 0.155f * s;
            l.dr = r;
            l.dx = m + Ui.dp(6) + r;
            l.dy = h * 0.60f;
            l.br = r * 0.44f;
            l.ax = w - m - l.br * 1.3f;
            l.ay = h * 0.52f;
            l.bx = l.ax - l.br * 2.35f;
            l.by = l.ay + l.br * 1.15f;
            float sw2 = r * 1.5f, sh2 = r * 0.5f;
            l.lb.set(m * 0.6f, m * 0.6f, m * 0.6f + sw2, m * 0.6f + sh2);
            l.rb.set(w - m * 0.6f - sw2, m * 0.6f, w - m * 0.6f, m * 0.6f + sh2);
            float pw = Ui.dp(64), ph = Ui.dp(28);
            l.sel.set(l.dx - pw / 2, h - m - ph, l.dx + pw / 2, h - m);
            float sx = (l.ax + l.bx) / 2f;
            l.start.set(sx - pw / 2, h - m - ph, sx + pw / 2, h - m);
            float bw = Ui.dp(46), bh = Ui.dp(26), top = Ui.dp(8);
            l.menu.set(w / 2f - bw - Ui.dp(6), top, w / 2f - Ui.dp(6), top + bh);
            l.ff.set(w / 2f + Ui.dp(6), top, w / 2f + Ui.dp(6) + bw, top + bh);
        } else {
            float y0 = topInset() + Ui.dp(44);
            float sh = w / 1.5f;
            l.screen.set(0, y0, w, y0 + sh);
            applyFit(l, true);
            float py0 = y0 + sh;
            float ph = h - py0;
            float r = Math.min(w * 0.17f, ph * 0.20f) * s;
            l.dr = r;
            l.dx = m + Ui.dp(4) + r;
            l.dy = py0 + ph * 0.50f;
            l.br = r * 0.46f;
            l.ax = w - m - l.br * 1.3f;
            l.ay = py0 + ph * 0.42f;
            l.bx = l.ax - l.br * 2.35f;
            l.by = l.ay + l.br * 1.15f;
            float sw2 = r * 1.5f, sh2 = r * 0.5f;
            l.lb.set(m, py0 + Ui.dp(10), m + sw2, py0 + Ui.dp(10) + sh2);
            l.rb.set(w - m - sw2, py0 + Ui.dp(10), w - m, py0 + Ui.dp(10) + sh2);
            float pw = Ui.dp(64), ph2 = Ui.dp(28);
            l.sel.set(w / 2f - pw - Ui.dp(8), h - m - ph2, w / 2f - Ui.dp(8), h - m);
            l.start.set(w / 2f + Ui.dp(8), h - m - ph2, w / 2f + Ui.dp(8) + pw, h - m);
            float bw = Ui.dp(46), bh = Ui.dp(26), top = topInset() + Ui.dp(8);
            l.menu.set(w - bw - m, top, w - m, top + bh);
            l.ff.set(w - bw * 2 - m - Ui.dp(8), top, w - bw - m - Ui.dp(8), top + bh);
        }
        return l;
    }

    // ------------------------------------------------------------------ dibujo

    private void drawFrame() {
        SurfaceHolder h = getHolder();
        Canvas c;
        try {
            c = Build.VERSION.SDK_INT >= 26 ? h.lockHardwareCanvas() : h.lockCanvas();
        } catch (RuntimeException e) {
            return;
        }
        if (c == null) return;
        try {
            c.drawColor(Color.BLACK);
            Layout l = layout;
            if (l == null) return;
            if (hasFrame) c.drawBitmap(bigValid && bigBmp != null ? bigBmp : bmp, null, l.screen, screenPaint);
            if (showFps) {
                textPaint.setColor(0xCCFFFFFF);
                textPaint.setTextSize(Ui.dp(11));
                textPaint.setTextAlign(Paint.Align.LEFT);
                c.drawText(fps + " fps", l.screen.left + Ui.dp(8), l.screen.top + Ui.dp(16), textPaint);
                textPaint.setTextSize(Ui.dp(9));
                String d = debug;
                int per = Math.max(20, (int) (l.screen.width() / (Ui.dp(9) * 0.55f)));
                for (int i = 0, y = 30; i < d.length() && y < 120; i += per, y += 11) {
                    c.drawText(d.substring(i, Math.min(d.length(), i + per)), l.screen.left + Ui.dp(8), l.screen.top + Ui.dp(y), textPaint);
                }
                textPaint.setTextAlign(Paint.Align.CENTER);
            }
            String err = crash;
            if (err != null) {
                fill.setStyle(Paint.Style.FILL);
                fill.setColor(0xE6B00020);
                c.drawRect(l.screen.left, l.screen.top, l.screen.right, l.screen.top + Ui.dp(120), fill);
                textPaint.setColor(0xFFFFFFFF);
                textPaint.setTextSize(Ui.dp(10));
                textPaint.setTextAlign(Paint.Align.LEFT);
                int per = Math.max(20, (int) (l.screen.width() / (Ui.dp(10) * 0.55f)));
                int y = 18;
                for (String part : err.split("\n")) {
                    for (int i = 0; i < part.length() && y < 115; i += per, y += 13) {
                        c.drawText(part.substring(i, Math.min(part.length(), i + per)), l.screen.left + Ui.dp(8), l.screen.top + Ui.dp(y), textPaint);
                    }
                }
                textPaint.setTextAlign(Paint.Align.CENTER);
            }
            drawTopButtons(c, l);
            drawToast(c, l);
            if (!padOff()) drawPad(c, l);
        } finally {
            try {
                h.unlockCanvasAndPost(c);
            } catch (RuntimeException ignored) {
                // la superficie se destruyó mientras se dibujaba
            }
        }
    }

    private int a(float f) {
        return Math.round(255 * Math.max(0f, Math.min(1f, f)));
    }

    private void announce(Achievements.Def d) {
        toastText = "Logro desbloqueado · " + d.title;
        toastColor = Achievements.tierColor(d.tier);
        toastUntil = System.currentTimeMillis() + 4500;
    }

    /** Aviso discreto arriba de la pantalla; no pausa el juego ni tapa el HUD de abajo. */
    private void drawToast(Canvas c, Layout l) {
        String t = toastText;
        if (t == null || System.currentTimeMillis() > toastUntil) return;
        textPaint.setTextSize(Ui.dp(12));
        textPaint.setTextAlign(Paint.Align.LEFT);
        float pad = Ui.dp(12), tw = textPaint.measureText(t), h = Ui.dp(32);
        float w = Math.min(l.screen.width() - Ui.dp(16), tw + pad * 2 + Ui.dp(22));
        float x = l.screen.centerX() - w / 2f, y = l.screen.top + Ui.dp(8);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0xE60E0B1A);
        c.drawRoundRect(x, y, x + w, y + h, h / 2f, h / 2f, fill);
        fill.setColor(toastColor);
        c.drawCircle(x + pad + Ui.dp(4), y + h / 2f, Ui.dp(4), fill);
        textPaint.setColor(0xFFFFFFFF);
        c.drawText(t, x + pad + Ui.dp(16), y + h / 2f + Ui.dp(4), textPaint);
        textPaint.setTextAlign(Paint.Align.CENTER);
    }

    private void drawTopButtons(Canvas c, Layout l) {
        float al = Math.max(0.35f, padAlpha);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(0xFF000000);
        fill.setAlpha(a(0.45f));
        c.drawRoundRect(l.menu, l.menu.height() / 2, l.menu.height() / 2, fill);
        fill.setColor(fast ? Ui.ACCENT : 0xFF000000);
        fill.setAlpha(a(fast ? 0.9f : 0.45f));
        c.drawRoundRect(l.ff, l.ff.height() / 2, l.ff.height() / 2, fill);
        // icono de menú: tres rayas
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeWidth(Ui.dp(2));
        line.setColor(0xFFFFFFFF);
        line.setAlpha(a(al + 0.2f));
        float cx = l.menu.centerX(), cy = l.menu.centerY(), hw = Ui.dp(8);
        for (int i = -1; i <= 1; i++) c.drawLine(cx - hw, cy + i * Ui.dp(5), cx + hw, cy + i * Ui.dp(5), line);
        // icono de avance rápido: dos triángulos
        fill.setColor(0xFFFFFFFF);
        fill.setAlpha(a(al + 0.2f));
        float fx = l.ff.centerX(), fy = l.ff.centerY(), t = Ui.dp(6);
        for (int i = 0; i < 2; i++) {
            float x0 = fx - t + i * t;
            path.reset();
            path.moveTo(x0 - t * 0.2f, fy - t);
            path.lineTo(x0 + t * 0.9f, fy);
            path.lineTo(x0 - t * 0.2f, fy + t);
            path.close();
            c.drawPath(path, fill);
        }
    }

    private void drawPad(Canvas c, Layout l) {
        int m = touchMask;
        float base = padAlpha * 0.55f;
        fill.setStyle(Paint.Style.FILL);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(Ui.dp(1.5f));
        line.setColor(0xFFFFFFFF);
        line.setAlpha(a(padAlpha * 0.8f));

        // cruceta
        float r = l.dr, t = r * 0.64f;
        fill.setColor(0xFFFFFFFF);
        fill.setAlpha(a(base));
        RectF hz = new RectF(l.dx - r, l.dy - t / 2, l.dx + r, l.dy + t / 2);
        RectF vt = new RectF(l.dx - t / 2, l.dy - r, l.dx + t / 2, l.dy + r);
        c.drawRoundRect(hz, t * 0.35f, t * 0.35f, fill);
        c.drawRoundRect(vt, t * 0.35f, t * 0.35f, fill);
        c.drawRoundRect(hz, t * 0.35f, t * 0.35f, line);
        c.drawRoundRect(vt, t * 0.35f, t * 0.35f, line);
        fill.setColor(Ui.ACCENT);
        fill.setAlpha(a(0.85f));
        if ((m & Gba.KEY_UP) != 0) c.drawRoundRect(new RectF(l.dx - t / 2, l.dy - r, l.dx + t / 2, l.dy - t * 0.1f), t * 0.3f, t * 0.3f, fill);
        if ((m & Gba.KEY_DOWN) != 0) c.drawRoundRect(new RectF(l.dx - t / 2, l.dy + t * 0.1f, l.dx + t / 2, l.dy + r), t * 0.3f, t * 0.3f, fill);
        if ((m & Gba.KEY_LEFT) != 0) c.drawRoundRect(new RectF(l.dx - r, l.dy - t / 2, l.dx - t * 0.1f, l.dy + t / 2), t * 0.3f, t * 0.3f, fill);
        if ((m & Gba.KEY_RIGHT) != 0) c.drawRoundRect(new RectF(l.dx + t * 0.1f, l.dy - t / 2, l.dx + r, l.dy + t / 2), t * 0.3f, t * 0.3f, fill);

        // A y B
        round(c, l.ax, l.ay, l.br, "A", (m & Gba.KEY_A) != 0, base);
        round(c, l.bx, l.by, l.br, "B", (m & Gba.KEY_B) != 0, base);

        // hombros y centro
        pill(c, l.lb, "L", (m & Gba.KEY_L) != 0, base);
        pill(c, l.rb, "R", (m & Gba.KEY_R) != 0, base);
        pill(c, l.sel, "SELECT", (m & Gba.KEY_SELECT) != 0, base);
        pill(c, l.start, "START", (m & Gba.KEY_START) != 0, base);
    }

    private void round(Canvas c, float x, float y, float r, String label, boolean on, float base) {
        fill.setColor(on ? Ui.ACCENT : 0xFFFFFFFF);
        fill.setAlpha(a(on ? 0.85f : base));
        c.drawCircle(x, y, r, fill);
        c.drawCircle(x, y, r, line);
        label(c, label, x, y, r * 0.95f, on);
    }

    private void pill(Canvas c, RectF rc, String label, boolean on, float base) {
        float rad = rc.height() / 2f;
        fill.setColor(on ? Ui.ACCENT : 0xFFFFFFFF);
        fill.setAlpha(a(on ? 0.85f : base));
        c.drawRoundRect(rc, rad, rad, fill);
        c.drawRoundRect(rc, rad, rad, line);
        label(c, label, rc.centerX(), rc.centerY(), label.length() > 1 ? rc.height() * 0.42f : rc.height() * 0.6f, on);
    }

    private void label(Canvas c, String s, float x, float y, float size, boolean on) {
        textPaint.setTextSize(size);
        textPaint.setColor(0xFFFFFFFF);
        textPaint.setAlpha(a(on ? 1f : Math.min(1f, padAlpha + 0.35f)));
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        c.drawText(s, x, y - (fm.ascent + fm.descent) / 2f, textPaint);
    }

    // ------------------------------------------------------------------ entrada táctil

    private int maskAt(Layout l, float x, float y) {
        int m = 0;
        float ddx = x - l.dx, ddy = y - l.dy;
        float dist = (float) Math.sqrt(ddx * ddx + ddy * ddy);
        if (dist <= l.dr * 1.5f) {
            float thr = l.dr * 0.30f;
            if (dist > l.dr * 0.10f) {
                if (ddx > thr) m |= Gba.KEY_RIGHT;
                if (ddx < -thr) m |= Gba.KEY_LEFT;
                if (ddy > thr) m |= Gba.KEY_DOWN;
                if (ddy < -thr) m |= Gba.KEY_UP;
            }
        }
        float ar = l.br * 1.3f;
        if (Math.hypot(x - l.ax, y - l.ay) <= ar) m |= Gba.KEY_A;
        if (Math.hypot(x - l.bx, y - l.by) <= ar) m |= Gba.KEY_B;
        float g = Ui.dp(10);
        if (inflate(l.lb, g).contains(x, y)) m |= Gba.KEY_L;
        if (inflate(l.rb, g).contains(x, y)) m |= Gba.KEY_R;
        if (inflate(l.sel, g).contains(x, y)) m |= Gba.KEY_SELECT;
        if (inflate(l.start, g).contains(x, y)) m |= Gba.KEY_START;
        return m;
    }

    private static RectF inflate(RectF r, float d) {
        return new RectF(r.left - d, r.top - d, r.right + d, r.bottom + d);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        Layout l = layout;
        if (l == null) return true;
        int act = e.getActionMasked();
        if (padHidden && !gamepadHide) {
            padHidden = false;
            redraw();
        }
        if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_POINTER_DOWN) {
            int i = e.getActionIndex();
            float x = e.getX(i), y = e.getY(i);
            float g = Ui.dp(8);
            if (inflate(l.menu, g).contains(x, y)) {
                host.onMenu();
                return true;
            }
            if (inflate(l.ff, g).contains(x, y)) {
                setFast(!fast);
                return true;
            }
        }
        int mask = 0;
        if (act != MotionEvent.ACTION_UP && act != MotionEvent.ACTION_CANCEL) {
            int skip = act == MotionEvent.ACTION_POINTER_UP ? e.getActionIndex() : -1;
            for (int i = 0; i < e.getPointerCount(); i++) {
                if (i != skip && !gamepadHide) mask |= maskAt(l, e.getX(i), e.getY(i));
            }
        }
        int prev = touchMask;
        touchMask = mask;
        if (haptic && (mask & ~prev) != 0) performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        if (paused) redraw();
        return true;
    }

    // ------------------------------------------------------------------ teclado y mando físico

    /** Teclas fijas de respaldo (teclado y botones extra) que valen mientras no estén asignadas a otra acción. */
    private static int fallbackKey(int k) {
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_BUTTON_Y:
            case KeyEvent.KEYCODE_X: return Gba.KEY_A;
            case KeyEvent.KEYCODE_BUTTON_X:
            case KeyEvent.KEYCODE_Z: return Gba.KEY_B;
            case KeyEvent.KEYCODE_A: return Gba.KEY_L;
            case KeyEvent.KEYCODE_S: return Gba.KEY_R;
            case KeyEvent.KEYCODE_ENTER: return Gba.KEY_START;
            case KeyEvent.KEYCODE_DEL:
            case KeyEvent.KEYCODE_SHIFT_RIGHT: return Gba.KEY_SELECT;
            case KeyEvent.KEYCODE_BUTTON_L2:
            case KeyEvent.KEYCODE_TAB: return Controls.FAST;
            default: return 0;
        }
    }

    /** Devuelve true si la tecla del teclado/mando se usó para el juego. */
    boolean onGameKey(int keyCode, boolean down) {
        int act = keymap.action(keyCode);
        if (act == 0) act = fallbackKey(keyCode);
        if (act == 0) return false;
        if (act == Controls.FAST) {
            setFast(down);
            return true;
        }
        if (!padHidden) {
            padHidden = true;
            redraw();
        }
        keyMask = down ? (keyMask | act) : (keyMask & ~act);
        return true;
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent e) {
        if ((e.getSource() & InputDevice.SOURCE_JOYSTICK) == 0 || e.getActionMasked() != MotionEvent.ACTION_MOVE) {
            return super.onGenericMotionEvent(e);
        }
        float x = e.getAxisValue(MotionEvent.AXIS_X) + e.getAxisValue(MotionEvent.AXIS_HAT_X);
        float y = e.getAxisValue(MotionEvent.AXIS_Y) + e.getAxisValue(MotionEvent.AXIS_HAT_Y);
        int m = 0;
        if (x > 0.5f) m |= Gba.KEY_RIGHT;
        if (x < -0.5f) m |= Gba.KEY_LEFT;
        if (y > 0.5f) m |= Gba.KEY_DOWN;
        if (y < -0.5f) m |= Gba.KEY_UP;
        if (m != 0 && !padHidden) {
            padHidden = true;
            redraw();
        }
        joyMask = m;
        return true;
    }
}
