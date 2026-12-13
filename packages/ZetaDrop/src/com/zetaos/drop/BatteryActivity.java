package com.zetaos.drop;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Bateria: big level card, saver switch, health numbers. */
public class BatteryActivity extends ZetaPage {

    private TextView[] hero;
    private TextView health, temp, volt, tech;
    private Toggle saver;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        header(L.t("Ustawienia", "Settings"), L.t("Bateria", "Battery"));
        hero = hero(R.drawable.g_battery, "", "");

        LinearLayout g = group();
        PowerManager pm = getSystemService(PowerManager.class);
        saver = toggleRow(g, R.drawable.g_leaf, L.t("Oszczędzanie baterii", "Battery saver"),
                L.t("Mniej tła, ciemniej, dłużej", "Less background, longer life"), pm.isPowerSaveMode(), on -> {
                    try {
                        Object done = pm.getClass().getMethod("setPowerSaveModeEnabled", boolean.class).invoke(pm, on);
                        if (Boolean.FALSE.equals(done)) {
                            // Android refuses while the phone is charging: say so, do not pretend.
                            saver.set(pm.isPowerSaveMode());
                            android.widget.Toast.makeText(this, L.t("Niedostępne podczas ładowania",
                                    "Not available while charging"), android.widget.Toast.LENGTH_SHORT).show();
                        }
                    } catch (Exception e) {
                        open(Settings.ACTION_BATTERY_SAVER_SETTINGS);
                    }
                });

        section(L.t("Stan", "Status"));
        g = group();
        health = infoRow(g, R.drawable.g_shield, L.t("Kondycja", "Health"), "");
        temp = infoRow(g, R.drawable.g_sun, L.t("Temperatura", "Temperature"), "");
        volt = infoRow(g, R.drawable.g_flash, L.t("Napięcie", "Voltage"), "");
        tech = infoRow(g, R.drawable.g_chip, L.t("Technologia", "Technology"), "");

        g = group();
        linkRow(g, R.drawable.g_apps, L.t("Zużycie przez aplikacje", "Usage by apps"), null, null, false,
                () -> open(Intent.ACTION_POWER_USAGE_SUMMARY));
        linkRow(g, R.drawable.g_gear, L.t("Ustawienia oszczędzania", "Battery saver settings"), null, null, false,
                () -> open(Settings.ACTION_BATTERY_SAVER_SETTINGS));
    }

    private final BroadcastReceiver battery = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent b) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(b.getAction())) show(b);
            else saver.set(getSystemService(PowerManager.class).isPowerSaveMode());
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED);
        Intent b = registerReceiver(battery, f);
        if (b != null && Intent.ACTION_BATTERY_CHANGED.equals(b.getAction())) show(b);
        saver.set(getSystemService(PowerManager.class).isPowerSaveMode());
    }

    @Override
    protected void onPause() {
        unregisterReceiver(battery);
        super.onPause();
    }

    private void show(Intent b) {
        int lvl = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), sc = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int pct = Math.round(lvl * 100f / Math.max(1, sc));
        int st = b.getIntExtra(BatteryManager.EXTRA_STATUS, 0);
        boolean charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
        hero[0].setText(pct + " %");
        hero[1].setText(st == BatteryManager.BATTERY_STATUS_FULL ? L.t("Naładowana", "Full")
                : charging ? L.t("Ładowanie", "Charging") : L.t("Na baterii", "On battery"));
        int h = b.getIntExtra(BatteryManager.EXTRA_HEALTH, 0);
        health.setText(h == BatteryManager.BATTERY_HEALTH_GOOD ? L.t("Dobra", "Good")
                : h == BatteryManager.BATTERY_HEALTH_OVERHEAT ? L.t("Przegrzana", "Overheated")
                : h == BatteryManager.BATTERY_HEALTH_DEAD ? L.t("Zużyta", "Dead") : L.t("Nieznana", "Unknown"));
        temp.setText(String.format(L.locale(), "%.1f °C", b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f));
        volt.setText(String.format(L.locale(), "%.2f V", b.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) / 1000f));
        String t = b.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY);
        tech.setText(t == null ? "" : t);
    }
}
