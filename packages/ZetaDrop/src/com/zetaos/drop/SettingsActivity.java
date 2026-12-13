package com.zetaos.drop;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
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

/** "Kropla" settings, drawn after the Figma mockup "System · 07 Ustawienia · Kropla". */
public class SettingsActivity extends Activity implements SharedPreferences.OnSharedPreferenceChangeListener {

    private static final int BG = 0xFF000000, CARD = 0x1AFFFFFF, LIQ = 0xFF050506;
    private static final int SEP = 0x1FFFFFFF, GRAY = 0xFF8E8E93, CHEV = 0xFF5A5A5E;
    private static final int G1 = 0xFFF0D79E, G2 = 0xFFA8844F, GOLD = 0xFFF2D18F, INK = 0xFF1F170A;

    private SharedPreferences prefs;
    private LinearLayout root;
    private float dp;
    private Typeface body, medium, semi, bold;
    private LinearLayout styles, swatches;
    private final java.util.List<Runnable> segments = new java.util.ArrayList<>();
    private PreviewView preview;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        startService(new Intent(this, DropService.class));
        prefs = Prefs.get(this);
        dp = getResources().getDisplayMetrics().density;
        body = Typeface.create("zeta-body", Typeface.NORMAL);
        medium = Typeface.create("zeta-body-medium", Typeface.NORMAL);
        semi = Typeface.create(medium, 600, false);
        bold = Typeface.create(Typeface.create("zeta-headline", Typeface.BOLD), 700, false);
        getWindow().setBackgroundDrawable(Glass.page(this));
        if (!Glass.ready()) {
            // First page in this process: the blurred wallpaper arrives a moment later.
            Glass.warm(this, false, () -> {
                if (!isDestroyed()) getWindow().setBackgroundDrawable(Glass.page(this));
            });
        }
        getWindow().setStatusBarColor(0);
        getWindow().setNavigationBarColor(0);
        getWindow().getDecorView().setSystemUiVisibility(android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(px(16), px(12), px(16), px(40));
        scroll.addView(root);
        setContentView(scroll);

        // ‹ Ustawienia
        LinearLayout back = new LinearLayout(this);
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.addView(glyph(R.drawable.g_back, GOLD), new LinearLayout.LayoutParams(px(22), px(22)));
        TextView bt = text(L.t("Ustawienia", "Settings"), 16, GOLD, medium);
        bt.setPadding(px(4), 0, 0, 0);
        back.addView(bt);
        back.setPadding(0, px(8), px(16), px(8));
        back.setOnClickListener(v -> finish());
        root.addView(back, wrap());

        TextView title = text(L.t("Kropla", "Drop"), 34, Color.WHITE, bold);
        title.setPadding(px(8), px(6), 0, px(16));
        root.addView(title);

        // Preview: tap to play the music state for real.
        preview = new PreviewView(this);
        preview.setOnClickListener(v -> demo(DropView.Kind.MUSIC));
        root.addView(preview, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(124)));

        section(L.t("Styl systemu", "System style"));
        styles = new LinearLayout(this);
        root.addView(styles, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(112)));
        swatches = new LinearLayout(this);
        swatches.setGravity(Gravity.CENTER_VERTICAL);
        swatches.setBackground(Glass.panel(0x17FFFFFF, px(22)));
        swatches.setPadding(px(10), 0, px(10), 0);
        LinearLayout.LayoutParams swl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(56));
        swl.topMargin = px(10);
        root.addView(swatches, swl);
        fillStyles();

        section(L.t("Zachowanie", "Behaviour"));
        LinearLayout g = group();
        toggleRow(g, R.drawable.g_drop, L.t("Kropla na górze", "Drop at the top"), null, Prefs.ENABLED, true);
        toggleRow(g, R.drawable.g_drop, L.t("Mała kropla w spoczynku", "Small drop when idle"),
                L.t("Wyłącz, żeby kropla znikała", "Off: the drop hides when idle"), Prefs.REST, false);
        toggleRow(g, R.drawable.g_speaker, L.t("Głośność w kropli", "Volume in the drop"),
                L.t("Zamiast panelu Androida", "Instead of the Android panel"), Prefs.ACT_VOLUME, false);
        toggleRow(g, R.drawable.g_bell, L.t("Powiadomienia w kropli", "Notifications in the drop"), null, Prefs.ACT_NOTIFICATION, false);
        toggleRow(g, R.drawable.g_speaker, L.t("Wibracja przy głośności", "Tick on volume steps"), null, Prefs.HAPTIC, false);
        toggleRow(g, R.drawable.g_drop, L.t("Szybkie ustawienia z kropli", "Quick settings from the drop"),
                L.t("Pociągnij kroplę w dół", "Pull the drop down"), Prefs.QS, false);
        toggleRow(g, R.drawable.g_phone, L.t("Połączenia w kropli", "Calls in the drop"), null, Prefs.ACT_CALL, false);
        toggleRow(g, R.drawable.g_music, L.t("Muzyka", "Music"), null, Prefs.ACT_MUSIC, false);
        toggleRow(g, R.drawable.g_battery, L.t("Ładowanie", "Charging"), null, Prefs.ACT_CHARGE, false);
        toggleRow(g, R.drawable.g_low, L.t("Słaba bateria", "Low battery"), null, Prefs.ACT_LOW, false);
        toggleRow(g, R.drawable.g_clock, L.t("Minutnik", "Timer"), null, Prefs.ACT_TIMER, false);
        toggleRow(g, R.drawable.g_lock, L.t("Odblokowanie", "Unlock"), null, Prefs.ACT_UNLOCK, false);

        section(L.t("Rozmiar kropli", "Drop size"));
        segmented(Prefs.SIZE, "auto", new String[] {"small", "medium", "large", "auto"},
                new String[] {L.t("Mała", "Small"), L.t("Średnia", "Medium"), L.t("Duża", "Large"), "Auto"});
        section(L.t("Animacja", "Animation"));
        segmented(Prefs.FEEL, "spring", new String[] {"spring", "smooth", "fast"},
                new String[] {L.t("Sprężysta", "Springy"), L.t("Płynna", "Smooth"), L.t("Szybka", "Fast")});
        section(L.t("Czas wyświetlania", "Show time"));
        segmented(Prefs.DURATION, "normal", new String[] {"short", "normal", "long"},
                new String[] {L.t("Krótko", "Short"), L.t("Normalnie", "Normal"), L.t("Długo", "Long")});

        section(L.t("Stany kropli", "Drop states"));
        LinearLayout d = group();
        demoRow(d, R.drawable.g_music, L.t("Muzyka (kropla)", "Music (drop)"), DropView.Kind.MUSIC, true);
        demoRow(d, R.drawable.g_card, L.t("Muzyka (karta)", "Music (card)"), DropView.Kind.MUSIC_CARD, false);
        demoRow(d, R.drawable.g_phone, L.t("Połączenie", "Call"), DropView.Kind.CALL, false);
        demoRow(d, R.drawable.g_bell, L.t("Powiadomienie", "Notification"), DropView.Kind.NOTIFICATION, false);
        demoRow(d, R.drawable.g_clock, L.t("Minutnik", "Timer"), DropView.Kind.TIMER, false);
        demoRow(d, R.drawable.g_battery, L.t("Ładowanie", "Charging"), DropView.Kind.CHARGE, false);
        demoRow(d, R.drawable.g_low, L.t("Słaba bateria", "Low battery"), DropView.Kind.LOW, false);
        demoRow(d, R.drawable.g_two, L.t("Dwie aktywności", "Two activities"), DropView.Kind.TWO, false);
        demoRow(d, R.drawable.g_speaker, L.t("Głośność", "Volume"), DropView.Kind.VOLUME, false);
        demoRow(d, R.drawable.g_lock, L.t("Odblokowanie", "Unlock"), DropView.Kind.UNLOCK, false);

        prefs.registerOnSharedPreferenceChangeListener(this);
    }

    @Override
    protected void onDestroy() {
        prefs.unregisterOnSharedPreferenceChangeListener(this);
        super.onDestroy();
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        if (Prefs.MODE.equals(key) || Prefs.ACCENT.equals(key)) {
            fillStyles();
            preview.invalidate();
            root.invalidate();
            for (int i = 0; i < root.getChildCount(); i++) invalidateAll(root.getChildAt(i));
        }
        for (Runnable r : segments) r.run();
    }

    // ----------------------------------------------------------------- parts

    private int px(float v) { return Math.round(v * dp); }

    private boolean colorMode() { return "color".equals(Prefs.mode(prefs)); }

    private void invalidateAll(View v) {
        v.invalidate();
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) invalidateAll(g.getChildAt(i));
        }
    }

    /** Gold pair for the gold/black styles, the chosen color for "custom". */
    private int[] accentPair() {
        if ("custom".equals(Prefs.mode(prefs))) {
            int c = Prefs.accent(prefs);
            return new int[] {DropView.Palette.mix(c, 0xFFFFFFFF, 0.28f), DropView.Palette.mix(c, 0xFF000000, 0.32f)};
        }
        return new int[] {G1, G2};
    }

    private static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private TextView text(String s, float sp, int color, Typeface tf) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTypeface(tf);
        t.setIncludeFontPadding(false);
        return t;
    }

    private GradientDrawable round(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(px(r));
        return g;
    }

    private GradientDrawable goldGrad(float r) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {G1, G2});
        g.setCornerRadius(px(r));
        return g;
    }

    private ImageView glyph(int res, int tint) {
        ImageView v = new ImageView(this);
        Drawable d = getDrawable(res).mutate();
        d.setTint(tint);
        v.setImageDrawable(d);
        return v;
    }

    private void section(String s) {
        TextView t = text(s.toUpperCase(L.locale()), 12, GRAY, semi);
        t.setLetterSpacing(0.06f);
        t.setPadding(px(16), px(26), 0, px(10));
        root.addView(t);
    }

    private LinearLayout group() {
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setBackground(Glass.panel(0x17FFFFFF, px(22)));
        g.setClipToOutline(true);
        root.addView(g, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return g;
    }

    /** Icon pill, title (and subtitle), then whatever goes on the right. */
    private LinearLayout row(LinearLayout g, int icon, String title, String sub, boolean hi) {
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

        FrameLayout pill = new FrameLayout(this);
        pill.setBackground(hi ? goldGrad(11) : round(LIQ, 11));
        ImageView ic = glyph(icon, hi ? INK : GOLD);
        FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(px(20), px(20), Gravity.CENTER);
        pill.addView(ic, il);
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
        g.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }

    private void toggleRow(LinearLayout g, int icon, String title, String sub, String key, boolean hi) {
        LinearLayout r = row(g, icon, title, sub, hi);
        Toggle t = new Toggle(this, prefs.getBoolean(key, true));
        r.addView(t, new LinearLayout.LayoutParams(px(50), px(30)));
        r.setOnClickListener(v -> {
            t.set(!t.on);
            prefs.edit().putBoolean(key, t.on).apply();
        });
    }

    private void demoRow(LinearLayout g, int icon, String title, DropView.Kind kind, boolean hi) {
        LinearLayout r = row(g, icon, title, null, hi);
        r.addView(glyph(R.drawable.g_chev, CHEV), new LinearLayout.LayoutParams(px(18), px(18)));
        r.setOnClickListener(v -> demo(kind));
    }

    private void demo(DropView.Kind kind) {
        DropService s = DropService.instance;
        if (s != null) s.demo(kind);
    }

    /** Four style cards, a mini drop on each showing the row's two key colors. */
    private void fillStyles() {
        styles.removeAllViews();
        String mode = Prefs.mode(prefs);
        int acc = Prefs.accent(prefs);
        int[] accG = {DropView.Palette.mix(acc, 0xFFFFFFFF, 0.28f), DropView.Palette.mix(acc, 0xFF000000, 0.32f)};
        String[] keys = {"gold", "black", "color", "custom"};
        String[] names = {L.t("Złoty", "Gold"), L.t("Czarny", "Black"), L.t("Kolorowy", "Colored"), L.t("Własny", "Custom")};
        int[][] a = {{G1, G2}, {0xFFFF453A, 0xFFFF453A}, {0xFFE93C72, 0xFF7457D4}, accG};
        int[][] b = {{G1, G2}, {0xFF33D64A, 0xFF33D64A}, {0xFF30D158, 0xFF30D158}, accG};
        for (int i = 0; i < keys.length; i++) {
            boolean sel = keys[i].equals(mode);
            LinearLayout c = new LinearLayout(this);
            c.setOrientation(LinearLayout.VERTICAL);
            c.setGravity(Gravity.CENTER_HORIZONTAL);
            GradientDrawable bg = round(CARD, 20);
            if (sel) bg.setStroke(px(2), i == 3 ? acc : GOLD);
            c.setBackground(bg);
            c.setPadding(px(6), px(14), px(6), px(10));
            c.addView(new MiniDrop(this, a[i], b[i]), new LinearLayout.LayoutParams(px(58), px(24)));
            TextView n = text(names[i], 14, Color.WHITE, semi);
            n.setPadding(0, px(14), 0, 0);
            c.addView(n, wrap());
            TextView s = text(sel ? L.t("Wybrany", "Selected") : " ", 11, i == 3 ? acc : GOLD, medium);
            s.setPadding(0, px(5), 0, 0);
            c.addView(s, wrap());
            final String key = keys[i];
            c.setOnClickListener(v -> prefs.edit().putString(Prefs.MODE, key).apply());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i > 0) lp.leftMargin = px(8);
            styles.addView(c, lp);
        }
        // Color swatches for "Własny": tapping one also picks that style.
        swatches.removeAllViews();
        boolean custom = "custom".equals(mode);
        for (int col : Prefs.SWATCHES) {
            View dot = new View(this);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(col);
            if (custom && col == acc) d.setStroke(px(3), Color.WHITE);
            dot.setBackground(d);
            dot.setOnClickListener(v -> prefs.edit().putInt(Prefs.ACCENT, col).putString(Prefs.MODE, "custom").apply());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(30), 1f);
            lp.leftMargin = lp.rightMargin = px(5);
            swatches.addView(dot, lp);
        }
    }

    /** Segmented control: the chosen option is a capsule in the accent. */
    private void segmented(String key, String def, String[] keys, String[] names) {
        LinearLayout bar = new LinearLayout(this);
        bar.setBackground(Glass.panel(0x17FFFFFF, px(22)));
        bar.setPadding(px(4), px(4), px(4), px(4));
        root.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(48)));
        Runnable fill = () -> {
            bar.removeAllViews();
            String cur = prefs.getString(key, def);
            int[] ap = accentPair();
            for (int i = 0; i < keys.length; i++) {
                boolean sel = keys[i].equals(cur);
                TextView t = text(names[i], 14, sel ? INK : Color.WHITE, semi);
                t.setGravity(Gravity.CENTER);
                if (sel) {
                    GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, ap);
                    g.setCornerRadius(px(18));
                    t.setBackground(g);
                }
                final String k = keys[i];
                t.setOnClickListener(v -> prefs.edit().putString(key, k).apply());
                bar.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            }
        };
        segments.add(fill);
        fill.run();
    }

    // ----------------------------------------------------------------- views

    /** iOS-like switch: gold (green in the colored style) when on. */
    private final class Toggle extends View {
        boolean on;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Toggle(Context c, boolean on) { super(c); this.on = on; }

        void set(boolean v) { on = v; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            r.set(0, 0, w, h);
            int[] ap = accentPair();
            if (on && !colorMode()) p.setShader(new LinearGradient(0, 0, w, 0, ap[0], ap[1], Shader.TileMode.CLAMP));
            else { p.setShader(null); p.setColor(on ? 0xFF30D158 : 0xFF3A3A3C); }
            c.drawRoundRect(r, h / 2, h / 2, p);
            p.setShader(null);
            p.setColor(on && !colorMode() ? INK : Color.WHITE);
            float k = h / 2 - px(3);
            c.drawCircle(on ? w - h / 2 : h / 2, h / 2, k, p);
        }
    }

    /** Small black pill with two colored dots, one per style card. */
    private final class MiniDrop extends View {
        private final int[] a, b;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        MiniDrop(Context c, int[] a, int[] b) { super(c); this.a = a; this.b = b; }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            r.set(0, 0, w, h);
            p.setShader(null);
            p.setColor(LIQ);
            c.drawRoundRect(r, h / 2, h / 2, p);
            float d = h * 0.62f, cy = h / 2;
            dot(c, h / 2, cy, d / 2, a);
            dot(c, w - h / 2, cy, d / 2, b);
        }

        private void dot(Canvas c, float cx, float cy, float rad, int[] g) {
            p.setShader(new LinearGradient(cx - rad, 0, cx + rad, 0, g[0], g[1], Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, rad, p);
        }
    }

    /** Dark gold card with the music drop in the chosen style. */
    private final class PreviewView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        PreviewView(Context c) { super(c); }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            DropView.Palette pal = Prefs.palette(prefs);
            r.set(0, 0, w, h);
            p.setShader(new LinearGradient(0, 0, w, h, 0xFF2A2216, 0xFF0E0C08, Shader.TileMode.CLAMP));
            c.drawRoundRect(r, px(24), px(24), p);
            p.setShader(null);

            float pw = Math.min(w - px(60), px(260)), ph = px(56);
            float l = (w - pw) / 2, t = px(18);
            r.set(l, t, l + pw, t + ph);
            p.setColor(LIQ);
            c.drawRoundRect(r, ph / 2, ph / 2, p);

            float cs = px(40), cx = l + px(8), cy = t + (ph - cs) / 2;
            p.setShader(new LinearGradient(cx, 0, cx + cs, 0, pal.cover[0], pal.cover[1], Shader.TileMode.CLAMP));
            r.set(cx, cy, cx + cs, cy + cs);
            c.drawRoundRect(r, px(11), px(11), p);
            p.setShader(null);

            p.setColor(Color.WHITE);
            p.setTextSize(px(14));
            p.setTypeface(semi);
            c.drawText(L.t("Nocne miasto", "Night city"), cx + cs + px(12), t + px(25), p);
            p.setColor(GRAY);
            p.setTextSize(px(12));
            p.setTypeface(body);
            c.drawText("zeta beats", cx + cs + px(12), t + px(42), p);

            float bx = l + pw - px(66), by = t + ph / 2 - px(2);
            p.setColor(0xFF323233);
            r.set(bx, by, bx + px(48), by + px(4));
            c.drawRoundRect(r, px(2), px(2), p);
            p.setColor(pal.progress);
            r.set(bx, by, bx + px(30), by + px(4));
            c.drawRoundRect(r, px(2), px(2), p);

            p.setColor(GOLD);
            p.setTextSize(px(10));
            p.setTypeface(semi);
            p.setLetterSpacing(0.12f);
            c.drawText(L.t("PODGLĄD · DOTKNIJ", "PREVIEW · TAP"), px(16), h - px(14), p);
            p.setLetterSpacing(0f);
        }
    }
}
