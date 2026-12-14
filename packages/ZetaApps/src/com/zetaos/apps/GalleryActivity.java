package com.zetaos.apps;

import android.Manifest;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.LruCache;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Galeria: the photos and videos of the phone in a grid of rounded glass tiles. */
public class GalleryActivity extends ZetaPage {
    /** What the viewer pages through. */
    static final List<Uri> items = new ArrayList<>();
    static final List<Boolean> videos = new ArrayList<>();
    private static final LruCache<Uri, Bitmap> cache = new LruCache<>(120);
    private final ExecutorService pool = Executors.newFixedThreadPool(3);
    private boolean destroyed;
    private int tab; // 0 photos, 1 videos

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (items.isEmpty() && granted()) build();
    }

    private boolean granted() { return checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED; }

    private void build() {
        root.removeAllViews();
        header(null, L.t("Galeria", "Gallery"));
        LinearLayout g = group();
        segRow(g, L.t("Pokaż", "Show"), new String[] {L.t("Zdjęcia", "Photos"), L.t("Wideo", "Videos")}, tab, i -> {
            tab = i;
            root.postDelayed(this::build, 260);
        });
        if (!granted()) {
            section(L.t("Dostęp", "Access"));
            LinearLayout a = group();
            linkRow(a, R.drawable.g_lock, L.t("Zezwól na dostęp do zdjęć", "Allow access to photos"), null, null, true,
                    () -> requestPermissions(new String[] {Manifest.permission.READ_EXTERNAL_STORAGE}, 1));
            return;
        }
        final GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        LinearLayout.LayoutParams lp = fill();
        lp.topMargin = px(16);
        root.addView(grid, lp);
        final int tab0 = tab;
        pool.execute(() -> {
            final List<Uri> found = query(tab0 == 1);
            runOnUiThread(() -> { if (!destroyed && tab == tab0) fill(grid, found, tab0 == 1); });
        });
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (granted()) build();
    }

    private List<Uri> query(boolean video) {
        List<Uri> out = new ArrayList<>();
        Uri base = video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI : MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        try (Cursor c = getContentResolver().query(base, new String[] {MediaStore.MediaColumns._ID}, null, null,
                MediaStore.MediaColumns.DATE_ADDED + " DESC")) {
            while (c != null && c.moveToNext() && out.size() < 600) out.add(ContentUris.withAppendedId(base, c.getLong(0)));
        } catch (RuntimeException e) {
            fail("gallery query", e);
        }
        return out;
    }

    private void fill(GridLayout grid, List<Uri> list, boolean video) {
        grid.removeAllViews();
        if (list.isEmpty()) {
            TextView t = text(L.t("Nic tu jeszcze nie ma", "Nothing here yet"), 15, GRAY, body);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, px(60), 0, 0);
            grid.setColumnCount(1);
            grid.addView(t);
            return;
        }
        items.clear();
        videos.clear();
        items.addAll(list);
        for (int i = 0; i < list.size(); i++) videos.add(video);
        int gap = px(6);
        int size = (getResources().getDisplayMetrics().widthPixels - px(32) - gap * 2) / 3;
        for (int i = 0; i < list.size(); i++) {
            final int index = i;
            final Uri u = list.get(i);
            ImageView v = new ImageView(this);
            v.setScaleType(ImageView.ScaleType.CENTER_CROP);
            v.setBackground(round(0x17FFFFFF, 14));
            v.setClipToOutline(true);
            v.setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View x, android.graphics.Outline o) { o.setRoundRect(0, 0, x.getWidth(), x.getHeight(), px(14)); }
            });
            GridLayout.LayoutParams p = new GridLayout.LayoutParams();
            p.width = size;
            p.height = size;
            p.setMargins(0, 0, i % 3 == 2 ? 0 : gap, gap);
            grid.addView(v, p);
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

    @Override protected void onDestroy() { destroyed = true; pool.shutdownNow(); super.onDestroy(); }
}
