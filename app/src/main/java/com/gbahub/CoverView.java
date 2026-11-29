package com.gbahub;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.io.File;

/** Portada de un juego: la última captura de pantalla, o un degradado con las iniciales si aún no se ha jugado. */
final class CoverView extends View {
    private Bitmap bmp;      // captura de pantalla
    private Bitmap cover;    // carátula (de internet o de la galería)
    private final String initials;
    private final int c1, c2;
    private final float radius;
    private final boolean showPlay;
    private final Path clip = new Path();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF dst = new RectF();

    CoverView(Context c, Library.Game g, float radiusDp, boolean showPlay) {
        super(c);
        radius = Ui.dp(radiusDp);
        this.showPlay = showPlay;
        File t = Library.thumbFile(c, g.id);
        if (t.exists()) bmp = BitmapFactory.decodeFile(t.getPath());
        File cf = Library.coverFile(c, g.id);
        if (cf.exists()) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 2;
            cover = BitmapFactory.decodeFile(cf.getPath(), o);
        }
        // la tarjeta grande de "Continuar" prefiere la captura; la cuadrícula prefiere la carátula
        if (showPlay && bmp != null) cover = null;
        int h = Math.abs(g.id.hashCode());
        float hue = h % 360;
        c1 = android.graphics.Color.HSVToColor(new float[]{hue, 0.55f, 0.55f});
        c2 = android.graphics.Color.HSVToColor(new float[]{(hue + 40) % 360, 0.65f, 0.28f});
        initials = initials(g.name);
        text.setTextAlign(Paint.Align.CENTER);
        text.setFakeBoldText(true);
        text.setColor(0x66FFFFFF);
        paint.setFilterBitmap(true);
    }

    private static String initials(String name) {
        StringBuilder sb = new StringBuilder();
        for (String w : name.split("[\\s\\-_:]+")) {
            if (!w.isEmpty() && Character.isLetterOrDigit(w.charAt(0))) sb.append(Character.toUpperCase(w.charAt(0)));
            if (sb.length() >= 3) break;
        }
        return sb.length() == 0 ? "GBA" : sb.toString();
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = View.MeasureSpec.getSize(wSpec);
        setMeasuredDimension(w, Math.round(w * 2f / 3f));
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        rect.set(0, 0, w, h);
        clip.reset();
        clip.addRoundRect(rect, radius, radius, Path.Direction.CW);
    }

    @Override
    protected void onDraw(Canvas c) {
        c.save();
        c.clipPath(clip);
        if (cover != null) {
            paint.setShader(new LinearGradient(0, 0, rect.width(), rect.height(), c1, c2, Shader.TileMode.CLAMP));
            c.drawRect(rect, paint);
            paint.setShader(null);
            // la carátula se ve entera, centrada, sin deformarse
            float k = Math.min(rect.width() / cover.getWidth(), rect.height() / cover.getHeight());
            float w = cover.getWidth() * k, h = cover.getHeight() * k;
            dst.set(rect.centerX() - w / 2f, rect.centerY() - h / 2f, rect.centerX() + w / 2f, rect.centerY() + h / 2f);
            c.drawBitmap(cover, null, dst, paint);
        } else if (bmp != null) {
            c.drawBitmap(bmp, null, rect, paint);
        } else {
            paint.setShader(new LinearGradient(0, 0, rect.width(), rect.height(), c1, c2, Shader.TileMode.CLAMP));
            c.drawRect(rect, paint);
            paint.setShader(null);
            text.setTextSize(rect.height() * 0.42f);
            Paint.FontMetrics fm = text.getFontMetrics();
            c.drawText(initials, rect.centerX(), rect.centerY() - (fm.ascent + fm.descent) / 2f, text);
        }
        // sombra inferior para dar profundidad
        paint.setShader(new LinearGradient(0, rect.height() * 0.55f, 0, rect.height(), 0x00000000, 0x99000000, Shader.TileMode.CLAMP));
        c.drawRect(rect, paint);
        paint.setShader(null);
        if (showPlay) {
            float cx = rect.centerX(), cy = rect.centerY(), r = rect.height() * 0.17f;
            paint.setColor(0xCC000000);
            c.drawCircle(cx, cy, r, paint);
            paint.setColor(0xFFFFFFFF);
            Path p = new Path();
            p.moveTo(cx - r * 0.3f, cy - r * 0.5f);
            p.lineTo(cx + r * 0.55f, cy);
            p.lineTo(cx - r * 0.3f, cy + r * 0.5f);
            p.close();
            c.drawPath(p, paint);
        }
        c.restore();
    }
}
