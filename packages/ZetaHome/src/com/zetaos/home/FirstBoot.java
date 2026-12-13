package com.zetaos.home;

import android.app.WallpaperManager;
import android.app.role.RoleManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Process;
import android.os.UserHandle;
import android.util.Log;

import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * Runs once after zetaOS is installed: makes this the home screen and puts the
 * gold zetaOS wallpaper back, so the phone looks like the design from the first boot,
 * even on a flash over an existing install. Later choices of the user are kept.
 */
public class FirstBoot extends BroadcastReceiver {
    private static final String TAG = "ZetaHome";
    private static final String DONE = "first_boot_done_v1";

    @Override
    public void onReceive(Context c, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) return;
        SharedPreferences p = c.getSharedPreferences("home", Context.MODE_PRIVATE);
        if (p.getBoolean(DONE, false)) return;

        try {
            RoleManager rm = c.getSystemService(RoleManager.class);
            Executor now = Runnable::run;
            Consumer<Boolean> done = ok -> Log.i(TAG, "Home role set: " + ok);
            RoleManager.class
                    .getMethod("addRoleHolderAsUser", String.class, String.class, int.class,
                            UserHandle.class, Executor.class, Consumer.class)
                    .invoke(rm, RoleManager.ROLE_HOME, c.getPackageName(), 0,
                            Process.myUserHandle(), now, done);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.w(TAG, "Could not become the home screen", e);
        }

        try {
            // clear() goes back to the system default, which is the zetaOS gold wallpaper.
            WallpaperManager.getInstance(c).clear(
                    WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK);
        } catch (Exception e) {
            Log.w(TAG, "Could not reset the wallpaper", e);
        }
        p.edit().putBoolean(DONE, true).apply();
    }
}
