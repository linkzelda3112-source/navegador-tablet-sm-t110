package javax.microedition.lcdui;

import android.graphics.Paint;
import android.graphics.Typeface;
import java.util.HashMap;

public final class Font {
    public static final int FACE_SYSTEM = 0, FACE_MONOSPACE = 32, FACE_PROPORTIONAL = 64;
    public static final int STYLE_PLAIN = 0, STYLE_BOLD = 1, STYLE_ITALIC = 2, STYLE_UNDERLINED = 4;
    public static final int SIZE_SMALL = 8, SIZE_MEDIUM = 0, SIZE_LARGE = 16;
    public static final int FONT_STATIC_TEXT = 0, FONT_INPUT_TEXT = 1;

    private static final HashMap<Integer, Font> cache = new HashMap<Integer, Font>();

    private final int face, style, size;
    final Paint paint;
    private final int ascent, descent, height;

    private Font(int face, int style, int size) {
        this.face = face; this.style = style; this.size = size;
        paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.FILL);
        Typeface base = face == FACE_MONOSPACE ? Typeface.MONOSPACE
                : face == FACE_PROPORTIONAL ? Typeface.SANS_SERIF : Typeface.DEFAULT;
        int ts = ((style & STYLE_BOLD) != 0 ? Typeface.BOLD : 0) | ((style & STYLE_ITALIC) != 0 ? Typeface.ITALIC : 0);
        paint.setTypeface(Typeface.create(base, ts));
        paint.setUnderlineText((style & STYLE_UNDERLINED) != 0);
        float scale = Math.max(Display.screenWidth, Display.screenHeight) / 320f;
        float basePx = size == SIZE_SMALL ? 11f : size == SIZE_LARGE ? 18f : 14f;
        paint.setTextSize(Math.max(8f, basePx * scale));
        Paint.FontMetrics fm = paint.getFontMetrics();
        ascent = (int) Math.ceil(-fm.ascent);
        descent = (int) Math.ceil(fm.descent);
        height = ascent + descent;
    }

    public static synchronized Font getFont(int face, int style, int size) {
        if ((face != FACE_SYSTEM && face != FACE_MONOSPACE && face != FACE_PROPORTIONAL)
                || (size != SIZE_SMALL && size != SIZE_MEDIUM && size != SIZE_LARGE) || (style & ~7) != 0)
            throw new IllegalArgumentException();
        int key = face | (style << 8) | (size << 16) | (Display.screenHeight << 20);
        Font f = cache.get(key);
        if (f == null) { f = new Font(face, style, size); cache.put(key, f); }
        return f;
    }

    public static Font getFont(int fontSpecifier) { return getDefaultFont(); }

    public static Font getDefaultFont() { return getFont(FACE_SYSTEM, STYLE_PLAIN, SIZE_MEDIUM); }

    public int getStyle() { return style; }
    public int getSize() { return size; }
    public int getFace() { return face; }
    public boolean isPlain() { return style == STYLE_PLAIN; }
    public boolean isBold() { return (style & STYLE_BOLD) != 0; }
    public boolean isItalic() { return (style & STYLE_ITALIC) != 0; }
    public boolean isUnderlined() { return (style & STYLE_UNDERLINED) != 0; }
    public int getHeight() { return height; }
    public int getBaselinePosition() { return ascent; }
    int getDescent() { return descent; }

    public int charWidth(char ch) { return (int) Math.ceil(paint.measureText(String.valueOf(ch))); }

    public int charsWidth(char[] ch, int offset, int length) {
        if (offset < 0 || length < 0 || offset + length > ch.length) throw new ArrayIndexOutOfBoundsException();
        return (int) Math.ceil(paint.measureText(ch, offset, length));
    }

    public int stringWidth(String str) {
        if (str == null) throw new NullPointerException();
        return (int) Math.ceil(paint.measureText(str));
    }

    public int substringWidth(String str, int offset, int len) {
        if (offset < 0 || len < 0 || offset + len > str.length()) throw new StringIndexOutOfBoundsException();
        return (int) Math.ceil(paint.measureText(str, offset, offset + len));
    }
}
