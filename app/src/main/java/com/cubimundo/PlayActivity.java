package com.cubimundo;

import android.app.Activity;
import android.media.AudioManager;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.widget.FrameLayout;

public class PlayActivity extends Activity implements HudView.Actions, Renderer.Listener {
    static final String WORLD = "world";

    private GLSurfaceView gl;
    private HudView hud;
    private Game game;
    private Profile profile;
    private Sfx sfx;
    private int banked;
    private long lastHud;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.fullscreen(this);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        profile = new Profile(this);
        sfx = new Sfx();
        int type = getIntent().getIntExtra(WORLD, World.OBBY);
        game = new Game(type, profile.look());
        if (type == World.BUILD) profile.loadBlocks(game.world.voxels);
        Input input = new Input();
        if (type == World.BUILD) input.camPitch = 0.65f;

        gl = new GLSurfaceView(this);
        gl.setEGLContextClientVersion(2);
        gl.setRenderer(new Renderer(game, input, this));
        hud = new HudView(this, game, input, this);
        FrameLayout root = new FrameLayout(this);
        root.addView(gl);
        root.addView(hud);
        setContentView(root);
    }

    /** Llega desde el hilo de dibujo. */
    @Override
    public void onFrame(final int events) {
        long now = System.currentTimeMillis();
        if (events == 0 && now - lastHud < 100) return;
        lastHud = now;
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                sfx.events(events);
                if ((events & Game.EV_WIN) != 0) {
                    bank();
                    if (game.world.type == World.OBBY) profile.best(game.time);
                }
                hud.invalidate();
            }
        });
    }

    private void bank() {
        if (game.earned > banked) {
            profile.addCoins(game.earned - banked);
            banked = game.earned;
        }
    }

    @Override
    public void exit() { finish(); }

    @Override
    public void again() { recreate(); }

    @Override
    protected void onPause() {
        super.onPause();
        gl.onPause();
        hud.release();
        bank();
        if (game.world.voxels != null) profile.saveBlocks(game.world.voxels);
    }

    @Override
    protected void onResume() {
        super.onResume();
        gl.onResume();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        sfx.release();
    }
}
