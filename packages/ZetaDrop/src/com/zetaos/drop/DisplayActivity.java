package com.zetaos.drop;

import android.app.UiModeManager;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.LinearLayout;

/** Wyświetlacz in the zetaOS style: brightness, dark mode, timeout, text size, rotation. */
public class DisplayActivity extends ZetaPage {

    private static final int[] TIMEOUTS = {15000, 30000, 60000, 120000, 300000, 600000};
    private static final float[] SCALES = {0.85f, 1f, 1.15f, 1.3f};

    private Toggle auto;
    private Slider bright;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        header(L.t("Ustawienia", "Settings"), L.t("Wyświetlacz", "Display"));

        LinearLayout g = group();
        bright = sliderRow(g, R.drawable.g_sun, L.t("Jasność", "Brightness"), brightness(), (v, done) -> {
            // One settings write per real change, not two per touch event.
            if (auto != null && auto.on) {
                sysPut(Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                auto.set(false);
            }
            int level = Math.max(1, Math.round(v * v * 255));
            if (level != lastLevel) {
                lastLevel = level;
                sysPut(Settings.System.SCREEN_BRIGHTNESS, level);
            }
        });
        auto = toggleRow(g, R.drawable.g_display, L.t("Jasność automatyczna", "Adaptive brightness"), null,
                sysOn(Settings.System.SCREEN_BRIGHTNESS_MODE, 0),
                on -> sysPut(Settings.System.SCREEN_BRIGHTNESS_MODE, on ? 1 : 0));

        g = group();
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        toggleRow(g, R.drawable.g_moon, L.t("Tryb ciemny", "Dark theme"), null, dark, on -> {
            try {
                getSystemService(UiModeManager.class).setNightMode(on ? UiModeManager.MODE_NIGHT_YES : UiModeManager.MODE_NIGHT_NO);
            } catch (RuntimeException e) {
                open("android.settings.DARK_THEME_SETTINGS");
            }
        });
        // Only where the phone can do it: on other builds this row led nowhere.
        if (getPackageManager().resolveActivity(new Intent("android.settings.NIGHT_DISPLAY_SETTINGS"), 0) != null) {
            linkRow(g, R.drawable.g_eye, L.t("Podświetlenie nocne", "Night light"), L.t("Cieplejsze kolory wieczorem",
                    "Warmer colors in the evening"), null, false, () -> open("android.settings.NIGHT_DISPLAY_SETTINGS"));
        }
        toggleRow(g, R.drawable.g_rotate, L.t("Autoobracanie", "Auto-rotate"), null,
                sysOn(Settings.System.ACCELEROMETER_ROTATION, 0),
                on -> sysPut(Settings.System.ACCELEROMETER_ROTATION, on ? 1 : 0));

        g = group();
        int t = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, 30000);
        int ti = -1; // nothing highlighted when the current value is not one of ours
        for (int i = 0; i < TIMEOUTS.length; i++) if (TIMEOUTS[i] == t) ti = i;
        segRow(g, L.t("Wygaszanie ekranu", "Screen timeout"),
                new String[] {"15 s", "30 s", "1 min", "2 min", "5 min", "10 min"}, ti,
                i -> sysPut(Settings.System.SCREEN_OFF_TIMEOUT, TIMEOUTS[i]));
        float fs = Settings.System.getFloat(getContentResolver(), Settings.System.FONT_SCALE, 1f);
        int fi = -1;
        for (int i = 0; i < SCALES.length; i++) if (Math.abs(SCALES[i] - fs) < 0.02f) fi = i;
        Segmented size = segRow(g, L.t("Rozmiar tekstu", "Text size"),
                new String[] {L.t("Mały", "Small"), L.t("Domyślny", "Default"), L.t("Duży", "Large"), L.t("Max", "Max")}, fi,
                i -> {
                    try { Settings.System.putFloat(getContentResolver(), Settings.System.FONT_SCALE, SCALES[i]); }
                    catch (RuntimeException e) { open(Settings.ACTION_DISPLAY_SETTINGS); }
                });
        size.deferMs = 220; // every screen is rebuilt: let the pill arrive first

        g = group();
        linkRow(g, R.drawable.g_palette, L.t("Tapeta", "Wallpaper"), null, null, false,
                () -> open(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), L.t("Tapeta", "Wallpaper"))));
        linkRow(g, R.drawable.g_drop, L.t("Styl systemu", "System style"), L.t("Kropla, kolor akcentu", "Drop, accent color"),
                null, true, () -> startActivity(new Intent(this, SettingsActivity.class)));
        linkRow(g, R.drawable.g_gear, L.t("Więcej ustawień wyświetlacza", "More display settings"), null, null, false,
                () -> open(Settings.ACTION_DISPLAY_SETTINGS));
    }

    private int lastLevel = -1;

    private float brightness() {
        int b = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
        return (float) Math.sqrt(b / 255f);
    }
}
