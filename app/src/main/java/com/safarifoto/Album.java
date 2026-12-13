package com.safarifoto;

import android.content.Context;
import android.graphics.Bitmap;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.List;

/** Las fotos guardadas (archivos .jpg) y su indice (nombre|puntos|estrellas|criaturas). */
final class Album {
    static final class Entry {
        String file, names;
        int points, stars;
    }

    private Album() {}

    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "fotos");
        d.mkdirs();
        return d;
    }

    static synchronized void save(Context c, Bitmap b, Game.Shot sh) {
        try {
            String name = "foto_" + System.currentTimeMillis() + ".jpg";
            FileOutputStream fo = new FileOutputStream(new File(dir(c), name));
            try {
                b.compress(Bitmap.CompressFormat.JPEG, 88, fo);
            } finally {
                fo.close();
            }
            FileWriter w = new FileWriter(new File(dir(c), "index.txt"), true);
            try {
                w.write(name + "|" + sh.points + "|" + sh.stars + "|" + sh.names + "\n");
            } finally {
                w.close();
            }
        } catch (Exception ignored) {
        }
    }

    static synchronized List<Entry> list(Context c) {
        List<Entry> out = new ArrayList<Entry>();
        try {
            File idx = new File(dir(c), "index.txt");
            if (!idx.exists()) return out;
            BufferedReader r = new BufferedReader(new FileReader(idx));
            try {
                for (String line; (line = r.readLine()) != null; ) {
                    String[] f = line.split("\\|", 4);
                    if (f.length < 4 || !new File(dir(c), f[0]).exists()) continue;
                    Entry e = new Entry();
                    e.file = f[0];
                    e.points = Integer.parseInt(f[1]);
                    e.stars = Integer.parseInt(f[2]);
                    e.names = f[3];
                    out.add(0, e);   // las mas nuevas primero
                }
            } finally {
                r.close();
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    static synchronized void delete(Context c, Entry target) {
        List<Entry> all = list(c);
        new File(dir(c), target.file).delete();
        try {
            FileWriter w = new FileWriter(new File(dir(c), "index.txt"), false);
            try {
                for (int i = all.size() - 1; i >= 0; i--) {
                    Entry e = all.get(i);
                    if (e.file.equals(target.file)) continue;
                    w.write(e.file + "|" + e.points + "|" + e.stars + "|" + e.names + "\n");
                }
            } finally {
                w.close();
            }
        } catch (Exception ignored) {
        }
    }
}
