package com.j2meplay.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import java.util.List;
import javax.microedition.lcdui.*;

/** Convierte Form, List, Alert y TextBox de MIDP en pantallas nativas de Android. */
final class NativeScreens {
    private NativeScreens() {}

    private static final int BG = 0xFF12151B, CARD = 0xFF1C2028, TEXT = 0xFFE8ECF2, DIM = 0xFF9AA4B2, ACCENT = 0xFF4F8CFF;

    static View build(final Activity a, final Displayable d) {
        final float dp = a.getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        int pad = (int) (14 * dp);
        root.setPadding(pad, (int) (28 * dp), pad, pad);

        String title = d.getTitle();
        if (title != null && title.length() > 0) {
            TextView t = text(a, title, 20, TEXT, true);
            t.setPadding(0, 0, 0, (int) (10 * dp));
            root.addView(t);
        }

        View content;
        if (d instanceof Alert) content = alert(a, (Alert) d, dp);
        else if (d instanceof javax.microedition.lcdui.List) content = list(a, (javax.microedition.lcdui.List) d, dp);
        else if (d instanceof Form) content = form(a, (Form) d, dp);
        else if (d instanceof TextBox) content = textBox(a, (TextBox) d, dp);
        else content = text(a, "(pantalla no soportada)", 16, DIM, false);

        ScrollView sv = new ScrollView(a);
        sv.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(commandBar(a, d, dp));
        return root;
    }

    // ------------------------------------------------------------------ utilidades

    private static TextView text(Activity a, String s, int sp, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s == null ? "" : s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private static Button button(Activity a, String label, float dp) {
        Button b = new Button(a);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(ACCENT);
        b.setMinHeight((int) (48 * dp));
        return b;
    }

    private static View commandBar(final Activity a, final Displayable d, float dp) {
        final List<Command> cmds = d.getCommandList();
        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setPadding(0, (int) (8 * dp), 0, 0);
        if (d instanceof Alert && cmds.isEmpty()) {
            Button ok = button(a, "OK", dp);
            ok.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { dismissAlert((Alert) d); }
            });
            bar.addView(ok, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            return bar;
        }
        int inline = cmds.size() > 4 ? 3 : cmds.size();
        for (int i = 0; i < inline; i++) {
            final Command c = cmds.get(i);
            Button b = button(a, c.getLabel(), dp);
            b.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { fire(d, c); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins((int) (3 * dp), 0, (int) (3 * dp), 0);
            bar.addView(b, lp);
        }
        if (cmds.size() > 4) {
            Button more = button(a, "Mas...", dp);
            more.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    String[] labels = new String[cmds.size() - 3];
                    for (int i = 3; i < cmds.size(); i++) labels[i - 3] = cmds.get(i).getLabel();
                    new AlertDialog.Builder(a).setItems(labels, new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface dialog, int which) { fire(d, cmds.get(which + 3)); }
                    }).show();
                }
            });
            bar.addView(more, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return bar;
    }

    private static void fire(Displayable d, Command c) {
        d.fireCommand(c);
    }

    private static void dismissAlert(Alert al) {
        Displayable next = al.getNextDisplayable();
        if (next != null) Display.show(next);
    }

    // ------------------------------------------------------------------ Alert

    private static View alert(final Activity a, final Alert al, float dp) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        if (al.getImage() != null) {
            ImageView iv = new ImageView(a);
            iv.setImageBitmap(al.getImage().getBitmap());
            iv.setAdjustViewBounds(true);
            iv.setMinimumHeight((int) (48 * dp));
            box.addView(iv);
        }
        TextView t = text(a, al.getString(), 17, TEXT, false);
        t.setPadding(0, (int) (10 * dp), 0, (int) (10 * dp));
        box.addView(t);
        int timeout = al.getTimeout();
        if (timeout > 0) {
            box.postDelayed(new Runnable() {
                public void run() {
                    if (Display.getCurrentDisplayable() == al) dismissAlert(al);
                }
            }, timeout);
        }
        return box;
    }

    // ------------------------------------------------------------------ List

    private static View list(final Activity a, final javax.microedition.lcdui.List l, final float dp) {
        final LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        final int type = l.getListType();
        for (int i = 0; i < l.size(); i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundColor(CARD);
            row.setMinimumHeight((int) (52 * dp));
            row.setPadding((int) (12 * dp), (int) (8 * dp), (int) (12 * dp), (int) (8 * dp));
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rp.setMargins(0, 0, 0, (int) (4 * dp));
            Image img = l.getImage(i);
            if (img != null) {
                ImageView iv = new ImageView(a);
                iv.setImageBitmap(img.getBitmap());
                LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams((int) (32 * dp), (int) (32 * dp));
                ip.rightMargin = (int) (10 * dp);
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                row.addView(iv, ip);
            }
            String prefix = "";
            if (type == Choice.EXCLUSIVE) prefix = l.isSelected(i) ? "(•) " : "( ) ";
            else if (type == Choice.MULTIPLE) prefix = l.isSelected(i) ? "[x] " : "[ ] ";
            TextView tv = text(a, prefix + l.getString(i), 17, l.isSelected(i) && type == Choice.IMPLICIT ? ACCENT : TEXT, false);
            row.addView(tv);
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (type == Choice.IMPLICIT) {
                        l.setSelectedFromUi(idx, true);
                        Command sc = l.getSelectCommand();
                        if (sc != null) l.fireCommand(sc);
                    } else if (type == Choice.MULTIPLE) {
                        boolean now = !l.isSelected(idx);
                        l.setSelectedFromUi(idx, now);
                        ((TextView) ((LinearLayout) v).getChildAt(((LinearLayout) v).getChildCount() - 1))
                                .setText((now ? "[x] " : "[ ] ") + l.getString(idx));
                    } else {
                        l.setSelectedFromUi(idx, true);
                        for (int k = 0; k < box.getChildCount(); k++) {
                            LinearLayout r = (LinearLayout) box.getChildAt(k);
                            TextView t = (TextView) r.getChildAt(r.getChildCount() - 1);
                            t.setText((k == idx ? "(•) " : "( ) ") + l.getString(k));
                        }
                    }
                }
            });
            box.addView(row, rp);
        }
        return box;
    }

    // ------------------------------------------------------------------ TextBox

    private static View textBox(Activity a, final TextBox tb, float dp) {
        EditText e = new EditText(a);
        e.setText(tb.getString());
        e.setTextColor(TEXT);
        e.setMinLines(4);
        e.setGravity(Gravity.TOP);
        applyConstraints(e, tb.getConstraints());
        if (tb.getMaxSize() > 0) e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(tb.getMaxSize())});
        e.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(Editable s) { tb.setStringFromUi(s.toString()); }
        });
        return e;
    }

    private static void applyConstraints(EditText e, int constraints) {
        int base = constraints & TextField.CONSTRAINT_MASK;
        int type;
        switch (base) {
            case TextField.EMAILADDR: type = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS; break;
            case TextField.NUMERIC: type = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED; break;
            case TextField.PHONENUMBER: type = InputType.TYPE_CLASS_PHONE; break;
            case TextField.URL: type = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI; break;
            case TextField.DECIMAL: type = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED; break;
            default: type = InputType.TYPE_CLASS_TEXT;
        }
        if ((constraints & TextField.PASSWORD) != 0) {
            if ((type & InputType.TYPE_CLASS_NUMBER) != 0) type |= InputType.TYPE_NUMBER_VARIATION_PASSWORD;
            else type |= InputType.TYPE_TEXT_VARIATION_PASSWORD;
        }
        e.setInputType(type);
        if ((constraints & TextField.UNEDITABLE) != 0) e.setEnabled(false);
    }

    // ------------------------------------------------------------------ Form

    private static View form(final Activity a, final Form f, final float dp) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < f.size(); i++) {
            final Item item = f.get(i);
            LinearLayout wrap = new LinearLayout(a);
            wrap.setOrientation(LinearLayout.VERTICAL);
            wrap.setPadding(0, (int) (6 * dp), 0, (int) (6 * dp));
            String label = item.getLabel();
            if (label != null && label.length() > 0) wrap.addView(text(a, label, 14, DIM, true));
            View w = widget(a, f, item, dp);
            if (w != null) wrap.addView(w);
            box.addView(wrap);
        }
        return box;
    }

    private static View widget(final Activity a, final Form f, final Item item, final float dp) {
        if (item instanceof StringItem) {
            final StringItem si = (StringItem) item;
            if (si.getAppearanceMode() == Item.BUTTON) {
                Button b = button(a, si.getText(), dp);
                b.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) { fireItem(item); }
                });
                return b;
            }
            TextView t = text(a, si.getText(), 16, si.getAppearanceMode() == Item.HYPERLINK ? ACCENT : TEXT, false);
            if (si.getAppearanceMode() == Item.HYPERLINK) t.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { fireItem(item); }
            });
            return t;
        }
        if (item instanceof TextField) {
            final TextField tf = (TextField) item;
            EditText e = new EditText(a);
            e.setText(tf.getString());
            e.setTextColor(TEXT);
            applyConstraints(e, tf.getConstraints());
            if (tf.getMaxSize() > 0) e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(tf.getMaxSize())});
            e.addTextChangedListener(new TextWatcher() {
                public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
                public void onTextChanged(CharSequence s, int st, int b, int c) {}
                public void afterTextChanged(Editable s) { tf.setStringFromUi(s.toString()); item.notifyStateChanged(); }
            });
            return e;
        }
        if (item instanceof Gauge) {
            final Gauge g = (Gauge) item;
            if (g.isInteractive()) {
                SeekBar sb = new SeekBar(a);
                sb.setMax(Math.max(1, g.getMaxValue()));
                sb.setProgress(g.getValue());
                sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    public void onProgressChanged(SeekBar s, int p, boolean user) {
                        if (user) { g.setValueFromUi(p); item.notifyStateChanged(); }
                    }
                    public void onStartTrackingTouch(SeekBar s) {}
                    public void onStopTrackingTouch(SeekBar s) {}
                });
                return sb;
            }
            ProgressBar pb = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
            if (g.getMaxValue() == Gauge.INDEFINITE) pb.setIndeterminate(true);
            else { pb.setMax(Math.max(1, g.getMaxValue())); pb.setProgress(g.getValue()); }
            return pb;
        }
        if (item instanceof ChoiceGroup) {
            final ChoiceGroup cg = (ChoiceGroup) item;
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            if (cg.getChoiceType() == Choice.MULTIPLE) {
                for (int i = 0; i < cg.size(); i++) {
                    final int idx = i;
                    CheckBox cb = new CheckBox(a);
                    cb.setText(cg.getString(i));
                    cb.setTextColor(TEXT);
                    cb.setChecked(cg.isSelected(i));
                    cb.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                        public void onCheckedChanged(CompoundButton b, boolean c) { cg.setSelectedFromUi(idx, c); item.notifyStateChanged(); }
                    });
                    col.addView(cb);
                }
            } else {
                RadioGroup rg = new RadioGroup(a);
                final int[] ids = new int[cg.size()];
                for (int i = 0; i < cg.size(); i++) {
                    RadioButton rb = new RadioButton(a);
                    rb.setId(View.generateViewId());
                    ids[i] = rb.getId();
                    rb.setText(cg.getString(i));
                    rb.setTextColor(TEXT);
                    rg.addView(rb);
                    if (cg.isSelected(i)) rb.setChecked(true);
                }
                rg.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
                    public void onCheckedChanged(RadioGroup g, int checkedId) {
                        for (int i = 0; i < ids.length; i++) if (ids[i] == checkedId) { cg.setSelectedFromUi(i, true); item.notifyStateChanged(); }
                    }
                });
                col.addView(rg);
            }
            return col;
        }
        if (item instanceof ImageItem) {
            ImageItem ii = (ImageItem) item;
            if (ii.getImage() == null) return text(a, ii.getAltText(), 14, DIM, false);
            ImageView iv = new ImageView(a);
            iv.setImageBitmap(ii.getImage().getBitmap());
            iv.setAdjustViewBounds(true);
            return iv;
        }
        if (item instanceof Spacer) {
            View v = new View(a);
            v.setMinimumHeight(Math.max(1, (int) (item.getMinimumHeight() * dp / 2)));
            return v;
        }
        return null;
    }

    private static void fireItem(Item item) {
        ItemCommandListener l = item.getItemCommandListener();
        if (l == null) return;
        Command c = item.getDefaultCommand();
        if (c == null && !item.getItemCommands().isEmpty()) c = item.getItemCommands().get(0);
        if (c != null) l.commandAction(c, item);
    }
}
