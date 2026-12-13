package com.zetaos.drop;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/** Starts the drop after boot and after an update of this app. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        start(context);
    }

    /**
     * Android refuses to start a service from an app that is still in the background.
     * That is not an error here: the notification listener and the volume keys service
     * start the drop as soon as the system connects them.
     */
    static void start(Context context) {
        try {
            context.startService(new Intent(context, DropService.class));
        } catch (IllegalStateException | SecurityException e) {
            Log.i("ZetaDrop", "Drop not started yet: " + e.getMessage());
        }
    }
}
