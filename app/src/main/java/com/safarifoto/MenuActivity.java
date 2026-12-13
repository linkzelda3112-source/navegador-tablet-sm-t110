package com.safarifoto;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MenuActivity extends Activity {
    private TextView best;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF8AD6F2, 0xFF58B85F, 0xFF2F7A3A});
        root.setBackgroundDrawable(bg);

        TextView title = new TextView(this);
        title.setText("SAFARI FOTO");
        title.setTextColor(Color.WHITE);
        title.setTextSize(44);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setShadowLayer(6 * dp, 0, 3 * dp, 0xAA000000);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Fotografía criaturas desde tu carrito");
        sub.setTextColor(0xFFF4FFF0);
        sub.setTextSize(18);
        sub.setPadding(0, 0, 0, (int) (20 * dp));
        root.addView(sub);

        root.addView(button("COMENZAR SAFARI", dp, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MenuActivity.this, RunActivity.class));
            }
        }));
        root.addView(button("ÁLBUM", dp, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MenuActivity.this, AlbumActivity.class));
            }
        }));
        root.addView(button("CÓMO SE JUEGA", dp, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(MenuActivity.this)
                        .setTitle("Cómo se juega")
                        .setMessage("El carrito avanza solo. Arrastra el dedo para mirar a los lados y arriba o abajo.\n\n"
                                + "Toca el botón rojo para sacar la foto (tienes 24).\n\n"
                                + "Puntúa más una criatura que sale grande, en el centro y haciendo algo "
                                + "especial: saltando o bailando.\n\n"
                                + "Usa ZOOM para acercarte. Tus fotos se guardan en el álbum.")
                        .setPositiveButton("ENTENDIDO", null)
                        .show();
            }
        }));
        best = new TextView(this);
        best.setTextColor(0xFFFFF3B0);
        best.setTextSize(18);
        best.setPadding(0, (int) (16 * dp), 0, 0);
        root.addView(best);
        setContentView(root);
    }

    private TextView button(String label, float dp, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(Color.WHITE);
        t.setTextSize(20);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFFE0452F);
        g.setCornerRadius(28 * dp);
        t.setBackgroundDrawable(g);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (300 * dp), (int) (54 * dp));
        lp.topMargin = (int) (10 * dp);
        t.setLayoutParams(lp);
        t.setOnClickListener(l);
        return t;
    }

    @Override
    protected void onResume() {
        super.onResume();
        int b = getSharedPreferences("safari", MODE_PRIVATE).getInt("best", 0);
        best.setText(b > 0 ? "Mejor puntaje: " + b : "");
    }
}
