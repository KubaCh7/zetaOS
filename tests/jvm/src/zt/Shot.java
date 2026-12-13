package zt;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Looper;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import org.robolectric.Shadows;

/** Draws real zetaOS screens into PNG files on a PC, and measures them. */
public final class Shot {
    private Shot() {}

    public static final int GOLD = 0xFFF2D18F;

    /** Root of the repository (set by tests/jvm/run.sh). */
    public static File repo() { return new File(System.getProperty("zt.root", ".")); }

    public static File outDir() {
        File d = new File(System.getProperty("zt.out", "tests/out/render"));
        d.mkdirs();
        return d;
    }

    /**
     * Robolectric finishes animations in one step by default. With this they take their
     * real time, so a test can stop in the middle of one with {@link #advance}.
     */
    public static void realAnimations() {
        // Frames arrive only as the test clock moves, 16 ms apart.
        org.robolectric.shadows.ShadowChoreographer.setPaused(true);
        org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16));
        try {
            android.animation.ValueAnimator.class.getMethod("setDurationScale", float.class).invoke(null, 1f);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    public static float animationScale() {
        try {
            return (Float) android.animation.ValueAnimator.class.getMethod("getDurationScale").invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Lets worker threads finish, runs what they posted, and lets about 200 ms of frames pass. */
    public static void settle() {
        for (int i = 0; i < 12; i++) {
            try { Thread.sleep(25); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            // one frame of clock time each round, so layout passes and animations run too
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(17, TimeUnit.MILLISECONDS);
            drawWatched();
        }
    }

    /** Moves the clock forward: running animations advance by this much. */
    public static void advance(long ms) {
        // Frame by frame: one big jump would deliver a single frame.
        for (long t = 0; t < ms; t += 16) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Math.min(16, ms - t), TimeUnit.MILLISECONDS);
            drawWatched();
        }
    }

    private static final java.util.List<View> watched = new java.util.ArrayList<>();
    private static final android.graphics.Picture scratch = new android.graphics.Picture();

    /**
     * Controls that animate themselves from onDraw (the liquid switch, slider, segments)
     * only move when they are drawn. On a phone every frame draws them; here a watched
     * view is drawn once per frame of {@link #advance} and {@link #settle}.
     */
    public static void watch(View root) {
        if (!watched.contains(root)) watched.add(root);
    }

    public static void unwatchAll() { watched.clear(); }

    private static void drawWatched() {
        for (View v : watched) {
            if (v.getWidth() == 0 || v.getHeight() == 0) continue;
            Canvas c = scratch.beginRecording(v.getWidth(), v.getHeight());
            v.draw(c);
            scratch.endRecording();
        }
    }

    /** The zetaOS default wallpaper from the ROM overlay. */
    public static Bitmap wallpaper() {
        File f = new File(repo(), "overlay/frameworks/base/core/res/res/drawable-nodpi/default_wallpaper.png");
        Bitmap b = BitmapFactory.decodeFile(f.getPath());
        if (b == null) throw new IllegalStateException("No wallpaper at " + f);
        return b;
    }

    /** The activity as it would look on the phone: the wallpaper with the window on top. */
    public static Bitmap render(Activity a, Bitmap wallpaper) {
        View decor = a.getWindow().getDecorView();
        Bitmap out = Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        if (wallpaper != null) drawCover(c, wallpaper, out.getWidth(), out.getHeight());
        else c.drawColor(Color.WHITE); // makes a see-through panel easy to detect
        decor.draw(c);
        return out;
    }

    /** Just the wallpaper, as it sits behind every window. */
    public static Bitmap renderOverWallpaperOnly(Bitmap wallpaper, int w, int h) {
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        drawCover(new Canvas(out), wallpaper, w, h);
        return out;
    }

    /** The window drawn over a plain colour instead of the wallpaper. */
    public static Bitmap renderOver(Activity a, int color) {
        View decor = a.getWindow().getDecorView();
        Bitmap out = Bitmap.createBitmap(decor.getWidth(), decor.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(color);
        decor.draw(c);
        return out;
    }

    /** A single view on a plain background. */
    public static Bitmap render(View v, int background) {
        Bitmap out = Bitmap.createBitmap(Math.max(1, v.getWidth()), Math.max(1, v.getHeight()), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(background);
        v.draw(c);
        return out;
    }

    private static void drawCover(Canvas c, Bitmap b, int w, int h) {
        float s = Math.max(w / (float) b.getWidth(), h / (float) b.getHeight());
        int dw = Math.round(b.getWidth() * s), dh = Math.round(b.getHeight() * s);
        Rect dst = new Rect((w - dw) / 2, (h - dh) / 2, (w - dw) / 2 + dw, (h - dh) / 2 + dh);
        c.drawBitmap(b, null, dst, new Paint(Paint.FILTER_BITMAP_FLAG));
    }

    public static File save(Bitmap b, String name) {
        File f = new File(outDir(), name + ".png");
        try (FileOutputStream o = new FileOutputStream(f)) {
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return f;
    }

    public static double luma(int c) {
        return 0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c);
    }

    /** Mean brightness (0..255) of a region. */
    public static double mean(Bitmap b, int l, int t, int r, int bt) {
        double sum = 0;
        int n = 0;
        for (int y = Math.max(0, t); y < Math.min(b.getHeight(), bt); y += 2) {
            for (int x = Math.max(0, l); x < Math.min(b.getWidth(), r); x += 2) {
                sum += luma(b.getPixel(x, y));
                n++;
            }
        }
        return n == 0 ? 0 : sum / n;
    }

    /** How much detail a region has: standard deviation of its brightness. */
    public static double detail(Bitmap b, int l, int t, int r, int bt) {
        double m = mean(b, l, t, r, bt), sum = 0;
        int n = 0;
        for (int y = Math.max(0, t); y < Math.min(b.getHeight(), bt); y += 2) {
            for (int x = Math.max(0, l); x < Math.min(b.getWidth(), r); x += 2) {
                double d = luma(b.getPixel(x, y)) - m;
                sum += d * d;
                n++;
            }
        }
        return n == 0 ? 0 : Math.sqrt(sum / n);
    }

    /** Share of pixels (0..1) in a region that differ visibly between two pictures. */
    public static double changed(Bitmap a, Bitmap b, int l, int t, int r, int bt) {
        int n = 0, diff = 0;
        for (int y = Math.max(0, t); y < Math.min(a.getHeight(), bt); y++) {
            for (int x = Math.max(0, l); x < Math.min(a.getWidth(), r); x++) {
                if (Math.abs(luma(a.getPixel(x, y)) - luma(b.getPixel(x, y))) > 12) diff++;
                n++;
            }
        }
        return n == 0 ? 0 : diff / (double) n;
    }
}
