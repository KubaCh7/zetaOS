package com.zetaos.drop;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Base of the zetaOS settings pages (Figma "System · 06–08"): black page, big title,
 * dark grouped cards, gold icon pills, gold switches.
 */
abstract class ZetaPage extends Activity {

    static final int BG = 0xFF000000, CARD = 0xFF1C1C1E, LIQ = 0xFF050506;
    static final int SEP = 0xFF2C2C2E, GRAY = 0xFF8E8E93, CHEV = 0xFF5A5A5E;
    static final int G1 = 0xFFF0D79E, G2 = 0xFFA8844F, GOLD = 0xFFF2D18F, INK = 0xFF1F170A;

    protected LinearLayout root;
    protected float dp;
    protected Typeface body, medium, semi, bold;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        dp = getResources().getDisplayMetrics().density;
        body = Typeface.create("zeta-body", Typeface.NORMAL);
        medium = Typeface.create("zeta-body-medium", Typeface.NORMAL);
        semi = Typeface.create(medium, 600, false);
        bold = Typeface.create(Typeface.create("zeta-headline", Typeface.BOLD), 700, false);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setVerticalScrollBarEnabled(false);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(px(16), px(12), px(16), px(40));
        scroll.addView(root);
        setContentView(scroll);
    }

    int px(float v) { return Math.round(v * dp); }

    /** "‹ Ustawienia" back link and the big page title. */
    void header(String back, String title) {
        if (back != null) {
            LinearLayout b = new LinearLayout(this);
            b.setGravity(Gravity.CENTER_VERTICAL);
            b.addView(glyph(R.drawable.g_back, GOLD), new LinearLayout.LayoutParams(px(22), px(22)));
            TextView bt = text(back, 16, GOLD, medium);
            bt.setPadding(px(4), 0, 0, 0);
            b.addView(bt);
            b.setPadding(0, px(8), px(16), px(8));
            b.setOnClickListener(v -> finish());
            root.addView(b, wrap());
        } else {
            View gap = new View(this);
            root.addView(gap, new LinearLayout.LayoutParams(1, px(30)));
        }
        TextView t = text(title, 34, Color.WHITE, bold);
        t.setPadding(px(8), px(6), 0, px(16));
        root.addView(t);
    }

    static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout.LayoutParams fill() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    TextView text(String s, float sp, int color, Typeface tf) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTypeface(tf);
        t.setIncludeFontPadding(false);
        return t;
    }

    GradientDrawable round(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(px(r));
        return g;
    }

    GradientDrawable goldGrad(float r) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {G1, G2});
        g.setCornerRadius(px(r));
        return g;
    }

    ImageView glyph(int res, int tint) {
        ImageView v = new ImageView(this);
        Drawable d = getDrawable(res).mutate();
        d.setTint(tint);
        v.setImageDrawable(d);
        return v;
    }

    void section(String s) {
        TextView t = text(s.toUpperCase(L.locale()), 12, GRAY, semi);
        t.setLetterSpacing(0.06f);
        t.setPadding(px(16), px(26), 0, px(10));
        root.addView(t);
    }

    LinearLayout group() {
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setBackground(round(CARD, 22));
        g.setClipToOutline(true);
        LinearLayout.LayoutParams lp = fill();
        lp.topMargin = px(16);
        root.addView(g, lp);
        return g;
    }

    /** Icon pill, title (and subtitle); returns the row so callers add what goes right. */
    LinearLayout row(LinearLayout g, int icon, String title, String sub, boolean hi) {
        if (g.getChildCount() > 0) {
            View sep = new View(this);
            sep.setBackgroundColor(SEP);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
            lp.leftMargin = px(64);
            g.addView(sep, lp);
        }
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(px(14), 0, px(14), 0);
        r.setMinimumHeight(px(60));
        r.setBackground(getDrawable(android.R.drawable.list_selector_background));
        FrameLayout pill = new FrameLayout(this);
        pill.setBackground(hi ? goldGrad(11) : round(LIQ, 11));
        pill.addView(glyph(icon, hi ? INK : GOLD), new FrameLayout.LayoutParams(px(20), px(20), Gravity.CENTER));
        r.addView(pill, new LinearLayout.LayoutParams(px(36), px(36)));
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(text(title, 16, Color.WHITE, medium));
        if (sub != null) {
            TextView s = text(sub, 13, GRAY, body);
            s.setPadding(0, px(4), 0, 0);
            tx.addView(s);
        }
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tl.leftMargin = px(14);
        r.addView(tx, tl);
        g.addView(r, fill());
        return r;
    }

    /** Row that opens something, with an optional value on the right. */
    TextView linkRow(LinearLayout g, int icon, String title, String sub, String value, boolean hi, Runnable open) {
        LinearLayout r = row(g, icon, title, sub, hi);
        TextView v = text(value == null ? "" : value, 15, GRAY, body);
        v.setPadding(0, 0, px(6), 0);
        r.addView(v, wrap());
        r.addView(glyph(R.drawable.g_chev, CHEV), new LinearLayout.LayoutParams(px(18), px(18)));
        r.setOnClickListener(x -> open.run());
        return v;
    }

    Toggle toggleRow(LinearLayout g, int icon, String title, String sub, boolean on, Toggle.Listener l) {
        LinearLayout r = row(g, icon, title, sub, false);
        Toggle t = new Toggle(this, on);
        r.addView(t, new LinearLayout.LayoutParams(px(50), px(30)));
        r.setOnClickListener(v -> { t.set(!t.on); l.changed(t.on); });
        return t;
    }

    void open(Intent i) {
        try {
            startActivity(i);
        } catch (ActivityNotFoundException | SecurityException e) {
            try { startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)); }
            catch (ActivityNotFoundException ignored) { }
        }
    }

    void open(String action) { open(new Intent(action)); }

    /** Gold switch, the same as on the Kropla page. */
    static final class Toggle extends View {
        interface Listener { void changed(boolean on); }
        boolean on;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Toggle(Context c, boolean on) { super(c); this.on = on; }

        void set(boolean v) { on = v; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            r.set(0, 0, w, h);
            if (on) p.setShader(new LinearGradient(0, 0, w, 0, G1, G2, Shader.TileMode.CLAMP));
            else { p.setShader(null); p.setColor(0xFF3A3A3C); }
            c.drawRoundRect(r, h / 2, h / 2, p);
            p.setShader(null);
            p.setColor(on ? INK : Color.WHITE);
            c.drawCircle(on ? w - h / 2 : h / 2, h / 2, h / 2 - h / 10, p);
        }
    }
}
