package com.zetaos.home;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * What is where on the home screen: the first page (under the calendar card), the other
 * pages, the dock and folders. No views in here, so every rule can be tested on a PC.
 *
 * Saved as JSON in the "home" preferences. "pages" keeps the shape older versions wrote
 * (an array of pages, each an array of "package/class" strings); a folder is an object
 * {"folder": name, "items": [...]} in place of a string.
 */
final class HomeLayout {
    /** Containers: the dock, the first page, then pages 1..n. */
    static final int DOCK = -1, FIRST = 0;
    static final int DOCK_SIZE = 4;

    /** Key of an empty cell: lets icons stand anywhere on a page's grid, not only side by side. */
    static final String EMPTY = "empty:";

    /** An app ("package/class"), a first-page slot ("slot:phone"), an empty cell or a folder. */
    static final class Item {
        final String key;       // null for a folder
        String name;            // folder name
        final List<Item> items; // folder content, null for an app

        private Item(String key, String name, List<Item> items) {
            this.key = key;
            this.name = name;
            this.items = items;
        }

        static Item app(String key) { return new Item(key, null, null); }

        static Item folder(String name, List<Item> items) { return new Item(null, name, new ArrayList<>(items)); }

        boolean isFolder() { return items != null; }

        boolean isSlot() { return key != null && key.startsWith("slot:"); }

        static Item space() { return new Item(EMPTY, null, null); }

        boolean isSpace() { return EMPTY.equals(key); }

        /** Package of an app item, or null for slots and folders. */
        String pkg() {
            if (key == null || isSlot() || isSpace()) return null;
            int slash = key.indexOf('/');
            return slash < 0 ? key : key.substring(0, slash);
        }
    }

    final List<Item> first = new ArrayList<>();
    final List<List<Item>> pages = new ArrayList<>();
    final List<Item> dock = new ArrayList<>();
    boolean dockOn;

    /**
     * Reads a saved layout. Anything unreadable is skipped rather than failing: a layout
     * must never stop the home screen from starting. A missing first page gets the default
     * slots.
     */
    static HomeLayout load(String firstJson, String pagesJson, String dockJson, boolean dockOn, String[] defaultFirst) {
        HomeLayout l = new HomeLayout();
        l.dockOn = dockOn;
        if (firstJson == null) {
            for (String k : defaultFirst) l.first.add(Item.app(k));
        } else {
            l.first.addAll(items(firstJson));
        }
        try {
            JSONArray arr = new JSONArray(pagesJson == null ? "[]" : pagesJson);
            for (int i = 0; i < arr.length(); i++) {
                JSONArray pg = arr.optJSONArray(i);
                if (pg == null) continue;
                List<Item> page = items(pg);
                if (!page.isEmpty()) l.pages.add(page);
            }
        } catch (JSONException ignored) { }
        if (dockJson != null) l.dock.addAll(items(dockJson));
        for (int i = l.dock.size() - 1; i >= 0; i--) if (l.dock.get(i).isSpace()) l.dock.remove(i); // the dock is always packed
        while (l.dock.size() > DOCK_SIZE) l.first.add(l.dock.remove(l.dock.size() - 1));
        for (int i = l.dock.size() - 1; i >= 0; i--) {
            if (l.dock.get(i).isFolder()) l.first.add(l.dock.remove(i)); // the dock holds apps only
        }
        if (!l.dockOn && !l.dock.isEmpty()) { // a dock that is off is not on screen: nothing may hide in it
            l.first.addAll(0, l.dock);
            l.dock.clear();
        }
        if (dockOn && dockJson == null) { // switched on from outside before it was ever filled
            l.dockOn = false;
            l.setDock(true);
        }
        l.prune();
        return l;
    }

    private static List<Item> items(String json) {
        try {
            return items(new JSONArray(json));
        } catch (JSONException e) {
            return new ArrayList<>();
        }
    }

    private static List<Item> items(JSONArray a) {
        List<Item> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            Object o = a.opt(i);
            // An older version that met a folder saved it back as text: read that too.
            if (o instanceof String && ((String) o).startsWith("{")) {
                try { o = new JSONObject((String) o); } catch (JSONException e) { continue; }
            }
            if (o instanceof String) {
                if (!((String) o).isEmpty()) out.add(Item.app((String) o));
            } else if (o instanceof JSONObject) {
                JSONObject f = (JSONObject) o;
                JSONArray in = f.optJSONArray("items");
                List<Item> kids = new ArrayList<>();
                if (in != null) {
                    for (int j = 0; j < in.length(); j++) {
                        String k = in.optString(j, "");
                        if (!k.isEmpty() && !k.startsWith("{")) kids.add(Item.app(k)); // folders do not nest
                    }
                }
                if (kids.size() == 1) out.add(kids.get(0));
                else if (kids.size() > 1) out.add(Item.folder(f.optString("folder", ""), kids));
            }
        }
        return out;
    }

    private static JSONArray json(List<Item> list) {
        JSONArray a = new JSONArray();
        for (Item it : list) {
            if (!it.isFolder()) {
                a.put(it.key);
                continue;
            }
            try {
                JSONArray in = new JSONArray();
                for (Item k : it.items) in.put(k.key);
                a.put(new JSONObject().put("folder", it.name == null ? "" : it.name).put("items", in));
            } catch (JSONException ignored) { }
        }
        return a;
    }

    String firstJson() { return json(first).toString(); }

    String dockJson() { return json(dock).toString(); }

    String pagesJson() {
        JSONArray a = new JSONArray();
        for (List<Item> p : pages) if (!p.isEmpty()) a.put(json(p));
        return a.toString();
    }

    /** The list behind a container number, or null when there is no such page. */
    List<Item> container(int c) {
        if (c == DOCK) return dock;
        if (c == FIRST) return first;
        return c >= 1 && c <= pages.size() ? pages.get(c - 1) : null;
    }

    /** True when the app (or slot) is anywhere on the home screen, folders included. */
    boolean contains(String key) {
        for (int c = DOCK; c <= pages.size(); c++) {
            for (Item it : container(c)) {
                if (key.equals(it.key)) return true;
                if (it.isFolder()) for (Item k : it.items) if (key.equals(k.key)) return true;
            }
        }
        return false;
    }

    /**
     * Puts a new app on the last page, or on a new page when that one is full.
     * Returns the page number it went to, or -1 when it is on the home screen already.
     */
    /**
     * Same, but the first page comes first: an empty cell there, or the room after its last icon,
     * before the other pages. Returns 0 for the first page, else the page number, -1 if already there.
     */
    int add(String key, int firstCap, int pageCap) {
        if (contains(key)) return -1;
        for (int i = 0; i < first.size(); i++) {
            if (first.get(i).isSpace()) { first.set(i, Item.app(key)); return 0; }
        }
        if (first.size() < Math.max(1, firstCap)) { first.add(Item.app(key)); return 0; }
        return add(key, pageCap);
    }

    int add(String key, int pageCap) {
        if (contains(key)) return -1;
        if (pages.isEmpty() || pages.get(pages.size() - 1).size() >= Math.max(1, pageCap)) pages.add(new ArrayList<>());
        pages.get(pages.size() - 1).add(Item.app(key));
        return pages.size();
    }

    /** Takes an item away. Empty pages disappear. */
    Item remove(int c, int i) {
        List<Item> list = container(c);
        if (list == null || i < 0 || i >= list.size()) return null;
        Item it = list.remove(i);
        prune();
        return it;
    }

    /** Takes one app out of a folder and puts it right after the folder. A folder of one dissolves. */
    boolean takeOut(int c, int i, int child) {
        List<Item> list = container(c);
        if (list == null || i < 0 || i >= list.size() || !list.get(i).isFolder()) return false;
        Item f = list.get(i);
        if (child < 0 || child >= f.items.size()) return false;
        Item k = f.items.remove(child);
        if (c == DOCK && list.size() >= DOCK_SIZE && f.items.size() > 1) first.add(0, k);
        else list.add(i + 1, k);
        settle(list, i);
        return true;
    }

    /** Turns a folder back into its apps, where the folder was. */
    boolean dissolve(int c, int i) {
        List<Item> list = container(c);
        if (list == null || i < 0 || i >= list.size() || !list.get(i).isFolder()) return false;
        Item f = list.remove(i);
        list.addAll(i, f.items);
        return true;
    }

    /** Removes every icon of an uninstalled app. True when something changed. */
    boolean removePackage(String pkg) {
        boolean changed = false;
        for (int c = DOCK; c <= pages.size(); c++) {
            List<Item> list = container(c);
            for (int i = list.size() - 1; i >= 0; i--) {
                Item it = list.get(i);
                if (it.isFolder()) {
                    for (int j = it.items.size() - 1; j >= 0; j--) {
                        if (pkg.equals(it.items.get(j).pkg())) { it.items.remove(j); changed = true; }
                    }
                    settle(list, i);
                } else if (pkg.equals(it.pkg())) {
                    list.remove(i);
                    changed = true;
                }
            }
        }
        if (changed) prune();
        return changed;
    }

    /** A folder left with one app turns back into that app; an empty one goes away. */
    private static void settle(List<Item> list, int i) {
        Item f = list.get(i);
        if (!f.isFolder()) return;
        if (f.items.size() == 1) list.set(i, f.items.get(0));
        else if (f.items.isEmpty()) list.remove(i);
    }

    /** Empty cells at the end of a page mean nothing: they go. */
    private void trim() {
        for (int c = FIRST; c <= pages.size(); c++) {
            List<Item> list = container(c);
            while (!list.isEmpty() && list.get(list.size() - 1).isSpace()) list.remove(list.size() - 1);
        }
    }

    private void prune() {
        trim();
        for (int i = pages.size() - 1; i >= 0; i--) if (pages.get(i).isEmpty()) pages.remove(i);
    }

    /**
     * Moves an item to position {@code to} of a container (before what is there now;
     * the size of the container means "at the end"). A page that does not exist yet
     * (one past the last) is created. False when the move is not possible.
     */
    boolean move(int fc, int fi, int tc, int to) {
        List<Item> from = container(fc);
        if (from == null || fi < 0 || fi >= from.size()) return false;
        if (tc == pages.size() + 1) pages.add(new ArrayList<>());
        List<Item> target = container(tc);
        if (target == null) return false;
        if (tc == DOCK && !dockOn) return false; // not on screen: the icon would vanish
        if (tc == DOCK && fc != DOCK && dock.size() >= DOCK_SIZE) { prune(); return false; }
        if (tc == DOCK && from.get(fi).isFolder()) { prune(); return false; } // the dock holds apps only
        Item it = from.remove(fi);
        if (from == target && to > fi) to--; // the list got shorter in front of the target
        to = Math.max(0, Math.min(target.size(), to));
        target.add(to, it);
        prune();
        return true;
    }

    /**
     * Puts an item into an empty cell of a page (cell = row * 4 + column), wherever it is:
     * the cell it leaves stays empty and the others do not move. False when the cell is
     * taken, past what a page holds ({@code cap}) or the move is not possible. The dock
     * is not a grid and does not take part.
     */
    boolean moveToCell(int fc, int fi, int tc, int cell, int cap) {
        List<Item> from = container(fc);
        if (from == null || fi < 0 || fi >= from.size() || tc == DOCK || cell < 0 || cell >= Math.max(1, cap)) return false;
        if (from.get(fi).isSpace()) return false;
        if (tc == pages.size() + 1) pages.add(new ArrayList<>());
        List<Item> target = container(tc);
        if (target == null) { prune(); return false; }
        if ((from == target && fi == cell) || (cell < target.size() && !target.get(cell).isSpace())) { prune(); return false; }
        Item it = from.get(fi);
        if (fc == DOCK) from.remove(fi); else from.set(fi, Item.space());
        while (target.size() <= cell) target.add(Item.space());
        target.set(cell, it);
        prune();
        return true;
    }

    /**
     * Drops one icon onto another. Two apps become a folder where the target was; an app
     * dropped on a folder joins it. Folders are not put into folders, and the dock has none.
     */
    boolean dropOnto(int fc, int fi, int tc, int ti) {
        List<Item> from = container(fc), target = container(tc);
        if (from == null || target == null || fi < 0 || fi >= from.size() || ti < 0 || ti >= target.size()) return false;
        if (from == target && fi == ti) return false;
        Item dragged = from.get(fi), onto = target.get(ti);
        if (dragged.isFolder() || tc == DOCK) return false;
        from.remove(fi);
        if (from == target && fi < ti) ti--;
        if (onto.isFolder()) {
            onto.items.add(dragged);
        } else {
            List<Item> kids = new ArrayList<>();
            kids.add(onto);
            kids.add(dragged);
            target.set(ti, Item.folder("", kids));
        }
        prune();
        return true;
    }

    /**
     * Makes everything fit: what does not fit on a page moves to the front of the next
     * one, and a new last page is opened when needed.
     */
    void reflow(int firstCap, int pageCap) {
        firstCap = Math.max(1, firstCap);
        pageCap = Math.max(1, pageCap);
        trim();
        List<Item> spill = new ArrayList<>();
        while (first.size() > firstCap) {
            Item last = first.remove(first.size() - 1);
            if (!last.isSpace()) spill.add(0, last);
        }
        for (int p = 0; p < pages.size() || !spill.isEmpty(); p++) {
            if (p == pages.size()) pages.add(new ArrayList<>());
            List<Item> page = pages.get(p);
            page.addAll(0, spill);
            spill = new ArrayList<>();
            while (page.size() > pageCap) {
                Item last = page.remove(page.size() - 1);
                if (!last.isSpace()) spill.add(0, last); // an empty cell does not travel
            }
        }
        prune();
    }

    /**
     * Switches the dock. Turning it on for the first time moves the first row of the first
     * page into it; turning it off puts its icons back at the front of the first page.
     * Nothing is lost and nothing is doubled either way.
     */
    void setDock(boolean on) {
        if (on == dockOn) return;
        dockOn = on;
        if (on) {
            if (dock.isEmpty()) {
                for (int i = 0; i < first.size() && dock.size() < DOCK_SIZE; ) {
                    if (first.get(i).isFolder() || first.get(i).isSpace()) { i++; continue; }
                    dock.add(first.remove(i));
                }
            }
        } else {
            first.addAll(0, dock);
            dock.clear();
        }
    }
}
