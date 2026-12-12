package com.zetaos.drop;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;

/**
 * Fat rounded slider from the Figma mockups: dark track, gold fill, icon riding
 * at the left inside the fill. Drag anywhere to set the value.
 */
final class Slider extends View {
    interface Listener { void changed(float value, boolean done); }

    private static final int TRACK = 0xFF323233, G1 = 0xFFF0D79E, G2 = 0xFFA8844F, INK = 0xFF1F170A;

    private float value;
    private final Drawable icon;
    private Listener listener;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private float downX, downValue;

    Slider(Context c, int iconRes, float value) {
        super(c);
        this.value = value;
        icon = c.getDrawable(iconRes).mutate();
        icon.setTint(INK);
    }

    void setListener(Listener l) { listener = l; }

    void setValue(float v) {
        value = Math.max(0f, Math.min(1f, v));
        invalidate();
    }

    float value() { return value; }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), rad = h / 2f;
        r.set(0, 0, w, h);
        p.setShader(null);
        p.setColor(TRACK);
        c.drawRoundRect(r, rad, rad, p);
        float fw = h + (w - h) * value; // never thinner than a circle, so the icon fits
        r.set(0, 0, fw, h);
        p.setShader(new LinearGradient(0, 0, w, 0, G1, G2, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, rad, rad, p);
        int s = Math.round(h * 0.46f), l = Math.round((h - s) / 2f);
        icon.setBounds(l, l, l + s, l + s);
        icon.draw(c);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downValue = value;
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE: {
                float v = downValue + (e.getX() - downX) / Math.max(1f, getWidth() - getHeight());
                setValue(v);
                if (listener != null) listener.changed(value, false);
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (listener != null) listener.changed(value, true);
                return true;
        }
        return false;
    }
}
