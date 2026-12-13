package com.zetaos.drop;

import android.bluetooth.BluetoothAdapter;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * zetaOS "Ustawienia" home, after Figma "System · 06 Ustawienia". Our own pages
 * (Kropla, Dźwięk) open here; the rest go to the matching Android settings page.
 */
public class SystemSettingsActivity extends ZetaPage {

    private TextView wifi, bt, battery;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        startService(new Intent(this, DropService.class));
        header(null, L.t("Ustawienia", "Settings"));

        // Search pill: Android's settings search.
        LinearLayout s = new LinearLayout(this);
        s.setGravity(Gravity.CENTER_VERTICAL);
        s.setBackground(glass(24));
        s.setPadding(px(16), 0, px(16), 0);
        s.addView(glyph(R.drawable.g_search, GOLD), new LinearLayout.LayoutParams(px(20), px(20)));
        TextView h = text(L.t("Szukaj w ustawieniach", "Search settings"), 16, GRAY, body);
        h.setPadding(px(12), 0, 0, 0);
        s.addView(h);
        s.setOnClickListener(v -> startActivity(new Intent(this, SettingsSearchActivity.class)));
        root.addView(s, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(48)));

        LinearLayout g = group();
        wifi = linkRow(g, R.drawable.g_wifi, "Wi-Fi", null, "", false, () -> startActivity(new Intent(this, WifiActivity.class)));
        bt = linkRow(g, R.drawable.g_bt, "Bluetooth", null, "", false, () -> startActivity(new Intent(this, BluetoothActivity.class)));

        g = group();
        linkRow(g, R.drawable.g_drop, L.t("Kropla", "Drop"), L.t("Styl systemu, głośność, animacje",
                "System style, volume, animations"), null, true,
                () -> startActivity(new Intent(this, SettingsActivity.class)));
        linkRow(g, R.drawable.g_bell, L.t("Powiadomienia", "Notifications"), null, null, false,
                () -> startActivity(new Intent(this, NotificationsActivity.class)));
        linkRow(g, R.drawable.g_speaker, L.t("Dźwięk", "Sound"), null, null, false,
                () -> startActivity(new Intent(this, SoundActivity.class)));
        linkRow(g, R.drawable.g_sun, L.t("Wyświetlacz", "Display"), null, null, false,
                () -> startActivity(new Intent(this, DisplayActivity.class)));
        battery = linkRow(g, R.drawable.g_battery, L.t("Bateria", "Battery"), null, "", false,
                () -> startActivity(new Intent(this, BatteryActivity.class)));

        g = group();
        linkRow(g, R.drawable.g_shield, L.t("Zabezpieczenia", "Security"), null, null, false,
                () -> startActivity(new Intent(this, SecurityActivity.class)));
        linkRow(g, R.drawable.g_apps, L.t("Aplikacje", "Apps"), null, null, false,
                () -> startActivity(new Intent(this, AppsActivity.class)));
        String lang = java.util.Locale.getDefault().getDisplayLanguage(java.util.Locale.getDefault());
        if (!lang.isEmpty()) lang = Character.toUpperCase(lang.charAt(0)) + lang.substring(1);
        linkRow(g, R.drawable.g_lang, L.t("Język", "Language"), null, lang, false,
                () -> startActivity(new Intent(this, LanguageActivity.class)));
        linkRow(g, R.drawable.g_info, L.t("O telefonie", "About phone"), null,
                "zetaOS " + AboutActivity.prop("ro.zetaos.version", "1.0"), false,
                () -> startActivity(new Intent(this, AboutActivity.class)));

        g = group();
        linkRow(g, R.drawable.g_gear, L.t("Wszystkie ustawienia Androida", "All Android settings"), null, null, false,
                () -> open(new Intent(Intent.ACTION_MAIN).setClassName("com.android.settings", "com.android.settings.Settings")));
        if (savedInstanceState == null) route(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        route(intent);
    }

    /**
     * Opens one of our own pages by name, so tests and other zetaOS apps can reach pages
     * that are not exported:
     *   adb shell am start -n com.zetaos.drop/.SystemSettingsActivity --es page display
     * Only this fixed list of pages; nothing else can be started through it.
     */
    private void route(Intent intent) {
        String page;
        try {
            page = intent == null ? null : intent.getStringExtra("page");
            if (page == null) return;
            intent.removeExtra("page");
        } catch (RuntimeException e) {
            return; // extras this app cannot read: nothing to open
        }
        Class<?> target;
        switch (page.toLowerCase(java.util.Locale.ROOT)) {
            case "display": target = DisplayActivity.class; break;
            case "battery": target = BatteryActivity.class; break;
            case "security": target = SecurityActivity.class; break;
            case "notifications": target = NotificationsActivity.class; break;
            case "apps": target = AppsActivity.class; break;
            case "about": target = AboutActivity.class; break;
            case "wifi": target = WifiActivity.class; break;
            case "bluetooth": target = BluetoothActivity.class; break;
            case "sound": target = SoundActivity.class; break;
            case "drop": target = SettingsActivity.class; break;
            case "search": target = SettingsSearchActivity.class; break;
            case "language": target = LanguageActivity.class; break;
            case "home": return;
            default: fail("route: no page called " + page, null); return;
        }
        startActivity(new Intent(this, target).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION));
        overridePendingTransition(0, 0);
    }

    @Override
    protected void onResume() {
        super.onResume();
        wifi.setText(wifiState());
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        bt.setText(a != null && a.isEnabled() ? L.t("Wł.", "On") : L.t("Wył.", "Off"));
        Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b != null) {
            int lvl = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), sc = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            battery.setText(lvl < 0 ? "" : Math.round(lvl * 100f / Math.max(1, sc)) + " %");
        }
    }

    private String wifiState() {
        WifiManager w = getSystemService(WifiManager.class);
        if (w == null || !w.isWifiEnabled()) return L.t("Wył.", "Off");
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        Network n = cm == null ? null : cm.getActiveNetwork();
        NetworkCapabilities nc = n == null ? null : cm.getNetworkCapabilities(n);
        if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return L.t("Połączono", "Connected");
        return L.t("Wł.", "On");
    }
}
