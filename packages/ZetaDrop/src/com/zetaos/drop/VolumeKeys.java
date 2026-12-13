package com.zetaos.drop;

import android.accessibilityservice.AccessibilityService;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Takes the volume keys, changes the volume without the old panel and shows the
 * level in the drop instead. With the drop or the volume activity off, the keys
 * go to the system as usual.
 */
public class VolumeKeys extends AccessibilityService {

    /** True while the system has this service connected. */
    static boolean connected;
    /** When a key last changed the volume here, so the drop is not shown twice for it. */
    static long lastKeyAt;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private int held;  // key code being held, 0 = none
    private int steps; // repeats done for this press
    /**
     * Our own repeat while a key is held. The key's release can get lost (pressing Power
     * resets Android's key filter and the release then goes to the system), so the repeat
     * never relies on it alone: it stops when the level no longer changes, when the screen
     * is off, when the drop is gone, and after 20 steps in any case.
     */
    private final Runnable repeat = new Runnable() {
        @Override public void run() {
            DropService drop = DropService.instance;
            android.os.PowerManager pm = getSystemService(android.os.PowerManager.class);
            if (held == 0 || drop == null || !drop.volumeInDrop() || ++steps > 20
                    || (pm != null && !pm.isInteractive()) || !step(held)) {
                stopRepeat();
                return;
            }
            handler.postDelayed(this, 70);
        }
    };

    @Override
    protected void onServiceConnected() {
        connected = true;
        BootReceiver.start(this); // the system holds us now, so the drop may start
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        connected = false;
        stopRepeat();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        connected = false;
        stopRepeat();
        super.onDestroy();
    }

    private void stopRepeat() {
        held = 0;
        handler.removeCallbacks(repeat);
    }

    @Override
    protected boolean onKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) return false;
        if (e.getAction() == KeyEvent.ACTION_UP) stopRepeat(); // before anything can return early
        DropService drop = DropService.instance;
        if (drop == null || !drop.volumeInDrop()) return false;
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
            step(code);
            // Taking the key away from the system also takes its auto-repeat: do our own.
            held = code;
            steps = 0;
            handler.removeCallbacks(repeat);
            handler.postDelayed(repeat, 400);
        }
        return true;
    }

    /** One step up or down. False when the level did not move (already at the end, or refused). */
    private boolean step(int code) {
        DropService drop = DropService.instance;
        if (drop == null) return false;
        AudioManager am = getSystemService(AudioManager.class);
        int stream = stream(am);
        int dir = code == KeyEvent.KEYCODE_VOLUME_UP ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER;
        int before = am.getStreamVolume(stream), modeBefore = am.getRingerMode();
        lastKeyAt = SystemClock.uptimeMillis();
        try {
            am.adjustStreamVolume(stream, dir, 0); // 0: no system volume panel
        } catch (SecurityException e) {
            return false; // Do Not Disturb does not let the ringer change
        }
        int max = Math.max(1, am.getStreamMaxVolume(stream));
        boolean silent = stream == AudioManager.STREAM_RING
                && am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL;
        float level = silent ? 0f : am.getStreamVolume(stream) / (float) max;
        drop.showVolume(level, silent && am.getRingerMode() == AudioManager.RINGER_MODE_VIBRATE, true);
        return am.getStreamVolume(stream) != before || am.getRingerMode() != modeBefore;
    }

    /** The stream the volume keys would change: call, media or ringer. */
    private int stream(AudioManager am) {
        int mode = am.getMode();
        if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION) {
            return AudioManager.STREAM_VOICE_CALL;
        }
        if (am.isMusicActive()) return AudioManager.STREAM_MUSIC;
        return AudioManager.STREAM_RING;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
    @Override public void onInterrupt() { }
}
