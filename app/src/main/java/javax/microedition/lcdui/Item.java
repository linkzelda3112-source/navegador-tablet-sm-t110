package javax.microedition.lcdui;

public abstract class Item {
    public static final int PLAIN = 0, HYPERLINK = 1, BUTTON = 2;
    public static final int LAYOUT_DEFAULT = 0, LAYOUT_LEFT = 1, LAYOUT_RIGHT = 2, LAYOUT_CENTER = 3,
            LAYOUT_TOP = 0x10, LAYOUT_BOTTOM = 0x20, LAYOUT_VCENTER = 0x30, LAYOUT_NEWLINE_BEFORE = 0x100,
            LAYOUT_NEWLINE_AFTER = 0x200, LAYOUT_SHRINK = 0x400, LAYOUT_VSHRINK = 0x4000,
            LAYOUT_EXPAND = 0x800, LAYOUT_VEXPAND = 0x2000, LAYOUT_2 = 0x8000;

    private String label;
    private int layout;
    private ItemCommandListener listener;
    Form owner;
    private final java.util.ArrayList<Command> commands = new java.util.ArrayList<Command>();
    private Command defaultCommand;

    Item(String label) { this.label = label; }

    public void setLabel(String l) { label = l; changed(); }
    public String getLabel() { return label; }
    public int getLayout() { return layout; }
    public void setLayout(int l) { layout = l; }
    public void addCommand(Command c) { if (!commands.contains(c)) commands.add(c); }
    public void removeCommand(Command c) { commands.remove(c); }
    public void setItemCommandListener(ItemCommandListener l) { listener = l; }
    public ItemCommandListener getItemCommandListener() { return listener; }
    public java.util.List<Command> getItemCommands() { return commands; }
    public int getPreferredWidth() { return -1; }
    public int getPreferredHeight() { return -1; }
    public void setPreferredSize(int w, int h) {}
    public int getMinimumWidth() { return 0; }
    public int getMinimumHeight() { return 0; }
    public void setDefaultCommand(Command c) { defaultCommand = c; addCommand(c); }
    public Command getDefaultCommand() { return defaultCommand; }
    public void notifyStateChanged() { if (owner != null) owner.itemStateChanged(this); }

    void changed() { if (owner != null) Display.notifyChanged(owner); }
}
