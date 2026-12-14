package com.zetaos.apps;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;

/** Pliki: how much space is left, the kinds of files and what each takes; "all files" opens the folders. */
public class FilesActivity extends AppPage {
    /** Tests put numbers here instead of reading the phone: free, total, then category rows. */
    static long[] demoStorage;
    static String[][] demoCats;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private LinearLayout cats;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ux.title(this, L.t("Pliki", "Files"), Ux.pill(this, R.drawable.g_search, false, () -> open(new Intent(this, FolderActivity.class))));
        long total = 0, free = 0;
        try { StatFs fs = new StatFs(Environment.getExternalStorageDirectory().getPath()); total = fs.getTotalBytes(); free = fs.getAvailableBytes(); } catch (RuntimeException ignored) { }
        if (demoStorage != null) { free = demoStorage[0]; total = demoStorage[1]; }
        // hero
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setBackground(glass(26));
        h.setPadding(px(20), px(20), px(20), px(20));
        h.addView(Ux.bigGoldTile(this, R.drawable.g_folder), new LinearLayout.LayoutParams(px(58), px(58)));
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(text(FolderActivity.size(free) + L.t(" wolne", " free"), 28, android.graphics.Color.WHITE, bold));
        TextView c = text(L.t("z ", "of ") + FolderActivity.size(total) + L.t(" w pamięci telefonu", " in phone storage"), 14, GRAY, body);
        c.setPadding(0, px(4), 0, 0);
        tx.addView(c);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.leftMargin = px(16);
        h.addView(tx, tl);
        Ux.add(this, h);
        // usage bar
        FrameLayout bar = new FrameLayout(this);
        bar.setBackground(round(0x24FFFFFF, 3));
        View fill = new View(this);
        fill.setBackground(goldGrad(3));
        float used = total == 0 ? 0 : 1f - free / (float) total;
        int w = Math.round((getResources().getDisplayMetrics().widthPixels - px(32)) * used);
        bar.addView(fill, new FrameLayout.LayoutParams(Math.max(px(6), w), -1));
        root.addView(bar, Ux.lp(this, -1, px(6), 12));
        Ux.label(this, L.t("Kategorie", "Categories"));
        cats = Ux.card(this);
        if (demoCats != null) { for (String[] r : demoCats) catRow(r[0], r[1], r[2], r[3]); }
        else {
            catRow("gallery", L.t("Obrazy", "Images"), "…", "");
            catRow("video", L.t("Wideo", "Video"), "…", "");
            catRow("music", L.t("Muzyka", "Music"), "…", "");
            catRow("doc", L.t("Dokumenty", "Documents"), "…", "");
            catRow("down", L.t("Pobrane", "Downloads"), "…", "");
            new Thread(this::measure).start();
        }
        LinearLayout all = Ux.card(this);
        Ux.row(this, all, null, R.drawable.g_folder, L.t("Wszystkie pliki", "All files"), null, null, false)
                .setOnClickListener(v -> startActivity(new Intent(this, FolderActivity.class)));
    }

    private static int iconOf(String k) {
        switch (k) {
            case "gallery": return R.drawable.g_gallery;
            case "video": return R.drawable.g_video;
            case "music": return R.drawable.g_music;
            case "doc": return R.drawable.g_doc;
            default: return R.drawable.g_down;
        }
    }

    private void catRow(String icon, String title, String sub, String size) {
        Ux.row(this, cats, null, iconOf(icon), title, sub, size.isEmpty() ? " " : size, false);
    }

    private long[] stat(Uri u, String sel) {
        long n = 0, sum = 0;
        try (Cursor c = getContentResolver().query(u, new String[] {MediaStore.MediaColumns.SIZE}, sel, null, null)) {
            while (c != null && c.moveToNext()) { n++; sum += c.getLong(0); }
        } catch (RuntimeException ignored) { }
        return new long[] {n, sum};
    }

    private void measure() {
        long[][] r = {stat(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, null), stat(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, null),
            stat(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, null),
            stat(MediaStore.Files.getContentUri("external"), MediaStore.Files.FileColumns.MIME_TYPE + " LIKE 'application/%' OR " + MediaStore.Files.FileColumns.MIME_TYPE + " LIKE 'text/%'"),
            new long[] {0, 0}};
        File[] dl = new File(Environment.getExternalStorageDirectory(), "Download").listFiles();
        if (dl != null) for (File f : dl) { r[4][0]++; r[4][1] += f.length(); }
        final long[][] res = r;
        ui.post(() -> {
            if (isDestroyed()) return;
            for (int i = 0; i < 5; i++) {
                View row = cats.getChildAt(i * 2);
                LinearLayout rr = (LinearLayout) row;
                LinearLayout tx = (LinearLayout) rr.getChildAt(1);
                if (tx.getChildCount() > 1) ((TextView) tx.getChildAt(1)).setText(res[i][0] + L.t(" plików", " files"));
                ((TextView) rr.getChildAt(2)).setText(FolderActivity.size(res[i][1]));
            }
        });
    }
}
