package javax.microedition.lcdui;

public class List extends Screen implements Choice {
    public static final Command SELECT_COMMAND = new Command("", Command.SCREEN, 0);
    private final ChoiceModel m;
    private Command selectCommand = SELECT_COMMAND;

    public List(String title, int listType) {
        super(title);
        if (listType != EXCLUSIVE && listType != MULTIPLE && listType != IMPLICIT) throw new IllegalArgumentException();
        m = new ChoiceModel(listType);
    }
    public List(String title, int listType, String[] strings, Image[] images) {
        this(title, listType);
        for (int i = 0; i < strings.length; i++) append(strings[i], images == null ? null : images[i]);
    }
    public int size() { return m.size(); }
    public String getString(int i) { return m.getString(i); }
    public Image getImage(int i) { return m.getImage(i); }
    public int append(String s, Image im) { int r = m.append(s, im); Display.notifyChanged(this); return r; }
    public void insert(int i, String s, Image im) { m.insert(i, s, im); Display.notifyChanged(this); }
    public void delete(int i) { m.delete(i); Display.notifyChanged(this); }
    public void deleteAll() { m.deleteAll(); Display.notifyChanged(this); }
    public void set(int i, String s, Image im) { m.set(i, s, im); Display.notifyChanged(this); }
    public boolean isSelected(int i) { return m.isSelected(i); }
    public int getSelectedIndex() { return m.getSelectedIndex(); }
    public int getSelectedFlags(boolean[] a) { return m.getSelectedFlags(a); }
    public void setSelectedIndex(int i, boolean s) { m.setSelectedIndex(i, s); Display.notifyChanged(this); }
    public void setSelectedFlags(boolean[] a) { m.setSelectedFlags(a); Display.notifyChanged(this); }
    public void setFitPolicy(int p) { m.fit = p; }
    public int getFitPolicy() { return m.fit; }
    public void setFont(int i, Font f) {}
    public Font getFont(int i) { return Font.getDefaultFont(); }
    public void setSelectCommand(Command c) { selectCommand = c; }
    public Command getSelectCommand() { return selectCommand; }
    public int getListType() { return m.type; }
    public void setSelectedFromUi(int i, boolean sel) { m.setSelectedIndex(i, sel); }
}
