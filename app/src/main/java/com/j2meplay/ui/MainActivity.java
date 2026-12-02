package com.j2meplay.ui;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.j2meplay.rt.GameInfo;
import com.j2meplay.rt.GameLog;
import com.j2meplay.rt.GameSettings;
import java.io.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Biblioteca de juegos: importar .jar, jugar, ajustes y registro. */
public class MainActivity extends Activity {
    private static final int REQ_PICK = 1;
    private static final int BG = 0xFF0F1217, CARD = 0xFF1A1F27, TEXT = 0xFFE8ECF2, DIM = 0xFF8E99A8, ACCENT = 0xFF4F8CFF;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ArrayList<GameInfo> games = new ArrayList<GameInfo>();
    private BaseAdapter adapter;
    private LinearLayout emptyView;
    private AlertDialog busyDialog;
    private TextView busyText;
    private float dp;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        buildUi();
        handleIntent(getIntent());
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        handleIntent(i);
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
    }

    private void handleIntent(Intent i) {
        if (i == null) return;
        Uri data = i.getData();
        if (Intent.ACTION_VIEW.equals(i.getAction()) && data != null) {
            i.setData(null);
            importJar(data);
        }
    }

    // ------------------------------------------------------------------ interfaz

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding((int) (16 * dp), (int) (36 * dp), (int) (16 * dp), (int) (12 * dp));

        TextView title = new TextView(this);
        title.setText("J2ME Play");
        title.setTextColor(TEXT);
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);
        TextView sub = new TextView(this);
        sub.setText("Juegos Java (.jar) en tu telefono");
        sub.setTextColor(DIM);
        sub.setTextSize(14);
        sub.setPadding(0, 0, 0, (int) (14 * dp));
        root.addView(sub);

        FrameLayout body = new FrameLayout(this);
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight((int) (8 * dp));
        list.setSelector(android.R.color.transparent);
        adapter = new Adapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            public void onItemClick(AdapterView<?> p, View v, int pos, long id) { play(games.get(pos)); }
        });
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            public boolean onItemLongClick(AdapterView<?> p, View v, int pos, long id) { gameMenu(games.get(pos)); return true; }
        });
        body.addView(list, new FrameLayout.LayoutParams(-1, -1));

        emptyView = new LinearLayout(this);
        emptyView.setOrientation(LinearLayout.VERTICAL);
        emptyView.setGravity(Gravity.CENTER);
        TextView t1 = new TextView(this);
        t1.setText("Aun no tienes juegos");
        t1.setTextColor(TEXT);
        t1.setTextSize(20);
        t1.setGravity(Gravity.CENTER);
        TextView t2 = new TextView(this);
        t2.setText("Toca \"Agregar juego\" y elige un archivo .jar.\nTambien puedes abrir un .jar desde tu gestor de archivos y elegir J2ME Play.");
        t2.setTextColor(DIM);
        t2.setTextSize(14);
        t2.setGravity(Gravity.CENTER);
        t2.setPadding((int) (24 * dp), (int) (8 * dp), (int) (24 * dp), 0);
        emptyView.addView(t1);
        emptyView.addView(t2);
        body.addView(emptyView, new FrameLayout.LayoutParams(-1, -1));
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));

        Button add = new Button(this);
        add.setText("+  Agregar juego (.jar)");
        add.setAllCaps(false);
        add.setTextColor(Color.WHITE);
        add.setTextSize(16);
        add.setBackgroundColor(ACCENT);
        add.setMinHeight((int) (54 * dp));
        add.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { pick(); } });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = (int) (10 * dp);
        root.addView(add, lp);
        setContentView(root);
    }

    private final class Adapter extends BaseAdapter {
        public int getCount() { return games.size(); }
        public Object getItem(int i) { return games.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int i, View v, ViewGroup parent) {
            GameInfo g = games.get(i);
            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundColor(CARD);
            row.setPadding((int) (12 * dp), (int) (12 * dp), (int) (12 * dp), (int) (12 * dp));
            ImageView icon = new ImageView(MainActivity.this);
            Bitmap bm = null;
            if (g.iconFile().exists()) bm = BitmapFactory.decodeFile(g.iconFile().getAbsolutePath());
            if (bm != null) icon.setImageBitmap(bm); else icon.setImageResource(android.R.drawable.sym_def_app_icon);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            row.addView(icon, new LinearLayout.LayoutParams((int) (56 * dp), (int) (56 * dp)));
            LinearLayout col = new LinearLayout(MainActivity.this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding((int) (14 * dp), 0, 0, 0);
            TextView name = new TextView(MainActivity.this);
            name.setText(g.name);
            name.setTextColor(TEXT);
            name.setTextSize(18);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            TextView meta = new TextView(MainActivity.this);
            String m = g.vendor;
            if (g.version.length() > 0) m += (m.length() > 0 ? "  -  v" : "v") + g.version;
            if (!g.isConverted()) m = "Falta preparar el juego (toca para reintentar)";
            meta.setText(m);
            meta.setTextColor(g.isConverted() ? DIM : 0xFFFFB454);
            meta.setTextSize(13);
            col.addView(name);
            col.addView(meta);
            row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView play = new TextView(MainActivity.this);
            play.setText("JUGAR");
            play.setTextColor(ACCENT);
            play.setTypeface(Typeface.DEFAULT_BOLD);
            row.addView(play);
            return row;
        }
    }

    // ------------------------------------------------------------------ biblioteca

    private File gamesRoot() {
        File r = new File(getFilesDir(), "games");
        r.mkdirs();
        return r;
    }

    private void refresh() {
        games.clear();
        File[] dirs = gamesRoot().listFiles();
        if (dirs != null) {
            for (File d : dirs) {
                if (!d.isDirectory()) continue;
                GameInfo g = GameInfo.load(d);
                if (g != null) games.add(g);
            }
        }
        Collections.sort(games, new Comparator<GameInfo>() {
            public int compare(GameInfo a, GameInfo b) { return a.name.compareToIgnoreCase(b.name); }
        });
        adapter.notifyDataSetChanged();
        emptyView.setVisibility(games.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void play(GameInfo g) {
        if (!g.isConverted()) { convert(g); return; }
        Intent i = new Intent(this, EmulatorActivity.class);
        i.putExtra(EmulatorActivity.EXTRA_ID, g.id);
        startActivity(i);
    }

    private void gameMenu(final GameInfo g) {
        String[] items = {"Jugar", "Ajustes y controles", "Ver registro", "Volver a preparar", "Eliminar"};
        new AlertDialog.Builder(this).setTitle(g.name).setItems(items, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface d, int which) {
                switch (which) {
                    case 0: play(g); break;
                    case 1:
                        Intent i = new Intent(MainActivity.this, SettingsActivity.class);
                        i.putExtra(EmulatorActivity.EXTRA_ID, g.id);
                        startActivity(i);
                        break;
                    case 2: showLog(g); break;
                    case 3: g.dexFile().setWritable(true); g.dexFile().delete(); convert(g); break;
                    default: confirmDelete(g);
                }
            }
        }).show();
    }

    private void confirmDelete(final GameInfo g) {
        new AlertDialog.Builder(this).setTitle("Eliminar").setMessage("Se borrara " + g.name + " y sus datos guardados.")
                .setPositiveButton("Eliminar", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { deleteRecursive(g.dir); refresh(); }
                }).setNegativeButton("Cancelar", null).show();
    }

    private static void deleteRecursive(File f) {
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) deleteRecursive(k);
        f.setWritable(true);
        f.delete();
    }

    private void showLog(GameInfo g) {
        String text = "(sin registro)";
        File f = g.logFile();
        if (f.exists()) {
            try {
                FileInputStream in = new FileInputStream(f);
                long len = f.length(), skip = Math.max(0, len - 8000);
                in.skip(skip);
                byte[] buf = new byte[(int) (len - skip)];
                int n = in.read(buf);
                in.close();
                text = new String(buf, 0, Math.max(0, n), "UTF-8");
            } catch (Exception e) { text = "No se pudo leer: " + e; }
        }
        final String logText = text;
        ScrollView sv = new ScrollView(this);
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(11);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setPadding(24, 24, 24, 24);
        tv.setTextIsSelectable(true);
        sv.addView(tv);
        new AlertDialog.Builder(this).setTitle("Registro de " + g.name).setView(sv)
                .setPositiveButton("Copiar", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("registro", logText));
                    }
                }).setNegativeButton("Cerrar", null).show();
    }

    // ------------------------------------------------------------------ importar

    private void pick() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/java-archive", "application/x-java-archive",
                "application/octet-stream", "application/zip", "*/*"});
        startActivityForResult(i, REQ_PICK);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_PICK && res == RESULT_OK && data != null && data.getData() != null) importJar(data.getData());
    }

    private String displayName(Uri uri) {
        String name = null;
        try {
            android.database.Cursor c = getContentResolver().query(uri, null, null, null, null);
            if (c != null) {
                try {
                    if (c.moveToFirst()) {
                        int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                        if (idx >= 0) name = c.getString(idx);
                    }
                } finally { c.close(); }
            }
        } catch (Throwable ignored) {}
        if (name == null) name = uri.getLastPathSegment();
        return name == null ? "juego.jar" : name;
    }

    private void importJar(final Uri uri) {
        showBusy("Copiando el juego...");
        final String fileName = displayName(uri);
        new Thread(new Runnable() {
            public void run() {
                File tmpDir = new File(gamesRoot(), "tmp-" + System.nanoTime());
                tmpDir.mkdirs();
                File jar = new File(tmpDir, "game.jar");
                try {
                    CRC32 crc = new CRC32();
                    InputStream in = getContentResolver().openInputStream(uri);
                    if (in == null) throw new IOException("No se pudo abrir el archivo");
                    OutputStream out = new FileOutputStream(jar);
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) { out.write(buf, 0, n); crc.update(buf, 0, n); }
                    out.close();
                    in.close();

                    // validar que es un jar
                    ZipFile z;
                    try { z = new ZipFile(jar); } catch (Exception e) { throw new IOException("El archivo no es un .jar valido"); }
                    z.close();

                    Map<String, String> mf = GameInfo.readManifest(jar);
                    GameInfo g = new GameInfo();
                    g.jarFileName = fileName;
                    g.fillFromManifest(mf);
                    if (g.mainClass.length() == 0) throw new IOException("El .jar no tiene MIDlet-1 en el manifiesto (no parece un juego J2ME)");
                    if (g.name.equals("Juego")) g.name = fileName.replaceAll("(?i)\\.jar$", "");
                    String slug = g.name.toLowerCase().replaceAll("[^a-z0-9]+", "-");
                    if (slug.length() > 24) slug = slug.substring(0, 24);
                    final String id = slug + "-" + Long.toHexString(crc.getValue());
                    File dir = new File(gamesRoot(), id);
                    boolean existed = dir.exists() && new File(dir, "info.properties").exists();
                    if (!existed) {
                        dir.mkdirs();
                        File dest = new File(dir, "game.jar");
                        if (!jar.renameTo(dest)) copy(jar, dest);
                        g.dir = dir;
                        g.id = id;
                        extractIcon(dest, g);
                        GameInfo.writeProps(g.propsFile(), mf);
                        g.save();
                        // resolucion sugerida segun el nombre del archivo
                        GameSettings s = GameSettings.load(g);
                        int[] res = guessResolution(fileName);
                        s.width = res[0]; s.height = res[1];
                        s.save();
                    }
                    deleteRecursive(tmpDir);
                    final GameInfo loaded = GameInfo.load(dir);
                    ui.post(new Runnable() {
                        public void run() {
                            hideBusy();
                            refresh();
                            if (loaded != null && !loaded.isConverted()) convert(loaded);
                            else Toast.makeText(MainActivity.this, "Ese juego ya estaba en la biblioteca", Toast.LENGTH_SHORT).show();
                        }
                    });
                } catch (final Throwable t) {
                    deleteRecursive(tmpDir);
                    ui.post(new Runnable() {
                        public void run() {
                            hideBusy();
                            new AlertDialog.Builder(MainActivity.this).setTitle("No se pudo agregar")
                                    .setMessage(String.valueOf(t.getMessage())).setPositiveButton("OK", null).show();
                        }
                    });
                }
            }
        }, "import").start();
    }

    private static void copy(File a, File b) throws IOException {
        InputStream in = new FileInputStream(a);
        OutputStream out = new FileOutputStream(b);
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        out.close();
        in.close();
    }

    private static int[] guessResolution(String fileName) {
        Matcher m = Pattern.compile("(\\d{3})x(\\d{3})").matcher(fileName);
        if (m.find()) {
            int w = Integer.parseInt(m.group(1)), h = Integer.parseInt(m.group(2));
            if (w >= 96 && w <= 800 && h >= 96 && h <= 800) return new int[]{w, h};
        }
        String n = fileName.toLowerCase();
        if (n.contains("k800") || n.contains("k750") || n.contains("w810") || n.contains("w550")) return new int[]{240, 320};
        if (n.contains("6230") || n.contains("6233")) return new int[]{176, 208};
        return new int[]{240, 320};
    }

    private void extractIcon(File jar, GameInfo g) {
        if (g.iconPath == null || g.iconPath.length() == 0) return;
        try {
            ZipFile z = new ZipFile(jar);
            try {
                String p = g.iconPath;
                while (p.startsWith("/")) p = p.substring(1);
                ZipEntry e = z.getEntry(p);
                if (e == null) return;
                InputStream in = z.getInputStream(e);
                OutputStream out = new FileOutputStream(g.iconFile());
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                out.close();
                in.close();
            } finally { z.close(); }
        } catch (Throwable ignored) {}
    }

    // ------------------------------------------------------------------ conversion

    private boolean converting;

    private void convert(final GameInfo g) {
        if (converting) return;
        converting = true;
        showBusy("Preparando \"" + g.name + "\"...\nSolo se hace una vez; puede tardar unos segundos.");
        new File(g.dir, ConvertService.RESULT_FILE).delete();
        Intent i = new Intent(this, ConvertService.class);
        i.putExtra(ConvertService.EXTRA_ID, g.id);
        i.putExtra("root", gamesRoot().getAbsolutePath());
        startService(i);
        final long start = System.currentTimeMillis();
        ui.postDelayed(new Runnable() {
            public void run() {
                File res = new File(g.dir, ConvertService.RESULT_FILE);
                if (res.exists()) { converting = false; finishConvert(g, readFile(res)); return; }
                long el = System.currentTimeMillis() - start;
                if (el > 8000 && !convertProcessAlive()) {
                    // el proceso murio sin escribir resultado: dx cerro con System.exit
                    if (!res.exists()) { converting = false; finishConvert(g, "El convertidor se cerro inesperadamente.\n" + tailLog(g)); return; }
                }
                if (el > 180000) { converting = false; finishConvert(g, "La conversion tardo demasiado."); return; }
                ui.postDelayed(this, 700);
            }
        }, 1200);
    }

    private boolean convertProcessAlive() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            List<ActivityManager.RunningAppProcessInfo> ps = am.getRunningAppProcesses();
            if (ps == null) return true;
            for (ActivityManager.RunningAppProcessInfo p : ps) if (p.processName.endsWith(":convert")) return true;
            return false;
        } catch (Throwable t) { return true; }
    }

    private String readFile(File f) {
        try {
            FileInputStream in = new FileInputStream(f);
            byte[] b = new byte[(int) f.length()];
            int n = in.read(b);
            in.close();
            return new String(b, 0, Math.max(0, n), "UTF-8");
        } catch (Exception e) { return "?"; }
    }

    private String tailLog(GameInfo g) {
        File f = g.logFile();
        if (!f.exists()) return "";
        String s = readFile(f);
        return s.length() > 800 ? s.substring(s.length() - 800) : s;
    }

    private void finishConvert(final GameInfo g, String result) {
        hideBusy();
        refresh();
        if ("OK".equals(result.trim())) {
            Toast.makeText(this, "Listo: " + g.name, Toast.LENGTH_SHORT).show();
            return;
        }
        final String msg = result;
        new AlertDialog.Builder(this).setTitle("No se pudo preparar el juego").setMessage(msg.length() > 900 ? msg.substring(0, 900) : msg)
                .setPositiveButton("Ver registro", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) { showLog(g); }
                }).setNegativeButton("Cerrar", null).show();
    }

    // ------------------------------------------------------------------ dialogo de espera

    private void showBusy(String msg) {
        hideBusy();
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding((int) (22 * dp), (int) (20 * dp), (int) (22 * dp), (int) (20 * dp));
        ProgressBar pb = new ProgressBar(this);
        l.addView(pb, new LinearLayout.LayoutParams((int) (40 * dp), (int) (40 * dp)));
        busyText = new TextView(this);
        busyText.setText(msg);
        busyText.setTextSize(15);
        busyText.setPadding((int) (16 * dp), 0, 0, 0);
        l.addView(busyText, new LinearLayout.LayoutParams(0, -2, 1f));
        busyDialog = new AlertDialog.Builder(this).setView(l).setCancelable(false).create();
        busyDialog.show();
    }

    private void hideBusy() {
        if (busyDialog != null) { try { busyDialog.dismiss(); } catch (Throwable ignored) {} busyDialog = null; }
    }
}
