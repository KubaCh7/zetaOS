package com.zetaos.drop;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.media.AudioManager;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;

/** "Dźwięk", after Figma "System · 08": real volume sliders and sound switches. */
public class SoundActivity extends ZetaPage {

    private AudioManager am;
    private final int[] streams = {AudioManager.STREAM_MUSIC, AudioManager.STREAM_RING,
            AudioManager.STREAM_NOTIFICATION, AudioManager.STREAM_ALARM};
    private final Slider[] sliders = new Slider[4];
    private Toggle vibrate;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        am = getSystemService(AudioManager.class);
        header(L.t("Ustawienia", "Settings"), L.t("Dźwięk", "Sound"));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(glass(22));
        card.setPadding(px(16), px(6), px(16), px(18));
        root.addView(card, fill());
        String[] names = {L.t("Multimedia", "Media"), L.t("Dzwonek", "Ring"),
                L.t("Powiadomienia", "Notifications"), L.t("Alarm", "Alarm")};
        int[] icons = {R.drawable.g_music, R.drawable.g_phone, R.drawable.g_bell, R.drawable.g_alarm};
        // Lineage ties the notification volume to the ringer by default: one slider then.
        boolean linked = Settings.Secure.getInt(getContentResolver(), "volume_link_notification", 1) != 0;
        for (int i = 0; i < 4; i++) {
            final int stream = streams[i];
            Slider s = new Slider(this, icons[i], 0f);
            final int[] lastStep = {-1};
            s.setListener((v, done) -> {
                int step = Math.round(v * am.getStreamMaxVolume(stream));
                if (step == lastStep[0] && !done) return; // one call per real step, not per touch event
                lastStep[0] = step;
                try {
                    am.setStreamVolume(stream, step, done ? AudioManager.FLAG_PLAY_SOUND : 0);
                } catch (SecurityException e) {
                    // Do Not Disturb may block ringer changes: open its settings instead.
                    if (done) open("android.settings.ZEN_MODE_SETTINGS");
                }
            });
            sliders[i] = s;
            if (linked && stream == AudioManager.STREAM_NOTIFICATION) continue;
            TextView t = text(names[i], 15, Color.WHITE, medium);
            t.setPadding(px(4), px(14), 0, px(10));
            card.addView(t);
            card.addView(s, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(48)));
        }

        LinearLayout g = group();
        vibrate = toggleRow(g, R.drawable.g_vib, L.t("Tryb wibracji", "Vibrate mode"), null,
                am.getRingerMode() == AudioManager.RINGER_MODE_VIBRATE, on -> {
                    try {
                        am.setRingerMode(on ? AudioManager.RINGER_MODE_VIBRATE : AudioManager.RINGER_MODE_NORMAL);
                    } catch (SecurityException e) {
                        open("android.settings.ZEN_MODE_SETTINGS");
                    }
                    refresh();
                });
        linkRow(g, R.drawable.g_moon, L.t("Nie przeszkadzać", "Do not disturb"), null, null, false,
                () -> open("android.settings.ZEN_MODE_SETTINGS"));

        g = group();
        final TextView ring = linkRow(g, R.drawable.g_phone, L.t("Dzwonek telefonu", "Phone ringtone"), null,
                "", false, () -> pick(RingtoneManager.TYPE_RINGTONE, 1));
        final TextView note = linkRow(g, R.drawable.g_bell, L.t("Dźwięk powiadomień", "Notification sound"), null,
                "", false, () -> pick(RingtoneManager.TYPE_NOTIFICATION, 2));
        // The names come from a content provider: read them off the main thread.
        new Thread(() -> {
            final String a = ringtoneName(RingtoneManager.TYPE_RINGTONE);
            final String b = ringtoneName(RingtoneManager.TYPE_NOTIFICATION);
            runOnUiThread(() -> { if (!isDestroyed()) { ring.setText(a); note.setText(b); } });
        }, "zeta-ringtones").start();
        boolean touch = Settings.System.getInt(getContentResolver(), Settings.System.SOUND_EFFECTS_ENABLED, 1) != 0;
        toggleRow(g, R.drawable.g_speaker, L.t("Dźwięki dotyku", "Touch sounds"), null, touch, on -> {
            try {
                Settings.System.putInt(getContentResolver(), Settings.System.SOUND_EFFECTS_ENABLED, on ? 1 : 0);
                if (on) am.loadSoundEffects(); else am.unloadSoundEffects();
            } catch (SecurityException ignored) { }
        });
        linkRow(g, R.drawable.g_gear, L.t("Więcej ustawień dźwięku", "More sound settings"), null, null, false,
                () -> open(Settings.ACTION_SOUND_SETTINGS));
    }

    private final BroadcastReceiver volumes = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { refresh(); }
    };

    @Override
    protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter("android.media.VOLUME_CHANGED_ACTION");
        f.addAction(AudioManager.RINGER_MODE_CHANGED_ACTION);
        registerReceiver(volumes, f);
        refresh();
    }

    @Override
    protected void onPause() {
        unregisterReceiver(volumes);
        super.onPause();
    }

    private void refresh() {
        for (int i = 0; i < 4; i++) {
            int max = Math.max(1, am.getStreamMaxVolume(streams[i]));
            sliders[i].setValue(am.getStreamVolume(streams[i]) / (float) max);
        }
        vibrate.set(am.getRingerMode() == AudioManager.RINGER_MODE_VIBRATE);
    }

    private String ringtoneName(int type) {
        try {
            Uri u = RingtoneManager.getActualDefaultRingtoneUri(this, type);
            if (u == null) return L.t("Brak", "None");
            String t = RingtoneManager.getRingtone(this, u).getTitle(this);
            return t.length() > 14 ? t.substring(0, 13) + "…" : t;
        } catch (RuntimeException e) {
            return "";
        }
    }

    private void pick(int type, int req) {
        Intent i = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, type)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                        RingtoneManager.getActualDefaultRingtoneUri(this, type));
        try { startActivityForResult(i, req); } catch (RuntimeException e) { open(Settings.ACTION_SOUND_SETTINGS); }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (res != RESULT_OK || data == null) return;
        Uri u = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
        int type = req == 1 ? RingtoneManager.TYPE_RINGTONE : RingtoneManager.TYPE_NOTIFICATION;
        try { RingtoneManager.setActualDefaultRingtoneUri(this, type, u); } catch (SecurityException ignored) { }
        recreate();
    }
}
