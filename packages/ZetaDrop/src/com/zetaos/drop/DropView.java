package com.zetaos.drop;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.animation.OvershootInterpolator;

/**
 * The drop, drawn after the zetaOS Figma designs ("Kropla 01-10").
 *
 * The black liquid is a set of simple blobs (an anchor at the top edge, necks
 * and bodies) that are blurred together and then cut at half alpha. That
 * "gooey" pass makes the blobs merge, stretch and snap apart like a liquid.
 * All geometry is in design units: the Figma frames are 480 wide.
 */
public class DropView extends View {

    enum Kind { NONE, REST, MUSIC, MUSIC_CARD, CHARGE, LOW, TIMER, NOTIFICATION, CALL, UNLOCK, TWO, VOLUME, LOCKED }

    /** Everything the drop can show. */
    static final class State {
        Kind kind = Kind.NONE;
        String title = "";
        String subtitle = "";
        String time = "";
        float progress;          // music position or timer remaining, 0..1
        float level;             // battery level, 0..1
        Bitmap cover;            // album art
        Drawable icon;           // app icon for notifications
        String initials = "";
        Palette palette = Palette.GOLD;
        float scale = 1f;

        State copy() {
            State s = new State();
            s.kind = kind; s.title = title; s.subtitle = subtitle; s.time = time;
            s.progress = progress; s.level = level; s.cover = cover; s.icon = icon;
            s.initials = initials; s.palette = palette; s.scale = scale;
            return s;
        }
    }

    /**
     * Colors of one Figma row: "Złota kropla", "Czarna kropla" or "Kolorowa kropla".
     * Pairs are horizontal gradients, left to right.
     */
    static final class Palette {
        int bars, ring, progress, padlock, twoTime;
        int[] cover, avatar, notif, charge, answer;
        int coverBars, initials, notifGlyph, chargeText;
        int declineBg, declineRing, declineIcon, answerIcon;

        private static final int G = 0xFFF2D18F;              // flat gold
        private static final int[] GRAD = {0xFFF0D79E, 0xFFA8844F};
        private static final int INK = 0xFF1F170A;            // dark text on gold
        private static final int RED = 0xFFFF453A, GREEN = 0xFF33D64A;

        static final Palette GOLD = new Palette(), BLACK = new Palette(), COLOR = new Palette();
        static {
            for (Palette p : new Palette[] {GOLD, BLACK}) {
                p.bars = G; p.ring = G; p.progress = G;
                p.cover = GRAD; p.coverBars = INK;
                p.avatar = GRAD; p.initials = INK;
                p.notif = GRAD; p.notifGlyph = INK;
                p.charge = GRAD; p.chargeText = INK;
            }
            GOLD.padlock = G; GOLD.twoTime = G;
            GOLD.declineBg = 0xFF3A2C16; GOLD.declineRing = 0xFFA88F5F; GOLD.declineIcon = G;
            GOLD.answer = GRAD; GOLD.answerIcon = 0xFF1E160A;

            BLACK.padlock = 0xFFFFFFFF; BLACK.twoTime = 0xFFFFFFFF;
            BLACK.declineBg = RED; BLACK.declineIcon = 0xFFFFFFFF;
            BLACK.answer = new int[] {GREEN, GREEN}; BLACK.answerIcon = 0xFFFFFFFF;

            COLOR.bars = 0xFFFFFFFF; COLOR.ring = 0xFFFF9F0A; COLOR.progress = 0xFFFFFFFF;
            COLOR.cover = new int[] {0xFFE93C72, 0xFF7457D4}; COLOR.coverBars = 0xFFFFFFFF;
            COLOR.avatar = new int[] {0xFF9A9A9E, 0xFF6C6C70}; COLOR.initials = 0xFFFFFFFF;
            COLOR.notif = new int[] {0xFF4FBFFB, 0xFF158DFF}; COLOR.notifGlyph = 0xFFFFFFFF;
            COLOR.charge = new int[] {0xFF30D158, 0xFF30D158}; COLOR.chargeText = 0xFF000000;
            COLOR.padlock = 0xFF30D158; COLOR.twoTime = 0xFFFF9F0A;
            COLOR.declineBg = RED; COLOR.declineIcon = 0xFFFFFFFF;
            COLOR.answer = new int[] {GREEN, GREEN}; COLOR.answerIcon = 0xFFFFFFFF;
        }

        /** "Własny": the gold row recolored with one chosen color. */
        static Palette custom(int c) {
            Palette p = new Palette();
            int light = mix(c, 0xFFFFFFFF, 0.28f), dark = mix(c, 0xFF000000, 0.32f);
            int[] g = {light, dark};
            int ink = mix(c, 0xFF000000, 0.86f);
            p.bars = c; p.ring = c; p.progress = c; p.padlock = c; p.twoTime = c;
            p.cover = g; p.coverBars = ink; p.avatar = g; p.initials = ink;
            p.notif = g; p.notifGlyph = ink; p.charge = g; p.chargeText = ink;
            p.declineBg = mix(c, 0xFF000000, 0.75f); p.declineRing = dark; p.declineIcon = c;
            p.answer = g; p.answerIcon = ink;
            return p;
        }

        static int mix(int a, int b, float t) {
            int r = Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
            int g = Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
            int bl = Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
            return 0xFF000000 | (r << 16) | (g << 8) | bl;
        }

        static Palette of(String mode) {
            if ("color".equals(mode)) return COLOR;
            if ("black".equals(mode)) return BLACK;
            return GOLD;
        }
    }

    /** Liquid geometry: top anchor, two necks, two bodies (design units). */
    static final class Shape {
        float arx, ary;                       // anchor half-width / half-height at the top edge
        float n1x, n1w, n1b, n2x, n2w, n2b;   // necks: center x, width, bottom y
        float[] b1 = new float[5], b2 = new float[5]; // bodies: l, t, r, b, radius

        static Shape of(Kind k) {
            Shape s = new Shape();
            switch (k) {
                case NONE:
                    break;
                case REST:
                    s.anchor(55, 11);
                    break;
                case MUSIC:
                    s.anchor(70, 14); s.neck1(240, 22, 70); s.body1(circle(240, 78, 22));
                    break;
                case UNLOCK: case LOCKED:
                    s.anchor(60, 12); s.body1(circle(240, 61, 29));
                    break;
                case MUSIC_CARD:
                    s.anchor(70, 18); s.neck1(240, 70, 40); s.body1(new float[] {25, 24, 455, 148, 38});
                    break;
                case CALL:
                    s.anchor(70, 18); s.neck1(240, 70, 40); s.body1(new float[] {25, 24, 455, 128, 40});
                    break;
                case NOTIFICATION:
                    s.anchor(70, 18); s.neck1(240, 70, 40); s.body1(new float[] {25, 24, 455, 122, 36});
                    break;
                case CHARGE: case LOW: case TIMER:
                    s.anchor(80, 16); s.neck1(240, 26, 80); s.body1(circle(240, 104, 40));
                    break;
                case VOLUME:
                    // Not in Figma: a short pill that drips from the top, in the same liquid.
                    s.anchor(70, 14); s.neck1(240, 40, 34); s.body1(new float[] {140, 24, 340, 72, 24});
                    break;
                case TWO:
                    s.anchor(114, 16);
                    s.neck1(186, 22, 60); s.body1(circle(186, 74, 26));
                    s.neck2(294, 22, 60); s.body2(circle(294, 74, 26));
                    break;
            }
            // A missing second body sits inside the first, so it grows out of it.
            if (s.b2[2] - s.b2[0] <= 0) {
                if (s.b1[2] - s.b1[0] > 0) {
                    float cx = (s.b1[0] + s.b1[2]) / 2f, cy = (s.b1[1] + s.b1[3]) / 2f;
                    s.b2 = new float[] {cx, cy, cx, cy, 0};
                } else {
                    s.b2 = new float[] {240, 0, 240, 0, 0};
                }
            }
            if (s.b1[2] - s.b1[0] <= 0) s.b1 = new float[] {240, 0, 240, 0, 0};
            if (s.n2w <= 0) { s.n2x = s.n1w > 0 ? s.n1x : 240; s.n2b = s.n1b; }
            if (s.n1w <= 0) { s.n1x = 240; }
            return s;
        }

        private void anchor(float rx, float ry) { arx = rx; ary = ry; }
        private void neck1(float x, float w, float b) { n1x = x; n1w = w; n1b = b; }
        private void neck2(float x, float w, float b) { n2x = x; n2w = w; n2b = b; }
        private void body1(float[] r) { b1 = r; }
        private void body2(float[] r) { b2 = r; }

        private static float[] circle(float cx, float cy, float r) {
            return new float[] {cx - r, cy - r, cx + r, cy + r, r};
        }

        static Shape lerp(Shape a, Shape b, float t) {
            Shape s = new Shape();
            s.arx = mix(a.arx, b.arx, t); s.ary = mix(a.ary, b.ary, t);
            s.n1x = mix(a.n1x, b.n1x, t); s.n1w = mix(a.n1w, b.n1w, t); s.n1b = mix(a.n1b, b.n1b, t);
            s.n2x = mix(a.n2x, b.n2x, t); s.n2w = mix(a.n2w, b.n2w, t); s.n2b = mix(a.n2b, b.n2b, t);
            for (int i = 0; i < 5; i++) {
                s.b1[i] = mix(a.b1[i], b.b1[i], t);
                s.b2[i] = mix(a.b2[i], b.b2[i], t);
            }
            return s;
        }

        private static float mix(float a, float b, float t) { return a + (b - a) * t; }
    }

    private static final float DESIGN_W = 480f;
    private static final float BLUR = 9f;        // design units
    private static final float DOWNSAMPLE = 0.5f;

    private final Paint blob = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gooey = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF r = new RectF();
    private final Typeface semi, bold, regular;

    private State shown = new State();
    private Shape from = Shape.of(Kind.NONE), to = from, cur = from;
    private float contentAlpha;
    private ValueAnimator morph, fade, levelAnim, pulseAnim;
    /** Volume bar as drawn, eased toward the real level; pulse squishes the pill. */
    private float volShown, pulse, pulseSize;
    private static final android.view.animation.Interpolator EASE =
            new android.view.animation.PathInterpolator(0.2f, 0.9f, 0.1f, 1f);

    /** Animation feel from the settings: 0 springy, 1 smooth, 2 fast. */
    private int feel;
    void setFeel(int f) { feel = f; }

    private Bitmap mask;
    private Canvas maskCanvas;
    private boolean maskDirty = true;
    private float maskBlurPx = -1;

    // Nothing below is created while drawing: the drop redraws up to 60 times a second.
    private static final float[] BARS_SMALL = {8, 16, 11, 14}, BARS_TWO = {10, 20, 14, 17}, BARS_COVER = {15, 30, 21, 26};
    private final float[] pulsed = new float[5];
    private final float shortSide;
    private Shader gradient;
    private int gradA, gradB;
    private float gradL = Float.NaN, gradR = Float.NaN;
    /** Texts cut to fit, remembered until the text, its size or its room changes. */
    private final String[] fitIn = new String[6];
    private final CharSequence[] fitOut = new CharSequence[6];
    private final float[] fitKey = new float[12];
    private int fitNext;

    public DropView(Context c) {
        super(c);
        Typeface head = Typeface.create("zeta-headline", Typeface.NORMAL);
        Typeface body = Typeface.create("zeta-body", Typeface.NORMAL);
        semi = Typeface.create(body, 600, false);
        bold = Typeface.create(head, 700, false);
        regular = body;
        ColorMatrix m = new ColorMatrix(new float[] {
                1, 0, 0, 0, 0,
                0, 1, 0, 0, 0,
                0, 0, 1, 0, 0,
                0, 0, 0, 18, -8.5f * 255});
        gooey.setColorFilter(new ColorMatrixColorFilter(m));
        gooey.setColor(0xFF000000);
        blob.setColor(0xFF000000);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
        shortSide = Math.min(dm.widthPixels, dm.heightPixels);
    }

    // ------------------------------------------------------------ animation

    void show(State next) {
        final State target = next.copy();
        boolean sameLook = target.kind == shown.kind;
        if (sameLook) {
            boolean vol = target.kind == Kind.VOLUME && target.level != shown.level;
            shown = target; // live update: progress, level, time, title
            if (vol) { animateLevel(0); squish(target.level <= 0f || target.level >= 1f); }
            invalidate();
            return;
        }
        if (target.kind == Kind.VOLUME) volShown = 0f;
        if (contentAlpha > 0f) fadeTo(0f, 110, () -> morphTo(target));
        else morphTo(target);
    }

    /** Area the user may touch, in view px, or null when the drop takes no touches. */
    RectF touchArea() {
        if (contentAlpha < 0.5f) return null;
        switch (shown.kind) {
            case MUSIC_CARD: case CALL: case NOTIFICATION: {
                float[] b = to.b1;
                return new RectF(x(b[0]), y(b[1]), x(b[2]), y(b[3]));
            }
            default: return null;
        }
    }

    /** Which call button was hit: -1 decline, 1 answer, 0 neither. */
    int callButtonAt(float px, float py) {
        if (shown.kind != Kind.CALL) return 0;
        if (Math.hypot(px - x(349), py - y(76)) < u(30)) return -1;
        if (Math.hypot(px - x(413), py - y(76)) < u(30)) return 1;
        return 0;
    }

    Kind kind() { return shown.kind; }

    private void morphTo(State target) {
        shown = target;
        from = cur;
        to = Shape.of(target.kind);
        if (morph != null) morph.cancel();
        morph = ValueAnimator.ofFloat(0f, 1f);
        boolean card = target.kind == Kind.MUSIC_CARD || target.kind == Kind.CALL
                || target.kind == Kind.NOTIFICATION;
        long ms = card ? 620 : 560;
        float bounce = card ? 0.9f : 1.4f;
        if (feel == 1) { ms += 80; bounce *= 0.25f; }
        if (feel == 2) { ms = ms * 6 / 10; bounce *= 0.6f; }
        morph.setDuration(ms);
        morph.setInterpolator(new OvershootInterpolator(bounce));
        morph.addUpdateListener(a -> {
            cur = Shape.lerp(from, to, (float) a.getAnimatedValue());
            maskDirty = true;
            invalidate();
        });
        morph.addListener(new End(() -> {
            if (shown.kind != Kind.NONE && shown.kind != Kind.REST) fadeTo(1f, 200, null);
            if (shown.kind == Kind.VOLUME) animateLevel(40);
        }));
        morph.start();
    }

    private void fadeTo(float target, long ms, Runnable end) {
        if (fade != null) fade.cancel();
        fade = ValueAnimator.ofFloat(contentAlpha, target);
        fade.setDuration(ms);
        fade.addUpdateListener(a -> { contentAlpha = (float) a.getAnimatedValue(); invalidate(); });
        if (end != null) fade.addListener(new End(end));
        fade.start();
    }

    /** Eases the drawn volume bar to the real level. */
    private void animateLevel(long delay) {
        if (levelAnim != null) levelAnim.cancel();
        levelAnim = ValueAnimator.ofFloat(volShown, Math.max(0f, Math.min(1f, shown.level)));
        levelAnim.setStartDelay(delay);
        levelAnim.setDuration(feel == 2 ? 140 : 260);
        levelAnim.setInterpolator(EASE);
        levelAnim.addUpdateListener(a -> { volShown = (float) a.getAnimatedValue(); invalidate(); });
        levelAnim.start();
    }

    /** A short rubbery stretch of the pill on every step, bigger at 0 and at max. */
    private void squish(boolean edge) {
        if (feel == 2) return;
        if (pulseAnim != null) pulseAnim.cancel();
        pulseSize = edge ? 9f : 4f;
        pulseAnim = ValueAnimator.ofFloat(0f, 1f);
        pulseAnim.setDuration(edge ? 380 : 260);
        pulseAnim.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            // up fast, settle with one small wobble
            pulse = (float) (Math.sin(t * Math.PI) * (1 - t * 0.35f)
                    - (feel == 0 ? 0.25f * Math.sin(t * 2 * Math.PI) * t : 0));
            maskDirty = true;
            invalidate();
        });
        pulseAnim.addListener(new End(() -> { pulse = 0f; maskDirty = true; invalidate(); }));
        pulseAnim.start();
    }

    /** Runs an action when an animation ends, unless it was cancelled. */
    private static final class End extends android.animation.AnimatorListenerAdapter {
        private final Runnable action;
        private boolean cancelled;
        End(Runnable action) { this.action = action; }
        @Override public void onAnimationCancel(android.animation.Animator a) { cancelled = true; }
        @Override public void onAnimationEnd(android.animation.Animator a) { if (!cancelled) action.run(); }
    }

    // ---------------------------------------------------------- coordinates

    /** Device px per design unit. Cards never grow past the screen. */
    private float unit() {
        boolean card = shown.kind == Kind.MUSIC_CARD || shown.kind == Kind.CALL
                || shown.kind == Kind.NOTIFICATION;
        float s = card ? Math.min(1f, shown.scale) : shown.scale;
        // Sized by the short side of the screen, so the drop is not twice as big in landscape.
        return Math.min(getWidth(), shortSide) / DESIGN_W * s;
    }

    private float u(float v) { return v * unit(); }
    private float x(float v) { return getWidth() / 2f + (v - 240f) * unit(); }
    private float y(float v) { return v * unit(); }

    // --------------------------------------------------------------- drawing

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        mask = null;
        maskDirty = true;
    }

    @Override
    protected void onDraw(Canvas c) {
        if (getWidth() == 0) return;
        drawLiquid(c);
        if (contentAlpha > 0f) drawContent(c);
    }

    private void drawLiquid(Canvas c) {
        int mw = Math.max(1, Math.round(getWidth() * DOWNSAMPLE));
        int mh = Math.max(1, Math.round(getHeight() * DOWNSAMPLE));
        if (mask == null || mask.getWidth() != mw || mask.getHeight() != mh) {
            mask = Bitmap.createBitmap(mw, mh, Bitmap.Config.ALPHA_8);
            maskCanvas = new Canvas(mask);
            maskDirty = true;
        }
        float blurPx = Math.max(1f, u(BLUR) * DOWNSAMPLE);
        if (blurPx != maskBlurPx) {
            blob.setMaskFilter(new BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL));
            maskBlurPx = blurPx;
            maskDirty = true;
        }
        if (maskDirty) {
            maskCanvas.drawColor(0, PorterDuff.Mode.CLEAR);
            maskCanvas.save();
            maskCanvas.scale(DOWNSAMPLE, DOWNSAMPLE);
            Shape s = cur;
            if (s.arx > 0.5f) {
                r.set(x(240 - s.arx), y(-s.ary), x(240 + s.arx), y(s.ary));
                maskCanvas.drawOval(r, blob);
            }
            neck(s.n1x, s.n1w, s.n1b);
            neck(s.n2x, s.n2w, s.n2b);
            if (pulse != 0f && shown.kind == Kind.VOLUME) {
                float[] b = pulsed;
                System.arraycopy(s.b1, 0, b, 0, 5);
                float dx = pulse * pulseSize, dy = pulse * pulseSize * 0.25f;
                b[0] -= dx; b[2] += dx; b[1] -= dy; b[3] += dy;
                body(b);
            } else body(s.b1);
            body(s.b2);
            maskCanvas.restore();
            maskDirty = false;
        }
        c.save();
        c.scale(1f / DOWNSAMPLE, 1f / DOWNSAMPLE);
        c.drawBitmap(mask, 0, 0, gooey);
        c.restore();
    }

    private void neck(float cx, float w, float bottom) {
        if (w < 0.5f || bottom < 1f) return;
        r.set(x(cx - w / 2f), y(-20), x(cx + w / 2f), y(bottom));
        maskCanvas.drawRoundRect(r, u(w / 2f), u(w / 2f), blob);
    }

    private void body(float[] b) {
        if (b[2] - b[0] < 0.5f || b[3] - b[1] < 0.5f) return;
        r.set(x(b[0]), y(b[1]), x(b[2]), y(b[3]));
        maskCanvas.drawRoundRect(r, u(b[4]), u(b[4]), blob);
    }

    private int alpha(int color) {
        int a = Math.round(((color >>> 24) & 0xFF) * contentAlpha);
        return (color & 0x00FFFFFF) | (a << 24);
    }

    /** Fills the current rect r with a left-to-right gradient, as in the Figma rows. */
    private void prepFill(int[] colors) {
        if (colors[0] == colors[1]) {
            fill.setShader(null);
            fill.setColor(alpha(colors[0]));
            return;
        }
        if (gradient == null || gradA != colors[0] || gradB != colors[1] || gradL != r.left || gradR != r.right) {
            gradA = colors[0];
            gradB = colors[1];
            gradL = r.left;
            gradR = r.right;
            gradient = new LinearGradient(r.left, 0, r.right, 0, colors[0], colors[1], Shader.TileMode.CLAMP);
        }
        fill.setShader(gradient);
        fill.setColor(0xFFFFFFFF);
        fill.setAlpha(Math.round(255 * contentAlpha));
    }

    private void drawContent(Canvas c) {
        State s = shown;
        switch (s.kind) {
            case MUSIC:
                bars(c, 240, 78, 3, 6, BARS_SMALL, s.palette.bars, true);
                break;
            case UNLOCK:
                padlock(c, 240, 61, s.palette.padlock, false);
                break;
            case LOCKED:
                padlock(c, 240, 61, s.palette.padlock, true);
                break;
            case TWO:
                bars(c, 186, 74, 3, 6.5f, BARS_TWO, s.palette.bars, true);
                label(c, s.time, 294, 74, 15, s.palette.twoTime, semi, Paint.Align.CENTER);
                break;
            case TIMER:
                ring(c, 240, 104, 34, s.progress);
                label(c, s.time, 240, 104, 17, 0xFFFFFFFF, semi, Paint.Align.CENTER);
                break;
            case CHARGE: case LOW:
                battery(c, s);
                break;
            case VOLUME:
                volume(c, s);
                break;
            case MUSIC_CARD:
                musicCard(c, s);
                break;
            case CALL:
                callCard(c, s);
                break;
            case NOTIFICATION:
                notificationCard(c, s);
                break;
            default:
                break;
        }
    }

    /** Four equalizer bars centered on (cx, cy). */
    private void bars(Canvas c, float cx, float cy, float w, float step, float[] h, int color,
            boolean animate) {
        float t = animate ? (SystemClock.uptimeMillis() % 100000L) / 1000f : 0f;
        fill.setShader(null);
        fill.setColor(alpha(color));
        float x0 = cx - (step * 3 + w) / 2f;
        for (int i = 0; i < 4; i++) {
            float k = animate ? 0.55f + 0.45f * (float) Math.abs(Math.sin(t * (2.4f + 0.6f * i) + i)) : 1f;
            float bh = h[i] * k;
            r.set(x(x0 + i * step), y(cy - bh / 2f), x(x0 + i * step + w), y(cy + bh / 2f));
            c.drawRoundRect(r, u(w / 2f), u(w / 2f), fill);
        }
        if (animate) postInvalidateOnAnimation();
    }

    private void label(Canvas c, String s, float cx, float cy, float size, int color, Typeface tf,
            Paint.Align align) {
        if (s == null || s.isEmpty()) return;
        text.setTypeface(tf);
        text.setTextSize(u(size));
        text.setColor(alpha(color));
        text.setTextAlign(align);
        float base = y(cy) - (text.descent() + text.ascent()) / 2f;
        c.drawText(s, x(cx), base, text);
        text.setTextAlign(Paint.Align.LEFT);
    }

    private void textAt(Canvas c, String s, float left, float baseline, float size, int color,
            Typeface tf, float maxWidth) {
        if (s == null || s.isEmpty()) return;
        text.setTypeface(tf);
        text.setTextSize(u(size));
        text.setColor(alpha(color));
        CharSequence t = fit(s, u(maxWidth));
        c.drawText(t, 0, t.length(), x(left), y(baseline), text);
    }

    /** The text cut to the given width with the current paint; the last few answers are kept. */
    private CharSequence fit(String s, float width) {
        float size = text.getTextSize();
        for (int i = 0; i < fitIn.length; i++) {
            if (s.equals(fitIn[i]) && fitKey[i * 2] == width && fitKey[i * 2 + 1] == size) return fitOut[i];
        }
        CharSequence t = TextUtils.ellipsize(s, text, width, TextUtils.TruncateAt.END);
        fitIn[fitNext] = s;
        fitOut[fitNext] = t;
        fitKey[fitNext * 2] = width;
        fitKey[fitNext * 2 + 1] = size;
        fitNext = (fitNext + 1) % fitIn.length;
        return t;
    }

    private void ring(Canvas c, float cx, float cy, float rad, float progress) {
        stroke.setStrokeWidth(u(4));
        stroke.setShader(null);
        stroke.setColor(alpha(0xFF2A2A2B));
        r.set(x(cx - rad), y(cy - rad), x(cx + rad), y(cy + rad));
        c.drawOval(r, stroke);
        stroke.setColor(alpha(shown.palette.ring));
        c.drawArc(r, -90, 360f * Math.max(0f, Math.min(1f, progress)), false, stroke);
        stroke.setShader(null);
    }

    /** Drop filled with liquid up to the battery level, bolt on top, percent inside. */
    private void battery(Canvas c, State s) {
        float cx = 240, cy = 104, rad = 36;
        r.set(x(cx - rad), y(cy - rad), x(cx + rad), y(cy + rad));
        c.save();
        path.reset();
        path.addOval(r, Path.Direction.CW);
        c.clipPath(path);
        float level = Math.max(0.06f, Math.min(1f, s.level));
        float top = cy + rad - 2 * rad * level;
        float t = (SystemClock.uptimeMillis() % 100000L) / 1000f;
        path.reset();
        path.moveTo(x(cx - rad), y(cy + rad));
        for (int i = 0; i <= 24; i++) {
            float px = cx - rad + 2 * rad * i / 24f;
            float wave = (float) Math.sin(t * 2.2f + i * 0.5f) * 2.2f;
            path.lineTo(x(px), y(top + wave));
        }
        path.lineTo(x(cx + rad), y(cy + rad));
        path.close();
        if (s.kind == Kind.LOW) {
            fill.setShader(null);
            fill.setColor(alpha(0xFFFF453A));
        } else {
            prepFill(s.palette.charge);
        }
        c.drawPath(path, fill);
        c.restore();
        fill.setShader(null);
        bolt(c, 240, 83, 0xFFFFFFFF);
        boolean onFill = level > 0.42f;
        int ink = s.kind == Kind.LOW ? 0xFFFFFFFF : s.palette.chargeText;
        label(c, s.title, 240, 113, 16, onFill ? ink : 0xFFFFFFFF, bold, Paint.Align.CENTER);
        postInvalidateOnAnimation();
    }

    /** Speaker and a level bar inside the pill. */
    private void volume(Canvas c, State s) {
        Palette p = s.palette;
        float level = volShown;
        int ink = alpha(0xFFFFFFFF);
        // Speaker body and cone
        path.reset();
        path.moveTo(x(160), y(44));
        path.lineTo(x(164), y(44));
        path.lineTo(x(170), y(38.5f));
        path.lineTo(x(170), y(57.5f));
        path.lineTo(x(164), y(52));
        path.lineTo(x(160), y(52));
        path.close();
        fill.setShader(null);
        fill.setColor(ink);
        c.drawPath(path, fill);
        stroke.setShader(null);
        stroke.setColor(ink);
        stroke.setStrokeWidth(u(1.8f));
        if (s.level <= 0f) {
            float k = 1f - Math.min(1f, volShown * 8f); // the X grows in as the bar empties
            float cx = x(177.5f), cy = y(48), h = u(3.5f) * k;
            c.drawLine(cx - h, cy - h, cx + h, cy + h, stroke);
            c.drawLine(cx + h, cy - h, cx - h, cy + h, stroke);
        } else {
            int base = ink >>> 24;
            float w1 = Math.min(1f, level * 4f), w2 = Math.max(0f, Math.min(1f, (level - 0.4f) * 4f));
            stroke.setColor((ink & 0xFFFFFF) | (Math.round(base * w1) << 24));
            r.set(x(168), y(41), x(176), y(55));
            c.drawArc(r, -50, 100, false, stroke);
            if (w2 > 0f) {
                stroke.setColor((ink & 0xFFFFFF) | (Math.round(base * w2) << 24));
                r.set(x(167), y(36.5f), x(181), y(59.5f));
                c.drawArc(r, -50, 100, false, stroke);
            }
        }
        // Track and level
        fill.setColor(alpha(0xFF323233));
        r.set(x(192), y(45), x(320), y(51));
        c.drawRoundRect(r, u(3), u(3), fill);
        if (level > 0f) {
            r.set(x(192), y(45), x(192 + 128 * level), y(51));
            fill.setColor(alpha(p.progress));
            c.drawRoundRect(r, u(3), u(3), fill);
        }
    }

    private void bolt(Canvas c, float cx, float cy, int color) {
        float w = 14, h = 16, l = cx - w / 2f, t = cy - h / 2f;
        path.reset();
        path.moveTo(x(l + 8.5f), y(t));
        path.lineTo(x(l + 1.5f), y(t + 9.5f));
        path.lineTo(x(l + 6.5f), y(t + 9.5f));
        path.lineTo(x(l + 5.5f), y(t + 16));
        path.lineTo(x(l + 12.5f), y(t + 6.5f));
        path.lineTo(x(l + 7.5f), y(t + 6.5f));
        path.close();
        fill.setShader(null);
        fill.setColor(alpha(color));
        c.drawPath(path, fill);
    }

    private void padlock(Canvas c, float cx, float cy, int color, boolean closed) {
        int white = alpha(color);
        fill.setShader(null);
        fill.setColor(white);
        r.set(x(cx - 9), y(cy - 1), x(cx + 9), y(cy + 12));
        c.drawRoundRect(r, u(3), u(3), fill);
        stroke.setShader(null);
        stroke.setColor(white);
        stroke.setStrokeWidth(u(2.6f));
        // Open shackle: arc lifted, right leg free. Closed: both legs down into the body.
        float lift = closed ? 0f : 4f;
        r.set(x(cx - 6), y(cy - 13 - lift), x(cx + 6), y(cy - 1 - lift));
        path.reset();
        path.moveTo(x(cx - 6), y(cy - 1));
        path.lineTo(x(cx - 6), y(cy - 7 - lift));
        path.arcTo(r, 180, 180);
        if (closed) path.lineTo(x(cx + 6), y(cy - 1));
        c.drawPath(path, stroke);
        fill.setColor(alpha(0xFF000000));
        c.drawCircle(x(cx), y(cy + 5.5f), u(1.8f), fill);
    }

    private void musicCard(Canvas c, State s) {
        r.set(x(45), y(46), x(125), y(126));
        if (s.cover != null) {
            c.save();
            path.reset();
            path.addRoundRect(r, u(18), u(18), Path.Direction.CW);
            c.clipPath(path);
            fill.setShader(null);
            fill.setAlpha(Math.round(255 * contentAlpha));
            c.drawBitmap(s.cover, null, r, fill);
            c.restore();
        } else {
            prepFill(s.palette.cover);
            c.drawRoundRect(r, u(18), u(18), fill);
            bars(c, 85, 86, 4, 8, BARS_COVER, s.palette.coverBars, true);
        }
        textAt(c, s.title, 143, 70, 19, 0xFFFFFFFF, semi, 240);
        textAt(c, s.subtitle, 143, 91, 13, 0x99FFFFFF, regular, 240);
        fill.setShader(null);
        fill.setColor(alpha(0xFF323233));
        r.set(x(143), y(112), x(383), y(116));
        c.drawRoundRect(r, u(2), u(2), fill);
        float p = Math.max(0f, Math.min(1f, s.progress));
        if (p > 0f) {
            r.set(x(143), y(112), x(143 + 240 * p), y(116));
            fill.setColor(alpha(s.palette.progress));
            c.drawRoundRect(r, u(2), u(2), fill);
        }
        textAt(c, s.time, 395, 118, 12, 0x99FFFFFF, regular, 40);
    }

    private void callCard(Canvas c, State s) {
        r.set(x(47), y(44), x(111), y(108));
        prepFill(s.palette.avatar);
        c.drawOval(r, fill);
        label(c, s.initials, 79, 76, 22, s.palette.initials, bold, Paint.Align.CENTER);
        textAt(c, s.title, 127, 70, 19, 0xFFFFFFFF, semi, 180);
        textAt(c, s.subtitle, 127, 91, 13, 0x99FFFFFF, regular, 180);
        Palette p = s.palette;
        fill.setShader(null);
        fill.setColor(alpha(p.declineBg));
        c.drawCircle(x(349), y(76), u(26), fill);
        stroke.setShader(null);
        if (p.declineRing != 0) {
            stroke.setColor(alpha(p.declineRing));
            stroke.setStrokeWidth(u(1.5f));
            c.drawCircle(x(349), y(76), u(25.25f), stroke);
        }
        r.set(x(387), y(50), x(439), y(102));
        prepFill(p.answer);
        c.drawOval(r, fill);
        fill.setShader(null);
        stroke.setColor(alpha(p.declineIcon));
        stroke.setStrokeWidth(u(2.6f));
        c.drawLine(x(343), y(70), x(355), y(82), stroke);
        c.drawLine(x(355), y(70), x(343), y(82), stroke);
        // Handset
        path.reset();
        path.moveTo(x(406), y(68));
        path.lineTo(x(409.5f), y(68));
        path.lineTo(x(411), y(72));
        path.lineTo(x(409), y(73.5f));
        path.quadTo(x(411.5f), y(78.5f), x(415.5f), y(80.5f));
        path.lineTo(x(417), y(78.5f));
        path.lineTo(x(421), y(80));
        path.lineTo(x(421), y(83.5f));
        path.quadTo(x(421), y(85), x(419.5f), y(85));
        path.quadTo(x(406), y(84), x(404.5f), y(70));
        path.quadTo(x(404.5f), y(68), x(406), y(68));
        path.close();
        fill.setColor(alpha(p.answerIcon));
        c.drawPath(path, fill);
    }

    private void notificationCard(Canvas c, State s) {
        r.set(x(45), y(44), x(103), y(102));
        if (s.icon != null) {
            fill.setShader(null);
            fill.setColor(alpha(0xFF1C1C1E));
            c.drawRoundRect(r, u(14), u(14), fill);
            int pad = Math.round(u(8));
            s.icon.setBounds(Math.round(r.left) + pad, Math.round(r.top) + pad,
                    Math.round(r.right) - pad, Math.round(r.bottom) - pad);
            s.icon.setAlpha(Math.round(255 * contentAlpha));
            s.icon.draw(c);
        } else {
            prepFill(s.palette.notif);
            c.drawRoundRect(r, u(14), u(14), fill);
            label(c, "ζ", 74, 72, 30, s.palette.notifGlyph, bold, Paint.Align.CENTER);
        }
        textAt(c, s.title, 121, 63, 16, 0xFFFFFFFF, semi, 250);
        text.setTypeface(regular);
        text.setTextSize(u(12));
        float tw = text.measureText(s.time == null ? "" : s.time) / unit();
        textAt(c, s.time, 434 - tw, 62, 12, 0x99FFFFFF, regular, 60);
        textAt(c, s.subtitle, 121, 87, 16, 0xFFFFFFFF, regular, 300);
    }
}
