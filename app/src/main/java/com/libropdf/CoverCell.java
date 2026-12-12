package com.libropdf;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

/** Una celda de la estantería: un libro de pie sobre la tabla de madera, con su carátula. */
public class CoverCell extends View {

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Rect src = new Rect();
    private final Path path = new Path();

    private Book book;
    private Bitmap cover;
    private int lastPage;
    private int pages;

    public CoverCell(Context c) {
        super(c);
    }

    public void bind(Book b, Bitmap cover, int lastPage, int pages) {
        this.book = b;
        this.cover = cover;
        this.lastPage = lastPage;
        this.pages = pages;
        invalidate();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = MeasureSpec.getSize(wSpec);
        setMeasuredDimension(w, Math.round(w * 1.62f));
    }

    private float dp(float v) {
        return Ui.dp(getContext(), v);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (book == null) return;
        float w = getWidth(), h = getHeight();
        float plankH = dp(30);
        float py = h - plankH;

        // Fondo del estante (madera oscura)
        p.setShader(new LinearGradient(0, 0, 0, py, 0xFF21130B, 0xFF3A2315, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, py, p);
        p.setShader(null);
        // Sombra de la tabla sobre el fondo
        p.setShader(new LinearGradient(0, py - dp(14), 0, py, 0x00000000, 0x88000000, Shader.TileMode.CLAMP));
        c.drawRect(0, py - dp(14), w, py, p);
        p.setShader(null);

        // El libro
        float aspect = 1.5f;
        if (cover != null) aspect = Math.max(1.3f, Math.min(1.65f, (float) cover.getHeight() / cover.getWidth()));
        float bw = w * 0.60f;
        float bh = bw * aspect;
        float maxH = py - dp(14);
        if (bh > maxH) {
            bh = maxH;
            bw = bh / aspect;
        }
        float x0 = (w - bw) / 2f;
        float y1 = py + dp(1);
        float y0 = y1 - bh;

        // Sombra en la tabla
        p.setColor(0x66000000);
        rf.set(x0 - dp(3), y1 - dp(3), x0 + bw + dp(14), y1 + dp(6));
        c.drawOval(rf, p);

        // Cantos de las hojas (a la derecha del libro)
        p.setColor(0xFFEBDFC2);
        rf.set(x0 + bw - dp(1), y0 + dp(3), x0 + bw + dp(4), y1 - dp(1));
        c.drawRect(rf, p);
        p.setColor(0x33000000);
        for (float yy = y0 + dp(5); yy < y1 - dp(2); yy += dp(3)) {
            c.drawRect(x0 + bw, yy, x0 + bw + dp(4), yy + 1, p);
        }

        // Portada
        rf.set(x0, y0, x0 + bw, y1);
        if (cover != null) {
            float cr = (float) cover.getWidth() / cover.getHeight();
            float br = bw / bh;
            if (cr > br) {
                int sw = Math.round(cover.getHeight() * br);
                int sx = (cover.getWidth() - sw) / 2;
                src.set(sx, 0, sx + sw, cover.getHeight());
            } else {
                int sh = Math.round(cover.getWidth() / br);
                src.set(0, 0, cover.getWidth(), sh);
            }
            c.drawBitmap(cover, src, rf, p);
        } else {
            int hue = Math.abs(book.title.hashCode()) % 360;
            p.setColor(Color.HSVToColor(new float[]{hue, 0.55f, 0.38f}));
            c.drawRect(rf, p);
            p.setColor(0x55E8C77A);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(1.2f));
            rf.inset(dp(8), dp(8));
            c.drawRect(rf, p);
            p.setStyle(Paint.Style.FILL);
            tp.setColor(0xFFE8C77A);
            tp.setTypeface(Ui.SERIF_BOLD);
            tp.setTextSize(dp(13));
            int tw = Math.round(bw - dp(26));
            StaticLayout sl = new StaticLayout(TextUtils.ellipsize(book.title, tp, tw * 4f,
                    TextUtils.TruncateAt.END), tp, tw, Layout.Alignment.ALIGN_CENTER, 1f, 0f, false);
            c.save();
            c.translate(x0 + dp(13), y0 + (bh - sl.getHeight()) / 2f);
            sl.draw(c);
            c.restore();
        }

        // Lomo (a la izquierda)
        p.setShader(new LinearGradient(x0, 0, x0 + bw * 0.12f, 0, 0xAA000000, 0x00000000, Shader.TileMode.CLAMP));
        c.drawRect(x0, y0, x0 + bw * 0.12f, y1, p);
        p.setShader(null);
        p.setColor(0x44FFFFFF);
        c.drawRect(x0 + bw * 0.075f, y0, x0 + bw * 0.075f + 1, y1, p);

        // Brillo
        p.setShader(new LinearGradient(x0, y0, x0 + bw, y0 + bh * 0.7f, 0x38FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawRect(x0, y0, x0 + bw, y1, p);
        p.setShader(null);

        // Borde
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1));
        p.setColor(0x99000000);
        c.drawRect(x0, y0, x0 + bw, y1, p);
        p.setStyle(Paint.Style.FILL);

        // Marcapáginas si ya lo empezaste
        if (lastPage > 0) {
            boolean done = pages > 0 && lastPage >= pages - 2;
            p.setColor(done ? 0xFFC9A14A : 0xFFB3262E);
            float rx = x0 + bw - dp(22);
            path.reset();
            path.moveTo(rx, y0);
            path.lineTo(rx + dp(14), y0);
            path.lineTo(rx + dp(14), y0 + dp(30));
            path.lineTo(rx + dp(7), y0 + dp(24));
            path.lineTo(rx, y0 + dp(30));
            path.close();
            c.drawPath(path, p);
        }

        // La tabla de madera
        p.setShader(new LinearGradient(0, py, 0, h, 0xFFA6733F, 0xFF6A4223, Shader.TileMode.CLAMP));
        c.drawRect(0, py, w, h, p);
        p.setShader(null);
        p.setColor(0x55FFFFFF);
        c.drawRect(0, py, w, py + dp(1.5f), p);
        p.setColor(0x33000000);
        c.drawRect(0, py + dp(5), w, py + dp(5) + 1, p);
        c.drawRect(0, h - dp(7), w, h - dp(7) + 1, p);

        // Título (y avance) sobre la tabla
        String label = book.title;
        String right = "";
        if (pages > 0 && lastPage > 0) right = Math.min(100, Math.round(100f * (lastPage + 1) / pages)) + "%";
        tp.setTypeface(Ui.SERIF_BOLD);
        tp.setTextSize(dp(11.5f));
        tp.setColor(0xFFFBF0D6);
        tp.setShadowLayer(1.5f, 0, 1, 0xCC000000);
        float avail = w - dp(14) - (right.length() > 0 ? dp(34) : 0);
        CharSequence t = TextUtils.ellipsize(label, tp, avail, TextUtils.TruncateAt.END);
        c.drawText(t, 0, t.length(), dp(8), py + dp(5) + (plankH - dp(5) + tp.getTextSize()) / 2f - dp(3), tp);
        if (right.length() > 0) {
            tp.setColor(0xFFF2D488);
            c.drawText(right, w - dp(8) - tp.measureText(right),
                    py + dp(5) + (plankH - dp(5) + tp.getTextSize()) / 2f - dp(3), tp);
        }
        tp.clearShadowLayer();
    }
}
