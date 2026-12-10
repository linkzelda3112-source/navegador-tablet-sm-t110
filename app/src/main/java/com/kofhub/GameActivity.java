package com.kofhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.Bundle;
import android.os.Process;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.Toast;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Corre en su propio proceso (:game) para que el nucleo arranque siempre limpio. */
public class GameActivity extends Activity implements SurfaceHolder.Callback {
    private SurfaceView screen;
    private PadView pad;
    private SharedPreferences prefs;
    private Thread thread;
    private volatile boolean running = true, resumed, menuOpen, surfaceReady;
    private volatile boolean stretch, smooth;
    private volatile int saveSlot, loadSlot;
    private String game;

    private final List<Integer> gamepads = new ArrayList<>();
    private final int[] keys = new int[2], axes = new int[2];
    private volatile int pad1, pad2;
    private final java.util.concurrent.atomic.AtomicInteger tap1 = new java.util.concurrent.atomic.AtomicInteger(),
            tap2 = new java.util.concurrent.atomic.AtomicInteger();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        game = getIntent().getStringExtra("game");
        prefs = getSharedPreferences("kof", MODE_PRIVATE);
        stretch = prefs.getBoolean("stretch", false);
        smooth = prefs.getBoolean("smooth", false);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        screen = new SurfaceView(this);
        screen.getHolder().addCallback(this);
        pad = new PadView(this, this::showMenu);
        root.addView(screen);
        root.addView(pad);
        setContentView(root);

        thread = new Thread(this::emulate, "emulador");
        thread.start();
    }

    private File dir(String name) {
        File f = new File(getFilesDir(), name);
        f.mkdirs();
        return f;
    }

    private void toast(final String text) {
        runOnUiThread(() -> Toast.makeText(this, text, Toast.LENGTH_SHORT).show());
    }

    private void emulate() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
        File saves = dir("saves");
        new File(saves, "fbneo").mkdirs();
        boolean ok = Core.load("libfbneo.so", new File(dir("roms"), game + ".zip").getPath(),
                dir("system").getPath(), saves.getPath(),
                prefs.getBoolean("console", false) ? "AES_EUR" : "DIPSWITCH");
        if (!ok) {
            toast("No se pudo cargar el juego. Revisa los archivos.");
            runOnUiThread(this::finish);
            return;
        }

        int rate = (int) Math.round(Core.sampleRate());
        int min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
        AudioTrack track = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                .setBufferSizeInBytes(Math.max(min, rate / 10 * 4))
                .build();
        track.play();

        short[] audio = new short[16384];
        Bitmap bitmap = null;
        Paint paint = new Paint();
        RectF dst = new RectF();
        long next = System.nanoTime();

        while (running) {
            if (!resumed || menuOpen) {
                try { Thread.sleep(30); } catch (InterruptedException e) { break; }
                next = System.nanoTime();
                continue;
            }
            if (saveSlot > 0) {
                toast(Core.saveState(slot(saveSlot)) ? "Estado guardado" : "No se pudo guardar");
                saveSlot = 0;
            }
            if (loadSlot > 0) {
                toast(Core.loadState(slot(loadSlot)) ? "Estado cargado" : "Ranura vacía o incompatible");
                loadSlot = 0;
            }

            int n = Core.run(pad.read() | pad1 | tap1.getAndSet(0), pad2 | tap2.getAndSet(0), audio);

            int size = Core.size(), w = size >> 16, h = size & 0xFFFF;
            if (bitmap == null || bitmap.getWidth() != w || bitmap.getHeight() != h)
                bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Core.draw(bitmap);
            if (surfaceReady) draw(bitmap, paint, dst);

            // El sonido marca el ritmo; el reloj evita ir acelerado si el audio no bloquea
            if (n > 0) track.write(audio, 0, n);
            next += (long) (1e9 / Core.fps());
            long wait = next - System.nanoTime();
            if (wait > 25_000_000L) {
                try { Thread.sleep((wait - 25_000_000L) / 1_000_000L); } catch (InterruptedException e) { break; }
            } else if (wait < -100_000_000L) {
                next = System.nanoTime();
            }
        }
        track.release();
        Core.unload();
    }

    private void draw(Bitmap bitmap, Paint paint, RectF dst) {
        SurfaceHolder holder = screen.getHolder();
        Canvas canvas;
        try { canvas = holder.lockHardwareCanvas(); } catch (RuntimeException e) { return; }
        if (canvas == null) return;
        float cw = canvas.getWidth(), ch = canvas.getHeight();
        float w = cw, h = ch;
        if (!stretch) {
            float aspect = Core.aspect();
            if (cw / ch > aspect) w = ch * aspect; else h = cw / aspect;
        }
        dst.set((cw - w) / 2, (ch - h) / 2, (cw + w) / 2, (ch + h) / 2);
        paint.setFilterBitmap(smooth);
        canvas.drawColor(0xFF000000);
        canvas.drawBitmap(bitmap, null, dst, paint);
        holder.unlockCanvasAndPost(canvas);
    }

    private String slot(int n) {
        return new File(dir("saves"), game + "_" + n + ".state").getPath();
    }

    private void showMenu() {
        if (menuOpen || isFinishing()) return;
        menuOpen = true;
        String[] items = {
            "Continuar",
            "Guardar estado 1", "Guardar estado 2", "Guardar estado 3",
            "Cargar estado 1", "Cargar estado 2", "Cargar estado 3",
            stretch ? "Pantalla: estirada (cambiar)" : "Pantalla: original 4:3 (cambiar)",
            smooth ? "Imagen: suave (cambiar)" : "Imagen: píxel nítido (cambiar)",
            "Salir del juego",
        };
        new AlertDialog.Builder(this)
                .setTitle("Pausa")
                .setItems(items, (d, i) -> {
                    if (i >= 1 && i <= 3) saveSlot = i;
                    else if (i >= 4 && i <= 6) loadSlot = i - 3;
                    else if (i == 7) prefs.edit().putBoolean("stretch", stretch = !stretch).apply();
                    else if (i == 8) prefs.edit().putBoolean("smooth", smooth = !smooth).apply();
                    else if (i == 9) finish();
                })
                .setOnDismissListener(d -> {
                    menuOpen = false;
                    hideBars();
                })
                .show();
    }

    // ---------- Mando físico (hasta 2 jugadores) ----------

    private int player(int device) {
        if (!gamepads.contains(device)) gamepads.add(device);
        return Math.min(gamepads.indexOf(device), 1);
    }

    private static int map(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_BUTTON_X: return Core.A;
            case KeyEvent.KEYCODE_BUTTON_A: return Core.B;
            case KeyEvent.KEYCODE_BUTTON_Y: return Core.C;
            case KeyEvent.KEYCODE_BUTTON_B: return Core.D;
            case KeyEvent.KEYCODE_BUTTON_L1: return Core.A | Core.B;
            case KeyEvent.KEYCODE_BUTTON_R1: return Core.C | Core.D;
            case KeyEvent.KEYCODE_BUTTON_R2: return Core.A | Core.B | Core.C;
            case KeyEvent.KEYCODE_BUTTON_L2: return Core.B | Core.C | Core.D;
            case KeyEvent.KEYCODE_BUTTON_START: return Core.START;
            case KeyEvent.KEYCODE_BUTTON_SELECT: return Core.COIN;
            case KeyEvent.KEYCODE_DPAD_UP: return Core.UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return Core.DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT: return Core.LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return Core.RIGHT;
            default: return 0;
        }
    }

    private void publish(int p, int fresh) {
        if (p == 0) {
            pad1 = keys[0] | axes[0];
            tap1.getAndUpdate(v -> v | fresh);
        } else {
            pad2 = keys[1] | axes[1];
            tap2.getAndUpdate(v -> v | fresh);
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (e.getAction() == KeyEvent.ACTION_UP) showMenu();
            return true;
        }
        int bit = map(e.getKeyCode());
        if (bit == 0 || menuOpen) return super.dispatchKeyEvent(e);
        int p = player(e.getDeviceId());
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        if (down) keys[p] |= bit; else keys[p] &= ~bit;
        publish(p, down ? bit : 0);
        pad.release();
        pad.setVisibility(View.INVISIBLE);
        return true;
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (!e.isFromSource(InputDevice.SOURCE_JOYSTICK) || menuOpen) return super.dispatchGenericMotionEvent(e);
        float x = e.getAxisValue(MotionEvent.AXIS_X) + e.getAxisValue(MotionEvent.AXIS_HAT_X);
        float y = e.getAxisValue(MotionEvent.AXIS_Y) + e.getAxisValue(MotionEvent.AXIS_HAT_Y);
        int mask = (x < -.5f ? Core.LEFT : 0) | (x > .5f ? Core.RIGHT : 0)
                | (y < -.5f ? Core.UP : 0) | (y > .5f ? Core.DOWN : 0);
        if (e.getAxisValue(MotionEvent.AXIS_RTRIGGER) > .5f) mask |= Core.A | Core.B | Core.C;
        if (e.getAxisValue(MotionEvent.AXIS_LTRIGGER) > .5f) mask |= Core.B | Core.C | Core.D;
        int p = player(e.getDeviceId());
        int fresh = mask & ~axes[p];
        axes[p] = mask;
        publish(p, fresh);
        if (mask != 0) pad.setVisibility(View.INVISIBLE);
        return true;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        if (pad.getVisibility() != View.VISIBLE) {
            pad.setVisibility(View.VISIBLE);
            return true;
        }
        return super.dispatchTouchEvent(e);
    }

    // ---------- Ciclo de vida ----------

    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) hideBars();
    }

    @Override protected void onResume() { super.onResume(); resumed = true; }

    @Override protected void onPause() {
        resumed = false;
        pad.release();
        keys[0] = keys[1] = axes[0] = axes[1] = 0;
        pad1 = pad2 = 0;
        super.onPause();
    }

    @Override protected void onDestroy() {
        running = false;
        try { thread.join(3000); } catch (InterruptedException ignored) { }
        super.onDestroy();
        Process.killProcess(Process.myPid());
    }

    @Override public void surfaceCreated(SurfaceHolder h) { surfaceReady = true; }
    @Override public void surfaceChanged(SurfaceHolder h, int f, int w, int ht) { }
    @Override public void surfaceDestroyed(SurfaceHolder h) { surfaceReady = false; }
}
