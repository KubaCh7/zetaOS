package com.zetaos.apps;

import android.Manifest;
import android.app.AlertDialog;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.format.DateFormat;
import android.util.LruCache;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Galeria: photos by day in a grid of rounded tiles, albums, memories, and a floating bar to switch. */
public class GalleryActivity extends AppPage {
    /** What the viewer pages through. */
    static final List<Uri> items = new ArrayList<>();
    static final List<Boolean> videos = new ArrayList<>();
    /** Tests give tile colours (top, bottom) instead of photos. */
    static int[][] demoTones;
    static int tab;
    private static final LruCache<Uri, Bitmap> cache = new LruCache<>(120);
    private final ExecutorService pool = Executors.newFixedThreadPool(3);
    private boolean destroyed;

    private static final class Pic { Uri uri; long when; String bucket; boolean video; }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (items.isEmpty() && demoTones == null && granted(Manifest.permission.READ_EXTERNAL_STORAGE) && root.getChildCount() < 4) build();
    }

    private void build() {
        root.removeAllViews();
        overlay.removeAllViews();
        Ux.bottomRoom(this);
        Ux.title(this, L.t("Galeria", "Gallery"), Ux.pill(this, R.drawable.g_search, false, this::searchDialog));
        Ux.seg(this, new String[] {L.t("Zdjęcia", "Photos"), L.t("Albumy", "Albums"), L.t("Wspomnienia", "Memories")}, Math.min(tab, 2), i -> {
            tab = i;
            root.postDelayed(this::build, 260);
        });
        Ux.tabBar(this, new int[] {R.drawable.g_gallery, R.drawable.g_apps, R.drawable.g_heart, R.drawable.g_search}, Math.min(tab, 2), i -> {
            if (i == 3) { searchDialog(); return; }
            tab = i;
            build();
        });
        if (demoTones != null) {
            Ux.label(this, L.t("Dziś", "Today"));
            GridLayout grid = grid();
            for (int i = 0; i < demoTones.length; i++) tile(grid, i, null, demoTones[i]);
            return;
        }
        if (!need(L.t("Zezwól na dostęp do zdjęć", "Allow access to photos"), Manifest.permission.READ_EXTERNAL_STORAGE)) return;
        final int tab0 = tab;
        final LinearLayout holder = new LinearLayout(this);
        holder.setOrientation(LinearLayout.VERTICAL);
        root.addView(holder, new LinearLayout.LayoutParams(-1, -2));
        pool.execute(() -> {
            final List<Pic> all = query();
            runOnUiThread(() -> { if (!destroyed && tab == tab0) show(holder, all, tab0); });
        });
    }

    private List<Pic> query() {
        List<Pic> out = new ArrayList<>();
        for (int v = 0; v < 2; v++) {
            Uri base = v == 1 ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
            try (Cursor c = getContentResolver().query(base, new String[] {MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATE_ADDED,
                    MediaStore.MediaColumns.BUCKET_DISPLAY_NAME}, null, null, MediaStore.MediaColumns.DATE_ADDED + " DESC")) {
                while (c != null && c.moveToNext() && out.size() < 1500) {
                    Pic p = new Pic();
                    p.uri = ContentUris.withAppendedId(base, c.getLong(0));
                    p.when = c.getLong(1) * 1000;
                    p.bucket = c.getString(2) == null ? "" : c.getString(2);
                    p.video = v == 1;
                    out.add(p);
                }
            } catch (RuntimeException e) {
                fail("gallery query", e);
            }
        }
        out.sort((a, b) -> Long.compare(b.when, a.when));
        return out;
    }

    private void show(LinearLayout holder, List<Pic> all, int mode) {
        holder.removeAllViews();
        items.clear();
        videos.clear();
        for (Pic p : all) { items.add(p.uri); videos.add(p.video); }
        if (all.isEmpty()) {
            android.widget.TextView t = text(L.t("Nic tu jeszcze nie ma", "Nothing here yet"), 15, GRAY, body);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, px(60), 0, 0);
            holder.addView(t, new LinearLayout.LayoutParams(-1, -2));
            return;
        }
        if (mode == 1) {
            Map<String, Integer> count = new LinkedHashMap<>();
            for (Pic p : all) count.merge(p.bucket, 1, Integer::sum);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(glass(22));
            card.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
            card.setClipToOutline(true);
            for (Map.Entry<String, Integer> e : count.entrySet()) Ux.row(this, card, null, R.drawable.g_gallery, e.getKey().isEmpty() ? "—" : e.getKey(), e.getValue() + L.t(" elementów", " items"), null, false);
            holder.addView(card, Ux.lp(this, -1, -2, 12));
            return;
        }
        Map<String, List<Integer>> groups = new LinkedHashMap<>();
        Calendar now = Calendar.getInstance(), c = Calendar.getInstance();
        for (int i = 0; i < all.size(); i++) {
            c.setTimeInMillis(all.get(i).when);
            String key;
            if (mode == 2) key = capital(DateFormat.format("LLLL yyyy", c).toString());
            else if (sameDay(now, c)) key = L.t("Dziś", "Today");
            else { Calendar y = (Calendar) now.clone(); y.add(Calendar.DAY_OF_YEAR, -1); key = sameDay(y, c) ? L.t("Wczoraj", "Yesterday") : DateFormat.format("d MMMM yyyy", c).toString(); }
            List<Integer> l = groups.get(key);
            if (l == null) groups.put(key, l = new ArrayList<>());
            if (mode == 2 && l.size() >= 9) continue;
            l.add(i);
        }
        for (Map.Entry<String, List<Integer>> g : groups.entrySet()) {
            android.widget.TextView t = text(g.getKey().toUpperCase(L.locale()), 12, GRAY, semi);
            t.setLetterSpacing(0.04f);
            t.setPadding(px(6), px(12), 0, 0);
            holder.addView(t, new LinearLayout.LayoutParams(-1, -2));
            GridLayout grid = new GridLayout(this);
            grid.setColumnCount(3);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = px(8);
            holder.addView(grid, lp);
            for (int idx : g.getValue()) tile(grid, idx, all.get(idx).uri, null);
        }
    }

    private static boolean sameDay(Calendar a, Calendar b) { return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR); }

    private static String capital(String s) { return s.isEmpty() ? s : s.substring(0, 1).toUpperCase() + s.substring(1); }

    private GridLayout grid() {
        GridLayout g = new GridLayout(this);
        g.setColumnCount(3);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = px(8);
        root.addView(g, lp);
        return g;
    }

    private void tile(GridLayout grid, int index, Uri u, int[] tones) {
        int gap = px(6);
        int size = (getResources().getDisplayMetrics().widthPixels - px(32) - gap * 2) / 3;
        ImageView v = new ImageView(this);
        v.setScaleType(ImageView.ScaleType.CENTER_CROP);
        v.setBackground(round(0x24FFFFFF, 14));
        v.setClipToOutline(true);
        v.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View x, android.graphics.Outline o) { o.setRoundRect(0, 0, x.getWidth(), x.getHeight(), px(14)); }
        });
        if (tones != null) {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, tones);
            v.setImageDrawable(g);
        }
        GridLayout.LayoutParams p = new GridLayout.LayoutParams();
        p.width = size;
        p.height = size;
        p.setMargins(0, 0, index % 3 == 2 ? 0 : gap, gap);
        grid.addView(v, p);
        if (u != null) {
            Bitmap hit = cache.get(u);
            if (hit != null) v.setImageBitmap(hit);
            else pool.execute(() -> {
                try {
                    Bitmap bm = getContentResolver().loadThumbnail(u, new Size(size, size), null);
                    cache.put(u, bm);
                    runOnUiThread(() -> { if (!destroyed) v.setImageBitmap(bm); });
                } catch (java.io.IOException | RuntimeException ignored) { }
            });
            v.setOnClickListener(x -> startActivity(new Intent(this, ViewerActivity.class).putExtra("index", index)));
        }
    }

    private void searchDialog() {
        EditText e = new EditText(this);
        e.setHint(L.t("Nazwa pliku", "File name"));
        new AlertDialog.Builder(this).setTitle(L.t("Szukaj zdjęć", "Search photos")).setView(e)
                .setPositiveButton(L.t("Szukaj", "Search"), (d, w) -> {
                    items.clear();
                    videos.clear();
                    try (Cursor c = getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, new String[] {MediaStore.MediaColumns._ID},
                            MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?", new String[] {"%" + e.getText() + "%"}, MediaStore.MediaColumns.DATE_ADDED + " DESC")) {
                        while (c != null && c.moveToNext()) { items.add(ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(0))); videos.add(false); }
                    } catch (RuntimeException ex) { fail("gallery search", ex); }
                    if (!items.isEmpty()) startActivity(new Intent(this, ViewerActivity.class).putExtra("index", 0));
                }).setNegativeButton(L.t("Anuluj", "Cancel"), null).show();
    }

    @Override protected void onDestroy() { destroyed = true; pool.shutdownNow(); super.onDestroy(); }
}
