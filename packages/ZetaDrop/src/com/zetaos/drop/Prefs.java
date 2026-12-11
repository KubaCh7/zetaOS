package com.zetaos.drop;

import android.content.Context;
import android.content.SharedPreferences;

/** Drop settings, shared between the settings screen and the service. */
final class Prefs {
    static final String FILE = "drop";

    static final String ENABLED = "enabled";
    static final String MODE = "mode";        // gold | system | white
    static final String SIZE = "size";        // small | medium | large | auto
    static final String ACT_CHARGE = "act_charge";
    static final String ACT_LOW = "act_low";
    static final String ACT_MUSIC = "act_music";
    static final String ACT_NOTIFICATION = "act_notification";
    static final String ACT_CALL = "act_call";
    static final String ACT_TIMER = "act_timer";
    static final String ACT_UNLOCK = "act_unlock";

    static final int GOLD = 0xFFD6AF5C;

    private Prefs() {}

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static boolean enabled(SharedPreferences p) { return p.getBoolean(ENABLED, true); }
    static String mode(SharedPreferences p) { return p.getString(MODE, "gold"); }
    static String size(SharedPreferences p) { return p.getString(SIZE, "auto"); }
    static boolean act(SharedPreferences p, String key) { return p.getBoolean(key, true); }

    static float scale(SharedPreferences p) {
        switch (size(p)) {
            case "small": return 0.82f;
            case "large": return 1.2f;
            default: return 1f;
        }
    }

    /** Accent for an activity in the current color mode (gold mode also gets the gradient fill). */
    static int color(SharedPreferences p, DropView.Kind kind) {
        String m = mode(p);
        if ("white".equals(m)) return kind == DropView.Kind.LOW ? 0xFFFF453A : 0xFFFFFFFF;
        if ("gold".equals(m)) return kind == DropView.Kind.LOW ? 0xFFFF453A : GOLD;
        switch (kind) {
            case CHARGE: case CALL: return 0xFF30D158;
            case LOW: return 0xFFFF453A;
            case TIMER: case TWO: return 0xFFFF9F0A;
            default: return 0xFFFFFFFF;
        }
    }
}
