package com.libropdf;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import com.shockwave.pdfium.PdfDocument;
import com.shockwave.pdfium.PdfiumCore;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Un PDF abierto con PDFium. Solo sabe dar el número de páginas, la proporción de cada página y
 * dibujar una página a un bitmap. Todo lo demás (el libro, la hoja que se dobla) es de BookView.
 */
public class BookDoc {

    private final PdfiumCore core;
    private PdfDocument doc;
    private ParcelFileDescriptor pfd;
    private int pageCount;
    private boolean[] opened;
    private float[] aspects;
    private boolean closed;

    private BookDoc(PdfiumCore core) {
        this.core = core;
    }

    public static BookDoc open(Context ctx, File file) throws Exception {
        BookDoc d = new BookDoc(new PdfiumCore(ctx.getApplicationContext()));
        d.pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
        d.init();
        return d;
    }

    /** Abre desde un content:// o file:// (por ejemplo "Abrir con..." desde otra app). */
    public static BookDoc open(Context ctx, Uri uri) throws Exception {
        if ("file".equals(uri.getScheme()) && uri.getPath() != null) {
            return open(ctx, new File(uri.getPath()));
        }
        BookDoc d = new BookDoc(new PdfiumCore(ctx.getApplicationContext()));
        try {
            d.pfd = ctx.getContentResolver().openFileDescriptor(uri, "r");
            d.init();
            return d;
        } catch (Exception first) {
            // Algunas apps entregan un flujo que no se puede recorrer a saltos: se copia a la caché.
            File copy = new File(ctx.getCacheDir(), "abierto.pdf");
            InputStream in = ctx.getContentResolver().openInputStream(uri);
            if (in == null) throw first;
            OutputStream out = new FileOutputStream(copy);
            try {
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            } finally {
                out.close();
                in.close();
            }
            return open(ctx, copy);
        }
    }

    private void init() throws Exception {
        doc = core.newDocument(pfd);
        pageCount = core.getPageCount(doc);
        if (pageCount <= 0) throw new Exception("El PDF no tiene páginas");
        opened = new boolean[pageCount];
        aspects = new float[pageCount];
    }

    public int pageCount() {
        return pageCount;
    }

    private void ensureOpen(int page) {
        if (!opened[page]) {
            core.openPage(doc, page);
            opened[page] = true;
            int w = core.getPageWidthPoint(doc, page);
            int h = core.getPageHeightPoint(doc, page);
            aspects[page] = (w > 0 && h > 0) ? (float) w / (float) h : 0.7f;
        }
    }

    /** ancho / alto de la página. */
    public synchronized float aspect(int page) {
        if (closed || page < 0 || page >= pageCount) return 0.7f;
        ensureOpen(page);
        return aspects[page];
    }

    /**
     * Dibuja la página para que quepa en boxW x boxH sin deformarse. El bitmap resultante tiene
     * justo el tamaño dibujado (no el de la caja) y fondo blanco.
     */
    public synchronized Bitmap render(int page, int boxW, int boxH) {
        if (closed || page < 0 || page >= pageCount) return null;
        ensureOpen(page);
        float a = aspects[page];
        int w = boxW;
        int h = Math.round(w / a);
        if (h > boxH) {
            h = boxH;
            w = Math.round(h * a);
        }
        if (w < 8) w = 8;
        if (h < 8) h = 8;
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bmp.eraseColor(Color.WHITE);
        core.renderPageBitmap(doc, bmp, page, 0, 0, w, h, true);
        return bmp;
    }

    public synchronized void close() {
        if (closed) return;
        closed = true;
        try {
            core.closeDocument(doc);
        } catch (Throwable ignored) {
        }
        try {
            if (pfd != null) pfd.close();
        } catch (Exception ignored) {
        }
    }
}
