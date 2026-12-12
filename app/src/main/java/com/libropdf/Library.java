package com.libropdf;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Busca los PDF del tablet y recuerda por dónde ibas en cada libro. */
public class Library {

    private static final String PREFS = "librero";

    private final Context ctx;
    private final SharedPreferences sp;

    public Library(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        this.sp = this.ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---------- progreso ----------

    public int lastPage(String key) {
        return sp.getInt("p_" + key, 0);
    }

    public void saveProgress(String key, int page, int pages) {
        sp.edit().putInt("p_" + key, page).putInt("n_" + key, pages)
                .putLong("t_" + key, System.currentTimeMillis()).commit();
    }

    public void savePageCount(String key, int pages) {
        sp.edit().putInt("n_" + key, pages).commit();
    }

    public int pageCount(String key) {
        return sp.getInt("n_" + key, 0);
    }

    public long lastOpened(String key) {
        return sp.getLong("t_" + key, 0);
    }

    // ---------- ajustes del lector ----------

    public int theme() {
        return sp.getInt("theme", 0);
    }

    public void setTheme(int t) {
        sp.edit().putInt("theme", t).commit();
    }

    public boolean singlePage() {
        return sp.getBoolean("single", false);
    }

    public void setSinglePage(boolean v) {
        sp.edit().putBoolean("single", v).commit();
    }

    public boolean sound() {
        return sp.getBoolean("sound", true);
    }

    public void setSound(boolean v) {
        sp.edit().putBoolean("sound", v).commit();
    }

    // ---------- búsqueda de PDF ----------

    public List<Book> scan() {
        Map<String, Book> found = new LinkedHashMap<String, Book>();

        List<File> roots = new ArrayList<File>();
        roots.add(Environment.getExternalStorageDirectory());
        String[] extra = {"/storage/extSdCard", "/storage/sdcard1", "/mnt/extSdCard",
                "/mnt/sdcard/external_sd", "/storage/usbdisk"};
        for (String s : extra) roots.add(new File(s));
        roots.add(new File(ctx.getFilesDir(), "libros"));

        for (File r : roots) walk(r, 0, found);

        List<Book> list = new ArrayList<Book>(found.values());
        Collections.sort(list, new Comparator<Book>() {
            @Override
            public int compare(Book a, Book b) {
                long ta = lastOpened(a.key);
                long tb = lastOpened(b.key);
                if (ta != tb) return ta < tb ? 1 : -1;
                return a.title.compareToIgnoreCase(b.title);
            }
        });
        return list;
    }

    private void walk(File dir, int depth, Map<String, Book> out) {
        if (dir == null || depth > 6 || !dir.isDirectory()) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            String name = f.getName();
            if (f.isDirectory()) {
                if (name.startsWith(".") || name.equals("Android") || name.equals("LOST.DIR")) continue;
                walk(f, depth + 1, out);
            } else if (name.toLowerCase().endsWith(".pdf") && f.length() > 0) {
                try {
                    String k = f.getCanonicalPath();
                    if (!out.containsKey(k)) out.put(k, new Book(new File(k)));
                } catch (Exception ignored) {
                }
            }
        }
    }

    // ---------- PDF elegido con el selector de archivos ----------

    /** Devuelve un archivo real para el Uri elegido: su ruta si se puede, si no una copia. */
    public File fileFromPicked(Uri uri) throws Exception {
        if ("file".equals(uri.getScheme()) && uri.getPath() != null) {
            return new File(uri.getPath());
        }
        if ("content".equals(uri.getScheme())) {
            Cursor c = null;
            try {
                c = ctx.getContentResolver().query(uri,
                        new String[]{MediaStore.MediaColumns.DATA}, null, null, null);
                if (c != null && c.moveToFirst()) {
                    String p = c.getString(0);
                    if (p != null) {
                        File f = new File(p);
                        if (f.isFile() && f.canRead()) return f;
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (c != null) c.close();
            }
        }
        String name = "libro_" + System.currentTimeMillis() + ".pdf";
        File dir = new File(ctx.getFilesDir(), "libros");
        dir.mkdirs();
        File out = new File(dir, name);
        InputStream in = ctx.getContentResolver().openInputStream(uri);
        if (in == null) throw new Exception("No se pudo leer el archivo");
        OutputStream os = new FileOutputStream(out);
        try {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
        } finally {
            os.close();
            in.close();
        }
        return out;
    }
}
