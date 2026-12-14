package com.zetaos.apps;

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
import android.content.res.ColorStateList;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;

/**
 * Base of the zetaOS settings pages (Figma "System · 06–08"): black page, big title,
 * dark grouped cards, gold icon pills, gold switches.
 */
abstract class ZetaPage extends Activity {

    static final int BG = 0xFF000000, CARD = 0x17FFFFFF, LIQ = 0x59000000;
    static final int SEP = 0x1FFFFFFF, GRAY = 0xFF8E8E93, CHEV = 0xFF5A5A5E;
    static final int G1 = 0xFFF0D79E, G2 = 0xFFA8844F, GOLD = 0xFFF2D18F, INK = 0xFF1F170A;

    protected LinearLayout root;
    protected float dp;

    /** How many zetaOS settings pages are on screen right now (0 or 1). */
    static int visible;
    private boolean resumed;

    /** Things that went wrong on any page (a refused write, a link with no target). Newest last. */
    private static final List<String> errors = new ArrayList<>();

    static void fail(String what, Throwable t) {
        android.util.Log.w("ZetaSettings", what, t);
        synchronized (errors) {
            if (errors.size() >= 20) errors.remove(0);
            errors.add(what + (t == null ? "" : ": " + t.getClass().getSimpleName()));
        }
    }

    /** Rows of this page, kept so tests can read their state and check where links lead. */
    private static final class Link {
        final String title; final Runnable open;
        Link(String title, Runnable open) { this.title = title; this.open = open; }
    }
    private final List<Link> links = new ArrayList<>();
    private final List<Toggle> toggles = new ArrayList<>();
    private final List<String> toggleTitles = new ArrayList<>();
    private boolean probing;
    private Intent probed;
    /** Set while a page fills a live list (networks, devices): those rows are not kept. */
    protected boolean listing;
    protected Typeface body, medium, semi, bold;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        dp = getResources().getDisplayMetrics().density;
        body = Typeface.create("zeta-body", Typeface.NORMAL);
        medium = Typeface.create("zeta-body-medium", Typeface.NORMAL);
        semi = Typeface.create(medium, 600, false);
        bold = Typeface.create(Typeface.create("zeta-headline", Typeface.BOLD), 700, false);
        Ui.Accent.load(Prefs.get(this)); // switches, sliders and segments follow the system style
        background();
        if (!Glass.ready()) {
            // First page in this process: the blurred wallpaper arrives a moment later.
            Glass.warm(this, false, () -> {
                if (!isDestroyed()) background();
            });
        }
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        ScrollView scroll = new ScrollView(this);
        scroll.setId(R.id.zeta_scroll); // keeps the scroll position when the page is rebuilt
        scroll.setFitsSystemWindows(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(px(16), px(12), px(16), px(40));
        scroll.addView(root);
        FrameLayout frame = new FrameLayout(this);
        frame.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        overlay = new FrameLayout(this);
        overlay.setFitsSystemWindows(true);
        frame.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        setContentView(frame);
    }

    /** Things that float over the page (a tab bar, a button), above the scrolling content. */
    protected FrameLayout overlay;

    /** The blurred wallpaper under a dark film, so the glass cards stand out like in the mockup. */
    protected void background() {
        getWindow().setBackgroundDrawable(new android.graphics.drawable.LayerDrawable(new Drawable[] {Glass.page(this), new ColorDrawable(0xBD000000)}));
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        visible++;
    }

    @Override
    protected void onPause() {
        resumed = false;
        visible = Math.max(0, visible - 1);
        super.onPause();
    }

    int px(float v) { return Math.round(v * dp); }

    /** Soft white highlight under the finger, clipped to the rounded card. */
    static Drawable press() {
        return new RippleDrawable(ColorStateList.valueOf(0x24FFFFFF), null, new ColorDrawable(0xFFFFFFFF));
    }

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

    /** Liquid glass card over the blurred wallpaper. */
    Drawable glass(float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x1CFFFFFF);
        g.setCornerRadius(px(r));
        g.setStroke(Math.max(1, px(1)), 0x14FFFFFF);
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
        g.setBackground(glass(22));
        g.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        g.setClipToOutline(true); // the press highlight follows the rounded corners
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
        r.setBackground(press());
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
        if (!listing) links.add(new Link(title, open));
        return v;
    }

    Toggle toggleRow(LinearLayout g, int icon, String title, String sub, boolean on, Toggle.Listener l) {
        return toggleRow(g, icon, title, sub, false, on, l);
    }

    Toggle toggleRow(LinearLayout g, int icon, String title, String sub, boolean hi, boolean on, Toggle.Listener l) {
        LinearLayout r = row(g, icon, title, sub, hi);
        Toggle t = new Toggle(this, on);
        r.addView(t, new LinearLayout.LayoutParams(px(50), px(30)));
        r.setOnClickListener(v -> { t.set(!t.on); l.changed(t.on); });
        toggles.add(t);
        toggleTitles.add(title);
        return t;
    }

    /** Row with a plain value on the right, nothing to tap. */
    TextView infoRow(LinearLayout g, int icon, String title, String value) {
        LinearLayout r = row(g, icon, title, null, false);
        r.setBackground(null);
        TextView v = text(value == null ? "" : value, 15, GRAY, body);
        r.addView(v, wrap());
        return v;
    }

    interface Pick { void picked(int i); }

    /** Title over a row of options; the chosen one sits on a glass pill that slides. sel -1: none. */
    Segmented segRow(LinearLayout g, String title, String[] opts, int sel, Pick l) {
        if (g.getChildCount() > 0) {
            View sep = new View(this);
            sep.setBackgroundColor(SEP);
            g.addView(sep, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(16), px(14), px(16), px(14));
        box.addView(text(title, 16, Color.WHITE, medium));
        Segmented bar = new Segmented(this, opts, sel, px(3), px(11), 13, GRAY);
        bar.setBackground(round(0x47000000, 14));
        bar.setListener(l::picked);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(40));
        bl.topMargin = px(12);
        box.addView(bar, bl);
        g.addView(box, fill());
        return bar;
    }

    /** Slider inside a group, with a small title. */
    Slider sliderRow(LinearLayout g, int icon, String title, float value, Slider.Listener l) {
        if (g.getChildCount() > 0) {
            View sep = new View(this);
            sep.setBackgroundColor(SEP);
            g.addView(sep, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(16), px(14), px(16), px(16));
        box.addView(text(title, 16, Color.WHITE, medium));
        Slider s = new Slider(this, icon, value);
        s.setListener(l);
        // 44 dp pill plus 4 dp for it to swell into under the finger
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(48));
        sl.topMargin = px(12);
        box.addView(s, sl);
        g.addView(box, fill());
        return s;
    }

    /** Big glass card at the top of a page: glyph, big value, caption. */
    TextView[] hero(int icon, String big, String caption) {
        LinearLayout h = new LinearLayout(this);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setBackground(glass(26));
        h.setPadding(px(20), px(20), px(20), px(20));
        FrameLayout pill = new FrameLayout(this);
        pill.setBackground(goldGrad(18));
        pill.addView(glyph(icon, INK), new FrameLayout.LayoutParams(px(30), px(30), Gravity.CENTER));
        h.addView(pill, new LinearLayout.LayoutParams(px(58), px(58)));
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        TextView b = text(big, 30, Color.WHITE, bold);
        TextView c = text(caption, 14, GRAY, body);
        c.setPadding(0, px(6), 0, 0);
        tx.addView(b);
        tx.addView(c);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tl.leftMargin = px(16);
        h.addView(tx, tl);
        root.addView(h, fill());
        return new TextView[] {b, c};
    }

    /** Small caption under a group. */
    void note(String s) {
        TextView t = text(s, 13, GRAY, body);
        t.setPadding(px(16), px(8), px(16), 0);
        t.setLineSpacing(0, 1.2f);
        root.addView(t);
    }

    boolean sysOn(String key, int def) {
        return android.provider.Settings.System.getInt(getContentResolver(), key, def) != 0;
    }

    void sysPut(String key, int v) {
        try { android.provider.Settings.System.putInt(getContentResolver(), key, v); }
        catch (RuntimeException e) { fail("system setting " + key, e); }
    }

    boolean secOn(String key, int def) {
        return android.provider.Settings.Secure.getInt(getContentResolver(), key, def) != 0;
    }

    void secPut(String key, int v) {
        try { android.provider.Settings.Secure.putInt(getContentResolver(), key, v); }
        catch (RuntimeException e) { fail("secure setting " + key, e); }
    }

    void open(Intent i) {
        try {
            startActivity(i);
        } catch (ActivityNotFoundException | SecurityException e) {
            // Say so instead of dropping the user on some other page.
            fail("open " + (i.getAction() != null ? i.getAction() : String.valueOf(i.getComponent())), e);
            android.widget.Toast.makeText(this, L.t("Nie można otworzyć tej strony", "Cannot open this page"),
                    android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    /** While the test hook checks links, starting an activity only records where it would go. */
    @Override
    public void startActivityForResult(Intent intent, int requestCode, Bundle options) {
        if (probing) { probed = intent; return; }
        super.startActivityForResult(intent, requestCode, options);
    }

    /**
     * State for the test scripts, one zeta.key=value per line:
     *   adb shell dumpsys activity com.zetaos.drop/.DisplayActivity --zeta
     *   adb shell dumpsys activity com.zetaos.drop/.DisplayActivity --zeta links
     * "links" also says where every link row leads and whether that page exists and may
     * be opened, without tapping anything. Counts and states only, nothing personal.
     */
    @Override
    public void dump(String prefix, FileDescriptor fd, PrintWriter w, String[] args) {
        boolean only = args != null && args.length > 0 && "--zeta".equals(args[0]);
        if (!only) super.dump(prefix, fd, w, args);
        z(w, prefix, "page", getClass().getSimpleName());
        z(w, prefix, "resumed", resumed);
        z(w, prefix, "locale", java.util.Locale.getDefault().toLanguageTag());
        z(w, prefix, "backdrop", Glass.ready());
        z(w, prefix, "sfblur", Glass.sfBlur());
        z(w, prefix, "rows", links.size() + toggles.size());
        for (int i = 0; i < toggles.size(); i++) {
            int[] at = new int[2];
            Toggle t = toggles.get(i);
            t.getLocationOnScreen(at);
            z(w, prefix, "toggle." + i, t.on + " at=" + (at[0] + t.getWidth() / 2) + "," + (at[1] + t.getHeight() / 2)
                    + " title=" + toggleTitles.get(i));
        }
        dumpState(prefix, w);
        if (args != null && args.length > 1 && "links".equals(args[1])) dumpLinks(prefix, w);
        synchronized (errors) {
            z(w, prefix, "errors", errors.size());
            for (int i = 0; i < errors.size(); i++) z(w, prefix, "err." + i, errors.get(i));
        }
    }

    /** Pages add their own lines here (counts and states, never names or addresses). */
    void dumpState(String prefix, PrintWriter w) { }

    private void dumpLinks(String prefix, PrintWriter w) {
        for (int i = 0; i < links.size(); i++) {
            Link l = links.get(i);
            probed = null;
            probing = true;
            try {
                l.open.run();
            } catch (RuntimeException e) {
                fail("link " + l.title, e);
            } finally {
                probing = false;
            }
            Intent in = probed;
            if (in != null && Intent.ACTION_CHOOSER.equals(in.getAction())
                    && in.getParcelableExtra(Intent.EXTRA_INTENT) instanceof Intent) {
                in = in.getParcelableExtra(Intent.EXTRA_INTENT);
            }
            String state = "NONE", target = "";
            if (in != null) {
                target = in.getComponent() != null ? in.getComponent().flattenToShortString()
                        : String.valueOf(in.getAction());
                android.content.pm.ResolveInfo ri = getPackageManager().resolveActivity(in, 0);
                if (ri == null || ri.activityInfo == null) state = "MISSING";
                else {
                    android.content.pm.ActivityInfo ai = ri.activityInfo;
                    boolean own = getPackageName().equals(ai.packageName);
                    boolean allowed = ai.permission == null
                            || checkSelfPermission(ai.permission) == android.content.pm.PackageManager.PERMISSION_GRANTED;
                    state = (own || ai.exported) && allowed ? "OK" : "DENIED";
                }
            }
            z(w, prefix, "link." + i, state + " target=" + target + " title=" + l.title);
        }
    }

    static void z(PrintWriter w, String prefix, String key, Object value) {
        w.println(prefix + "zeta." + key + "="
                + String.valueOf(value).replace('\n', ' ').replace('\r', ' '));
    }

    void open(String action) { open(new Intent(action)); }

    /** zetaOS Tapety when it is installed, Android's own picker when it is not. */
    Intent wallpaperIntent() {
        Intent walls = new Intent().setClassName("com.zetaos.walls", "com.zetaos.walls.WallsActivity");
        if (getPackageManager().resolveActivity(walls, 0) != null) return walls;
        return Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), L.t("Tapeta", "Wallpaper"));
    }


}
