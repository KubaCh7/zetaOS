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
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            render();
            handler.postDelayed(this, 1000);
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
        view.setOnTouchListener(this::onTouch);
        try {
            wm.addView(view, lp);
        } catch (RuntimeException e) {
            Log.e(TAG, "Cannot add drop window", e);
            view = null;
        }
        if (view != null) addGrab();

        registerReceiver(battery, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        registerReceiver(unlock, new IntentFilter(Intent.ACTION_USER_PRESENT));
        IntentFilter screen = new IntentFilter(Intent.ACTION_SCREEN_ON);
        screen.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screenState, screen);

        try {
            MediaSessionManager msm = getSystemService(MediaSessionManager.class);
            msm.addOnActiveSessionsChangedListener(this::onSessions, null, handler);
            onSessions(msm.getActiveSessions(null));
        } catch (SecurityException e) {
            Log.w(TAG, "No media access, music in the drop is off", e);
        }
        allowNotificationAccess();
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
        for (MediaController c : controllers) c.unregisterCallback(mediaCallback);
        controllers.clear();
        if (view != null) wm.removeView(view);
        if (grab != null) try { wm.removeView(grab); } catch (RuntimeException ignored) { }
        if (qs != null) qs.hide();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        if (Prefs.MODE.equals(key)) Prefs.applySystemStyle(this, Prefs.mode(p));
        render();
        updateGrab();
    }

    /** A platform-signed app may switch on its own notification listener. */
    private void allowNotificationAccess() {
        try {
            Object nm = getSystemService(NOTIFICATION_SERVICE);
            nm.getClass()
                    .getMethod("setNotificationListenerAccessGranted", ComponentName.class, boolean.class)
                    .invoke(nm, new ComponentName(this, NotifListener.class), true);
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.w(TAG, "Notification access not granted automatically", e);
        }
    }

    // ------------------------------------------------------------- battery

    private final BroadcastReceiver battery = new Receiver(this, 0);
    private final BroadcastReceiver unlock = new Receiver(this, 1);
    private final BroadcastReceiver screenState = new Receiver(this, 2);

    private static final class Receiver extends BroadcastReceiver {
        private final DropService s;
        private final int what;
        Receiver(DropService s, int what) { this.s = s; this.what = what; }
        @Override public void onReceive(Context c, Intent i) {
            if (what == 0) s.onBattery(i);
            else if (what == 1) s.onUnlock();
            else s.render(); // screen on/off: the closed padlock while locked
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
        if (newTrack && Prefs.act(prefs, Prefs.ACT_MUSIC)) {
            final MediaController c = now;
            showEvent(musicCard(now), 4500, () -> open(c.getSessionActivity()));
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

    void onNotificationPosted(StatusBarNotification sbn) {
        Notification n = sbn.getNotification();
        Bundle x = n.extras;
        if (sbn.getPackageName().equals(getPackageName())) return;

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

        DropView.State s = new DropView.State();
        s.kind = DropView.Kind.NOTIFICATION;
        s.title = title == null ? appLabel(sbn.getPackageName()) : title.toString();
        s.subtitle = body == null ? "" : body.toString();
        s.time = L.t("teraz", "now");
        s.icon = appIcon(sbn.getPackageName());
        final PendingIntent open = n.contentIntent;
        showEvent(s, 4200, () -> open(open));
    }

    void onNotificationRemoved(StatusBarNotification sbn) {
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

    void showVolume(float level, boolean vibrate) {
        DropView.State s = new DropView.State();
        s.kind = DropView.Kind.VOLUME;
        s.level = level;
        s.title = vibrate ? "vibrate" : "";
        if (prefs.getBoolean(Prefs.HAPTIC, true) && view != null) {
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

    private void showEvent(DropView.State s, long ms, Runnable onTap) {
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
        view.show(s);
        setTouchable(s.kind == DropView.Kind.MUSIC_CARD || s.kind == DropView.Kind.CALL
                || s.kind == DropView.Kind.NOTIFICATION);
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
