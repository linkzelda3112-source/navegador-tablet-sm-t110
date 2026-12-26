package com.modojuego;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.app.NotificationManager;
import android.app.role.RoleManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Menú: solo juegos de PSP. Tocar = jugar o descargar. */
public class HomeActivity extends Activity {
    private static final int PEDIR_ARCHIVO = 2, PEDIR_LISTA = 3, PEDIR_ROL = 4, PEDIR_PAGINA = 5;
    private static final int ACENTO = 0xFF00E5FF;
    private static final int COLUMNAS = 5;
    /** Juegos cuya carátula ya se buscó en esta sesión. */
    private static final Set<String> buscadas = new HashSet<>();
    private static boolean buscando;
    /** Descargas que se están terminando de preparar (descomprimir, carátula). */
    private static final Set<Long> preparando = new HashSet<>();

    private final Handler reloj = new Handler(Looper.getMainLooper());
    private final List<TextView> estados = new ArrayList<>();
    private final List<ProgressBar> barras = new ArrayList<>();
    private List<Datos.Juego> juegos;
    private GridLayout rejilla;
    private Button botonModo;
    private TextView arribaTexto;
    private int enfocado;
    private final Runnable tic = this::revisarDescargas;

    @Override
    protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        construir();
    }

    @Override
    protected void onResume() {
        super.onResume();
        juegos = Datos.cargar(this);
        pintar();
        revisarDescargas();
        buscarCaratulas();
    }

    @Override
    protected void onPause() {
        reloj.removeCallbacks(tic);
        super.onPause();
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
                new int[]{0xFF0B1020, 0xFF12244A}));
        raiz.setPadding(dp(32), dp(12), dp(32), dp(8));

        LinearLayout arriba = new LinearLayout(this);
        arriba.setGravity(Gravity.CENTER_VERTICAL);
        arriba.addView(texto("MIS JUEGOS PSP", 22, ACENTO), new LinearLayout.LayoutParams(0, -2, 1));
        arribaTexto = texto("", 15, Color.WHITE);
        arribaTexto.setPadding(0, 0, dp(16), 0);
        arriba.addView(arribaTexto);
        TextClock hora = new TextClock(this);
        hora.setTextSize(18);
        hora.setTextColor(Color.WHITE);
        arriba.addView(hora);
        raiz.addView(arriba);

        ScrollView scroll = new ScrollView(this);
        rejilla = new GridLayout(this);
        rejilla.setColumnCount(COLUMNAS);
        scroll.addView(rejilla);
        raiz.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout abajo = new LinearLayout(this);
        abajo.setGravity(Gravity.CENTER);
        abajo.addView(boton("+ Agregar", this::agregar));
        abajo.addView(boton("Ajustes", this::ajustes));
        botonModo = boton("", this::alternarModo);
        abajo.addView(botonModo);
        raiz.addView(abajo);
        setContentView(raiz);
    }

    private static String tamano(long bytes) {
        if (bytes <= 0) return "?";
        if (bytes >= 1L << 30) return String.format("%.1f GB", bytes / (double) (1L << 30));
        return Math.max(1, bytes >> 20) + " MB";
    }

    private long libre() {
        File dir = getExternalFilesDir(null);
        return dir == null ? 0 : new StatFs(dir.getAbsolutePath()).getAvailableBytes();
    }

    private void cabecera() {
        int b = getSystemService(BatteryManager.class)
                .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        arribaTexto.setText("Libre " + tamano(libre()) + "   Batería " + b + "%");
    }

    private void pintar() {
        botonModo.setText(Datos.activo(this) ? "Salir del modo juego" : "Activar modo juego");
        cabecera();
        rejilla.removeAllViews();
        estados.clear();
        barras.clear();
        int ancho = (getResources().getDisplayMetrics().widthPixels - dp(64)) / COLUMNAS - dp(12);
        for (int i = 0; i < juegos.size(); i++) rejilla.addView(tarjeta(i, ancho));
        if (juegos.isEmpty()) {
            TextView t = texto("Toca \"+ Agregar\" y carga tu lista .txt o pega un enlace.", 16, Color.LTGRAY);
            t.setPadding(0, dp(40), 0, 0);
            rejilla.addView(t);
        } else {
            rejilla.getChildAt(Math.min(enfocado, juegos.size() - 1)).requestFocus();
        }
    }

    private String estadoDe(Datos.Juego j) {
        if (j.descarga != 0) return "Descargando…";
        if (j.listo()) return "▶ Jugar · " + tamano(j.peso);
        return j.enlace.isEmpty() ? "Archivo no encontrado" : "⬇ Descargar · " + tamano(j.peso);
    }

    private View tarjeta(int indice, int ancho) {
        Datos.Juego j = juegos.get(indice);
        LinearLayout caja = new LinearLayout(this);
        caja.setOrientation(LinearLayout.VERTICAL);
        caja.setPadding(dp(5), dp(5), dp(5), dp(5));
        caja.setFocusable(true);
        caja.setClickable(true);
        caja.setBackground(fondo(0x22FFFFFF, dp(12)));
        caja.setOnFocusChangeListener((v, f) -> {
            if (f) enfocado = indice;
            v.setBackground(fondo(f ? 0x6600E5FF : 0x22FFFFFF, dp(12)));
            v.animate().scaleX(f ? 1.05f : 1f).scaleY(f ? 1.05f : 1f).setDuration(120);
        });
        caja.setOnClickListener(v -> tocar(j));
        caja.setOnLongClickListener(v -> {
            opciones(j);
            return true;
        });
        caja.setOnKeyListener((v, k, e) -> {
            if (k == KeyEvent.KEYCODE_BUTTON_Y && e.getAction() == KeyEvent.ACTION_UP) {
                opciones(j);
                return true;
            }
            return false;
        });

        // Las cajas de PSP son verticales.
        int alto = ancho * 14 / 10;
        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.FIT_CENTER);
        android.graphics.Bitmap portada = leerImagen(j.caratula, ancho);
        if (portada != null) img.setImageBitmap(portada);
        else img.setImageResource(R.drawable.ic_launcher);
        if (!j.listo()) img.setAlpha(0.4f);
        caja.addView(img, new LinearLayout.LayoutParams(-1, alto));

        TextView nombre = texto(j.nombre, 13, Color.WHITE);
        nombre.setSingleLine(true);
        nombre.setEllipsize(android.text.TextUtils.TruncateAt.END);
        caja.addView(nombre);
        TextView estado = texto(estadoDe(j), 11, ACENTO);
        caja.addView(estado);
        ProgressBar barra = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        barra.setVisibility(j.descarga != 0 ? View.VISIBLE : View.INVISIBLE);
        caja.addView(barra, new LinearLayout.LayoutParams(-1, dp(6)));
        estados.add(estado);
        barras.add(barra);

        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = ancho;
        lp.setMargins(dp(6), dp(8), dp(6), dp(8));
        caja.setLayoutParams(lp);
        return caja;
    }

    private android.graphics.Bitmap leerImagen(String ruta, int ancho) {
        if (ruta.isEmpty()) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(ruta, o);
        o.inSampleSize = 1;
        while (o.outWidth / (o.inSampleSize * 2) >= ancho) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeFile(ruta, o);
    }

    /** Busca en internet las carátulas que faltan, una por una. */
    private void buscarCaratulas() {
        if (buscando) return;
        List<String> nombres = new ArrayList<>();
        for (Datos.Juego j : juegos) {
            if (!j.caratula.contains("/web-") && !buscadas.contains(j.nombre)) nombres.add(j.nombre);
        }
        if (nombres.isEmpty()) return;
        buscando = true;
        File carpeta = new File(getFilesDir(), "caratulas");
        android.content.Context app = getApplicationContext();
        new Thread(() -> {
            try {
                for (String nombre : nombres) {
                    String ruta = Caratulas.buscar(nombre, carpeta);
                    runOnUiThread(() -> {
                        buscadas.add(nombre);
                        if (!ruta.isEmpty()) ponerCaratula(nombre, ruta);
                    });
                }
            } catch (IOException e) {
                runOnUiThread(() -> Toast.makeText(app, "No se pudieron bajar carátulas (revisa el internet).",
                        Toast.LENGTH_SHORT).show());
            } finally {
                runOnUiThread(() -> buscando = false);
            }
        }).start();
    }

    private void ponerCaratula(String nombre, String ruta) {
        juegos = Datos.cargar(this);
        for (Datos.Juego j : juegos) {
            if (j.nombre.equals(nombre)) j.caratula = ruta;
        }
        cambio();
        revisarDescargas();
    }

    // ---------- Lista .txt ----------

    private void importar(String texto) {
        List<Lista.Linea> lineas = Lista.leer(texto);
        if (lineas.isEmpty()) {
            aviso("La lista no tiene enlaces de MediaFire.");
            return;
        }
        aviso("Leyendo " + lineas.size() + " enlaces…");
        List<String> conocidos = new ArrayList<>();
        for (Datos.Juego j : Datos.cargar(this)) conocidos.add(j.enlace);
        File carpeta = new File(getFilesDir(), "caratulas");
        new Thread(() -> {
            List<Datos.Juego> nuevos = new ArrayList<>();
            List<String> fallos = new ArrayList<>();
            for (Lista.Linea l : lineas) {
                String web = "";
                if (!l.caratula.isEmpty()) {
                    try {
                        web = Caratulas.bajar(l.caratula, l.nombre, carpeta);
                    } catch (IOException e) {
                        fallos.add("Carátula de " + l.nombre + ": " + e.getMessage());
                    }
                }
                Datos.Juego j = new Datos.Juego();
                j.nombre = l.nombre;
                j.enlace = l.enlace;
                j.caratula = web;
                if (conocidos.contains(l.enlace)) {
                    nuevos.add(j);
                    continue;
                }
                try {
                    List<Mediafire.Archivo> archivos = Mediafire.listar(l.enlace);
                    if (archivos.isEmpty()) fallos.add(l.nombre + ": la carpeta no tiene juegos");
                    for (Mediafire.Archivo a : archivos) {
                        Datos.Juego n = new Datos.Juego();
                        boolean uno = archivos.size() == 1;
                        n.nombre = uno && !l.nombre.isEmpty() ? l.nombre : sinExtension(a.nombre);
                        n.enlace = a.pagina;
                        n.peso = a.peso;
                        n.caratula = uno ? web : "";
                        nuevos.add(n);
                    }
                } catch (Exception e) {
                    fallos.add((l.nombre.isEmpty() ? l.enlace : l.nombre) + ": " + e.getMessage());
                }
            }
            runOnUiThread(() -> mezclar(nuevos, fallos));
        }).start();
    }

    /** Los juegos de la lista quedan primero y en su orden; lo demás se conserva al final. */
    private void mezclar(List<Datos.Juego> deLista, List<String> fallos) {
        List<Datos.Juego> actuales = Datos.cargar(this);
        List<Datos.Juego> orden = new ArrayList<>();
        for (Datos.Juego n : deLista) {
            Datos.Juego viejo = null;
            for (Datos.Juego j : actuales) {
                if (j.enlace.equals(n.enlace)) viejo = j;
            }
            if (viejo != null) {
                actuales.remove(viejo);
                if (!n.nombre.isEmpty() && !n.nombre.equals(viejo.nombre)) {
                    viejo.nombre = n.nombre;
                    viejo.caratula = "";
                }
                if (!n.caratula.isEmpty()) viejo.caratula = n.caratula;
                orden.add(viejo);
            } else if (!n.nombre.isEmpty()) {
                orden.add(n);
            }
        }
        orden.addAll(actuales);
        juegos = orden;
        cambio();
        aviso("Lista cargada: " + juegos.size() + " juegos");
        if (!fallos.isEmpty()) {
            new AlertDialog.Builder(this).setTitle("Enlaces con problema")
                    .setMessage(android.text.TextUtils.join("\n\n", fallos))
                    .setPositiveButton("Entendido", null).show();
        }
        buscarCaratulas();
    }

    private void listaDeMediafire(String enlace) {
        aviso("Leyendo la lista…");
        new Thread(() -> {
            try {
                String texto = Mediafire.leerTexto(enlace);
                runOnUiThread(() -> {
                    Datos.prefs(this).edit().putString("lista", enlace).apply();
                    importar(texto);
                });
            } catch (IOException e) {
                runOnUiThread(() -> aviso("No se pudo leer la lista: " + e.getMessage()));
            }
        }).start();
    }

    private void aviso(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private void confirmar(String titulo, String mensaje, String si, Runnable accion) {
        new AlertDialog.Builder(this).setTitle(titulo).setMessage(mensaje)
                .setPositiveButton(si, (d, w) -> accion.run())
                .setNegativeButton("Cancelar", null).show();
    }

    // ---------- Biblioteca ----------

    private void cambio() {
        Datos.guardar(this, juegos);
        pintar();
    }

    private void agregar() {
        String guardada = Datos.prefs(this).getString("lista", "");
        List<String> op = new ArrayList<>(java.util.Arrays.asList("Lista .txt del teléfono",
                "Enlace de MediaFire (juego, carpeta o lista .txt)", "Juego que ya está en el teléfono"));
        if (!guardada.isEmpty()) op.add("Actualizar mi lista de MediaFire");
        new AlertDialog.Builder(this).setTitle("Agregar").setItems(op.toArray(new String[0]), (d, i) -> {
            if (i == 0) elegirArchivo(PEDIR_LISTA, "text/*");
            else if (i == 1) pedirEnlace();
            else if (i == 3) listaDeMediafire(guardada);
            else if (!Environment.isExternalStorageManager()) pedirArchivos();
            else elegirArchivo(PEDIR_ARCHIVO, "*/*");
        }).show();
    }

    private void pedirEnlace() {
        EditText campo = new EditText(this);
        campo.setSingleLine(true);
        campo.setHint("https://www.mediafire.com/...");
        ClipData c = getSystemService(ClipboardManager.class).getPrimaryClip();
        if (c != null && c.getItemCount() > 0) {
            String s = String.valueOf(c.getItemAt(0).getText()).trim();
            if (Mediafire.esEnlace(s)) campo.setText(s);
        }
        new AlertDialog.Builder(this).setTitle("Pega tu enlace").setView(campo)
                .setPositiveButton("Agregar", (d, w) -> leerEnlace(campo.getText().toString().trim()))
                .setNegativeButton("Cancelar", null).show();
    }

    private void leerEnlace(String enlace) {
        if (!Mediafire.esEnlace(enlace)) {
            aviso("Ese no parece un enlace de MediaFire.");
            return;
        }
        if (enlace.toLowerCase().contains(".txt")) {
            listaDeMediafire(enlace);
            return;
        }
        aviso("Leyendo el enlace…");
        new Thread(() -> {
            try {
                List<Mediafire.Archivo> lista = Mediafire.listar(enlace);
                runOnUiThread(() -> agregarDeEnlace(lista));
            } catch (Exception e) {
                runOnUiThread(() -> aviso("No se pudo leer el enlace: " + e.getMessage()));
            }
        }).start();
    }

    private void agregarDeEnlace(List<Mediafire.Archivo> lista) {
        juegos = Datos.cargar(this);
        int nuevos = 0;
        for (Mediafire.Archivo a : lista) {
            boolean ya = false;
            for (Datos.Juego j : juegos) ya |= j.enlace.equals(a.pagina);
            if (ya) continue;
            Datos.Juego j = new Datos.Juego();
            j.nombre = sinExtension(a.nombre);
            j.enlace = a.pagina;
            j.peso = a.peso;
            juegos.add(j);
            nuevos++;
        }
        cambio();
        buscarCaratulas();
        aviso(nuevos > 0 ? "Juegos agregados: " + nuevos
                : "No hay juegos nuevos (.iso, .cso, .pbp, .chd o .zip) en ese enlace.");
    }

    private static String sinExtension(String n) {
        int p = n.lastIndexOf('.');
        return p > 0 ? n.substring(0, p) : n;
    }

    private void pedirArchivos() {
        aviso("Activa \"acceso a todos los archivos\" y vuelve a intentarlo.");
        startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:" + getPackageName())));
    }

    @SuppressWarnings("deprecation")
    private void elegirArchivo(int codigo, String tipo) {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType(tipo), codigo);
    }

    @Override
    protected void onActivityResult(int codigo, int resultado, Intent datos) {
        super.onActivityResult(codigo, resultado, datos);
        if (codigo == PEDIR_PAGINA && resultado == RESULT_OK && datos != null) {
            encolar(datos.getStringExtra("pagina"), datos.getStringExtra("url"),
                    datos.getStringExtra("agente"), datos.getStringExtra("cookie"));
            return;
        }
        if ((codigo != PEDIR_ARCHIVO && codigo != PEDIR_LISTA)
                || resultado != RESULT_OK || datos == null || datos.getData() == null) return;
        if (codigo == PEDIR_LISTA) {
            try (InputStream in = getContentResolver().openInputStream(datos.getData())) {
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                byte[] b = new byte[8192];
                int n;
                while ((n = in.read(b)) > 0 && out.size() < 1_000_000) out.write(b, 0, n);
                importar(out.toString("UTF-8"));
            } catch (IOException e) {
                aviso("No se pudo leer el archivo.");
            }
            return;
        }
        String ruta = Rutas.de(datos.getData());
        if (ruta == null || !ruta.toLowerCase().matches(".*\\.(iso|cso|pbp|chd)")) {
            aviso("Elige un .iso, .cso, .pbp o .chd desde el almacenamiento del teléfono.");
            return;
        }
        juegos = Datos.cargar(this);
        Datos.Juego j = new Datos.Juego();
        File f = new File(ruta);
        j.ruta = ruta;
        j.nombre = sinExtension(f.getName());
        j.peso = f.length();
        j.caratula = Portada.sacar(f, new File(getFilesDir(), "caratulas"));
        juegos.add(j);
        cambio();
        buscarCaratulas();
    }

    private void opciones(Datos.Juego j) {
        List<String> op = new ArrayList<>();
        if (j.descarga != 0) op.add("Cancelar descarga");
        else if (j.listo() && !j.enlace.isEmpty()) op.add("Borrar del teléfono (liberar " + tamano(j.peso) + ")");
        if (j.descarga == 0 && !j.listo() && !j.enlace.isEmpty()) op.add("Descargar desde la página");
        op.add("Cambiar nombre (busca otra carátula)");
        op.add("Mover al principio");
        op.add("Quitar de la lista");
        new AlertDialog.Builder(this).setTitle(j.nombre).setItems(op.toArray(new String[0]), (d, w) -> {
            String o = op.get(w);
            if (o.startsWith("Cancelar")) {
                cancelar(j);
                cambio();
            } else if (o.startsWith("Borrar")) {
                borrar(j);
            } else if (o.startsWith("Descargar desde")) {
                abrirPagina(j.enlace);
            } else if (o.startsWith("Cambiar")) {
                EditText campo = new EditText(this);
                campo.setSingleLine(true);
                campo.setText(j.nombre);
                new AlertDialog.Builder(this).setTitle("Nombre del juego").setView(campo)
                        .setPositiveButton("Guardar", (x, y) -> {
                            String n = campo.getText().toString().trim();
                            if (n.isEmpty()) return;
                            j.nombre = n;
                            j.caratula = "";
                            buscadas.remove(n);
                            cambio();
                            buscarCaratulas();
                        })
                        .setNegativeButton("Cancelar", null).show();
            } else if (o.startsWith("Mover")) {
                juegos.remove(j);
                juegos.add(0, j);
                cambio();
            } else {
                confirmar("¿Quitar de la lista?", "No borra nada de tu MediaFire."
                        + (j.enlace.isEmpty() ? " El archivo se queda en tu teléfono." : ""), "Quitar", () -> {
                    cancelar(j);
                    if (!j.enlace.isEmpty() && j.listo()) new File(j.ruta).delete();
                    juegos.remove(j);
                    cambio();
                });
            }
        }).show();
    }

    private void borrar(Datos.Juego j) {
        confirmar("¿Borrar " + j.nombre + "?", "Libera " + tamano(j.peso)
                + ". Tus partidas guardadas se quedan y puedes volver a descargarlo.", "Borrar", () -> {
            if (!new File(j.ruta).delete()) {
                aviso("No se pudo borrar el archivo.");
                return;
            }
            j.ruta = "";
            cambio();
        });
    }

    // ---------- Jugar y descargar ----------

    private void tocar(Datos.Juego j) {
        if (j.descarga != 0) {
            opciones(j);
        } else if (j.listo()) {
            jugar(j);
        } else if (j.enlace.isEmpty()) {
            opciones(j);
        } else {
            pedirDescarga(j);
        }
    }

    private void pedirDescarga(Datos.Juego j) {
        long falta = j.peso - libre() + (200L << 20);
        if (falta > 0) {
            // Ofrece borrar los juegos descargados para hacer espacio.
            List<Datos.Juego> otros = new ArrayList<>();
            for (Datos.Juego o : juegos) {
                if (o != j && o.descarga == 0 && o.listo() && !o.enlace.isEmpty()) otros.add(o);
            }
            if (otros.isEmpty()) {
                aviso("Falta espacio: libera unos " + tamano(falta) + " en el teléfono.");
                return;
            }
            Collections.sort(otros, (a, b) -> Long.compare(b.peso, a.peso));
            String[] nombres = new String[otros.size()];
            for (int i = 0; i < nombres.length; i++) {
                nombres[i] = otros.get(i).nombre + " (" + tamano(otros.get(i).peso) + ")";
            }
            new AlertDialog.Builder(this).setTitle("Falta espacio (" + tamano(falta) + "). ¿Cuál borro?")
                    .setItems(nombres, (d, i) -> borrar(otros.get(i)))
                    .setNegativeButton("Cancelar", null).show();
            return;
        }
        confirmar("Descargar " + j.nombre, tamano(j.peso) + ". Mejor con wifi.", "Descargar", () -> descargar(j));
    }

    private void descargar(Datos.Juego j) {
        aviso("Preparando la descarga…");
        String pagina = j.enlace;
        new Thread(() -> {
            try {
                String url = Mediafire.directo(pagina);
                runOnUiThread(() -> encolar(pagina, url, Mediafire.AGENTE, null));
            } catch (Exception e) {
                runOnUiThread(() -> confirmar("No se pudo descargar solo", e.getMessage()
                        + "\n\nPuedo abrir la página para que toques Download ahí.", "Abrir página",
                        () -> abrirPagina(pagina)));
            }
        }).start();
    }

    @SuppressWarnings("deprecation")
    private void abrirPagina(String pagina) {
        startActivityForResult(new Intent(this, PaginaActivity.class).putExtra("pagina", pagina), PEDIR_PAGINA);
    }

    private void encolar(String pagina, String url, String agente, String cookie) {
        try {
            String archivo = Mediafire.nombreDe(url);
            DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url))
                    .setTitle(archivo)
                    .addRequestHeader("User-Agent", agente)
                    .setDestinationInExternalFilesDir(this, "juegos", archivo);
            if (cookie != null) r.addRequestHeader("Cookie", cookie);
            juegos = Datos.cargar(this);
            for (Datos.Juego o : juegos) {
                if (o.enlace.equals(pagina) && o.descarga == 0 && !o.listo()) {
                    o.descarga = getSystemService(DownloadManager.class).enqueue(r);
                    break;
                }
            }
            cambio();
            revisarDescargas();
        } catch (Exception e) {
            aviso("No se pudo descargar: " + e.getMessage());
        }
    }

    private void cancelar(Datos.Juego j) {
        if (j.descarga == 0) return;
        getSystemService(DownloadManager.class).remove(j.descarga);
        j.descarga = 0;
    }

    /** Actualiza las barras cada segundo y termina las descargas completas. */
    private void revisarDescargas() {
        reloj.removeCallbacks(tic);
        DownloadManager dm = getSystemService(DownloadManager.class);
        boolean seguir = false;
        for (int i = 0; i < juegos.size() && i < estados.size(); i++) {
            Datos.Juego j = juegos.get(i);
            if (j.descarga == 0) continue;
            seguir = true;
            if (preparando.contains(j.descarga)) {
                estados.get(i).setText("Preparando…");
                continue;
            }
            int estado = DownloadManager.STATUS_FAILED;
            long van = 0, total = 0;
            String local = null;
            try (Cursor c = dm.query(new DownloadManager.Query().setFilterById(j.descarga))) {
                if (c != null && c.moveToFirst()) {
                    estado = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                    van = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                    total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                    local = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI));
                }
            }
            if (estado == DownloadManager.STATUS_SUCCESSFUL && local != null) {
                terminar(j.descarga, new File(Uri.parse(local).getPath()));
            } else if (estado == DownloadManager.STATUS_FAILED) {
                cancelar(j);
                aviso("Falló la descarga de " + j.nombre + ". Inténtalo otra vez.");
                cambio();
                break;
            } else {
                int pct = total > 0 ? (int) (van * 100 / total) : 0;
                barras.get(i).setProgress(pct);
                estados.get(i).setText(estado == DownloadManager.STATUS_PAUSED
                        ? "En pausa (esperando internet) " + pct + "%" : "Descargando " + pct + "%");
            }
        }
        cabecera();
        if (seguir) reloj.postDelayed(tic, 1000);
    }

    private void terminar(long id, File archivo) {
        preparando.add(id);
        File carpetaPortadas = new File(getFilesDir(), "caratulas");
        new Thread(() -> {
            File juego = null;
            String error = null;
            try {
                juego = revisar(archivo);
            } catch (IOException e) {
                error = e.getMessage();
                archivo.delete();
            }
            File listo = juego;
            String fallo = error;
            String portada = listo == null ? "" : Portada.sacar(listo, carpetaPortadas);
            runOnUiThread(() -> {
                preparando.remove(id);
                juegos = Datos.cargar(this);
                for (Datos.Juego j : juegos) {
                    if (j.descarga != id) continue;
                    j.descarga = 0;
                    if (listo != null) {
                        j.ruta = listo.getAbsolutePath();
                        j.peso = listo.length();
                        if (!portada.isEmpty() && j.caratula.isEmpty()) j.caratula = portada;
                    }
                }
                cambio();
                if (fallo != null) aviso(fallo);
            });
        }).start();
    }

    /** Comprueba lo descargado y, si es .zip, saca el juego y borra el .zip. */
    private static File revisar(File archivo) throws IOException {
        try (InputStream in = new FileInputStream(archivo)) {
            if (in.read() == '<') throw new IOException("MediaFire mandó una página en lugar del juego. Revisa el enlace.");
        }
        if (!archivo.getName().toLowerCase().endsWith(".zip")) return archivo;
        try (ZipInputStream zip = new ZipInputStream(new FileInputStream(archivo))) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                String n = new File(e.getName()).getName();
                if (!n.toLowerCase().matches(".*\\.(iso|cso|pbp|chd)")) continue;
                File destino = new File(archivo.getParentFile(), n);
                try (FileOutputStream out = new FileOutputStream(destino)) {
                    byte[] b = new byte[1 << 16];
                    int leidos;
                    while ((leidos = zip.read(b)) > 0) out.write(b, 0, leidos);
                } catch (IOException ex) {
                    destino.delete();
                    throw new IOException("No se pudo descomprimir (¿falta espacio?)");
                }
                archivo.delete();
                return destino;
            }
        }
        throw new IOException("El .zip no trae ningún juego de PSP.");
    }

    private void jugar(Datos.Juego j) {
        boolean propio = j.ruta.contains("/Android/data/" + getPackageName() + "/");
        if (!propio && !Environment.isExternalStorageManager()) {
            pedirArchivos();
            return;
        }
        if (Datos.activo(this)) liberar();
        startActivity(new Intent(this, EmuActivity.class)
                .putExtra("ruta", j.ruta).putExtra("sistema", "psp"));
    }

    /** Pide cerrar procesos en segundo plano. Android 14+ ya no lo permite con otras apps. */
    private void liberar() {
        if (Build.VERSION.SDK_INT >= 34) return;
        ActivityManager am = getSystemService(ActivityManager.class);
        List<ResolveInfo> apps = getPackageManager().queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        for (ResolveInfo r : apps) {
            String p = r.activityInfo.packageName;
            if (!p.equals(getPackageName())) am.killBackgroundProcesses(p);
        }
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

    private void ajustes() {
        String[] op = {"Permisos del modo juego", "Botón del control para volver"};
        new AlertDialog.Builder(this).setTitle("Ajustes").setItems(op, (d, i) -> {
            if (i == 0) permisos();
            else elegirCombo();
        }).show();
    }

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
