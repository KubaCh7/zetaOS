package com.zetaos.drop;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;

/** Bluetooth: switch, paired devices, pairing goes to Android's screen. */
public class BluetoothActivity extends ZetaPage {

    private BluetoothAdapter bt;
    private Toggle sw;
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        bt = BluetoothAdapter.getDefaultAdapter();
        header(L.t("Ustawienia", "Settings"), "Bluetooth");
        LinearLayout g = group();
        String name = bt == null ? null : bt.getName(); // null until Bluetooth was on once
        sw = toggleRow(g, R.drawable.g_bt, "Bluetooth", name == null ? null : L.t("Widoczny jako ", "Visible as ") + name,
                isOn(), on -> {
                    if (bt == null) return;
                    if (on) bt.enable(); else bt.disable();
                });
        section(L.t("Moje urządzenia", "My devices"));
        list = group();
        LinearLayout m = group();
        linkRow(m, R.drawable.g_plus, L.t("Sparuj nowe urządzenie", "Pair new device"), null, null, true,
                () -> open(Settings.ACTION_BLUETOOTH_SETTINGS));
    }

    private final BroadcastReceiver rx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { refresh(); }
    };

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED);
        f.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        f.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        f.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        registerReceiver(rx, f);
        refresh();
    }

    @Override
    protected void onPause() {
        unregisterReceiver(rx);
        super.onPause();
    }

    /** On or on its way: so the switch does not flick back while the radio starts. */
    private boolean isOn() {
        if (bt == null) return false;
        int s = bt.getState();
        return s == BluetoothAdapter.STATE_ON || s == BluetoothAdapter.STATE_TURNING_ON;
    }

    private void refresh() {
        listing = true; // device names stay out of the test dump
        boolean on = bt != null && bt.isEnabled();
        sw.set(isOn());
        list.removeAllViews();
        if (!on) { list.setVisibility(View.GONE); return; }
        list.setVisibility(View.VISIBLE);
        try {
            java.util.Set<BluetoothDevice> bonded = bt.getBondedDevices();
            if (bonded == null) bonded = java.util.Collections.emptySet();
            for (BluetoothDevice d : bonded) {
                boolean conn = false;
                try { conn = (Boolean) d.getClass().getMethod("isConnected").invoke(d); } catch (Exception ignored) { }
                linkRow(list, R.drawable.g_bt, d.getName() == null ? d.getAddress() : d.getName(),
                        conn ? L.t("Połączono", "Connected") : null, null, conn,
                        () -> open(Settings.ACTION_BLUETOOTH_SETTINGS));
            }
        } catch (RuntimeException e) {
            fail("bluetooth devices", e);
        }
        if (list.getChildCount() == 0) infoRow(list, R.drawable.g_bt, L.t("Brak sparowanych", "Nothing paired"), null);
    }
}
