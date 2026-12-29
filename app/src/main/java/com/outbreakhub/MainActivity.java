package com.outbreakhub;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.FeatureInfo;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.FileInputStream;

public class MainActivity extends Activity {
    private static final String EMULATOR = "xyz.aethersx2.android";
    private static final String[] TITLES = {"Outbreak · File #1", "Outbreak · File #2"};
    private static final String[] SERIALS = {DiscCheck.FILE1, DiscCheck.FILE2};
    private static final String[] PAL = {"SLES-51589", "SLES-53319"};
    private static final String[] VERSIONS = {"2.00", "1.05"};

    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("hub", MODE_PRIVATE);
        draw();
    }

    private void draw() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(40), dp(18), dp(30));
        root.addView(text("OUTBREAK HUB", 30, "#E8D8C8"));
        root.addView(text("Tus discos, en un solo lugar. El port nativo todavía no existe: "
                + "por ahora se juega con NetherSX2.", 14, "#A89890"));
        for (int i = 0; i < 2; i++) root.addView(card(i));
        root.addView(button("Revisar mi teléfono", v -> phoneReport()));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
    }

    private View card(int i) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(12));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor(i == 0 ? "#4A1512" : "#12303A"), Color.parseColor("#0D0B0C")});
        bg.setCornerRadius(dp(16));
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(16);
        card.setLayoutParams(lp);
        card.addView(text(TITLES[i], 21, "#FFFFFF"));
        String uri = prefs.getString("iso" + i, null);
        card.addView(text(uri == null ? "Sin disco. Necesita " + SERIALS[i] + " (NTSC-U) o " + PAL[i] + " (PAL)"
                : prefs.getString("info" + i, ""), 13, "#C8BCB4"));
        card.addView(button(uri == null ? "Elegir ISO" : "Cambiar ISO", v -> pick(i)));
        if (uri != null) card.addView(button("Jugar", v -> play(Uri.parse(uri))));
        return card;
    }

    private void pick(int slot) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, slot);
    }

    @Override
    protected void onActivityResult(int slot, int result, Intent data) {
        super.onActivityResult(slot, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null || slot > 1) return;
        Uri uri = data.getData();
        try (ParcelFileDescriptor fd = getContentResolver().openFileDescriptor(uri, "r");
             FileInputStream in = new FileInputStream(fd.getFileDescriptor())) {
            DiscCheck.Disc disc = DiscCheck.read(in.getChannel());
            boolean pal = disc.serial.equals(PAL[slot]);
            if (!pal && !disc.serial.equals(SERIALS[slot])) {
                message("Ese no es el disco", "Encontré " + disc.serial + " y aquí va " + SERIALS[slot] + ".");
                return;
            }
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            String info = "✓ " + disc.serial + " versión " + disc.version
                    + (pal ? " (PAL: sirve en el emulador, no en reo)"
                    : disc.version.equals(VERSIONS[slot]) ? "" : " (reo pide la " + VERSIONS[slot] + ")");
            prefs.edit().putString("iso" + slot, uri.toString()).putString("info" + slot, info).apply();
            draw();
        } catch (Exception e) {
            message("No pude leer el archivo", String.valueOf(e.getMessage()));
        }
    }

    private void play(Uri iso) {
        Intent open = getPackageManager().getLaunchIntentForPackage(EMULATOR);
        if (open == null) {
            message("Falta NetherSX2", "Instálalo, agrega la carpeta de tus juegos y vuelve a tocar Jugar.");
            return;
        }
        try {
            Intent direct = new Intent(Intent.ACTION_MAIN);
            direct.setClassName(EMULATOR, EMULATOR + ".EmulationActivity");
            direct.putExtra("bootPath", iso.toString());
            direct.setData(iso);
            direct.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(direct);
        } catch (Exception e) {
            startActivity(open);
        }
    }

    private void phoneReport() {
        ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mem = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mem);
        int vulkan = 0;
        for (FeatureInfo f : getPackageManager().getSystemAvailableFeatures())
            if ("android.hardware.vulkan.version".equals(f.name)) vulkan = f.version;
        message("Tu teléfono", Build.MODEL
                + "\nProcesador: " + Build.HARDWARE
                + "\nArquitectura: " + Build.SUPPORTED_ABIS[0]
                + "\nRAM: " + String.format("%.1f GB", mem.totalMem / 1e9)
                + "\nVulkan: " + (vulkan == 0 ? "no disponible" : (vulkan >> 22) + "." + ((vulkan >> 12) & 0x3ff))
                + "\nOpenGL ES: " + am.getDeviceConfigurationInfo().getGlEsVersion()
                + "\n\nManda una captura de esto para evaluar el port.");
    }

    private void message(String title, String body) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(body).setPositiveButton("OK", null).show();
    }

    private TextView text(String s, int size, String color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(Color.parseColor(color));
        t.setPadding(0, 0, 0, dp(6));
        return t;
    }

    private Button button(String label, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(label);
        b.setGravity(Gravity.CENTER);
        b.setOnClickListener(click);
        return b;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
