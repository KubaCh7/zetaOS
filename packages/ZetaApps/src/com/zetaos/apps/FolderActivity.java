package com.zetaos.apps;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.webkit.MimeTypeMap;
import android.widget.LinearLayout;
import java.io.File;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;

/** Pliki: the storage of the phone, folder by folder. */
public class FolderActivity extends AppPage {
    private static File dir = Environment.getExternalStorageDirectory();
    private final File top = Environment.getExternalStorageDirectory();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        build();
    }

    @Override protected void onResume() { super.onResume(); if (allFiles() && root.getChildCount() < 4) build(); }

    /** Access to every file; false (not a crash) where the system cannot say. */
    static boolean allFiles() {
        try { return Environment.isExternalStorageManager(); } catch (RuntimeException e) { return false; }
    }

    private static String dec(double v) {
        return v >= 10 ? String.valueOf(Math.round(v)) : String.format(Locale.GERMANY, "%.1f", v);
    }

    static String size(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return (b / 1024) + " kB";
        if (b < 1024L * 1024 * 1024) return dec(b / 1048576.0) + " MB";
        return dec(b / 1073741824.0) + " GB";
    }

    private void build() {
        root.removeAllViews();
        header(dir.equals(top) ? null : L.t("Wyżej", "Up"), dir.equals(top) ? L.t("Pliki", "Files") : dir.getName());
        long total = 0, free = 0;
        try { StatFs fs = new StatFs(top.getPath()); total = fs.getTotalBytes(); free = fs.getAvailableBytes(); } catch (RuntimeException ignored) { }
        if (!allFiles()) {
            section(L.t("Dostęp", "Access"));
            LinearLayout a = group();
            linkRow(a, R.drawable.g_lock, L.t("Zezwól na dostęp do wszystkich plików", "Allow access to all files"), null, null, true,
                    () -> open(new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.fromParts("package", getPackageName(), null))));
            return;
        }
        File[] list = dir.listFiles();
        section(dir.getPath().replace(top.getPath(), L.t("Pamięć telefonu", "Phone storage")));
        LinearLayout g = group();
        if (list == null || list.length == 0) { infoRow(g, R.drawable.g_storage, L.t("Pusty folder", "Empty folder"), ""); return; }
        Arrays.sort(list, Comparator.<File, Boolean>comparing(f -> !f.isDirectory()).thenComparing(f -> f.getName().toLowerCase(Locale.ROOT)));
        int n = 0;
        for (File f : list) {
            if (n++ > 400) break;
            if (f.getName().startsWith(".")) continue;
            final File x = f;
            if (f.isDirectory()) {
                String[] in = f.list();
                linkRow(g, R.drawable.g_storage, f.getName(), (in == null ? 0 : in.length) + L.t(" elementów", " items"), null, false, () -> { dir = x; build(); });
            } else {
                linkRow(g, R.drawable.g_card, f.getName(), size(f.length()), null, false, () -> openFile(x));
            }
        }
    }

    private void openFile(File f) {
        String ext = MimeTypeMap.getFileExtensionFromUrl(f.getName());
        String mime = ext == null ? null : MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.toLowerCase(Locale.ROOT));
        try {
            // A file:// address is refused by default; this app is part of the system, so it may share one.
            android.os.StrictMode.class.getMethod("disableDeathOnFileUriExposure").invoke(null);
        } catch (ReflectiveOperationException | RuntimeException ignored) { }
        open(new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.fromFile(f), mime == null ? "*/*" : mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
    }

    @Override
    public void onBackPressed() {
        if (!dir.equals(top) && dir.getParentFile() != null) { dir = dir.getParentFile(); build(); } else super.onBackPressed();
    }
}
