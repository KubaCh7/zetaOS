package com.zetaos.apps;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import zt.Shot;

/** The apps with the content of the mockup (docs/mockups/aplikacje-szklo.html), drawn side by side with it. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w412dp-h892dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MockupRenderTest {
    @Before
    public void wallpaper() {
        java.util.Locale.setDefault(new java.util.Locale("pl", "PL"));
        Glass.testWallpaper = Shot.wallpaper();
        Glass.reload(RuntimeEnvironment.getApplication());
    }

    @After
    public void clean() {
        Glass.testWallpaper = null;
        PhoneActivity.demoNumber = PhoneActivity.demoName = null;
        MessagesActivity.demoThreads = null;
        ContactsActivity.demoContacts = null;
        ContactsActivity.demoMe = ContactsActivity.demoMeNumber = null;
        GalleryActivity.demoTones = null;
        MusicActivity.demoSong = null;
        CalendarActivity.demoEvents = null;
        FilesActivity.demoStorage = null;
        FilesActivity.demoCats = null;
        RecorderActivity.demoSeconds = -1;
        RecorderActivity.demoList = null;
    }

    private static void shot(Class<? extends Activity> c, String name) {
        Activity a = Robolectric.buildActivity(c).setup().get();
        Shot.settle();
        Shot.save(Shot.renderOver(a, Color.BLACK), "m_" + name);
        a.finish();
    }

    @Test
    public void phoneMessagesContacts() {
        PhoneActivity.tab = PhoneActivity.KEYPAD;
        PhoneActivity.demoNumber = "+48 600 123 456";
        PhoneActivity.demoName = "Ola Nowak";
        shot(PhoneActivity.class, "01_telefon");
        MessagesActivity.demoThreads = new String[][] {{"Ola", "jutro o 8 pod szkołą?", "21:34", "1"}, {"Mama", "Kup chleb po drodze", "20:12", "0"},
            {"Tomek", "Gramy dziś wieczorem?", "18:40", "1"}, {"Allegro", "Twoja paczka jest w drodze", "wczoraj", "0"}, {"Kasia", "dzięki!", "wt", "0"},
            {"Pizzeria Roma", "Zamówienie przyjęte", "pn", "0"}};
        shot(MessagesActivity.class, "02_wiadomosci");
        ContactsActivity.demoMe = "Ty";
        ContactsActivity.demoMeNumber = "+48 600 000 000";
        ContactsActivity.demoContacts = new String[] {"Adam Kowalski|Komórka", "Agnieszka Zielińska|Praca", "Kasia|Komórka", "Karol Wiśniewski|Dom", "Klaudia|Komórka"};
        shot(ContactsActivity.class, "03_kontakty");
    }

    @Test
    public void galleryClockMusicCalendar() {
        GalleryActivity.tab = 0;
        GalleryActivity.demoTones = new int[][] {{0xFF6B5530, 0xFF2D2515}, {0xFF262014, 0xFF0E0B07}, {0xFFB38F4D, 0xFF4F3F21}, {0xFF40331C, 0xFF181209},
            {0xFF8D6E3C, 0xFF3A2E18}, {0xFF19150D, 0xFF08060A}, {0xFFC9A860, 0xFF5A4620}, {0xFF4D3D20, 0xFF1C150A}, {0xFF2E2514, 0xFF0F0B06},
            {0xFFA98445, 0xFF463618}, {0xFF1A150C, 0xFF0A0805}, {0xFF7D6234, 0xFF2F2412}};
        shot(GalleryActivity.class, "05_galeria");
        SharedPreferences p = Prefs.get(RuntimeEnvironment.getApplication());
        java.util.List<Alarms.Alarm> l = new java.util.ArrayList<>();
        String[][] a = {{"7", "30", "31", "1", "Szkoła"}, {"8", "15", "96", "0", ""}, {"21", "0", "127", "1", "Leki"}};
        for (int i = 0; i < 3; i++) {
            Alarms.Alarm x = new Alarms.Alarm();
            x.id = i + 1; x.hour = Integer.parseInt(a[i][0]); x.minute = Integer.parseInt(a[i][1]); x.days = Integer.parseInt(a[i][2]);
            x.on = a[i][3].equals("1"); x.label = a[i][4];
            l.add(x);
        }
        Alarms.save(p, l);
        ClockActivity.tab = 0;
        shot(ClockActivity.class, "06_zegar");
        MusicActivity.demoSong = new String[] {"Złota godzina", "Kacper · Single"};
        MusicActivity.demoProgress = 0.38f;
        shot(MusicActivity.class, "07_muzyka");
        CalendarActivity.demoEvents = new String[][] {{"Sprawdzian z fizyki", "08:00 – 08:45"}, {"Trening", "17:30 – 19:00"}};
        shot(CalendarActivity.class, "08_kalendarz");
    }

    @Test
    public void browserFilesRecorderCamera() {
        shot(BrowserActivity.class, "09_przegladarka");
        FilesActivity.demoStorage = new long[] {49L << 30, 128L << 30};
        FilesActivity.demoCats = new String[][] {{"gallery", "Obrazy", "1 248 plików", "8,2 GB"}, {"video", "Wideo", "86 plików", "21 GB"},
            {"music", "Muzyka", "412 plików", "3,1 GB"}, {"doc", "Dokumenty", "74 pliki", "640 MB"}, {"down", "Pobrane", "23 pliki", "1,4 GB"}};
        shot(FilesActivity.class, "10_pliki");
        RecorderActivity.demoSeconds = 42;
        RecorderActivity.demoList = new String[][] {{"Notatka głosowa 12", "Dziś · 01:18"}, {"Wykład z historii", "Wczoraj · 24:50"}, {"Pomysł na projekt", "wt · 00:36"}};
        shot(RecorderActivity.class, "11_dyktafon");
        shot(CameraActivity.class, "04_aparat");
    }
}
