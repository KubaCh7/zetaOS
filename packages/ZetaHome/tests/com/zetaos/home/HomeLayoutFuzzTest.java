package com.zetaos.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * Thousands of random moves on the home screen layout. After every one of them the same
 * things must hold: no icon is lost, none is doubled, the dock has at most four apps and
 * no folders, a folder has at least two apps, there is no empty page, and what is saved
 * reads back the same. A failure prints the seed and the moves that led to it.
 * (Runs under Robolectric only for org.json.)
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30)
public class HomeLayoutFuzzTest {
    private static final String[] SLOTS = {"slot:phone", "slot:messages", "slot:camera", "slot:gallery",
            "slot:clock", "slot:music", "slot:calendar", "slot:settings"};

    @Test
    public void randomMovesNeverLoseOrDoubleAnIcon() {
        for (long seed = 1; seed <= 400; seed++) run(seed, 300);
    }

    @Test
    public void longRunsWithManyApps() {
        for (long seed = 1000; seed < 1010; seed++) run(seed, 5000);
    }

    private static void run(long seed, int steps) {
        Random r = new Random(seed);
        HomeLayout l = HomeLayout.load(null, "[]", null, false, SLOTS);
        List<String> want = new ArrayList<>(java.util.Arrays.asList(SLOTS));
        List<String> trail = new ArrayList<>();
        int made = 0;
        for (int step = 0; step < steps; step++) {
            String op;
            int c = r.nextInt(l.pages.size() + 4) - 2;      // also containers that do not exist
            int size = l.container(c) == null ? 0 : l.container(c).size();
            int i = r.nextInt(size + 2) - 1;                // also indices that do not exist
            switch (r.nextInt(12)) {
                case 0: case 1: case 2: {
                    String key = "com.app" + (made++ % 60) + "/com.app.Main" + (made / 60);
                    int page = l.add(key, 4 + r.nextInt(20));
                    op = "add " + key + " -> " + page;
                    if (page >= 0) want.add(key);
                    else assertTrue(trail(seed, trail, op), l.contains(key));
                    break;
                }
                case 3: {
                    HomeLayout.Item gone = l.remove(c, i);
                    op = "remove " + c + "," + i;
                    if (gone != null) {
                        if (gone.isFolder()) for (HomeLayout.Item k : gone.items) want.remove(k.key);
                        else want.remove(gone.key);
                    }
                    break;
                }
                case 4: case 5: {
                    int tc = r.nextInt(l.pages.size() + 4) - 2;
                    int to = r.nextInt(8) - 1;
                    op = "move " + c + "," + i + " -> " + tc + "," + to + " = " + l.move(c, i, tc, to);
                    break;
                }
                case 6: case 7: {
                    int tc = r.nextInt(l.pages.size() + 3) - 1;
                    int tsize = l.container(tc) == null ? 0 : l.container(tc).size();
                    int ti = r.nextInt(tsize + 2) - 1;
                    op = "dropOnto " + c + "," + i + " -> " + tc + "," + ti + " = " + l.dropOnto(c, i, tc, ti);
                    break;
                }
                case 8: {
                    int child = r.nextInt(5) - 1;
                    op = "takeOut " + c + "," + i + "," + child + " = " + l.takeOut(c, i, child);
                    break;
                }
                case 9: {
                    if (r.nextBoolean()) op = "dissolve " + c + "," + i + " = " + l.dissolve(c, i);
                    else { l.setDock(!l.dockOn); op = "setDock " + l.dockOn; }
                    break;
                }
                case 10: {
                    int firstCap = 4 * (1 + r.nextInt(4)), pageCap = 4 * (1 + r.nextInt(5));
                    l.reflow(firstCap, pageCap);
                    op = "reflow " + firstCap + "," + pageCap;
                    assertTrue(trail(seed, trail, op) + "\n" + describe(l), l.first.size() <= firstCap);
                    for (List<HomeLayout.Item> p : l.pages) assertTrue(trail(seed, trail, op), p.size() <= pageCap);
                    break;
                }
                default: {
                    if (r.nextInt(3) == 0 && !want.isEmpty()) {
                        // an app is uninstalled: every icon of that package goes, nothing else
                        String key = want.get(r.nextInt(want.size()));
                        String pkg = HomeLayout.Item.app(key).pkg();
                        op = "removePackage " + pkg;
                        if (pkg != null) {
                            l.removePackage(pkg);
                            for (int k = want.size() - 1; k >= 0; k--) {
                                if (pkg.equals(HomeLayout.Item.app(want.get(k)).pkg())) want.remove(k);
                            }
                        }
                    } else {
                        // saved and read back, as when the launcher restarts
                        String before = describe(l);
                        l = HomeLayout.load(l.firstJson(), l.pagesJson(), l.dockJson(), l.dockOn, SLOTS);
                        op = "save and load";
                        assertEquals(trail(seed, trail, op), before, describe(l));
                    }
                    break;
                }
            }
            trail.add(op);
            if (trail.size() > 25) trail.remove(0);
            check(l, want, seed, trail);
        }
    }

    private static void check(HomeLayout l, List<String> want, long seed, List<String> trail) {
        String why = trail(seed, trail, null) + "\n" + describe(l);
        List<String> have = new ArrayList<>();
        for (int c = HomeLayout.DOCK; c <= l.pages.size(); c++) {
            for (HomeLayout.Item it : l.container(c)) {
                if (!it.isFolder()) { have.add(it.key); continue; }
                assertTrue("a folder with fewer than two apps: " + why, it.items.size() >= 2);
                assertFalse("a folder in the dock: " + why, c == HomeLayout.DOCK);
                for (HomeLayout.Item k : it.items) {
                    assertFalse("a folder inside a folder: " + why, k.isFolder());
                    have.add(k.key);
                }
            }
        }
        assertTrue("more than four in the dock: " + why, l.dock.size() <= HomeLayout.DOCK_SIZE);
        if (!l.dockOn) assertTrue("icons left in a dock that is switched off: " + why, l.dock.isEmpty());
        for (List<HomeLayout.Item> p : l.pages) assertFalse("an empty page: " + why, p.isEmpty());
        List<String> a = new ArrayList<>(have), b = new ArrayList<>(want);
        Collections.sort(a);
        Collections.sort(b);
        if (!a.equals(b)) {
            List<String> lost = new ArrayList<>(b), extra = new ArrayList<>(a);
            for (String k : a) lost.remove(k);
            for (String k : b) extra.remove(k);
            fail("icons lost " + lost + ", icons doubled or invented " + extra + ": " + why);
        }
    }

    private static String trail(long seed, List<String> trail, String last) {
        return "seed " + seed + ", last moves: " + trail + (last == null ? "" : " then " + last);
    }

    private static String describe(HomeLayout l) {
        StringBuilder b = new StringBuilder("dock" + (l.dockOn ? "(on)" : "(off)") + "=").append(list(l.dock));
        b.append(" first=").append(list(l.first));
        for (int p = 0; p < l.pages.size(); p++) b.append(" page").append(p + 1).append('=').append(list(l.pages.get(p)));
        return b.toString();
    }

    private static String list(List<HomeLayout.Item> items) {
        StringBuilder b = new StringBuilder("[");
        for (HomeLayout.Item it : items) {
            if (b.length() > 1) b.append(' ');
            if (!it.isFolder()) { b.append(it.key); continue; }
            b.append('{').append(it.name).append(':');
            for (HomeLayout.Item k : it.items) b.append(' ').append(k.key);
            b.append('}');
        }
        return b.append(']').toString();
    }

    /** Whatever is in the saved text, reading it must neither fail nor break the rules. */
    @Test
    public void brokenSavedLayoutsNeverStopTheHomeScreen() {
        String[] bad = {
            "", " ", "null", "[", "]", "{}", "[null]", "[[null,1,true,{\"items\":5}]]", "[[[\"a/b\"]]]",
            "[{\"folder\":7,\"items\":[\"a/b\",{\"x\":1},\"\",null]}]", "[[\"{broken\"]]", "[[\"\"]]",
            "[\"a/b\",\"a/b\",\"a/b\",\"a/b\",\"a/b\",\"a/b\"]", "[{\"folder\":\"x\"}]", "[{\"items\":[]}]",
            "[{\"folder\":\"one\",\"items\":[\"a/b\"]}]", "[{\"folder\":\"f\",\"items\":[\"a/b\",\"c/d\"]},\"e/f\",\"g/h\",\"i/j\",\"k/l\"]",
            "[[{\"folder\":\"deep\",\"items\":[\"{\\\"folder\\\":\\\"in\\\",\\\"items\\\":[]}\",\"a/b\",\"c/d\"]}]]",
            "\"text\"", "12", "[1e999]", "[[\"a/b\"],\"c/d\",[],[[]],{}]",
        };
        StringBuilder huge = new StringBuilder("[[");
        for (int i = 0; i < 5000; i++) huge.append(i == 0 ? "" : ",").append("\"p").append(i).append("/c\"");
        huge.append("]]");
        List<String> all = new ArrayList<>(java.util.Arrays.asList(bad));
        all.add(huge.toString());
        all.add(null);
        for (String first : all) {
            for (String pages : all) {
                for (String dock : new String[] {null, "[]", first, pages}) {
                    for (boolean on : new boolean[] {false, true}) {
                        HomeLayout l;
                        try {
                            l = HomeLayout.load(first, pages, dock, on, SLOTS);
                            // and the launcher's own next steps on it
                            l.reflow(8, 16);
                            l.setDock(!l.dockOn);
                            l.setDock(!l.dockOn);
                            l.firstJson();
                            l.pagesJson();
                            l.dockJson();
                        } catch (RuntimeException e) {
                            throw new AssertionError("load failed for first=" + cut(first) + " pages=" + cut(pages)
                                    + " dock=" + cut(dock) + " on=" + on, e);
                        }
                        String why = "first=" + cut(first) + " pages=" + cut(pages) + " dock=" + cut(dock) + " on=" + on;
                        assertTrue("dock too full: " + why, l.dock.size() <= HomeLayout.DOCK_SIZE);
                        for (HomeLayout.Item it : l.dock) assertFalse("folder in the dock: " + why, it.isFolder());
                        for (int c = HomeLayout.DOCK; c <= l.pages.size(); c++) {
                            for (HomeLayout.Item it : l.container(c)) {
                                if (it.isFolder()) assertTrue("small folder: " + why, it.items.size() >= 2);
                            }
                        }
                        for (List<HomeLayout.Item> p : l.pages) assertFalse("empty page: " + why, p.isEmpty());
                        if (!l.dockOn) assertTrue("icons hidden in a dock that is off: " + why, l.dock.isEmpty());
                    }
                }
            }
        }
    }

    private static String cut(String s) {
        return s == null ? "null" : s.length() > 60 ? s.substring(0, 60) + "..." : s;
    }
}
