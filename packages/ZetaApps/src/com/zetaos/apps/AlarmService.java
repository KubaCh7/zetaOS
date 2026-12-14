package com.zetaos.apps;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;

/** Rings: sound, vibration and a full-screen notification, until stopped or snoozed (or after ten minutes). */
public class AlarmService extends Service {
    static final String START = "com.zetaos.apps.alarm.START", STOP = "com.zetaos.apps.alarm.STOP", SNOOZE = "com.zetaos.apps.alarm.SNOOZE";
    static final int SNOOZE_MINUTES = 10;
    private static final String CHANNEL = "alarm";

    private MediaPlayer player;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable giveUp = this::finish;

    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        String a = i == null ? STOP : i.getAction();
        if (SNOOZE.equals(a)) {
            Alarms.snooze(this, SNOOZE_MINUTES);
            finish();
        } else if (START.equals(a)) {
            ring();
        } else {
            finish();
        }
        return START_NOT_STICKY;
    }

    private void ring() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CHANNEL, L.t("Alarmy", "Alarms"), NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null, null);
        nm.createNotificationChannel(ch);
        PendingIntent full = PendingIntent.getActivity(this, 1, new Intent(this, AlarmRingActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stop = PendingIntent.getService(this, 2, new Intent(this, AlarmService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent snooze = PendingIntent.getService(this, 3, new Intent(this, AlarmService.class).setAction(SNOOZE), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.g_clock).setContentTitle(L.t("Alarm", "Alarm"))
                .setContentText(java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(new java.util.Date()))
                .setCategory(Notification.CATEGORY_ALARM).setOngoing(true)
                .setFullScreenIntent(full, true).setContentIntent(full)
                .addAction(new Notification.Action.Builder(null, L.t("Odłóż", "Snooze"), snooze).build())
                .addAction(new Notification.Action.Builder(null, L.t("Wyłącz", "Stop"), stop).build())
                .build();
        startForeground(7, n);
        if (player == null) {
            try {
                Uri u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
                if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
                player = new MediaPlayer();
                player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
                player.setDataSource(this, u);
                player.setLooping(true);
                player.prepare();
                player.start();
            } catch (java.io.IOException | RuntimeException e) {
                android.util.Log.w("ZetaApps", "No alarm sound", e);
            }
            Vibrator v = getSystemService(Vibrator.class);
            if (v != null && v.hasVibrator()) v.vibrate(VibrationEffect.createWaveform(new long[] {0, 600, 500}, 0));
        }
        handler.removeCallbacks(giveUp);
        handler.postDelayed(giveUp, 10 * 60000L);
        startActivity(new Intent(this, AlarmRingActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private void finish() {
        handler.removeCallbacks(giveUp);
        if (player != null) {
            try { player.stop(); } catch (RuntimeException ignored) { }
            player.release();
            player = null;
        }
        Vibrator v = getSystemService(Vibrator.class);
        if (v != null) v.cancel();
        sendBroadcast(new Intent(AlarmRingActivity.CLOSE).setPackage(getPackageName()));
        stopForeground(true);
        stopSelf();
    }

    @Override public void onDestroy() { handler.removeCallbacks(giveUp); if (player != null) player.release(); super.onDestroy(); }

    @Override public IBinder onBind(Intent i) { return null; }
}
