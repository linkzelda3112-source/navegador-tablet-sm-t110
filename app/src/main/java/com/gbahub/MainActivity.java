package com.gbahub;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.text.InputType;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** El hub: biblioteca de juegos, "Continuar", importación de ROM y ajustes. */
public final class MainActivity extends Activity {
    private static final int REQ_ROMS = 1, REQ_FOLDER = 2, REQ_IMPORT_SAV = 3, REQ_EXPORT_SAV = 4, REQ_COVER = 5;

    private LinearLayout content;
    private ScrollView scroll;
    private Library.Game pending; // juego al que se aplica el guardado que se importa/exporta

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);

        FrameLayout root = new FrameLayout(this);
        root.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF1A1240, Ui.BG, 0xFF080612}));
        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            @SuppressWarnings("deprecation") int l = ins.getSystemWindowInsetLeft();
            @SuppressWarnings("deprecation") int t = ins.getSystemWindowInsetTop();
            @SuppressWarnings("deprecation") int r = ins.getSystemWindowInsetRight();
            @SuppressWarnings("deprecation") int bt = ins.getSystemWindowInsetBottom();
            v.setPadding(l, t, r, bt);
            return ins;
        });
        setContentView(root);
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    // ------------------------------------------------------------------ pantalla principal

    private void refresh() {
        int scrollY = scroll.getScrollY();
        content.removeAllViews();
        List<Library.Game> games = Library.list(this);
        int pad = Ui.dp(20);
        content.setPadding(pad, Ui.dp(24), pad, Ui.dp(32));

        // cabecera
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(Ui.text(this, "GBA Hub", 32, Ui.TEXT, true));
        TextView sub = Ui.text(this, games.isEmpty() ? "Tu biblioteca está vacía"
                : games.size() + (games.size() == 1 ? " juego" : " juegos") + " en tu biblioteca", 14, Ui.MUTED, false);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.topMargin = Ui.dp(6);
        titles.addView(sub, sl);
        head.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView cfg = Ui.button(this, "Ajustes", false, v -> showSettings());
        cfg.setPadding(Ui.dp(16), Ui.dp(10), Ui.dp(16), Ui.dp(10));
        head.addView(cfg);
        content.addView(head);

        // acciones
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        al.rightMargin = Ui.dp(5);
        actions.addView(Ui.button(this, "+ Agregar ROMs", true, v -> pickRoms()), al);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bl.leftMargin = Ui.dp(5);
        actions.addView(Ui.button(this, "Desde carpeta", false, v -> pickFolder()), bl);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ap.topMargin = Ui.dp(20);
        content.addView(actions, ap);

        boolean missing = false;
        for (Library.Game x : games) if (!Library.coverFile(this, x.id).exists()) missing = true;
        if (missing) {
            TextView covers = Ui.button(this, "Buscar carátulas en internet", false, v -> autoCovers());
            LinearLayout.LayoutParams cvl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cvl.topMargin = Ui.dp(10);
            content.addView(covers, cvl);
        }

        if (games.isEmpty()) {
            addEmptyState();
        } else {
            Library.Game recent = games.get(0).last > 0 ? games.get(0) : null;
            if (recent != null) addHero(recent);
            addGrid(games);
        }
        scroll.post(() -> scroll.scrollTo(0, scrollY));
    }

    private void addEmptyState() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Ui.dp(22), Ui.dp(22), Ui.dp(22), Ui.dp(22));
        card.setBackground(Ui.round(Ui.SURFACE, 24));
        card.addView(Ui.text(this, "Empieza tu colección", 20, Ui.TEXT, true));
        TextView d = Ui.text(this, "Toca «Agregar ROMs» y elige tus archivos .gba (o .zip). También puedes importar una carpeta entera. "
                + "Usa solo copias de juegos que tengas legalmente.\n\nLa partida se guarda sola, igual que en el cartucho, "
                + "y puedes hacer estados guardados en cualquier momento.", 14, Ui.MUTED, false);
        d.setLineSpacing(Ui.dp(3), 1f);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dl.topMargin = Ui.dp(10);
        card.addView(d, dl);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tl.topMargin = Ui.dp(18);
        card.addView(Ui.button(this, "Probar con la ROM de autotest", false, v -> {
            if (Library.importAsset(this, "autotest.gba", "Autotest del emulador")) refresh();
        }), tl);
        TextView hint = Ui.text(this, "Si la pantalla se pone verde, la CPU, la memoria y las interrupciones funcionan bien.", 12, Ui.MUTED, false);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hl.topMargin = Ui.dp(10);
        card.addView(hint, hl);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cl.topMargin = Ui.dp(24);
        content.addView(card, cl);
    }

    private void addHero(Library.Game g) {
        TextView label = Ui.text(this, "CONTINUAR", 12, Ui.ACCENT, true);
        label.setLetterSpacing(0.12f);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ll.topMargin = Ui.dp(28);
        content.addView(label, ll);

        boolean hasState = Library.hasState(this, g);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.panel(Ui.SURFACE, 24));
        card.setPadding(Ui.dp(10), Ui.dp(10), Ui.dp(10), Ui.dp(16));
        card.addView(new CoverView(this, g, 16, true));
        TextView name = Ui.text(this, g.name, 20, Ui.TEXT, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nl.topMargin = Ui.dp(14);
        nl.leftMargin = Ui.dp(8);
        nl.rightMargin = Ui.dp(8);
        card.addView(name, nl);
        TextView meta = Ui.text(this, Ui.relTime(g.last) + "  ·  " + Ui.playTime(g.playMs) + " jugados", 13, Ui.MUTED, false);
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ml.topMargin = Ui.dp(5);
        ml.leftMargin = Ui.dp(8);
        card.addView(meta, ml);
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b1.rightMargin = Ui.dp(5);
        btns.addView(Ui.button(this, hasState ? "Reanudar" : "Jugar", true, v -> play(g, hasState)), b1);
        if (hasState) {
            LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            b2.leftMargin = Ui.dp(5);
            btns.addView(Ui.button(this, "Desde el inicio", false, v -> play(g, false)), b2);
        }
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.topMargin = Ui.dp(14);
        bp.leftMargin = Ui.dp(8);
        bp.rightMargin = Ui.dp(8);
        card.addView(btns, bp);
        card.setOnLongClickListener(v -> {
            showOptions(g);
            return true;
        });
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cl.topMargin = Ui.dp(10);
        content.addView(card, cl);
    }

    private void addGrid(List<Library.Game> games) {
        TextView label = Ui.text(this, "TUS JUEGOS", 12, Ui.ACCENT, true);
        label.setLetterSpacing(0.12f);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ll.topMargin = Ui.dp(28);
        content.addView(label, ll);
        for (int i = 0; i < games.size(); i += 2) {
            LinearLayout rowL = new LinearLayout(this);
            rowL.setOrientation(LinearLayout.HORIZONTAL);
            for (int k = 0; k < 2; k++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (k == 0) lp.rightMargin = Ui.dp(7); else lp.leftMargin = Ui.dp(7);
                if (i + k < games.size()) rowL.addView(card(games.get(i + k)), lp);
                else rowL.addView(new View(this), lp);
            }
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rp.topMargin = Ui.dp(14);
            content.addView(rowL, rp);
        }
    }

    private View card(Library.Game g) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.addView(new CoverView(this, g, 18, false));
        TextView name = Ui.text(this, g.name, 14, Ui.TEXT, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nl.topMargin = Ui.dp(9);
        nl.leftMargin = Ui.dp(3);
        c.addView(name, nl);
        TextView sub = Ui.text(this, g.sub, 12, Ui.MUTED, false);
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.topMargin = Ui.dp(3);
        sl.leftMargin = Ui.dp(3);
        c.addView(sub, sl);
        c.setOnClickListener(v -> play(g, false));
        c.setOnLongClickListener(v -> {
            showOptions(g);
            return true;
        });
        Ui.pressFx(c);
        return c;
    }

    private void play(Library.Game g, boolean resume) {
        Intent i = new Intent(this, GameActivity.class);
        i.putExtra("id", g.id);
        i.putExtra("resume", resume);
        startActivity(i);
    }

    // ------------------------------------------------------------------ opciones de un juego

    private void showOptions(Library.Game g) {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        final Dialog[] d = new Dialog[1];
        body.addView(Ui.row(this, "Jugar desde el inicio", Ui.TEXT, v -> {
            d[0].dismiss();
            play(g, false);
        }));
        if (Library.hasState(this, g)) {
            body.addView(Ui.row(this, "Reanudar donde lo dejaste", Ui.ACCENT, v -> {
                d[0].dismiss();
                play(g, true);
            }));
        }
        body.addView(Ui.row(this, "Logros", Ui.TEXT, v -> {
            d[0].dismiss();
            Achievements.show(this, g);
        }));
        body.addView(Ui.row(this, "Buscar carátula en internet", Ui.TEXT, v -> {
            d[0].dismiss();
            showCoverSearch(g);
        }));
        body.addView(Ui.row(this, "Carátula desde la galería", Ui.TEXT, v -> {
            d[0].dismiss();
            pending = g;
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            startActivityForResult(i, REQ_COVER);
        }));
        if (Library.coverFile(this, g.id).exists()) {
            body.addView(Ui.row(this, "Quitar carátula", Ui.TEXT, v -> {
                d[0].dismiss();
                //noinspection ResultOfMethodCallIgnored
                Library.coverFile(this, g.id).delete();
                refresh();
            }));
        }
        body.addView(Ui.row(this, "Importar guardado (.sav)", Ui.TEXT, v -> {
            d[0].dismiss();
            pending = g;
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            startActivityForResult(i, REQ_IMPORT_SAV);
        }));
        if (Library.saveFile(this, g).exists()) {
            body.addView(Ui.row(this, "Exportar guardado (.sav)", Ui.TEXT, v -> {
                d[0].dismiss();
                pending = g;
                Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("application/octet-stream");
                i.putExtra(Intent.EXTRA_TITLE, g.id + ".sav");
                startActivityForResult(i, REQ_EXPORT_SAV);
            }));
        }
        body.addView(Ui.row(this, "Borrar guardado y estados", Ui.ACCENT2, v -> {
            d[0].dismiss();
            confirm("¿Borrar el guardado y los estados de «" + g.name + "»? No se puede deshacer.", "Borrar", () -> {
                Library.deleteSaves(this, g);
                refresh();
            });
        }));
        body.addView(Ui.row(this, "Quitar de la biblioteca", Ui.ACCENT2, v -> {
            d[0].dismiss();
            confirm("¿Quitar «" + g.name + "» de la biblioteca? También se borran su guardado y sus estados.", "Quitar", () -> {
                Library.delete(this, g);
                refresh();
            });
        }));
        d[0] = Ui.sheet(this, g.name, body);
        d[0].show();
    }

    // ------------------------------------------------------------------ carátulas de internet

    /** Hoja con un cuadro de búsqueda; cada resultado muestra su vista previa y al tocarlo se guarda como carátula. */
    private void showCoverSearch(Library.Game g) {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        EditText q = new EditText(this);
        q.setText(g.name);
        q.setSingleLine(true);
        q.setTextColor(Ui.TEXT);
        q.setHintTextColor(Ui.MUTED);
        q.setHint("Nombre del juego");
        q.setInputType(InputType.TYPE_CLASS_TEXT);
        q.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        q.setSelectAllOnFocus(true);
        q.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
        q.setBackground(Ui.round(Ui.SURFACE2, 14));
        body.addView(q, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView status = Ui.text(this, "", 13, Ui.MUTED, false);
        LinearLayout.LayoutParams st = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        st.topMargin = Ui.dp(10);
        st.leftMargin = Ui.dp(4);
        body.addView(status, st);
        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rl.topMargin = Ui.dp(8);
        body.addView(results, rl);
        Dialog d = Ui.sheet(this, "Carátula de " + g.name, body);
        final int[] gen = {0};
        Runnable run = () -> {
            final int my = ++gen[0];
            final String text = q.getText().toString().trim();
            results.removeAllViews();
            status.setText("Buscando…");
            new Thread(() -> {
                List<String> found;
                String err = null;
                try {
                    found = Covers.search(Covers.names(this), text, 8, 0.2);
                } catch (IOException e) {
                    found = new ArrayList<>();
                    err = "No hay conexión o el servidor no responde. Revisa tu internet.";
                }
                final List<String> fl = found;
                final String fe = err;
                runOnUiThread(() -> {
                    if (my != gen[0] || !d.isShowing()) return;
                    status.setText(fe != null ? fe : fl.isEmpty() ? "Sin resultados. Prueba con otro nombre (en inglés suele funcionar mejor)."
                            : "Toca la que quieras:");
                    for (String name : fl) results.addView(coverRow(g, name, d));
                });
            }).start();
        };
        q.setOnEditorActionListener((v, a, e) -> {
            run.run();
            return true;
        });
        d.show();
        run.run();
    }

    private View coverRow(Library.Game g, String name, Dialog d) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(10), Ui.dp(10), Ui.dp(10), Ui.dp(10));
        row.setBackground(Ui.round(Ui.SURFACE2, 16));
        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        row.addView(img, new LinearLayout.LayoutParams(Ui.dp(64), Ui.dp(64)));
        TextView t = Ui.text(this, name, 14, Ui.TEXT, true);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tl.leftMargin = Ui.dp(12);
        row.addView(t, tl);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(8);
        row.setLayoutParams(lp);
        Ui.pressFx(row);
        // vista previa (pequeña) descargada aparte
        new Thread(() -> {
            try {
                Bitmap b = Covers.download(name, 160);
                runOnUiThread(() -> img.setImageBitmap(b));
            } catch (IOException ignored) {
                // sin vista previa
            }
        }).start();
        row.setOnClickListener(v -> {
            t.setText("Guardando…");
            new Thread(() -> {
                String msg;
                boolean ok = false;
                try {
                    Covers.apply(this, g.id, name);
                    ok = true;
                    msg = "Carátula guardada";
                } catch (IOException e) {
                    msg = "No se pudo descargar la imagen";
                }
                final boolean fok = ok;
                final String fm = msg;
                runOnUiThread(() -> {
                    Toast.makeText(this, fm, Toast.LENGTH_SHORT).show();
                    if (fok) {
                        d.dismiss();
                        refresh();
                    } else {
                        t.setText(name);
                    }
                });
            }).start();
        });
        return row;
    }

    private void autoCovers() {
        final List<Library.Game> games = Library.list(this);
        Toast.makeText(this, "Buscando carátulas…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String msg;
            try {
                int n = Covers.auto(this, games);
                msg = n == 0 ? "No se encontró ninguna carátula nueva. Prueba con la búsqueda manual (mantén pulsado un juego)."
                        : n == 1 ? "Se puso 1 carátula" : "Se pusieron " + n + " carátulas";
            } catch (IOException e) {
                msg = "No hay conexión o el servidor no responde.";
            }
            final String fm = msg;
            runOnUiThread(() -> {
                Toast.makeText(this, fm, Toast.LENGTH_LONG).show();
                refresh();
            });
        }).start();
    }

    private void confirm(String msg, String ok, Runnable action) {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setMessage(msg)
                .setPositiveButton(ok, (dd, w) -> action.run())
                .setNegativeButton("Cancelar", null)
                .show();
    }

    // ------------------------------------------------------------------ ajustes

    private View slider(String label, String key, int min, int max, int def, String unit) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(4), Ui.dp(6), Ui.dp(4), Ui.dp(10));
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        TextView name = Ui.text(this, label, 15, Ui.TEXT, true);
        top.addView(name, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        int cur = Prefs.getInt(this, key, def);
        TextView val = Ui.text(this, cur + unit, 14, Ui.MUTED, false);
        top.addView(val);
        box.addView(top);
        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(cur - min);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                val.setText((p + min) + unit);
                if (user) Prefs.putInt(MainActivity.this, key, p + min);
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        box.addView(sb);
        return box;
    }

    private View toggle(String label, String detail, String key, boolean def) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(4), Ui.dp(8), Ui.dp(4), Ui.dp(8));
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.addView(Ui.text(this, label, 15, Ui.TEXT, true));
        if (detail != null) {
            TextView dd = Ui.text(this, detail, 12, Ui.MUTED, false);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dl.topMargin = Ui.dp(3);
            txt.addView(dd, dl);
        }
        row.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(this);
        sw.setChecked(Prefs.getBool(this, key, def));
        sw.setOnCheckedChangeListener((b, on) -> Prefs.putBool(this, key, on));
        row.addView(sw);
        return row;
    }

    // ------------------------------------------------------------------ asignar botones

    /** Una fila por acción con su tecla actual; al tocarla se espera a que presiones el botón nuevo. */
    private void showMapping() {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        TextView hint = Ui.text(this, "Toca una acción y luego presiona el botón del mando (o tecla) que quieras usar.", 12, Ui.MUTED, false);
        hint.setPadding(Ui.dp(4), 0, Ui.dp(4), Ui.dp(10));
        body.addView(hint);
        final TextView[] rows = new TextView[Controls.ACTIONS.length];
        final Runnable refresh = () -> {
            for (int i = 0; i < rows.length; i++) rows[i].setText(Controls.NAMES[i] + "   ·   " + Controls.keyName(Controls.get(this, i)));
        };
        for (int i = 0; i < rows.length; i++) {
            final int idx = i;
            rows[i] = Ui.row(this, "", Ui.TEXT, v -> captureKey(idx, refresh));
            body.addView(rows[i]);
        }
        body.addView(Ui.row(this, "Restablecer valores", Ui.ACCENT2, v -> {
            Controls.reset(this);
            refresh.run();
        }));
        refresh.run();
        Ui.sheet(this, "Asignar botones", body).show();
    }

    private void captureKey(int idx, Runnable done) {
        TextView msg = Ui.text(this, "Presiona el botón para «" + Controls.NAMES[idx] + "»…\n\n(Atrás cancela)", 16, Ui.TEXT, true);
        msg.setGravity(Gravity.CENTER);
        msg.setPadding(Ui.dp(10), Ui.dp(30), Ui.dp(10), Ui.dp(30));
        Dialog d = Ui.sheet(this, null, msg);
        d.setOnKeyListener((dd, code, e) -> {
            if (e.getAction() != android.view.KeyEvent.ACTION_DOWN) return true;
            if (code == android.view.KeyEvent.KEYCODE_BACK) {
                dd.dismiss();
                return true;
            }
            // si otra acción ya usaba esa tecla, se intercambian para no dejar nada sin asignar
            for (int i = 0; i < Controls.ACTIONS.length; i++) {
                if (i != idx && Controls.get(this, i) == code) Controls.set(this, i, Controls.get(this, idx));
            }
            Controls.set(this, idx, code);
            dd.dismiss();
            done.run();
            return true;
        });
        d.show();
    }

    /** Lista de opciones excluyentes (una fila por opción, la elegida resaltada). */
    private View choice(String label, String key, int def, String[] names) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(4), Ui.dp(8), Ui.dp(4), Ui.dp(8));
        box.addView(Ui.text(this, label, 15, Ui.TEXT, true));
        TextView[] rows = new TextView[names.length];
        int cur = Prefs.getInt(this, key, def);
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            TextView t = Ui.text(this, names[i], 13, Color.WHITE, true);
            t.setPadding(Ui.dp(12), Ui.dp(10), Ui.dp(12), Ui.dp(10));
            rows[i] = t;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(6);
            box.addView(t, lp);
            t.setOnClickListener(v -> {
                Prefs.putInt(this, key, idx);
                for (int k = 0; k < rows.length; k++) rows[k].setBackground(Ui.round(k == idx ? Ui.ACCENT : Ui.SURFACE2, 12));
            });
        }
        for (int k = 0; k < rows.length; k++) rows[k].setBackground(Ui.round(k == cur ? Ui.ACCENT : Ui.SURFACE2, 12));
        return box;
    }

    private View orientation() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(4), Ui.dp(8), Ui.dp(4), Ui.dp(4));
        box.addView(Ui.text(this, "Orientación del juego", 15, Ui.TEXT, true));
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        String[] names = {"Automática", "Horizontal", "Vertical"};
        TextView[] chips = new TextView[3];
        int cur = Prefs.getInt(this, Prefs.ORIENT, 0);
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView t = Ui.text(this, names[i], 13, Color.WHITE, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(10), 0, Ui.dp(10));
            chips[i] = t;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < 2 ? Ui.dp(6) : 0;
            seg.addView(t, lp);
            t.setOnClickListener(v -> {
                Prefs.putInt(this, Prefs.ORIENT, idx);
                for (int k = 0; k < 3; k++) chips[k].setBackground(Ui.round(k == idx ? Ui.ACCENT : Ui.SURFACE2, 14));
            });
        }
        for (int k = 0; k < 3; k++) chips[k].setBackground(Ui.round(k == cur ? Ui.ACCENT : Ui.SURFACE2, 14));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = Ui.dp(10);
        box.addView(seg, sp);
        return box;
    }

    private void showSettings() {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.addView(slider("Volumen", Prefs.VOLUME, 0, 100, 80, "%"));
        body.addView(choice("Calidad de imagen (rescalador)", Prefs.FILTER, 2, new String[]{
                "Píxeles nítidos (sin filtro)", "Suave (bilineal)", "Nítido ×3 (recomendado)",
                "Bordes suavizados (Scale3x)", "Pantalla LCD (rejilla)"}));
        body.addView(choice("Tamaño en pantalla", Prefs.FIT, 0, new String[]{"Proporción original", "Escala entera (píxeles perfectos)", "Estirar (llenar el espacio)"}));
        body.addView(toggle("Colores de la consola", "Menos saturados, como la pantalla original de la GBA", Prefs.COLORFIX, false));
        body.addView(toggle("Vibración al tocar", null, Prefs.HAPTIC, true));
        body.addView(toggle("Ocultar controles táctiles con mando", "Si conectas un mando, desaparecen los botones de la pantalla", Prefs.HIDEPAD, true));
        body.addView(Ui.row(this, "Asignar botones del mando", Ui.TEXT, v -> showMapping()));
        body.addView(toggle("FPS y datos de depuración", "Muestra el estado interno en pantalla (útil si un juego se cuelga)", Prefs.FPS, false));
        body.addView(slider("Tamaño de los controles", Prefs.PAD_SCALE, 70, 130, 100, "%"));
        body.addView(slider("Opacidad de los controles", Prefs.PAD_ALPHA, 20, 100, 60, "%"));
        body.addView(orientation());
        TextView note = Ui.text(this, "Los cambios se aplican la próxima vez que abras un juego.", 12, Ui.MUTED, false);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nl.topMargin = Ui.dp(14);
        nl.leftMargin = Ui.dp(4);
        body.addView(note, nl);
        Dialog d = Ui.sheet(this, "Ajustes", body);
        d.show();
    }

    // ------------------------------------------------------------------ selectores de archivos

    private void pickRoms() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, REQ_ROMS);
    }

    private void pickFolder() {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), REQ_FOLDER);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null) return;
        if (req == REQ_ROMS) {
            List<Uri> uris = new ArrayList<>();
            ClipData cd = data.getClipData();
            if (cd != null) for (int i = 0; i < cd.getItemCount(); i++) uris.add(cd.getItemAt(i).getUri());
            else if (data.getData() != null) uris.add(data.getData());
            importInBackground(uris, false);
        } else if (req == REQ_FOLDER) {
            Uri tree = data.getData();
            if (tree != null) importInBackground(java.util.Collections.singletonList(tree), true);
        } else if (req == REQ_COVER && pending != null && data.getData() != null) {
            final Library.Game g = pending;
            final Uri u = data.getData();
            new Thread(() -> {
                boolean ok = Covers.importImage(this, g.id, u);
                runOnUiThread(() -> {
                    Toast.makeText(this, ok ? "Carátula guardada" : "No se pudo leer esa imagen", Toast.LENGTH_SHORT).show();
                    if (ok) refresh();
                });
            }).start();
        } else if (req == REQ_IMPORT_SAV && pending != null && data.getData() != null) {
            copySave(data.getData(), true);
        } else if (req == REQ_EXPORT_SAV && pending != null && data.getData() != null) {
            copySave(data.getData(), false);
        }
    }

    private void importInBackground(List<Uri> sources, boolean isTree) {
        Toast.makeText(this, "Importando…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            List<Uri> uris = isTree ? Library.scanTree(this, sources.get(0)) : sources;
            int ok = Library.importUris(this, uris);
            int total = uris.size();
            runOnUiThread(() -> {
                String msg = ok == 0 ? (total == 0 ? "No se encontraron ROM de GBA" : "Ese archivo no parece una ROM de GBA")
                        : ok == 1 ? "Se agregó 1 juego" : "Se agregaron " + ok + " juegos";
                if (ok > 0 && ok < total) msg += " (" + (total - ok) + " omitidos)";
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                refresh();
            });
        }, "import").start();
    }

    private void copySave(Uri uri, boolean toApp) {
        final Library.Game g = pending;
        pending = null;
        new Thread(() -> {
            boolean ok = false;
            try {
                File sav = Library.saveFile(this, g);
                if (toApp) {
                    try (InputStream in = getContentResolver().openInputStream(uri)) {
                        if (in != null) {
                            byte[] data = Library.readAll(in, 1 << 20);
                            if (data.length > 0) {
                                try (FileOutputStream o = new FileOutputStream(sav)) {
                                    o.write(data);
                                }
                                // el estado automático dejaría de coincidir con el guardado importado
                                //noinspection ResultOfMethodCallIgnored
                                Library.stateFile(this, g, 0).delete();
                                ok = true;
                            }
                        }
                    }
                } else {
                    try (OutputStream o = getContentResolver().openOutputStream(uri); InputStream in = new FileInputStream(sav)) {
                        if (o != null) {
                            o.write(Library.readAll(in, 1 << 20));
                            ok = true;
                        }
                    }
                }
            } catch (IOException | RuntimeException e) {
                ok = false;
            }
            final boolean res = ok;
            runOnUiThread(() -> {
                Toast.makeText(this, res ? (toApp ? "Guardado importado" : "Guardado exportado") : "No se pudo copiar el guardado", Toast.LENGTH_LONG).show();
                refresh();
            });
        }, "sav").start();
    }
}
