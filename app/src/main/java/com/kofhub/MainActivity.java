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
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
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
        if (any) card("🌐  Jugar en línea", "Dos jugadores: uno crea la partida y el otro se une",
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

    private void online() {
        List<RomSets.Game> ready = new ArrayList<>();
        List<String> titles = new ArrayList<>();
        for (RomSets.Game g : RomSets.GAMES) {
            if (new File(roms(), g.id + ".zip").exists() && RomSets.missing(roms(), g) == null) {
                ready.add(g);
                titles.add(g.title);
            }
        }
        if (ready.isEmpty()) {
            new AlertDialog.Builder(this).setMessage("Primero completa los archivos del juego.")
                    .setPositiveButton("Entendido", null).show();
        } else if (ready.size() == 1) {
            role(ready.get(0));
        } else {
            new AlertDialog.Builder(this).setTitle("¿Qué juego? (el mismo en los dos)")
                    .setItems(titles.toArray(new String[0]), (d, i) -> role(ready.get(i))).show();
        }
    }

    private void role(RomSets.Game g) {
        String[] items = {"Crear partida (soy el jugador 1)", "Unirme (soy el jugador 2)", "¿Cómo conectarnos?"};
        new AlertDialog.Builder(this).setTitle(g.title).setItems(items, (d, i) -> {
            if (i == 0) {
                startActivity(new Intent(this, GameActivity.class)
                        .putExtra("game", g.id).putExtra("online", "host"));
            } else if (i == 1) {
                join(g);
            } else {
                new AlertDialog.Builder(this).setTitle("Cómo conectarse")
                        .setMessage("Misma red Wi-Fi (o el punto de acceso de un teléfono): el anfitrión "
                                + "crea la partida y el otro escribe la IP que aparece en pantalla.\n\n"
                                + "A distancia: instalen los dos una VPN de red privada como Tailscale o "
                                + "ZeroTier, entren a la misma red y usen la IP de la VPN.\n\n"
                                + "Los dos necesitan la misma versión de la app y los mismos archivos.")
                        .setPositiveButton("Entendido", null).show();
            }
        }).show();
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
