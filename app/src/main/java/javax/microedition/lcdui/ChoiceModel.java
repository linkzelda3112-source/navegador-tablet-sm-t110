package javax.microedition.lcdui;

import java.util.ArrayList;

/** Implementacion comun de Choice para List y ChoiceGroup. */
class ChoiceModel {
    final ArrayList<String> strings = new ArrayList<String>();
    final ArrayList<Image> images = new ArrayList<Image>();
    final ArrayList<Boolean> selected = new ArrayList<Boolean>();
    final int type;
    int fit;

    ChoiceModel(int type) { this.type = type; }

    int size() { return strings.size(); }

    private void check(int i) { if (i < 0 || i >= strings.size()) throw new IndexOutOfBoundsException(); }

    String getString(int i) { check(i); return strings.get(i); }
    Image getImage(int i) { check(i); return images.get(i); }

    int append(String s, Image im) {
        if (s == null) throw new NullPointerException();
        strings.add(s); images.add(im);
        selected.add(Boolean.valueOf(type != Choice.MULTIPLE && strings.size() == 1 && type != Choice.IMPLICIT));
        if (type == Choice.IMPLICIT && strings.size() == 1) selected.set(0, Boolean.TRUE);
        return strings.size() - 1;
    }

    void insert(int i, String s, Image im) {
        if (i < 0 || i > strings.size()) throw new IndexOutOfBoundsException();
        strings.add(i, s); images.add(i, im); selected.add(i, Boolean.FALSE);
        if (strings.size() == 1 && type != Choice.MULTIPLE) selected.set(0, Boolean.TRUE);
    }

    void delete(int i) {
        check(i);
        boolean was = selected.get(i);
        strings.remove(i); images.remove(i); selected.remove(i);
        if (was && type != Choice.MULTIPLE && !strings.isEmpty()) selected.set(Math.min(i, strings.size() - 1), Boolean.TRUE);
    }

    void deleteAll() { strings.clear(); images.clear(); selected.clear(); }

    void set(int i, String s, Image im) { check(i); strings.set(i, s); images.set(i, im); }

    boolean isSelected(int i) { check(i); return selected.get(i); }

    int getSelectedIndex() {
        if (type == Choice.MULTIPLE) return -1;
        for (int i = 0; i < selected.size(); i++) if (selected.get(i)) return i;
        return -1;
    }

    int getSelectedFlags(boolean[] out) {
        int n = 0;
        for (int i = 0; i < selected.size(); i++) {
            boolean s = selected.get(i);
            if (i < out.length) out[i] = s;
            if (s) n++;
        }
        for (int i = selected.size(); i < out.length; i++) out[i] = false;
        return n;
    }

    void setSelectedIndex(int i, boolean sel) {
        check(i);
        if (type == Choice.MULTIPLE) { selected.set(i, sel); return; }
        if (!sel) return;
        for (int k = 0; k < selected.size(); k++) selected.set(k, k == i);
    }

    void setSelectedFlags(boolean[] flags) {
        if (type == Choice.MULTIPLE) {
            for (int i = 0; i < selected.size() && i < flags.length; i++) selected.set(i, flags[i]);
        } else {
            for (int i = 0; i < flags.length && i < selected.size(); i++) if (flags[i]) { setSelectedIndex(i, true); return; }
        }
    }
}
