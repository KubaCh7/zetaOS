package com.zetaos.drop;

import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.util.DisplayMetrics;
import android.view.View;

/**
 * zetaOS "liquid glass": a blurred copy of the wallpaper behind everything, and panels
 * that are a thin milky fill, a sheen across the top and a bright rim that fades
 * around the edge, like light caught in the edge of a glass slab.
 */
final class Glass {
    private Glass() {}

    private static volatile Bitmap blurred; // screen-sized proportions, downscaled 8x
    private static int screenW, screenH;

    /** The wallpaper, blurred, in screen space. Null if it can't be read. */
    static synchronized Bitmap backdrop(Context c) {
        if (blurred != null) return blurred;
        try {
            DisplayMetrics dm = c.getResources().getDisplayMetrics();
            screenW = Math.min(dm.widthPixels, dm.heightPixels);
            screenH = Math.max(dm.widthPixels, dm.heightPixels);
            Drawable wp = WallpaperManager.getInstance(c).getDrawable();
            if (wp == null) return null;
            int w = Math.max(1, screenW / 8), h = Math.max(1, screenH / 8);
            Bitmap small = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(small);
            // Wallpaper is drawn centered and scaled to fill the screen, like the system does.
            int iw = Math.max(1, wp.getIntrinsicWidth()), ih = Math.max(1, wp.getIntrinsicHeight());
            float s = Math.max(w / (float) iw, h / (float) ih);
            int dw = Math.round(iw * s), dh = Math.round(ih * s);
            wp.setBounds((w - dw) / 2, (h - dh) / 2, (w - dw) / 2 + dw, (h - dh) / 2 + dh);
            wp.draw(cv);
            blur(small, 6);
            blur(small, 6);
            blurred = small;
        } catch (RuntimeException | OutOfMemoryError e) {
            blurred = null;
        }
        return blurred;
    }

    static synchronized void reset() { blurred = null; }

    /** The backdrop if it's ready, without loading it. */
    static Bitmap peek() { return blurred; }

    /** Full-screen page background: blurred wallpaper under a dark veil. */
    static Drawable page(Context c, int veil) {
        Bitmap b = backdrop(c);
        if (b == null) return new ColorDrawable(0xFF000000);
        BitmapDrawable bd = new BitmapDrawable(c.getResources(), b);
        bd.setFilterBitmap(true);
        return new LayerDrawable(new Drawable[] {bd, new ColorDrawable(veil)});
    }

    /** Asks SurfaceFlinger to blur whatever is behind this window (Android 11, hidden API). */
    static void blurBehind(View v, int radius) {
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
                // No blur on this build: the panel's own tint carries it.
            }
        });
    }

    /** Rounded glass panel. radii: tl, tr, br, bl in px. */
    static Panel panel(int tint, float tl, float tr, float br, float bl) {
        return new Panel(tint, new float[] {tl, tl, tr, tr, br, br, bl, bl}, null);
    }

    static Panel panel(int tint, float r) { return panel(tint, r, r, r, r); }

    /** A panel that shows the blurred wallpaper under the spot of the screen it sits on. */
    static Panel sampled(Context c, View host, int tint, float r) {
        return sampled(c, host, tint, r, r, r, r);
    }

    static Panel sampled(Context c, View host, int tint, float tl, float tr, float br, float bl) {
        Panel p = panel(tint, tl, tr, br, bl);
        p.host = host;
        p.ctx = c.getApplicationContext();
        return p;
    }

    static final class Panel extends Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint back = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final float[] radii;
        private final Path path = new Path(), inner = new Path();
        private final RectF r = new RectF();
        private final int[] loc = new int[2];
        private final Matrix m = new Matrix();
        View host;
        Context ctx;
        private BitmapShader shader;
        private Bitmap shaderOf;

        Panel(int tint, float[] radii, View host) {
            this.radii = radii;
            this.host = host;
            fill.setColor(tint);
            rim.setStyle(Paint.Style.STROKE);
        }

        void setTint2(int tint) { fill.setColor(tint); invalidateSelf(); }

        @Override
        protected void onBoundsChange(Rect b) {
            r.set(b);
            path.reset();
            path.addRoundRect(r, radii, Path.Direction.CW);
            float w = Math.max(1f, b.height() / 90f + 0.6f);
            rim.setStrokeWidth(w);
            RectF in = new RectF(r);
            in.inset(w / 2, w / 2);
            float[] ir = radii.clone();
            for (int i = 0; i < ir.length; i++) ir[i] = Math.max(0, ir[i] - w / 2);
            inner.reset();
            inner.addRoundRect(in, ir, Path.Direction.CW);
            sheen.setShader(new LinearGradient(0, b.top, 0, b.top + Math.min(b.height() * 0.55f, 260f),
                    0x24FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            rim.setShader(new LinearGradient(b.left, b.top, b.right * 0.6f, b.bottom,
                    new int[] {0x8CFFFFFF, 0x1AFFFFFF, 0x0DFFFFFF, 0x40FFFFFF},
                    new float[] {0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP));
        }

        @Override
        public void draw(Canvas c) {
            if (host != null && ctx != null) {
                Bitmap b = peek();
                if (b != null) {
                    if (shaderOf != b) {
                        shader = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                        shaderOf = b;
                        back.setShader(shader);
                    }
                    host.getLocationOnScreen(loc);
                    float k = screenW / (float) b.getWidth();
                    m.reset();
                    m.setScale(k, k);
                    m.postTranslate(-loc[0] + getBounds().left, -loc[1] + getBounds().top);
                    shader.setLocalMatrix(m);
                    c.drawPath(path, back);
                }
            }
            c.drawPath(path, fill);
            c.save();
            c.clipPath(path);
            c.drawRect(r, sheen);
            c.restore();
            c.drawPath(inner, rim);
        }

        @Override public void setAlpha(int a) { fill.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter cf) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }

        @Override
        public boolean getPadding(Rect padding) { return false; }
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
