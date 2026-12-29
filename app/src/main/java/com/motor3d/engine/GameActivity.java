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
    private final Input input = new Input();

    protected abstract Scene createScene();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        final Scene scene = createScene();
        scene.assets = getAssets();
        final Hud hud = new Hud(this, scene);
        gl = new GLSurfaceView(this) {
            @Override public boolean onTouchEvent(MotionEvent e) {
                return input.touch(e, getWidth(), hud.radius);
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

    @Override protected void onResume() { super.onResume(); gl.onResume(); }
    @Override protected void onPause() { super.onPause(); input.reset(); gl.onPause(); }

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
            paint.setColor(0xFFFFFFFF);
            paint.setTextSize(radius * 0.4f);
            paint.setShadowLayer(4, 0, 2, 0xAA000000);
            c.drawText(scene.hud, radius * 0.4f, radius * 0.7f, paint);
            paint.clearShadowLayer();
            if (input.originX >= 0) {
                paint.setColor(0x44FFFFFF);
                c.drawCircle(input.originX, input.originY, radius, paint);
                paint.setColor(0xAAFFFFFF);
                c.drawCircle(input.knobX, input.knobY, radius * 0.4f, paint);
            }
        }
    }
}
