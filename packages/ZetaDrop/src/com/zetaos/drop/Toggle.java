package com.zetaos.drop;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/**
 * The zetaOS switch: a glass track and a thumb like a drop that stretches while it
 * travels and settles with a small bounce. Gold when on (the system accent).
 */
final class Toggle extends View {
    interface Listener { void changed(boolean on); }

    boolean on;

    private final Ui.Spring pos, press = new Ui.Spring(0f);
    private final Paint off = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint onP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint spec = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float dp;
    private final boolean still;
    private long last;
    private int stamp = -1;

    Toggle(Context c, boolean on) {
        super(c);
        this.on = on;
        dp = c.getResources().getDisplayMetrics().density;
        still = Ui.animOff(c);
        pos = new Ui.Spring(on ? 1f : 0f);
        off.setColor(0x33FFFFFF);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Math.max(1f, dp));
        shade.setColor(0x40000000);
        spec.setColor(0x4DFFFFFF);
    }

    void set(boolean v) {
        if (v == on) return;
        on = v;
        pos.target = v ? 1f : 0f;
        if (still || getWidth() == 0) pos.snap(pos.target);
        last = 0;
        invalidate();
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        // The row is what gets pressed; its pressed state reaches us and the thumb swells.
        press.target = isPressed() ? 1f : 0f;
        if (still) press.snap(press.target);
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        stamp = -1;
    }

    private void shaders(float w, float h) {
        stamp = Ui.Accent.stamp;
        if (Ui.Accent.toggleFlat != 0) {
            onP.setShader(null);
            onP.setColor(Ui.Accent.toggleFlat);
        } else {
            onP.setShader(new LinearGradient(0, 0, w, 0, Ui.Accent.a1, Ui.Accent.a2, Shader.TileMode.CLAMP));
        }
        rim.setShader(new LinearGradient(0, 0, 0, h, 0x66FFFFFF, 0x0DFFFFFF, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (stamp != Ui.Accent.stamp) shaders(w, h);
        long now = Ui.now();
        float dt = Ui.dt(now, last);
        last = now;
        boolean moving = pos.step(dt, 420f, 26f) | press.step(dt, 500f, 34f);

        float p = pos.x, pc = Ui.clamp01(p);
        float travel = w - h;
        float over = Math.abs(p - pc) * travel;           // how far the bounce went past the end
        float st = Math.min(1f, Math.abs(pos.v) / 9f);    // 0..1: how fast the thumb is moving
        float d = h - 6 * dp;                             // thumb diameter at rest
        float tw = d + 7 * dp * st + 3 * dp * press.x - 0.8f * over;
        float th = Math.min(h - 2 * dp, d - 2 * dp * st + 0.3f * over);
        float cx = h / 2f + pc * travel, cy = h / 2f;
        float left = Math.max(2 * dp, Math.min(w - 2 * dp - tw, cx - tw / 2f));

        r.set(0, 0, w, h);
        c.drawRoundRect(r, h / 2f, h / 2f, off);
        onP.setAlpha(Math.round(255 * pc));
        c.drawRoundRect(r, h / 2f, h / 2f, onP);
        float half = rim.getStrokeWidth() / 2f;
        r.inset(half, half);
        c.drawRoundRect(r, h / 2f, h / 2f, rim);

        r.set(left, cy - th / 2f + dp, left + tw, cy + th / 2f + dp);
        c.drawRoundRect(r, th / 2f, th / 2f, shade);
        thumb.setColor(Ui.lerpColor(0xF2FFFFFF, Ui.Accent.ink, pc));
        r.offset(0, -dp);
        c.drawRoundRect(r, th / 2f, th / 2f, thumb);
        spec.setAlpha(38 + Math.round(64 * pc));
        c.drawOval(left + tw * 0.18f, cy - th * 0.38f, left + tw * 0.62f, cy - th * 0.08f, spec);

        if (moving) postInvalidateOnAnimation();
        else last = 0;
    }
}
