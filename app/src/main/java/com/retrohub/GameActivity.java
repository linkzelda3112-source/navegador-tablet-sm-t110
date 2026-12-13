package com.retrohub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Bundle;
import android.os.Process;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.text.DateFormat;
import java.util.Date;

/** Corre en su propio proceso (:game) para que el nucleo arranque limpio en cada juego. */
public class GameActivity extends Activity implements SurfaceHolder.Callback {

    private SurfaceView screen;
    private PadView pad;
    private TextView status;
    private FrameLayout root;
    private AlertDialog shown;
    private Settings settings;
    private Thread thread;

    private volatile boolean running = true, resumed, surfaceReady, destroyed;
    private volatile int dialogs;                 // dialogos abiertos: el juego se pausa
    private volatile int saveSlot, loadSlot;
    private volatile boolean resetReq;
    private volatile boolean smooth;
    private volatile int screenMode;
    private volatile float volume = 1f;
    private volatile int keys, axes;

    private String rom, title, id, coreLib;
    private int system;
    private volatile long cfg;                    // ultima disposicion de la pantalla aplicada
    private final Paint paint = new Paint();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        rom = getIntent().getStringExtra("rom");
        title = getIntent().getStringExtra("title");
        id = getIntent().getStringExtra("id");
        system = getIntent().getIntExtra("system", Game.SNES);
        coreLib = getIntent().getStringExtra("core");
        settings = new Settings(this);

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        screen = new SurfaceView(this);
        screen.getHolder().addCallback(this);
        screen.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) pad.setVisibility(View.VISIBLE);
                return false;
            }
        });
        pad = newPad();
        root.addView(screen, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(pad, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        status = new TextView(this);
        status.setText("Cargando " + title + "…");
        status.setTextColor(Color.WHITE);
        status.setTextSize(20);
        status.setGravity(Gravity.CENTER);
        root.addView(status, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        setContentView(root);
        applySettings();
        hideBars();

        thread = new Thread(new Runnable() {
            @Override
            public void run() {
                emulate();
            }
        }, "emulador");
        thread.start();
    }

    private PadView newPad() {
        return new PadView(this, system, new Runnable() {
            @Override
            public void run() {
                showMenu();
            }
        });
    }

    private void applySettings() {
        screenMode = settings.screen();
        smooth = settings.smooth();
        cfg = 0;
        volume = settings.volume() / 4f;
        pad.apply(settings);
    }

    private void hideBars() {
        // pantalla completa: sin barra de estado ni de navegacion (0x1706 = inmersivo, Android 4.4+)
        getWindow().getDecorView().setSystemUiVisibility(0x1706);
    }

    private File dir(String name) {
        File f = new File(getFilesDir(), name);
        f.mkdirs();
        return f;
    }

    private String slotPath(int n) {
        return new File(dir("saves"), id + "_" + n + ".state").getPath();
    }

    private void toast(final String text) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(GameActivity.this, text, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void fail(final String text) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (isFinishing()) return;
                status.setVisibility(View.GONE);
                new AlertDialog.Builder(GameActivity.this)
                        .setTitle("No se pudo abrir el juego")
                        .setMessage(text)
                        .setCancelable(false)
                        .setPositiveButton("SALIR", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                finish();
                            }
                        })
                        .show();
            }
        });
    }

    // ---------- el emulador ----------

    private void emulate() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
        String lib = coreLib != null ? coreLib
                : (system == Game.SNES ? "libsnes9x.so" : system == Game.NEO ? "libfbneo.so" : "libvba.so");
        String dirLib = getApplicationInfo().nativeLibraryDir + "/";
        File saves = dir("saves");
        dir("saves/fbneo");
        int skip = settings.frameskip();   // 0 no, 1 automatico, 2 fuerte
        // opciones del nucleo (se leen cuando el nucleo las pide al cargar)
        Core.option("gpsp_frameskip", skip == 0 ? "disabled" : skip == 1 ? "auto" : "fixed_interval");
        Core.option("gpsp_frameskip_interval", "1");
        Core.option("snes9x_2005_frameskip", skip == 0 ? "disabled" : "auto");
        Core.option("fbneo-neogeo-mode", "DIPSWITCH");
        Core.option("fbneo-samplerate", "44100");
        Core.option("fbneo-frameskip-type", skip == 0 ? "disabled" : "Auto");
        final File guard = new File(getFilesDir(), "gpsp_try");
        if (lib.equals("libgpsp.so")) {
            try {
                guard.createNewFile();
            } catch (Exception ignored) {
            }
        }
        boolean ok = Core.load(dirLib + lib, rom, dir("system").getPath(), saves.getPath());
        if (!ok && lib.equals("libgpsp.so")) {
            Core.unload();
            ok = Core.load(dirLib + "libvba.so", rom, dir("system").getPath(), saves.getPath());
        }
        if (!ok) {
            guard.delete();
            String log = Core.log();
            fail("El núcleo no pudo abrir este archivo.\n\n" + (log == null ? "" : log));
            return;
        }
        final String ram = new File(saves, id + ".srm").getPath();
        Core.loadRam(ram);
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                status.setVisibility(View.GONE);
            }
        });

        int rate = (int) Math.round(Core.sampleRate());
        int min = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT);
        int bufBytes = Math.max(min * 2, rate / 6 * 4);        // ~160 ms de audio
        AudioTrack track = new AudioTrack(AudioManager.STREAM_MUSIC, rate, AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT, bufBytes, AudioTrack.MODE_STREAM);
        track.play();

        final int bufFrames = bufBytes / 4;
        long written = 0;
        short[] audio = new short[16384];
        Bitmap bitmap = null;
        RectF dst = new RectF();
        final long frameNs = (long) (1e9 / Core.fps());
        long next = System.nanoTime();
        long lastRam = next;
        long started = next;
        float applied = -1f;
        boolean idle = false;
        int skipped = 0;
        long t0 = System.nanoTime();

        while (running) {
            if (saveSlot > 0) {
                int s = saveSlot;
                saveSlot = 0;
                toast(Core.saveState(slotPath(s)) ? "Partida guardada en la ranura " + s : "No se pudo guardar");
            }
            if (loadSlot > 0) {
                int s = loadSlot;
                loadSlot = 0;
                toast(Core.loadState(slotPath(s)) ? "Partida cargada" : "Esa ranura está vacía");
            }
            if (resetReq) {
                resetReq = false;
                Core.reset();
            }
            if (!resumed || dialogs > 0) {
                if (!idle) {
                    idle = true;
                    track.pause();
                    track.flush();
                    written = 0;
                    Core.saveRam(ram);            // por si se cierra la app estando en pausa
                }
                try {
                    Thread.sleep(40);
                } catch (InterruptedException e) {
                    break;
                }
                next = System.nanoTime();
                continue;
            }
            if (idle) {
                idle = false;
                track.play();
                written = 0;
                t0 = System.nanoTime();
                next = System.nanoTime();
            }

            // estado del buffer de audio: el nucleo se salta cuadros si va por debajo
            long consumed = (System.nanoTime() - t0) * rate / 1000000000L;
            long filled = written - consumed;
            boolean under = false;
            if (filled < 0) {
                t0 += filled * -1000000000L / rate;       // se vacio: el reloj se reajusta
                filled = 0;
                under = true;
            }
            if (filled > bufFrames) filled = bufFrames;
            Core.buffer((int) (filled * 100 / bufFrames), under);

            int n = Core.run(pad.read() | keys | axes, audio);
            if (applied != volume) {
                applied = volume;
                track.setStereoVolume(applied, applied);
            }

            int size = Core.size(), w = size >> 16, h = size & 0xFFFF;
            if (w > 0 && h > 0) {
                if (bitmap == null || bitmap.getWidth() != w || bitmap.getHeight() != h)
                    bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                // si vamos atrasados no se dibuja cada cuadro, pero al menos uno de cada 4 (si no, pantalla negra)
                boolean late = next - System.nanoTime() < -frameNs;
                if (surfaceReady && (!late || ++skipped >= 4)) {
                    skipped = 0;
                    Core.draw(bitmap);
                    draw(bitmap, dst);
                }
            }

            // el sonido marca el ritmo; el reloj evita ir acelerado si el audio no bloquea
            if (n > 0) {
                track.write(audio, 0, n);
                written += n / 2;
            }
            next += frameNs;
            long wait = next - System.nanoTime();
            if (wait > 25000000L) {
                try {
                    Thread.sleep((wait - 25000000L) / 1000000L);
                } catch (InterruptedException e) {
                    break;
                }
            } else if (wait < -100000000L) {
                next = System.nanoTime();
            }
            if (System.nanoTime() - started > 6000000000L && guard.exists()) guard.delete();   // arranco bien
            if (System.nanoTime() - lastRam > 20000000000L) {
                lastRam = System.nanoTime();
                Core.saveRam(ram);
            }
        }
        Core.saveRam(ram);
        Core.unload();
        guard.delete();
        try {
            track.stop();
        } catch (Exception ignored) {
        }
        track.release();
        if (destroyed) Process.killProcess(Process.myPid());
    }

    private void draw(Bitmap bitmap, RectF dst) {
        SurfaceHolder holder = screen.getHolder();
        Canvas canvas = null;
        try {
            canvas = holder.lockCanvas();
            if (canvas == null) return;
            float cw = canvas.getWidth(), ch = canvas.getHeight();
            float w = cw, h = ch;
            int mode = screenMode;
            boolean gpu = smooth;
            long key = ((long) bitmap.getWidth() << 44) | ((long) bitmap.getHeight() << 28)
                    | ((long) (Core.aspect() * 1000) << 8) | (mode << 2) | (gpu ? 1 : 0) | 2;
            if (key != cfg) {
                cfg = key;
                layoutScreen(bitmap.getWidth(), bitmap.getHeight(), Core.aspect(), mode, gpu);
            }
            if (gpu) {
                // la GPU escala la imagen: aqui solo se copia el cuadro tal cual
                dst.set(0, 0, cw, ch);
                paint.setFilterBitmap(false);
                canvas.drawBitmap(bitmap, null, dst, paint);
                return;
            }
            if (mode != 1) {
                float aspect = Core.aspect();
                if (cw / ch > aspect) w = ch * aspect; else h = cw / aspect;
            }
            if (mode == 2) {
                int k = Math.max(1, (int) Math.min(cw / bitmap.getWidth(), ch / bitmap.getHeight()));
                w = bitmap.getWidth() * k;
                h = bitmap.getHeight() * k;
            }
            dst.set((cw - w) / 2, (ch - h) / 2, (cw + w) / 2, (ch + h) / 2);
            paint.setFilterBitmap(smooth);
            canvas.drawColor(Color.BLACK);
            canvas.drawBitmap(bitmap, null, dst, paint);
        } catch (RuntimeException ignored) {
        } finally {
            if (canvas != null) {
                try {
                    holder.unlockCanvasAndPost(canvas);
                } catch (RuntimeException ignored) {
                }
            }
        }
    }

    /** Con escalado por GPU la superficie mide lo que el juego, y la pantalla la estira al tamano final. */
    private void layoutScreen(final int w, final int h, final float aspect, final int mode, final boolean gpu) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                int rw = root.getWidth(), rh = root.getHeight();
                if (rw == 0 || rh == 0) {
                    cfg = 0;
                    return;
                }
                FrameLayout.LayoutParams lp;
                if (!gpu) {
                    screen.getHolder().setSizeFromLayout();
                    lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT);
                } else {
                    float fw = rw, fh = rh;
                    if (mode != 1) {
                        if ((float) rw / rh > aspect) fw = rh * aspect; else fh = rw / aspect;
                    }
                    if (mode == 2) {
                        int k = Math.max(1, (int) Math.min((float) rw / w, (float) rh / h));
                        fw = w * k;
                        fh = h * k;
                    }
                    screen.getHolder().setFixedSize(w, h);
                    lp = new FrameLayout.LayoutParams((int) fw, (int) fh, Gravity.CENTER);
                }
                screen.setLayoutParams(lp);
            }
        });
    }

    // ---------- menu ----------

    private void open(AlertDialog.Builder b) {
        dialogs++;
        pad.release();
        AlertDialog d = b.create();
        shown = d;
        d.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface x) {
                dialogs--;
                hideBars();
            }
        });
        d.show();
    }

    private void again() {
        screen.post(new Runnable() {
            @Override
            public void run() {
                showMenu();
            }
        });
    }

    private void showMenu() {
        if (dialogs > 0 || isFinishing()) return;
        final String[] items = {
                "CONTINUAR",
                "GUARDAR PARTIDA…",
                "CARGAR PARTIDA…",
                "REINICIAR JUEGO",
                "PANTALLA: " + Settings.SCREEN[settings.screen()],
                "ESCALADO POR GPU: " + (settings.smooth() ? "SÍ" : "NO"),
                "VOLUMEN: " + Settings.VOLUME[settings.volume()],
                "BOTONES: " + Settings.SIZE[settings.size()],
                "SALIR AL MENÚ",
        };
        open(new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        switch (which) {
                            case 1: slots(true); break;
                            case 2: slots(false); break;
                            case 3: resetReq = true; break;
                            case 4: settings.cycleScreen(); applySettings(); again(); break;
                            case 5: settings.toggleSmooth(); applySettings(); again(); break;
                            case 6: settings.cycleVolume(); applySettings(); again(); break;
                            case 7: settings.cycleSize(); applySettings(); again(); break;
                            case 8: finish(); break;
                            default: break;
                        }
                    }
                }));
    }

    private void slots(final boolean save) {
        final String[] items = new String[3];
        for (int i = 0; i < 3; i++) {
            File f = new File(slotPath(i + 1));
            items[i] = "RANURA " + (i + 1) + (f.exists()
                    ? "  ·  " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                    .format(new Date(f.lastModified())) : "  ·  vacía");
        }
        screen.post(new Runnable() {
            @Override
            public void run() {
                open(new AlertDialog.Builder(GameActivity.this)
                        .setTitle(save ? "Guardar en" : "Cargar de")
                        .setItems(items, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                if (save) saveSlot = which + 1; else loadSlot = which + 1;
                            }
                        })
                        .setNegativeButton("CANCELAR", null));
            }
        });
    }

    // ---------- teclas y mando ----------

    private static int bitFor(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP: return Core.UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return Core.DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT: return Core.LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return Core.RIGHT;
            case KeyEvent.KEYCODE_BUTTON_A: case KeyEvent.KEYCODE_Z: return Core.B;
            case KeyEvent.KEYCODE_BUTTON_B: case KeyEvent.KEYCODE_X: return Core.A;
            case KeyEvent.KEYCODE_BUTTON_X: case KeyEvent.KEYCODE_A: return Core.Y;
            case KeyEvent.KEYCODE_BUTTON_Y: case KeyEvent.KEYCODE_S: return Core.X;
            case KeyEvent.KEYCODE_BUTTON_L1: case KeyEvent.KEYCODE_BUTTON_L2: case KeyEvent.KEYCODE_Q: return Core.L;
            case KeyEvent.KEYCODE_BUTTON_R1: case KeyEvent.KEYCODE_BUTTON_R2: case KeyEvent.KEYCODE_W: return Core.R;
            case KeyEvent.KEYCODE_BUTTON_SELECT: case KeyEvent.KEYCODE_SHIFT_RIGHT: return Core.SELECT;
            case KeyEvent.KEYCODE_BUTTON_START: case KeyEvent.KEYCODE_ENTER: return Core.START;
            default: return 0;
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_MENU) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) showMenu();
            return true;
        }
        int bit = bitFor(code);
        if (bit == 0 || dialogs > 0) return super.dispatchKeyEvent(e);
        if (e.getAction() == KeyEvent.ACTION_DOWN) keys |= bit;
        else if (e.getAction() == KeyEvent.ACTION_UP) keys &= ~bit;
        if ((e.getSource() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD) {
            // con un mando de verdad conectado se ocultan los botones en pantalla
            pad.setVisibility(View.GONE);
        }
        return true;
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if ((e.getSource() & InputDevice.SOURCE_JOYSTICK) != 0 && e.getAction() == MotionEvent.ACTION_MOVE) {
            float x = e.getAxisValue(MotionEvent.AXIS_HAT_X), y = e.getAxisValue(MotionEvent.AXIS_HAT_Y);
            if (x == 0 && y == 0) {
                x = e.getAxisValue(MotionEvent.AXIS_X);
                y = e.getAxisValue(MotionEvent.AXIS_Y);
            }
            int a = 0;
            if (x < -.5f) a |= Core.LEFT;
            if (x > .5f) a |= Core.RIGHT;
            if (y < -.5f) a |= Core.UP;
            if (y > .5f) a |= Core.DOWN;
            axes = a;
            return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }

    // ---------- ciclo de vida ----------

    /**
     * Si con el launcher (Inicio) eliges otro juego mientras este sigue en segundo plano, se cambia
     * de juego aqui mismo: se detiene el actual (guardando su partida del cartucho) y arranca el nuevo.
     */
    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        String nid = i.getStringExtra("id");
        if (nid == null || nid.equals(id)) return;
        setIntent(i);
        if (shown != null) {
            try {
                shown.dismiss();
            } catch (Exception ignored) {
            }
        }
        running = false;
        try {
            thread.join(4000);
        } catch (InterruptedException ignored) {
        }
        rom = i.getStringExtra("rom");
        title = i.getStringExtra("title");
        id = nid;
        system = i.getIntExtra("system", Game.SNES);
        coreLib = i.getStringExtra("core");
        cfg = 0;
        keys = 0;
        axes = 0;
        saveSlot = 0;
        loadSlot = 0;
        resetReq = false;
        root.removeView(pad);
        pad = newPad();
        root.addView(pad, 1, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        applySettings();
        status.setText("Cargando " + title + "…");
        status.setVisibility(View.VISIBLE);
        running = true;
        thread = new Thread(new Runnable() {
            @Override
            public void run() {
                emulate();
            }
        }, "emulador");
        thread.start();
    }

    @Override
    public void surfaceCreated(SurfaceHolder h) {
        surfaceReady = true;
    }

    @Override
    public void surfaceChanged(SurfaceHolder h, int f, int w, int ht) {
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder h) {
        surfaceReady = false;
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        hideBars();
    }

    @Override
    protected void onPause() {
        resumed = false;
        pad.release();
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideBars();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        destroyed = true;
        running = false;
        // el proceso :game se cierra del todo para que el siguiente juego arranque limpio
        if (!thread.isAlive()) Process.killProcess(Process.myPid());
    }
}
