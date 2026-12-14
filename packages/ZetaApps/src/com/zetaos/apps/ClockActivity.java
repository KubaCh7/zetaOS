package com.zetaos.apps;

import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Date;
import java.util.List;
import java.util.TimeZone;

/** Zegar: alarms, world clock, timer and stopwatch in the zetaOS glass style. */
public class ClockActivity extends AppPage {
    static int tab; // kept while the process lives, so coming back shows the same tab
    private SharedPreferences prefs;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Runnable ticker;

    // timer and stopwatch state, kept across rebuilds of the page
    private static long timerEnd, timerLeft = 5 * 60000L, swStart, swAccum;
    private static boolean timerRun, swRun;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = Prefs.get(this);
        Alarms.schedule(this);
        build();
    }

    private void build() {
        ui.removeCallbacks(ticker);
        root.removeAllViews();
        Ux.title(this, L.t("Zegar", "Clock"), tab == 0 ? Ux.pill(this, R.drawable.g_plus, true, this::newAlarm) : null);
        Ux.seg(this, new String[] {L.t("Alarm", "Alarm"), L.t("Świat", "World"), L.t("Minutnik", "Timer"), L.t("Stoper", "Stopwatch")}, tab,
                i -> { tab = i; ui.postDelayed(this::build, 260); });
        if (tab == 0) alarms(); else if (tab == 1) world(); else if (tab == 2) timer(); else stopwatch();
    }

    // ------------------------------------------------------------ alarms

    private void alarms() {
        List<Alarms.Alarm> list = Alarms.load(prefs);
        LinearLayout g = Ux.card(this);
        for (Alarms.Alarm a : list) addAlarmRow(g, a);
        if (list.isEmpty()) Ux.row(this, g, null, R.drawable.g_clock, L.t("Brak alarmów", "No alarms"), L.t("Dotknij +, żeby dodać", "Tap + to add one"), null, false);
        long next = Alarms.soonest(list, System.currentTimeMillis());
        if (next >= 0) {
            LinearLayout n = new LinearLayout(this);
            n.setGravity(Gravity.CENTER_VERTICAL);
            n.setBackground(glass(22));
            n.setPadding(px(16), px(16), px(16), px(16));
            n.addView(glyph(R.drawable.g_clock, GOLD), new LinearLayout.LayoutParams(px(22), px(22)));
            TextView t = text(L.t("Następny alarm ", "Next alarm ") + untilText(next - System.currentTimeMillis()), 14, GRAY, body);
            t.setPadding(px(12), 0, 0, 0);
            n.addView(t);
            Ux.add(this, n);
        }
    }

    private static String untilText(long ms) {
        long m = Math.max(0, ms / 60000), hh = m / 60, mm = m % 60;
        return L.t("za ", "in ") + (hh > 0 ? hh + L.t(" godz. ", " h ") : "") + mm + L.t(" min", " min");
    }

    private void addAlarmRow(LinearLayout g, Alarms.Alarm a) {
        Ux.sep(this, g, 16);
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(px(16), px(14), px(16), px(14));
        r.setBackground(press());
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(text(Alarms.time(a), 40, a.on ? Color.WHITE : GRAY, bold));
        tx.addView(text(Alarms.daysText(a.days) + (a.label.isEmpty() ? "" : " · " + a.label), 13, GRAY, body));
        r.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        Toggle t = new Toggle(this, a.on);
        t.setOnClickListener(tv -> {
            t.set(!t.on);
            boolean on = t.on;
            List<Alarms.Alarm> all = Alarms.load(prefs);
            for (Alarms.Alarm x : all) if (x.id == a.id) x.on = on;
            Alarms.save(prefs, all);
            Alarms.schedule(this);
            ui.postDelayed(this::build, 320);
        });
        r.addView(t, new LinearLayout.LayoutParams(px(50), px(30)));
        r.setOnClickListener(v -> edit(a));
        r.setOnLongClickListener(v -> {
            new AlertDialog.Builder(this).setTitle(L.t("Usunąć alarm?", "Delete this alarm?"))
                    .setPositiveButton(L.t("Usuń", "Delete"), (d, w) -> {
                        List<Alarms.Alarm> all = Alarms.load(prefs);
                        all.removeIf(x -> x.id == a.id);
                        Alarms.save(prefs, all);
                        Alarms.schedule(this);
                        build();
                    }).setNegativeButton(L.t("Anuluj", "Cancel"), null).show();
            return true;
        });
        g.addView(r, new LinearLayout.LayoutParams(-1, -2));
    }

    private void newAlarm() {
        Alarms.Alarm a = new Alarms.Alarm();
        java.util.Calendar c = java.util.Calendar.getInstance();
        a.hour = c.get(java.util.Calendar.HOUR_OF_DAY);
        a.minute = c.get(java.util.Calendar.MINUTE);
        a.on = true;
        edit(a);
    }

    private void edit(Alarms.Alarm a) {
        new TimePickerDialog(this, (v, h, m) -> {
            a.hour = h;
            a.minute = m;
            a.on = true;
            String[] opts = {L.t("Jednorazowo", "Once"), L.t("Codziennie", "Every day"), L.t("Pn – Pt", "Mon – Fri"), L.t("Weekend", "Weekend")};
            int[] vals = {0, Alarms.EVERY, Alarms.WEEKDAYS, Alarms.WEEKEND};
            int cur = 0;
            for (int i = 0; i < vals.length; i++) if (vals[i] == a.days) cur = i;
            new AlertDialog.Builder(this).setTitle(L.t("Powtarzaj", "Repeat"))
                    .setSingleChoiceItems(opts, cur, (d, w) -> {
                        a.days = vals[w];
                        List<Alarms.Alarm> all = Alarms.load(prefs);
                        boolean found = false;
                        for (int i = 0; i < all.size(); i++) if (all.get(i).id == a.id && a.id != 0) { all.set(i, a); found = true; }
                        if (!found) { a.id = Alarms.nextId(all); all.add(a); }
                        Alarms.save(prefs, all);
                        Alarms.schedule(this);
                        d.dismiss();
                        build();
                    }).show();
        }, a.hour, a.minute, DateFormat.is24HourFormat(this)).show();
    }

    // ------------------------------------------------------------- world

    private void world() {
        String[][] cities = {{"Warszawa", "Europe/Warsaw"}, {"Londyn", "Europe/London"}, {"Nowy Jork", "America/New_York"},
            {"Tokio", "Asia/Tokyo"}, {"Sydney", "Australia/Sydney"}};
        LinearLayout g = Ux.card(this);
        TimeZone here = TimeZone.getDefault();
        for (String[] c : cities) {
            TimeZone z = TimeZone.getTimeZone(c[1]);
            int diff = (z.getOffset(System.currentTimeMillis()) - here.getOffset(System.currentTimeMillis())) / 3600000;
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.ROOT);
            f.setTimeZone(z);
            Ux.sep(this, g, 16);
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(px(16), px(14), px(16), px(14));
            LinearLayout tx = new LinearLayout(this);
            tx.setOrientation(LinearLayout.VERTICAL);
            tx.addView(text(c[0], 17, Color.WHITE, medium));
            tx.addView(text(diff == 0 ? L.t("Tu", "Here") : (diff > 0 ? "+" : "") + diff + L.t(" godz.", " h"), 13, GRAY, body));
            r.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
            r.addView(text(f.format(new Date()), 30, Color.WHITE, bold));
            g.addView(r, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    // ------------------------------------------------------------- timer

    private static String clock(long ms) {
        long s = Math.max(0, ms) / 1000;
        return String.format(java.util.Locale.ROOT, "%02d:%02d", s / 60, s % 60);
    }

    private TextView bigTime(String s, String cap) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(0, px(30), 0, px(6));
        TextView t = text(s, 64, Color.WHITE, bold);
        t.setGravity(Gravity.CENTER);
        c.addView(t, new LinearLayout.LayoutParams(-1, -2));
        TextView k = text(cap, 14, GOLD, medium);
        k.setGravity(Gravity.CENTER);
        c.addView(k, new LinearLayout.LayoutParams(-1, -2));
        root.addView(c, new LinearLayout.LayoutParams(-1, -2));
        return t;
    }

    private void button(String label, boolean gold, Runnable r) {
        TextView t = text(label, 16, gold ? INK : Color.WHITE, semi);
        t.setGravity(Gravity.CENTER);
        t.setBackground(gold ? goldGrad(25) : glass(25));
        t.setOnClickListener(v -> r.run());
        root.addView(t, Ux.lp(this, -1, px(50), 12));
    }

    private void timer() {
        TextView big = bigTime(clock(timerRun ? timerEnd - System.currentTimeMillis() : timerLeft), timerRun ? L.t("Odliczam…", "Counting down…") : L.t("Gotowy", "Ready"));
        if (!timerRun) {
            LinearLayout g = Ux.card(this);
            g.addView(new android.view.View(this), new LinearLayout.LayoutParams(1, 1));
            Slider s = sliderRow(g, R.drawable.g_timer, L.t("Czas", "Duration"), timerLeft / 3600000f, (v, done) -> {
                timerLeft = Math.max(30000L, Math.round(v * 60) * 60000L);
                big.setText(clock(timerLeft));
            });
        }
        button(timerRun ? L.t("Zatrzymaj", "Stop") : L.t("Start", "Start"), true, () -> {
            if (timerRun) { timerLeft = Math.max(1000, timerEnd - System.currentTimeMillis()); timerRun = false; }
            else { timerEnd = System.currentTimeMillis() + timerLeft; timerRun = true; }
            build();
        });
        if (timerRun) {
            ticker = new Runnable() {
                @Override public void run() {
                    long left = timerEnd - System.currentTimeMillis();
                    if (left <= 0) {
                        timerRun = false;
                        timerLeft = 5 * 60000L;
                        startService(new android.content.Intent(ClockActivity.this, AlarmService.class).setAction(AlarmService.START));
                        build();
                        return;
                    }
                    big.setText(clock(left));
                    ui.postDelayed(this, 250);
                }
            };
            ui.post(ticker);
        }
    }

    // --------------------------------------------------------- stopwatch

    private static String sw(long ms) {
        long cs = ms / 10, s = cs / 100, m = s / 60;
        return String.format(java.util.Locale.ROOT, "%02d:%02d,%02d", m, s % 60, cs % 100);
    }

    private void stopwatch() {
        TextView big = bigTime(sw(swAccum + (swRun ? System.currentTimeMillis() - swStart : 0)), swRun ? L.t("Mierzę…", "Running…") : L.t("Zatrzymany", "Stopped"));
        button(swRun ? L.t("Stop", "Stop") : L.t("Start", "Start"), true, () -> {
            if (swRun) { swAccum += System.currentTimeMillis() - swStart; swRun = false; }
            else { swStart = System.currentTimeMillis(); swRun = true; }
            build();
        });
        button(L.t("Zeruj", "Reset"), false, () -> { swRun = false; swAccum = 0; build(); });
        if (swRun) {
            ticker = new Runnable() {
                @Override public void run() {
                    big.setText(sw(swAccum + System.currentTimeMillis() - swStart));
                    ui.postDelayed(this, 33);
                }
            };
            ui.post(ticker);
        }
    }

    @Override protected void onDestroy() { ui.removeCallbacksAndMessages(null); super.onDestroy(); }
}
