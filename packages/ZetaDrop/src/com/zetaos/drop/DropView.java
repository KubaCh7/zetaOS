package com.zetaos.drop;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

/**
 * The drop: a black liquid shape hanging from the top edge of the screen.
 * It grows into a pill that shows the current activity.
 */
public class DropView extends View {

    enum Kind { NONE, CHARGE, LOW, MUSIC }

    /** What the drop should look like. */
    static final class State {
        Kind kind = Kind.NONE;
        String text = "";
        int color = Prefs.GOLD;
        boolean expanded;
        float scale = 1f;

        State copy() {
            State s = new State();
            s.kind = kind; s.text = text; s.color = color;
            s.expanded = expanded; s.scale = scale;
            return s;
        }
    }

    private final float dp;
    private final Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path icon = new Path();
    private final RectF rect = new RectF();

    private State shown = new State();     // content currently drawn
    private float curW, curH;               // current body size, px
    private float contentAlpha;             // 0..1
    private ValueAnimator sizeAnim;
    private ValueAnimator alphaAnim;

    public DropView(Context context) {
        super(context);
        dp = context.getResources().getDisplayMetrics().density;
        body.setColor(0xFF000000);
        ink.setStyle(Paint.Style.FILL);
        text.setTypeface(Typeface.create("zeta-headline", Typeface.NORMAL));
        text.setTextAlign(Paint.Align.LEFT);
    }

    /** Animate to a new state. */
    void show(State target) {
        final State next = target.copy();
        boolean contentChanges = next.kind != shown.kind
                || !next.text.equals(shown.text)
                || next.expanded != shown.expanded;

        if (contentChanges && contentAlpha > 0f) {
            // Fade the old content out first, then reshape.
            animateAlpha(0f, 120, () -> reshape(next));
        } else {
            reshape(next);
        }
    }

    private void reshape(State next) {
        shown = next;
        final float toW = targetW(next);
        final float toH = targetH(next);
        final float fromW = curW;
        final float fromH = curH;
        final boolean grow = toH >= fromH;

        if (sizeAnim != null) sizeAnim.cancel();
        sizeAnim = ValueAnimator.ofFloat(0f, 1f);
        sizeAnim.setDuration(grow ? 520 : 320);
        sizeAnim.setInterpolator(grow ? new OvershootInterpolator(1.3f) : new DecelerateInterpolator());
        sizeAnim.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            curW = Math.max(0f, fromW + (toW - fromW) * t);
            curH = Math.max(0f, fromH + (toH - fromH) * t);
            invalidate();
        });
        sizeAnim.addListener(new RunAfter(() -> {
            if (shown.kind != Kind.NONE) animateAlpha(1f, 200, null);
        }));
        sizeAnim.start();
    }

    private void animateAlpha(float to, long ms, Runnable end) {
        if (alphaAnim != null) alphaAnim.cancel();
        alphaAnim = ValueAnimator.ofFloat(contentAlpha, to);
        alphaAnim.setDuration(ms);
        alphaAnim.addUpdateListener(a -> {
            contentAlpha = (float) a.getAnimatedValue();
            invalidate();
        });
        if (end != null) alphaAnim.addListener(new RunAfter(end));
        alphaAnim.start();
    }

    /** Runs an action when an animation ends, unless it was cancelled. */
    private static final class RunAfter extends AnimatorListenerAdapter {
        private final Runnable action;
        private boolean cancelled;

        RunAfter(Runnable action) { this.action = action; }

        @Override public void onAnimationCancel(Animator animation) { cancelled = true; }

        @Override public void onAnimationEnd(Animator animation) {
            if (!cancelled) action.run();
        }
    }

    private float targetW(State s) {
        if (s.kind == Kind.NONE) return 24 * dp;
        if (!s.expanded) return 58 * dp * s.scale;
        return (s.kind == Kind.MUSIC ? 236 : 188) * dp * s.scale;
    }

    private float targetH(State s) {
        if (s.kind == Kind.NONE) return 0f;
        if (!s.expanded) return 22 * dp * s.scale;
        return 38 * dp * s.scale;
    }

    @Override
    protected void onDraw(Canvas c) {
        if (curH < 1f || curW < 1f) return;

        final float cx = getWidth() / 2f;
        final float w = curW, h = curH;
        final float left = cx - w / 2f, right = cx + w / 2f;
        final float r = Math.min(w, h) / 2f;
        final float f = Math.min(8 * dp * shown.scale, h / 2f); // fillet into the top edge

        // Body: straight sides glued to the top edge with soft fillets, round bottom.
        path.reset();
        path.moveTo(left - f, 0);
        path.quadTo(left, 0, left, f);
        path.lineTo(left, h - r);
        rect.set(left, h - 2 * r, left + 2 * r, h);
        path.arcTo(rect, 180, -90);
        path.lineTo(right - r, h);
        rect.set(right - 2 * r, h - 2 * r, right, h);
        path.arcTo(rect, 90, -90);
        path.lineTo(right, f);
        path.quadTo(right, 0, right + f, 0);
        path.close();
        c.drawPath(path, body);

        if (contentAlpha <= 0f || shown.kind == Kind.NONE) return;
        final int a = Math.round(255 * contentAlpha);
        ink.setColor(shown.color);
        ink.setAlpha(a);
        text.setColor(shown.color);
        text.setAlpha(a);

        final float s = shown.scale;
        if (!shown.expanded) {
            if (shown.kind == Kind.MUSIC) {
                drawBars(c, cx - 9 * dp * s, h / 2f + 1 * dp * s, 18 * dp * s, 9 * dp * s, false);
            }
            return;
        }

        final float pad = 14 * dp * s;
        final float iconSize = 18 * dp * s;
        final float midY = h / 2f + 1 * dp * s;
        text.setTextSize(14 * dp * s);
        final float baseline = midY - (text.descent() + text.ascent()) / 2f;

        switch (shown.kind) {
            case CHARGE:
                drawBolt(c, left + pad, midY - iconSize / 2f, iconSize);
                drawRightText(c, shown.text, right - pad, baseline);
                break;
            case LOW:
                drawBattery(c, left + pad, midY, iconSize);
                drawRightText(c, shown.text, right - pad, baseline);
                break;
            case MUSIC: {
                float barsW = 18 * dp * s;
                drawBars(c, right - pad - barsW, midY, barsW, 14 * dp * s, true);
                float maxW = w - 2 * pad - barsW - 10 * dp * s;
                CharSequence t = TextUtils.ellipsize(shown.text, text, maxW, TextUtils.TruncateAt.END);
                c.drawText(t, 0, t.length(), left + pad, baseline, text);
                break;
            }
            default:
                break;
        }
    }

    private void drawRightText(Canvas c, String s, float rightX, float baseline) {
        c.drawText(s, rightX - text.measureText(s), baseline, text);
    }

    /** Lightning bolt in a square box. */
    private void drawBolt(Canvas c, float x, float y, float size) {
        float u = size / 24f;
        icon.reset();
        icon.moveTo(x + 13 * u, y + 1 * u);
        icon.lineTo(x + 4 * u, y + 14 * u);
        icon.lineTo(x + 11 * u, y + 14 * u);
        icon.lineTo(x + 10 * u, y + 23 * u);
        icon.lineTo(x + 20 * u, y + 9 * u);
        icon.lineTo(x + 13 * u, y + 9 * u);
        icon.close();
        c.drawPath(icon, ink);
    }

    /** Small battery with a sliver of charge left. */
    private void drawBattery(Canvas c, float x, float midY, float size) {
        float bw = size * 1.3f, bh = size * 0.62f, stroke = size * 0.09f;
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeWidth(stroke);
        rect.set(x, midY - bh / 2f, x + bw, midY + bh / 2f);
        c.drawRoundRect(rect, bh * 0.25f, bh * 0.25f, ink);
        ink.setStyle(Paint.Style.FILL);
        rect.set(x + bw + stroke, midY - bh * 0.2f, x + bw + stroke * 2.5f, midY + bh * 0.2f);
        c.drawRect(rect, ink);
        float in = stroke * 1.8f;
        rect.set(x + in, midY - bh / 2f + in, x + in + (bw - 2 * in) * 0.18f, midY + bh / 2f - in);
        c.drawRect(rect, ink);
    }

    /** Four equalizer bars. Bounce only when expanded, to save battery. */
    private void drawBars(Canvas c, float x, float midY, float width, float height, boolean animate) {
        float t = animate ? (SystemClock.uptimeMillis() % 100000L) / 1000f : 0.6f;
        int n = 4;
        float gap = width / (n * 2f - 1f);
        for (int i = 0; i < n; i++) {
            float k = 0.35f + 0.65f * Math.abs((float) Math.sin(t * (2.6f + i * 0.7f) + i));
            float bh = height * k;
            float bx = x + i * gap * 2f;
            rect.set(bx, midY - bh / 2f, bx + gap, midY + bh / 2f);
            c.drawRoundRect(rect, gap / 2f, gap / 2f, ink);
        }
        if (animate) postInvalidateOnAnimation();
    }
}
