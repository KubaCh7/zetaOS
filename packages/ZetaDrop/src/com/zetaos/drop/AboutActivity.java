package com.zetaos.drop;

import android.app.ActivityManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.provider.Settings;
import android.text.format.Formatter;
import android.widget.LinearLayout;

/** O telefonie: the zetaOS card and the plain facts. No IMEI or serial on purpose. */
public class AboutActivity extends ZetaPage {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        header(L.t("Ustawienia", "Settings"), L.t("O telefonie", "About phone"));
        String v = prop("ro.zetaos.version", "1.0");
        hero(R.drawable.g_drop, "zetaOS " + v, "Android " + Build.VERSION.RELEASE + " · LineageOS 18.1");

        LinearLayout g = group();
        String name = Settings.Global.getString(getContentResolver(), Settings.Global.DEVICE_NAME);
        infoRow(g, R.drawable.g_phone, L.t("Nazwa", "Name"), name == null ? Build.MODEL : name);
        infoRow(g, R.drawable.g_info, L.t("Model", "Model"), Build.MODEL);
        infoRow(g, R.drawable.g_chip, L.t("Procesor", "Processor"),
                Build.HARDWARE.toLowerCase().contains("7885") || Build.DEVICE.contains("jackpot") ? "Exynos 7885" : Build.HARDWARE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        getSystemService(ActivityManager.class).getMemoryInfo(mi);
        infoRow(g, R.drawable.g_chip, L.t("Pamięć RAM", "RAM"), Math.round(mi.totalMem / 1e9) + " GB");
        StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
        long total = fs.getTotalBytes(), free = fs.getAvailableBytes();
        infoRow(g, R.drawable.g_storage, L.t("Pamięć", "Storage"),
                Formatter.formatShortFileSize(this, total - free) + " / " + Formatter.formatShortFileSize(this, total));

        section(L.t("Oprogramowanie", "Software"));
        g = group();
        infoRow(g, R.drawable.g_info, L.t("Wersja Androida", "Android version"), Build.VERSION.RELEASE);
        infoRow(g, R.drawable.g_shield, L.t("Poprawki zabezpieczeń", "Security patch"), Build.VERSION.SECURITY_PATCH);
        String k = System.getProperty("os.version", "");
        infoRow(g, R.drawable.g_gear, L.t("Jądro", "Kernel"), k.length() > 18 ? k.substring(0, 18) : k);

        g = group();
        linkRow(g, R.drawable.g_storage, L.t("Zarządzaj pamięcią", "Manage storage"), null, null, false,
                () -> open(Settings.ACTION_INTERNAL_STORAGE_SETTINGS));
        linkRow(g, R.drawable.g_info, L.t("Wszystkie informacje", "All details"),
                L.t("Numer kompilacji, opcje programisty", "Build number, developer options"), null, false,
                () -> open(Settings.ACTION_DEVICE_INFO_SETTINGS));
    }

    static String prop(String key, String def) {
        try {
            Object v = Class.forName("android.os.SystemProperties").getMethod("get", String.class, String.class)
                    .invoke(null, key, def);
            return v == null || v.toString().isEmpty() ? def : v.toString();
        } catch (Exception e) {
            return def;
        }
    }
}
