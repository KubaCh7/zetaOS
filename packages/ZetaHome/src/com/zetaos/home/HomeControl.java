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
 *   ... --ez dock true          (the result data reads like icons=glass;dock=1)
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

    /** true/false from a boolean or from the texts 1, 0, true, false; null for anything else. */
    static Boolean bool(Object v) {
        if (v instanceof Boolean) return (Boolean) v;
        if (v instanceof String) {
            switch ((String) v) {
                case "1": case "true": return true;
                case "0": case "false": return false;
                default: return null;
            }
        }
        return null;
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
            if (ok && i.hasExtra("dock")) {
                Boolean on = bool(i.getExtras().get("dock"));
                if (on == null) ok = false;
                else if (on != p.getBoolean("dock_on", false)) {
                    HomeActivity a = HomeActivity.current();
                    // The running home screen moves the icons itself; otherwise the next start does.
                    if (a != null) a.setDock(on);
                    else p.edit().putBoolean("dock_on", on).commit();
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
            HomeActivity a = HomeActivity.current();
            boolean dock = a != null && a.layout != null ? a.layout.dockOn : p.getBoolean("dock_on", false);
            setResultCode(ok ? Activity.RESULT_OK : Activity.RESULT_CANCELED);
            setResultData("icons=" + p.getString("icons", "drop") + ";dock=" + (dock ? 1 : 0));
        }
    }
}
