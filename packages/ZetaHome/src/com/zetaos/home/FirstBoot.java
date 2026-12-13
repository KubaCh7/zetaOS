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
 *
 * The app is not privileged (see Android.bp), so Android gives its HOME filter no extra
 * priority: asking for the home role here is what makes it the default home screen.
 */
public class FirstBoot extends BroadcastReceiver {
    private static final String TAG = "ZetaHome";
    private static final String HOME_DONE = "first_boot_done_v1";
    private static final String WALLPAPER_DONE = "first_wallpaper_done_v1";

    @Override
    public void onReceive(Context c, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) return;
        final Context app = c.getApplicationContext();
        claimHome(app);
        final SharedPreferences p = app.getSharedPreferences("home", Context.MODE_PRIVATE);
        if (p.getBoolean(WALLPAPER_DONE, false)) return;
        final PendingResult pending = goAsync(); // the wallpaper is copied off the main thread
        new Thread(() -> {
            try {
                // clear() goes back to the system default, which is the zetaOS gold wallpaper.
                WallpaperManager.getInstance(app).clear(WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK);
                p.edit().putBoolean(WALLPAPER_DONE, true).apply();
            } catch (Exception e) {
                Log.w(TAG, "Could not reset the wallpaper", e);
            } finally {
                pending.finish();
            }
        }, "zeta-firstboot").start();
    }

    /**
     * Asks Android to make this the home screen, until that has worked once. After that
     * the choice belongs to the user: if they pick another launcher, it is not taken back.
     */
    static void claimHome(Context c) {
        final SharedPreferences p = c.getApplicationContext().getSharedPreferences("home", Context.MODE_PRIVATE);
        if (p.getBoolean(HOME_DONE, false)) return;
        try {
            RoleManager rm = c.getSystemService(RoleManager.class);
            if (rm == null) return;
            if (rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                p.edit().putBoolean(HOME_DONE, true).apply();
                return;
            }
            Executor now = Runnable::run;
            Consumer<Boolean> done = ok -> {
                Log.i(TAG, "Home role set: " + ok);
                if (Boolean.TRUE.equals(ok)) p.edit().putBoolean(HOME_DONE, true).apply();
            };
            RoleManager.class
                    .getMethod("addRoleHolderAsUser", String.class, String.class, int.class,
                            UserHandle.class, Executor.class, Consumer.class)
                    .invoke(rm, RoleManager.ROLE_HOME, c.getPackageName(), 0,
                            Process.myUserHandle(), now, done);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.w(TAG, "Could not become the home screen", e);
        }
    }
}
