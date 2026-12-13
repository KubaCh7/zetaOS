package com.zetaos.home;

import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.View;
import android.view.ViewParent;

/**
 * zetaOS "liquid glass": a blurred copy of the wallpaper behind everything, and panels
 * that are a thin milky fill, a sheen across the top and a hairline rim that is bright
 * at the top left and fades away, like light caught in the edge of a glass slab.
 *
 * This file is kept identical in ZetaHome and ZetaDrop (only the package line differs);
 * tests/static/check.py fails when the two copies drift apart.
 */
final class Glass {
    private Glass() {}

    private static final String TAG = "ZetaGlass";

    /**
     * Tag for a view that scrolls sideways inside a pager. Its own offset and the scroll
     * of its parent are ignored when a panel inside it looks up its place on the screen,
     * so the glass shows the same piece of wallpaper on every page and while swiping.
     */
    static final Object PAGE = new Object();

    /** Tests put a wallpaper here, so they do not need the real WallpaperManager. */
    static Bitmap testWallpaper;

    private static volatile Bitmap blurred;   // real screen proportions, downscaled 8x
    private static volatile Bitmap lite;      // lightly blurred, 1/4 scale: icon tiles keep the wallpaper's shapes
    private static volatile Bitmap paged;     // the same under a dark veil, opaque, for page backgrounds
    private static volatile int screenW, screenH;
    private static volatile long failedAt;
    private static final java.util.ArrayList<Runnable> waiting = new java.util.ArrayList<>();
    private static boolean loading, again; // guarded by waiting

    /** The wallpaper, blurred, in screen space. Loads it if needed: call off the main thread. */
    static Bitmap backdrop(Context c) {
        Bitmap b = blurred;
        return b != null ? b : reload(c);
    }

    /**
     * Reads and blurs the wallpaper again. The old copy stays in use until the new one is
     * ready, so nothing flashes. Null when the wallpaper cannot be read (no permission,
     * live wallpaper): panels then fall back to a solid fill.
     */
    static synchronized Bitmap reload(Context c) {
        Bitmap out = null, veiled = null, light = null;
        try {
            DisplayMetrics dm = new DisplayMetrics();
            Display d = c.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
            d.getRealMetrics(dm);
            int sw = Math.min(dm.widthPixels, dm.heightPixels);
            int sh = Math.max(dm.widthPixels, dm.heightPixels);
            Drawable wp = wallpaper(c);
            if (wp != null && sw > 0 && sh > 0) {
                int w = Math.max(1, sw / 8), h = Math.max(1, sh / 8);
                Bitmap small = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                Canvas cv = new Canvas(small);
                cv.drawColor(0xFF000000);
                // The wallpaper is drawn centered and scaled to fill the screen, like the system does.
                int iw = Math.max(1, wp.getIntrinsicWidth()), ih = Math.max(1, wp.getIntrinsicHeight());
                float s = Math.max(w / (float) iw, h / (float) ih);
                int dw = Math.round(iw * s), dh = Math.round(ih * s);
                wp.setBounds((w - dw) / 2, (h - dh) / 2, (w - dw) / 2 + dw, (h - dh) / 2 + dh);
                wp.draw(cv);
                int lw = Math.max(1, sw / 4), lh = Math.max(1, sh / 4);
                light = Bitmap.createBitmap(lw, lh, Bitmap.Config.ARGB_8888);
                Canvas lc = new Canvas(light);
                lc.drawColor(0xFF000000);
                float ls = Math.max(lw / (float) iw, lh / (float) ih);
                int ldw = Math.round(iw * ls), ldh = Math.round(ih * ls);
                wp.setBounds((lw - ldw) / 2, (lh - ldh) / 2, (lw - ldw) / 2 + ldw, (lh - ldh) / 2 + ldh);
                wp.draw(lc);
                blur(light, 2);
                light.setHasAlpha(false);
                // Our small copy is all we keep: let WallpaperManager free the full-size bitmap.
                if (testWallpaper == null) WallpaperManager.getInstance(c).forgetLoadedWallpaper();
                blur(small, 6);
                blur(small, 6);
                small.setHasAlpha(false);
                veiled = small.copy(Bitmap.Config.ARGB_8888, true);
                new Canvas(veiled).drawColor(0xA6000000); // dark enough for white text on any wallpaper
                veiled.setHasAlpha(false);
                screenW = sw;
                screenH = sh;
                out = small;
            }
        } catch (RuntimeException | OutOfMemoryError e) {
            Log.w(TAG, "Wallpaper not readable, glass falls back to a solid fill: " + e);
        }
        if (out == null) failedAt = System.currentTimeMillis();
        paged = veiled;
        lite = light;
        blurred = out;
        return out;
    }

    private static Drawable wallpaper(Context c) {
        if (testWallpaper != null) return new BitmapDrawable(c.getResources(), testWallpaper);
        WallpaperManager wm = WallpaperManager.getInstance(c);
        if (wm.getWallpaperInfo() != null) return null; // live wallpaper: nothing still to sample
        return wm.getDrawable();                        // SecurityException without permission
    }

    /** The backdrop if it is ready, without loading it. */
    static Bitmap peek() { return blurred; }

    /** True when a blurred wallpaper is available for the glass. */
    static boolean ready() { return blurred != null; }

    /**
     * Loads the backdrop on a worker thread and then runs {@code onMain} on the main thread.
     * With {@code force} the wallpaper is read again (it changed); otherwise a copy that is
     * already there is kept, and a failed read is not repeated for 30 seconds.
     */
    static void warm(Context c, boolean force, Runnable onMain) {
        final Context app = c.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        synchronized (waiting) {
            boolean settled = blurred != null || System.currentTimeMillis() - failedAt < 30000;
            if (!force && settled && !loading) {
                if (onMain != null) main.post(onMain);
                return;
            }
            if (onMain != null) waiting.add(onMain);
            if (loading) {
                if (force) again = true; // read once more when the running load is done
                return;
            }
            loading = true;
        }
        new Thread(() -> {
            for (;;) {
                try {
                    reload(app);
                } catch (Throwable t) {
                    Log.w(TAG, "Glass load failed: " + t);
                }
                synchronized (waiting) {
                    if (again) { again = false; continue; }
                    loading = false;
                    for (Runnable r : waiting) main.post(r);
                    waiting.clear();
                    return;
                }
            }
        }, "zeta-glass").start();
    }

    /**
     * Full-screen page background: the blurred wallpaper under a dark veil, as one opaque
     * layer. Never blocks: solid black until {@link #warm} has finished.
     */
    static Drawable page(Context c) {
        Bitmap b = paged;
        if (b == null) return new ColorDrawable(0xFF000000);
        BitmapDrawable bd = new BitmapDrawable(c.getResources(), b);
        bd.setFilterBitmap(true);
        return bd;
    }

    private static Boolean sfBlur;
    /** FALSE switches the system blur off (the tests compare both ways); null follows the build. */
    static Boolean sfBlurOverride;

    /** True when SurfaceFlinger can blur behind windows on this build (Android 11, opt-in). */
    static boolean sfBlur() {
        if (Boolean.FALSE.equals(sfBlurOverride)) return false;
        if (sfBlur == null) {
            boolean on = false;
            try {
                Class<?> sp = Class.forName("android.os.SystemProperties");
                java.lang.reflect.Method get = sp.getMethod("getBoolean", String.class, boolean.class);
                on = (Boolean) get.invoke(null, "ro.surface_flinger.supports_background_blur", false)
                        && !(Boolean) get.invoke(null, "persist.sys.sf.disable_blurs", false);
            } catch (Throwable ignored) { }
            sfBlur = on;
        }
        return sfBlur;
    }

    /**
     * Asks SurfaceFlinger to blur whatever is behind this window (Android 11, hidden API).
     * Returns false when the build has no blur, so the caller can use a sampled panel instead.
     */
    static boolean blurBehind(View v, int radius) {
        if (!sfBlur()) return false;
        v.post(() -> {
            try {
                Object vri = View.class.getMethod("getViewRootImpl").invoke(v);
                if (vri == null) return;
                Object sc = vri.getClass().getMethod("getSurfaceControl").invoke(vri);
                Class<?> scc = Class.forName("android.view.SurfaceControl");
                Class<?> tc = Class.forName("android.view.SurfaceControl$Transaction");
                Object t = tc.getConstructor().newInstance();
                tc.getMethod("setBackgroundBlurRadius", scc, int.class).invoke(t, sc, radius);
                tc.getMethod("apply").invoke(t);
            } catch (Throwable ignored) {
                // No blur after all: the panel's own tint carries it.
            }
        });
        return true;
    }

    /** Rounded glass panel. radii: tl, tr, br, bl in px. */
    static Panel panel(int tint, float tl, float tr, float br, float bl) {
        return new Panel(tint, new float[] {tl, tl, tr, tr, br, br, bl, bl});
    }

    static Panel panel(int tint, float r) { return panel(tint, r, r, r, r); }

    /** A panel that shows the blurred wallpaper under the spot of the screen it sits on. */
    static Panel sampled(Context c, View host, int tint, float r) {
        return sampled(c, host, tint, r, r, r, r);
    }

    static Panel sampled(Context c, View host, int tint, float tl, float tr, float br, float bl) {
        Panel p = panel(tint, tl, tr, br, bl);
        p.host = host;
        // A panel that only moves keeps its recorded picture; ask for a new one.
        host.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (l != ol || t != ot) v.invalidate();
        });
        return p;
    }

    /**
     * Where the view sits on the screen when nothing is animating: layout position only,
     * without translation, scale or the sideways scroll of a pager.
     */
    static void locate(View host, int[] out) {
        int x = 0, y = 0;
        View v = host;
        for (;;) {
            boolean page = v.getTag() == PAGE;
            if (!page) { x += v.getLeft(); y += v.getTop(); }
            ViewParent p = v.getParent();
            if (!(p instanceof View)) break;
            v = (View) p;
            if (!page) { x -= v.getScrollX(); y -= v.getScrollY(); }
        }
        v.getLocationOnScreen(out); // the window's root: where the window is on the screen
        out[0] += x - v.getLeft();
        out[1] += y - v.getTop();
    }

    static final class Panel extends Drawable {
        private static final int[] RIM = {0x73FFFFFF, 0x29FFFFFF, 0x0FFFFFFF};
        private static final float[] RIM_AT = {0f, 0.5f, 1f};

        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint back = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint plain = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] radii;
        private final float[] innerRadii = new float[8];
        private final Path path = new Path(), inner = new Path();
        private final RectF r = new RectF(), in = new RectF();
        private final int[] loc = new int[2];
        private final Matrix m = new Matrix();
        private final float dp;
        private int tint, alpha = 255;
        private int lastW = -1, lastH = -1, lastX = Integer.MIN_VALUE, lastY = Integer.MIN_VALUE;
        private float sheenH;
        View host;
        private BitmapShader shader;
        private Bitmap shaderOf;

        Panel(int tint, float[] radii) {
            this.radii = radii;
            this.tint = tint;
            dp = android.content.res.Resources.getSystem().getDisplayMetrics().density;
            fill.setColor(tint);
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(Math.max(1f, dp));
            sheen.setDither(true);
            rim.setDither(true);
            back.setDither(true);
        }

        void setTint2(int tint) {
            this.tint = tint;
            fill.setColor(tint);
            fill.setAlpha(Color.alpha(tint) * alpha / 255);
            invalidateSelf();
        }

        /** Fill used when this sampled panel has no wallpaper to show (0 = just the tint). */
        Panel solid(int color) {
            plain.setColor(color);
            return this;
        }

        @Override
        protected void onBoundsChange(Rect b) {
            r.set(b);
            path.rewind();
            path.addRoundRect(r, radii, Path.Direction.CW);
            float w = rim.getStrokeWidth();
            in.set(r);
            in.inset(w / 2, w / 2);
            for (int i = 0; i < 8; i++) innerRadii[i] = Math.max(0f, radii[i] - w / 2);
            inner.rewind();
            inner.addRoundRect(in, innerRadii, Path.Direction.CW);
            if (b.width() == lastW && b.height() == lastH) return;
            lastW = b.width();
            lastH = b.height();
            // Rim brightness: 45% at the top left, 25% at the top right, down to 6% further
            // down. t = 0.35 * x / width + y / fade, as one linear gradient.
            float fade = Math.min(Math.max(1, b.height()), 180 * dp);
            float ax = 0.35f / Math.max(1, b.width()), ay = 1f / fade, d = ax * ax + ay * ay;
            rim.setShader(new LinearGradient(b.left, b.top, b.left + ax / d, b.top + ay / d,
                    RIM, RIM_AT, Shader.TileMode.CLAMP));
            sheenH = Math.min(b.height() * 0.55f, 96 * dp);
            sheen.setShader(new LinearGradient(0, b.top, 0, b.top + sheenH,
                    0x24FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        }

        @Override
        public void draw(Canvas c) {
            if (host != null) {
                Bitmap b = blurred;
                if (b != null) {
                    locate(host, loc);
                    if (shaderOf != b) {
                        shader = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                        shaderOf = b;
                        back.setShader(shader);
                        lastX = Integer.MIN_VALUE;
                    }
                    if (loc[0] != lastX || loc[1] != lastY) {
                        lastX = loc[0];
                        lastY = loc[1];
                        m.setScale(screenW / (float) b.getWidth(), screenH / (float) b.getHeight());
                        m.postTranslate(-loc[0], -loc[1]);
                        shader.setLocalMatrix(m);
                    }
                    c.drawPath(path, back);
                } else if (plain.getColor() != 0) {
                    c.drawPath(path, plain);
                }
            }
            c.drawPath(path, fill);
            c.save();
            c.clipRect(r.left, r.top, r.right, r.top + sheenH);
            c.drawPath(path, sheen);
            c.restore();
            c.drawPath(inner, rim);
        }

        @Override
        public void getOutline(Outline o) {
            boolean same = true;
            for (int i = 1; i < 8; i++) if (radii[i] != radii[0]) same = false;
            if (same) o.setRoundRect(getBounds(), radii[0]);
            else o.setConvexPath(path);
        }

        @Override
        public void setAlpha(int a) {
            alpha = a;
            fill.setAlpha(Color.alpha(tint) * a / 255);
        }

        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

        @Override
        public boolean getPadding(Rect padding) { return false; }
    }

    /**
     * The blurred wallpaper behind a view, for things that are not panels (icon tiles).
     * Draws it into any shape given in the view's own coordinates.
     */
    static final class Frost {
        private final Paint back = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        {
            // backdrop-filter: saturate(1.3), as in the mockup
            android.graphics.ColorMatrix sat = new android.graphics.ColorMatrix();
            sat.setSaturation(1.3f);
            back.setColorFilter(new android.graphics.ColorMatrixColorFilter(sat));
        }
        private final Matrix m = new Matrix();
        private final int[] loc = new int[2];
        private BitmapShader shader;
        private Bitmap shaderOf;
        private int lastX = Integer.MIN_VALUE, lastY = Integer.MIN_VALUE;

        /** False when there is no wallpaper to show: the caller draws its plain look. */
        boolean draw(Canvas c, Path shape, View host) {
            Bitmap b = lite != null ? lite : blurred;
            if (b == null || host == null) return false;
            locate(host, loc);
            if (shaderOf != b) {
                shader = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                shaderOf = b;
                back.setShader(shader);
                lastX = Integer.MIN_VALUE;
            }
            if (loc[0] != lastX || loc[1] != lastY) {
                lastX = loc[0];
                lastY = loc[1];
                m.setScale(screenW / (float) b.getWidth(), screenH / (float) b.getHeight());
                m.postTranslate(-loc[0], -loc[1]);
                shader.setLocalMatrix(m);
            }
            c.drawPath(shape, back);
            return true;
        }
    }

    /**
     * Background of a quick settings tile: plain glass when off, and a gloss in the accent
     * that fades in when it is switched on.
     */
    static final class TileBg extends Drawable {
        private final Paint glass = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint accent = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimOff = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimOn = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF(), in = new RectF();
        private final float radius;
        private int a1 = 0xFFF0D79E, a2 = 0xFFA8844F;
        private float x, v, target; // 0 = off, 1 = on, moved by a small spring
        private long last;
        private boolean dirty = true;

        TileBg(float radius) {
            this.radius = radius;
            glass.setColor(0x1FFFFFFF);
            float w = Math.max(1f, android.content.res.Resources.getSystem().getDisplayMetrics().density);
            rimOff.setStyle(Paint.Style.STROKE);
            rimOff.setStrokeWidth(w);
            rimOn.setStyle(Paint.Style.STROKE);
            rimOn.setStrokeWidth(w);
        }

        /** Colours of the gloss (the system accent, light and dark end). */
        void setColors(int light, int dark) {
            if (light == a1 && dark == a2) return;
            a1 = light;
            a2 = dark;
            dirty = true;
            invalidateSelf();
        }

        boolean on() { return target > 0.5f; }

        void setOn(boolean on, boolean animate) {
            target = on ? 1f : 0f;
            if (!animate) { x = target; v = 0f; }
            last = 0;
            invalidateSelf();
        }

        @Override
        protected void onBoundsChange(Rect b) {
            r.set(b);
            float w = rimOff.getStrokeWidth() / 2f;
            in.set(r);
            in.inset(w, w);
            dirty = true;
        }

        private void shaders() {
            dirty = false;
            accent.setShader(new LinearGradient(r.left, r.top, r.right, r.top + r.height() * 0.6f, a1, a2, Shader.TileMode.CLAMP));
            sheen.setShader(new LinearGradient(0, r.top, 0, r.top + r.height() * 0.55f, 0x38FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            rimOff.setShader(new LinearGradient(0, r.top, 0, r.bottom, 0x73FFFFFF, 0x0FFFFFFF, Shader.TileMode.CLAMP));
            rimOn.setShader(new LinearGradient(0, r.top, 0, r.bottom, (a1 & 0x00FFFFFF) | 0xB3000000,
                    (a2 & 0x00FFFFFF) | 0x1A000000, Shader.TileMode.CLAMP));
        }

        @Override
        public void draw(Canvas c) {
            if (dirty) shaders();
            long now = android.view.animation.AnimationUtils.currentAnimationTimeMillis();
            float dt = last == 0 ? 1f / 60f : Math.max(0.001f, Math.min(1f / 30f, (now - last) / 1000f));
            last = now;
            boolean moving = x != target || v != 0f;
            if (moving) {
                float h = dt * 0.5f;
                for (int i = 0; i < 2; i++) {
                    v += (-260f * (x - target) - 26f * v) * h;
                    x += v * h;
                }
                if (Math.abs(x - target) < 0.002f && Math.abs(v) < 0.02f) { x = target; v = 0f; }
            }
            float a = x < 0f ? 0f : x > 1f ? 1f : x;
            c.drawRoundRect(r, radius, radius, glass);
            accent.setAlpha(Math.round(224 * a));
            c.drawRoundRect(r, radius, radius, accent);
            sheen.setAlpha(Math.round(255 * (0.4f + 0.6f * a)));
            c.drawRoundRect(r, radius, radius, sheen);
            rimOff.setAlpha(Math.round(255 * (1f - a)));
            c.drawRoundRect(in, radius, radius, rimOff);
            rimOn.setAlpha(Math.round(255 * a));
            c.drawRoundRect(in, radius, radius, rimOn);
            if (x != target || v != 0f) invalidateSelf();
            else last = 0;
        }

        @Override public void getOutline(Outline o) { o.setRoundRect(getBounds(), radius); }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Three-pass box blur in place (approximates a gaussian). */
    static void blur(Bitmap b, int radius) {
        int w = b.getWidth(), h = b.getHeight();
        int[] px = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        int[] tmp = new int[w * h];
        for (int pass = 0; pass < 3; pass++) {
            boxH(px, tmp, w, h, radius);
            boxV(tmp, px, w, h, radius);
        }
        b.setPixels(px, 0, w, 0, 0, w, h);
    }

    private static void boxH(int[] in, int[] out, int w, int h, int r) {
        float k = 1f / (r + r + 1);
        for (int y = 0; y < h; y++) {
            int row = y * w;
            int a = 0, rr = 0, g = 0, bb = 0;
            for (int i = -r; i <= r; i++) {
                int p = in[row + Math.min(w - 1, Math.max(0, i))];
                a += p >>> 24; rr += (p >> 16) & 255; g += (p >> 8) & 255; bb += p & 255;
            }
            for (int x = 0; x < w; x++) {
                out[row + x] = (Math.round(a * k) << 24) | (Math.round(rr * k) << 16) | (Math.round(g * k) << 8) | Math.round(bb * k);
                int p1 = in[row + Math.min(w - 1, x + r + 1)], p0 = in[row + Math.max(0, x - r)];
                a += (p1 >>> 24) - (p0 >>> 24);
                rr += ((p1 >> 16) & 255) - ((p0 >> 16) & 255);
                g += ((p1 >> 8) & 255) - ((p0 >> 8) & 255);
                bb += (p1 & 255) - (p0 & 255);
            }
        }
    }

    private static void boxV(int[] in, int[] out, int w, int h, int r) {
        float k = 1f / (r + r + 1);
        for (int x = 0; x < w; x++) {
            int a = 0, rr = 0, g = 0, bb = 0;
            for (int i = -r; i <= r; i++) {
                int p = in[Math.min(h - 1, Math.max(0, i)) * w + x];
                a += p >>> 24; rr += (p >> 16) & 255; g += (p >> 8) & 255; bb += p & 255;
            }
            for (int y = 0; y < h; y++) {
                out[y * w + x] = (Math.round(a * k) << 24) | (Math.round(rr * k) << 16) | (Math.round(g * k) << 8) | Math.round(bb * k);
                int p1 = in[Math.min(h - 1, y + r + 1) * w + x], p0 = in[Math.max(0, y - r) * w + x];
                a += (p1 >>> 24) - (p0 >>> 24);
                rr += ((p1 >> 16) & 255) - ((p0 >> 16) & 255);
                g += ((p1 >> 8) & 255) - ((p0 >> 8) & 255);
                bb += (p1 & 255) - (p0 & 255);
            }
        }
    }
}
