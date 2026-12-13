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
import android.view.View;

import java.util.List;

/** A folder on the home screen: a glass tile with up to nine small icons, three in a row. */
final class FolderIcon extends Drawable {
    private final List<Drawable> kids;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint film = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Glass.Frost frost = new Glass.Frost();
    private Path shape, rimShape;

    FolderIcon(List<Drawable> kids) {
        this.kids = kids;
        film.setColor(0x40000000);
        fill.setDither(true);
        rim.setStyle(Paint.Style.STROKE);
        rim.setDither(true);
    }

    @Override
    protected void onBoundsChange(Rect b) {
        float w = b.width();
        shape = Ui.squircle(w);
        shape.offset(b.left, b.top);
        float line = Math.max(1f, android.content.res.Resources.getSystem().getDisplayMetrics().density);
        rim.setStrokeWidth(line);
        rimShape = Ui.squircle(w - line);
        rimShape.offset(b.left + line / 2, b.top + line / 2);
        fill.setShader(new LinearGradient(0, b.top, 0, b.bottom, 0x40FFFFFF, 0x14FFFFFF, Shader.TileMode.CLAMP));
        rim.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                new int[] {0x73FFFFFF, 0x1FFFFFFF, 0x0FFFFFFF}, new float[] {0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        float pad = 0.15f * w, gap = 0.055f * w, s = (w - 2 * pad - 2 * gap) / 3f;
        for (int i = 0; i < Math.min(9, kids.size()); i++) {
            int l = Math.round(b.left + pad + (i % 3) * (s + gap)), t = Math.round(b.top + pad + (i / 3) * (s + gap));
            kids.get(i).setBounds(l, t, l + Math.round(s), t + Math.round(s));
        }
    }

    @Override
    public void draw(Canvas c) {
        if (shape == null) return;
        if (getCallback() instanceof View && frost.draw(c, shape, (View) getCallback())) c.drawPath(shape, film);
        c.drawPath(shape, fill);
        for (int i = 0; i < Math.min(9, kids.size()); i++) kids.get(i).draw(c);
        c.drawPath(rimShape, rim);
    }

    @Override public void setAlpha(int a) { }
    @Override public void setColorFilter(ColorFilter cf) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public int getIntrinsicWidth() { return -1; }
    @Override public int getIntrinsicHeight() { return -1; }
}
