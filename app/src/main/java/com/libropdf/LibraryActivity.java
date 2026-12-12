package com.libropdf;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** La estantería: tus PDF como libros con carátula; tocas uno y se abre. */
public class LibraryActivity extends Activity implements Covers.Listener {

    private static final int REQ_PICK = 11;

    private Library lib;
    private Covers covers;
    private final List<Book> books = new ArrayList<Book>();
    private BaseAdapter adapter;
    private TextView subtitle;
    private TextView empty;
    private boolean scanning;
    private boolean needRescan;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        lib = new Library(this);
        covers = new Covers(this, lib);
        covers.setListener(this);
        buildUi();
        rescan();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#21130B"));

        // Cabecera
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setBackgroundColor(Color.parseColor("#3A2112"));
        head.setPadding(Ui.dpi(this, 18), Ui.dpi(this, 10), Ui.dpi(this, 14), Ui.dpi(this, 10));

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("Librero");
        title.setTextColor(Color.parseColor("#F4E3B8"));
        title.setTextSize(26);
        title.setTypeface(Ui.SERIF_BOLD);
        titles.addView(title);
        subtitle = new TextView(this);
        subtitle.setText("Buscando libros…");
        subtitle.setTextColor(Color.parseColor("#B89868"));
        subtitle.setTextSize(13);
        subtitle.setTypeface(Ui.SERIF_ITALIC);
        titles.addView(subtitle);
        head.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView open = Ui.pill(this, "Abrir PDF…");
        open.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pick();
            }
        });
        head.addView(open);
        TextView refresh = Ui.pill(this, "Actualizar");
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.leftMargin = Ui.dpi(this, 8);
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                rescan();
            }
        });
        head.addView(refresh, rlp);
        root.addView(head, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Estantería
        FrameLayout body = new FrameLayout(this);
        GridView grid = new GridView(this);
        grid.setColumnWidth(Ui.dpi(this, 165));
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setHorizontalSpacing(0);
        grid.setVerticalSpacing(0);
        grid.setSelector(new ColorDrawable(Color.TRANSPARENT));
        grid.setCacheColorHint(Color.TRANSPARENT);
        grid.setVerticalScrollBarEnabled(false);
        adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return books.size();
            }

            @Override
            public Object getItem(int i) {
                return books.get(i);
            }

            @Override
            public long getItemId(int i) {
                return i;
            }

            @Override
            public View getView(int i, View convert, ViewGroup parent) {
                CoverCell cell = convert instanceof CoverCell ? (CoverCell) convert : new CoverCell(LibraryActivity.this);
                Book bk = books.get(i);
                cell.bind(bk, covers.get(bk), lib.lastPage(bk.key), lib.pageCount(bk.key));
                return cell;
            }
        };
        grid.setAdapter(adapter);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int pos, long id) {
                openBook(books.get(pos).file);
            }
        });
        body.addView(grid, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        empty = new TextView(this);
        empty.setTextColor(Color.parseColor("#D9C39A"));
        empty.setTextSize(16);
        empty.setTypeface(Ui.SERIF_ITALIC);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(Ui.dpi(this, 30), 0, Ui.dpi(this, 30), 0);
        empty.setVisibility(View.GONE);
        body.addView(empty, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(body, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
    }

    private void rescan() {
        if (scanning) {
            needRescan = true;
            return;
        }
        scanning = true;
        subtitle.setText("Buscando libros…");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<Book> found = lib.scan();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        scanning = false;
                        books.clear();
                        books.addAll(found);
                        adapter.notifyDataSetChanged();
                        int n = books.size();
                        subtitle.setText(n == 0 ? "Sin libros todavía"
                                : n + (n == 1 ? " libro en tu biblioteca" : " libros en tu biblioteca"));
                        empty.setText("No encontré PDF en el tablet.\n\nCopia tus libros a la memoria o a la SD,\no toca «Abrir PDF…» para elegir uno.");
                        empty.setVisibility(n == 0 ? View.VISIBLE : View.GONE);
                        if (needRescan) {
                            needRescan = false;
                            rescan();
                        }
                    }
                });
            }
        }, "scan").start();
    }

    private void pick() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("application/pdf");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(Intent.createChooser(i, "Elige un PDF"), REQ_PICK);
        } catch (Exception e) {
            Toast.makeText(this, "No hay una app para elegir archivos.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK || res != RESULT_OK || data == null || data.getData() == null) return;
        final Uri uri = data.getData();
        Toast.makeText(this, "Abriendo libro…", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final File f = lib.fileFromPicked(uri);
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            needRescan = true;
                            openBook(f);
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(LibraryActivity.this, "No se pudo abrir: " + e.getMessage(),
                                    Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        }).start();
    }

    private void openBook(File f) {
        Intent i = new Intent(this, ReaderActivity.class);
        i.putExtra(ReaderActivity.EXTRA_PATH, f.getAbsolutePath());
        startActivity(i);
    }

    @Override
    public void onCoverReady() {
        adapter.notifyDataSetChanged();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (adapter != null && !books.isEmpty()) {
            // Reordena: el último libro leído sube al principio.
            rescan();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        covers.shutdown();
    }
}
