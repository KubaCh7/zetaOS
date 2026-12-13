package com.zetaos.drop;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SearchNormTest {
    @Test
    public void lowerCaseWithoutAccents() {
        assertEquals("wyswietlacz", SettingsSearchActivity.norm("Wyświetlacz"));
        assertEquals("dzwiek", SettingsSearchActivity.norm("DŹWIĘK"));
        assertEquals("lacznosc", SettingsSearchActivity.norm("Łączność"));
        assertEquals("wi-fi", SettingsSearchActivity.norm("Wi-Fi"));
        assertEquals("", SettingsSearchActivity.norm(""));
    }
}
