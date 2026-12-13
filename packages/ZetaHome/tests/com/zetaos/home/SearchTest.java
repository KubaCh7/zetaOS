package com.zetaos.home;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;

public class SearchTest {
    @Test
    public void foldDropsAccentsAndCase() {
        assertEquals("wiadomosci", Search.fold("Wiadomości"));
        assertEquals("lodz", Search.fold("ŁÓDŹ"));
        assertEquals("zolc gesla jazn", Search.fold("  Żółć gęślą jaźń "));
        assertEquals("", Search.fold(null));
    }

    @Test
    public void emptyQueryKeepsEverythingInOrder() {
        List<String> keys = Arrays.asList("aparat", "kalendarz", "mapy");
        assertEquals(Arrays.asList(0, 1, 2), Search.rank(keys, ""));
        assertEquals(Arrays.asList(0, 1, 2), Search.rank(keys, "   "));
    }

    @Test
    public void namesThatStartWithTheQueryComeFirst() {
        List<String> keys = Arrays.asList("aparat", "kalkulator", "mapy", "notatki", "ustawienia", "zegar");
        // "a": aparat starts with it; the others only contain it
        assertEquals(Arrays.asList(0, 1, 2, 3, 4, 5), Search.rank(keys, "a"));
        assertEquals(Arrays.asList(1, 3, 0, 2),
                Search.rank(Arrays.asList("notatka", "kalendarz", "mapka", "kalkulator"), "ka"));
        assertEquals(Arrays.asList(4), Search.rank(keys, "ust"));
        assertEquals(Arrays.asList(), Search.rank(keys, "qq"));
    }

    @Test
    public void queryIsFoldedToo() {
        List<String> keys = Arrays.asList(Search.fold("Wiadomości"), Search.fold("Zdjęcia"));
        assertEquals(Arrays.asList(0), Search.rank(keys, "WIADOMOŚ"));
        assertEquals(Arrays.asList(1), Search.rank(keys, "zdje"));
    }
}
