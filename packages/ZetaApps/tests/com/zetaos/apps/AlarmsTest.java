package com.zetaos.apps;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** When an alarm rings next, and how alarms are written and read back. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
public class AlarmsTest {
    private static long at(int y, int mo, int d, int h, int mi) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, mo, d, h, mi, 0);
        return c.getTimeInMillis();
    }

    private static Alarms.Alarm alarm(int h, int m, int days, boolean on) {
        Alarms.Alarm a = new Alarms.Alarm();
        a.hour = h; a.minute = m; a.days = days; a.on = on;
        return a;
    }

    @Test
    public void oneTimeAlarmRingsTodayIfAheadOtherwiseTomorrow() {
        long now = at(2026, Calendar.DECEMBER, 14, 7, 0); // a Monday
        assertEquals(at(2026, Calendar.DECEMBER, 14, 7, 30), Alarms.next(alarm(7, 30, 0, true), now));
        assertEquals(at(2026, Calendar.DECEMBER, 15, 6, 30), Alarms.next(alarm(6, 30, 0, true), now));
        assertEquals("the minute itself has passed", at(2026, Calendar.DECEMBER, 15, 7, 0), Alarms.next(alarm(7, 0, 0, true), now));
    }

    @Test
    public void weekdaysSkipTheWeekend() {
        long fridayEvening = at(2026, Calendar.DECEMBER, 18, 20, 0);
        assertEquals(at(2026, Calendar.DECEMBER, 21, 7, 30), Alarms.next(alarm(7, 30, Alarms.WEEKDAYS, true), fridayEvening));
        assertEquals(at(2026, Calendar.DECEMBER, 19, 7, 30), Alarms.next(alarm(7, 30, Alarms.WEEKEND, true), fridayEvening));
    }

    @Test
    public void anAlarmThatIsOffNeverRings() {
        assertEquals(-1, Alarms.next(alarm(7, 30, Alarms.EVERY, false), at(2026, Calendar.DECEMBER, 14, 7, 0)));
    }

    @Test
    public void soonestPicksTheEarliest() {
        long now = at(2026, Calendar.DECEMBER, 14, 7, 0);
        List<Alarms.Alarm> l = new ArrayList<>();
        l.add(alarm(21, 0, Alarms.EVERY, true));
        l.add(alarm(8, 15, Alarms.EVERY, true));
        l.add(alarm(7, 5, Alarms.EVERY, false));
        assertEquals(at(2026, Calendar.DECEMBER, 14, 8, 15), Alarms.soonest(l, now));
    }

    @Test
    public void savedAlarmsComeBackTheSame() {
        android.content.SharedPreferences p = org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("t", 0);
        List<Alarms.Alarm> l = new ArrayList<>();
        Alarms.Alarm a = alarm(6, 45, Alarms.WEEKDAYS, true);
        a.id = 3;
        a.label = "Szkoła";
        l.add(a);
        Alarms.save(p, l);
        List<Alarms.Alarm> back = Alarms.load(p);
        assertEquals(1, back.size());
        assertEquals(3, back.get(0).id);
        assertEquals("06:45", Alarms.time(back.get(0)));
        assertEquals(Alarms.WEEKDAYS, back.get(0).days);
        assertEquals("Szkoła", back.get(0).label);
        assertTrue(back.get(0).on);
        assertEquals(4, Alarms.nextId(back));
    }
}
