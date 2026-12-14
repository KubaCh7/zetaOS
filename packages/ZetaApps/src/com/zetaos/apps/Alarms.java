package com.zetaos.apps;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The alarms: what is stored, when each one rings next, and the system alarm that wakes us. */
final class Alarms {
    private Alarms() {}

    /** One alarm. days is a bit per weekday (bit 0 = Monday); 0 rings once, on the next occurrence. */
    static final class Alarm {
        int id, hour, minute, days;
        boolean on;
        String label = "";

        JSONObject json() throws JSONException {
            return new JSONObject().put("id", id).put("h", hour).put("m", minute).put("d", days).put("on", on).put("l", label);
        }

        static Alarm of(JSONObject o) {
            Alarm a = new Alarm();
            a.id = o.optInt("id");
            a.hour = Math.max(0, Math.min(23, o.optInt("h")));
            a.minute = Math.max(0, Math.min(59, o.optInt("m")));
            a.days = o.optInt("d") & 0x7F;
            a.on = o.optBoolean("on");
            a.label = o.optString("l", "");
            return a;
        }
    }

    static final int WEEKDAYS = 0b0011111, WEEKEND = 0b1100000, EVERY = 0x7F;
    static final String ACTION = "com.zetaos.apps.ALARM";

    static List<Alarm> load(SharedPreferences p) {
        List<Alarm> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(p.getString("alarms", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null) out.add(Alarm.of(o));
            }
        } catch (JSONException ignored) { }
        return out;
    }

    static void save(SharedPreferences p, List<Alarm> list) {
        JSONArray a = new JSONArray();
        for (Alarm x : list) {
            try { a.put(x.json()); } catch (JSONException ignored) { }
        }
        p.edit().putString("alarms", a.toString()).apply();
    }

    static int nextId(List<Alarm> list) {
        int m = 0;
        for (Alarm a : list) m = Math.max(m, a.id);
        return m + 1;
    }

    /**
     * The next moment this alarm rings, after {@code now}, in milliseconds; -1 when it is off.
     * A one-time alarm rings today if its time is still ahead, tomorrow otherwise.
     */
    static long next(Alarm a, long now) {
        if (!a.on) return -1;
        Calendar c = Calendar.getInstance();
        for (int add = 0; add <= 7; add++) {
            c.setTimeInMillis(now);
            c.add(Calendar.DAY_OF_YEAR, add);
            c.set(Calendar.HOUR_OF_DAY, a.hour);
            c.set(Calendar.MINUTE, a.minute);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            if (c.getTimeInMillis() <= now) continue;
            int dow = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7; // Monday = 0
            if (a.days == 0 || (a.days & (1 << dow)) != 0) return c.getTimeInMillis();
        }
        return -1;
    }

    /** The soonest ring among all alarms, or -1. */
    static long soonest(List<Alarm> list, long now) {
        long best = -1;
        for (Alarm a : list) {
            long t = next(a, now);
            if (t >= 0 && (best < 0 || t < best)) best = t;
        }
        return best;
    }

    static String time(Alarm a) { return String.format(java.util.Locale.ROOT, "%02d:%02d", a.hour, a.minute); }

    static String daysText(int days) {
        if (days == 0) return L.t("Jednorazowo", "Once");
        if (days == EVERY) return L.t("Codziennie", "Every day");
        if (days == WEEKDAYS) return L.t("Pn – Pt", "Mon – Fri");
        if (days == WEEKEND) return L.t("Weekend", "Weekend");
        String[] n = L.pl() ? new String[] {"Pn", "Wt", "Śr", "Cz", "Pt", "So", "Nd"}
                : new String[] {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 7; i++) if ((days & (1 << i)) != 0) b.append(b.length() > 0 ? ", " : "").append(n[i]);
        return b.toString();
    }

    private static PendingIntent op(Context c, int id) {
        Intent i = new Intent(c, AlarmReceiver.class).setAction(ACTION).putExtra("id", id);
        return PendingIntent.getBroadcast(c, id, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Sets (or cancels) the system alarm of every stored alarm. Safe to call as often as needed. */
    static void schedule(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null) return;
        long now = System.currentTimeMillis();
        PendingIntent show = PendingIntent.getActivity(c, 0, new Intent(c, ClockActivity.class), PendingIntent.FLAG_IMMUTABLE);
        for (Alarm a : load(Prefs.get(c))) {
            long t = next(a, now);
            if (t < 0) am.cancel(op(c, a.id));
            else am.setAlarmClock(new AlarmManager.AlarmClockInfo(t, show), op(c, a.id));
        }
    }

    /** An alarm rang: a one-time alarm switches itself off, a repeating one is set for its next day. */
    static void rang(Context c, int id) {
        SharedPreferences p = Prefs.get(c);
        List<Alarm> list = load(p);
        for (Alarm a : list) if (a.id == id && a.days == 0) a.on = false;
        save(p, list);
        schedule(c);
    }

    /** Snooze: ring again in the given minutes (a system alarm of its own, id -1). */
    static void snooze(Context c, int minutes) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null) return;
        PendingIntent show = PendingIntent.getActivity(c, 0, new Intent(c, ClockActivity.class), PendingIntent.FLAG_IMMUTABLE);
        am.setAlarmClock(new AlarmManager.AlarmClockInfo(System.currentTimeMillis() + minutes * 60000L, show), op(c, 0));
    }
}
