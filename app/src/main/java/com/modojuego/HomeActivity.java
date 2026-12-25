package com.modojuego;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.app.role.RoleManager;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.text.Collator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

public class HomeActivity extends Activity {
    private static final int PEDIR_ROM = 2, PEDIR_CARATULA = 3, PEDIR_ROL = 4;
    private static final int ACENTO = 0xFF00E5FF;

    private List<Datos.Juego> juegos;
    private GridLayout rejilla;
    private Button botonModo;
    private TextView bateria;
    private int caratulaPara = -1;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        if (estado != null) caratulaPara = estado.getInt("caratulaPara", -1);
        construir();
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("caratulaPara", caratulaPara);
    }

    @Override
    protected void onResume() {
        super.onResume();
        juegos = Datos.cargar(this);
        pintar();
    }

    @Override
    public void onWindowFocusChanged(boolean foco) {
        super.onWindowFocusChanged(foco);
        if (!foco) return;
        WindowInsetsController w = getWindow().getInsetsController();
        if (w != null) {
            w.hide(WindowInsets.Type.systemBars());
            w.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // En modo juego, "atrás" no sale del menú.
        if (!Datos.activo(this)) super.onBackPressed();
    }

    // ---------- Interfaz ----------

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static GradientDrawable fondo(int color, float radio) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radio);
        return g;
    }

    private TextView texto(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    private Button boton(String s, Runnable accion) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setOnClickListener(v -> accion.run());
        return b;
    }

    private void construir() {
        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);
        raiz.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF0B1020, 0xFF1A1038}));
        raiz.setPadding(dp(32), dp(12), dp(32), dp(8));

        LinearLayout arriba = new LinearLayout(this);
        arriba.setGravity(Gravity.CENTER_VERTICAL);
        arriba.addView(texto("MODO JUEGO", 22, ACENTO), new LinearLayout.LayoutParams(0, -2, 1));
        bateria = texto("", 16, Color.WHITE);
        bateria.setPadding(0, 0, dp(16), 0);
        arriba.addView(bateria);
        TextClock reloj = new TextClock(this);
        reloj.setTextSize(18);
        reloj.setTextColor(Color.WHITE);
        arriba.addView(reloj);
        raiz.addView(arriba);

        ScrollView scroll = new ScrollView(this);
        rejilla = new GridLayout(this);
        rejilla.setColumnCount(5);
        scroll.addView(rejilla);
        raiz.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout abajo = new LinearLayout(this);
        abajo.setGravity(Gravity.CENTER);
        abajo.addView(boton("+ Agregar", this::agregar));
        abajo.addView(boton("Botón del control", this::elegirCombo));
        abajo.addView(boton("Permisos", this::permisos));
        botonModo = boton("", this::alternarModo);
        abajo.addView(botonModo);
        raiz.addView(abajo);
        setContentView(raiz);
    }

    private void pintar() {
        botonModo.setText(Datos.activo(this) ? "Salir del modo juego" : "Activar modo juego");
        int b = getSystemService(BatteryManager.class)
                .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        bateria.setText("Batería " + b + "%");

        rejilla.removeAllViews();
        int ancho = (getResources().getDisplayMetrics().widthPixels - dp(64)) / 5 - dp(12);
        for (int i = 0; i < juegos.size(); i++) rejilla.addView(tarjeta(i, ancho));
        if (juegos.isEmpty()) {
            TextView t = texto("Toca \"+ Agregar\" para poner tu primer juego.", 16, Color.LTGRAY);
            t.setPadding(0, dp(40), 0, 0);
            rejilla.addView(t);
        } else {
            rejilla.getChildAt(0).requestFocus();
        }
    }

    private View tarjeta(int indice, int ancho) {
        Datos.Juego j = juegos.get(indice);
        LinearLayout caja = new LinearLayout(this);
        caja.setOrientation(LinearLayout.VERTICAL);
        caja.setPadding(dp(4), dp(4), dp(4), dp(4));
        caja.setFocusable(true);
        caja.setClickable(true);
        caja.setBackground(fondo(0x22FFFFFF, dp(12)));
        caja.setOnFocusChangeListener((v, f) -> {
            v.setBackground(fondo(f ? ACENTO : 0x22FFFFFF, dp(12)));
            v.animate().scaleX(f ? 1.06f : 1f).scaleY(f ? 1.06f : 1f).setDuration(120);
        });
        caja.setOnClickListener(v -> jugar(j));
        caja.setOnLongClickListener(v -> {
            opciones(indice);
            return true;
        });
        caja.setOnKeyListener((v, k, e) -> {
            if (k == KeyEvent.KEYCODE_BUTTON_Y && e.getAction() == KeyEvent.ACTION_UP) {
                opciones(indice);
                return true;
            }
            return false;
        });

        FrameLayout marco = new FrameLayout(this);
        int h = (int) (ancho * 0.8f);
        Bitmap portada = leerImagen(j.caratula, ancho);
        ImageView img = new ImageView(this);
        if (portada != null) {
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setImageBitmap(portada);
        } else if (j.tipo.equals(Datos.APP)) {
            img.setPadding(dp(14), dp(14), dp(14), dp(14));
            try {
                img.setImageDrawable(getPackageManager().getApplicationIcon(j.paquete));
            } catch (PackageManager.NameNotFoundException e) {
                img.setImageResource(R.drawable.ic_launcher);
            }
        }
        marco.addView(img, new FrameLayout.LayoutParams(-1, -1));
        if (portada == null && !j.tipo.equals(Datos.APP)) {
            String etiqueta = j.tipo.equals(Datos.EMU) ? j.paquete : j.tipo;
            TextView t = texto(etiqueta.toUpperCase(), 28, Color.WHITE);
            t.setGravity(Gravity.CENTER);
            t.setBackground(fondo(etiqueta.equals(Datos.PSP) ? 0xFF283593 : 0xFF6A1B9A, dp(10)));
            marco.addView(t, new FrameLayout.LayoutParams(-1, -1));
        }
        caja.addView(marco, new LinearLayout.LayoutParams(-1, h));
        TextView nombre = texto(j.nombre, 12, Color.WHITE);
        nombre.setGravity(Gravity.CENTER);
        nombre.setSingleLine(true);
        nombre.setEllipsize(android.text.TextUtils.TruncateAt.END);
        caja.addView(nombre);

        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = ancho;
        lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        lp.setMargins(dp(6), dp(8), dp(6), dp(8));
        caja.setLayoutParams(lp);
        return caja;
    }

    private Bitmap leerImagen(String uri, int ancho) {
        if (uri.isEmpty()) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(Uri.parse(uri))) {
                BitmapFactory.decodeStream(in, null, o);
            }
            o.inSampleSize = 1;
            while (o.outWidth / (o.inSampleSize * 2) >= ancho) o.inSampleSize *= 2;
            o.inJustDecodeBounds = false;
            try (InputStream in = getContentResolver().openInputStream(Uri.parse(uri))) {
                return BitmapFactory.decodeStream(in, null, o);
            }
        } catch (Exception e) {
            return null;
        }
    }

    private void aviso(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    // ---------- Biblioteca ----------

    private void agregar() {
        String[] op = {"Juego instalado", "Juego de PSP o consola retro"};
        new AlertDialog.Builder(this).setTitle("Agregar").setItems(op, (d, i) -> {
            if (i == 0) {
                elegirApp("Elige el juego", (paquete, nombre) -> {
                    Datos.Juego j = new Datos.Juego();
                    j.paquete = paquete;
                    j.nombre = nombre;
                    nuevo(j);
                });
            } else {
                if (!Environment.isExternalStorageManager()) {
                    pedirArchivos();
                } else {
                    elegirArchivo(PEDIR_ROM, "*/*");
                }
            }
        }).show();
    }

    private void nuevo(Datos.Juego j) {
        juegos.add(j);
        Datos.guardar(this, juegos);
        pintar();
    }

    private void opciones(int i) {
        String[] op = {"Cambiar carátula", "Mover al principio", "Quitar del menú"};
        new AlertDialog.Builder(this).setTitle(juegos.get(i).nombre).setItems(op, (d, w) -> {
            if (w == 0) {
                caratulaPara = i;
                elegirArchivo(PEDIR_CARATULA, "image/*");
                return;
            }
            Datos.Juego j = juegos.remove(i);
            if (w == 1) juegos.add(0, j);
            Datos.guardar(this, juegos);
            pintar();
        }).show();
    }

    private interface AlElegirApp {
        void elegir(String paquete, String nombre);
    }

    private List<ResolveInfo> apps() {
        return getPackageManager().queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
    }

    private void elegirApp(String titulo, AlElegirApp accion) {
        PackageManager pm = getPackageManager();
        List<String[]> lista = new ArrayList<>();
        for (ResolveInfo r : apps()) {
            String p = r.activityInfo.packageName;
            if (!p.equals(getPackageName())) lista.add(new String[]{p, r.loadLabel(pm).toString()});
        }
        Collator orden = Collator.getInstance();
        lista.sort((a, b) -> orden.compare(a[1], b[1]));
        String[] nombres = new String[lista.size()];
        for (int i = 0; i < nombres.length; i++) nombres[i] = lista.get(i)[1];
        new AlertDialog.Builder(this).setTitle(titulo)
                .setItems(nombres, (d, i) -> accion.elegir(lista.get(i)[0], lista.get(i)[1])).show();
    }

    @SuppressWarnings("deprecation")
    private void elegirArchivo(int codigo, String tipo) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType(tipo);
        startActivityForResult(i, codigo);
    }

    @Override
    protected void onActivityResult(int codigo, int resultado, Intent datos) {
        super.onActivityResult(codigo, resultado, datos);
        if (codigo == PEDIR_ROL || resultado != RESULT_OK || datos == null || datos.getData() == null) return;
        Uri uri = datos.getData();
        try {
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException e) {
            aviso("Ese origen no permite guardar el archivo. Elígelo desde el almacenamiento del teléfono.");
            return;
        }
        juegos = Datos.cargar(this);
        if (codigo == PEDIR_CARATULA) {
            if (caratulaPara >= 0 && caratulaPara < juegos.size()) {
                juegos.get(caratulaPara).caratula = uri.toString();
                Datos.guardar(this, juegos);
                pintar();
            }
            return;
        }
        String ruta = Rutas.de(uri);
        if (ruta == null) {
            aviso("Elige el juego desde el almacenamiento del teléfono (no desde Drive u otra app).");
            return;
        }
        String archivo = ruta.substring(ruta.lastIndexOf('/') + 1);
        Sistemas.Sistema[] posibles = Sistemas.porExtension(archivo.substring(archivo.lastIndexOf('.') + 1));
        if (posibles.length == 0) {
            aviso("Ese tipo de archivo no está soportado. Si está en .zip o .7z, descomprímelo primero.");
            return;
        }
        Datos.Juego j = new Datos.Juego();
        j.tipo = Datos.EMU;
        j.uri = ruta;
        j.nombre = nombreArchivo(uri);
        if (posibles.length == 1) {
            j.paquete = posibles[0].getId();
            nuevo(j);
            return;
        }
        String[] nombres = new String[posibles.length];
        for (int i = 0; i < nombres.length; i++) nombres[i] = posibles[i].getNombre();
        new AlertDialog.Builder(this).setTitle("¿De qué consola es?").setItems(nombres, (d, i) -> {
            j.paquete = posibles[i].getId();
            nuevo(j);
        }).show();
    }

    private void pedirArchivos() {
        aviso("Activa \"acceso a todos los archivos\" para Modo Juego y vuelve a intentarlo.");
        startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:" + getPackageName())));
    }

    private void jugarEmulado(String ruta, String sistema) {
        if (ruta == null) {
            aviso("Quita este juego y agrégalo otra vez.");
            return;
        }
        if (!Environment.isExternalStorageManager()) {
            pedirArchivos();
            return;
        }
        if (Datos.activo(this)) liberar(getPackageName());
        startActivity(new Intent(this, EmuActivity.class)
                .putExtra("ruta", ruta).putExtra("sistema", sistema));
    }

    private String nombreArchivo(Uri uri) {
        String n = "Juego";
        try (Cursor c = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null) n = c.getString(0);
        }
        int punto = n.lastIndexOf('.');
        return punto > 0 ? n.substring(0, punto) : n;
    }

    // ---------- Jugar ----------

    private void jugar(Datos.Juego j) {
        if (j.tipo.equals(Datos.EMU)) {
            jugarEmulado(j.uri, j.paquete);
            return;
        }
        if (j.tipo.equals(Datos.PSP)) {
            // Juegos de PSP agregados con la versión anterior.
            jugarEmulado(Rutas.de(Uri.parse(j.uri)), "psp");
            return;
        }
        String paquete = j.paquete;
        Intent inicio = getPackageManager().getLaunchIntentForPackage(paquete);
        if (inicio == null) {
            aviso("Esa app ya no está instalada.");
            return;
        }
        if (Datos.activo(this)) liberar(paquete);
        try {
            if (!j.tipo.equals(Datos.APP)) {
                Uri uri = Uri.parse(j.uri);
                Intent ver = new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "application/octet-stream")
                        .setPackage(paquete)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK
                                | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                ver.setClipData(ClipData.newRawUri("juego", uri));
                ResolveInfo r = getPackageManager().resolveActivity(ver, 0);
                if (r != null) {
                    startActivity(ver);
                    return;
                }
                aviso("Ese emulador no acepta abrir el archivo directo: elige el juego dentro de él.");
            }
            startActivity(inicio);
        } catch (Exception e) {
            aviso("No se pudo abrir: " + e.getMessage());
        }
    }

    /** Pide cerrar procesos en segundo plano. Android 14+ ya no lo permite con otras apps. */
    private void liberar(String juego) {
        if (Build.VERSION.SDK_INT >= 34) return;
        ActivityManager am = getSystemService(ActivityManager.class);
        Set<String> paquetes = new HashSet<>();
        for (ResolveInfo r : apps()) paquetes.add(r.activityInfo.packageName);
        paquetes.remove(juego);
        paquetes.remove(getPackageName());
        for (String p : paquetes) am.killBackgroundProcesses(p);
    }

    // ---------- Modo juego ----------

    private void alternarModo() {
        if (Datos.activo(this)) salirModo();
        else activarModo();
    }

    private ComponentName alias() {
        return new ComponentName(this, getPackageName() + ".InicioJuego");
    }

    @SuppressWarnings("deprecation")
    private void activarModo() {
        Datos.prefs(this).edit().putBoolean("activo", true).apply();
        getPackageManager().setComponentEnabledSetting(alias(),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP);

        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.isNotificationPolicyAccessGranted()) {
            Datos.prefs(this).edit().putInt("filtroAntes", nm.getCurrentInterruptionFilter()).apply();
            nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY);
        }

        RoleManager roles = getSystemService(RoleManager.class);
        if (!roles.isRoleHeld(RoleManager.ROLE_HOME)) {
            startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), PEDIR_ROL);
        }
        pintar();
    }

    private void salirModo() {
        Datos.prefs(this).edit().putBoolean("activo", false).apply();
        NotificationManager nm = getSystemService(NotificationManager.class);
        int antes = Datos.prefs(this).getInt("filtroAntes", 0);
        if (antes != 0 && nm.isNotificationPolicyAccessGranted()) {
            nm.setInterruptionFilter(antes);
            Datos.prefs(this).edit().remove("filtroAntes").apply();
        }
        getPackageManager().setComponentEnabledSetting(alias(),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP);
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finishAndRemoveTask();
    }

    // ---------- Permisos y control ----------

    @SuppressWarnings("deprecation")
    private void permisos() {
        RoleManager roles = getSystemService(RoleManager.class);
        NotificationManager nm = getSystemService(NotificationManager.class);
        boolean bloquear = Datos.prefs(this).getBoolean("bloquear", true);
        String servicios = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        boolean boton = servicios != null && servicios.contains(getPackageName() + "/");
        String[] op = {
                marca(nm.isNotificationPolicyAccessGranted()) + "Silenciar notificaciones",
                marca(roles.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) + "Filtrar llamadas",
                marca(checkSelfPermission(Manifest.permission.READ_CONTACTS)
                        == PackageManager.PERMISSION_GRANTED) + "Filtrar contactos (pasan favoritos)",
                marca(boton) + "Botón del control (accesibilidad)",
                marca(bloquear) + "Rechazar llamadas al jugar",
        };
        new AlertDialog.Builder(this).setTitle("Permisos").setItems(op, (d, i) -> {
            if (i == 0) {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
            } else if (i == 1) {
                startActivityForResult(
                        roles.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), PEDIR_ROL);
            } else if (i == 2) {
                requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, 1);
            } else if (i == 3) {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            } else {
                Datos.prefs(this).edit().putBoolean("bloquear", !bloquear).apply();
                permisos();
            }
        }).show();
    }

    private static String marca(boolean si) {
        return si ? "✓  " : "○  ";
    }

    private void elegirCombo() {
        Set<Integer> abajo = new HashSet<>();
        Set<Integer> elegido = new TreeSet<>();
        StringBuilder actual = new StringBuilder();
        for (int k : BotonService.combo(this)) actual.append(nombreTecla(k)).append("  ");
        BotonService.capturando = true;
        AlertDialog dialogo = new AlertDialog.Builder(this)
                .setTitle("Botón para volver al menú")
                .setMessage("Actual: " + actual + "\n\nMantén en tu control el botón (o los dos botones) "
                        + "que quieras usar y suéltalos.")
                .setNegativeButton("Cancelar", null)
                .create();
        dialogo.setOnDismissListener(d -> BotonService.capturando = false);
        dialogo.setOnKeyListener((d, k, e) -> {
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                abajo.add(k);
                elegido.add(k);
            } else if (abajo.contains(k)) {
                StringBuilder s = new StringBuilder();
                for (int n : elegido) s.append(s.length() == 0 ? "" : ",").append(n);
                Datos.prefs(this).edit().putString("combo", s.toString()).apply();
                aviso("Botón guardado");
                d.dismiss();
            }
            return true;
        });
        dialogo.show();
    }

    private static String nombreTecla(int k) {
        return KeyEvent.keyCodeToString(k).replace("KEYCODE_", "").replace("BUTTON_", "");
    }
}
