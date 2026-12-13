package com.safarifoto;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Bundle;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.util.List;

/** Las fotos que sacaste, con su puntaje. */
public class AlbumActivity extends Activity {
    private List<Album.Entry> items;
    private GridView grid;
    private TextView empty;
    private float dp;
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(40) ;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF15301C);
        grid = new GridView(this);
        grid.setNumColumns(3);
        grid.setHorizontalSpacing((int) (8 * dp));
        grid.setVerticalSpacing((int) (8 * dp));
        grid.setPadding((int) (12 * dp), (int) (12 * dp), (int) (12 * dp), (int) (12 * dp));
        root.addView(grid);
        empty = new TextView(this);
        empty.setText("Aún no hay fotos.\nSal de safari y saca algunas.");
        empty.setTextColor(0xFFDDEEDD);
        empty.setTextSize(20);
        empty.setGravity(Gravity.CENTER);
        root.addView(empty, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                show(items.get(pos));
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        items = Album.list(this);
        empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        grid.setAdapter(new Adapter());
    }

    private Bitmap load(Album.Entry e, int sample) {
        String key = e.file + sample;
        Bitmap b = cache.get(key);
        if (b != null) return b;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        b = BitmapFactory.decodeFile(new File(Album.dir(this), e.file).getPath(), o);
        if (b != null && sample > 1) cache.put(key, b);
        return b;
    }

    private static String stars(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 5; i++) sb.append(i < n ? '*' : '-');
        return sb.toString();
    }

    private void show(final Album.Entry e) {
        ImageView v = new ImageView(this);
        v.setAdjustViewBounds(true);
        v.setImageBitmap(load(e, 1));
        new AlertDialog.Builder(this)
                .setTitle(e.points + " puntos  [" + stars(e.stars) + "]")
                .setMessage(e.names.length() > 0 ? e.names : "Sin criaturas")
                .setView(v)
                .setPositiveButton("CERRAR", null)
                .setNegativeButton("BORRAR", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        Album.delete(AlbumActivity.this, e);
                        cache.evictAll();
                        refresh();
                    }
                })
                .show();
    }

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int i, View convert, ViewGroup parent) {
            Context c = AlbumActivity.this;
            LinearLayout box = new LinearLayout(c);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackgroundColor(0xFF24472C);
            ImageView img = new ImageView(c);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            Album.Entry e = items.get(i);
            img.setImageBitmap(load(e, 4));
            box.addView(img, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (130 * dp)));
            TextView t = new TextView(c);
            t.setText(e.points + " pts  " + stars(e.stars));
            t.setTextColor(Color.WHITE);
            t.setPadding((int) (6 * dp), (int) (4 * dp), (int) (6 * dp), (int) (4 * dp));
            box.addView(t);
            return box;
        }
    }
}
