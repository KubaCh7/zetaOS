package com.zetaos.home;

import android.content.Context;
import android.graphics.Color;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * The long-press menu: a card of liquid glass that grows out of what was pressed,
 * instead of Android's grey popup. Lives inside the home window, above everything else.
 */
final class GlassMenu {
    /** One line of the menu. A null label is a thin divider. */
    static final class Entry {
        final String label;
        final Runnable action;
        boolean checked, destructive;
        Drawable icon;

        Entry(String label, Runnable action) {
            this.label = label;
            this.action = action;
        }

        static Entry divider() { return new Entry(null, null); }
        Entry checked(boolean on) { checked = on; return this; }
        Entry destructive() { destructive = true; return this; }
        Entry icon(Drawable d) { icon = d; return this; }
    }

    private static final android.view.animation.Interpolator EASE =
            new android.view.animation.PathInterpolator(0.2f, 0.9f, 0.1f, 1f);
    private static final int RED = 0xFFFF453A;

    private final FrameLayout root, scrim;
    private final LinearLayout card;
    private final Runnable onDismiss;
    private boolean showing = true;

    private GlassMenu(FrameLayout root, FrameLayout scrim, LinearLayout card, Runnable onDismiss) {
        this.root = root;
        this.scrim = scrim;
        this.card = card;
        this.onDismiss = onDismiss;
    }

    boolean showing() { return showing; }

    /**
     * Shows the menu next to {@code anchor} (in the coordinates of {@code root}).
     * insets: status bar and navigation bar heights, so the card stays clear of them.
     */
    static GlassMenu show(FrameLayout root, RectF anchor, List<Entry> entries,
            int insetTop, int insetBottom, Runnable onDismiss) {
        Context c = root.getContext();
        FrameLayout scrim = new FrameLayout(c);
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Glass.sampled(c, card, 0x73101012, Ui.uf(22)).solid(0xF2101012));
        card.setClickable(true); // touches on the card do not fall through to the scrim
        card.setElevation(Ui.uf(12));
        final GlassMenu m = new GlassMenu(root, scrim, card, onDismiss);
        scrim.setOnClickListener(v -> m.dismiss());

        int w = Ui.u(250), rowH = Ui.u(46), h = 0;
        for (Entry e : entries) {
            if (e.label == null) {
                View line = new View(c);
                line.setBackgroundColor(Ui.GLASS_LINE);
                int lh = Math.max(1, Ui.u(0.5f));
                card.addView(line, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, lh));
                h += lh;
                continue;
            }
            card.addView(m.row(c, e), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, rowH));
            h += rowH;
        }
        float[] at = MenuPlacement.place(anchor.left, anchor.top, anchor.right, anchor.bottom, w, h,
                root.getWidth(), root.getHeight(), insetTop, insetBottom, Ui.uf(12), Ui.uf(8));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, h);
        lp.leftMargin = Math.round(at[0]);
        lp.topMargin = Math.round(at[1]);
        scrim.addView(card, lp);
        root.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        card.setPivotX(at[2]);
        card.setPivotY(at[3]);
        card.setScaleX(0.6f);
        card.setScaleY(0.6f);
        card.setAlpha(0f);
        card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(220).setInterpolator(EASE).withLayer().start();
        return m;
    }

    private View row(Context c, final Entry e) {
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(Ui.u(16), 0, Ui.u(14), 0);
        r.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x24FFFFFF), null,
                new android.graphics.drawable.ColorDrawable(0xFFFFFFFF)));
        TextView t = Ui.text(c, e.label, 15, e.destructive ? RED : Color.WHITE, Ui.medium());
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (e.icon != null) {
            ImageView iv = new ImageView(c);
            iv.setImageDrawable(e.icon);
            r.addView(iv, new LinearLayout.LayoutParams(Ui.u(22), Ui.u(22)));
        } else if (e.checked) {
            TextView mark = Ui.text(c, "✓", 16, Ui.ACCENT, Ui.semi());
            r.addView(mark);
        }
        r.setOnClickListener(v -> {
            if (!showing) return; // already closing: a second tap must not run it again
            dismiss();
            if (e.action != null) e.action.run();
        });
        return r;
    }

    /**
     * Adds lines under the existing ones (app shortcuts arrive a moment after the menu
     * opens). Under, never above: the rows already shown must not move under the finger.
     */
    void append(List<Entry> more) {
        if (!showing || more.isEmpty()) return;
        Context c = card.getContext();
        int rowH = Ui.u(46), add = 0;
        List<View> rows = new ArrayList<>();
        for (Entry e : more) {
            if (e.label == null) continue;
            rows.add(row(c, e));
            add += rowH;
        }
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) card.getLayoutParams();
        // Grow upwards when the card would leave the screen at the bottom.
        int room = root.getHeight() - Ui.u(12) - (lp.topMargin + lp.height);
        if (add > room) lp.topMargin = Math.max(Ui.u(12), lp.topMargin - (add - Math.max(0, room)));
        lp.height += add;
        for (int i = 0; i < rows.size(); i++) {
            card.addView(rows.get(i), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, rowH));
        }
        card.setLayoutParams(lp);
    }

    void dismiss() {
        if (!showing) return;
        showing = false;
        scrim.setClickable(false);
        card.animate().cancel();
        card.animate().alpha(0f).scaleX(0.9f).scaleY(0.9f).setDuration(140).withLayer()
                .withEndAction(() -> root.removeView(scrim)).start();
        if (onDismiss != null) onDismiss.run();
    }

    /** Removes the menu at once, with no animation (the screen is being rebuilt or left). */
    void dismissNow() {
        if (!showing) return;
        showing = false;
        card.animate().cancel();
        root.removeView(scrim);
        if (onDismiss != null) onDismiss.run();
    }
}
