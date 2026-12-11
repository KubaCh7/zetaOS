package com.zetaos.drop;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.WindowManager;

import java.util.ArrayList;
import java.util.List;

/** Keeps the drop window on screen and decides what it shows. */
public class DropService extends Service
        implements SharedPreferences.OnSharedPreferenceChangeListener {

    private static final String TAG = "ZetaDrop";
    private static final int TYPE_SYSTEM_ERROR = 2010; // above the status bar
    private static final int LOW_LEVEL = 15;
    private static final long EVENT_MS = 3500;
    private static final long MUSIC_PEEK_MS = 4000;

    static DropService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<MediaController> controllers = new ArrayList<>();
    private SharedPreferences prefs;
    private WindowManager wm;
    private DropView view;

    private int level = -1;
    private boolean plugged;
    private boolean batteryKnown;

    private boolean musicPlaying;
    private String musicTitle = "";

    /** A short-lived event (charging, low battery, new song) shown expanded. */
    private DropView.State event;
    private final Runnable endEvent = () -> { event = null; render(); };

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        prefs = Prefs.get(this);
        prefs.registerOnSharedPreferenceChangeListener(this);

        wm = getSystemService(WindowManager.class);
        view = new DropView(this);
        float dp = getResources().getDisplayMetrics().density;
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                Math.round(64 * dp * 1.25f),
                TYPE_SYSTEM_ERROR,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP;
        lp.y = 0;
        lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        lp.setFitInsetsTypes(0);
        lp.setTitle("ZetaDrop");
        try {
            wm.addView(view, lp);
        } catch (RuntimeException e) {
            Log.e(TAG, "Cannot add drop window", e);
            view = null;
        }

        IntentFilter f = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        registerReceiver(battery, f);

        try {
            MediaSessionManager msm = getSystemService(MediaSessionManager.class);
            msm.addOnActiveSessionsChangedListener(this::onSessions, null, handler);
            onSessions(msm.getActiveSessions(null));
        } catch (SecurityException e) {
            Log.w(TAG, "No media access, music in the drop is off", e);
        }
        render();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        instance = null;
        prefs.unregisterOnSharedPreferenceChangeListener(this);
        try { unregisterReceiver(battery); } catch (IllegalArgumentException ignored) { }
        for (MediaController c : controllers) c.unregisterCallback(mediaCallback);
        controllers.clear();
        if (view != null) wm.removeView(view);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        render();
    }

    // ---- Battery ----

    private final BroadcastReceiver battery = new BatteryReceiver(this);

    // Static nested classes (not inner) keep the bytecode friendly to every dexer.
    private static final class BatteryReceiver extends BroadcastReceiver {
        private final DropService s;

        BatteryReceiver(DropService s) { this.s = s; }

        @Override
        public void onReceive(Context context, Intent i) {
            s.onBattery(i);
        }
    }

    private void onBattery(Intent i) {
        int raw = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int newLevel = scale > 0 ? Math.round(raw * 100f / scale) : raw;
        boolean newPlugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;

        if (batteryKnown) {
            if (newPlugged && !plugged && Prefs.act(prefs, Prefs.ACT_CHARGE)) {
                showEvent(DropView.Kind.CHARGE, newLevel + "%", EVENT_MS);
            } else if (!newPlugged && newLevel <= LOW_LEVEL && level > LOW_LEVEL
                    && Prefs.act(prefs, Prefs.ACT_LOW)) {
                showEvent(DropView.Kind.LOW, newLevel + "%", EVENT_MS);
            }
        }
        level = newLevel;
        plugged = newPlugged;
        batteryKnown = true;
    }

    // ---- Music ----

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
        boolean playing = false;
        String title = "";
        for (MediaController c : controllers) {
            PlaybackState st = c.getPlaybackState();
            if (st != null && st.getState() == PlaybackState.STATE_PLAYING) {
                playing = true;
                MediaMetadata md = c.getMetadata();
                CharSequence t = md != null ? md.getText(MediaMetadata.METADATA_KEY_TITLE) : null;
                CharSequence ar = md != null ? md.getText(MediaMetadata.METADATA_KEY_ARTIST) : null;
                if (t != null && ar != null && ar.length() > 0) title = t + " · " + ar;
                else if (t != null) title = t.toString();
                break;
            }
        }
        boolean started = playing && (!musicPlaying || !title.equals(musicTitle));
        musicPlaying = playing;
        musicTitle = title;
        if (started && Prefs.act(prefs, Prefs.ACT_MUSIC)) {
            showEvent(DropView.Kind.MUSIC, title, MUSIC_PEEK_MS);
        } else {
            render();
        }
    }

    // ---- State ----

    /** Used by the settings screen to preview an activity. */
    void demo(DropView.Kind kind) {
        switch (kind) {
            case CHARGE: showEvent(kind, (level < 0 ? 62 : level) + "%", EVENT_MS); break;
            case LOW: showEvent(kind, LOW_LEVEL + "%", EVENT_MS); break;
            case MUSIC: showEvent(kind, "Odtwarzanie muzyki", MUSIC_PEEK_MS); break;
            default: break;
        }
    }

    private void showEvent(DropView.Kind kind, String text, long ms) {
        DropView.State s = new DropView.State();
        s.kind = kind;
        s.text = text;
        s.expanded = true;
        event = s;
        handler.removeCallbacks(endEvent);
        handler.postDelayed(endEvent, ms);
        render();
    }

    private void render() {
        if (view == null) return;
        DropView.State s;
        if (!Prefs.enabled(prefs)) {
            s = new DropView.State();
        } else if (event != null) {
            s = event.copy();
        } else if (musicPlaying && Prefs.act(prefs, Prefs.ACT_MUSIC)) {
            s = new DropView.State();
            s.kind = DropView.Kind.MUSIC;
            s.text = musicTitle;
            s.expanded = false;
        } else {
            s = new DropView.State();
        }
        s.scale = Prefs.scale(prefs);
        s.color = Prefs.color(prefs, s.kind);
        view.show(s);
    }
}
