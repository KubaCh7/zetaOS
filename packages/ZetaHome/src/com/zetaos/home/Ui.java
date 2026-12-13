package com.zetaos.home;

import android.content.Context;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.widget.TextView;

/** Sizes, fonts and shapes shared by the home screen. Sizes are in mockup px (390 wide). */
final class Ui {
    static final int BG = 0xFF07080B;
    /** System accent: gold or the normal one, from Settings > Kropla > Styl systemu. */
    static int ACCENT = 0xFFF2D18F;

    /** Tests set this to get the gold accent that the zetaOS overlay gives on the phone. */
    static Integer testAccent;

    static void readAccent(android.content.Context c) {
        if (testAccent != null) { ACCENT = testAccent; return; }
        android.content.res.TypedArray a =
                c.obtainStyledAttributes(new int[] {android.R.attr.colorAccent});
        ACCENT = a.getColor(0, ACCENT);
        a.recycle();
    }
    static final int TEXT_DIM = 0xA6FFFFFF;      // rgba(255,255,255,0.65)
    static final int GLASS = 0x6B161820;         // rgba(22,24,32,0.42)
    static final int GLASS_DOCK = 0x61161820;    // rgba(22,24,32,0.38)
    static final int GLASS_LINE = 0x24FFFFFF;    // rgba(255,255,255,0.14)

    private static float unit = 1f;              // device px per mockup px
    private static Typeface body, bodyMedium, headline;

    private Ui() {}

    /**
     * Fingerprint of the sources this build was made from (assets/zeta_src.txt, written by
     * tools/build_apk.sh), or "" when the build has none. The phone tests compare it with
     * the repository to tell whether the phone runs the code under test.
     */
    static String srcHash(Context c) {
        try (java.io.InputStream in = c.getAssets().open("zeta_src.txt")) {
            byte[] b = new byte[64];
            int n = in.read(b);
            return n <= 0 ? "" : new String(b, 0, n, java.nio.charset.StandardCharsets.US_ASCII).trim();
        } catch (java.io.IOException | RuntimeException e) {
            return "";
        }
    }

    static void init(Context c) {
        float dp = c.getResources().getDisplayMetrics().density;
        float widthDp = c.getResources().getDisplayMetrics().widthPixels / dp;
        unit = dp * Math.min(widthDp, 430f) / 390f;
        body = Typeface.create("zeta-body", Typeface.NORMAL);
        bodyMedium = Typeface.create("zeta-body-medium", Typeface.NORMAL);
        headline = Typeface.create("zeta-headline", Typeface.BOLD);
    }

    /** Mockup px to device px. */
    static int u(float v) { return Math.round(v * unit); }
    static float uf(float v) { return v * unit; }

    static Typeface body() { return body; }
    static Typeface semi() { return Typeface.create(bodyMedium, 600, false); }
    static Typeface medium() { return bodyMedium; }
    static Typeface headline() { return headline; }

    static TextView text(Context c, CharSequence s, float sizePx, int color, Typeface tf) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, uf(sizePx));
        t.setTypeface(tf);
        t.setIncludeFontPadding(false);
        return t;
    }

    /** Frosted panel: translucent fill, hairline border, rounded corners. */
    static GradientDrawable glass(int fill, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(uf(radius));
        g.setStroke(Math.max(1, u(0.5f)), GLASS_LINE);
        return g;
    }

    /** Superellipse (n = 5) squircle, the zetaOS icon shape. */
    static Path squircle(float size) {
        Path p = new Path();
        float r = size / 2f;
        double e = 2.0 / 5.0;
        for (int i = 0; i < 64; i++) {
            double t = 2 * Math.PI * i / 64;
            double c = Math.cos(t), s = Math.sin(t);
            float x = (float) (r + r * Math.signum(c) * Math.pow(Math.abs(c), e));
            float y = (float) (r + r * Math.signum(s) * Math.pow(Math.abs(s), e));
            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
        }
        p.close();
        return p;
    }
}
