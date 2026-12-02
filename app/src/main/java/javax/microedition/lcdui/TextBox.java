package javax.microedition.lcdui;

public class TextBox extends Screen {
    private String text;
    private int maxSize, constraints;

    public TextBox(String title, String text, int maxSize, int constraints) {
        super(title);
        this.text = text == null ? "" : text; this.maxSize = maxSize; this.constraints = constraints;
    }
    public String getString() { return text; }
    public void setString(String s) { text = s == null ? "" : s; Display.notifyChanged(this); }
    public int getChars(char[] data) { text.getChars(0, text.length(), data, 0); return text.length(); }
    public void setChars(char[] data, int offset, int length) { text = new String(data, offset, length); }
    public void insert(String src, int position) { text = text.substring(0, position) + src + text.substring(position); }
    public void delete(int offset, int length) { text = text.substring(0, offset) + text.substring(offset + length); }
    public int getMaxSize() { return maxSize; }
    public int setMaxSize(int m) { maxSize = m; return m; }
    public int size() { return text.length(); }
    public int getCaretPosition() { return text.length(); }
    public void setConstraints(int c) { constraints = c; }
    public int getConstraints() { return constraints; }
    public void setInitialInputMode(String s) {}
    /** Lo usa la interfaz nativa al editar. */
    public void setStringFromUi(String s) { text = s == null ? "" : s; }
}
