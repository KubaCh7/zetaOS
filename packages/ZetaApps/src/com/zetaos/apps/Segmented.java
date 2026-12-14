package com.zetaos.apps;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.text.TextPaint;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/**
 * A row of options where the chosen one sits on a glass pill. The pill slides to the
 * new option and stretches on the way, instead of jumping.
 */
final class Segmented extends View {
    interface Pick { void picked(int i); }

    private final String[] labels;
    private final float pad, pillRadius, dp;
    private final int idle;
    private final Ui.Spring pos;
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final boolean still;
    private final float textPx;
    private int sel;
    private float segW, baseline;
    private long last;
    private int stamp = -1;
    private Pick listener;
    /** Wait this long before telling the listener, for choices that rebuild the screen. */
    int deferMs;

    Segmented(Context c, String[] labels, int sel, float padPx, float pillRadiusPx, float textSp, int idleColor) {
        super(c);
        this.labels = labels;
        this.sel = sel;
        pad = padPx;
        pillRadius = pillRadiusPx;
        idle = idleColor;
        dp = c.getResources().getDisplayMetrics().density;
        still = Ui.animOff(c);
        pos = new Ui.Spring(Math.max(0, sel));
        textPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, textSp, c.getResources().getDisplayMetrics());
        tp.setTextAlign(Paint.Align.CENTER);
        tp.setTypeface(android.graphics.Typeface.create(
                android.graphics.Typeface.create("zeta-body-medium", android.graphics.Typeface.NORMAL), 600, false));
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Math.max(1f, dp));
        setClickable(true);
    }

    void setListener(Pick l) { listener = l; }

    int selected() { return sel; }

    /** Moves the pill (animated) to an option without calling the listener. */
    void select(int i) { setSelected(i, true); }

    /** Moves the pill from outside (the setting changed elsewhere). -1 shows no pill. */
    void setSelected(int i, boolean animate) {
        if (i == sel) return;
        boolean from = sel >= 0;
        sel = i;
        if (i >= 0) {
            pos.target = i;
            if (!animate || !from || still || getWidth() == 0) pos.snap(i);
        }
        last = 0;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        segW = (w - 2 * pad) / Math.max(1, labels.length);
        // shrink the text a little if the widest label does not fit its segment
        tp.setTextSize(textPx);
        float widest = 1f;
        for (String s : labels) widest = Math.max(widest, tp.measureText(s));
        float room = segW - 8 * dp;
        if (widest > room) tp.setTextSize(Math.max(textPx * 0.8f, textPx * room / widest));
        Paint.FontMetrics fm = tp.getFontMetrics();
        baseline = h / 2f - (fm.ascent + fm.descent) / 2f;
        stamp = -1;
    }

    private void shaders(float h) {
        stamp = Ui.Accent.stamp;
        pill.setShader(new LinearGradient(0, 0, segW * 1.2f, 0,
                (Ui.Accent.a1 & 0x00FFFFFF) | 0xE6000000, (Ui.Accent.a2 & 0x00FFFFFF) | 0xE6000000, Shader.TileMode.CLAMP));
        sheen.setShader(new LinearGradient(0, pad, 0, h * 0.55f, 0x40FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        rim.setShader(new LinearGradient(0, pad, 0, h - pad, 0x73FFFFFF, 0x0FFFFFFF, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (stamp != Ui.Accent.stamp) shaders(h);
        long now = Ui.now();
        float dt = Ui.dt(now, last);
        last = now;
        boolean moving = pos.step(dt, 300f, 28f);

        if (sel >= 0) {
            float st = Math.min(1f, Math.abs(pos.v) / 8f); // 0..1: how fast the pill is moving
            float lead = st * segW * 0.18f;
            float l = pad + pos.x * segW, rr = l + segW;
            if (pos.v > 0) rr += lead; else l -= lead;       // stretches towards where it is going
            l = Math.max(pad, l);
            rr = Math.min(w - pad, rr);
            float t = pad + st * dp, b = h - pad - st * dp;  // and gets a touch thinner
            float rad = Math.min(pillRadius, (b - t) / 2f);
            c.save();
            c.translate(l, 0);
            r.set(0, t, rr - l, b);
            c.drawRoundRect(r, rad, rad, pill);
            c.drawRoundRect(r, rad, rad, sheen);
            float half = rim.getStrokeWidth() / 2f;
            r.inset(half, half);
            c.drawRoundRect(r, rad, rad, rim);
            c.restore();
        }
        for (int i = 0; i < labels.length; i++) {
            float near = sel < 0 ? 0f : Ui.clamp01(1f - Math.abs(pos.x - i));
            tp.setColor(Ui.lerpColor(idle, Ui.Accent.ink, near));
            c.drawText(labels[i], pad + (i + 0.5f) * segW, baseline, tp);
        }
        if (moving) postInvalidateOnAnimation();
        else last = 0;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_UP && segW > 0
                && e.getY() >= 0 && e.getY() <= getHeight()) {
            int i = Math.max(0, Math.min(labels.length - 1, (int) ((e.getX() - pad) / segW)));
            if (i != sel) {
                setSelected(i, true);
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                final Pick l = listener;
                if (l != null) {
                    if (deferMs > 0) postDelayed(() -> l.picked(i), deferMs);
                    else l.picked(i);
                }
            }
        }
        return true;
    }
}
