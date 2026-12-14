package com.zetaos.drop;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

/** "Kropla" settings, drawn after the Figma mockup "System · 07 Ustawienia · Kropla". */
public class SettingsActivity extends ZetaPage implements SharedPreferences.OnSharedPreferenceChangeListener {

    private static final int DROP = 0xFF050506;

    private SharedPreferences prefs;
    private LinearLayout styles, swatches;
    private PreviewView preview;
    /** The three option bars, with the values behind their positions. */
    private final Map<String, Segmented> bars = new HashMap<>();
    private final Map<String, String[]> barKeys = new HashMap<>();
    private final Map<String, String> barDefaults = new HashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        BootReceiver.start(this);
        prefs = Prefs.get(this);
        header(L.t("Ustawienia", "Settings"), L.t("Kropla", "Drop"));

        // Preview: tap to play the music state for real.
        preview = new PreviewView(this);
        preview.setOnClickListener(v -> demo(DropView.Kind.MUSIC));
        root.addView(preview, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(124)));

        section(L.t("Styl systemu", "System style"));
        styles = new LinearLayout(this);
        root.addView(styles, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(112)));
        swatches = new LinearLayout(this);
        swatches.setGravity(Gravity.CENTER_VERTICAL);
        swatches.setBackground(glass(22));
        swatches.setPadding(px(10), 0, px(10), 0);
        LinearLayout.LayoutParams swl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(56));
        swl.topMargin = px(10);
        root.addView(swatches, swl);
        fillStyles();

        section(L.t("Zachowanie", "Behaviour"));
        LinearLayout g = group();
        pref(g, R.drawable.g_drop, L.t("Kropla na górze", "Drop at the top"), null, Prefs.ENABLED, true);
        pref(g, R.drawable.g_drop, L.t("Mała kropla w spoczynku", "Small drop when idle"),
                L.t("Wyłącz, żeby kropla znikała", "Off: the drop hides when idle"), Prefs.REST, false);
        pref(g, R.drawable.g_speaker, L.t("Głośność w kropli", "Volume in the drop"),
                L.t("Zamiast panelu Androida", "Instead of the Android panel"), Prefs.ACT_VOLUME, false);
        pref(g, R.drawable.g_bell, L.t("Powiadomienia w kropli", "Notifications in the drop"), null, Prefs.ACT_NOTIFICATION, false);
        pref(g, R.drawable.g_speaker, L.t("Wibracja przy głośności", "Tick on volume steps"), null, Prefs.HAPTIC, false);
        pref(g, R.drawable.g_drop, L.t("Szybkie ustawienia z kropli", "Quick settings from the drop"),
                L.t("Pociągnij kroplę w dół", "Pull the drop down"), Prefs.QS, false);
        pref(g, R.drawable.g_drop, L.t("Panel zetaOS zamiast panelu Androida", "zetaOS panel instead of Android's"),
                L.t("Pociągnięcie z całej górnej krawędzi. Wyłącz, jeśli coś nie działa", "Pull from the whole top edge. Turn off if something breaks"),
                Prefs.REPLACE, false);
        pref(g, R.drawable.g_phone, L.t("Połączenia w kropli", "Calls in the drop"), null, Prefs.ACT_CALL, false);
        pref(g, R.drawable.g_music, L.t("Muzyka", "Music"), null, Prefs.ACT_MUSIC, false);
        pref(g, R.drawable.g_battery, L.t("Ładowanie", "Charging"), null, Prefs.ACT_CHARGE, false);
        pref(g, R.drawable.g_low, L.t("Słaba bateria", "Low battery"), null, Prefs.ACT_LOW, false);
        pref(g, R.drawable.g_clock, L.t("Minutnik", "Timer"), null, Prefs.ACT_TIMER, false);
        pref(g, R.drawable.g_lock, L.t("Odblokowanie", "Unlock"), null, Prefs.ACT_UNLOCK, false);

        section(L.t("Rozmiar kropli", "Drop size"));
        bar(Prefs.SIZE, "auto", new String[] {"small", "medium", "large", "auto"},
                new String[] {L.t("Mała", "Small"), L.t("Średnia", "Medium"), L.t("Duża", "Large"), "Auto"});
        section(L.t("Animacja", "Animation"));
        bar(Prefs.FEEL, "spring", new String[] {"spring", "smooth", "fast"},
                new String[] {L.t("Sprężysta", "Springy"), L.t("Płynna", "Smooth"), L.t("Szybka", "Fast")});
        section(L.t("Czas wyświetlania", "Show time"));
        bar(Prefs.DURATION, "normal", new String[] {"short", "normal", "long"},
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
            Ui.Accent.load(prefs);
            preview.restyle();
            fillStyles();
            invalidateAll(root); // every control picks up the new accent
        }
        Segmented s = bars.get(key);
        if (s != null) s.setSelected(indexOf(barKeys.get(key), prefs.getString(key, barDefaults.get(key))), true);
    }

    // ----------------------------------------------------------------- parts

    private static void invalidateAll(View v) {
        v.invalidate();
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) invalidateAll(g.getChildAt(i));
        }
    }

    private static int indexOf(String[] keys, String value) {
        for (int i = 0; i < keys.length; i++) if (keys[i].equals(value)) return i;
        return -1;
    }

    /** A switch that is a preference of the drop. */
    private void pref(LinearLayout g, int icon, String title, String sub, String key, boolean hi) {
        toggleRow(g, icon, title, sub, hi, prefs.getBoolean(key, true),
                on -> prefs.edit().putBoolean(key, on).apply());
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

    /** A bar of options stored as a preference; the chosen one sits on a sliding glass pill. */
    private void bar(String key, String def, String[] keys, String[] names) {
        Segmented s = new Segmented(this, names, indexOf(keys, prefs.getString(key, def)), px(4), px(18), 14, Color.WHITE);
        s.setBackground(glass(22));
        s.setListener(i -> prefs.edit().putString(key, keys[i]).apply());
        root.addView(s, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(48)));
        bars.put(key, s);
        barKeys.put(key, keys);
        barDefaults.put(key, def);
    }

    // ----------------------------------------------------------------- views

    /** Small black pill with two colored dots, one per style card. */
    private static final class MiniDrop extends View {
        private final int[] a, b;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint left = new Paint(Paint.ANTI_ALIAS_FLAG), right = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        MiniDrop(Context c, int[] a, int[] b) {
            super(c);
            this.a = a;
            this.b = b;
            p.setColor(DROP);
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            float rad = h * 0.31f;
            left.setShader(new LinearGradient(h / 2f - rad, 0, h / 2f + rad, 0, a[0], a[1], Shader.TileMode.CLAMP));
            right.setShader(new LinearGradient(w - h / 2f - rad, 0, w - h / 2f + rad, 0, b[0], b[1], Shader.TileMode.CLAMP));
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            r.set(0, 0, w, h);
            c.drawRoundRect(r, h / 2, h / 2, p);
            c.drawCircle(h / 2, h / 2, h * 0.31f, left);
            c.drawCircle(w - h / 2, h / 2, h * 0.31f, right);
        }
    }

    /** Dark gold card with the music drop in the chosen style. */
    private final class PreviewView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint card = new Paint(Paint.ANTI_ALIAS_FLAG), cover = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final String title = L.t("Nocne miasto", "Night city"), hint = L.t("PODGLĄD · DOTKNIJ", "PREVIEW · TAP");
        private DropView.Palette pal;

        PreviewView(Context c) { super(c); }

        /** The style changed: new colours on the next draw. */
        void restyle() {
            pal = null;
            invalidate();
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            card.setShader(new LinearGradient(0, 0, w, h, 0xFF2A2216, 0xFF0E0C08, Shader.TileMode.CLAMP));
            pal = null;
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            float pw = Math.min(w - px(60), px(260)), ph = px(56);
            float l = (w - pw) / 2, t = px(18);
            float cs = px(40), cx = l + px(8), cy = t + (ph - cs) / 2;
            if (pal == null) {
                pal = Prefs.palette(prefs);
                cover.setShader(new LinearGradient(cx, 0, cx + cs, 0, pal.cover[0], pal.cover[1], Shader.TileMode.CLAMP));
            }
            r.set(0, 0, w, h);
            c.drawRoundRect(r, px(24), px(24), card);

            r.set(l, t, l + pw, t + ph);
            p.setColor(DROP);
            c.drawRoundRect(r, ph / 2, ph / 2, p);

            r.set(cx, cy, cx + cs, cy + cs);
            c.drawRoundRect(r, px(11), px(11), cover);

            p.setColor(Color.WHITE);
            p.setTextSize(px(14));
            p.setTypeface(semi);
            c.drawText(title, cx + cs + px(12), t + px(25), p);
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
            c.drawText(hint, px(16), h - px(14), p);
            p.setLetterSpacing(0f);
        }
    }
}
