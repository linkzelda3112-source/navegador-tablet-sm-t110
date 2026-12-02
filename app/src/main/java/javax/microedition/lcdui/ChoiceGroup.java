package javax.microedition.lcdui;

public class ChoiceGroup extends Item implements Choice {
    final ChoiceModel m;

    public ChoiceGroup(String label, int choiceType) {
        super(label);
        if (choiceType != EXCLUSIVE && choiceType != MULTIPLE && choiceType != POPUP) throw new IllegalArgumentException();
        m = new ChoiceModel(choiceType == POPUP ? EXCLUSIVE : choiceType);
    }
    public ChoiceGroup(String label, int choiceType, String[] strings, Image[] images) {
        this(label, choiceType);
        for (int i = 0; i < strings.length; i++) append(strings[i], images == null ? null : images[i]);
    }
    public int size() { return m.size(); }
    public String getString(int i) { return m.getString(i); }
    public Image getImage(int i) { return m.getImage(i); }
    public int append(String s, Image im) { int r = m.append(s, im); changed(); return r; }
    public void insert(int i, String s, Image im) { m.insert(i, s, im); changed(); }
    public void delete(int i) { m.delete(i); changed(); }
    public void deleteAll() { m.deleteAll(); changed(); }
    public void set(int i, String s, Image im) { m.set(i, s, im); changed(); }
    public boolean isSelected(int i) { return m.isSelected(i); }
    public int getSelectedIndex() { return m.getSelectedIndex(); }
    public int getSelectedFlags(boolean[] a) { return m.getSelectedFlags(a); }
    public void setSelectedIndex(int i, boolean s) { m.setSelectedIndex(i, s); changed(); }
    public void setSelectedFlags(boolean[] a) { m.setSelectedFlags(a); changed(); }
    public void setFitPolicy(int p) { m.fit = p; }
    public int getFitPolicy() { return m.fit; }
    public void setFont(int i, Font f) {}
    public Font getFont(int i) { return Font.getDefaultFont(); }
    public int getChoiceType() { return m.type; }
    public void setSelectedFromUi(int i, boolean sel) { m.setSelectedIndex(i, sel); }
}
