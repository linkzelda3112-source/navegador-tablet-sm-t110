package javax.microedition.lcdui;

public class Alert extends Screen {
    public static final int FOREVER = -2;
    public static final Command DISMISS_COMMAND = new Command("OK", Command.OK, 0);

    private String text;
    private Image image;
    private AlertType type;
    private int timeout = 2000;
    private Gauge indicator;
    private Displayable next;

    public Alert(String title) { this(title, null, null, null); }
    public Alert(String title, String alertText, Image alertImage, AlertType alertType) {
        super(title);
        text = alertText; image = alertImage; type = alertType;
    }

    public int getDefaultTimeout() { return 2000; }
    public int getTimeout() { return timeout; }
    public void setTimeout(int time) { timeout = time; }
    public AlertType getType() { return type; }
    public void setType(AlertType t) { type = t; }
    public String getString() { return text; }
    public void setString(String s) { text = s; Display.notifyChanged(this); }
    public Image getImage() { return image; }
    public void setImage(Image i) { image = i; Display.notifyChanged(this); }
    public void setIndicator(Gauge g) { indicator = g; }
    public Gauge getIndicator() { return indicator; }
    void setNext(Displayable d) { next = d; }
    /** Pantalla a la que se vuelve al cerrar la alerta. */
    public Displayable getNextDisplayable() { return next; }
}
