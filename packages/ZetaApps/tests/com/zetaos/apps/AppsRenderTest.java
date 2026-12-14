package com.zetaos.apps;

import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import zt.Shot;

/** The real pages of the zetaOS apps, drawn to PNG (tests/out/render/ZetaApps). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w411dp-h845dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AppsRenderTest {
    private static Bitmap shot(Class<? extends Activity> c, String name) {
        Activity a = Robolectric.buildActivity(c).setup().get();
        Shot.settle();
        Bitmap b = Shot.renderOver(a, Color.BLACK);
        Shot.save(b, name);
        a.finish();
        return b;
    }

    @Test
    public void clockAlarms() {
        ClockActivity.tab = 0;
        Bitmap b = shot(ClockActivity.class, "clock_alarms");
        assertTrue("page has content", Shot.detail(b, 0, 200, b.getWidth(), 900) > 8);
    }

    @Test
    public void clockTimerAndStopwatch() {
        ClockActivity.tab = 1;
        shot(ClockActivity.class, "clock_timer");
        ClockActivity.tab = 2;
        shot(ClockActivity.class, "clock_stopwatch");
        ClockActivity.tab = 0;
    }

    @Test
    public void galleryAsksForAccessWithoutIt() {
        Bitmap b = shot(GalleryActivity.class, "gallery_access");
        assertTrue(Shot.detail(b, 0, 200, b.getWidth(), 900) > 8);
    }

    @Test
    public void recorderReady() {
        Bitmap b = shot(RecorderActivity.class, "recorder");
        assertTrue(Shot.detail(b, 0, 200, b.getWidth(), 900) > 8);
    }

    @Test
    public void everyOtherAppOpensAndDrawsItsPage() {
        Class<?>[] pages = {CalendarActivity.class, FilesActivity.class, MusicActivity.class, ContactsActivity.class,
            PhoneActivity.class, MessagesActivity.class};
        String[] names = {"calendar", "files", "music", "contacts", "phone", "messages"};
        for (int i = 0; i < pages.length; i++) {
            @SuppressWarnings("unchecked")
            Bitmap b = shot((Class<? extends Activity>) pages[i], "app_" + names[i]);
            assertTrue(names[i] + " has content", Shot.detail(b, 0, 150, b.getWidth(), 900) > 6);
        }
        for (int t = 0; t < 5; t++) {
            PhoneActivity.tab = t;
            shot(PhoneActivity.class, "app_phone_tab" + t);
        }
        PhoneActivity.tab = PhoneActivity.FAV;
    }

    @Test
    public void browserAndCameraOpenWithoutCrashing() {
        Robolectric.buildActivity(BrowserActivity.class).setup().get().finish();
        Robolectric.buildActivity(CameraActivity.class).setup().get().finish();
    }
}
