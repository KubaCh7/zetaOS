package com.zetaos.drop;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** Wi-Fi: switch, current network, networks around. Joining one goes to Android's dialog. */
public class WifiActivity extends ZetaPage {

    private WifiManager wm;
    private Toggle sw;
    private LinearLayout current, list;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        wm = getSystemService(WifiManager.class);
        header(L.t("Ustawienia", "Settings"), "Wi-Fi");
        LinearLayout g = group();
        sw = toggleRow(g, R.drawable.g_wifi, "Wi-Fi", null, wm.isWifiEnabled(), on -> {
            if (!wm.setWifiEnabled(on)) open(Settings.ACTION_WIFI_SETTINGS);
            list.postDelayed(this::refresh, 800);
        });
        section(L.t("Połączono", "Connected"));
        current = group();
        section(L.t("Sieci w pobliżu", "Networks nearby"));
        list = group();
        LinearLayout m = group();
        linkRow(m, R.drawable.g_plus, L.t("Dodaj sieć / więcej", "Add network / more"), null, null, false,
                () -> open(Settings.ACTION_WIFI_SETTINGS));
    }

    private final BroadcastReceiver rx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { refresh(); }
    };

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);
        f.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        f.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        registerReceiver(rx, f);
        try { wm.startScan(); } catch (RuntimeException ignored) { }
        refresh();
    }

    @Override
    protected void onPause() {
        unregisterReceiver(rx);
        super.onPause();
    }

    private static String clean(String ssid) {
        if (ssid == null) return "";
        if (ssid.startsWith("\"") && ssid.endsWith("\"") && ssid.length() > 1) ssid = ssid.substring(1, ssid.length() - 1);
        return "<unknown ssid>".equals(ssid) ? "" : ssid;
    }

    private void refresh() {
        listing = true; // network names stay out of the test dump
        boolean on = wm.isWifiEnabled();
        int state = wm.getWifiState();
        // On, or on its way: so the switch does not flick back while the radio starts.
        sw.set(state == WifiManager.WIFI_STATE_ENABLED || state == WifiManager.WIFI_STATE_ENABLING);
        current.removeAllViews();
        list.removeAllViews();
        String now = "";
        WifiInfo wi = on ? wm.getConnectionInfo() : null;
        if (wi != null && wi.getNetworkId() != -1) now = clean(wi.getSSID());
        if (now.isEmpty()) {
            infoRow(current, R.drawable.g_wifi, on ? L.t("Nie połączono", "Not connected") : L.t("Wi-Fi wyłączone", "Wi-Fi is off"), null);
        } else {
            String speed = wi.getLinkSpeed() > 0 ? wi.getLinkSpeed() + " Mb/s" : "";
            linkRow(current, R.drawable.g_wifi, now, speed, null, true, () -> open(Settings.ACTION_WIFI_SETTINGS));
        }
        if (!on) { list.setVisibility(View.GONE); return; }
        list.setVisibility(View.VISIBLE);
        List<ScanResult> rs = new ArrayList<>();
        try { rs.addAll(wm.getScanResults()); } catch (RuntimeException ignored) { }
        rs.sort((a, b) -> b.level - a.level);
        HashSet<String> seen = new HashSet<>();
        int n = 0;
        for (ScanResult r : rs) {
            String s = r.SSID;
            if (s == null || s.isEmpty() || s.equals(now) || !seen.add(s)) continue;
            boolean locked = r.capabilities != null && (r.capabilities.contains("WPA") || r.capabilities.contains("WEP")
                    || r.capabilities.contains("SAE"));
            int bars = WifiManager.calculateSignalLevel(r.level, 4);
            String sub = (locked ? L.t("Zabezpieczona", "Secured") : L.t("Otwarta", "Open")) + " · "
                    + new String[] {"▂", "▂▄", "▂▄▆", "▂▄▆█"}[Math.max(0, Math.min(3, bars))];
            linkRow(list, locked ? R.drawable.g_lock : R.drawable.g_wifi, s, sub, null, false,
                    () -> open(Settings.ACTION_WIFI_SETTINGS));
            if (++n >= 12) break;
        }
        if (n == 0) infoRow(list, R.drawable.g_search, L.t("Szukam…", "Searching…"), null);
    }
}
