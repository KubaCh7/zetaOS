package com.zetaos.home;

import static org.junit.Assert.assertEquals;

import com.zetaos.home.TargetResolver.Entry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class TargetResolverTest {
    private static List<Entry> home() {
        return new ArrayList<>(Arrays.asList(
                new Entry(0, 0, null, "com.android.dialer", "com.google.android.dialer"),   // 0
                new Entry(0, 4, null, "com.android.deskclock"),                              // 1
                new Entry(1, 0, "com.example.mail/com.example.mail.Inbox"),                  // 2
                new Entry(1, 1, "com.example.mail/com.example.mail.Compose"),                // 3
                new Entry(2, 0, "com.android.deskclock/com.android.deskclock.DeskClock"),    // 4
                new Entry(3, 0, "com.example.maps/com.example.maps.Main")));                 // 5
    }

    @Test
    public void slotOnTheFirstPage() {
        assertEquals(0, TargetResolver.find(home(), 0, "com.google.android.dialer", "com.google.android.dialer/.Main"));
    }

    @Test
    public void exactComponentBeatsSamePackage() {
        assertEquals(3, TargetResolver.find(home(), 1, "com.example.mail", "com.example.mail/com.example.mail.Compose"));
        assertEquals(2, TargetResolver.find(home(), 1, "com.example.mail", "com.example.mail/com.example.mail.Other"));
    }

    @Test
    public void currentPageWinsThenTheNearest() {
        // The clock is a slot on page 0 and a pinned app on page 2.
        assertEquals(1, TargetResolver.find(home(), 0, "com.android.deskclock", "com.android.deskclock/x"));
        assertEquals(4, TargetResolver.find(home(), 2, "com.android.deskclock", "com.android.deskclock/x"));
        assertEquals(4, TargetResolver.find(home(), 3, "com.android.deskclock", "com.android.deskclock/x"));
        // Same distance from page 1: the lower page wins.
        assertEquals(1, TargetResolver.find(home(), 1, "com.android.deskclock", "com.android.deskclock/x"));
    }

    @Test
    public void unknownAppHasNoIcon() {
        assertEquals(-1, TargetResolver.find(home(), 0, "com.nobody.here", "com.nobody.here/.A"));
        assertEquals(-1, TargetResolver.find(new ArrayList<Entry>(), 0, "com.example.mail", null));
        assertEquals(-1, TargetResolver.find(home(), 0, null, null));
    }

    @Test
    public void packageNamePrefixIsNotAMatch() {
        // "com.example.mail" must not match an icon of "com.example.mailbox".
        List<Entry> e = Arrays.asList(new Entry(1, 0, "com.example.mailbox/com.example.mailbox.Main"));
        assertEquals(-1, TargetResolver.find(e, 1, "com.example.mail", "com.example.mail/.Main"));
    }
}
