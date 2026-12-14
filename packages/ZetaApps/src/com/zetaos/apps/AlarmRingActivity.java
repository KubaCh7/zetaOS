package com.zetaos.apps;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The ringing alarm over the lock screen: big time, Snooze and Stop. */
public class AlarmRingActivity extends ZetaPage {
    static final String CLOSE = "com.zetaos.apps.alarm.CLOSE";
    private final BroadcastReceiver closer = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { finish(); }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        registerReceiver(closer, new IntentFilter(CLOSE));
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(px(24), px(120), px(24), px(40));
        TextView t = text(DateFormat.format("HH:mm", System.currentTimeMillis()).toString(), 84, 0xFFFFFFFF, bold);
        root.addView(t, wrap());
        TextView c = text(L.t("Alarm", "Alarm"), 18, GOLD, medium);
        c.setPadding(0, px(8), 0, px(80));
        root.addView(c, wrap());
        root.addView(button(L.t("Odłóż o 10 minut", "Snooze 10 minutes"), false, AlarmService.SNOOZE), fill());
        LinearLayout.LayoutParams lp = fill();
        lp.topMargin = px(14);
        root.addView(button(L.t("Wyłącz", "Stop"), true, AlarmService.STOP), lp);
    }

    private TextView button(String label, boolean gold, String action) {
        TextView t = text(label, 18, gold ? INK : 0xFFFFFFFF, semi);
        t.setGravity(Gravity.CENTER);
        t.setBackground(gold ? goldGrad(30) : glass(30));
        t.setMinHeight(px(60));
        t.setOnClickListener(v -> {
            startService(new Intent(this, AlarmService.class).setAction(action));
            finish();
        });
        return t;
    }

    @Override protected void onDestroy() { try { unregisterReceiver(closer); } catch (IllegalArgumentException ignored) { } super.onDestroy(); }
}
