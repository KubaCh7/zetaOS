package com.zetaos.apps;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** The system alarm went off: start ringing, and set the next one. */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        int id = i.getIntExtra("id", 0);
        Intent s = new Intent(c, AlarmService.class).setAction(AlarmService.START).putExtra("id", id);
        c.startForegroundService(s);
        if (id > 0) Alarms.rang(c, id);
    }
}
