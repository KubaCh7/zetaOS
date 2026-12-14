package com.zetaos.apps;

import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;

/** Zegar: alarms, timer and stopwatch in the zetaOS style. */
public class ClockActivity extends ZetaPage {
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
        header(null, L.t("Zegar", "Clock"));
        LinearLayout g = group();
        segRow(g, L.t("Tryb", "Mode"), new String[] {L.t("Alarm", "Alarm"), L.t("Minutnik", "Timer"), L.t("Stoper", "Stopwatch")}, tab,
                i -> { tab = i; ui.postDelayed(this::build, 260); });
        if (tab == 0) alarms(); else if (tab == 1) timer(); else stopwatch();
    }

    // ------------------------------------------------------------ alarms

    private void alarms() {
        List<Alarms.Alarm> list = Alarms.load(prefs);
        long next = Alarms.soonest(list, System.currentTimeMillis());
        TextView[] h = hero(R.drawable.g_clock, next < 0 ? L.t("Brak alarmów", "No alarms") : DateFormat.format("HH:mm", next).toString(),
                next < 0 ? L.t("Dotknij +, żeby dodać", "Tap + to add one") : untilText(next - System.currentTimeMillis()));
        section(L.t("Alarmy", "Alarms"));
        LinearLayout g = group();
        for (Alarms.Alarm a : list) addAlarmRow(g, a);
        TextView add = linkRow(g, R.drawable.g_plus, L.t("Nowy alarm", "New alarm"), null, null, true, this::newAlarm);
    }

    private static String untilText(long ms) {
        long m = Math.max(0, ms / 60000), hh = m / 60, mm = m % 60;
        return L.t("Za ", "In ") + (hh > 0 ? hh + L.t(" godz. ", " h ") : "") + mm + L.t(" min", " min");
    }

    private void addAlarmRow(LinearLayout g, Alarms.Alarm a) {
        LinearLayout r = row(g, R.drawable.g_clock, Alarms.time(a), Alarms.daysText(a.days) + (a.label.isEmpty() ? "" : " · " + a.label), a.on);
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

    // ------------------------------------------------------------- timer

    private static String clock(long ms) {
        long s = Math.max(0, ms) / 1000;
        return String.format(java.util.Locale.ROOT, "%02d:%02d", s / 60, s % 60);
    }

    private void timer() {
        TextView[] h = hero(R.drawable.g_timer, clock(timerRun ? timerEnd - System.currentTimeMillis() : timerLeft),
                timerRun ? L.t("Odliczam…", "Counting down…") : L.t("Gotowy", "Ready"));
        section(L.t("Minutnik", "Timer"));
        LinearLayout g = group();
        if (!timerRun) {
            Slider s = sliderRow(g, R.drawable.g_timer, L.t("Czas", "Duration"), timerLeft / 3600000f, (v, done) -> {
                timerLeft = Math.max(30000L, Math.round(v * 60) * 60000L);
                h[0].setText(clock(timerLeft));
            });
        }
        linkRow(g, R.drawable.g_clock, timerRun ? L.t("Zatrzymaj", "Stop") : L.t("Start", "Start"), null, null, true, () -> {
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
                    h[0].setText(clock(left));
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
        TextView[] h = hero(R.drawable.g_timer, sw(swAccum + (swRun ? System.currentTimeMillis() - swStart : 0)),
                swRun ? L.t("Mierzę…", "Running…") : L.t("Zatrzymany", "Stopped"));
        section(L.t("Stoper", "Stopwatch"));
        LinearLayout g = group();
        linkRow(g, R.drawable.g_clock, swRun ? L.t("Stop", "Stop") : L.t("Start", "Start"), null, null, true, () -> {
            if (swRun) { swAccum += System.currentTimeMillis() - swStart; swRun = false; }
            else { swStart = System.currentTimeMillis(); swRun = true; }
            build();
        });
        linkRow(g, R.drawable.g_clock, L.t("Zeruj", "Reset"), null, null, false, () -> {
            swRun = false; swAccum = 0; build();
        });
        if (swRun) {
            ticker = new Runnable() {
                @Override public void run() {
                    h[0].setText(sw(swAccum + System.currentTimeMillis() - swStart));
                    ui.postDelayed(this, 33);
                }
            };
            ui.post(ticker);
        }
    }

    @Override protected void onDestroy() { ui.removeCallbacksAndMessages(null); super.onDestroy(); }
}
