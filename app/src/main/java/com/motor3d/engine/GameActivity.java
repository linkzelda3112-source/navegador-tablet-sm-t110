package com.motor3d.engine;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

/** Base de cualquier juego: solo hay que devolver la escena. */
public abstract class GameActivity extends Activity {
    private GLSurfaceView gl;
    private Sound sound;
    private final Input input = new Input();

    protected abstract Scene createScene();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        final Scene scene = createScene();
        scene.assets = getAssets();
        sound = new Sound(getAssets());
        scene.sound = sound;
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        final Hud hud = new Hud(this, scene);
        gl = new GLSurfaceView(this) {
            @Override public boolean onTouchEvent(MotionEvent e) {
                return input.touch(e, getWidth(), getHeight(), hud.radius, scene.buttons.length);
            }
        };
        gl.setEGLContextClientVersion(2);
        gl.setPreserveEGLContextOnPause(true);
        gl.setRenderer(new Renderer3D(scene, input, new Runnable() {
            @Override public void run() { hud.postInvalidate(); }
        }));
        FrameLayout root = new FrameLayout(this);
        root.addView(gl);
        root.addView(hud);
        setContentView(root);
    }

    @Override protected void onResume() { super.onResume(); gl.onResume(); sound.pool.autoResume(); }
    @Override protected void onPause() { super.onPause(); input.reset(); sound.pool.autoPause(); gl.onPause(); }
    @Override protected void onDestroy() { super.onDestroy(); sound.pool.release(); }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) // pantalla completa inmersiva (en Android viejo solo oculta lo que puede)
            getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | 0x00001000);
    }

    private class Hud extends View {
        private final Scene scene;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final float radius;

        Hud(Context c, Scene scene) {
            super(c);
            this.scene = scene;
            radius = 56 * getResources().getDisplayMetrics().density;
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if ((scene.flash >>> 24) != 0) c.drawColor(scene.flash);
            paint.setTextAlign(Paint.Align.LEFT);
            int[] colors = {0xFFE0453B, 0xFFFF9D1F, 0xFF3FA8FF};
            for (int i = 0; i < 3; i++) {
                float v = scene.bars[i];
                if (v < 0) continue;
                float left = i == 2 ? w * 0.55f : radius * 0.4f;
                float top = i == 1 ? radius * 0.7f : radius * 0.3f;
                paint.setColor(0x88000000);
                c.drawRect(left, top, left + w * 0.35f, top + radius * 0.25f, paint);
                paint.setColor(colors[i]);
                c.drawRect(left, top, left + w * 0.35f * Math.min(1, v), top + radius * 0.25f, paint);
            }
            paint.setColor(0xFFFFFFFF);
            paint.setShadowLayer(4, 0, 2, 0xAA000000);
            paint.setTextSize(radius * 0.4f);
            c.drawText(scene.hud, radius * 0.4f, radius * 1.6f, paint);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(radius * 0.6f);
            c.drawText(scene.banner, w / 2f, h * 0.3f, paint);
            paint.clearShadowLayer();
            String[] names = scene.buttons;
            for (int i = 0; i < names.length; i++) {
                float[] p = Input.button(i, w, h, radius);
                paint.setColor((colors[i % 3] & 0x00FFFFFF) | 0x99000000);
                c.drawCircle(p[0], p[1], p[2], paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(radius * 0.32f);
                c.drawText(names[i], p[0], p[1] + radius * 0.11f, paint);
            }
            if (input.originX >= 0) {
                paint.setColor(0x44FFFFFF);
                c.drawCircle(input.originX, input.originY, radius, paint);
                paint.setColor(0xAAFFFFFF);
                c.drawCircle(input.knobX, input.knobY, radius * 0.4f, paint);
            }
        }
    }
}
