package com.zetaos.apps;

import android.content.Context;
import android.content.SharedPreferences;

/** Settings shared by the zetaOS apps: only what the shared widgets (Ui.Accent) need. */
final class Prefs {
    static final String FILE = "apps";

    private Prefs() {}

    static SharedPreferences get(Context c) { return c.getSharedPreferences(FILE, Context.MODE_PRIVATE); }

    /** gold, black, color or custom; the zetaOS apps follow gold unless the drop says otherwise. */
    static String mode(SharedPreferences p) { return p.getString("mode", "gold"); }

    static int accent(SharedPreferences p) { return p.getInt("accent", 0xFFFF6B8B); }
}
