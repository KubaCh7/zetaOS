package com.zetaos.home;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Mockup app icon: vertical gradient squircle with a line glyph on top. */
final class SquircleIcon extends Drawable {
    private final int top, bottom;
    private final Drawable glyph;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Path shape;

    /** glyph may be a line icon (tinted with fg) or a full app icon (fg = 0). */
    SquircleIcon(int top, int bottom, Drawable glyph, int fg) {
        this.top = top;
        this.bottom = bottom;
        this.glyph = glyph;
        if (glyph != null && fg != 0) {
            glyph.mutate();
            glyph.setTint(fg);
        }
        shine.setColor(0x59FFFFFF); // inset 0 1px 0 rgba(255,255,255,0.35)
    }

    @Override
    protected void onBoundsChange(Rect b) {
        shape = Ui.squircle(b.width());
        shape.offset(b.left, b.top);
        fill.setShader(new LinearGradient(0, b.top, 0, b.bottom, top, bottom, Shader.TileMode.CLAMP));
        if (glyph != null) {
            int g = Math.round(b.width() * 30f / 62f);
            int l = b.left + (b.width() - g) / 2, t = b.top + (b.height() - g) / 2;
            glyph.setBounds(l, t, l + g, t + g);
        }
    }

    @Override
    public void draw(Canvas c) {
        if (shape == null) return;
        c.drawPath(shape, fill);
        c.save();
        c.clipPath(shape);
        Rect b = getBounds();
        c.drawRect(b.left, b.top, b.right, b.top + Math.max(1f, Ui.uf(1)), shine);
        c.restore();
        if (glyph != null) glyph.draw(c);
    }

    @Override public void setAlpha(int alpha) { fill.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter cf) { fill.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
