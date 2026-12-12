package com.libropdf;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

/** El lector: abre el PDF como un libro de papel. Toca los bordes o desliza para pasar la hoja. */
public class ReaderActivity extends Activity implements BookView.Listener {

    public static final String EXTRA_PATH = "com.libropdf.PATH";
    private static final String[] THEMES = {"Papel", "Blanco", "Noche"};

    private Library lib;
    private BookView book;
    private BookDoc doc;
    private PageSound sound;
    private String key;
    private String title = "";

    private LinearLayout topBar, bottomBar;
    private TextView titleView, pageLabel, themeBtn, modeBtn, soundBtn, loading;
    private SeekBar seek;
    private boolean uiVisible;
    private boolean soundOn;
    private boolean userSeeking;
    private int total;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        lib = new Library(this);
        soundOn = lib.sound();
        sound = new PageSound();
        buildUi();
        openFromIntent();
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#2B190D"));

        book = new BookView(this);
        book.setListener(this);
        book.setTheme(lib.theme());
        book.setForceSingle(lib.singlePage());
        root.addView(book, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        loading = new TextView(this);
        loading.setText("Abriendo libro…");
        loading.setTextColor(Color.parseColor("#F4E3B8"));
        loading.setTextSize(20);
        loading.setTypeface(Ui.SERIF_ITALIC);
        loading.setGravity(Gravity.CENTER);
        root.addView(loading, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Barra de arriba
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(0xE6241208);
        int pd = Ui.dpi(this, 10);
        topBar.setPadding(pd, pd, pd, pd);

        TextView back = Ui.pill(this, "‹ Biblioteca");
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        topBar.addView(back);

        titleView = new TextView(this);
        titleView.setTextColor(Color.parseColor("#F4E3B8"));
        titleView.setTextSize(16);
        titleView.setTypeface(Ui.SERIF_BOLD);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleView.setPadding(Ui.dpi(this, 12), 0, Ui.dpi(this, 8), 0);
        topBar.addView(titleView, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        modeBtn = Ui.pill(this, "");
        modeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                boolean single = !lib.singlePage();
                lib.setSinglePage(single);
                book.setForceSingle(single);
                updateButtons();
            }
        });
        addTopButton(modeBtn);

        themeBtn = Ui.pill(this, "");
        themeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int t = (lib.theme() + 1) % THEMES.length;
                lib.setTheme(t);
                book.setTheme(t);
                updateButtons();
            }
        });
        addTopButton(themeBtn);

        soundBtn = Ui.pill(this, "");
        soundBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                soundOn = !soundOn;
                lib.setSound(soundOn);
                updateButtons();
            }
        });
        addTopButton(soundBtn);

        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        root.addView(topBar, tlp);

        // Barra de abajo
        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER_VERTICAL);
        bottomBar.setBackgroundColor(0xE6241208);
        bottomBar.setPadding(pd + Ui.dpi(this, 4), pd, pd, pd);

        pageLabel = new TextView(this);
        pageLabel.setTextColor(Color.parseColor("#F4E3B8"));
        pageLabel.setTextSize(14);
        pageLabel.setTypeface(Ui.SERIF_ITALIC);
        pageLabel.setMinWidth(Ui.dpi(this, 150));
        bottomBar.addView(pageLabel);

        seek = new SeekBar(this);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (fromUser) pageLabel.setText("Ir a la página " + (progress + 1));
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
                userSeeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                userSeeking = false;
                book.goToPage(s.getProgress());
            }
        });
        bottomBar.addView(seek, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView go = Ui.pill(this, "Ir a…");
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askPage();
            }
        });
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.leftMargin = Ui.dpi(this, 10);
        bottomBar.addView(go, glp);

        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        root.addView(bottomBar, blp);

        setBars(false);
        updateButtons();
        setContentView(root);
    }

    private void addTopButton(TextView t) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = Ui.dpi(this, 8);
        topBar.addView(t, lp);
    }

    private void updateButtons() {
        themeBtn.setText("Hoja: " + THEMES[lib.theme()]);
        soundBtn.setText(soundOn ? "Sonido: sí" : "Sonido: no");
        modeBtn.setText(lib.singlePage() ? "1 página" : "2 páginas");
    }

    private void setBars(boolean show) {
        uiVisible = show;
        int v = show ? View.VISIBLE : View.GONE;
        topBar.setVisibility(v);
        bottomBar.setVisibility(v);
    }

    private void openFromIntent() {
        final String path = getIntent().getStringExtra(EXTRA_PATH);
        final Uri data = getIntent().getData();
        if (path != null) {
            File f = new File(path);
            key = f.getAbsolutePath();
            title = prettyTitle(f.getName());
        } else if (data != null) {
            key = data.toString();
            String seg = data.getLastPathSegment();
            title = prettyTitle(seg != null ? seg : "Libro");
        } else {
            Toast.makeText(this, "No se encontró el libro.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        titleView.setText(title);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final BookDoc d = path != null ? BookDoc.open(ReaderActivity.this, new File(path))
                            : BookDoc.open(ReaderActivity.this, data);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing()) {
                                d.close();
                                return;
                            }
                            doc = d;
                            loading.setVisibility(View.GONE);
                            total = d.pageCount();
                            lib.savePageCount(key, total);
                            seek.setMax(Math.max(0, total - 1));
                            book.setDoc(d, lib.lastPage(key));
                        }
                    });
                } catch (final Throwable t) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(ReaderActivity.this, "No se pudo abrir este PDF.",
                                    Toast.LENGTH_LONG).show();
                            finish();
                        }
                    });
                }
            }
        }, "open-book").start();
    }

    private static String prettyTitle(String name) {
        int dot = name.lastIndexOf('.');
        if (dot > 0) name = name.substring(0, dot);
        return name.replace('_', ' ').replace('-', ' ').trim();
    }

    private void askPage() {
        if (total <= 0) return;
        final EditText et = new EditText(this);
        et.setInputType(InputType.TYPE_CLASS_NUMBER);
        et.setHint("1 – " + total);
        new AlertDialog.Builder(this)
                .setTitle("Ir a la página")
                .setView(et)
                .setPositiveButton("Ir", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        try {
                            int pg = Integer.parseInt(et.getText().toString().trim());
                            book.goToPage(pg - 1);
                        } catch (NumberFormatException ignored) {
                        }
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // ---- BookView.Listener ----

    @Override
    public void onPage(int first, int last, int tot) {
        total = tot;
        if (first == last) pageLabel.setText("Página " + (first + 1) + " de " + tot);
        else pageLabel.setText("Páginas " + (first + 1) + "–" + (last + 1) + " de " + tot);
        if (!userSeeking) seek.setProgress(first);
        if (key != null) lib.saveProgress(key, first, tot);
        updateButtons();
    }

    @Override
    public void onCenterTap() {
        setBars(!uiVisible);
    }

    @Override
    public void onFlip() {
        if (soundOn) sound.play();
    }

    // ---- teclas de volumen: pasan la hoja ----

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            book.next();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            book.prev();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) return true;
        return super.onKeyUp(keyCode, event);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        book.release();
        if (doc != null) doc.close();
        sound.release();
    }
}
