package com.cubimundo;

import android.app.Activity;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Personalizar el avatar y comprar sombreros. */
public class AvatarActivity extends Activity {
    private Profile profile;
    private GLSurfaceView gl;
    private final Game.Body body = new Game.Body();
    private Look saved;
    private TextView coins;
    private Button hat;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Ui.fullscreen(this);
        profile = new Profile(this);
        saved = profile.look();
        body.look = profile.look();
        body.ground = true;

        gl = new GLSurfaceView(this);
        gl.setEGLContextClientVersion(2);
        Renderer r = new Renderer(null, null, null);
        r.preview = body;
        gl.setRenderer(r);

        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setPadding(20, 16, 20, 16);
        side.setBackgroundColor(0xFF121A2E);
        coins = new TextView(this);
        coins.setTextColor(0xFFFFE066);
        coins.setTextSize(20);
        side.addView(coins);
        button(side, "Cambiar piel", 0xFFC68642, new View.OnClickListener() {
            public void onClick(View v) {
                body.look.skin = saved.skin = (saved.skin + 1) % Look.SKIN.length;
                profile.save(saved);
            }
        });
        button(side, "Cambiar cara", 0xFF16A085, new View.OnClickListener() {
            public void onClick(View v) {
                body.look.face = saved.face = (saved.face + 1) % Look.FACES;
                profile.save(saved);
            }
        });
        button(side, "Cambiar playera", 0xFF2980B9, new View.OnClickListener() {
            public void onClick(View v) {
                body.look.shirt = saved.shirt = (saved.shirt + 1) % Look.SHIRT.length;
                profile.save(saved);
            }
        });
        button(side, "Cambiar pantalón", 0xFF34495E, new View.OnClickListener() {
            public void onClick(View v) {
                body.look.pants = saved.pants = (saved.pants + 1) % Look.PANTS.length;
                profile.save(saved);
            }
        });
        button(side, "Ver otro sombrero", 0xFF8E44AD, new View.OnClickListener() {
            public void onClick(View v) {
                body.look.hat = (body.look.hat + 1) % Look.HATS.length;
                if (profile.owns(body.look.hat)) {
                    saved.hat = body.look.hat;
                    profile.save(saved);
                }
                refresh();
            }
        });
        hat = button(side, "", 0xFF27AE60, new View.OnClickListener() {
            public void onClick(View v) {
                int h = body.look.hat;
                if (profile.owns(h)) return;
                if (profile.buy(h)) {
                    saved.hat = h;
                    profile.save(saved);
                } else {
                    Toast.makeText(AvatarActivity.this, "Te faltan monedas. ¡Juega para ganar más!",
                            Toast.LENGTH_SHORT).show();
                }
                refresh();
            }
        });
        button(side, "Listo", 0xFF7F8C8D, new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });

        LinearLayout root = new LinearLayout(this);
        root.addView(gl, new LinearLayout.LayoutParams(0, -1, 3));
        root.addView(side, new LinearLayout.LayoutParams(0, -1, 2));
        setContentView(root);
        refresh();
    }

    private Button button(LinearLayout parent, String text, int color, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        Ui.style(b, color);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1);
        lp.topMargin = 6;
        parent.addView(b, lp);
        return b;
    }

    private void refresh() {
        int h = body.look.hat;
        coins.setText(profile.coins() + " monedas");
        hat.setText(profile.owns(h) ? Look.HATS[h] + " (puesto)"
                : "Comprar " + Look.HATS[h] + ": " + Look.HAT_PRICE[h]);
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
}
