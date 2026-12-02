package javax.microedition.lcdui;

public class Gauge extends Item {
    public static final int INDEFINITE = -1, CONTINUOUS_IDLE = 0, INCREMENTAL_IDLE = 1,
            CONTINUOUS_RUNNING = 2, INCREMENTAL_UPDATING = 3;
    private final boolean interactive;
    private int max, value;

    public Gauge(String label, boolean interactive, int maxValue, int initialValue) {
        super(label); this.interactive = interactive; max = maxValue; value = initialValue;
    }
    public void setValue(int v) { value = v; changed(); }
    public int getValue() { return value; }
    public void setValueFromUi(int v) { value = v; }
    public void setMaxValue(int m) { max = m; changed(); }
    public int getMaxValue() { return max; }
    public boolean isInteractive() { return interactive; }
}
