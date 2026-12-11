package com.zetaos.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.View;

/** Dark background with three soft color glows and a huge faint zeta, as in the mockup. */
public class BackgroundView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint zeta = new Paint(Paint.ANTI_ALIAS_FLAG);

    public BackgroundView(Context c) {
        super(c);
        zeta.setColor(0x0DFFFFFF);
        zeta.setTypeface(Ui.headline());
        zeta.setTextSize(Ui.uf(560));
    }

    @Override
    protected void onDraw(Canvas c) {
        c.drawColor(Ui.BG);
        float w = getWidth(), h = getHeight();
        float sx = w / Ui.uf(390);
        // Glows: mockup centers and sizes; blur widens each one.
        glow(c, w - Ui.uf(40) * sx, Ui.uf(150), Ui.uf(190 + 110), 0xFF3D4BFF, 0.6f);
        glow(c, Ui.uf(40) * sx, Ui.uf(490), Ui.uf(160 + 110), 0xFF9B4BFF, 0.45f);
        glow(c, Ui.uf(230) * sx, h + Ui.uf(10), Ui.uf(190 + 120), Ui.ACCENT, 0.4f);
        // Zeta: right -80, top 180, line-height 1.
        float x = w + Ui.uf(80) - zeta.measureText("ζ");
        float y = Ui.uf(180) - zeta.ascent() * 0.8f;
        c.drawText("ζ", x, y, zeta);
    }

    private void glow(Canvas c, float cx, float cy, float radius, int color, float opacity) {
        int a = Math.round(255 * opacity);
        int rgb = color & 0x00FFFFFF;
        int full = (a << 24) | rgb;
        int half = ((a / 2) << 24) | rgb;
        paint.setShader(new RadialGradient(cx, cy, radius,
                new int[] {full, half, rgb},
                new float[] {0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, radius, paint);
        paint.setShader(null);
    }
}
