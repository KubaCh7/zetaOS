package com.zetaos.home;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/**
 * Lets zetaOS Settings and the test scripts read and change home screen options.
 * The receiver is protected by WRITE_SECURE_SETTINGS in the manifest: adb shell and the
 * platform-signed zetaOS Settings hold it, ordinary apps do not.
 *
 *   adb shell am broadcast -n com.zetaos.home/.HomeControl \
 *       -a com.zetaos.home.action.OPTIONS --es icons glass
 */
public class HomeControl extends BroadcastReceiver {
    static final String ACTION = "com.zetaos.home.action.OPTIONS";

    /** One of drop, apple, glass, dark; null for anything else. */
    static String icons(String v) {
        if (v == null) return null;
        switch (v) {
            case "drop": case "apple": case "glass": case "dark": return v;
            default: return null;
        }
    }

    @Override
    public void onReceive(Context c, Intent i) {
        if (i == null || !ACTION.equals(i.getAction())) return;
        SharedPreferences p = c.getSharedPreferences("home", Context.MODE_PRIVATE);
        boolean ok = true, changed = false;
        try {
            if (i.hasExtra("icons")) {
                String v = icons(i.getStringExtra("icons"));
                if (v == null) ok = false;
                else if (!v.equals(p.getString("icons", "drop"))) {
                    p.edit().putString("icons", v).commit();
                    changed = true;
                }
            }
        } catch (RuntimeException e) {
            ok = false;
        }
        if (changed) {
            HomeActivity a = HomeActivity.current();
            if (a != null) a.optionsChanged();
        }
        if (isOrderedBroadcast()) {
            setResultCode(ok ? Activity.RESULT_OK : Activity.RESULT_CANCELED);
            setResultData("icons=" + p.getString("icons", "drop"));
        }
    }
}
