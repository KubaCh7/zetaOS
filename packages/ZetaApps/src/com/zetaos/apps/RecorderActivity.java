package com.zetaos.apps;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Dyktafon: a big timer, a waveform that follows the voice, one round button, and the list of recordings. */
public class RecorderActivity extends AppPage {
    /** Tests show a recording in progress: seconds elapsed, and rows (title, sub). */
    static int demoSeconds = -1;
    static String[][] demoList;
    private MediaRecorder rec;
    private File current;
    private long startedAt;
    private MediaPlayer player;
    private String playing = "";
    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView timeView;
    private LinearLayout wave;
    private final List<Integer> levels = new ArrayList<>();
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (rec != null) {
                timeView.setText(fmt(System.currentTimeMillis() - startedAt));
                int a = 0;
                try { a = rec.getMaxAmplitude(); } catch (RuntimeException ignored) { }
                levels.add(Math.max(6, Math.min(64, (int) (a / 32768f * 120))));
                if (levels.size() > 24) levels.remove(0);
                bars();
                ui.postDelayed(this, 120);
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

    private void bars() {
        wave.removeAllViews();
        int n = 24;
        int[] rest = {10, 22, 38, 16, 46, 28, 60, 34, 18, 52, 30, 12, 42, 24, 56, 20, 34, 14, 26, 40, 18, 30, 12, 22};
        for (int i = 0; i < n; i++) {
            boolean gold = i < levels.size();
            int h = gold ? levels.get(i) : (demoSeconds >= 0 ? rest[i] : 10);
            View v = new View(this);
            v.setBackground(gold ? goldGrad(3) : round(0x38FFFFFF, 3));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(5), px(h));
            lp.leftMargin = i == 0 ? 0 : px(4);
            wave.addView(v, lp);
        }
    }

    private void build() {
        ui.removeCallbacks(tick);
        root.removeAllViews();
        boolean demo = demoSeconds >= 0;
        Ux.title(this, L.t("Dyktafon", "Recorder"), null);
        LinearLayout big = new LinearLayout(this);
        big.setOrientation(LinearLayout.VERTICAL);
        big.setGravity(Gravity.CENTER_HORIZONTAL);
        big.setPadding(0, px(22), 0, px(6));
        timeView = text(demo ? fmt(demoSeconds * 1000L) : rec != null ? fmt(System.currentTimeMillis() - startedAt) : "00:00", 64, Color.WHITE, bold);
        timeView.setGravity(Gravity.CENTER);
        big.addView(timeView, new LinearLayout.LayoutParams(-1, -2));
        TextView st = text(demo || rec != null ? L.t("Nagrywanie…", "Recording…") : L.t("Gotowy", "Ready"), 14, GOLD, medium);
        st.setGravity(Gravity.CENTER);
        big.addView(st, new LinearLayout.LayoutParams(-1, -2));
        root.addView(big, new LinearLayout.LayoutParams(-1, -2));
        wave = new LinearLayout(this);
        wave.setGravity(Gravity.CENTER);
        wave.setPadding(0, px(10), 0, px(10));
        root.addView(wave, new LinearLayout.LayoutParams(-1, px(84)));
        if (demo) { int[] d = {10, 22, 38, 16, 46, 28, 60, 34, 18, 52, 30, 12, 42, 24}; levels.clear(); for (int x : d) levels.add(x); }
        bars();
        // the round button
        FrameLayout ring = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable rg = new android.graphics.drawable.GradientDrawable();
        rg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        rg.setColor(0);
        rg.setStroke(px(3), GOLD);
        ring.setBackground(rg);
        boolean on = demo || rec != null;
        View in = new View(this);
        in.setBackground(goldGrad(on ? 10 : 28));
        int s = px(on ? 34 : 56);
        ring.addView(in, new FrameLayout.LayoutParams(s, s, Gravity.CENTER));
        ring.setOnClickListener(v -> toggle());
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(px(88), px(88));
        rl.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(ring, rl);
        // recordings
        Ux.label(this, L.t("Nagrania", "Recordings"));
        LinearLayout list = Ux.card(this);
        if (demoList != null) {
            for (String[] r : demoList) Ux.row(this, list, null, R.drawable.g_mic, r[0], r[1], null, false);
        } else {
            File[] files = dir().listFiles((d, n) -> n.endsWith(".m4a"));
            if (files == null || files.length == 0) Ux.row(this, list, null, R.drawable.g_mic, L.t("Brak nagrań", "No recordings"), null, null, false);
            else {
                Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
                for (File f : files) {
                    String when = new SimpleDateFormat("d.MM", Locale.getDefault()).format(new Date(f.lastModified())) + " · " + length(f);
                    LinearLayout r = Ux.row(this, list, null, R.drawable.g_mic, f.getName().replace(".m4a", ""), when, null, f.getName().equals(playing));
                    r.setOnClickListener(v -> play(f));
                    r.setOnLongClickListener(v -> { f.delete(); build(); return true; });
                }
            }
        }
        if (rec != null) ui.post(tick);
    }

    private static String length(File f) {
        try {
            MediaMetadataRetriever m = new MediaMetadataRetriever();
            m.setDataSource(f.getAbsolutePath());
            String d = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            m.release();
            return fmt(d == null ? 0 : Long.parseLong(d));
        } catch (RuntimeException e) {
            return "";
        }
    }

    private void toggle() {
        if (demoSeconds >= 0) return;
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
            levels.clear();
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
