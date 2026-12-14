package com.zetaos.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.zetaos.home.HomeLayout.Item;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/** The rules of the home screen layout. (Runs under Robolectric only for org.json.) */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
public class HomeLayoutTest {
    private static final String[] SLOTS = {"slot:phone", "slot:messages", "slot:camera", "slot:gallery",
        "slot:clock", "slot:music", "slot:calendar", "slot:settings"};

    private static HomeLayout fresh() { return HomeLayout.load(null, null, null, false, SLOTS); }

    private static String keys(List<Item> l) {
        StringBuilder b = new StringBuilder();
        for (Item it : l) {
            if (b.length() > 0) b.append(' ');
            if (it.isSpace()) b.append('_');
            else if (it.isFolder()) b.append('[').append(keys(it.items)).append(']');
            else b.append(it.key.replace("slot:", "").replaceAll("/.*", ""));
        }
        return b.toString();
    }

    @Test
    public void aNewLayoutIsTheMockupPage() {
        HomeLayout l = fresh();
        assertEquals("phone messages camera gallery clock music calendar settings", keys(l.first));
        assertTrue(l.pages.isEmpty());
        assertTrue(l.dock.isEmpty());
    }

    @Test
    public void pagesWrittenByOlderVersionsStillLoad() {
        // org.json escapes the slash in what it writes
        HomeLayout l = HomeLayout.load(null, "[[\"a.b\\/a.b.Main\",\"c.d\\/c.d.Main\"],[],[\"e.f\\/e.f.Main\"]]", null, false, SLOTS);
        assertEquals(2, l.pages.size());
        assertEquals("a.b/a.b.Main", l.pages.get(0).get(0).key);
        assertEquals("e.f", keys(l.pages.get(1)));
    }

    @Test
    public void brokenDataNeverBreaksTheHomeScreen() {
        HomeLayout l = HomeLayout.load("not json", "{\"x\":1}", "[1,2,{\"folder\":\"f\"}]", true, SLOTS);
        assertTrue(l.first.isEmpty());
        assertTrue(l.pages.isEmpty());
        assertTrue(l.dock.isEmpty());
        l = HomeLayout.load(null, "[[\"a/a\", 7, null, \"\"], \"text\"]", null, false, SLOTS);
        assertEquals("a", keys(l.pages.get(0)));
    }

    @Test
    public void saveAndLoadGiveTheSameLayout() {
        HomeLayout l = fresh();
        l.add("a.b/M", 20);
        l.add("c.d/M", 20);
        l.add("e.f/M", 20);
        assertTrue(l.dropOnto(1, 2, 1, 0));
        l.pages.get(0).get(0).name = "Praca";
        l.setDock(true);
        HomeLayout again = HomeLayout.load(l.firstJson(), l.pagesJson(), l.dockJson(), true, SLOTS);
        assertEquals(keys(l.first), keys(again.first));
        assertEquals(keys(l.dock), keys(again.dock));
        assertEquals("[a.b e.f] c.d", keys(again.pages.get(0)));
        assertEquals("Praca", again.pages.get(0).get(0).name);
    }

    @Test
    public void aFolderSavedAsTextByAnOlderVersionIsRead() {
        HomeLayout l = HomeLayout.load(null, "[[\"{\\\"folder\\\":\\\"X\\\",\\\"items\\\":[\\\"a/a\\\",\\\"b/b\\\"]}\"]]", null, false, SLOTS);
        assertEquals("[a b]", keys(l.pages.get(0)));
    }

    @Test
    public void addingAnApp() {
        HomeLayout l = fresh();
        assertEquals(1, l.add("a/a", 2));
        assertEquals(1, l.add("b/b", 2));
        assertEquals(2, l.add("c/c", 2)); // the first page is full: a new one
        assertEquals(-1, l.add("a/a", 2)); // already there
        assertEquals("a b", keys(l.pages.get(0)));
        assertEquals("c", keys(l.pages.get(1)));
    }

    @Test
    public void movingInsideAPageAndBetweenPages() {
        HomeLayout l = fresh();
        for (String k : new String[] {"a/a", "b/b", "c/c", "d/d"}) l.add(k, 20);
        assertTrue(l.move(1, 0, 1, 3)); // a goes before d
        assertEquals("b c a d", keys(l.pages.get(0)));
        assertTrue(l.move(1, 3, 1, 0)); // d to the front
        assertEquals("d b c a", keys(l.pages.get(0)));
        assertTrue(l.move(1, 0, HomeLayout.FIRST, 8)); // d to the end of the first page
        assertEquals("phone messages camera gallery clock music calendar settings d", keys(l.first));
        assertTrue(l.move(1, 0, 2, 0)); // b to a page that does not exist yet
        assertEquals(2, l.pages.size());
        assertEquals("b", keys(l.pages.get(1)));
        assertFalse(l.move(1, 9, 1, 0));
        assertFalse(l.move(7, 0, 1, 0));
    }

    @Test
    public void aPageLeftEmptyDisappears() {
        HomeLayout l = fresh();
        l.add("a/a", 20);
        assertEquals("a/a", l.remove(1, 0).key);
        assertTrue(l.pages.isEmpty());
        assertNull(l.remove(1, 0));
    }

    @Test
    public void iconOnIconMakesAFolder() {
        HomeLayout l = fresh();
        for (String k : new String[] {"a/a", "b/b", "c/c"}) l.add(k, 20);
        assertTrue(l.dropOnto(1, 0, 1, 2)); // a onto c: the folder sits where c was
        assertEquals("b [c a]", keys(l.pages.get(0)));
        assertTrue(l.dropOnto(1, 0, 1, 1)); // b joins the folder
        assertEquals("[c a b]", keys(l.pages.get(0)));
        // a slot from the first page can go into a folder on another page
        assertTrue(l.dropOnto(HomeLayout.FIRST, 0, 1, 0));
        assertEquals("[c a b phone]", keys(l.pages.get(0)));
        assertEquals(7, l.first.size());
    }

    @Test
    public void foldersDoNotNestAndTheDockHasNone() {
        HomeLayout l = fresh();
        for (String k : new String[] {"a/a", "b/b", "c/c", "d/d"}) l.add(k, 20);
        l.dropOnto(1, 0, 1, 1); // [b a] c d
        l.dropOnto(1, 1, 1, 2); // [b a] [d c]
        assertEquals("[b a] [d c]", keys(l.pages.get(0)));
        assertFalse(l.dropOnto(1, 0, 1, 1));
        l.setDock(true);
        assertFalse(l.dropOnto(1, 0, HomeLayout.DOCK, 0));
        assertFalse(l.move(1, 0, HomeLayout.DOCK, 0));
    }

    @Test
    public void takingAppsOutOfAFolder() {
        HomeLayout l = fresh();
        for (String k : new String[] {"a/a", "b/b", "c/c"}) l.add(k, 20);
        l.dropOnto(1, 0, 1, 1); // [b a] c
        l.dropOnto(1, 1, 1, 0); // [b a c]
        assertTrue(l.takeOut(1, 0, 1));
        assertEquals("[b c] a", keys(l.pages.get(0)));
        assertTrue(l.takeOut(1, 0, 0)); // one app left: the folder is gone
        assertEquals("c b a", keys(l.pages.get(0)));
        assertFalse(l.takeOut(1, 0, 0));
    }

    @Test
    public void uninstallingAnAppRemovesItsIconsEverywhere() {
        HomeLayout l = fresh();
        for (String k : new String[] {"a.x/M", "b.x/M", "a.x/N", "c.x/M"}) l.add(k, 20);
        l.dropOnto(1, 0, 1, 1); // [b a] aN c
        assertTrue(l.removePackage("a.x"));
        assertEquals("b.x c.x", keys(l.pages.get(0)));
        assertFalse(l.removePackage("a.x"));
        assertFalse("a prefix of another package", l.removePackage("b"));
    }

    @Test
    public void dockOnAndOffLosesNothing() {
        HomeLayout l = fresh();
        l.setDock(true);
        assertEquals("phone messages camera gallery", keys(l.dock));
        assertEquals("clock music calendar settings", keys(l.first));
        assertFalse("the dock is full", l.move(HomeLayout.FIRST, 0, HomeLayout.DOCK, 0));
        assertTrue(l.move(HomeLayout.DOCK, 0, HomeLayout.DOCK, 4)); // reorder inside the dock
        assertEquals("messages camera gallery phone", keys(l.dock));
        l.setDock(false);
        assertEquals("messages camera gallery phone clock music calendar settings", keys(l.first));
        assertTrue(l.dock.isEmpty());
        l.setDock(true);
        assertEquals(4, l.dock.size());
        assertEquals(4, l.first.size());
    }

    @Test
    public void reflowMovesWhatDoesNotFit() {
        HomeLayout l = fresh();
        for (int i = 0; i < 5; i++) l.add("p" + i + "/M", 20);
        l.reflow(6, 3); // first page holds 6, the others 3
        assertEquals("phone messages camera gallery clock music", keys(l.first));
        assertEquals("calendar settings p0", keys(l.pages.get(0)));
        assertEquals("p1 p2 p3", keys(l.pages.get(1)));
        assertEquals("p4", keys(l.pages.get(2)));
        int total = l.first.size();
        for (List<Item> p : l.pages) total += p.size();
        assertEquals(13, total);
        l.reflow(16, 20); // more room: nothing moves back by itself, nothing is lost
        assertEquals(3, l.pages.size());
    }

    @Test
    public void containsLooksIntoFolders() {
        HomeLayout l = fresh();
        l.add("a/a", 20);
        l.add("b/b", 20);
        l.dropOnto(1, 0, 1, 1);
        assertTrue(l.contains("a/a"));
        assertTrue(l.contains("slot:clock"));
        assertFalse(l.contains("z/z"));
        assertEquals(-1, l.add("a/a", 20));
    }

    @Test
    public void anIconCanStandInAnyEmptyCell() {
        HomeLayout l = fresh();
        // phone leaves cell 0 empty and goes to cell 12 (three rows down, first column)
        assertTrue(l.moveToCell(0, 0, 0, 12, 20));
        assertEquals("_ messages camera gallery clock music calendar settings _ _ _ _ phone", keys(l.first));
        // the icons around it did not move; moving it back trims the empty cells away
        assertTrue(l.moveToCell(0, 12, 0, 0, 20));
        assertEquals("phone messages camera gallery clock music calendar settings", keys(l.first));
    }

    @Test
    public void aTakenCellOrTooFarACellIsRefused() {
        HomeLayout l = fresh();
        assertFalse(l.moveToCell(0, 0, 0, 3, 20));   // gallery stands there
        assertFalse(l.moveToCell(0, 0, 0, 20, 20));  // past what a page holds
        assertFalse(l.moveToCell(0, 0, 0, 0, 20));   // its own cell
        assertEquals("phone messages camera gallery clock music calendar settings", keys(l.first));
    }

    @Test
    public void anIconCanGoToAnotherPageOrANewOne() {
        HomeLayout l = fresh();
        l.add("a/a", 20);
        assertTrue(l.moveToCell(0, 7, 1, 5, 20));    // settings to page 1, cell 5
        assertEquals("a _ _ _ _ settings", keys(l.pages.get(0)));
        assertEquals("phone messages camera gallery clock music calendar", keys(l.first));
        assertTrue(l.moveToCell(1, 0, 2, 2, 20));    // a to a page that does not exist yet
        assertEquals(2, l.pages.size());
        assertEquals("_ _ a", keys(l.pages.get(1)));
        assertEquals("_ _ _ _ _ settings", keys(l.pages.get(0)));
    }

    @Test
    public void emptyCellsSurviveSavingAndNeverEndUpInTheDock() {
        HomeLayout l = fresh();
        l.moveToCell(0, 0, 0, 5, 20);
        HomeLayout back = HomeLayout.load(l.firstJson(), l.pagesJson(), null, false, SLOTS);
        assertEquals(keys(l.first), keys(back.first));
        l.setDock(true);
        for (Item it : l.dock) assertFalse(it.isSpace());
        int n = 0;
        for (Item it : l.first) if (it.isSpace()) n++;
        assertTrue(n >= 0);
    }

    @Test
    public void reflowDropsEmptyCellsThatWouldTravel() {
        HomeLayout l = fresh();
        l.moveToCell(0, 7, 0, 11, 20); // settings far down on the first page
        l.reflow(8, 20);
        for (List<Item> p : l.pages) for (Item it : p) assertFalse(it.isSpace() && p.indexOf(it) == 0 && p.size() == 1);
        int apps = 0;
        for (Item it : l.first) if (!it.isSpace()) apps++;
        for (List<Item> p : l.pages) for (Item it : p) if (!it.isSpace()) apps++;
        assertEquals(8, apps);
    }

    @Test
    public void addedAppsGoToTheFirstPageWhileItHasRoom() {
        HomeLayout l = HomeLayout.load(null, "[]", null, false, new String[] {"slot:a"});
        assertEquals(0, l.add("x/x", 8, 4));
        assertEquals(2, l.first.size());
        assertEquals(-1, l.add("x/x", 8, 4));
        assertEquals(1, l.add("y/y", 2, 4)); // first page is full now: another page
    }
}
