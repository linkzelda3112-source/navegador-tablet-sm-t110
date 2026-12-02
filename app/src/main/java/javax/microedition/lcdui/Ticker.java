package javax.microedition.lcdui;

public class Ticker {
    private String text;
    public Ticker(String str) { if (str == null) throw new NullPointerException(); text = str; }
    public void setString(String s) { if (s == null) throw new NullPointerException(); text = s; }
    public String getString() { return text; }
}
