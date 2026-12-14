package com.zetaos.apps;

import android.Manifest;
import android.content.ContentUris;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.text.format.DateFormat;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Calendar;
import java.util.HashSet;
import java.util.Set;

/** Kalendarz: the month name, a month of days (swipe sideways for the next), and the events of the chosen day. */
public class CalendarActivity extends AppPage {
    private static final Calendar shown = Calendar.getInstance();
    private static int selected = Calendar.getInstance().get(Calendar.DAY_OF_MONTH);
    /** Tests give events (title, time text) for the chosen day instead of the calendar database. */
    static String[][] demoEvents;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        build();
    }

    private void build() {
        root.removeAllViews();
        Calendar m = (Calendar) shown.clone();
        m.set(Calendar.DAY_OF_MONTH, 1);
        boolean ok = demoEvents != null || granted(Manifest.permission.READ_CALENDAR);
        Set<Integer> busy = ok && demoEvents == null ? busyDays(m) : new HashSet<>();
        Calendar sel0 = (Calendar) m.clone();
        sel0.set(Calendar.DAY_OF_MONTH, Math.min(selected, m.getActualMaximum(Calendar.DAY_OF_MONTH)));
        final long newAt = sel0.getTimeInMillis() + 9 * 3600000L;
        Ux.title(this, capital(DateFormat.format("LLLL", m).toString()), Ux.pill(this, R.drawable.g_plus, true, () -> open(new Intent(Intent.ACTION_INSERT)
                .setData(CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, newAt))));
        TextView year = text(DateFormat.format("yyyy", m).toString(), 15, GRAY, medium);
        year.setPadding(px(8), 0, 0, 0);
        root.addView(year, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(glass(22));
        card.setPadding(px(14), px(14), px(14), px(14));
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(7);
        String[] names = L.pl() ? new String[] {"Pn", "Wt", "Śr", "Cz", "Pt", "So", "Nd"} : new String[] {"Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"};
        int w = (getResources().getDisplayMetrics().widthPixels - px(32) - px(28)) / 7;
        for (String n : names) grid.addView(cell(n, w, false, false, true, false));
        int lead = (m.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        for (int i = 0; i < lead; i++) grid.addView(cell("", w, false, false, false, false));
        int days = m.getActualMaximum(Calendar.DAY_OF_MONTH);
        Calendar now = Calendar.getInstance();
        for (int d = 1; d <= days; d++) {
            final int day = d;
            int col = (lead + d - 1) % 7;
            boolean today = now.get(Calendar.YEAR) == m.get(Calendar.YEAR) && now.get(Calendar.MONTH) == m.get(Calendar.MONTH) && now.get(Calendar.DAY_OF_MONTH) == d;
            TextView c = cell(String.valueOf(d), w, d == selected, today || col > 4, false, busy.contains(d));
            c.setOnClickListener(v -> { selected = day; build(); });
            grid.addView(c);
        }
        card.addView(grid);
        final GestureDetector gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                if (Math.abs(vx) < 600 || Math.abs(vx) < Math.abs(vy)) return false;
                shown.add(Calendar.MONTH, vx < 0 ? 1 : -1);
                selected = 1;
                build();
                return true;
            }
        });
        grid.setOnTouchListener((v, e) -> { gd.onTouchEvent(e); return false; });
        Ux.add(this, card);

        Calendar sel = (Calendar) m.clone();
        sel.set(Calendar.DAY_OF_MONTH, Math.min(selected, days));
        boolean isToday = now.get(Calendar.YEAR) == sel.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == sel.get(Calendar.DAY_OF_YEAR);
        Ux.label(this, isToday ? L.t("Dziś", "Today") : DateFormat.format("EEEE, d MMMM", sel).toString());
        if (!ok) {
            LinearLayout g = Ux.card(this);
            Ux.row(this, g, null, R.drawable.g_lock, L.t("Zezwól na dostęp do kalendarza", "Allow access to the calendar"), null, null, false)
                    .setOnClickListener(v -> requestPermissions(new String[] {Manifest.permission.READ_CALENDAR}, 7));
            return;
        }
        LinearLayout g = Ux.card(this);
        int n = events(g, sel);
        if (n == 0) Ux.row(this, g, null, R.drawable.g_clock, L.t("Brak wydarzeń", "No events"), null, null, false);
    }

    private static String capital(String s) { return s.isEmpty() ? s : s.substring(0, 1).toUpperCase() + s.substring(1); }

    private TextView cell(String s, int w, boolean sel, boolean gold, boolean head, boolean busy) {
        TextView c = text(s, head ? 12 : 16, sel ? INK : head ? GRAY : gold ? GOLD : Color.WHITE, head || sel ? semi : medium);
        c.setGravity(Gravity.CENTER);
        c.setSingleLine(true);
        if (sel) c.setBackground(goldGrad(22));
        else if (busy) c.setBackground(round(0x24FFFFFF, 22));
        GridLayout.LayoutParams p = new GridLayout.LayoutParams();
        p.width = w;
        p.height = px(head ? 22 : 44);
        c.setLayoutParams(p);
        return c;
    }

    private Set<Integer> busyDays(Calendar month) {
        Set<Integer> out = new HashSet<>();
        Calendar a = (Calendar) month.clone(), b = (Calendar) month.clone();
        a.set(Calendar.HOUR_OF_DAY, 0); a.set(Calendar.MINUTE, 0); a.set(Calendar.SECOND, 0);
        b.add(Calendar.MONTH, 1);
        try (Cursor c = query(a.getTimeInMillis(), b.getTimeInMillis())) {
            Calendar x = Calendar.getInstance();
            while (c != null && c.moveToNext()) {
                x.setTimeInMillis(c.getLong(1));
                if (x.get(Calendar.MONTH) == month.get(Calendar.MONTH)) out.add(x.get(Calendar.DAY_OF_MONTH));
            }
        } catch (RuntimeException e) {
            fail("calendar month", e);
        }
        return out;
    }

    private Cursor query(long from, long to) {
        android.net.Uri.Builder u = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(u, from);
        ContentUris.appendId(u, to);
        return getContentResolver().query(u.build(), new String[] {CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_LOCATION},
                null, null, CalendarContract.Instances.BEGIN + " ASC");
    }

    private int events(LinearLayout g, Calendar day) {
        if (demoEvents != null) {
            int i = 0;
            for (String[] e : demoEvents) { Ux.row(this, g, null, i++ == 0 ? R.drawable.g_cal : R.drawable.g_clock, e[0], e[1], null, false); }
            return demoEvents.length;
        }
        Calendar a = (Calendar) day.clone();
        a.set(Calendar.HOUR_OF_DAY, 0); a.set(Calendar.MINUTE, 0); a.set(Calendar.SECOND, 0); a.set(Calendar.MILLISECOND, 0);
        long from = a.getTimeInMillis();
        int n = 0;
        try (Cursor c = query(from, from + 86400000L)) {
            while (c != null && c.moveToNext()) {
                String title = c.getString(0) == null || c.getString(0).isEmpty() ? L.t("(bez tytułu)", "(no title)") : c.getString(0);
                boolean all = c.getInt(3) != 0;
                String when = all ? L.t("Cały dzień", "All day") : DateFormat.format("HH:mm", c.getLong(1)) + " – " + DateFormat.format("HH:mm", c.getLong(2));
                String where = c.getString(4);
                Ux.row(this, g, null, n == 0 ? R.drawable.g_cal : R.drawable.g_clock, title, when + (where == null || where.isEmpty() ? "" : " · " + where), null, false);
                n++;
            }
        } catch (RuntimeException e) {
            fail("calendar day", e);
        }
        return n;
    }
}
