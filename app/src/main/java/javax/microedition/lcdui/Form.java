package javax.microedition.lcdui;

import java.util.ArrayList;

public class Form extends Screen {
    private final ArrayList<Item> items = new ArrayList<Item>();
    private ItemStateListener stateListener;

    public Form(String title) { super(title); }
    public Form(String title, Item[] its) {
        super(title);
        if (its != null) for (int i = 0; i < its.length; i++) append(its[i]);
    }

    public int append(Item item) {
        if (item == null) throw new NullPointerException();
        synchronized (items) { items.add(item); }
        item.owner = this;
        Display.notifyChanged(this);
        return items.size() - 1;
    }
    public int append(String str) { return append(new StringItem(null, str)); }
    public int append(Image img) { return append(new ImageItem(null, img, Item.LAYOUT_DEFAULT, null)); }
    public void insert(int i, Item item) { synchronized (items) { items.add(i, item); } item.owner = this; Display.notifyChanged(this); }
    public void delete(int i) { synchronized (items) { items.remove(i).owner = null; } Display.notifyChanged(this); }
    public void deleteAll() { synchronized (items) { items.clear(); } Display.notifyChanged(this); }
    public void set(int i, Item item) { synchronized (items) { items.set(i, item); } item.owner = this; Display.notifyChanged(this); }
    public Item get(int i) { synchronized (items) { return items.get(i); } }
    public int size() { synchronized (items) { return items.size(); } }
    public void setItemStateListener(ItemStateListener l) { stateListener = l; }
    void itemStateChanged(final Item item) {
        final ItemStateListener l = stateListener;
        if (l != null) EventQueue.post(new Runnable() { public void run() { l.itemStateChanged(item); } });
    }
}
