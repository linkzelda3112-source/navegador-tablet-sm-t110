package javax.microedition.lcdui;

public class StringItem extends Item {
    private String text;
    private int appearance;
    private Font font = Font.getDefaultFont();

    public StringItem(String label, String text) { this(label, text, PLAIN); }
    public StringItem(String label, String text, int appearanceMode) {
        super(label); this.text = text; this.appearance = appearanceMode;
    }
    public String getText() { return text; }
    public void setText(String t) { text = t; changed(); }
    public int getAppearanceMode() { return appearance; }
    public void setFont(Font f) { font = f; }
    public Font getFont() { return font; }
}
