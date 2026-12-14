package com.zetaos.drop;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

/** Drop settings, shared between the settings screen and the service. */
final class Prefs {
    static final String FILE = "drop";

    static final String ENABLED = "enabled";
    static final String MODE = "mode";        // gold | black | color (the three Figma rows)
    static final String SIZE = "size";        // small | medium | large | auto
    static final String ACT_CHARGE = "act_charge";
    static final String ACT_LOW = "act_low";
    static final String ACT_MUSIC = "act_music";
    static final String ACT_NOTIFICATION = "act_notification";
    static final String ACT_CALL = "act_call";
    static final String ACT_TIMER = "act_timer";
    static final String ACT_UNLOCK = "act_unlock";
    static final String ACT_VOLUME = "act_volume";
    static final String ACCENT = "accent";    // color for the "custom" style
    static final String DURATION = "duration"; // short | normal | long
    static final String FEEL = "feel";        // spring | smooth | fast
    static final String REST = "rest";        // show the small drop when idle
    static final String HAPTIC = "haptic";    // tick on volume steps
    static final String QS = "qs";            // pull the drop down for quick settings
    static final String REPLACE = "replace_shade"; // our panel instead of Android's (pull from the whole top edge)

    static final int[] SWATCHES = {0xFFF2D18F, 0xFFFF6B8B, 0xFFFF9F0A, 0xFF30D158,
            0xFF64D2FF, 0xFF0A84FF, 0xFFBF5AF2, 0xFFE5E5EA};

    static final int GOLD = 0xFFD6AF5C;

    private Prefs() {}

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static boolean enabled(SharedPreferences p) { return p.getBoolean(ENABLED, true); }
    static String mode(SharedPreferences p) {
        String m = p.getString(MODE, "gold");
        if ("system".equals(m)) return "color";  // names used before the Figma rows
        if ("white".equals(m)) return "black";
        return m;
    }
    static String size(SharedPreferences p) { return p.getString(SIZE, "auto"); }
    static int accent(SharedPreferences p) { return p.getInt(ACCENT, SWATCHES[1]); }

    static DropView.Palette palette(SharedPreferences p) {
        String m = mode(p);
        return "custom".equals(m) ? DropView.Palette.custom(accent(p)) : DropView.Palette.of(m);
    }

    static float duration(SharedPreferences p) {
        switch (p.getString(DURATION, "normal")) {
            case "short": return 0.65f;
            case "long": return 1.6f;
            default: return 1f;
        }
    }

    static int feel(SharedPreferences p) {
        switch (p.getString(FEEL, "spring")) {
            case "smooth": return 1;
            case "fast": return 2;
            default: return 0;
        }
    }
    static boolean act(SharedPreferences p, String key) { return p.getBoolean(key, true); }

    static float scale(SharedPreferences p) {
        switch (size(p)) {
            case "small": return 0.82f;
            case "large": return 1.2f;
            default: return 1f;
        }
    }


    static final String ACCENT_CATEGORY = "android.theme.customization.accent_color";
    static final String GOLD_ACCENT = "com.android.theme.color.zetagold";
    private static final String THEME_KEY = "theme_customization_overlay_packages";

    /**
     * Applies the style to the whole system: gold accent for the gold and black rows,
     * the normal system accent for the colored row. SystemUI watches this setting and
     * switches the accent overlay, so it also survives reboots.
     */
    static void applySystemStyle(Context c, String mode) {
        try {
            String raw = Settings.Secure.getString(c.getContentResolver(), THEME_KEY);
            JSONObject json = raw == null || raw.isEmpty() ? new JSONObject() : new JSONObject(raw);
            boolean gold = "gold".equals(mode) || "black".equals(mode);
            String now = json.optString(ACCENT_CATEGORY, "");
            if (gold && GOLD_ACCENT.equals(now)) return;
            if (!gold && !GOLD_ACCENT.equals(now)) return;
            if (gold) json.put(ACCENT_CATEGORY, GOLD_ACCENT);
            else json.remove(ACCENT_CATEGORY);
            Settings.Secure.putString(c.getContentResolver(), THEME_KEY, json.toString());
        } catch (JSONException | RuntimeException e) {
            Log.w("ZetaDrop", "Could not set the system accent", e);
        }
    }
}
