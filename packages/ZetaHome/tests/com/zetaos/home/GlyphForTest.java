package com.zetaos.home;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** Which glyph a package gets. The system apps of LineageOS 18.1 must all have one. */
public class GlyphForTest {
    @Test
    public void lineageSystemApps() {
        assertEquals(R.drawable.ic_phone, DropIcon.glyphFor("com.android.dialer"));
        assertEquals(R.drawable.ic_contacts, DropIcon.glyphFor("com.android.contacts"));
        assertEquals(R.drawable.ic_messages, DropIcon.glyphFor("com.android.messaging"));
        assertEquals(R.drawable.ic_camera, DropIcon.glyphFor("org.lineageos.aperture"));
        assertEquals(R.drawable.ic_camera, DropIcon.glyphFor("org.lineageos.snap"));
        assertEquals(R.drawable.ic_gallery, DropIcon.glyphFor("com.android.gallery3d"));
        assertEquals(R.drawable.ic_clock, DropIcon.glyphFor("com.android.deskclock"));
        assertEquals(R.drawable.ic_music, DropIcon.glyphFor("org.lineageos.eleven"));
        assertEquals(R.drawable.ic_calendar, DropIcon.glyphFor("org.lineageos.etar"));
        assertEquals(R.drawable.ic_settings, DropIcon.glyphFor("com.android.settings"));
        assertEquals(R.drawable.ic_settings, DropIcon.glyphFor("com.zetaos.drop"));
        assertEquals(R.drawable.ic_calc, DropIcon.glyphFor("com.android.calculator2"));
        assertEquals(R.drawable.ic_browser, DropIcon.glyphFor("org.lineageos.jelly"));
        assertEquals(R.drawable.ic_files, DropIcon.glyphFor("com.android.documentsui"));
        assertEquals(R.drawable.ic_mic, DropIcon.glyphFor("org.lineageos.recorder"));
        assertEquals(R.drawable.ic_radio, DropIcon.glyphFor("com.android.fmradio"));
        assertEquals(R.drawable.ic_mail, DropIcon.glyphFor("com.android.email"));
    }

    @Test
    public void commonAppsFromOutside() {
        assertEquals(R.drawable.ic_browser, DropIcon.glyphFor("com.android.chrome"));
        assertEquals(R.drawable.ic_browser, DropIcon.glyphFor("org.mozilla.firefox"));
        assertEquals(R.drawable.ic_maps, DropIcon.glyphFor("com.google.android.apps.maps"));
        assertEquals(R.drawable.ic_play, DropIcon.glyphFor("com.google.android.youtube"));
        assertEquals(R.drawable.ic_bag, DropIcon.glyphFor("com.android.vending"));
        assertEquals(R.drawable.ic_bag, DropIcon.glyphFor("org.fdroid.fdroid"));
        assertEquals(R.drawable.ic_music, DropIcon.glyphFor("com.spotify.music"));
        assertEquals(R.drawable.ic_mail, DropIcon.glyphFor("com.google.android.gm"));
        assertEquals(R.drawable.ic_messages, DropIcon.glyphFor("com.whatsapp"));
        assertEquals(R.drawable.ic_messages, DropIcon.glyphFor("org.telegram.messenger"));
        assertEquals(R.drawable.ic_messages, DropIcon.glyphFor("org.thoughtcrime.securesms"));
        assertEquals(R.drawable.ic_download, DropIcon.glyphFor("org.lineageos.updater"));
        assertEquals("YouTube Music is music, not video", R.drawable.ic_music,
                DropIcon.glyphFor("com.google.android.apps.youtube.music"));
    }

    @Test
    public void unknownAppsKeepTheirOwnIcon() {
        assertEquals(0, DropIcon.glyphFor("com.example.game"));
        assertEquals(0, DropIcon.glyphFor(""));
        assertEquals(0, DropIcon.glyphFor(null));
    }

    @Test
    public void caseDoesNotMatter() {
        assertEquals(R.drawable.ic_phone, DropIcon.glyphFor("Com.Android.Dialer"));
    }
}
