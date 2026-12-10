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
import java.util.List;
import java.util.function.Consumer;

/** El hub: juegos, salas en linea y ajustes. */
public class MainActivity extends Activity {
    private static final int PICK = 1;
    private enum Screen { HOME, ONLINE, CREATE, ROOMS, SETTINGS }

    private Screen screen = Screen.HOME;
    private Settings settings;
    private LinearLayout list;
    private ScrollView scroll;
    private RomSets.Game chosen;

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
        center.addView(list, new FrameLayout.LayoutParams(width, -2, android.view.Gravity.CENTER_HORIZONTAL));
        scroll.addView(center);
        root.addView(scroll);
        root.setFitsSystemWindows(true);
        root.setBackgroundColor(Retro.NIGHT);
        setContentView(root);
    }

    // El juego corre en otro proceso; al volver se redibuja
    @Override protected void onResume() {
        super.onResume();
        settings = new Settings(this);
        go(screen);
    }

    @Override protected void onStop() {
        super.onStop();
        stopSearch();
    }

    @Override public void onBackPressed() {
        if (screen == Screen.HOME) super.onBackPressed();
        else go(screen == Screen.ONLINE || screen == Screen.SETTINGS ? Screen.HOME : Screen.ONLINE);
    }

    private void go(Screen next) {
        boolean same = next == screen;
        screen = next;
        stopSearch();
        hideKeyboard();
        list.removeAllViews();
        switch (next) {
            case HOME: home(); break;
            case ONLINE: online(); break;
            case CREATE: create(); break;
            case ROOMS: rooms(); break;
            case SETTINGS: settingsScreen(); break;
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

    // ---------- Inicio ----------

    private void home() {
        label("KOF HUB", 46, Retro.YELLOW, Retro.PINK, 0);
        label("★ ARCADE EN TU BOLSILLO ★", 13, Retro.CYAN, 0, 0);
        ImageView art = new ImageView(this);
        art.setImageResource(R.drawable.arcade);
        art.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, Retro.dp(this, 170));
        p.topMargin = Retro.dp(this, 8);
        list.addView(art, p);

        boolean any = false;
        for (RomSets.Game g : RomSets.GAMES) {
            if (!new File(roms(), g.id + ".zip").exists()) continue;
            String missing = RomSets.missing(roms(), g);
            // kof2002.zip tambien sirve de apoyo a Magic Plus: solo se lista si es jugable
            if (g.id.equals("kof2002") && missing != null) continue;
            any = true;
            button("▶ " + g.title.toUpperCase(), missing == null ? "1 jugador · listo" : missing,
                    missing == null ? 0xFFA8174F : 0xFF4A3A33, missing == null ? Retro.YELLOW : 0xFF9C8B80,
                    () -> play(g, missing));
        }
        if (!any) {
            label("Agrega tus archivos .zip sin descomprimir:\nkf2k2mp.zip (juego)\nkof2002.zip (gráficos)\n"
                    + "neogeo.zip (BIOS)\nLa app no incluye juegos.", 13, Retro.WHITE, 0, 10);
        }
        if (any) button("2 JUGADORES EN LÍNEA", "A distancia o en tu Wi-Fi", 0xFF146B73, Retro.CYAN,
                () -> go(Screen.ONLINE));
        button("+ AGREGAR ARCHIVOS", null, 0xFF2E3A9E, Retro.CYAN, this::pick);
        button("⚙ AJUSTES", null, 0xFF3B2D86, Retro.PINK, () -> go(Screen.SETTINGS));
        button("ACERCA DE", null, 0xFF1B1340, 0xFF6D63A8, this::about);
    }

    private void play(RomSets.Game g, String missing) {
        Intent i = new Intent(this, GameActivity.class).putExtra("game", g.id);
        if (missing == null) {
            startActivity(i);
            return;
        }
        Retro.dialog(this, "FALTAN ARCHIVOS", new Retro.Text(this, missing, 13, Retro.WHITE, 0, false),
                new String[] {"AGREGAR", "INTENTAR IGUAL"}, n -> {
                    if (n == 0) pick();
                    else startActivity(i);
                }, null);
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
        if (RomSets.hasConsoleBios(roms())) {
            boolean console = settings.flag("console", false);
            option("MODO", console ? "CONSOLA" : "ARCADE",
                    console ? "Sin monedas (solo 1 teléfono)" : "MONEDA y luego START",
                    () -> toggle("console", false));
        }
        back();
    }

    // ---------- En linea ----------

    private List<RomSets.Game> readyGames() {
        List<RomSets.Game> ready = new ArrayList<>();
        for (RomSets.Game g : RomSets.GAMES)
            if (new File(roms(), g.id + ".zip").exists() && RomSets.missing(roms(), g) == null) ready.add(g);
        return ready;
    }

    private static String title(String id) {
        for (RomSets.Game g : RomSets.GAMES)
            if (g.id.equals(id)) return g.title;
        return "Juego desconocido";
    }

    private void online() {
        label("EN LÍNEA", 34, Retro.YELLOW, Retro.PINK, 0);
        label("Uno crea la sala y el otro la elige", 13, Retro.CYAN, 0, 4);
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

    private void chooseGame(Consumer<RomSets.Game> then) {
        List<RomSets.Game> ready = readyGames();
        if (ready.isEmpty()) {
            Retro.message(this, "UPS", "Primero completa los archivos del juego.");
        } else if (ready.size() == 1) {
            then.accept(ready.get(0));
        } else {
            String[] titles = new String[ready.size()];
            for (int i = 0; i < titles.length; i++) titles[i] = ready.get(i).title;
            Retro.dialog(this, "¿QUÉ JUEGO?", null, titles, i -> then.accept(ready.get(i)), null);
        }
    }

    private void create() {
        if (chosen == null) {
            go(Screen.ONLINE);
            return;
        }
        label("CREAR SALA", 34, Retro.YELLOW, Retro.PINK, 0);
        label(chosen.title, 13, Retro.CYAN, 0, 0);
        label("Nombre de la sala (lo ven otros)", 12, Retro.DIM, 0, 14);
        EditText name = Retro.field(this, settings.get("room", "Sala de " + Build.MODEL), "Mi sala", 24);
        list.addView(name, Retro.gap(this, 6));
        label("Contraseña (dísela a tu amigo)", 12, Retro.DIM, 0, 14);
        EditText password = Retro.field(this, settings.get("password", ""), "mínimo 4 caracteres", 24);
        list.addView(password, Retro.gap(this, 6));

        button("ABRIR POR INTERNET", "Tu amigo está en otra casa", 0xFFA8174F, Retro.YELLOW, () -> {
            String pass = password.getText().toString().trim();
            if (pass.length() < 4) {
                Retro.message(this, "CONTRASEÑA", "Escribe al menos 4 caracteres.");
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
            roomList.addView(Retro.button(this, r.name, "Internet · " + title(r.game), 0xFF3B2D86, Retro.PINK,
                    () -> askPassword(r)), Retro.gap(this, 10));
        }
    }

    private void askPassword(Relay.Room r) {
        EditText input = Retro.field(this, "", "contraseña", 24);
        Retro.dialog(this, r.name, input, new String[] {"ENTRAR", "CANCELAR"}, n -> {
            if (n != 0) return;
            String pass = input.getText().toString().trim();
            enter(r.game, "join-net", i -> i.putExtra("server", r.server).putExtra("room", r.id)
                    .putExtra("password", pass));
        }, null);
    }

    private void enter(String gameId, String mode, Consumer<Intent> extras) {
        for (RomSets.Game g : readyGames()) {
            if (!g.id.equals(gameId)) continue;
            Intent i = new Intent(this, GameActivity.class).putExtra("game", g.id).putExtra("online", mode);
            extras.accept(i);
            screen = Screen.ONLINE;
            startActivity(i);
            return;
        }
        Retro.message(this, "TE FALTA EL JUEGO", "Esa sala usa " + title(gameId) + ". Agrega sus archivos.");
    }

    private void joinByIp(RomSets.Game g) {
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
        android.widget.TextView text = new android.widget.TextView(this);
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
        if (request != PICK || result != RESULT_OK || data == null) return;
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
            List<String> targets = RomSets.classify(RomSets.crcs(tmp), name);
            if (targets.isEmpty()) return "✗ " + name + ": no es un set de KOF 2002 ni la BIOS";
            for (String t : targets) {
                File dest = new File(dir, t + ".zip");
                // Un set de juego con BIOS dentro no debe reemplazar tu neogeo.zip
                if (dest.exists() && t.equals("neogeo") && targets.size() > 1) continue;
                // No pisar un archivo mas completo con uno que trae menos
                if (dest.exists() && !RomSets.crcs(tmp).containsAll(RomSets.crcs(dest))
                        && RomSets.crcs(dest).containsAll(RomSets.crcs(tmp))) continue;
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
