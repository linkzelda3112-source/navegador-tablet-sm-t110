package com.safarifoto;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.MediaActionSound;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.FrameLayout;

/** Un recorrido: el carrito avanza solo y tu apuntas y sacas fotos. */
public class RunActivity extends Activity {
    private GLSurfaceView gl;
    private Game game;
    private MediaActionSound sound;
    private boolean ended;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        game = new Game();
        game.listener = new Game.Listener() {
            @Override
            public void finished(final int total, final int photos) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        showResult(total, photos);
                    }
                });
            }
        };
        gl = new GLSurfaceView(this);
        gl.setEGLContextClientVersion(2);
        gl.setEGLConfigChooser(8, 8, 8, 0, 16, 0);
        gl.setRenderer(new Renderer(this, game));
        FrameLayout root = new FrameLayout(this);
        root.addView(gl);
        root.addView(new HudView(this, game));
        setContentView(root);
        try {
            sound = new MediaActionSound();
            sound.load(MediaActionSound.SHUTTER_CLICK);
        } catch (Throwable ignored) {
            sound = null;
        }
        // el click suena cuando el contador de fotos baja
        root.postDelayed(new Runnable() {
            int seen = Game.FILM;

            @Override
            public void run() {
                if (game.film < seen && sound != null) {
                    try {
                        sound.play(MediaActionSound.SHUTTER_CLICK);
                    } catch (Throwable ignored) {
                    }
                }
                seen = game.film;
                if (!ended) gl.postDelayed(this, 80);
            }
        }, 80);
    }

    private void showResult(int total, int photos) {
        if (ended || isFinishing()) return;
        ended = true;
        SharedPreferences sp = getSharedPreferences("safari", MODE_PRIVATE);
        int best = sp.getInt("best", 0);
        boolean record = total > best;
        if (record) sp.edit().putInt("best", total).commit();
        new AlertDialog.Builder(this)
                .setTitle("Safari terminado")
                .setMessage("Fotos: " + photos + "\nPuntos: " + total
                        + (record ? "\n¡Nuevo récord!" : "\nMejor: " + best))
                .setCancelable(false)
                .setPositiveButton("OTRA VEZ", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        startActivity(new Intent(RunActivity.this, RunActivity.class));
                        finish();
                    }
                })
                .setNeutralButton("ÁLBUM", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        startActivity(new Intent(RunActivity.this, AlbumActivity.class));
                        finish();
                    }
                })
                .setNegativeButton("MENÚ", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        finish();
                    }
                })
                .show();
    }

    @Override
    protected void onPause() {
        super.onPause();
        gl.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        gl.onResume();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ended = true;
        if (sound != null) sound.release();
    }
}
