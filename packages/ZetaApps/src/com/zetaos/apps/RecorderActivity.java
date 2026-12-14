package com.zetaos.apps;

import android.Manifest;
import android.content.pm.PackageManager;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.Locale;

/** Dyktafon: record a voice note, see the list, play or delete a recording. */
public class RecorderActivity extends ZetaPage {
    private MediaRecorder rec;
    private File current;
    private long startedAt;
    private MediaPlayer player;
    private String playing = "";
    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView timeView, stateView;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (rec != null && timeView != null) {
                timeView.setText(fmt(System.currentTimeMillis() - startedAt));
                ui.postDelayed(this, 250);
            }
        }
    };

    private File dir() {
        File d = new File(getExternalFilesDir(null), "Recordings");
        d.mkdirs();
        return d;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        build();
    }

    static String fmt(long ms) {
        long s = ms / 1000;
        return String.format(Locale.ROOT, "%02d:%02d", s / 60, s % 60);
    }

    private void build() {
        ui.removeCallbacks(tick);
        root.removeAllViews();
        header(null, L.t("Dyktafon", "Recorder"));
        TextView[] h = hero(R.drawable.g_info, rec != null ? fmt(System.currentTimeMillis() - startedAt) : "00:00",
                rec != null ? L.t("Nagrywam…", "Recording…") : L.t("Gotowy", "Ready"));
        timeView = h[0];
        stateView = h[1];
        LinearLayout g = group();
        linkRow(g, R.drawable.g_clock, rec != null ? L.t("Zatrzymaj nagrywanie", "Stop recording") : L.t("Nagraj", "Record"), null, null, true, this::toggle);
        File[] files = dir().listFiles((d, n) -> n.endsWith(".m4a"));
        if (files != null && files.length > 0) {
            Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
            section(L.t("Nagrania", "Recordings"));
            LinearLayout list = group();
            for (File f : files) {
                String when = new SimpleDateFormat("d.MM, HH:mm", Locale.getDefault()).format(new Date(f.lastModified()));
                boolean on = f.getName().equals(playing);
                LinearLayout r = row(list, R.drawable.g_info, f.getName().replace(".m4a", ""), when + " · " + (f.length() / 1024) + " kB", on);
                r.setOnClickListener(v -> play(f));
                r.setOnLongClickListener(v -> { f.delete(); build(); return true; });
            }
            note(L.t("Dotknij, żeby odtworzyć. Przytrzymaj, żeby usunąć.", "Tap to play. Hold to delete."));
        }
        if (rec != null) ui.post(tick);
    }

    private void toggle() {
        if (rec != null) { stop(); build(); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, 1);
            return;
        }
        try {
            if (player != null) { player.release(); player = null; playing = ""; }
            current = new File(dir(), new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(new Date()) + ".m4a");
            rec = new MediaRecorder();
            rec.setAudioSource(MediaRecorder.AudioSource.MIC);
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            rec.setAudioSamplingRate(44100);
            rec.setAudioEncodingBitRate(128000);
            rec.setOutputFile(current.getAbsolutePath());
            rec.prepare();
            rec.start();
            startedAt = System.currentTimeMillis();
        } catch (java.io.IOException | RuntimeException e) {
            fail("record", e);
            rec = null;
        }
        build();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) toggle();
    }

    private void stop() {
        if (rec == null) return;
        try { rec.stop(); } catch (RuntimeException e) { if (current != null) current.delete(); }
        rec.release();
        rec = null;
    }

    private void play(File f) {
        try {
            if (player != null) { player.release(); player = null; }
            if (f.getName().equals(playing)) { playing = ""; build(); return; }
            player = new MediaPlayer();
            player.setDataSource(f.getAbsolutePath());
            player.setOnCompletionListener(m -> { playing = ""; build(); });
            player.prepare();
            player.start();
            playing = f.getName();
        } catch (java.io.IOException | RuntimeException e) {
            fail("play", e);
            playing = "";
        }
        build();
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        stop();
        if (player != null) player.release();
        super.onDestroy();
    }
}
