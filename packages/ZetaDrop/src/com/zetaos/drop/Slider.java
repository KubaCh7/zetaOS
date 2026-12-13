package com.zetaos.drop;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/**
 * Liquid glass slider. A dark glass track, a translucent fill in the system accent with
 * a sheen. Under the finger the whole pill swells by 4 dp and the head of the fill
 * stretches the way it is moving, then springs back. The icon on the left follows the
 * level: no, one or two sound waves; a sun that grows with the brightness.
 *
 * Give it 4 dp more height than the pill should have at rest: that is the room it swells into.
 */
final class Slider extends View {
    interface Listener { void changed(float value, boolean done); }

    private static final int PLAIN = 0, VOLUME = 1, BRIGHTNESS = 2;
    private static final float K = 0.5523f; // circle from cubic curves
    private static final float[] RAY_X = new float[8], RAY_Y = new float[8];
    static {
        for (int i = 0; i < 8; i++) {
            RAY_X[i] = (float) Math.cos(Math.PI * i / 4);
            RAY_Y[i] = (float) Math.sin(Math.PI * i / 4);
        }
    }

    private final int kind;
    private final Drawable icon; // only for PLAIN
    private final float dp, swellPx, stretchPx, fullSpeed, slop;
    private final boolean still;
    private final Ui.Spring swell = new Ui.Spring(0f), stretch = new Ui.Spring(0f), wave = new Ui.Spring(0f);
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackRim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillRim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint spec = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path(), speaker = new Path();
    private final RectF r = new RectF();
    private Listener listener;
    private float value, shown;
    private float downX, downY, downValue, lastX, speed;
    private boolean dragging, moved;
    private long lastMove, last;
    private int stamp = -1;

    Slider(Context c, int iconRes, float value) {
        super(c);
        this.value = shown = Ui.clamp01(value);
        kind = iconRes == R.drawable.g_sun ? BRIGHTNESS : iconRes == R.drawable.g_speaker ? VOLUME : PLAIN;
        icon = kind == PLAIN ? c.getDrawable(iconRes).mutate() : null;
        dp = c.getResources().getDisplayMetrics().density;
        swellPx = 2 * dp;
        stretchPx = 5 * dp;
        fullSpeed = 1600 * dp;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        still = Ui.animOff(c);
        track.setColor(0x4D000000);
        trackRim.setStyle(Paint.Style.STROKE);
        trackRim.setStrokeWidth(Math.max(1f, dp));
        fillRim.setStyle(Paint.Style.STROKE);
        fillRim.setStrokeWidth(Math.max(1f, dp));
        spec.setColor(0x24FFFFFF);
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeCap(Paint.Cap.ROUND);
        ink.setStrokeJoin(Paint.Join.ROUND);
        wave.snap(waves(this.value));
    }

    void setListener(Listener l) { listener = l; }

    /** Shows a value that changed elsewhere. Ignored while the finger is on the slider. */
    void setValue(float v) {
        if (dragging) return;
        v = Ui.clamp01(v);
        if (v == value) return;
        value = v;
        if (still || getWidth() == 0) shown = v;
        last = 0;
        invalidate();
    }

    float value() { return value; }

    private static float waves(float v) { return v <= 0.001f ? 0f : v <= 0.5f ? 1f : 2f; }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        stamp = -1;
    }

    private void shaders(float w, float h) {
        stamp = Ui.Accent.stamp;
        fill.setShader(new LinearGradient(0, 0, w, 0, (Ui.Accent.a1 & 0x00FFFFFF) | 0xD9000000,
                (Ui.Accent.a2 & 0x00FFFFFF) | 0xD9000000, Shader.TileMode.CLAMP));
        sheen.setShader(new LinearGradient(0, 0, 0, h * 0.55f, 0x4DFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        fillRim.setShader(new LinearGradient(0, 0, 0, h, 0x80FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        trackRim.setShader(new LinearGradient(0, 0, 0, h, 0x33FFFFFF, 0x0DFFFFFF, Shader.TileMode.CLAMP));
        ink.setColor(Ui.Accent.ink);
        if (icon != null) icon.setTint(Ui.Accent.ink);
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (stamp != Ui.Accent.stamp) shaders(w, h);
        long now = Ui.now();
        float dt = Ui.dt(now, last);
        last = now;
        if (dragging && now - lastMove > 48) stretch.target = 0f; // the finger rests: relax
        wave.target = waves(value);
        boolean moving = swell.step(dt, 380f, 22f) | stretch.step(dt, 300f, 20f) | wave.step(dt, 220f, 26f);
        if (!dragging && shown != value) {
            shown += (value - shown) * (1f - (float) Math.exp(-18f * dt));
            if (Math.abs(value - shown) < 0.002f) shown = value;
            moving = true;
        }

        // The pill: at rest it leaves 2 dp free above and below, pressed it takes them.
        float s = Ui.clamp01(swell.x), k = stretch.x, e = stretchPx * Math.abs(k);
        float top = swellPx * (1f - s), bot = h - top, hh = bot - top, rad = hh / 2f, cy = h / 2f;
        r.set(0, top, w, bot);
        c.drawRoundRect(r, rad, rad, track);
        float half = trackRim.getStrokeWidth() / 2f;
        r.inset(half, half);
        c.drawRoundRect(r, rad, rad, trackRim);

        // The fill, never shorter than a circle so the icon fits. Its head is a drop:
        // longer and a little flatter the faster it moves.
        float fx = hh + (w - hh) * shown;
        float nose = Math.min(w, fx + (k >= 0 ? e : 0.35f * e));
        float a = rad + 0.5f * e;
        float b = Math.max(0.88f * rad, rad - 0.15f * e);
        float hx = Math.max(rad, nose - a);
        a = nose - hx;
        float nx = Math.max(rad, hx - Math.max(rad, a));
        float c1 = nx + (hx - nx) * 0.55f, c2 = Math.max(nx, hx - a * 0.55f);
        path.rewind();
        path.moveTo(rad, top);
        path.lineTo(nx, top);
        path.cubicTo(c1, top, c2, cy - b, hx, cy - b);
        path.cubicTo(hx + a * K, cy - b, hx + a, cy - b * K, hx + a, cy);
        path.cubicTo(hx + a, cy + b * K, hx + a * K, cy + b, hx, cy + b);
        path.cubicTo(c2, cy + b, c1, bot, nx, bot);
        path.lineTo(rad, bot);
        path.arcTo(0, top, 2 * rad, bot, 90, 180, false);
        path.close();
        c.drawPath(path, fill);
        c.drawPath(path, sheen);
        c.drawPath(path, fillRim);
        c.drawOval(hx - a * 0.55f, cy - b * 0.72f, hx + a * 0.25f, cy - b * 0.2f, spec);

        drawIcon(c, rad, cy, hh * 0.46f);
        if (moving) postInvalidateOnAnimation();
        else last = 0;
    }

    private void drawIcon(Canvas c, float cx, float cy, float size) {
        if (kind == PLAIN) {
            int l = Math.round(cx - size / 2f), t = Math.round(cy - size / 2f), sz = Math.round(size);
            icon.setBounds(l, t, l + sz, t + sz);
            icon.draw(c);
            return;
        }
        float u = size / 24f; // the icons are drawn on a 24 unit grid, like the vector ones
        ink.setStrokeWidth(2f * u);
        float ox = cx - size / 2f, oy = cy - size / 2f;
        if (kind == VOLUME) {
            speaker.rewind();
            speaker.moveTo(ox + 4 * u, oy + 9 * u);
            speaker.lineTo(ox + 8 * u, oy + 9 * u);
            speaker.lineTo(ox + 13 * u, oy + 5 * u);
            speaker.lineTo(ox + 13 * u, oy + 19 * u);
            speaker.lineTo(ox + 8 * u, oy + 15 * u);
            speaker.lineTo(ox + 4 * u, oy + 15 * u);
            speaker.close();
            ink.setAlpha(255);
            c.drawPath(speaker, ink);
            // one wave from a low level, two from the middle; they fade and grow in
            float w1 = Ui.clamp01(wave.x), w2 = Ui.clamp01(wave.x - 1f);
            float mx = ox + 13.5f * u, my = oy + 12 * u;
            if (w1 > 0.01f) {
                ink.setAlpha(Math.round(255 * w1));
                float rr = 4 * u;
                c.drawArc(mx - rr, my - rr, mx + rr, my + rr, -48.6f * w1, 97.2f * w1, false, ink);
            }
            if (w2 > 0.01f) {
                ink.setAlpha(Math.round(255 * w2));
                float rr = 8 * u;
                c.drawArc(mx - rr, my - rr, mx + rr, my + rr, -48.6f * w2, 97.2f * w2, false, ink);
            }
            ink.setAlpha(255);
        } else {
            // a sun: small with short rays when dim, big with long rays when bright
            float t = shown;
            float mx = ox + 12 * u, my = oy + 12 * u;
            ink.setAlpha(255);
            c.drawCircle(mx, my, (2.6f + 1.4f * t) * u, ink);
            float r0 = (5.2f + 2.8f * t) * u, r1 = (6.4f + 3.6f * t) * u;
            for (int i = 0; i < 8; i++) {
                c.drawLine(mx + RAY_X[i] * r0, my + RAY_Y[i] * r0, mx + RAY_X[i] * r1, my + RAY_Y[i] * r1, ink);
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = e.getX();
                downY = e.getY();
                downValue = value;
                moved = false;
                speed = 0f;
                lastMove = Ui.now();
                swell.target = 1f;
                if (still) swell.snap(1f);
                last = 0;
                invalidate();
                return true; // the page may still take the touch away and scroll
            case MotionEvent.ACTION_MOVE: {
                float dx = e.getX() - downX, dy = e.getY() - downY;
                if (!dragging) {
                    if (Math.abs(dx) <= slop || Math.abs(dx) <= Math.abs(dy)) return true;
                    dragging = true; // sideways: this is ours now, the page stays put
                    getParent().requestDisallowInterceptTouchEvent(true);
                    downX = e.getX();
                    downValue = value;
                }
                long now = Ui.now();
                float span = Math.max(1f, getWidth() - (getHeight() - 2 * swellPx * (1f - Ui.clamp01(swell.x))));
                float v = Ui.clamp01(downValue + (e.getX() - downX) / span);
                float gap = Math.max(1, now - lastMove) / 1000f;
                speed = 0.7f * speed + 0.3f * (e.getX() - lastX) / gap;
                stretch.target = still ? 0f : Math.max(-1f, Math.min(1f, speed / fullSpeed));
                lastX = e.getX();
                lastMove = now;
                if (v != value) {
                    boolean edge = (v == 0f || v == 1f);
                    value = shown = v;
                    moved = true;
                    if (edge) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    if (listener != null) listener.changed(value, false);
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                swell.target = 0f;
                stretch.target = 0f;
                if (still) { swell.snap(0f); stretch.snap(0f); }
                if (dragging) {
                    dragging = false;
                    if (listener != null) listener.changed(value, true);
                }
                last = 0;
                invalidate();
                return true;
            default:
                return true;
        }
    }
}
