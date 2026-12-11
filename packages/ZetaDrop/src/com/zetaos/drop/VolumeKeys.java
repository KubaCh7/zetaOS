package com.zetaos.drop;

import android.accessibilityservice.AccessibilityService;
import android.media.AudioManager;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Takes the volume keys, changes the volume without the old panel and shows the
 * level in the drop instead. With the drop or the volume activity off, the keys
 * go to the system as usual.
 */
public class VolumeKeys extends AccessibilityService {

    @Override
    protected boolean onKeyEvent(KeyEvent e) {
        int code = e.getKeyCode();
        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) return false;
        DropService drop = DropService.instance;
        if (drop == null || !drop.volumeInDrop()) return false;
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            AudioManager am = getSystemService(AudioManager.class);
            int stream = stream(am);
            int dir = code == KeyEvent.KEYCODE_VOLUME_UP
                    ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER;
            am.adjustStreamVolume(stream, dir, 0); // 0: no system volume panel
            int max = Math.max(1, am.getStreamMaxVolume(stream));
            boolean silent = stream == AudioManager.STREAM_RING
                    && am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL;
            float level = silent ? 0f : am.getStreamVolume(stream) / (float) max;
            drop.showVolume(level, silent && am.getRingerMode() == AudioManager.RINGER_MODE_VIBRATE);
        }
        return true;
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
