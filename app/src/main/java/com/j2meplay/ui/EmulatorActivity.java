package com.j2meplay.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.j2meplay.rt.AudioPlayer;
import com.j2meplay.rt.GameInfo;
import com.j2meplay.rt.GameLog;
import com.j2meplay.rt.GameRuntime;
import com.j2meplay.rt.GameSettings;
import com.j2meplay.rt.Host;
import com.j2meplay.rt.InputRouter;
import java.io.File;
import java.io.FileInputStream;
import java.util.List;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;

/** Pantalla de juego. Corre en el proceso :game para que cada partida empiece limpia. */
public class EmulatorActivity extends Activity implements Host, KeypadView.Listener {
    public static final String EXTRA_ID = "id";

    private GameInfo info;
    private GameSettings settings;
    private GameRuntime runtime;
    private final ScreenLayout layout = new ScreenLayout();
    private final InputRouter router = new InputRouter();
    private FrameLayout root;
    private GameView gameView;
    private KeypadView keypad;
    private FrameLayout nativeHolder;
    private boolean gamePaused;
    private boolean menuOpen;
    private boolean errorShown;
    private boolean everResumed;
    private final int[] hatState = new int[2];
    private int stickMask;

    // ------------------------------------------------------------------ ciclo de vida

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        String id = getIntent().getStringExtra(EXTRA_ID);
        File dir = new File(new File(getFilesDir(), "games"), id == null ? "?" : id);
        info = GameInfo.load(dir);
        if (info == null) { Toast.makeText(this, "Juego no encontrado", Toast.LENGTH_LONG).show(); finish(); return; }
        GameLog.init(info.logFile());
        settings = GameSettings.load(info);
        router.setRepeat(settings.keyRepeat);

        installCrashHandler();
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        applyOrientation();

        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        gameView = new GameView(this, layout, settings);
        keypad = new KeypadView(this, layout, settings);
        keypad.setListener(this);
        nativeHolder = new FrameLayout(this);
        nativeHolder.setVisibility(View.GONE);
        root.addView(gameView, new FrameLayout.LayoutParams(-1, -1));
        root.addView(keypad, new FrameLayout.LayoutParams(-1, -1));
        root.addView(nativeHolder, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        root.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            public void onLayoutChange(View v, int l, int t, int r, int bm, int ol, int ot, int or, int ob) {
                relayout();
            }
        });
        hideSystemBars();

        runtime = new GameRuntime(this, info, settings, this);
        runtime.start(new GameRuntime.ErrorCallback() {
            public void onError(final String message, Throwable t) {
                runOnUiThread(new Runnable() { public void run() { showFatal(message); } });
            }
        });
    }

    private void installCrashHandler() {
        final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread t, Throwable e) {
                GameLog.error("Excepcion no controlada en el hilo " + t.getName(), e);
                if (t.getName().equals("main") || t.getName().startsWith("GameView")) {
                    if (old != null) old.uncaughtException(t, e);
                    return;
                }
                final String msg = GameRuntime.describe(e);
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (!errorShown) {
                            errorShown = true;
                            Toast.makeText(EmulatorActivity.this, "El juego tuvo un error: " + msg
                                    + "\n(Menu > Ver registro)", Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        });
    }

    private void applyOrientation() {
        int o;
        switch (settings.orientation) {
            case GameSettings.ORI_PORTRAIT: o = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT; break;
            case GameSettings.ORI_LANDSCAPE: o = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE; break;
            case GameSettings.ORI_SENSOR: o = ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR; break;
            default:
                o = settings.height >= settings.width ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        : ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
        }
        setRequestedOrientation(o);
    }

    private void hideSystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();
    }

    @Override protected void onResume() {
        super.onResume();
        hideSystemBars();
        if (everResumed && !menuOpen) resumeGame();
        everResumed = true;
    }

    @Override protected void onPause() {
        super.onPause();
        keypad.releaseEverything();
        router.releaseAll();
        pauseGame();
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (isFinishing()) {
            try { if (runtime != null) runtime.destroy(); } catch (Throwable ignored) {}
            Process.killProcess(Process.myPid());
        }
    }

    private void pauseGame() {
        if (gamePaused || runtime == null || !runtime.isStarted()) return;
        gamePaused = true;
        gameView.setPaused(true);
        Display.setForeground(false);
        AudioPlayer.pauseAll();
        runtime.pause();
    }

    private void resumeGame() {
        if (!gamePaused || runtime == null) return;
        gamePaused = false;
        gameView.setPaused(false);
        AudioPlayer.resumeAll();
        Display.setForeground(true);
        runtime.resume();
    }

    private void relayout() {
        if (root == null) return;
        int w = root.getWidth(), h = root.getHeight();
        if (w <= 0 || h <= 0) return;
        layout.compute(w, h, settings.width, settings.height, settings, settings.showKeypad, 0f);
        keypad.relayout();
        gameView.requestFrame();
    }

    // ------------------------------------------------------------------ Host

    @Override public void showDisplayable(final Displayable d) {
        runOnUiThread(new Runnable() { public void run() { applyDisplayable(d); } });
    }

    @Override public void displayableChanged(final Displayable d) {
        runOnUiThread(new Runnable() {
            public void run() { if (Display.getCurrentDisplayable() == d) applyDisplayable(d); }
        });
    }

    private void applyDisplayable(Displayable d) {
        if (d instanceof Canvas) {
            nativeHolder.removeAllViews();
            nativeHolder.setVisibility(View.GONE);
            keypad.setVisibility(View.VISIBLE);
            updateSoftLabels(d);
            gameView.requestFrame();
        } else {
            keypad.releaseEverything();
            router.releaseAll();
            nativeHolder.removeAllViews();
            nativeHolder.addView(NativeScreens.build(this, d), new FrameLayout.LayoutParams(-1, -1));
            nativeHolder.setVisibility(View.VISIBLE);
            keypad.setVisibility(View.GONE);
        }
    }

    @Override public void frameReady() { if (gameView != null) gameView.requestFrame(); }

    @Override public void vibrate(int ms) {
        if (!settings.vibration || ms <= 0) return;
        try {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null) return;
            long d = Math.min(ms, 1500);
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(d, VibrationEffect.DEFAULT_AMPLITUDE));
            else v.vibrate(d);
        } catch (Throwable ignored) {}
    }

    @Override public void exit() { runOnUiThread(new Runnable() { public void run() { finish(); } }); }

    @Override public boolean platformRequest(String url) {
        try {
            if (url == null) return false;
            if (url.startsWith("tel:") || url.startsWith("http://") || url.startsWith("https://")) {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            }
        } catch (Throwable t) { GameLog.error("platformRequest", t); }
        return false;
    }

    @Override public void setFullScreen(boolean full) { /* siempre a pantalla completa */ }

    // ------------------------------------------------------------------ teclado tactil

    @Override public void keyDown(int code) { router.press(code); }
    @Override public void keyUp(int code) { router.release(code); }

    private Command[] pickSoft(Displayable d) {
        List<Command> all = d.getCommandList();
        Command left = null, right = null;
        for (Command c : all) {
            int t = c.getCommandType();
            boolean negative = t == Command.BACK || t == Command.CANCEL || t == Command.EXIT || t == Command.STOP;
            if (negative) { if (right == null) right = c; }
            else if (left == null) left = c;
        }
        for (Command c : all) {
            if (c == left || c == right) continue;
            if (left == null) left = c; else if (right == null) right = c;
        }
        return new Command[]{left, right};
    }

    private boolean commandsActive(Displayable d) {
        return d instanceof Canvas && !Display.isFullScreen() && !d.getCommandList().isEmpty();
    }

    private void updateSoftLabels(Displayable d) {
        if (commandsActive(d)) {
            Command[] c = pickSoft(d);
            keypad.setSoftLabels(c[0] == null ? "" : c[0].getLabel(), c[1] == null ? "" : c[1].getLabel());
        } else keypad.setSoftLabels("", "");
    }

    @Override public void softKey(boolean left, boolean down) {
        Displayable d = Display.getCurrentDisplayable();
        if (d != null && commandsActive(d)) {
            if (down) {
                Command[] c = pickSoft(d);
                Command cmd = left ? c[0] : c[1];
                if (cmd != null) d.fireCommand(cmd);
            }
            return;
        }
        if (down) router.press(left ? -6 : -7); else router.release(left ? -6 : -7);
    }

    @Override public void menu() { showMenu(); }

    @Override public void gameTouch(int type, float x, float y) {
        float gw = layout.game.width(), gh = layout.game.height();
        if (gw <= 0 || gh <= 0) return;
        int gx = Math.max(0, Math.min(settings.width - 1, (int) ((x - layout.game.left) / gw * settings.width)));
        int gy = Math.max(0, Math.min(settings.height - 1, (int) ((y - layout.game.top) / gh * settings.height)));
        Display.dispatchPointer(type, gx, gy);
    }

    // ------------------------------------------------------------------ teclado fisico y mando

    private int mapKey(int kc) {
        switch (kc) {
            case KeyEvent.KEYCODE_DPAD_UP: return -1;
            case KeyEvent.KEYCODE_DPAD_DOWN: return -2;
            case KeyEvent.KEYCODE_DPAD_LEFT: return -3;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return -4;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_SPACE: return -5;
            case KeyEvent.KEYCODE_BUTTON_L1:
            case KeyEvent.KEYCODE_BUTTON_X: return -6;
            case KeyEvent.KEYCODE_BUTTON_R1:
            case KeyEvent.KEYCODE_BUTTON_Y: return -7;
            case KeyEvent.KEYCODE_STAR: return 42;
            case KeyEvent.KEYCODE_POUND: return 35;
            default:
                if (kc >= KeyEvent.KEYCODE_0 && kc <= KeyEvent.KEYCODE_9) return 48 + (kc - KeyEvent.KEYCODE_0);
                if (kc >= KeyEvent.KEYCODE_NUMPAD_0 && kc <= KeyEvent.KEYCODE_NUMPAD_9) return 48 + (kc - KeyEvent.KEYCODE_NUMPAD_0);
                return 0;
        }
    }

    @Override public boolean onKeyDown(int kc, KeyEvent e) {
        if (kc == KeyEvent.KEYCODE_BACK) { e.startTracking(); return true; }
        if (kc == KeyEvent.KEYCODE_BUTTON_START) return true;
        if (nativeHolder.getVisibility() == View.VISIBLE) return super.onKeyDown(kc, e);
        int code = mapKey(kc);
        if (code != 0) {
            if (e.getRepeatCount() == 0) router.press(code);
            return true;
        }
        return super.onKeyDown(kc, e);
    }

    @Override public boolean onKeyUp(int kc, KeyEvent e) {
        if (kc == KeyEvent.KEYCODE_BACK || kc == KeyEvent.KEYCODE_BUTTON_START) {
            if (!e.isCanceled()) showMenu();
            return true;
        }
        int code = mapKey(kc);
        if (code != 0 && nativeHolder.getVisibility() != View.VISIBLE) { router.release(code); return true; }
        return super.onKeyUp(kc, e);
    }

    @Override public boolean onGenericMotionEvent(MotionEvent e) {
        if ((e.getSource() & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                && e.getAction() == MotionEvent.ACTION_MOVE) {
            float hx = e.getAxisValue(MotionEvent.AXIS_HAT_X), hy = e.getAxisValue(MotionEvent.AXIS_HAT_Y);
            float sx = e.getAxisValue(MotionEvent.AXIS_X), sy = e.getAxisValue(MotionEvent.AXIS_Y);
            float x = Math.abs(hx) > 0.5f ? hx : sx, y = Math.abs(hy) > 0.5f ? hy : sy;
            int mask = 0;
            if (y < -0.5f) mask |= 1;
            if (y > 0.5f) mask |= 2;
            if (x < -0.5f) mask |= 4;
            if (x > 0.5f) mask |= 8;
            int[] codes = {-1, -2, -3, -4};
            for (int i = 0; i < 4; i++) {
                boolean was = (stickMask & (1 << i)) != 0, now = (mask & (1 << i)) != 0;
                if (now && !was) router.press(codes[i]);
                else if (!now && was) router.release(codes[i]);
            }
            stickMask = mask;
            return true;
        }
        return super.onGenericMotionEvent(e);
    }

    // ------------------------------------------------------------------ menu en juego

    private void showMenu() {
        if (menuOpen) return;
        menuOpen = true;
        keypad.releaseEverything();
        router.releaseAll();
        pauseGame();
        final String[] items = {
                "Reanudar",
                keypad.isNumpadOpen() ? "Cerrar teclado numerico" : "Abrir teclado numerico",
                settings.showKeypad ? "Ocultar controles en pantalla" : "Mostrar controles en pantalla",
                "Escala: " + scaleName(),
                "Filtro suave: " + (settings.smooth ? "si" : "no"),
                "Sonido: " + (settings.sound ? "si" : "no"),
                "Contador de FPS: " + (settings.showFps ? "si" : "no"),
                "Ver registro de errores",
                "Salir del juego"
        };
        new AlertDialog.Builder(this)
                .setTitle(info.name)
                .setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) { onMenuItem(which); }
                })
                .setOnDismissListener(new DialogInterface.OnDismissListener() {
                    public void onDismiss(DialogInterface d) { closeMenu(); }
                })
                .show();
    }

    private String scaleName() {
        switch (settings.scaleMode) {
            case GameSettings.SCALE_INTEGER: return "entera (nitida)";
            case GameSettings.SCALE_STRETCH: return "estirar";
            default: return "ajustar";
        }
    }

    private boolean keepMenuClosedHandled;

    private void closeMenu() {
        if (!menuOpen) return;
        menuOpen = false;
        if (!keepMenuClosedHandled) resumeGame();
        keepMenuClosedHandled = false;
    }

    private void onMenuItem(int which) {
        switch (which) {
            case 1: keypad.setNumpadOpen(!keypad.isNumpadOpen()); break;
            case 2: settings.showKeypad = !settings.showKeypad; settings.save(); relayout(); break;
            case 3: settings.scaleMode = (settings.scaleMode + 1) % 3; settings.save(); relayout(); break;
            case 4: settings.smooth = !settings.smooth; settings.save(); gameView.requestFrame(); break;
            case 5:
                settings.sound = !settings.sound; settings.save();
                AudioPlayer.applySoundSetting(settings.sound);
                break;
            case 6: settings.showFps = !settings.showFps; settings.save(); break;
            case 7: keepMenuClosedHandled = false; showLog(); break;
            case 8: confirmExit(); break;
            default: break;
        }
    }

    private void confirmExit() {
        keepMenuClosedHandled = true;
        new AlertDialog.Builder(this)
                .setTitle("Salir del juego")
                .setMessage("Se cerrara " + info.name + ". El progreso que el juego guardo se conserva.")
                .setPositiveButton("Salir", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { finish(); }
                })
                .setNegativeButton("Seguir jugando", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { keepMenuClosedHandled = false; resumeGameIfMenuClosed(); }
                })
                .setOnCancelListener(new DialogInterface.OnCancelListener() {
                    public void onCancel(DialogInterface d) { keepMenuClosedHandled = false; resumeGameIfMenuClosed(); }
                })
                .show();
    }

    private void resumeGameIfMenuClosed() { if (!menuOpen) resumeGame(); }

    private String readLogTail() {
        File f = info.logFile();
        if (!f.exists()) return "(el registro esta vacio)";
        try {
            FileInputStream in = new FileInputStream(f);
            try {
                long len = f.length();
                long skip = Math.max(0, len - 6000);
                in.skip(skip);
                byte[] buf = new byte[(int) (len - skip)];
                int n = in.read(buf);
                return new String(buf, 0, Math.max(0, n), "UTF-8");
            } finally { in.close(); }
        } catch (Exception e) { return "No se pudo leer el registro: " + e; }
    }

    private void showLog() {
        final String log = readLogTail();
        ScrollView sv = new ScrollView(this);
        TextView tv = new TextView(this);
        tv.setText(log);
        tv.setTextSize(11);
        tv.setTypeface(android.graphics.Typeface.MONOSPACE);
        tv.setPadding(24, 24, 24, 24);
        tv.setTextIsSelectable(true);
        sv.addView(tv);
        keepMenuClosedHandled = true;
        new AlertDialog.Builder(this)
                .setTitle("Registro")
                .setView(sv)
                .setPositiveButton("Copiar", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("registro", log));
                        Toast.makeText(EmulatorActivity.this, "Copiado", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Cerrar", null)
                .setOnDismissListener(new DialogInterface.OnDismissListener() {
                    public void onDismiss(DialogInterface d) { keepMenuClosedHandled = false; resumeGameIfMenuClosed(); }
                })
                .show();
    }

    private void showFatal(String message) {
        if (isFinishing()) return;
        new AlertDialog.Builder(this)
                .setTitle("No se pudo iniciar el juego")
                .setMessage(message)
                .setPositiveButton("Ver registro", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { showLog(); }
                })
                .setNegativeButton("Salir", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { finish(); }
                })
                .setCancelable(false)
                .show();
    }
}
