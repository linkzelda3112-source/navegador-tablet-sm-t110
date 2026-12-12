package com.libropdf;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import java.io.File;
import java.io.FileOutputStream;
import java.util.LinkedHashSet;
import java.util.Set;

/** Carátulas: la primera página de cada PDF, dibujada una vez y guardada en disco. */
public class Covers {

    public interface Listener {
        void onCoverReady();
    }

    private static final int COVER_W = 260;
    private static final int COVER_H = 400;

    private final Context ctx;
    private final Library lib;
    private final File dir;
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(24);
    private final Set<String> failed = new LinkedHashSet<String>();
    private final java.util.LinkedList<Book> queue = new java.util.LinkedList<Book>();
    private final Set<String> queued = new LinkedHashSet<String>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Thread worker;
    private volatile boolean stop;
    private Listener listener;

    public Covers(Context ctx, Library lib) {
        this.ctx = ctx.getApplicationContext();
        this.lib = lib;
        dir = new File(this.ctx.getCacheDir(), "covers");
        dir.mkdirs();
    }

    public void setListener(Listener l) {
        listener = l;
    }

    public Bitmap peek(Book b) {
        return cache.get(b.key);
    }

    /** Devuelve la carátula si ya está lista; si no, la pide en segundo plano y devuelve null. */
    public Bitmap get(Book b) {
        Bitmap bmp = cache.get(b.key);
        if (bmp != null) return bmp;
        synchronized (queue) {
            if (failed.contains(b.key) || queued.contains(b.key)) return null;
            queued.add(b.key);
            queue.add(b);
            queue.notifyAll();
        }
        startWorker();
        return null;
    }

    private File cacheFile(Book b) {
        String id = Integer.toHexString((b.key + b.size + b.mtime).hashCode());
        return new File(dir, id + ".jpg");
    }

    private void startWorker() {
        if (worker != null && worker.isAlive()) return;
        stop = false;
        worker = new Thread(new Runnable() {
            @Override
            public void run() {
                while (!stop) {
                    Book b;
                    synchronized (queue) {
                        while (queue.isEmpty() && !stop) {
                            try {
                                queue.wait(1500);
                            } catch (InterruptedException e) {
                                return;
                            }
                        }
                        if (stop) return;
                        b = queue.removeFirst();
                    }
                    loadOne(b);
                }
            }
        }, "covers");
        worker.setDaemon(true);
        worker.setPriority(Thread.NORM_PRIORITY - 1);
        worker.start();
    }

    private void loadOne(final Book b) {
        Bitmap bmp = null;
        File cf = cacheFile(b);
        try {
            if (cf.exists()) {
                bmp = BitmapFactory.decodeFile(cf.getAbsolutePath());
            }
            if (bmp == null) {
                BookDoc d = BookDoc.open(ctx, b.file);
                try {
                    lib.savePageCount(b.key, d.pageCount());
                    bmp = d.render(0, COVER_W, COVER_H);
                } finally {
                    d.close();
                }
                if (bmp != null) {
                    FileOutputStream fo = new FileOutputStream(cf);
                    try {
                        bmp.compress(Bitmap.CompressFormat.JPEG, 85, fo);
                    } finally {
                        fo.close();
                    }
                }
            }
        } catch (Throwable t) {
            bmp = null;
        }
        synchronized (queue) {
            queued.remove(b.key);
            if (bmp == null) failed.add(b.key);
        }
        if (bmp != null) {
            cache.put(b.key, bmp);
            main.post(new Runnable() {
                @Override
                public void run() {
                    if (listener != null) listener.onCoverReady();
                }
            });
        }
    }

    public void shutdown() {
        stop = true;
        synchronized (queue) {
            queue.notifyAll();
        }
    }
}
