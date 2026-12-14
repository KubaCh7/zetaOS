package com.zetaos.apps;

import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The building blocks of the zetaOS app mockup (docs/mockups/aplikacje-szklo.html), one function each. */
final class Ux {
    private Ux() {}

    static LinearLayout.LayoutParams lp(ZetaPage p, int w, int h, float topDp) {
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(w, h);
        l.topMargin = p.px(topDp);
        return l;
    }

    /** Adds a view to the page with the 12 dp gap of the mockup above it. */
    static <T extends View> T add(ZetaPage p, T v) {
        p.root.addView(v, lp(p, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 12));
        return v;
    }

    /** The big page title in Space Grotesk, and an optional pill on the right. */
    static LinearLayout title(ZetaPage p, String t, View right) {
        LinearLayout r = new LinearLayout(p);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(p.px(8), p.px(14), p.px(8), p.px(4));
        TextView tt = p.text(t, 34, Color.WHITE, p.bold);
        r.addView(tt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (right != null) r.addView(right);
        p.root.addView(r, new LinearLayout.LayoutParams(-1, -2));
        return r;
    }

    /** 36 dp square pill with a glyph: dark, or the gold gradient. */
    static FrameLayout pill(ZetaPage p, int icon, boolean gold, Runnable click) {
        FrameLayout f = new FrameLayout(p);
        f.setBackground(gold ? p.goldGrad(11) : p.round(0x73000000, 11));
        f.addView(p.glyph(icon, gold ? ZetaPage.INK : ZetaPage.GOLD), new FrameLayout.LayoutParams(p.px(20), p.px(20), Gravity.CENTER));
        f.setLayoutParams(new LinearLayout.LayoutParams(p.px(36), p.px(36)));
        if (click != null) f.setOnClickListener(v -> click.run());
        return f;
    }

    /** The segmented bar: black glass, the chosen option on the gold gradient. */
    static Segmented seg(ZetaPage p, String[] opts, int sel, Segmented.Pick l) {
        Segmented s = new Segmented(p, opts, sel, p.px(3), p.px(11), 13, ZetaPage.GRAY);
        s.setBackground(p.round(0x66000000, 14));
        s.setListener(l);
        p.root.addView(s, lp(p, -1, p.px(42), 12));
        return s;
    }

    /** The search pill: a magnifier and a field. The field is returned so pages can listen to it. */
    static EditText search(ZetaPage p, String hint) {
        LinearLayout r = new LinearLayout(p);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(p.glass(24));
        r.setPadding(p.px(16), 0, p.px(16), 0);
        r.addView(p.glyph(R.drawable.g_search, ZetaPage.GOLD), new LinearLayout.LayoutParams(p.px(20), p.px(20)));
        EditText e = new EditText(p);
        e.setHint(hint);
        e.setHintTextColor(ZetaPage.GRAY);
        e.setTextColor(Color.WHITE);
        e.setTextSize(16);
        e.setSingleLine(true);
        e.setBackground(null);
        e.setPadding(p.px(12), 0, 0, 0);
        e.setTypeface(p.body);
        r.addView(e, new LinearLayout.LayoutParams(0, -1, 1f));
        p.root.addView(r, lp(p, -1, p.px(48), 12));
        return e;
    }

    /** A glass card (list container) with the mockup's 12 dp gap above. */
    static LinearLayout card(ZetaPage p) {
        LinearLayout g = new LinearLayout(p);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setBackground(p.glass(22));
        g.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        g.setClipToOutline(true);
        p.root.addView(g, lp(p, -1, -2, 12));
        return g;
    }

    static void sep(ZetaPage p, LinearLayout g, int leftDp) {
        if (g.getChildCount() == 0) return;
        View s = new View(p);
        s.setBackgroundColor(ZetaPage.SEP);
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, 1);
        l.leftMargin = p.px(leftDp);
        g.addView(s, l);
    }

    /** Avatar (initials), glyph pill or nothing on the left; title and subtitle; time or value on the right. */
    static LinearLayout row(ZetaPage p, LinearLayout g, String avatar, int icon, String title, String sub, String right, boolean boldTitle) {
        sep(p, g, 64);
        LinearLayout r = new LinearLayout(p);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(p.px(14), p.px(12), p.px(14), p.px(12));
        r.setBackground(ZetaPage.press());
        if (avatar != null) {
            TextView a = p.text(avatar, 17, ZetaPage.INK, p.bold);
            a.setGravity(Gravity.CENTER);
            a.setBackground(p.goldGrad(22));
            r.addView(a, new LinearLayout.LayoutParams(p.px(44), p.px(44)));
        } else if (icon != 0) {
            FrameLayout pl = new FrameLayout(p);
            pl.setBackground(p.round(0x73000000, 11));
            pl.addView(p.glyph(icon, ZetaPage.GOLD), new FrameLayout.LayoutParams(p.px(20), p.px(20), Gravity.CENTER));
            r.addView(pl, new LinearLayout.LayoutParams(p.px(36), p.px(36)));
        }
        LinearLayout tx = new LinearLayout(p);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(p.text(title, 16, Color.WHITE, boldTitle ? p.semi : p.medium));
        if (sub != null && !sub.isEmpty()) {
            TextView s = p.text(sub, 13, ZetaPage.GRAY, p.body);
            s.setPadding(0, p.px(3), 0, 0);
            tx.addView(s);
        }
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tl.leftMargin = p.px(14);
        r.addView(tx, tl);
        if (right != null) r.addView(p.text(right, 12, ZetaPage.GRAY, p.body));
        g.addView(r, new LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }

    /** Small gray capitals over a card ("DZIŚ", "KATEGORIE"). */
    static TextView label(ZetaPage p, String s) {
        TextView t = p.text(s.toUpperCase(L.locale()), 12, ZetaPage.GRAY, p.semi);
        t.setLetterSpacing(0.04f);
        t.setPadding(p.px(6), p.px(4), 0, 0);
        p.root.addView(t, lp(p, -1, -2, 12));
        return t;
    }

    /** The floating glass bar at the bottom with four glyphs; the chosen one on gold. */
    static LinearLayout tabBar(ZetaPage p, int[] icons, int sel, Segmented.Pick l) {
        LinearLayout b = new LinearLayout(p);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(p.px(8), p.px(8), p.px(8), p.px(8));
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(0xEB0E0E11);
        g.setCornerRadius(p.px(32));
        g.setStroke(Math.max(1, p.px(1)), 0x1FFFFFFF);
        b.setBackground(g);
        for (int i = 0; i < icons.length; i++) {
            final int idx = i;
            FrameLayout t = new FrameLayout(p);
            if (i == sel) t.setBackground(p.goldGrad(24));
            t.addView(p.glyph(icons[i], i == sel ? ZetaPage.INK : ZetaPage.GOLD), new FrameLayout.LayoutParams(p.px(24), p.px(24), Gravity.CENTER));
            t.setOnClickListener(v -> l.picked(idx));
            b.addView(t, new LinearLayout.LayoutParams(0, p.px(48), 1f));
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, p.px(64), Gravity.BOTTOM);
        lp.setMargins(p.px(16), 0, p.px(16), p.px(16));
        p.overlay.addView(b, lp);
        return b;
    }

    /** Space the scrolling content leaves at the bottom for a tab bar. */
    static void bottomRoom(ZetaPage p) {
        p.root.setPadding(p.root.getPaddingLeft(), p.root.getPaddingTop(), p.root.getPaddingRight(), p.px(110));
    }

    /** Big gold round button with a glyph (call, play). */
    static FrameLayout bigGold(ZetaPage p, int icon, int sizeDp, int glyphDp, Runnable click) {
        FrameLayout f = new FrameLayout(p);
        f.setBackground(p.goldGrad(sizeDp / 2f));
        f.addView(p.glyph(icon, ZetaPage.INK), new FrameLayout.LayoutParams(p.px(glyphDp), p.px(glyphDp), Gravity.CENTER));
        if (click != null) f.setOnClickListener(v -> click.run());
        return f;
    }

    /** A gold rounded tile with a dark glyph (the icon in a hero card). */
    static FrameLayout bigGoldTile(ZetaPage p, int icon) {
        FrameLayout f = new FrameLayout(p);
        f.setBackground(p.goldGrad(18));
        f.addView(p.glyph(icon, ZetaPage.INK), new FrameLayout.LayoutParams(p.px(30), p.px(30), Gravity.CENTER));
        return f;
    }
}
