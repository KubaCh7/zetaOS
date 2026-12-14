package com.zetaos.apps;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentUris;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.IBinder;
import android.provider.MediaStore;
import java.util.ArrayList;
import java.util.List;

/** Plays the queue in the background, with a notification and buttons. The page reads its state from here. */
public class MusicService extends Service {
    static final class Track { long id; String title, artist; }
    static final List<Track> queue = new ArrayList<>();
    static int index = -1;
    static boolean playing;
    static MusicService instance;
    static final String PLAY = "com.zetaos.apps.music.PLAY", TOGGLE = "com.zetaos.apps.music.TOGGLE", NEXT = "com.zetaos.apps.music.NEXT",
            PREV = "com.zetaos.apps.music.PREV", STOP = "com.zetaos.apps.music.STOP";
    private MediaPlayer mp;

    static Track current() { return index >= 0 && index < queue.size() ? queue.get(index) : null; }

    @Override public void onCreate() { instance = this; }

    @Override
    public int onStartCommand(Intent i, int f, int id) {
        String a = i == null ? STOP : i.getAction();
        if (PLAY.equals(a)) start(i.getIntExtra("index", 0));
        else if (TOGGLE.equals(a)) toggle();
        else if (NEXT.equals(a)) start(index + 1);
        else if (PREV.equals(a)) start(index - 1);
        else stop();
        return START_NOT_STICKY;
    }

    private void start(int i) {
        if (queue.isEmpty()) { stop(); return; }
        index = (i + queue.size()) % queue.size();
        Track t = queue.get(index);
        try {
            if (mp != null) mp.release();
            mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            mp.setDataSource(this, ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, t.id));
            mp.setOnCompletionListener(m -> start(index + 1));
            mp.prepare();
            mp.start();
            playing = true;
            notifyNow();
        } catch (java.io.IOException | RuntimeException e) {
            android.util.Log.w("ZetaApps", "Cannot play", e);
            stop();
        }
    }

    private void toggle() {
        if (mp == null) { start(Math.max(0, index)); return; }
        if (mp.isPlaying()) { mp.pause(); playing = false; } else { mp.start(); playing = true; }
        notifyNow();
    }

    static int position() { return instance != null && instance.mp != null ? instance.mp.getCurrentPosition() : 0; }
    static int duration() { return instance != null && instance.mp != null ? instance.mp.getDuration() : 0; }

    private PendingIntent act(String a, int code) {
        return PendingIntent.getService(this, code, new Intent(this, MusicService.class).setAction(a), PendingIntent.FLAG_IMMUTABLE);
    }

    private void notifyNow() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("music", L.t("Muzyka", "Music"), NotificationManager.IMPORTANCE_LOW));
        Track t = current();
        Notification n = new Notification.Builder(this, "music").setSmallIcon(R.drawable.g_music)
                .setContentTitle(t == null ? "" : t.title).setContentText(t == null ? "" : t.artist)
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MusicActivity.class), PendingIntent.FLAG_IMMUTABLE))
                .addAction(new Notification.Action.Builder(null, "⏮", act(PREV, 1)).build())
                .addAction(new Notification.Action.Builder(null, playing ? "⏸" : "▶", act(TOGGLE, 2)).build())
                .addAction(new Notification.Action.Builder(null, "⏭", act(NEXT, 3)).build())
                .setStyle(new Notification.MediaStyle().setShowActionsInCompactView(0, 1, 2)).setOngoing(playing).build();
        startForeground(9, n);
        if (!playing) stopForeground(false);
    }

    private void stop() {
        if (mp != null) { mp.release(); mp = null; }
        playing = false;
        stopForeground(true);
        stopSelf();
    }

    @Override public void onDestroy() { instance = null; if (mp != null) mp.release(); }

    @Override public IBinder onBind(Intent i) { return null; }
}
