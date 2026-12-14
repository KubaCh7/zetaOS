package com.zetaos.apps;

import android.content.pm.PackageManager;
import android.widget.LinearLayout;

/** A zetaOS app page that needs permissions: it asks for them with one row and rebuilds itself when they come. */
abstract class AppPage extends ZetaPage {
    boolean granted(String... perms) {
        for (String p : perms) if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
        return true;
    }

    /** True when everything is granted; otherwise shows a row that asks, and returns false. */
    boolean need(String why, String... perms) {
        if (granted(perms)) return true;
        section(L.t("Dostęp", "Access"));
        LinearLayout g = group();
        linkRow(g, R.drawable.g_lock, why, null, null, true, () -> requestPermissions(perms, 7));
        return false;
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) { recreate(); }

    /** First letters of a name, for an avatar. */
    static String initials(String name) {
        if (name == null || name.trim().isEmpty()) return "?";
        return name.trim().substring(0, 1).toUpperCase();
    }
}
