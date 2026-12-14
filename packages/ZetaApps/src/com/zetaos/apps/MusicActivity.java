package com.zetaos.apps;

import android.Manifest;
import android.content.ContentUris;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Muzyka: the player ("Teraz gra"): cover, song, progress, previous, play and next. The library is one tap away. */
public class MusicActivity extends AppPage {
    /** Tests show a song instead of the music service: title, artist, progress 0..1. */
    static String[] demoSong;
    static float demoProgress;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView title, sub, t0, t1;
    private View fill;
    private ImageView play, cover;
    private long coverFor = -1;
    private final Runnable tick = new Runnable() {
        @Override public void run() { refresh(); ui.postDelayed(this, 500); }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (demoSong == null && !need(L.t("Zezwól na dostęp do muzyki", "Allow access to music"), Manifest.permission.READ_EXTERNAL_STORAGE)) return;
        if (demoSong == null && MusicService.queue.isEmpty()) loadQueue();
        // "< Biblioteka"
        LinearLayout back = new LinearLayout(this);
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setPadding(0, px(6), px(16), px(6));
        back.addView(glyph(R.drawable.g_back, GOLD), new LinearLayout.LayoutParams(px(22), px(22)));
        TextView bt = text(L.t("Biblioteka", "Library"), 16, GOLD, medium);
        bt.setPadding(px(4), 0, 0, 0);
        back.addView(bt);
        back.setOnClickListener(v -> startActivity(new Intent(this, MusicLibraryActivity.class)));
        root.addView(back, new LinearLayout.LayoutParams(-2, -2));
        Ux.title(this, L.t("Teraz gra", "Now playing"), null);
        // cover
        FrameLayout art = new FrameLayout(this);
        art.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR, new int[] {0xFFF0D79E, 0xFF1F1709}));
        ((android.graphics.drawable.GradientDrawable) art.getBackground()).setCornerRadius(px(34));
        art.setClipToOutline(true);
        art.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        art.addView(glyph(R.drawable.g_music, INK), new FrameLayout.LayoutParams(px(110), px(110), Gravity.CENTER));
        cover = new ImageView(this);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.addView(cover, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(px(300), px(300));
        al.gravity = Gravity.CENTER_HORIZONTAL;
        al.topMargin = px(12);
        root.addView(art, al);
        // title + artist
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.setPadding(px(8), 0, 0, 0);
        title = text(L.t("Nic nie gra", "Nothing playing"), 24, Color.WHITE, bold);
        sub = text(" ", 15, GRAY, body);
        tx.addView(title);
        tx.addView(sub);
        root.addView(tx, Ux.lp(this, -1, -2, 18));
        // progress
        FrameLayout bar = new FrameLayout(this);
        bar.setBackground(round(0x29FFFFFF, 3));
        fill = new View(this);
        fill.setBackground(goldGrad(3));
        bar.addView(fill, new FrameLayout.LayoutParams(0, -1));
        root.addView(bar, Ux.lp(this, -1, px(5), 12));
        LinearLayout times = new LinearLayout(this);
        t0 = text("0:00", 12, GRAY, body);
        t1 = text("0:00", 12, GRAY, body);
        times.addView(t0, new LinearLayout.LayoutParams(0, -2, 1f));
        times.addView(t1);
        root.addView(times, Ux.lp(this, -1, -2, 6));
        // controls
        LinearLayout ctl = new LinearLayout(this);
        ctl.setGravity(Gravity.CENTER_VERTICAL);
        ctl.setPadding(px(30), px(6), px(30), 0);
        ctl.addView(glyph(R.drawable.g_prev, Color.WHITE), icon(34, () -> send(MusicService.PREV)));
        ctl.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        FrameLayout big = Ux.bigGold(this, R.drawable.g_pause, 72, 34, () -> send(MusicService.TOGGLE));
        play = (ImageView) big.getChildAt(0);
        ctl.addView(big, new LinearLayout.LayoutParams(px(72), px(72)));
        ctl.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        ctl.addView(glyph(R.drawable.g_next, Color.WHITE), icon(34, () -> send(MusicService.NEXT)));
        root.addView(ctl, Ux.lp(this, -1, -2, 12));
        refresh();
    }

    private LinearLayout.LayoutParams icon(int dp, Runnable r) { return new LinearLayout.LayoutParams(px(dp), px(dp)); }

    private void send(String action) {
        if (demoSong != null) return;
        startForegroundService(new Intent(this, MusicService.class).setAction(action).putExtra("index", Math.max(0, MusicService.index)));
        ui.postDelayed(this::refresh, 400);
    }

    private void loadQueue() {
        try (Cursor c = getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, new String[] {MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST}, MediaStore.Audio.Media.IS_MUSIC + "!=0", null,
                MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC")) {
            while (c != null && c.moveToNext()) {
                MusicService.Track t = new MusicService.Track();
                t.id = c.getLong(0);
                t.title = c.getString(1);
                t.artist = c.getString(2) == null || "<unknown>".equals(c.getString(2)) ? "" : c.getString(2);
                MusicService.queue.add(t);
            }
        } catch (RuntimeException e) {
            fail("music", e);
        }
    }

    private static String mmss(int ms) { int s = ms / 1000; return (s / 60) + ":" + String.format(java.util.Locale.ROOT, "%02d", s % 60); }

    private void refresh() {
        if (title == null) return;
        MusicService.Track t = MusicService.current();
        int d = MusicService.duration(), p = MusicService.position();
        float frac = d > 0 ? p / (float) d : 0f;
        if (demoSong != null) {
            title.setText(demoSong[0]);
            sub.setText(demoSong[1]);
            frac = demoProgress;
            d = 221000;
            p = Math.round(d * frac);
        } else if (t != null) {
            title.setText(t.title);
            sub.setText(t.artist.isEmpty() ? " " : t.artist);
            if (coverFor != t.id) {
                coverFor = t.id;
                final long id = t.id;
                new Thread(() -> {
                    try {
                        Bitmap bm = getContentResolver().loadThumbnail(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id), new Size(600, 600), null);
                        runOnUiThread(() -> { if (!isDestroyed()) cover.setImageBitmap(bm); });
                    } catch (java.io.IOException | RuntimeException ignored) { runOnUiThread(() -> cover.setImageDrawable(null)); }
                }).start();
            }
        }
        t0.setText(mmss(p));
        t1.setText(mmss(d));
        ((View) fill.getParent()).post(() -> {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) fill.getLayoutParams();
            lp.width = Math.round(((View) fill.getParent()).getWidth() * frac0(demoSong != null ? demoProgress : (MusicService.duration() > 0 ? MusicService.position() / (float) MusicService.duration() : 0f)));
            fill.setLayoutParams(lp);
        });
        play.setImageResource(demoSong != null || MusicService.playing ? R.drawable.g_pause : R.drawable.g_play);
        play.getDrawable().mutate().setTint(INK);
    }

    private static float frac0(float f) { return Math.max(0f, Math.min(1f, f)); }

    @Override protected void onResume() { super.onResume(); ui.post(tick); }

    @Override protected void onPause() { ui.removeCallbacks(tick); super.onPause(); }
}
