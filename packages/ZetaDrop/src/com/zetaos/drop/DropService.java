package com.zetaos.drop;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;
import android.util.Log;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowManager;

import java.io.FileDescriptor;
import java.io.PrintWriter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Keeps the drop window on screen and decides which of the ten looks it shows. */
public class DropService extends Service
        implements SharedPreferences.OnSharedPreferenceChangeListener {

    private static final String TAG = "ZetaDrop";
    private static final int TYPE_SYSTEM_ERROR = 2010; // drawn above the status bar
    private static final int LOW_LEVEL = 15;

    static DropService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<MediaController> controllers = new ArrayList<>();
    private SharedPreferences prefs;
    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    private DropView view;
    private boolean touchable;
    private MediaSessionManager msm;
    private MediaSessionManager.OnActiveSessionsChangedListener sessions;
    private DropView.Kind lastKind = DropView.Kind.NONE;
    /** The last events shown, newest first, for the test hook: "KIND@uptimeMs". */
    private final java.util.ArrayDeque<String> shownEvents = new java.util.ArrayDeque<>();
    /** Notification keys that already had their card, so a silent update does not pop again. */
    private final java.util.LinkedHashSet<String> seenKeys = new java.util.LinkedHashSet<>();

    /**
     * Marks an overlay window as trusted. Without it Android treats the always-present drop
     * window as something covering other apps: Settings then refuses taps on its "Allow"
     * buttons and switches under the drop ignore touches.
     */
    static void trusted(WindowManager.LayoutParams lp) {
        try {
            java.lang.reflect.Field f = WindowManager.LayoutParams.class.getField("privateFlags");
            f.setInt(lp, f.getInt(lp) | 0x20000000); // PRIVATE_FLAG_TRUSTED_OVERLAY
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // Older tree without the flag: nothing to set.
        }
    }

    // Battery
    private int level = -1;
    private boolean plugged;
    private boolean batteryKnown;

    // Music
    private MediaController playing;
    private String musicKey = "";

    // Timer (from the clock app's countdown notification)
    private long timerEnd;          // elapsed-realtime-free wall clock end, 0 = none
    private long timerTotal;

    // Incoming call (from the dialer's notification)
    private StatusBarNotification call;

    /** A short-lived event shown on top of the steady state. */
    private DropView.State event;
    private Runnable eventAction;   // what a tap on the event does
    private final Runnable endEvent = () -> { event = null; eventAction = null; render(); };
    /** Once a second, but only while something that counts is on screen (timer, playing card). */
    private boolean ticking;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            ticking = false;
            render();
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        prefs = Prefs.get(this);
        prefs.registerOnSharedPreferenceChangeListener(this);

        wm = getSystemService(WindowManager.class);
        view = new DropView(this);
        int screenW = Math.min(getResources().getDisplayMetrics().widthPixels,
                getResources().getDisplayMetrics().heightPixels);
        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                Math.round(screenW * 175f * 1.2f / 480f),
                TYPE_SYSTEM_ERROR,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP;
        lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        lp.setFitInsetsTypes(0);
        lp.setTitle("ZetaDrop");
        trusted(lp);
        view.setOnTouchListener(this::onTouch);
        try {
            wm.addView(view, lp);
        } catch (RuntimeException e) {
            Log.e(TAG, "Cannot add drop window", e);
            view = null;
        }
        if (view != null) { addGrab(); addEdge(); }
        syncShade();

        registerReceiver(battery, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        registerReceiver(unlock, new IntentFilter(Intent.ACTION_USER_PRESENT));
        IntentFilter screen = new IntentFilter(Intent.ACTION_SCREEN_ON);
        screen.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screenState, screen);
        // Volume changed by something other than the keys (headset, another app, adb).
        registerReceiver(volume, new IntentFilter("android.media.VOLUME_CHANGED_ACTION"));
        registerReceiver(wallpaper, new IntentFilter(Intent.ACTION_WALLPAPER_CHANGED));
        Glass.warm(this, false, null); // ready before the first settings page opens

        try {
            msm = getSystemService(MediaSessionManager.class);
            sessions = this::onSessions;
            msm.addOnActiveSessionsChangedListener(sessions, null, handler);
            onSessions(msm.getActiveSessions(null));
        } catch (SecurityException e) {
            Log.w(TAG, "No media access, music in the drop is off", e);
        }
        Prefs.applySystemStyle(this, Prefs.mode(prefs));
        enableVolumeKeys();
        handler.post(tick);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        instance = null;
        handler.removeCallbacksAndMessages(null);
        prefs.unregisterOnSharedPreferenceChangeListener(this);
        try { unregisterReceiver(battery); } catch (IllegalArgumentException ignored) { }
        try { unregisterReceiver(unlock); } catch (IllegalArgumentException ignored) { }
        try { unregisterReceiver(screenState); } catch (IllegalArgumentException ignored) { }
        try { unregisterReceiver(volume); } catch (IllegalArgumentException ignored) { }
        try { unregisterReceiver(wallpaper); } catch (IllegalArgumentException ignored) { }
        if (msm != null && sessions != null) {
            try { msm.removeOnActiveSessionsChangedListener(sessions); } catch (RuntimeException ignored) { }
        }
        for (MediaController c : controllers) c.unregisterCallback(mediaCallback);
        controllers.clear();
        if (view != null) try { wm.removeView(view); } catch (RuntimeException ignored) { }
        if (grab != null) try { wm.removeView(grab); } catch (RuntimeException ignored) { }
        if (edge != null) try { wm.removeView(edge); } catch (RuntimeException ignored) { }
        shade(false); // never leave the phone without a pull-down panel
        view = null; // late callbacks must not touch a window that is gone
        grab = null;
        edge = null;
        if (qs != null) { qs.hide(); qs.destroy(); }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        if (Prefs.MODE.equals(key)) Prefs.applySystemStyle(this, Prefs.mode(p));
        render();
        updateGrab();
        syncShade();
    }

    // ------------------------------------------------------------- battery

    private final BroadcastReceiver battery = new Receiver(this, 0);
    private final BroadcastReceiver unlock = new Receiver(this, 1);
    private final BroadcastReceiver screenState = new Receiver(this, 2);
    private final BroadcastReceiver volume = new Receiver(this, 3);
    private final BroadcastReceiver wallpaper = new Receiver(this, 4);

    private static final class Receiver extends BroadcastReceiver {
        private final DropService s;
        private final int what;
        Receiver(DropService s, int what) { this.s = s; this.what = what; }
        @Override public void onReceive(Context c, Intent i) {
            if (what == 0) s.onBattery(i);
            else if (what == 1) s.onUnlock();
            else if (what == 3) s.onVolumeChanged(i);
            else if (what == 4) Glass.warm(c, true, null);
            else {
                // Screen off: whatever card is up ends now. Its timer does not run while the
                // phone sleeps, and it must not be there again when the screen comes back on.
                if (Intent.ACTION_SCREEN_OFF.equals(i.getAction()) && s.event != null) {
                    s.handler.removeCallbacks(s.endEvent);
                    s.event = null;
                    s.eventAction = null;
                }
                s.render(); // screen on/off: the closed padlock while locked
            }
        }
    }

    private void onBattery(Intent i) {
        int raw = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int newLevel = scale > 0 ? Math.round(raw * 100f / scale) : raw;
        boolean newPlugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        if (batteryKnown) {
            if (newPlugged && !plugged && Prefs.act(prefs, Prefs.ACT_CHARGE)) {
                showEvent(batteryState(DropView.Kind.CHARGE, newLevel), 3800, null);
            } else if (!newPlugged && newLevel <= LOW_LEVEL && level > LOW_LEVEL
                    && Prefs.act(prefs, Prefs.ACT_LOW)) {
                showEvent(batteryState(DropView.Kind.LOW, newLevel), 3800, null);
            }
        }
        level = newLevel;
        plugged = newPlugged;
        batteryKnown = true;
    }

    private DropView.State batteryState(DropView.Kind kind, int lvl) {
        DropView.State s = new DropView.State();
        s.kind = kind;
        s.level = lvl / 100f;
        s.title = lvl + "%";
        return s;
    }

    private void onUnlock() {
        if (!Prefs.act(prefs, Prefs.ACT_UNLOCK)) return;
        DropView.State s = new DropView.State();
        s.kind = DropView.Kind.UNLOCK;
        showEvent(s, 1400, null);
    }

    // --------------------------------------------------------------- music

    private final MediaController.Callback mediaCallback = new MusicCallback(this);

    private static final class MusicCallback extends MediaController.Callback {
        private final DropService s;
        MusicCallback(DropService s) { this.s = s; }
        @Override public void onPlaybackStateChanged(PlaybackState state) { s.updateMusic(); }
        @Override public void onMetadataChanged(MediaMetadata metadata) { s.updateMusic(); }
        @Override public void onSessionDestroyed() { s.updateMusic(); }
    }

    private void onSessions(List<MediaController> list) {
        for (MediaController c : controllers) c.unregisterCallback(mediaCallback);
        controllers.clear();
        if (list != null) {
            for (MediaController c : list) {
                c.registerCallback(mediaCallback, handler);
                controllers.add(c);
            }
        }
        updateMusic();
    }

    private void updateMusic() {
        MediaController now = null;
        for (MediaController c : controllers) {
            PlaybackState st = c.getPlaybackState();
            if (st != null && st.getState() == PlaybackState.STATE_PLAYING) { now = c; break; }
        }
        playing = now;
        String key = now == null ? "" : now.getPackageName() + "/" + text(now, MediaMetadata.METADATA_KEY_TITLE);
        boolean newTrack = now != null && !key.equals(musicKey);
        musicKey = key;
        if (newTrack && Prefs.act(prefs, Prefs.ACT_MUSIC) && lockRule(Notification.VISIBILITY_PUBLIC, -1000) != 2) {
            final MediaController c = now;
            showEvent(musicCard(now), 4500, () -> open(c.getSessionActivity()));
            eventPrivate = true;
        } else {
            render();
        }
    }

    private static String text(MediaController c, String key) {
        MediaMetadata md = c.getMetadata();
        CharSequence t = md == null ? null : md.getText(key);
        return t == null ? "" : t.toString();
    }

    private DropView.State musicCard(MediaController c) {
        DropView.State s = new DropView.State();
        s.kind = DropView.Kind.MUSIC_CARD;
        s.title = text(c, MediaMetadata.METADATA_KEY_TITLE);
        s.subtitle = text(c, MediaMetadata.METADATA_KEY_ARTIST);
        if (s.subtitle.isEmpty()) s.subtitle = appLabel(c.getPackageName());
        MediaMetadata md = c.getMetadata();
        if (md != null) {
            Bitmap art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (art == null) art = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
            s.cover = art;
        }
        fillProgress(s, c);
        return s;
    }

    private void fillProgress(DropView.State s, MediaController c) {
        PlaybackState st = c.getPlaybackState();
        MediaMetadata md = c.getMetadata();
        long dur = md == null ? 0 : md.getLong(MediaMetadata.METADATA_KEY_DURATION);
        if (st == null) return;
        long pos = st.getPosition();
        if (st.getState() == PlaybackState.STATE_PLAYING) {
            pos += (long) ((SystemClock.elapsedRealtime() - st.getLastPositionUpdateTime())
                    * st.getPlaybackSpeed());
        }
        if (dur > 0) s.progress = Math.min(1f, pos / (float) dur);
        s.time = clock(pos);
    }

    private static String clock(long ms) {
        long sec = Math.max(0, ms / 1000);
        return String.format(Locale.ROOT, "%d:%02d", sec / 60, sec % 60);
    }

    // ------------------------------------------------------- notifications

    /** A notification came or went: an open panel shows it at once. */
    void notesChanged() {
        if (qs != null && qs.showing()) qs.refreshNotes();
    }

    void onNotificationPosted(StatusBarNotification sbn,
            android.service.notification.NotificationListenerService.RankingMap ranking) {
        Notification n = sbn.getNotification();
        Bundle x = n.extras;
        if (sbn.getPackageName().equals(getPackageName())) return;

        // The dialer turns its "incoming" notification into "in call" under the same key:
        // the card with Answer and Decline must go then, not stay for the whole call.
        if (call != null && call.getKey().equals(sbn.getKey())) {
            boolean incoming = Notification.CATEGORY_CALL.equals(n.category)
                    && !x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER);
            if (!incoming) {
                call = null;
                render();
                return;
            }
        }

        if (isTimer(sbn)) {
            long end = n.when;
            if (end > System.currentTimeMillis()) {
                if (timerEnd == 0 || Math.abs(end - timerEnd) > 2000) {
                    timerTotal = end - System.currentTimeMillis();
                }
                timerEnd = end;
                render();
            }
            return;
        }
        if (Notification.CATEGORY_CALL.equals(n.category)
                && !x.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)) {
            if (Prefs.act(prefs, Prefs.ACT_CALL)) {
                call = sbn;
                render();
            }
            return;
        }
        if ((n.flags & Notification.FLAG_ONGOING_EVENT) != 0) return;
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
        if (n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return;
        if (!Prefs.act(prefs, Prefs.ACT_NOTIFICATION)) return;
        CharSequence title = x.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence body = x.getCharSequence(Notification.EXTRA_TEXT);
        if (title == null && body == null) return;

        // Only what Android itself would let interrupt: not silent ones, not during
        // Do Not Disturb, not a quiet update of a notification that already had its card.
        boolean again = !seenKeys.add(sbn.getKey());
        if (seenKeys.size() > 64) seenKeys.remove(seenKeys.iterator().next());
        if (again && (n.flags & Notification.FLAG_ONLY_ALERT_ONCE) != 0) return;
        android.service.notification.NotificationListenerService.Ranking r =
                new android.service.notification.NotificationListenerService.Ranking();
        if (ranking != null && ranking.getRanking(sbn.getKey(), r)) {
            if (r.getImportance() < android.app.NotificationManager.IMPORTANCE_DEFAULT) return;
            if (!r.matchesInterruptionFilter() || r.isSuspended()) return;
        }
        // On the lock screen the drop follows the user's lock screen privacy settings,
        // including the choice made for this app's notification channel.
        // The channel's own lock screen choice; without a ranking, the careful answer.
        android.app.NotificationChannel ch = r.getChannel();
        int rule = lockRule(n.visibility, ch == null ? Notification.VISIBILITY_PRIVATE : ch.getLockscreenVisibility());
        if (rule == 2) return;
        boolean redact = rule == 1;

        DropView.State s = new DropView.State();
        s.kind = DropView.Kind.NOTIFICATION;
        s.title = title == null || redact ? appLabel(sbn.getPackageName()) : title.toString();
        s.subtitle = redact ? L.t("Nowe powiadomienie", "New notification") : body == null ? "" : body.toString();
        s.time = L.t("teraz", "now");
        s.icon = appIcon(sbn.getPackageName());
        final PendingIntent open = n.contentIntent;
        showEvent(s, 4200, () -> open(open));
        eventPrivate = !redact;
    }

    void onNotificationRemoved(StatusBarNotification sbn) {
        seenKeys.remove(sbn.getKey());
        if (call != null && call.getKey().equals(sbn.getKey())) {
            call = null;
            render();
        }
        if (isTimer(sbn)) {
            timerEnd = 0;
            render();
        }
    }

    private static boolean isTimer(StatusBarNotification sbn) {
        Notification n = sbn.getNotification();
        return sbn.getPackageName().contains("deskclock")
                && n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)
                && n.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN);
    }

    private String appLabel(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private Drawable appIcon(String pkg) {
        try {
            return getPackageManager().getApplicationIcon(pkg);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    // --------------------------------------------------------------- volume

    boolean volumeInDrop() {
        return view != null && Prefs.enabled(prefs) && Prefs.act(prefs, Prefs.ACT_VOLUME);
    }

    /** The volume moved without our keys: show the level, unless our own sliders did it. */
    private void onVolumeChanged(Intent i) {
        if (!volumeInDrop()) return;
        if (!getSystemService(android.os.PowerManager.class).isInteractive()) return; // screen off: nobody is looking
        if (SystemClock.uptimeMillis() - VolumeKeys.lastKeyAt < 400) return; // already shown for the key
        if (ZetaPage.visible > 0 || (qs != null && qs.showing())) return;
        int stream = i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1);
        int value = i.getIntExtra("android.media.EXTRA_VOLUME_STREAM_VALUE", -1);
        int prev = i.getIntExtra("android.media.EXTRA_PREV_VOLUME_STREAM_VALUE", -1);
        if (value < 0 || value == prev) return;
        if (stream != android.media.AudioManager.STREAM_MUSIC && stream != android.media.AudioManager.STREAM_RING
                && stream != android.media.AudioManager.STREAM_VOICE_CALL) return;
        android.media.AudioManager am = getSystemService(android.media.AudioManager.class);
        showVolume(value / (float) Math.max(1, am.getStreamMaxVolume(stream)), false, false);
    }

    /** haptic: a tick for the user's own key press, none when something else moved the volume. */
    void showVolume(float level, boolean vibrate, boolean haptic) {
        DropView.State s = new DropView.State();
        s.kind = DropView.Kind.VOLUME;
        s.level = level;
        s.title = vibrate ? "vibrate" : "";
        if (haptic && prefs.getBoolean(Prefs.HAPTIC, true) && view != null) {
            view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK,
                    android.view.HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING);
        }
        showEvent(s, 1600, null);
    }

    /** A platform app may switch on its own accessibility service: it takes the volume keys. */
    private void enableVolumeKeys() {
        String me = new ComponentName(this, VolumeKeys.class).flattenToString();
        try {
            android.content.ContentResolver cr = getContentResolver();
            String key = android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES;
            String now = android.provider.Settings.Secure.getString(cr, key);
            if (now != null && now.contains(me)) return;
            String next = now == null || now.isEmpty() ? me : now + ":" + me;
            android.provider.Settings.Secure.putString(cr, key, next);
            android.provider.Settings.Secure.putInt(cr,
                    android.provider.Settings.Secure.ACCESSIBILITY_ENABLED, 1);
        } catch (RuntimeException e) {
            Log.w(TAG, "Could not switch on the volume keys service", e);
        }
    }

    // ------------------------------------------------------ quick settings

    private QsPanel qs;
    private android.view.View grab;
    private WindowManager.LayoutParams grabLp;

    /**
     * A small touch area on the drop itself: pull it down (or tap it) for our quick
     * settings. Everywhere else the status bar still opens Android's shade.
     */
    private void addGrab() {
        float d = getResources().getDisplayMetrics().density;
        grab = new android.view.View(this);
        grabLp = new WindowManager.LayoutParams(Math.round(150 * d), Math.round(34 * d), TYPE_SYSTEM_ERROR,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        grabLp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        grabLp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        grabLp.setFitInsetsTypes(0);
        grabLp.setTitle("ZetaDropGrab");
        trusted(grabLp);
        final float[] downY = new float[1];
        final boolean[] fired = new boolean[1];
        grab.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: downY[0] = e.getRawY(); fired[0] = false; break;
                case MotionEvent.ACTION_MOVE:
                    if (!fired[0] && e.getRawY() - downY[0] > 20 * d) { fired[0] = true; openQs(); }
                    break;
                case MotionEvent.ACTION_UP:
                    if (!fired[0] && Math.abs(e.getRawY() - downY[0]) < 10 * d) openQs();
                    break;
            }
            return true;
        });
        try { wm.addView(grab, grabLp); } catch (RuntimeException e) { grab = null; }
        updateGrab();
    }

    private void openQs() {
        if (!prefs.getBoolean(Prefs.QS, true)) return;
        if (qs == null) qs = new QsPanel(this);
        qs.show();
        // Fuse: if our panel could not open, Android's must work again.
        if (!qs.showing()) { shadeBroken = true; syncShade(); }
    }

    // ---------------------------------------------------- the whole top edge

    private android.view.View edge;
    private WindowManager.LayoutParams edgeLp;
    private boolean shadeBroken;
    /** One manager for the life of the service: the disable flags belong to its token. */
    private static Object statusBar;

    /** A strip along the whole top edge: pulled down, it opens our panel (Android's is switched off). */
    private void addEdge() {
        final float d = getResources().getDisplayMetrics().density;
        edge = new android.view.View(this);
        edgeLp = new WindowManager.LayoutParams(WindowManager.LayoutParams.MATCH_PARENT, Math.round(22 * d),
                TYPE_SYSTEM_ERROR,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        edgeLp.gravity = Gravity.TOP;
        edgeLp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        edgeLp.setFitInsetsTypes(0);
        edgeLp.setTitle("ZetaDropEdge");
        trusted(edgeLp);
        final float[] downY = new float[1];
        final boolean[] fired = new boolean[1];
        edge.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: downY[0] = e.getRawY(); fired[0] = false; break;
                case MotionEvent.ACTION_MOVE:
                    if (!fired[0] && e.getRawY() - downY[0] > 16 * d) { fired[0] = true; openQs(); }
                    break;
                default: break;
            }
            return true;
        });
        try { wm.addView(edge, edgeLp); } catch (RuntimeException e) { edge = null; }
    }

    /** True while Android's own pull-down panel is switched off. */
    private boolean shadeOff;

    /**
     * Keeps the strip and Android's panel in step. Android's panel is off only while the
     * strip is there, our panel works and the notification listener is connected. The system
     * also drops the flag by itself when this process dies (it is tied to our binder), and
     * onDestroy clears it too: the phone is never left without a panel.
     */
    void syncShade() {
        boolean want = edge != null && !shadeBroken && Prefs.enabled(prefs) && prefs.getBoolean(Prefs.QS, true)
                && prefs.getBoolean(Prefs.REPLACE, true) && NotifListener.instance != null;
        if (edge != null) {
            int f = edgeLp.flags;
            if (want) edgeLp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            else edgeLp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            if (f != edgeLp.flags) {
                try { wm.updateViewLayout(edge, edgeLp); } catch (RuntimeException ignored) { }
            }
        }
        if (want != shadeOff) shade(want);
    }

    private void shade(boolean off) {
        try {
            if (statusBar == null) statusBar = getSystemService("statusbar");
            if (statusBar == null) return;
            // StatusBarManager.disable(DISABLE_EXPAND) / disable(DISABLE_NONE)
            statusBar.getClass().getMethod("disable", int.class).invoke(statusBar, off ? 0x00010000 : 0);
            shadeOff = off;
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.w(TAG, "Could not switch Android's panel " + (off ? "off" : "on"), e);
            shadeOff = false;
            shadeBroken = true; // no switch: the strip must not steal touches either
            if (edge != null && edgeLp != null) {
                edgeLp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
                try { wm.updateViewLayout(edge, edgeLp); } catch (RuntimeException ignored) { }
            }
        }
    }

    /** The grab area works only while the drop shows no card and quick settings are on. */
    private void updateGrab() {
        if (grab == null) return;
        boolean on = Prefs.enabled(prefs) && prefs.getBoolean(Prefs.QS, true) && !touchable;
        int f = grabLp.flags;
        if (on) grabLp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        else grabLp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        if (f != grabLp.flags) {
            try { wm.updateViewLayout(grab, grabLp); } catch (RuntimeException ignored) { }
        }
    }

    // ---------------------------------------------------------------- touch

    private boolean onTouch(android.view.View v, MotionEvent e) {
        if (e.getAction() != MotionEvent.ACTION_UP) return true;
        RectF area = view.touchArea();
        if (area == null || !area.contains(e.getX(), e.getY())) return true;
        if (view.kind() == DropView.Kind.CALL && call != null) {
            int b = view.callButtonAt(e.getX(), e.getY());
            if (b != 0) { callAction(b > 0); return true; }
            open(call.getNotification().contentIntent);
            return true;
        }
        Runnable a = eventAction;
        handler.removeCallbacks(endEvent);
        endEvent.run();
        if (a != null) a.run();
        return true;
    }

    /** Presses the dialer's Answer or Decline action. */
    private void callAction(boolean answer) {
        Notification n = call.getNotification();
        if (n.actions == null) return;
        String[] words = answer
                ? new String[] {"answer", "odbierz", "accept"}
                : new String[] {"decline", "odrzuć", "reject", "hang up", "rozłącz"};
        for (Notification.Action a : n.actions) {
            String t = a.title == null ? "" : a.title.toString().toLowerCase(Locale.ROOT);
            for (String w : words) {
                if (t.contains(w)) { send(a.actionIntent); return; }
            }
        }
        send(n.actions[answer ? n.actions.length - 1 : 0].actionIntent);
    }

    private void open(PendingIntent pi) { send(pi); }

    private static void send(PendingIntent pi) {
        if (pi == null) return;
        try { pi.send(); } catch (PendingIntent.CanceledException ignored) { }
    }

    // ---------------------------------------------------------------- state

    /** Used by the settings screen to preview each look. */
    void demo(DropView.Kind kind) {
        DropView.State s = new DropView.State();
        s.kind = kind;
        switch (kind) {
            case CHARGE: s = batteryState(kind, level < 0 ? 68 : level); break;
            case LOW: s = batteryState(kind, LOW_LEVEL); break;
            case MUSIC_CARD:
                s.title = "Gold Waves"; s.subtitle = "zetaOS Music"; s.progress = 0.4f; s.time = "1:24";
                break;
            case CALL:
                s.title = "Ola"; s.subtitle = L.t("dzwoni · komórka", "calling · mobile"); s.initials = "OL";
                break;
            case NOTIFICATION:
                s.title = "Ola"; s.subtitle = L.t("idziesz dziś na trening?", "going to practice today?"); s.time = L.t("teraz", "now");
                break;
            case TIMER: case TWO:
                s.time = "4:12"; s.progress = 0.7f;
                break;
            case VOLUME:
                s.level = 0.6f;
                break;
            default:
                break;
        }
        showEvent(s, kind == DropView.Kind.UNLOCK ? 1400 : 4500, null);
    }

    /**
     * What the lock screen settings allow right now: 0 everything, 1 only that there is
     * something (no names, no text), 2 nothing. 0 while the phone is unlocked.
     * override: the lock screen choice of the notification's own channel, or -1000 for none.
     */
    private int lockRule(int visibility, int override) {
        android.app.KeyguardManager km = getSystemService(android.app.KeyguardManager.class);
        if (km == null || !km.isKeyguardLocked()) return 0;
        boolean secure = km.isKeyguardSecure();
        android.content.ContentResolver cr = getContentResolver();
        // The same defaults as SystemUI: on a secure lock screen a missing setting hides.
        boolean show = android.provider.Settings.Secure.getInt(cr, "lock_screen_show_notifications", secure ? 0 : 1) != 0;
        boolean all = android.provider.Settings.Secure.getInt(cr, "lock_screen_allow_private_notifications", 0) != 0;
        try {
            android.app.admin.DevicePolicyManager dpm = getSystemService(android.app.admin.DevicePolicyManager.class);
            int limits = dpm == null ? 0 : dpm.getKeyguardDisabledFeatures(null);
            if ((limits & android.app.admin.DevicePolicyManager.KEYGUARD_DISABLE_SECURE_NOTIFICATIONS) != 0) show = false;
            if ((limits & android.app.admin.DevicePolicyManager.KEYGUARD_DISABLE_UNREDACTED_NOTIFICATIONS) != 0) all = false;
        } catch (RuntimeException ignored) { }
        return lockRule(true, secure, show, all, visibility, override);
    }

    /**
     * The rule itself, as SystemUI applies it (NotificationLockscreenUserManagerImpl):
     * showing: the lock screen is up; secure: it needs a PIN, pattern or password;
     * show: "notifications on the lock screen" is on; allPrivate: "show sensitive content" is on.
     */
    static int lockRule(boolean showing, boolean secure, boolean show, boolean allPrivate, int visibility, int override) {
        if (!showing) return 0;
        if (!show || visibility == Notification.VISIBILITY_SECRET || override == Notification.VISIBILITY_SECRET) return 2;
        if (!secure) return 0; // a swipe lock screen hides nothing but what is switched off above
        if (override == Notification.VISIBILITY_PRIVATE) return 1;
        return !allPrivate && visibility != Notification.VISIBILITY_PUBLIC ? 1 : 0;
    }

    /** True while the card on screen shows names or text that the lock screen may have to hide. */
    private boolean eventPrivate;

    private void showEvent(DropView.State s, long ms, Runnable onTap) {
        eventPrivate = false;
        shownEvents.addFirst(s.kind + "@" + SystemClock.uptimeMillis());
        while (shownEvents.size() > 16) shownEvents.removeLast();
        event = s;
        eventAction = onTap;
        handler.removeCallbacks(endEvent);
        handler.postDelayed(endEvent, Math.round(ms * Prefs.duration(prefs)));
        render();
    }

    private void render() {
        if (view == null) return;
        DropView.State s;
        boolean timer = timerEnd > System.currentTimeMillis() && Prefs.act(prefs, Prefs.ACT_TIMER);
        if (timerEnd != 0 && !timer && timerEnd <= System.currentTimeMillis()) timerEnd = 0;
        boolean music = playing != null && Prefs.act(prefs, Prefs.ACT_MUSIC);

        if (!Prefs.enabled(prefs)) {
            s = new DropView.State();
        } else if (call != null) {
            s = new DropView.State();
            s.kind = DropView.Kind.CALL;
            Bundle x = call.getNotification().extras;
            CharSequence who = x.getCharSequence(Notification.EXTRA_TITLE);
            s.title = who == null ? L.t("Połączenie", "Call") : who.toString();
            s.subtitle = L.t("dzwoni · komórka", "calling · mobile");
            s.initials = initials(s.title);
        } else if (event != null && eventPrivate && lockRule(Notification.VISIBILITY_PRIVATE, -1000) != 0) {
            // The phone locked while a card with names or text was up: it goes.
            handler.removeCallbacks(endEvent);
            event = null;
            eventAction = null;
            render();
            return;
        } else if (event != null) {
            s = event.copy();
            if (s.kind == DropView.Kind.MUSIC_CARD && playing != null) fillProgress(s, playing);
        } else if (music && timer) {
            s = new DropView.State();
            s.kind = DropView.Kind.TWO;
            s.time = clock(timerEnd - System.currentTimeMillis());
        } else if (timer) {
            s = new DropView.State();
            s.kind = DropView.Kind.TIMER;
            long left = timerEnd - System.currentTimeMillis();
            s.time = clock(left);
            s.progress = timerTotal > 0 ? left / (float) timerTotal : 1f;
        } else if (music) {
            s = new DropView.State();
            s.kind = DropView.Kind.MUSIC;
        } else {
            s = new DropView.State();
            android.app.KeyguardManager km = getSystemService(android.app.KeyguardManager.class);
            if (km != null && km.isKeyguardLocked() && Prefs.act(prefs, Prefs.ACT_UNLOCK)) s.kind = DropView.Kind.LOCKED;
            else s.kind = prefs.getBoolean(Prefs.REST, true) ? DropView.Kind.REST : DropView.Kind.NONE;
        }
        s.scale = Prefs.scale(prefs);
        s.palette = Prefs.palette(prefs);
        view.setFeel(Prefs.feel(prefs));
        lastKind = s.kind;
        view.show(s);
        boolean counts = s.kind == DropView.Kind.TIMER || s.kind == DropView.Kind.TWO
                || s.kind == DropView.Kind.MUSIC_CARD;
        boolean screenOn = getSystemService(android.os.PowerManager.class).isInteractive();
        if (counts && screenOn && !ticking) {
            ticking = true;
            handler.postDelayed(tick, 1000);
        }
        setTouchable(s.kind == DropView.Kind.MUSIC_CARD || s.kind == DropView.Kind.CALL
                || s.kind == DropView.Kind.NOTIFICATION);
    }

    /**
     * State for the test scripts, one zeta.key=value per line, plus a few commands:
     *   adb shell dumpsys activity service com.zetaos.drop/.DropService
     *   adb shell dumpsys activity service com.zetaos.drop/.DropService demo CALL
     *   adb shell dumpsys activity service com.zetaos.drop/.DropService qs open
     *   adb shell dumpsys activity service com.zetaos.drop/.DropService blur off   (or auto)
     * Never any notification text, caller name or track title.
     */
    @Override
    protected void dump(FileDescriptor fd, PrintWriter w, String[] args) {
        if (args != null && args.length >= 2) {
            try {
                if ("demo".equals(args[0])) demo(DropView.Kind.valueOf(args[1].toUpperCase(Locale.ROOT)));
                else if ("qs".equals(args[0]) && "open".equals(args[1])) openQs();
                else if ("qs".equals(args[0]) && "close".equals(args[1]) && qs != null) qs.hide();
                else if ("blur".equals(args[0])) {
                    // the tests measure the panel with and without the system blur
                    if (qs != null) { qs.hide(); qs.rebuildNextTime(); }
                    Glass.sfBlurOverride = "off".equals(args[1]) ? Boolean.FALSE : null;
                }
            } catch (RuntimeException e) {
                w.println("zeta.command.error=" + e);
            }
        }
        android.content.ContentResolver cr = getContentResolver();
        w.println("zeta.now=" + SystemClock.uptimeMillis());
        w.println("zeta.src=" + Ui.srcHash(this));
        w.println("zeta.enabled=" + Prefs.enabled(prefs));
        // What the user switched off in the drop's settings, so a test does not call it broken.
        StringBuilder off = new StringBuilder();
        String[][] acts = {{Prefs.ACT_VOLUME, "volume"}, {Prefs.ACT_CHARGE, "charge"}, {Prefs.ACT_LOW, "low"},
                {Prefs.ACT_NOTIFICATION, "notification"}, {Prefs.ACT_CALL, "call"}, {Prefs.ACT_TIMER, "timer"},
                {Prefs.ACT_MUSIC, "music"}, {Prefs.ACT_UNLOCK, "unlock"}};
        for (String[] a : acts) if (!Prefs.act(prefs, a[0])) off.append(a[1]).append(',');
        if (!prefs.getBoolean(Prefs.QS, true)) off.append("qs,");
        w.println("zeta.off=" + off);
        w.println("zeta.kind=" + lastKind);
        w.println("zeta.touchable=" + touchable);
        w.println("zeta.win.drop=" + (view != null && view.isAttachedToWindow()));
        w.println("zeta.win.grab=" + (grab != null && grab.isAttachedToWindow()));
        w.println("zeta.qs.showing=" + (qs != null && qs.showing()));
        if (grab != null && grab.isAttachedToWindow()) {
            int[] at = new int[2];
            grab.getLocationOnScreen(at);
            w.println("zeta.grab.rect=" + at[0] + "," + at[1] + "," + (at[0] + grab.getWidth()) + "," + (at[1] + grab.getHeight()));
            w.println("zeta.grab.touchable=" + ((grabLp.flags & WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) == 0));
        }
        String listeners = android.provider.Settings.Secure.getString(cr, "enabled_notification_listeners");
        String services = android.provider.Settings.Secure.getString(cr,
                android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        w.println("zeta.listener.connected=" + (NotifListener.instance != null));
        w.println("zeta.listener.enabled=" + (listeners != null && listeners.contains(getPackageName() + "/")));
        w.println("zeta.keys.connected=" + VolumeKeys.connected);
        w.println("zeta.keys.enabled=" + (services != null && services.contains(getPackageName() + "/")));
        w.println("zeta.battery=" + level + (plugged ? ",plugged" : ",unplugged"));
        w.println("zeta.music=" + (playing != null));
        w.println("zeta.call=" + (call != null));
        w.println("zeta.glass.ready=" + Glass.ready());
        w.println("zeta.sfblur=" + Glass.sfBlur());
        w.println("zeta.sfblur.forced_off=" + Boolean.FALSE.equals(Glass.sfBlurOverride));
        int n = 0;
        for (String e : shownEvents) w.println("zeta.event." + (n++) + "=" + e);
        if (qs != null) qs.dump(w);
    }

    private static String initials(String name) {
        StringBuilder b = new StringBuilder();
        for (String part : name.trim().split("\\s+")) {
            if (!part.isEmpty() && b.length() < 2) b.appendCodePoint(part.codePointAt(0));
        }
        if (b.length() == 1 && name.length() > 1) b.appendCodePoint(name.codePointAt(1));
        return b.toString().toUpperCase(Locale.ROOT);
    }

    /** Only cards take touches; otherwise touches pass through to the status bar and apps. */
    private void setTouchable(boolean on) {
        if (view == null || on == touchable) return;
        touchable = on;
        if (on) lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        else lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        wm.updateViewLayout(view, lp);
        updateGrab();
    }
}
