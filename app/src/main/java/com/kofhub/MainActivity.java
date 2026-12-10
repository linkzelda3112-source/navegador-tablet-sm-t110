package com.kofhub;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/** El hub: tus juegos y el boton para agregar archivos. */
public class MainActivity extends Activity {
    private static final int PICK = 1;
    private LinearLayout list;
    private SharedPreferences prefs;
    private AlertDialog roomsDialog;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("kof", MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xFF0E0B16);
        scroll.setFitsSystemWindows(true);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(20), dp(20), dp(20), dp(20));
        scroll.addView(list);
        setContentView(scroll);
        show();
    }

    // El juego corre en otro proceso; al volver se redibuja la lista
    @Override protected void onResume() { super.onResume(); show(); }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private File roms() {
        File f = new File(getFilesDir(), "roms");
        f.mkdirs();
        return f;
    }

    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private void card(String title, String detail, int from, int to, View.OnClickListener click) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(14), dp(18), dp(14));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {from, to});
        bg.setCornerRadius(dp(16));
        box.setBackground(bg);
        TextView t = text(title, 18, 0xFFFFFFFF);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(t);
        box.addView(text(detail, 13, 0xDDFFFFFF));
        box.setOnClickListener(click);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(12);
        list.addView(box, p);
    }

    private void show() {
        list.removeAllViews();
        TextView title = text("KOF HUB", 34, 0xFFFF7043);
        title.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD_ITALIC));
        title.setGravity(Gravity.CENTER);
        list.addView(title);

        boolean any = false;
        for (RomSets.Game g : RomSets.GAMES) {
            if (!new File(roms(), g.id + ".zip").exists()) continue;
            String missing = RomSets.missing(roms(), g);
            // kof2002.zip tambien sirve de apoyo a Magic Plus: solo se lista si es jugable
            if (g.id.equals("kof2002") && missing != null) continue;
            any = true;
            card("▶  " + g.title, missing == null ? "Listo para jugar" : missing,
                    missing == null ? 0xFFB71C1C : 0xFF4E342E, missing == null ? 0xFFE65100 : 0xFF6D4C41,
                    v -> play(g, missing));
        }
        if (!any) {
            TextView help = text("Agrega tus propios archivos .zip (no los descomprimas):\n\n"
                    + "• kf2k2mp.zip — Magic Plus\n• kof2002.zip — gráficos y sonido\n• neogeo.zip — BIOS\n\n"
                    + "Se reconocen por su contenido, aunque tengan otro nombre. "
                    + "La app no incluye juegos ni BIOS.", 15, 0xFFD7CCC8);
            help.setPadding(0, dp(18), 0, 0);
            list.addView(help);
        }
        if (any) card("🌐  Jugar en línea", "Crea una sala o entra a una de la lista",
                0xFF004D40, 0xFF00897B, v -> online());
        card("＋  Agregar archivos", "Puedes elegir varios a la vez", 0xFF283593, 0xFF1565C0, v -> pick());
        if (RomSets.hasConsoleBios(roms())) {
            boolean console = prefs.getBoolean("console", false);
            card(console ? "Modo consola" : "Modo arcade",
                    console ? "Sin monedas. Toca para cambiar." : "Usa MONEDA y luego START. Toca para cambiar.",
                    0xFF263238, 0xFF37474F, v -> {
                        prefs.edit().putBoolean("console", !console).apply();
                        show();
                    });
        }
        card("Acerca de", "FinalBurn Neo y su licencia", 0xFF212121, 0xFF303030, v -> about());
    }

    private void play(RomSets.Game g, String missing) {
        Intent i = new Intent(this, GameActivity.class).putExtra("game", g.id);
        if (missing == null) {
            startActivity(i);
            return;
        }
        new AlertDialog.Builder(this).setTitle(g.title).setMessage(missing)
                .setPositiveButton("Agregar archivos", (d, w) -> pick())
                .setNegativeButton("Intentar de todos modos", (d, w) -> startActivity(i))
                .show();
    }

    private List<RomSets.Game> readyGames() {
        List<RomSets.Game> ready = new ArrayList<>();
        for (RomSets.Game g : RomSets.GAMES)
            if (new File(roms(), g.id + ".zip").exists() && RomSets.missing(roms(), g) == null) ready.add(g);
        return ready;
    }

    private static String[] titles(List<RomSets.Game> games) {
        String[] out = new String[games.size()];
        for (int i = 0; i < out.length; i++) out[i] = games.get(i).title;
        return out;
    }

    private void message(String title, String text) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(text)
                .setPositiveButton("Entendido", null).show();
    }

    private void online() {
        if (readyGames().isEmpty()) {
            message("Jugar en línea", "Primero completa los archivos del juego.");
            return;
        }
        String[] items = {"Ver salas", "Crear sala", "Entrar con IP", "¿Cómo conectarnos?"};
        new AlertDialog.Builder(this).setTitle("Jugar en línea").setItems(items, (d, i) -> {
            if (i == 0) rooms();
            else if (i == 1) chooseGame(this::create);
            else if (i == 2) chooseGame(this::join);
            else message("Cómo conectarse", "Misma red Wi-Fi (o el punto de acceso de un teléfono): uno "
                    + "toca “Crear sala” y el otro “Ver salas”.\n\n"
                    + "A distancia: instalen los dos una VPN de red privada como Tailscale o ZeroTier, "
                    + "entren a la misma red y usen “Entrar con IP” (la lista puede no ver la VPN).\n\n"
                    + "Los dos necesitan la misma versión de la app y los mismos archivos.");
        }).show();
    }

    private void chooseGame(java.util.function.Consumer<RomSets.Game> then) {
        List<RomSets.Game> ready = readyGames();
        if (ready.size() == 1) then.accept(ready.get(0));
        else new AlertDialog.Builder(this).setTitle("¿Qué juego?")
                .setItems(titles(ready), (d, i) -> then.accept(ready.get(i))).show();
    }

    private void create(RomSets.Game g) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setFilters(new InputFilter[] {new InputFilter.LengthFilter(24)});
        input.setText(prefs.getString("room", "Sala de " + Build.MODEL));
        new AlertDialog.Builder(this).setTitle("Nombre de tu sala").setView(input)
                .setPositiveButton("Abrir sala", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) name = "Sala de " + Build.MODEL;
                    prefs.edit().putString("room", name).apply();
                    startActivity(new Intent(this, GameActivity.class).putExtra("game", g.id)
                            .putExtra("online", "host").putExtra("room", name));
                })
                .setNegativeButton("Cancelar", null).show();
    }

    /** Lista en vivo de las salas abiertas en la red. */
    private void rooms() {
        List<Lobby.Room> found = new ArrayList<>();
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1);
        ListView view = new ListView(this);
        view.setAdapter(adapter);
        TextView empty = text("Buscando salas…\nEl otro jugador debe tocar “Crear sala” "
                + "y estar en tu misma red.", 15, 0xFFD7CCC8);
        empty.setPadding(dp(24), dp(16), dp(24), dp(16));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.addView(empty);
        box.addView(view);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Salas disponibles").setView(box)
                .setNegativeButton("Cerrar", null).create();

        Lobby search;
        try {
            search = Lobby.search(list -> runOnUiThread(() -> {
                found.clear();
                found.addAll(list);
                adapter.clear();
                for (Lobby.Room r : list) adapter.add("🎮  " + r.name + "\n" + title(r.game));
                empty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
            }));
        } catch (IOException e) {
            message("Salas", "No se pudo buscar en la red.");
            return;
        }
        view.setOnItemClickListener((parent, v, i, id) -> {
            if (i >= found.size()) return;
            Lobby.Room r = found.get(i);
            dialog.dismiss();
            for (RomSets.Game g : readyGames()) {
                if (g.id.equals(r.game)) {
                    startActivity(new Intent(this, GameActivity.class).putExtra("game", g.id)
                            .putExtra("online", "join").putExtra("address", r.address));
                    return;
                }
            }
            message("Te falta el juego", "Esa sala usa " + title(r.game) + ". Agrega sus archivos primero.");
        });
        dialog.setOnDismissListener(d -> {
            search.close();
            roomsDialog = null;
        });
        roomsDialog = dialog;
        dialog.show();
    }

    private static String title(String id) {
        for (RomSets.Game g : RomSets.GAMES)
            if (g.id.equals(id)) return g.title;
        return id;
    }

    // Al salir de la pantalla se cierra la lista para no seguir buscando
    @Override protected void onStop() {
        super.onStop();
        if (roomsDialog != null) roomsDialog.dismiss();
    }

    private void join(RomSets.Game g) {
        EditText input = new EditText(this);
        input.setHint("192.168.1.20");
        input.setSingleLine(true);
        input.setText(prefs.getString("address", ""));
        new AlertDialog.Builder(this).setTitle("IP del anfitrión").setView(input)
                .setPositiveButton("Conectar", (d, w) -> {
                    String address = input.getText().toString().trim();
                    if (address.isEmpty()) return;
                    prefs.edit().putString("address", address).apply();
                    startActivity(new Intent(this, GameActivity.class).putExtra("game", g.id)
                            .putExtra("online", "join").putExtra("address", address));
                })
                .setNegativeButton("Cancelar", null).show();
    }

    private void about() {
        String license;
        try (InputStream in = getAssets().open("FBNEO-LICENSE.txt")) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            copy(in, out);
            license = out.toString("UTF-8");
        } catch (IOException e) {
            license = "https://github.com/libretro/FBNeo/blob/master/src/license.txt";
        }
        new AlertDialog.Builder(this).setTitle("KOF Hub")
                .setMessage("Usa el emulador FinalBurn Neo (https://github.com/libretro/FBNeo). "
                        + "Gratis y sin fines de lucro.\n\n" + license)
                .setPositiveButton("Cerrar", null).show();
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

        AlertDialog wait = new AlertDialog.Builder(this).setMessage("Copiando archivos…")
                .setCancelable(false).show();
        File dir = roms();
        new Thread(() -> {
            StringBuilder report = new StringBuilder();
            for (Uri uri : uris) report.append(add(uri, dir)).append("\n\n");
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                wait.dismiss();
                show();
                new AlertDialog.Builder(this).setMessage(report.toString().trim())
                        .setPositiveButton("Entendido", null).show();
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
