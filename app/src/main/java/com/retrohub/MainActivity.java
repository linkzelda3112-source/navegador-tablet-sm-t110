package com.retrohub;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.GradientDrawable;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Locale;
import java.util.List;

/** El launcher: una fila de caratulas para elegir juego, como una consola. */
public class MainActivity extends Activity implements Carousel.Listener, Covers.Listener {

    private static final int REQ_ADD = 21, REQ_IMAGE = 22;
    private static final String[] FILTERS = {"TODOS", "SNES", "GBA", "NEO GEO", "FAVORITOS"};

    private Library lib;
    private Covers covers;
    private Settings settings;
    private final List<Game> all = new ArrayList<Game>();
    private final List<Game> shown = new ArrayList<Game>();
    private int filter;
    private boolean scanning;

    private Carousel carousel;
    private TextView subtitle, filterLabel, nameLabel, countLabel, empty;
    private Game coverTarget;
    private TextView updateBanner;
    private Updater.Info update;
    private boolean updateAsked;
    private static long lastCheck;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        settings = new Settings(this);
        lib = new Library(this);
        covers = new Covers(this, settings);
        covers.setListener(this);
        buildUi();
        rescan(null);
        checkUpdate(false);
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF090A2C);
        root.addView(new Ui.Background(this), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        root.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // ---- cabecera ----
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Ui.dpi(this, 26), Ui.dpi(this, 14), Ui.dpi(this, 26), Ui.dpi(this, 6));
        head.addView(new Ui.ArcadeIcon(this), new LinearLayout.LayoutParams(Ui.dpi(this, 54), Ui.dpi(this, 54)));

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(Ui.dpi(this, 16), 0, 0, 0);
        TextView title = new TextView(this);
        title.setText("Retro Hub");
        title.setTextColor(Color.WHITE);
        title.setTextSize(28);
        title.setTypeface(Ui.LIGHT);
        titles.addView(title);
        subtitle = new TextView(this);
        subtitle.setText("Buscando juegos…");
        subtitle.setTextColor(0xB3FFFFFF);
        subtitle.setTextSize(15);
        subtitle.setTypeface(Ui.LIGHT);
        titles.addView(subtitle);
        head.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        filterLabel = new TextView(this);
        filterLabel.setTextColor(Color.WHITE);
        filterLabel.setTextSize(26);
        filterLabel.setTypeface(Ui.LIGHT);
        filterLabel.setPadding(Ui.dpi(this, 16), Ui.dpi(this, 8), Ui.dpi(this, 6), Ui.dpi(this, 8));
        filterLabel.setClickable(true);
        filterLabel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cycleFilter(1);
            }
        });
        head.addView(filterLabel);
        col.addView(head, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        updateBanner = new TextView(this);
        updateBanner.setTextColor(0xFF2B1B00);
        updateBanner.setTextSize(16);
        updateBanner.setTypeface(Ui.BOLD);
        updateBanner.setGravity(Gravity.CENTER);
        updateBanner.setPadding(Ui.dpi(this, 18), Ui.dpi(this, 8), Ui.dpi(this, 18), Ui.dpi(this, 8));
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(0xFFFFCB2E);
        pill.setCornerRadius(Ui.dp(this, 20));
        updateBanner.setBackgroundDrawable(pill);
        updateBanner.setVisibility(View.GONE);
        updateBanner.setClickable(true);
        updateBanner.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showUpdateDialog();
            }
        });
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ulp.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(updateBanner, ulp);

        // ---- carrusel ----
        FrameLayout mid = new FrameLayout(this);
        carousel = new Carousel(this, covers, this);
        mid.addView(carousel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        empty = new TextView(this);
        empty.setTextColor(0xE6FFFFFF);
        empty.setTextSize(20);
        empty.setTypeface(Ui.LIGHT);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(Ui.dpi(this, 40), 0, Ui.dpi(this, 40), 0);
        empty.setVisibility(View.GONE);
        mid.addView(empty, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        col.addView(mid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ---- nombre del juego elegido ----
        LinearLayout nameBar = new LinearLayout(this);
        nameBar.setOrientation(LinearLayout.VERTICAL);
        nameBar.setGravity(Gravity.CENTER);
        nameBar.setBackgroundColor(0xB0343A44);
        nameBar.setPadding(Ui.dpi(this, 20), Ui.dpi(this, 6), Ui.dpi(this, 20), Ui.dpi(this, 8));
        nameLabel = new TextView(this);
        nameLabel.setTextColor(Color.WHITE);
        nameLabel.setTextSize(28);
        nameLabel.setTypeface(Ui.LIGHT);
        nameLabel.setSingleLine(true);
        nameLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nameLabel.setGravity(Gravity.CENTER);
        nameBar.addView(nameLabel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        countLabel = new TextView(this);
        countLabel.setTextColor(0xCCFFFFFF);
        countLabel.setTextSize(15);
        countLabel.setTypeface(Ui.LIGHT);
        countLabel.setGravity(Gravity.CENTER);
        nameBar.addView(countLabel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(nameBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ---- botones de abajo ----
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xFFF7F7FA);
        bar.setPadding(Ui.dpi(this, 10), Ui.dpi(this, 8), Ui.dpi(this, 10), Ui.dpi(this, 8));
        addAction(bar, new Ui.Badge(this, Ui.Badge.LETTER, "A", Ui.GREEN), "Jugar", new Runnable() {
            public void run() {
                play(current());
            }
        });
        addAction(bar, new Ui.Badge(this, Ui.Badge.LETTER, "Y", Ui.GOLD), "Detalles", new Runnable() {
            public void run() {
                details(current());
            }
        });
        addAction(bar, new Ui.Badge(this, Ui.Badge.LETTER, "X", Ui.BLUE), "Agregar", new Runnable() {
            public void run() {
                pickGame();
            }
        });
        addAction(bar, new Ui.Badge(this, Ui.Badge.STAR, null, Ui.PURPLE), "Favorito", new Runnable() {
            public void run() {
                toggleFavorite(current());
            }
        });
        addAction(bar, new Ui.Badge(this, Ui.Badge.GEAR, null, Ui.GRAY), "Ajustes", new Runnable() {
            public void run() {
                showSettings();
            }
        });
        col.addView(bar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
        updateFilterLabel();
    }

    private void addAction(LinearLayout bar, Ui.Badge badge, String label, final Runnable r) {
        bar.addView(Ui.action(this, badge, label, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                r.run();
            }
        }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    // ---------- lista de juegos ----------

    private Game current() {
        int i = carousel.index();
        return i < 0 || i >= shown.size() ? null : shown.get(i);
    }

    /** Busca juegos en segundo plano; despues vuelve a elegir "keep" si sigue en la lista. */
    private void rescan(final String keepId) {
        if (scanning) return;
        scanning = true;
        subtitle.setText("Buscando juegos…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<Game> found = lib.scan();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        scanning = false;
                        all.clear();
                        all.addAll(found);
                        applyFilter(keepId);
                    }
                });
            }
        }, "buscar-juegos").start();
    }

    private void applyFilter(String keepId) {
        // lo ultimo que jugaste va primero
        Collections.sort(all, new Comparator<Game>() {
            @Override
            public int compare(Game a, Game b) {
                long ta = lib.lastPlayed(a), tb = lib.lastPlayed(b);
                if (ta != tb) return ta < tb ? 1 : -1;
                return a.title.compareToIgnoreCase(b.title);
            }
        });
        shown.clear();
        for (Game g : all) {
            if (filter == 1 && g.system != Game.SNES) continue;
            if (filter == 2 && g.system != Game.GBA) continue;
            if (filter == 3 && g.system != Game.NEO) continue;
            if (filter == 4 && !lib.favorite(g)) continue;
            shown.add(g);
        }
        int keep = 0;
        if (keepId != null) {
            for (int i = 0; i < shown.size(); i++) if (shown.get(i).id.equals(keepId)) keep = i;
        }
        carousel.show(shown, keep);
        int snes = 0, gba = 0, neo = 0;
        for (Game g : all) {
            if (g.system == Game.SNES) snes++; else if (g.system == Game.GBA) gba++; else neo++;
        }
        subtitle.setText(all.isEmpty() ? "Sin juegos todavía"
                : snes + " de SNES  ·  " + gba + " de GBA  ·  " + neo + " de NEO GEO");
        if (shown.isEmpty()) {
            empty.setText(all.isEmpty()
                    ? "No encontré juegos en el tablet.\n\nCopia tus archivos .smc, .sfc (SNES), .gba (GBA)\no .zip de Neo Geo (con neogeo.zip),\no toca X Agregar para elegir uno."
                    : "No hay juegos en este filtro.\n\nToca arriba a la derecha para cambiarlo.");
            empty.setVisibility(View.VISIBLE);
        } else {
            empty.setVisibility(View.GONE);
        }
    }

    private void cycleFilter(int delta) {
        Game g = current();
        filter = (filter + delta + FILTERS.length) % FILTERS.length;
        updateFilterLabel();
        applyFilter(g == null ? null : g.id);
    }

    private void updateFilterLabel() {
        filterLabel.setText(FILTERS[filter] + "  ›");
    }

    // ---------- Carousel.Listener ----------

    @Override
    public void selected(int index) {
        if (index < 0 || index >= shown.size()) {
            nameLabel.setText("");
            countLabel.setText("");
            return;
        }
        Game g = shown.get(index);
        nameLabel.setText((lib.favorite(g) ? "★ " : "") + g.title);
        countLabel.setText(g.systemName() + "  ·  " + (index + 1) + " de " + shown.size());
    }

    @Override
    public void launch(int index) {
        if (index >= 0 && index < shown.size()) play(shown.get(index));
    }

    @Override
    public void details(int index) {
        if (index >= 0 && index < shown.size()) details(shown.get(index));
    }

    @Override
    public void changed() {
        carousel.invalidate();
    }

    // ---------- jugar ----------

    private void play(final Game g) {
        if (g == null) return;
        if (g.zip()) Toast.makeText(this, "Preparando juego…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final File rom = lib.romFile(g);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            lib.played(g);
                            Intent i = new Intent(MainActivity.this, GameActivity.class);
                            i.putExtra("rom", rom.getAbsolutePath());
                            String core = g.coreLib(settings.gbaCore());
                            // si gpSP se cerro de golpe la vez anterior, se pasa a VBA (mas lento pero seguro)
                            File guard = new File(getFilesDir(), "gpsp_try");
                            if (core.equals("libgpsp.so") && guard.exists()) {
                                guard.delete();
                                settings.setGbaCore(1);
                                core = "libvba.so";
                                Toast.makeText(MainActivity.this,
                                        "El núcleo rápido de GBA se cerró en esta tablet; uso el compatible (VBA).",
                                        Toast.LENGTH_LONG).show();
                            }
                            i.putExtra("core", core);
                            i.putExtra("system", g.system);
                            i.putExtra("title", g.title);
                            i.putExtra("id", g.id);
                            startActivity(i);
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(MainActivity.this, "No se pudo abrir el juego: " + e.getMessage(),
                                    Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        }, "preparar-juego").start();
    }

    private void toggleFavorite(Game g) {
        if (g == null) return;
        lib.setFavorite(g, !lib.favorite(g));
        selected(carousel.index());
        if (filter == 4) applyFilter(g.id);
    }

    // ---------- detalles ----------

    private void details(final Game g) {
        if (g == null) return;
        final boolean fav = lib.favorite(g);
        String info = g.systemName() + "  ·  " + sizeText(g.size) + (g.zip() ? "  ·  .zip" : "");
        final String[] items = {
                info,
                "JUGAR",
                fav ? "QUITAR DE FAVORITOS" : "MARCAR FAVORITO",
                "PONER MI IMAGEN…",
                "BUSCAR CARÁTULA EN INTERNET",
                "VOLVER A LA CARÁTULA AUTOMÁTICA",
                "QUITAR DE LA LISTA"
        };
        new AlertDialog.Builder(this)
                .setTitle(g.title)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        switch (which) {
                            case 1:
                                play(g);
                                break;
                            case 2:
                                toggleFavorite(g);
                                break;
                            case 3:
                                coverTarget = g;
                                pickImage();
                                break;
                            case 4:
                                Toast.makeText(MainActivity.this, "Buscando carátula…", Toast.LENGTH_SHORT).show();
                                covers.searchNow(g, new Covers.Result() {
                                    @Override
                                    public void done(boolean ok) {
                                        Toast.makeText(MainActivity.this, ok ? "¡Carátula encontrada!"
                                                : "No encontré carátula (¿hay internet?). Puedes poner tu imagen.",
                                                Toast.LENGTH_LONG).show();
                                    }
                                });
                                break;
                            case 5:
                                covers.clearCustom(g);
                                break;
                            case 6:
                                confirmRemove(g);
                                break;
                            default:
                                break;
                        }
                    }
                })
                .setNegativeButton("CERRAR", null)
                .show();
    }

    private void confirmRemove(final Game g) {
        new AlertDialog.Builder(this)
                .setTitle("¿Quitar de la lista?")
                .setMessage("El archivo del juego no se borra del tablet; solo deja de aparecer aquí.")
                .setPositiveButton("QUITAR", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        lib.hide(g);
                        all.remove(g);
                        applyFilter(null);
                    }
                })
                .setNegativeButton("CANCELAR", null)
                .show();
    }

    private static String sizeText(long bytes) {
        if (bytes >= 1024 * 1024) return String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576.0);
        return Math.max(1, bytes / 1024) + " KB";
    }

    // ---------- agregar juego / imagen ----------

    /** La tablet no trae explorador de archivos, asi que la app trae el suyo. */
    private void pickGame() {
        browse(android.os.Environment.getExternalStorageDirectory(), null);
    }

    private static boolean isImage(String name) {
        String e = Library.ext(name);
        return e.equals("png") || e.equals("jpg") || e.equals("jpeg") || e.equals("bmp")
                || e.equals("webp") || e.equals("gif");
    }

    /** Con cover != null se eligen imagenes para la caratula de ese juego; si no, juegos. */
    private void browse(final File dir, final Game cover) {
        File[] list = dir.listFiles();
        final java.util.List<File> items = new java.util.ArrayList<File>();
        if (list != null) {
            java.util.Arrays.sort(list, new java.util.Comparator<File>() {
                @Override
                public int compare(File x, File y) {
                    if (x.isDirectory() != y.isDirectory()) return x.isDirectory() ? -1 : 1;
                    return x.getName().compareToIgnoreCase(y.getName());
                }
            });
            for (File f : list) {
                if (f.getName().startsWith(".")) continue;
                boolean ok = cover != null ? isImage(f.getName())
                        : Library.systemOf(f.getName()) >= 0 || Library.ext(f.getName()).equals("zip");
                if (f.isDirectory() || ok) items.add(f);
            }
        }
        final File parent = dir.getParentFile();
        final boolean up = parent != null && parent.canRead();
        final String[] names = new String[items.size() + (up ? 1 : 0)];
        int n = 0;
        if (up) names[n++] = "..  (subir)";
        for (File f : items) names[n++] = f.isDirectory() ? "[carpeta]  " + f.getName() : f.getName() + "   (" + sizeText(f.length()) + ")";
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(dir.getPath())
                .setNegativeButton("CANCELAR", null);
        if (names.length == 0) b.setMessage(cover != null ? "No hay imágenes ni carpetas aquí." : "No hay juegos (.smc .sfc .gba .zip) ni carpetas aquí.");
        else b.setItems(names, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                if (up && which == 0) {
                    browse(parent, cover);
                    return;
                }
                File f = items.get(which - (up ? 1 : 0));
                if (f.isDirectory()) browse(f, cover);
                else if (cover != null) previewCover(cover, f, dir);
                else importFile(f);
            }
        });
        b.show();
    }

    private void importFile(final File src) {
        Toast.makeText(this, "Agregando " + src.getName() + "…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final File f = lib.importRom(new java.io.FileInputStream(src), src.getName());
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            scanning = false;
                            rescan(new Game(f, Math.max(0, Library.systemOf(f.getName())), null).id);
                            Toast.makeText(MainActivity.this, "Agregado. Si es un juego de Neo Geo, agrega también neogeo.zip.",
                                    Toast.LENGTH_LONG).show();
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(MainActivity.this, "No se pudo agregar: " + e.getMessage(),
                                    Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        }, "agregar-juego").start();
    }

    private void pickImage() {
        if (coverTarget == null) return;
        browse(android.os.Environment.getExternalStorageDirectory(), coverTarget);
    }

    /** Muestra como quedaria la caratula antes de ponerla. */
    private void previewCover(final Game g, final File img, final File dir) {
        android.graphics.Bitmap bmp = null;
        try {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(img.getPath(), o);
            int sample = 1;
            while (o.outWidth / (sample * 2) >= 600 && o.outHeight / (sample * 2) >= 800) sample *= 2;
            o = new android.graphics.BitmapFactory.Options();
            o.inSampleSize = sample;
            bmp = android.graphics.BitmapFactory.decodeFile(img.getPath(), o);
        } catch (Throwable ignored) {
        }
        if (bmp == null) {
            Toast.makeText(this, "No se pudo leer la imagen", Toast.LENGTH_SHORT).show();
            browse(dir, g);
            return;
        }
        android.widget.ImageView v = new android.widget.ImageView(this);
        v.setImageBitmap(bmp);
        v.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);   // asi se ve en la tarjeta
        int w = Ui.dpi(this, 160), h = Ui.dpi(this, 224);
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER);
        box.setPadding(0, Ui.dpi(this, 12), 0, Ui.dpi(this, 12));
        box.addView(v, new LinearLayout.LayoutParams(w, h));
        new AlertDialog.Builder(this)
                .setTitle(img.getName())
                .setView(box)
                .setPositiveButton("PONER", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        setCover(g, img);
                    }
                })
                .setNegativeButton("ELEGIR OTRA", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        browse(dir, g);
                    }
                })
                .show();
    }

    private void setCover(final Game g, final File img) {
        boolean ok = false;
        try {
            ok = covers.setCustom(g, new java.io.FileInputStream(img));
        } catch (Exception ignored) {
        }
        Toast.makeText(this, ok ? "Carátula puesta" : "No se pudo leer la imagen", Toast.LENGTH_SHORT).show();
        if (ok) carousel.invalidate();
    }

    private String displayName(Uri u) {
        Cursor c = null;
        try {
            c = getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (c != null && c.moveToFirst() && c.getString(0) != null) return c.getString(0);
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        String p = u.getLastPathSegment();
        if (p == null) return "juego";
        return p.substring(p.lastIndexOf('/') + 1);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        if (req == REQ_IMAGE && coverTarget != null) {
            final Game g = coverTarget;
            coverTarget = null;
            try {
                InputStream in = getContentResolver().openInputStream(uri);
                boolean ok = in != null && covers.setCustom(g, in);
                Toast.makeText(this, ok ? "Carátula puesta" : "No se pudo leer la imagen", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "No se pudo leer la imagen", Toast.LENGTH_SHORT).show();
            }
        } else if (req == REQ_ADD) {
            final String name = displayName(uri);
            final String ext = Library.ext(name);
            if (Library.systemOf(name) < 0 && !ext.equals("zip")) {
                Toast.makeText(this, "Ese archivo no es de SNES (.smc .sfc) ni de GBA (.gba).", Toast.LENGTH_LONG).show();
                return;
            }
            Toast.makeText(this, "Agregando juego…", Toast.LENGTH_SHORT).show();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        InputStream in = getContentResolver().openInputStream(uri);
                        if (in == null) throw new Exception("No se pudo leer el archivo");
                        final File f = lib.importRom(in, name);
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                scanning = false;
                                rescan(new Game(f, Math.max(0, Library.systemOf(f.getName())), null).id);
                            }
                        });
                    } catch (final Exception e) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                Toast.makeText(MainActivity.this, "No se pudo agregar: " + e.getMessage(),
                                        Toast.LENGTH_LONG).show();
                            }
                        });
                    }
                }
            }, "agregar-juego").start();
        }
    }

    // ---------- ajustes ----------

    private void showSettings() {
        final String[] items = {
                "PANTALLA: " + Settings.SCREEN[settings.screen()],
                "ESCALADO RÁPIDO Y SUAVE (GPU): " + (settings.smooth() ? "SÍ" : "NO"),
                "VOLUMEN: " + Settings.VOLUME[settings.volume()],
                "BOTONES EN PANTALLA: " + Settings.SIZE[settings.size()],
                "VIBRACIÓN: " + (settings.vibrate() ? "SÍ" : "NO"),
                "CARÁTULAS DE INTERNET: " + (settings.onlineCovers() ? "SÍ" : "NO"),
                "NÚCLEO DE GBA: " + Settings.GBA_CORE[settings.gbaCore()],
                "SALTAR CUADROS SI VA LENTO (SNES, GBA Y NEO GEO): " + (settings.frameskip() ? "SÍ" : "NO"),
                "BUSCAR JUEGOS DE NUEVO",
                "BUSCAR ACTUALIZACIÓN  (versión " + Updater.installedName(this) + ", compilación "
                        + Updater.installedBuild(this) + ")",
                "ABRIR OTRA APP…",
                "QUITAR ESTE LAUNCHER (AJUSTES DE LA APP)",
        };
        new AlertDialog.Builder(this)
                .setTitle("Ajustes")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        switch (which) {
                            case 0: settings.cycleScreen(); break;
                            case 1: settings.toggleSmooth(); break;
                            case 2: settings.cycleVolume(); break;
                            case 3: settings.cycleSize(); break;
                            case 4: settings.toggleVibrate(); break;
                            case 5: settings.toggleOnline(); break;
                            case 6: settings.cycleGbaCore(); break;
                            case 7: settings.toggleFrameskip(); break;
                            case 8: {
                                Game g = current();
                                rescan(g == null ? null : g.id);
                                return;
                            }
                            case 9:
                                checkUpdate(true);
                                return;
                            case 10:
                                openApps();
                                return;
                            default:
                                openAppSettings();
                                return;
                        }
                        showSettings();
                    }
                })
                .setNegativeButton("CERRAR", null)
                .show();
    }

    // ---------- como launcher: abrir otras apps y salir de el ----------

    /** Lista de apps del tablet, para no quedarse sin poder abrir el navegador, los ajustes, etc. */
    private void openApps() {
        final PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        final List<ResolveInfo> apps = pm.queryIntentActivities(main, 0);
        final List<ResolveInfo> list = new ArrayList<ResolveInfo>();
        for (ResolveInfo r : apps) {
            if (!r.activityInfo.packageName.equals(getPackageName())) list.add(r);
        }
        Collections.sort(list, new Comparator<ResolveInfo>() {
            @Override
            public int compare(ResolveInfo a, ResolveInfo b) {
                return String.valueOf(a.loadLabel(pm)).compareToIgnoreCase(String.valueOf(b.loadLabel(pm)));
            }
        });
        String[] names = new String[list.size()];
        for (int i = 0; i < names.length; i++) names[i] = String.valueOf(list.get(i).loadLabel(pm));
        new AlertDialog.Builder(this)
                .setTitle("Abrir app")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        ResolveInfo r = list.get(which);
                        Intent i = new Intent(Intent.ACTION_MAIN);
                        i.addCategory(Intent.CATEGORY_LAUNCHER);
                        i.setClassName(r.activityInfo.packageName, r.activityInfo.name);
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        try {
                            startActivity(i);
                        } catch (Exception e) {
                            Toast.makeText(MainActivity.this, "No se pudo abrir esa app.", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("CERRAR", null)
                .show();
    }

    /** Aqui Android deja "Borrar valores predeterminados" para volver al launcher original. */
    private void openAppSettings() {
        new AlertDialog.Builder(this)
                .setTitle("Volver al launcher original")
                .setMessage("Se abrirá la pantalla de esta app. Toca «Borrar valores predeterminados» "
                        + "(o «Clear defaults») y la próxima vez que pulses Inicio Android te preguntará "
                        + "qué launcher usar.")
                .setPositiveButton("ABRIR", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        try {
                            Intent i = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.parse("package:" + getPackageName()));
                            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(i);
                        } catch (Exception e) {
                            Toast.makeText(MainActivity.this,
                                    "Abre Ajustes > Aplicaciones > Retro Hub.", Toast.LENGTH_LONG).show();
                        }
                    }
                })
                .setNegativeButton("CANCELAR", null)
                .show();
    }

    // ---------- actualizaciones ----------

    private void checkUpdate(final boolean manual) {
        lastCheck = System.currentTimeMillis();
        if (manual) Toast.makeText(this, "Buscando actualización…", Toast.LENGTH_SHORT).show();
        Updater.check(this, new Updater.Callback() {
            @Override
            public void result(Updater.Info newer, String error) {
                if (isFinishing()) return;
                if (newer != null) {
                    update = newer;
                    updateBanner.setText("NUEVA VERSIÓN DISPONIBLE  ·  TOCA PARA ACTUALIZAR");
                    updateBanner.setVisibility(View.VISIBLE);
                    if (manual || !updateAsked) {
                        updateAsked = true;
                        showUpdateDialog();
                    }
                } else if (error != null) {
                    if (manual) showUpdateError("No pude consultar las actualizaciones.\n\n" + error);
                } else {
                    update = null;
                    updateBanner.setVisibility(View.GONE);
                    if (manual) Toast.makeText(MainActivity.this, "Ya tienes la última versión.", Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void showUpdateError(String text) {
        new AlertDialog.Builder(this)
                .setTitle("Actualización")
                .setMessage(text + "\n\nTambién puedes bajarla desde el navegador.")
                .setPositiveButton("ABRIR PÁGINA", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        try {
                            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(Updater.PAGE))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        } catch (Exception ignored) {
                        }
                    }
                })
                .setNegativeButton("CERRAR", null)
                .show();
    }

    private void showUpdateDialog() {
        final Updater.Info u = update;
        if (u == null) return;
        String notes = u.notes == null ? "" : u.notes.replace("\r", "").trim();
        if (notes.length() > 700) notes = notes.substring(0, 700) + "…";
        String size = u.size > 0 ? String.format(Locale.US, "%.1f MB", u.size / 1048576.0) : "";
        new AlertDialog.Builder(this)
                .setTitle("Nueva versión: " + u.name)
                .setMessage((size.length() > 0 ? "Descarga de " + size + ".\n\n" : "") + notes
                        + "\n\nTus juegos, partidas y carátulas se conservan.")
                .setPositiveButton("ACTUALIZAR", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        downloadUpdate(u);
                    }
                })
                .setNegativeButton("DESPUÉS", null)
                .show();
    }

    private void downloadUpdate(final Updater.Info u) {
        final ProgressDialog pd = new ProgressDialog(this);
        pd.setTitle("Descargando actualización");
        pd.setMessage("No cierres la app…");
        pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setMax(100);
        pd.setCancelable(false);
        pd.show();
        Updater.download(this, u, new Updater.Progress() {
            @Override
            public void percent(int p) {
                pd.setProgress(p);
            }
        }, new Updater.Done() {
            @Override
            public void done(File apk, String error) {
                try {
                    pd.dismiss();
                } catch (Exception ignored) {
                }
                if (apk == null) {
                    showUpdateError("No se pudo descargar la actualización.\n\n" + error);
                    return;
                }
                try {
                    Updater.install(MainActivity.this, apk);
                } catch (Exception e) {
                    showUpdateError("No se pudo abrir el instalador.\nActiva «Orígenes desconocidos» en "
                            + "Ajustes > Seguridad y vuelve a intentar.");
                }
            }
        });
    }

    // ---------- mando fisico ----------

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent e) {
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                carousel.move(-1);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                carousel.move(1);
                return true;
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                play(current());
                return true;
            case KeyEvent.KEYCODE_BUTTON_Y:
                details(current());
                return true;
            case KeyEvent.KEYCODE_BUTTON_X:
                pickGame();
                return true;
            case KeyEvent.KEYCODE_BUTTON_L1:
                cycleFilter(-1);
                return true;
            case KeyEvent.KEYCODE_BUTTON_R1:
                cycleFilter(1);
                return true;
            case KeyEvent.KEYCODE_BUTTON_START:
                showSettings();
                return true;
            default:
                return super.onKeyDown(keyCode, e);
        }
    }

    /** Como launcher, Atras no debe cerrar la pantalla de inicio. */
    @Override
    public void onBackPressed() {
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (System.currentTimeMillis() - lastCheck > 3L * 3600 * 1000) checkUpdate(false);
        // al volver de un juego, el ultimo que jugaste sube al principio
        if (!all.isEmpty()) {
            Game g = current();
            applyFilter(g == null ? null : g.id);
        }
    }
}
