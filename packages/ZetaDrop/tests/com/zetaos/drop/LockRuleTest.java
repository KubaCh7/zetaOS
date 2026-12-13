package com.zetaos.drop;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * What the drop may show over the lock screen. 0: everything, 1: only that something came
 * (no names, no text), 2: nothing. The rule follows SystemUI, so the drop never shows more
 * than the lock screen itself would.
 */
public class LockRuleTest {
    private static final int PUBLIC = 1, PRIVATE = 0, SECRET = -1, NONE = -1000;

    private static int rule(boolean showing, boolean secure, boolean show, boolean allPrivate, int visibility, int override) {
        return DropService.lockRule(showing, secure, show, allPrivate, visibility, override);
    }

    @Test
    public void unlockedPhoneShowsEverything() {
        assertEquals(0, rule(false, true, false, false, SECRET, SECRET));
        assertEquals(0, rule(false, true, true, false, PRIVATE, NONE));
    }

    @Test
    public void secureLockScreenWithSensitiveContentHidden() {
        assertEquals("an ordinary notification is redacted", 1, rule(true, true, true, false, PRIVATE, NONE));
        assertEquals("a public one may be read", 0, rule(true, true, true, false, PUBLIC, NONE));
        assertEquals("a secret one is not shown at all", 2, rule(true, true, true, false, SECRET, NONE));
    }

    @Test
    public void secureLockScreenWithSensitiveContentShown() {
        assertEquals(0, rule(true, true, true, true, PRIVATE, NONE));
        assertEquals(0, rule(true, true, true, true, PUBLIC, NONE));
        assertEquals(2, rule(true, true, true, true, SECRET, NONE));
    }

    @Test
    public void theChoiceForOneChannelWinsOverTheNotification() {
        assertEquals("channel set to hide content", 1, rule(true, true, true, true, PUBLIC, PRIVATE));
        assertEquals("channel set to not show on the lock screen", 2, rule(true, true, true, true, PUBLIC, SECRET));
        assertEquals("the channel cannot reveal what the user hides", 1, rule(true, true, true, false, PRIVATE, PUBLIC));
    }

    @Test
    public void notificationsSwitchedOffOnTheLockScreen() {
        assertEquals(2, rule(true, true, false, true, PUBLIC, NONE));
        assertEquals("also on a swipe lock screen", 2, rule(true, false, false, true, PUBLIC, NONE));
    }

    @Test
    public void swipeLockScreenHidesOnlyWhatIsSwitchedOff() {
        assertEquals(0, rule(true, false, true, false, PRIVATE, NONE));
        assertEquals("a channel set to hide content has nothing to protect without a PIN", 0,
                rule(true, false, true, false, PRIVATE, PRIVATE));
        assertEquals(2, rule(true, false, true, true, SECRET, NONE));
        assertEquals(2, rule(true, false, true, true, PRIVATE, SECRET));
    }
}
