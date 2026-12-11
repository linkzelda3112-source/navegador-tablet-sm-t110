package com.kofhub;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Set;
import java.util.HashSet;
import java.util.Arrays;
import android.widget.TextView;
import android.view.KeyEvent;
import android.view.Gravity;
import android.text.TextUtils;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Typeface;
import java.util.List;
import java.util.function.Consumer;

/** El hub: carrusel de juegos, salas en linea y ajustes. */
public class MainActivity extends Activity {
    private static final int PICK = 1, PICK_COVER = 2, PICK_PACK = 3;
    private static final String[] FILTERS = {"TODOS", "FAVORITOS", "KOF"};
    private enum Screen { HOME, ONLINE, CREATE, ROOMS, SETTINGS, PROFILE, COVERS }

    private Screen screen = Screen.HOME;
    private Settings settings;
    private LinearLayout list;
    private ScrollView scroll;
    private Library.Game chosen;

    private Library library;
    private Covers covers;
    private Carousel carousel;
    private View home;
    private TextView topTitle, filterButton, barTitle, barCount, empty;
    private List<Library.Game> shown = new ArrayList<>();
    private String coverFor;
    private Library.Game coverGame;
    private Profile profile;

    // Busqueda de salas (solo mientras se ve la lista)
    private Lobby lanSearch;
    private Relay netSearch;
    private List<Lobby.Room> lanRooms = new ArrayList<>();
    private List<Relay.Room> netRooms = new ArrayList<>();
    private boolean netOk = true;
    private LinearLayout roomList;
    private Retro.Text roomStatus;
    private String roomKey;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        settings = new Settings(this);
        FrameLayout root = new FrameLayout(this);
        root.addView(new Retro.Backdrop(this));
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        list = Retro.column(this);
        int pad = Retro.dp(this, 20);
        list.setPadding(pad, pad, pad, pad);
        FrameLayout center = new FrameLayout(this);
        int width = Math.min(getResources().getDisplayMetrics().widthPixels, Retro.dp(this, 480));
        center.addView(list, new FrameLayout.LayoutParams(width, -2, Gravity.CENTER_HORIZONTAL));
        scroll.addView(center);
        root.addView(scroll);
        try (InputStream in = getAssets().open("neogeo.tsv")) {
            library = new Library(in);
        } catch (IOException e) {
            throw new IllegalStateException("Falta el catálogo de juegos", e);
        }
        covers = new Covers(this, library, () -> carousel.invalidate());
        home = buildHome();
        covers.syncDrive();
        root.addView(home);
        root.setBackgroundColor(Retro.NIGHT);
        setContentView(root);
        if (state != null) coverFor = state.getString("coverFor");
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("coverFor", coverFor);
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION);
    }

    // El juego corre en otro proceso; al volver se redibuja
    @Override protected void onResume() {
        super.onResume();
        settings = new Settings(this);
        profile = new Profile(this);
        go(screen);
    }

    @Override protected void onStop() {
        super.onStop();
        stopSearch();
    }

    @Override public void onBackPressed() {
        if (screen == Screen.HOME) super.onBackPressed();
        else go(screen == Screen.CREATE || screen == Screen.ROOMS ? Screen.ONLINE : Screen.HOME);
    }

    private void go(Screen next) {
        boolean same = next == screen;
        screen = next;
        stopSearch();
        hideKeyboard();
        list.removeAllViews();
        home.setVisibility(next == Screen.HOME ? View.VISIBLE : View.GONE);
        scroll.setVisibility(next == Screen.HOME ? View.GONE : View.VISIBLE);
        switch (next) {
            case HOME: refresh(); break;
            case ONLINE: online(); break;
            case CREATE: create(); break;
            case ROOMS: rooms(); break;
            case SETTINGS: settingsScreen(); break;
            case PROFILE: profileScreen(); break;
            case COVERS: coversScreen(); break;
        }
        if (!same) scroll.scrollTo(0, 0);
    }

    private void hideKeyboard() {
        InputMethodManager m = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (m != null) m.hideSoftInputFromWindow(list.getWindowToken(), 0);
    }

    private File roms() {
        File f = new File(getFilesDir(), "roms");
        f.mkdirs();
        return f;
    }

    private Retro.Text label(String s, int size, int color, int shadow, int top) {
        Retro.Text t = new Retro.Text(this, s, size, color, shadow, true);
        list.addView(t, Retro.gap(this, top));
        return t;
    }

    private void button(String title, String detail, int fill, int border, Runnable click) {
        list.addView(Retro.button(this, title, detail, fill, border, click), Retro.gap(this, 12));
    }

    private void back() {
        button("◀ VOLVER", null, 0xFF1B1340, 0xFF6D63A8, this::onBackPressed);
    }

    // ---------- Inicio: carrusel ----------

    private TextView plain(String text, int size, int color) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private int dp(int v) { return Retro.dp(this, v); }

    /** Boton de la barra inferior: letra dentro de un aro de color. */
    private View action(String key, int color, String text, Runnable click) {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER);
        TextView badge = plain(key, 13, color);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setGravity(Gravity.CENTER);
        GradientDrawable ring = new GradientDrawable();
        ring.setShape(GradientDrawable.OVAL);
        ring.setStroke(dp(2), color);
        badge.setBackground(ring);
        box.addView(badge, new LinearLayout.LayoutParams(dp(26), dp(26)));
        TextView label = plain(text, 14, 0xFF4A4A55);
        label.setPadding(dp(8), 0, 0, 0);
        box.addView(label);
        box.setClickable(true);
        box.setFocusable(true);
        box.setContentDescription(text);
        box.setOnClickListener(v -> click.run());
        return box;
    }

    private View buildHome() {
        LinearLayout root = Retro.column(this);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(24), dp(10), dp(24), 0);
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.arcade);
        top.addView(icon, new LinearLayout.LayoutParams(dp(46), dp(52)));
        LinearLayout names = Retro.column(this);
        names.setPadding(dp(12), 0, dp(12), 0);
        topTitle = plain("KOF Hub", 20, 0xFFFFFFFF);
        names.addView(topTitle);
        names.addView(plain("Toca la carátula: jugar  ·  Mantén: detalles", 13, 0xC0FFFFFF));
        top.addView(names, new LinearLayout.LayoutParams(0, -2, 1));
        filterButton = plain("", 19, 0xFFFFFFFF);
        filterButton.setPadding(dp(14), dp(8), dp(4), dp(8));
        filterButton.setOnClickListener(v -> {
            settings.set("filter", (settings.number("filter", 0) + 1) % FILTERS.length);
            refresh();
        });
        top.addView(filterButton);
        root.addView(top);

        FrameLayout middle = new FrameLayout(this);
        carousel = new Carousel(this, covers, new Carousel.Listener() {
            @Override public void selected(int i) { describe(i); }
            @Override public void launch(int i) { play(shown.get(i)); }
            @Override public void details(int i) { detailsOf(shown.get(i)); }
        });
        middle.addView(carousel);
        empty = plain("", 17, 0xFFFFFFFF);
        empty.setSingleLine(false);
        empty.setGravity(Gravity.CENTER);
        middle.addView(empty, new FrameLayout.LayoutParams(-1, -1));
        empty.setClickable(false);
        root.addView(middle, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout title = Retro.column(this);
        title.setBackgroundColor(0xD8383C3A);
        title.setPadding(dp(16), dp(2), dp(16), dp(4));
        barTitle = plain("", 19, 0xFFFFFFFF);
        barTitle.setGravity(Gravity.CENTER);
        barCount = plain("", 12, 0xD0FFFFFF);
        barCount.setGravity(Gravity.CENTER);
        title.addView(barTitle, new LinearLayout.LayoutParams(-1, -2));
        title.addView(barCount, new LinearLayout.LayoutParams(-1, -2));
        root.addView(title);

        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(0xFFF7F7FA);
        View[] actions = {
            action("A", 0xFF1FAF74, "Jugar", () -> {
                if (carousel.index() >= 0) play(shown.get(carousel.index()));
            }),
            action("Y", 0xFFC98E00, "Detalles", () -> {
                if (carousel.index() >= 0) detailsOf(shown.get(carousel.index()));
            }),
            action("X", 0xFF1E7FD0, "Agregar", this::pick),
            action("B", 0xFFC0303A, "En línea", this::openOnline),
            action("⚙", 0xFF55556A, "Ajustes", () -> go(Screen.SETTINGS)),
            action("★", 0xFF8A3FC0, "Perfil", () -> go(Screen.PROFILE)),
        };
        for (View v : actions) bar.addView(v, new LinearLayout.LayoutParams(0, dp(46), 1));
        root.addView(bar);
        return root;
    }

    private Set<String> favorites() {
        Set<String> out = new HashSet<>(Arrays.asList(settings.get("fav", "").split(",")));
        out.remove("");
        return out;
    }

    private void refresh() {
        int filter = Math.floorMod(settings.number("filter", 0), FILTERS.length);
        Set<String> favorite = favorites();
        List<Library.Game> next = new ArrayList<>();
        for (Library.Game g : library.installed(roms())) {
            if (filter == 1 && !favorite.contains(g.id)) continue;
            if (filter == 2 && !g.title.contains("King of Fighters")) continue;
            next.add(g);
        }
        shown = next;
        filterButton.setText(FILTERS[filter] + "  ▸");
        empty.setVisibility(next.isEmpty() ? View.VISIBLE : View.GONE);
        empty.setText(filter != 0 ? "No hay juegos en esta lista."
                : "Toca “Agregar” y elige tus .zip de Neo Geo, sin descomprimir.\n"
                + "Necesitas también la BIOS (neogeo.zip). La app no incluye juegos.");
        String last = settings.get("last", "");
        int index = 0;
        for (int i = 0; i < next.size(); i++)
            if (next.get(i).id.equals(last)) index = i;
        carousel.show(next, index);
    }

    private void describe(int i) {
        if (i < 0) {
            topTitle.setText("KOF Hub");
            barTitle.setText("Sin juegos");
            barCount.setText("");
            return;
        }
        Library.Game g = shown.get(i);
        settings.set("last", g.id);
        String missing = library.missing(roms(), g);
        topTitle.setText(g.name());
        barTitle.setText((favorites().contains(g.id) ? "★ " : "") + g.name());
        barCount.setText((i + 1) + " de " + shown.size() + (missing == null ? "" : "  ·  " + missing));
    }

    private void play(Library.Game g) {
        String missing = library.missing(roms(), g);
        Intent i = new Intent(this, GameActivity.class).putExtra("game", g.id);
        if (missing == null) {
            startActivity(i);
            return;
        }
        Retro.dialog(this, "FALTAN ARCHIVOS", new Retro.Text(this, missing, 13, Retro.WHITE, 0, false),
                new String[] {"AGREGAR", "INTENTAR IGUAL", "CANCELAR"}, n -> {
                    if (n == 0) pick();
                    else if (n == 1) startActivity(i);
                }, null);
    }

    private void detailsOf(Library.Game g) {
        boolean favorite = favorites().contains(g.id);
        String[] options = {"JUGAR", "CREAR SALA", favorite ? "QUITAR FAVORITO" : "FAVORITO",
                "CARÁTULA", "BORRAR JUEGO", "CERRAR"};
        Retro.dialog(this, g.name(), new Retro.Text(this, g.title + "\n" + g.id + ".zip", 12, Retro.DIM, 0, false),
                options, n -> {
                    if (n == 0) play(g);
                    else if (n == 1) {
                        if (profile.name().isEmpty()) askName(() -> createFor(g));
                        else createFor(g);
                    }
                    else if (n == 2) {
                        Set<String> set = favorites();
                        if (!set.remove(g.id)) set.add(g.id);
                        settings.set("fav", String.join(",", set));
                        refresh();
                    } else if (n == 3) {
                        coverMenu(g);
                    } else if (n == 4) {
                        confirmDelete(g);
                    }
                }, null);
    }

    private void coverMenu(Library.Game g) {
        String[] options = {"BUSCAR EN LÍNEA", "PEGAR ENLACE", "DESDE MI TELÉFONO",
                "AJUSTE: " + Covers.FIT[covers.fit(g.id)], "AUTOMÁTICA", "IMPORTAR PAQUETE .ZIP", "CERRAR"};
        Retro.dialog(this, "CARÁTULA", new Retro.Text(this, g.name(), 12, Retro.DIM, 0, false), options, n -> {
            if (n == 0) {
                coverGame = g;
                go(Screen.COVERS);
            } else if (n == 1) {
                pasteLink(g);
            } else if (n == 2) {
                coverFor = g.id;
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), PICK_COVER);
            } else if (n == 3) {
                covers.nextFit(g.id);
                coverMenu(g);
            } else if (n == 4) {
                covers.delete(g.id);
                if (covers.inPack(g)) covers.reload();
                else covers.download(g, true);
                carousel.invalidate();
            } else if (n == 5) {
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), PICK_PACK);
            }
        }, null);
    }

    private void pasteLink(Library.Game g) {
        EditText input = Retro.field(this, "", "https://…/imagen.jpg", 600);
        Retro.dialog(this, "ENLACE DE IMAGEN", input, new String[] {"USAR", "CANCELAR"}, n -> {
            String url = input.getText().toString().trim();
            if (n != 0 || url.isEmpty()) return;
            covers.fromUrl(g.id, url, error -> {
                if (isDestroyed()) return;
                if (error != null) Retro.message(this, "UPS", error);
                else carousel.invalidate();
            });
        }, null);
    }

    private void coversScreen() {
        Library.Game g = coverGame;
        if (g == null) {
            go(Screen.HOME);
            return;
        }
        label("CARÁTULAS", 28, Retro.YELLOW, Retro.PINK, 0);
        EditText query = Retro.field(this, g.name().replaceAll(" [-/].*$", ""), "nombre del juego", 60);
        list.addView(query, Retro.gap(this, 10));
        LinearLayout results = Retro.column(this);
        Runnable run = () -> {
            hideKeyboard();
            results.removeAllViews();
            results.addView(new Retro.Text(this, "Buscando…", 13, Retro.CYAN, 0, true), Retro.gap(this, 10));
            covers.search(query.getText().toString(), found -> {
                if (screen != Screen.COVERS || results.getParent() == null) return;
                showCovers(g, results, found);
            });
        };
        button("BUSCAR", null, 0xFF146B73, Retro.CYAN, run);
        list.addView(results, Retro.gap(this, 0));
        button("PEGAR ENLACE", "Cualquier imagen de internet", 0xFF2A1F63, Retro.PINK, () -> pasteLink(g));
        back();
        run.run();
    }

    private void showCovers(Library.Game g, LinearLayout results, List<Covers.Found> found) {
        results.removeAllViews();
        if (found == null || found.isEmpty()) {
            results.addView(new Retro.Text(this, found == null ? "Sin conexión con el sitio de carátulas."
                    : "Sin resultados. Prueba con menos palabras.", 13, Retro.WHITE, 0, true), Retro.gap(this, 10));
            return;
        }
        for (Covers.Found f : found) {
            LinearLayout row = Retro.column(this);
            row.setBackground(new Retro.Box(this, 0xFF2A1F63, Retro.CYAN));
            row.setPadding(dp(10), dp(10), dp(12), dp(12));
            ImageView image = new ImageView(this);
            if (f.thumb != null) image.setImageBitmap(f.thumb);
            row.addView(image, new LinearLayout.LayoutParams(-1, dp(150)));
            row.addView(new Retro.Text(this, f.name, 11, Retro.WHITE, 0, true), new LinearLayout.LayoutParams(-1, -2));
            row.setClickable(true);
            row.setFocusable(true);
            row.setContentDescription(f.name);
            row.setOnClickListener(v -> covers.fromUrl(g.id, f.url, error -> {
                if (isDestroyed()) return;
                if (error != null) Retro.message(this, "UPS", error);
                else if (screen == Screen.COVERS) go(Screen.HOME);
            }));
            results.addView(row, Retro.gap(this, 10));
        }
    }

    // ---------- Perfil ----------

    private void openOnline() {
        if (profile.name().isEmpty()) askName(() -> go(Screen.ONLINE));
        else go(Screen.ONLINE);
    }

    private void askName(Runnable then) {
        EditText input = Retro.field(this, profile.name(), "tu nombre", 16);
        Retro.dialog(this, "¿CÓMO TE LLAMAS?", input, new String[] {"GUARDAR", "CANCELAR"}, n -> {
            String name = Profile.clean(input.getText().toString());
            if (n != 0 || name.isEmpty()) return;
            profile.rename(name);
            then.run();
        }, null);
    }

    private void profileScreen() {
        String name = profile.name();
        label(name.isEmpty() ? "TU PERFIL" : name, 34, Retro.YELLOW, Retro.PINK, 0);
        List<Profile.Rival> rivals = profile.rivals();
        int wins = 0, losses = 0;
        for (Profile.Rival r : rivals) {
            wins += r.wins;
            losses += r.losses;
        }
        label("VICTORIAS: " + wins, 24, Retro.GREEN, 0, 12);
        label("DERROTAS: " + losses, 18, Retro.RED, 0, 2);
        label(rivals.isEmpty() ? "Aún no tienes partidas anotadas en línea." : "— RIVALES —", 14,
                Retro.CYAN, 0, 14);
        for (Profile.Rival r : rivals)
            label(r.name + ":  " + r.wins + " ganadas · " + r.losses + " perdidas", 13, Retro.WHITE, 0, 8);
        button("CAMBIAR NOMBRE", null, 0xFF2A1F63, Retro.CYAN, () -> askName(() -> go(Screen.PROFILE)));
        back();
    }

    private void confirmDelete(Library.Game g) {
        // El archivo de un original tambien lo usan sus clones
        boolean shared = false;
        for (Library.Game other : library.installed(roms()))
            if (other.parent.equals(g.id)) shared = true;
        String text = "Se borra " + g.id + ".zip de la app (no tu copia original)."
                + (shared ? "\nOJO: otras versiones que tienes usan este archivo." : "");
        Retro.dialog(this, "¿BORRAR?", new Retro.Text(this, text, 13, Retro.WHITE, 0, false),
                new String[] {"CANCELAR", "BORRAR"}, n -> {
                    if (n != 1) return;
                    new File(roms(), g.id + ".zip").delete();
                    covers.delete(g.id);
                    refresh();
                }, null);
    }

    private void createFor(Library.Game g) {
        if (library.missing(roms(), g) != null) {
            Retro.message(this, "UPS", "Primero completa los archivos del juego.");
            return;
        }
        chosen = g;
        go(Screen.CREATE);
    }

    // Mando o teclado en el carrusel
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (screen != Screen.HOME) return super.dispatchKeyEvent(e);
        int code = e.getKeyCode(), i = carousel.index();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN, first = down && e.getRepeatCount() == 0;
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_BUTTON_L1:
                if (down) carousel.move(code == KeyEvent.KEYCODE_BUTTON_L1 ? -10 : -1);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_BUTTON_R1:
                if (down) carousel.move(code == KeyEvent.KEYCODE_BUTTON_R1 ? 10 : 1);
                return true;
            case KeyEvent.KEYCODE_BUTTON_A:
                if (first && i >= 0) play(shown.get(i));
                return true;
            case KeyEvent.KEYCODE_BUTTON_Y:
                if (first && i >= 0) detailsOf(shown.get(i));
                return true;
            case KeyEvent.KEYCODE_BUTTON_X:
                if (first) pick();
                return true;
            case KeyEvent.KEYCODE_BUTTON_B:
                if (first) openOnline();
                return true;
            case KeyEvent.KEYCODE_BUTTON_START:
                if (first) go(Screen.SETTINGS);
                return true;
            default:
                return super.dispatchKeyEvent(e);
        }
    }

    // ---------- Ajustes ----------

    private void option(String title, String value, String help, Runnable change) {
        button(title + ": " + value, help, 0xFF2A1F63, Retro.CYAN, () -> {
            change.run();
            go(Screen.SETTINGS);
        });
    }

    private void cycle(String key, int current, String[] names) {
        settings.set(key, (current + 1) % names.length);
    }

    private void toggle(String key, boolean fallback) {
        settings.set(key, !settings.flag(key, fallback));
    }

    private static String yes(boolean b) { return b ? "SÍ" : "NO"; }

    private void settingsScreen() {
        label("AJUSTES", 34, Retro.YELLOW, Retro.PINK, 0);
        label("Toca para cambiar", 12, Retro.DIM, 0, 0);

        label("— IMAGEN —", 16, Retro.PINK, 0, 14);
        option("PANTALLA", Settings.SCREEN[settings.screen()], null,
                () -> cycle("screen", settings.screen(), Settings.SCREEN));
        option("SUAVIZADO", yes(settings.flag("smooth", false)), "Quita los píxeles duros",
                () -> toggle("smooth", false));
        option("LÍNEAS CRT", yes(settings.flag("scanlines", false)), "Como un monitor de arcade",
                () -> toggle("scanlines", false));

        label("— CONTROLES —", 16, Retro.PINK, 0, 14);
        option("BOTONES", Settings.SIZE[settings.size()], null,
                () -> cycle("size", settings.size(), Settings.SIZE));
        option("TRANSPARENCIA", Settings.OPACITY[settings.opacity()], null,
                () -> cycle("opacity", settings.opacity(), Settings.OPACITY));
        option("COMBOS", yes(settings.flag("macros", true)), "Botones AB, CD, ABC y BCD",
                () -> toggle("macros", true));
        option("VIBRACIÓN", yes(settings.flag("vibrate", true)), null, () -> toggle("vibrate", true));

        label("— SONIDO Y JUEGO —", 16, Retro.PINK, 0, 14);
        option("VOLUMEN", Settings.VOLUME[settings.volume()], null,
                () -> cycle("volume", settings.volume(), Settings.VOLUME));
        if (library.hasConsoleBios(roms())) {
            boolean console = settings.flag("console", false);
            option("MODO", console ? "CONSOLA" : "ARCADE",
                    console ? "Sin monedas (solo 1 teléfono)" : "MONEDA y luego START",
                    () -> toggle("console", false));
        }
        button("ACERCA DE", null, 0xFF1B1340, 0xFF6D63A8, this::about);
        back();
    }

    // ---------- En linea ----------

    private List<Library.Game> readyGames() {
        List<Library.Game> ready = new ArrayList<>();
        for (Library.Game g : library.installed(roms()))
            if (library.missing(roms(), g) == null) ready.add(g);
        return ready;
    }

    private String title(String id) {
        Library.Game g = library.games.get(id);
        return g == null ? "Juego desconocido" : g.name();
    }

    private void online() {
        label("EN LÍNEA", 34, Retro.YELLOW, Retro.PINK, 0);
        label("Juegas como " + profile.name(), 13, Retro.CYAN, 0, 4);
        button("VER SALAS", "Entrar a la sala de tu amigo", 0xFF146B73, Retro.CYAN, () -> go(Screen.ROOMS));
        button("CREAR SALA", "Tú eres el jugador 1", 0xFFA8174F, Retro.YELLOW, () -> chooseGame(g -> {
            chosen = g;
            go(Screen.CREATE);
        }));
        button("ENTRAR CON IP", "Opción avanzada", 0xFF2A1F63, 0xFF6D63A8, () -> chooseGame(this::joinByIp));
        label("Los dos necesitan esta misma versión de la app y los mismos archivos del juego.",
                12, Retro.DIM, 0, 14);
        back();
    }

    /** Pregunta que juego usar en linea. */
    private void chooseGame(Consumer<Library.Game> then) {
        List<Library.Game> ready = readyGames();
        if (ready.isEmpty()) {
            Retro.message(this, "UPS", "Primero completa los archivos del juego.");
            return;
        }
        if (ready.size() == 1) {
            then.accept(ready.get(0));
            return;
        }
        String last = settings.get("last", "");
        ready.sort((x, y) -> Boolean.compare(y.id.equals(last), x.id.equals(last)));   // el ultimo, arriba
        String[] titles = new String[ready.size()];
        for (int i = 0; i < titles.length; i++) titles[i] = ready.get(i).name();
        Retro.dialog(this, "¿QUÉ JUEGO?", null, titles, i -> then.accept(ready.get(i)), null);
    }

    private void create() {
        if (chosen == null) {
            go(Screen.ONLINE);
            return;
        }
        label("CREAR SALA", 34, Retro.YELLOW, Retro.PINK, 0);
        label(chosen.name(), 13, Retro.CYAN, 0, 0);
        label("Nombre de la sala (lo ven otros)", 12, Retro.DIM, 0, 14);
        EditText name = Retro.field(this, settings.get("room", "Sala de " + profile.name()), "Mi sala", 24);
        list.addView(name, Retro.gap(this, 6));
        label("Contraseña (opcional; vacía = cualquiera puede entrar)", 12, Retro.DIM, 0, 14);
        EditText password = Retro.field(this, settings.get("password", ""), "sin contraseña", 24);
        list.addView(password, Retro.gap(this, 6));

        button("ABRIR POR INTERNET", "Tu amigo está en otra casa", 0xFFA8174F, Retro.YELLOW, () -> {
            String pass = password.getText().toString().trim();
            if (!pass.isEmpty() && pass.length() < 4) {
                Retro.message(this, "CONTRASEÑA", "Usa al menos 4 caracteres, o déjala vacía.");
                return;
            }
            settings.set("password", pass);
            host("host-net", name, pass);
        });
        button("ABRIR EN MI WI-FI", "Los dos en la misma red, sin contraseña", 0xFF146B73, Retro.CYAN,
                () -> host("host", name, ""));
        back();
    }

    private void host(String mode, EditText input, String password) {
        String name = input.getText().toString().trim();
        if (name.isEmpty()) name = "Sala de " + Build.MODEL;
        settings.set("room", name);
        screen = Screen.ONLINE;
        startActivity(new Intent(this, GameActivity.class).putExtra("game", chosen.id)
                .putExtra("online", mode).putExtra("room", name).putExtra("password", password));
    }

    private void rooms() {
        label("SALAS", 34, Retro.YELLOW, Retro.PINK, 0);
        roomStatus = label("Buscando…", 13, Retro.CYAN, 0, 4);
        roomList = Retro.column(this);
        list.addView(roomList, Retro.gap(this, 0));
        back();

        lanRooms = new ArrayList<>();
        netRooms = new ArrayList<>();
        netOk = true;
        roomKey = null;
        try {
            lanSearch = Lobby.search(found -> runOnUiThread(() -> {
                lanRooms = found;
                showRooms();
            }));
        } catch (IOException ignored) { }
        netSearch = Relay.browse(found -> runOnUiThread(() -> {
            netOk = found != null;
            netRooms = found == null ? new ArrayList<>() : found;
            showRooms();
        }));
    }

    private void showRooms() {
        if (screen != Screen.ROOMS || netSearch == null) return;
        StringBuilder key = new StringBuilder();
        for (Lobby.Room r : lanRooms) key.append(r.address).append(r.name).append(';');
        for (Relay.Room r : netRooms) key.append(r.id).append(';');
        boolean none = lanRooms.isEmpty() && netRooms.isEmpty();
        roomStatus.setText(!netOk && none ? "Sin conexión con el servidor de salas. Revisa tu internet."
                : none ? "Buscando… Tu amigo debe abrir una sala." : "Toca una sala para entrar");
        // Solo se redibuja si cambia la lista, para no perder el toque
        if (key.toString().equals(roomKey)) return;
        roomKey = key.toString();
        roomList.removeAllViews();
        for (Lobby.Room r : lanRooms) {
            roomList.addView(Retro.button(this, r.name, "Wi-Fi · " + title(r.game), 0xFF146B73, Retro.CYAN,
                    () -> enter(r.game, "join", i -> i.putExtra("address", r.address))), Retro.gap(this, 10));
        }
        for (Relay.Room r : netRooms) {
            roomList.addView(Retro.button(this, r.name, (r.locked ? "Internet con contraseña · " : "Internet abierta · ")
                    + title(r.game), 0xFF3B2D86, Retro.PINK, () -> askPassword(r)), Retro.gap(this, 10));
        }
    }

    private void askPassword(Relay.Room r) {
        if (!r.locked) {
            enter(r.game, "join-net", i -> i.putExtra("server", r.server).putExtra("room", r.id)
                    .putExtra("password", ""));
            return;
        }
        EditText input = Retro.field(this, "", "contraseña", 24);
        Retro.dialog(this, r.name, input, new String[] {"ENTRAR", "CANCELAR"}, n -> {
            if (n != 0) return;
            String pass = input.getText().toString().trim();
            enter(r.game, "join-net", i -> i.putExtra("server", r.server).putExtra("room", r.id)
                    .putExtra("password", pass));
        }, null);
    }

    private void enter(String gameId, String mode, Consumer<Intent> extras) {
        for (Library.Game g : readyGames()) {
            if (!g.id.equals(gameId)) continue;
            Intent i = new Intent(this, GameActivity.class).putExtra("game", g.id).putExtra("online", mode);
            extras.accept(i);
            screen = Screen.ONLINE;
            startActivity(i);
            return;
        }
        Retro.message(this, "TE FALTA EL JUEGO", "Esa sala usa " + title(gameId) + ". Agrega sus archivos.");
    }

    private void joinByIp(Library.Game g) {
        EditText input = Retro.field(this, settings.get("address", ""), "192.168.1.20", 40);
        Retro.dialog(this, "IP DEL ANFITRIÓN", input, new String[] {"CONECTAR", "CANCELAR"}, n -> {
            String address = input.getText().toString().trim();
            if (n != 0 || address.isEmpty()) return;
            settings.set("address", address);
            startActivity(new Intent(this, GameActivity.class).putExtra("game", g.id)
                    .putExtra("online", "join").putExtra("address", address));
        }, null);
    }

    private void stopSearch() {
        if (lanSearch != null) lanSearch.close();
        lanSearch = null;
        Relay old = netSearch;
        netSearch = null;
        // Cerrar una conexion cifrada usa la red: fuera del hilo de la interfaz
        if (old != null) new Thread(old::close).start();
    }

    // ---------- Archivos ----------

    private void about() {
        String license;
        try (InputStream in = getAssets().open("FBNEO-LICENSE.txt")) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            copy(in, out);
            license = out.toString("UTF-8");
        } catch (IOException e) {
            license = "https://github.com/libretro/FBNeo/blob/master/src/license.txt";
        }
        TextView text = new TextView(this);
        text.setText("Usa el emulador FinalBurn Neo (https://github.com/libretro/FBNeo). "
                + "Gratis y sin fines de lucro.\n\n" + license);
        text.setTextColor(Retro.WHITE);
        text.setTextSize(12);
        Retro.dialog(this, "KOF HUB", text, new String[] {"CERRAR"}, null, null);
    }

    private void pick() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, PICK);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (result != RESULT_OK || data == null) return;
        if (request == PICK_COVER) {
            if (coverFor != null && data.getData() != null && !covers.set(coverFor, data.getData()))
                Retro.message(this, "UPS", "No pude leer esa imagen.");
            return;
        }
        if (request == PICK_PACK) {
            if (data.getData() != null) importPack(data.getData());
            return;
        }
        if (request != PICK) return;
        List<Uri> uris = new ArrayList<>();
        ClipData clip = data.getClipData();
        if (clip != null)
            for (int i = 0; i < clip.getItemCount(); i++) uris.add(clip.getItemAt(i).getUri());
        else if (data.getData() != null) uris.add(data.getData());
        if (uris.isEmpty()) return;

        Dialog wait = Retro.dialog(this, "COPIANDO…", null, new String[0], null, null);
        wait.setCancelable(false);
        File dir = roms();
        new Thread(() -> {
            StringBuilder report = new StringBuilder();
            for (Uri uri : uris) report.append(add(uri, dir)).append("\n\n");
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                wait.dismiss();
                go(Screen.HOME);
                Retro.message(this, "ARCHIVOS", report.toString().trim());
            });
        }).start();
    }
    private void importPack(Uri uri) {
        Dialog wait = Retro.dialog(this, "IMPORTANDO…", null, new String[0], null, null);
        wait.setCancelable(false);
        new Thread(() -> {
            String report;
            try {
                int n = covers.importPack(uri);
                report = n > 0 ? "Carátulas importadas: " + n
                        : "No encontré imágenes con nombre de juego. Debe ser un .zip (no .7z ni .rar) "
                        + "con archivos como kof2002.png.";
            } catch (IOException | RuntimeException e) {
                report = "No pude leer el paquete. ¿Es un .zip completo?";
            }
            String text = report;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                wait.dismiss();
                covers.reload();
                Retro.message(this, "CARÁTULAS", text);
            });
        }).start();
    }

    private String add(Uri uri, File dir) {
        String name = uri.getLastPathSegment();
        try (Cursor c = getContentResolver().query(uri, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) name = c.getString(0);
        } catch (RuntimeException ignored) { }
        if (name == null) name = "archivo";

        File tmp = new File(getCacheDir(), "import.zip");
        try {
            try (InputStream in = getContentResolver().openInputStream(uri);
                 OutputStream out = new FileOutputStream(tmp)) {
                copy(in, out);
            }
            List<String> targets = library.classify(Library.crcs(tmp), name);
            if (targets.isEmpty()) return "✗ " + name + ": no es un juego de Neo Geo ni la BIOS";
            for (String t : targets) {
                File dest = new File(dir, t + ".zip");
                // Un set de juego con BIOS dentro no debe reemplazar tu neogeo.zip
                if (dest.exists() && t.equals("neogeo") && targets.size() > 1) continue;
                // No pisar un archivo mas completo con uno que trae menos
                if (dest.exists() && !Library.crcs(tmp).containsAll(Library.crcs(dest))
                        && Library.crcs(dest).containsAll(Library.crcs(tmp))) continue;
                Files.copy(tmp.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            return "✓ " + name + " → " + String.join(".zip, ", targets) + ".zip";
        } catch (IOException | RuntimeException e) {
            return "✗ " + name + ": no se pudo leer (¿es un .zip? los .7z y .rar no sirven)";
        } finally {
            tmp.delete();
        }
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[1 << 16];
        for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
    }
}
