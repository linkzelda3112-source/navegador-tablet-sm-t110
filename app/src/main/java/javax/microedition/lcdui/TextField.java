package javax.microedition.lcdui;

public class TextField extends Item {
    public static final int ANY = 0, EMAILADDR = 1, NUMERIC = 2, PHONENUMBER = 3, URL = 4, DECIMAL = 5,
            PASSWORD = 0x10000, UNEDITABLE = 0x20000, SENSITIVE = 0x40000, NON_PREDICTIVE = 0x80000,
            INITIAL_CAPS_WORD = 0x100000, INITIAL_CAPS_SENTENCE = 0x200000, CONSTRAINT_MASK = 0xFFFF;
    private String text;
    private int maxSize, constraints;

    public TextField(String label, String text, int maxSize, int constraints) {
        super(label); this.text = text == null ? "" : text; this.maxSize = maxSize; this.constraints = constraints;
    }
    public String getString() { return text; }
    /** La interfaz nativa actualiza el texto sin reconstruir la pantalla. */
    public void setStringFromUi(String s) { text = s == null ? "" : s; }
    public void setString(String s) { text = s == null ? "" : s; changed(); }
    public int getChars(char[] data) { text.getChars(0, text.length(), data, 0); return text.length(); }
    public void setChars(char[] data, int offset, int length) { text = new String(data, offset, length); changed(); }
    public void insert(String src, int position) { text = text.substring(0, position) + src + text.substring(position); changed(); }
    public void delete(int offset, int length) { text = text.substring(0, offset) + text.substring(offset + length); changed(); }
    public int getMaxSize() { return maxSize; }
    public int setMaxSize(int m) { maxSize = m; return m; }
    public int size() { return text.length(); }
    public int getCaretPosition() { return text.length(); }
    public void setConstraints(int c) { constraints = c; }
    public int getConstraints() { return constraints; }
    public void setInitialInputMode(String characterSubset) {}
}
