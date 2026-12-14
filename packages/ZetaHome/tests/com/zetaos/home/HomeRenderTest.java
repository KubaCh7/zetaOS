package com.zetaos.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.Process;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import zt.FakeApps;
import zt.Shot;

/**
 * The real home screen, drawn on a PC. Each test saves a PNG to tests/out/render/ZetaHome
 * and checks the things that went wrong on the phone: the drawer showing the home screen
 * through it, the thick white frame, pages cut off while swiping, closing an app into
 * its icon.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w411dp-h845dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class HomeRenderTest {
    private static final String CALC = "com.android.calculator2/com.android.calculator2.Main";
    private static final String NOTES = "com.example.notes/com.example.notes.Main";

    private Context app;
    private Bitmap wall;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        wall = Shot.wallpaper();
        Glass.testWallpaper = wall;
        Glass.reload(app);
        Ui.testAccent = Shot.GOLD;
        Shot.realAnimations();
        FakeApps.install(FakeApps.LINEAGE);
    }

    @After
    public void tearDown() {
        Glass.testWallpaper = null;
    }

    private HomeActivity start() {
        HomeActivity a = Robolectric.buildActivity(HomeActivity.class).setup().get();
        Shot.settle();
        return a;
    }

    private void prefs(String key, String value) {
        app.getSharedPreferences("home", Context.MODE_PRIVATE).edit().putString(key, value).commit();
    }

    private static int[] onScreen(View v) {
        int[] l = new int[2];
        v.getLocationOnScreen(l);
        return l;
    }

    @Test
    public void homeAtRest() {
        HomeActivity a = start();
        assertTrue("glass has the wallpaper", Glass.ready());
        Bitmap b = Shot.render(a, wall);
        Shot.save(b, "home");
        assertEquals(View.VISIBLE, a.home.getVisibility());
        assertEquals(View.INVISIBLE, a.drawer.getVisibility());
        // the card is glass over the wallpaper, not a hole and not a black box
        int[] c = onScreen(a.card);
        double m = Shot.mean(b, c[0] + 20, c[1] + 20, c[0] + a.card.getWidth() - 20, c[1] + a.card.getHeight() - 20);
        assertTrue("card brightness " + m, m > 8 && m < 140);
    }

    @Test
    public void drawerListsTheInstalledApps() {
        HomeActivity a = start();
        a.openDrawer(false);
        Shot.settle();
        StringWriter sw = new StringWriter();
        a.dump("", null, new PrintWriter(sw, true), new String[] {"--zeta"});
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("zeta\\.drawer\\.shown=(\\d+)").matcher(sw.toString());
        assertTrue(sw.toString(), m.find());
        assertTrue("the drawer shows the installed apps, not an empty list", Integer.parseInt(m.group(1)) > 0);
    }

    @Test
    public void drawerHidesTheHomeScreenAndIsSolid() {
        HomeActivity a = start();
        a.openDrawer(false);
        Shot.advance(120);
        // In the middle of the animation: the sheet is on its way up and already solid.
        float ty = a.sheet.getTranslationY();
        assertTrue("sheet is sliding, translationY=" + ty, ty > 0 && ty < a.root.getHeight());
        Bitmap midWall = Shot.render(a, wall), midWhite = Shot.renderOver(a, Color.WHITE);
        Shot.save(midWall, "drawer_opening");
        int top = Math.round(a.sheet.getTop() + ty) + 40;
        assertEquals("sheet lets the background through while sliding", 0.0,
                Shot.changed(midWall, midWhite, 40, top, a.root.getWidth() - 40, a.root.getHeight()), 0.001);

        Shot.advance(600);
        Shot.settle();
        assertEquals(0f, a.sheet.getTranslationY(), 0.01f);
        assertEquals("home screen is not drawn under the open drawer", View.INVISIBLE, a.home.getVisibility());
        Bitmap open = Shot.render(a, wall), openWhite = Shot.renderOver(a, Color.WHITE);
        Shot.save(open, "drawer_open");
        assertEquals("open sheet lets the background through", 0.0,
                Shot.changed(open, openWhite, 0, a.sheet.getTop() + 60, a.root.getWidth(), a.root.getHeight()), 0.001);

        // Rim: a hairline, not a white frame. Count bright rows at the top edge of the sheet.
        int x = a.root.getWidth() / 4, y0 = a.sheet.getTop(); // a quarter in: clear of the grab handle
        double body = Shot.luma(open.getPixel(x, y0 + 60));
        int bright = 0;
        for (int y = y0; y < y0 + 40; y++) if (Shot.luma(open.getPixel(x, y)) > body + 25) bright++;
        assertTrue("rim is " + bright + " px thick", bright >= 1 && bright <= 5);
        // and down the left side it has faded to almost nothing
        int ly = a.root.getHeight() - 300;
        double edge = 0;
        for (int xx = 0; xx < 6; xx++) edge = Math.max(edge, Shot.luma(open.getPixel(xx, ly)));
        assertTrue("left edge far down is still bright: " + edge, edge < Shot.luma(open.getPixel(60, ly)) + 30);

        a.closeDrawer();
        Shot.advance(600);
        Shot.settle();
        assertEquals(View.VISIBLE, a.home.getVisibility());
        assertEquals(1f, a.home.getAlpha(), 0.01f);
        assertEquals(View.INVISIBLE, a.drawer.getVisibility());
    }

    @Test
    public void sheetIsSolidWhenTheWallpaperCannotBeRead() {
        Glass.testWallpaper = null;
        Glass.reload(app);
        assertFalse(Glass.ready());
        HomeActivity a = start();
        a.openDrawer(false);
        Shot.advance(600);
        Shot.settle();
        Bitmap white = Shot.renderOver(a, Color.WHITE), black = Shot.renderOver(a, Color.BLACK);
        Shot.save(white, "drawer_no_wallpaper");
        assertEquals("sheet is see-through without a wallpaper", 0.0,
                Shot.changed(white, black, 0, a.sheet.getTop() + 60, a.root.getWidth(), a.root.getHeight()), 0.001);
        assertTrue("sheet is dark", Shot.mean(white, 100, a.sheet.getTop() + 900, 900, a.sheet.getTop() + 1500) < 60);
    }

    @Test
    public void pagesAreNotCutOffWhileSwiping() {
        prefs("pages", "[[\"" + CALC + "\",\"" + NOTES + "\"]]");
        HomeActivity a = start();
        assertEquals(2, a.pager.getChildCount());
        a.pager.scrollTo(a.pager.getWidth() / 2, 0);
        Shot.settle();
        Bitmap b = Shot.render(a, wall);
        Shot.save(b, "pager_swiping");
        // In the old layout nothing was drawn in the outer 24 units; now page 0 runs off the edge.
        Bitmap bare = Bitmap.createBitmap(b.getWidth(), b.getHeight(), Bitmap.Config.ARGB_8888);
        new android.graphics.Canvas(bare).drawBitmap(Shot.renderOverWallpaperOnly(wall, b.getWidth(), b.getHeight()), 0, 0, null);
        int[] c = onScreen(a.card);
        double side = Shot.changed(b, bare, 0, c[1], 60, c[1] + a.card.getHeight() + 700);
        assertTrue("left 60 px show page content while swiping: " + side, side > 0.02);
        a.pager.goTo(1, false);
        Shot.settle();
        Shot.save(Shot.render(a, wall), "home_page2");
        assertEquals(a.pager.getWidth(), a.pager.getScrollX());
    }

    @Test
    public void iconDroppedOnAnEmptyCellStandsThereAndLeavesItsOwnEmpty() {
        HomeActivity a = start();
        View phone = cell(a, "Phone");
        int camX = onScreen(cell(a, "Camera"))[0];
        int[] p0 = onScreen(phone);
        int[] row2 = onScreen(cell(a, "Clock")); // second row
        int pitch = row2[1] - p0[1];
        // two rows below Phone, same column: nothing is there
        float x = p0[0] + phone.getWidth() / 2f, y = p0[1] + phone.getHeight() / 2f + 2 * pitch;
        assertTrue(a.dropAt(0, 0, x, y));
        a.rebuildPages();
        Shot.settle();
        assertTrue("Phone's old cell is empty", a.layout.first.get(0).isSpace());
        assertEquals("slot:phone", a.layout.first.get(8).key);
        assertEquals("Camera did not move", "slot:camera", a.layout.first.get(2).key);
        int[] p1 = onScreen(cell(a, "Phone"));
        assertEquals(p0[0], p1[0], 2f);
        assertEquals(p0[1] + 2 * pitch, p1[1], 2f);
        assertEquals(camX, onScreen(cell(a, "Camera"))[0], 2f);
        Shot.save(Shot.render(a, wall), "icon_free_cell");
    }

    @Test
    public void threeIconLooks() {
        for (String look : new String[] {"gold", "color", "glass"}) {
            prefs("icons", look);
            HomeActivity a = start();
            assertEquals(look, DropIcon.styleName());
            Shot.save(Shot.render(a, wall), "icons_" + look);
            a.openDrawer(false);
            Shot.advance(600);
            Shot.settle();
            Shot.save(Shot.render(a, wall), "drawer_" + look);
            a.finish();
        }
    }

    private static final class Reply {
        RectF rect;
        boolean got;
    }

    private Intent contract(String component, final Reply reply) {
        Message cb = Message.obtain();
        cb.replyTo = new Messenger(new Handler(Looper.getMainLooper()) {
            @Override public void handleMessage(Message m) {
                reply.got = true;
                reply.rect = m.getData().getParcelable("gesture_nav_contract_icon_position");
            }
        });
        Bundle b = new Bundle();
        b.putParcelable(Intent.EXTRA_COMPONENT_NAME, ComponentName.unflattenFromString(component));
        b.putParcelable(Intent.EXTRA_USER, Process.myUserHandle());
        b.putParcelable("android.intent.extra.REMOTE_CALLBACK", cb);
        return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT)
                .putExtra("gesture_nav_contract_v1", b);
    }

    private static View cell(HomeActivity a, String name) {
        ArrayList<View> out = new ArrayList<>();
        a.pager.findViewsWithText(out, name, View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        assertFalse("no cell called " + name, out.isEmpty());
        return ((ViewGroup) out.get(0)).getChildAt(0);
    }

    @Test
    public void closingAnAppLandsOnItsIcon() {
        prefs("pages", "[[\"" + CALC + "\",\"" + NOTES + "\"]]");
        HomeActivity a = start();

        // A first-page slot: the clock.
        Reply r = new Reply();
        a.onNewIntent(contract("com.android.deskclock/com.android.deskclock.DeskClock", r));
        Shot.settle();
        assertTrue("no answer to Quickstep", r.got);
        View icon = cell(a, "Clock");
        int[] l = onScreen(icon);
        assertEquals(l[0], r.rect.left, 1f);
        assertEquals(l[1], r.rect.top, 1f);
        assertEquals(icon.getWidth(), r.rect.width(), 1f);
        assertEquals(0, a.pager.page());

        // An app pinned on the second page: the home screen jumps there, no animation.
        // The icons were just rebuilt and not laid out yet, as after an app update that
        // arrived while the home screen was in the background.
        a.rebuildPages();
        r = new Reply();
        a.onNewIntent(contract(CALC, r));
        Shot.settle();
        assertTrue(r.got);
        assertEquals(1, a.pager.page());
        assertEquals(a.pager.getWidth(), a.pager.getScrollX());
        icon = cell(a, "Calculator");
        l = onScreen(icon);
        assertEquals(l[0], r.rect.left, 1f);
        assertEquals(l[1], r.rect.top, 1f);
        assertTrue("icon is on screen", r.rect.left >= 0 && r.rect.right <= a.root.getWidth());

        // An app with no icon: the search pill.
        r = new Reply();
        a.onNewIntent(contract("com.nobody.here/com.nobody.here.Main", r));
        Shot.settle();
        assertTrue(r.got);
        int[] p = onScreen(a.homePill);
        assertEquals(p[0] + a.homePill.getWidth() / 2f, r.rect.centerX(), 2f);
        assertEquals(p[1] + a.homePill.getHeight() / 2f, r.rect.centerY(), 2f);

        // With the drawer open the answer still describes the resting home screen.
        a.pager.goTo(0, false);
        a.openDrawer(false);
        Shot.advance(600);
        r = new Reply();
        a.onNewIntent(contract("com.android.deskclock/com.android.deskclock.DeskClock", r));
        Shot.settle();
        assertTrue(r.got);
        assertEquals(View.VISIBLE, a.home.getVisibility());
        assertEquals(1f, a.home.getAlpha(), 0.001f);
        assertEquals(View.INVISIBLE, a.drawer.getVisibility());
    }

    @Test
    public void brokenContractsAreIgnored() {
        HomeActivity a = start();
        Bundle junk = new Bundle();
        junk.putString(Intent.EXTRA_COMPONENT_NAME, "not a component");
        junk.putInt("android.intent.extra.REMOTE_CALLBACK", 7);
        a.onNewIntent(new Intent(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT)
                .putExtra("gesture_nav_contract_v1", junk));
        // a callback nobody listens on
        Bundle half = new Bundle();
        half.putParcelable(Intent.EXTRA_COMPONENT_NAME, new ComponentName("a.b", "a.b.C"));
        half.putParcelable(Intent.EXTRA_USER, Process.myUserHandle());
        half.putParcelable("android.intent.extra.REMOTE_CALLBACK", Message.obtain());
        Intent i = new Intent(Intent.ACTION_MAIN).addFlags(Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT)
                .putExtra("gesture_nav_contract_v1", half);
        a.onNewIntent(i);
        assertNull("contract is removed from the intent", i.getBundleExtra("gesture_nav_contract_v1"));
        // our own package never lands on itself
        assertNull(GestureContract.take(contract("com.zetaos.home/com.zetaos.home.HomeActivity", new Reply()),
                "com.zetaos.home"));
        assertNotNull(GestureContract.take(contract(CALC, new Reply()), "com.zetaos.home"));
        Shot.settle();
    }

    @Test
    public void longPressOpensAGlassMenu() {
        HomeActivity a = start();
        // on an icon: what can be done with that app
        View clock = (View) cell(a, "Clock").getParent();
        assertTrue(clock.performLongClick());
        Shot.advance(400);
        assertNotNull(a.menu);
        assertTrue(a.menu.showing());
        Bitmap icon = Shot.render(a, wall);
        Shot.save(icon, "menu_icon");
        a.onBackPressed();
        Shot.advance(400);
        assertNull("Back closes the menu", a.menu);
        assertFalse("and does not open or close anything else", a.drawer.getVisibility() == View.VISIBLE);

        // on an empty spot: the four icon looks, with a tick on the current one
        assertTrue(a.pager.getChildAt(0).performLongClick());
        Shot.advance(400);
        assertNotNull(a.menu);
        Bitmap home = Shot.render(a, wall);
        Shot.save(home, "menu_home");
        assertTrue("menu drew nothing", Shot.changed(home, icon, 0, 0, home.getWidth(), home.getHeight()) > 0.01);
        // Home pressed while the menu is open closes just the menu
        a.onNewIntent(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
        Shot.advance(400);
        assertNull(a.menu);
    }

    private static void touch(HomeActivity a, long down, int action, float x, float y) {
        MotionEvent e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, y, 0);
        e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        a.dispatchTouchEvent(e);
        e.recycle();
    }

    /**
     * The whole way a finger goes: hold an icon until its menu opens, then move sideways.
     * With a second page the pager used to take that move for a page swipe, so the icon
     * never came along and the page slid away under the menu.
     */
    @Test
    public void holdingAnIconAndMovingSidewaysPicksItUp() {
        prefs("pages", "[[\"" + CALC + "\"]]"); // a second page, so the pager can scroll
        HomeActivity a = start();
        assertEquals(2, a.pager.getChildCount());
        View icon = cell(a, "Clock");
        int[] l = onScreen(icon);
        float x = l[0] + icon.getWidth() / 2f, y = l[1] + icon.getHeight() / 2f;
        long down = SystemClock.uptimeMillis();
        touch(a, down, MotionEvent.ACTION_DOWN, x, y);
        Shot.advance(800);
        assertNotNull("holding an icon opens its menu", a.menu);
        int slop = ViewConfiguration.get(a).getScaledTouchSlop();
        for (int i = 1; i <= 6; i++) {
            Shot.advance(16);
            touch(a, down, MotionEvent.ACTION_MOVE, x - i * slop, y);
        }
        assertEquals("the icon asks the system to drag it", 1, a.dragStarts);
        assertEquals("the page stays where it is", 0, a.pager.getScrollX());
        assertNull("the menu makes way for the drag", a.menu);
        touch(a, down, MotionEvent.ACTION_UP, x - 6 * slop, y);
        Shot.settle();
    }

    /**
     * Held still for the long press and moved right away, a moment before the menu had a
     * chance to open (this is how adb's draganddrop and a quick finger do it): a pick-up.
     * The phone test caught this race: one run picked the icon up, the next did not.
     */
    @Test
    public void movingRightAtTheLongPressPicksTheIconUp() {
        HomeActivity a = start();
        View icon = cell(a, "Clock");
        int[] l = onScreen(icon);
        float x = l[0] + icon.getWidth() / 2f, y = l[1] + icon.getHeight() / 2f;
        long down = SystemClock.uptimeMillis();
        touch(a, down, MotionEvent.ACTION_DOWN, x, y);
        Shot.advance(ViewConfiguration.getLongPressTimeout() - 40);
        assertNull("no menu yet", a.menu);
        int slop = ViewConfiguration.get(a).getScaledTouchSlop();
        touch(a, down, MotionEvent.ACTION_MOVE, x + 3 * slop, y);
        assertEquals("the icon comes along", 1, a.dragStarts);
        touch(a, down, MotionEvent.ACTION_UP, x + 3 * slop, y);
        Shot.settle();
        assertNull("and no menu pops up afterwards", a.menu);
    }

    /** A quick swipe that starts on an icon is still a page swipe, not a pick-up. */
    @Test
    public void aQuickSwipeFromAnIconIsNotAPickUp() {
        prefs("pages", "[[\"" + CALC + "\"]]");
        HomeActivity a = start();
        View icon = cell(a, "Clock");
        int[] l = onScreen(icon);
        float x = l[0] + icon.getWidth() / 2f, y = l[1] + icon.getHeight() / 2f;
        long down = SystemClock.uptimeMillis();
        touch(a, down, MotionEvent.ACTION_DOWN, x, y);
        int step = a.root.getWidth() / 12;
        for (int i = 1; i <= 8; i++) {
            Shot.advance(60); // slow enough to pass the long press time while moving
            touch(a, down, MotionEvent.ACTION_MOVE, x - i * step, y);
        }
        assertEquals(0, a.dragStarts);
        touch(a, down, MotionEvent.ACTION_UP, x - 8 * step, y);
        Shot.settle();
    }

    /** Holding the finger still a moment after the menu opened picks the icon up too. */
    @Test
    public void holdingStillAfterTheMenuPicksTheIconUp() {
        HomeActivity a = start();
        View icon = cell(a, "Clock");
        int[] l = onScreen(icon);
        float x = l[0] + icon.getWidth() / 2f, y = l[1] + icon.getHeight() / 2f;
        long down = SystemClock.uptimeMillis();
        touch(a, down, MotionEvent.ACTION_DOWN, x, y);
        Shot.advance(700);
        assertNotNull("the menu is open first", a.menu);
        assertEquals("not yet picked up", 0, a.dragStarts);
        Shot.advance(500);
        assertEquals("resting the finger picks the icon up", 1, a.dragStarts);
        assertNull(a.menu);
        touch(a, down, MotionEvent.ACTION_UP, x, y);
        Shot.settle();
    }

    /** Edit mode, as on iPhone: icons wiggle, touch and move drags at once, a tap opens nothing. */
    @Test
    public void editModeDragsAtOnceAndTapsOpenNothing() {
        prefs("pages", "[[\"" + CALC + "\"]]");
        HomeActivity a = start();
        a.startEditing();
        Shot.settle();
        assertTrue(a.editing);
        View icon = cell(a, "Clock");
        View cellView = (View) icon.getParent();
        Shot.advance(200);
        assertTrue("icons wiggle", cellView.getRotation() != 0f);
        Shot.save(Shot.render(a, wall), "home_editing");
        int[] l = onScreen(icon);
        float x = l[0] + icon.getWidth() / 2f, y = l[1] + icon.getHeight() / 2f;

        // a tap launches nothing
        long down = SystemClock.uptimeMillis();
        touch(a, down, MotionEvent.ACTION_DOWN, x, y);
        Shot.advance(50);
        touch(a, down, MotionEvent.ACTION_UP, x, y);
        Shot.settle();
        assertNull("no app started from edit mode",
                org.robolectric.Shadows.shadowOf(a).getNextStartedActivity());

        // touch and move: the icon comes along, no long press needed, the page does not swipe
        down = SystemClock.uptimeMillis();
        touch(a, down, MotionEvent.ACTION_DOWN, x, y);
        int slop = ViewConfiguration.get(a).getScaledTouchSlop();
        for (int i = 1; i <= 4; i++) {
            Shot.advance(16);
            touch(a, down, MotionEvent.ACTION_MOVE, x - i * slop, y);
        }
        assertEquals(1, a.dragStarts);
        assertEquals(0, a.pager.getScrollX());
        touch(a, down, MotionEvent.ACTION_UP, x - 4 * slop, y);
        Shot.settle();

        // Back ends edit mode and the wiggle stops
        a.onBackPressed();
        Shot.settle();
        assertFalse(a.editing);
        assertEquals(0f, ((View) cell(a, "Clock").getParent()).getRotation(), 0f);
        StringWriter sw = new StringWriter();
        a.dump("", null, new PrintWriter(sw, true), new String[] {"--zeta"});
        assertTrue(sw.toString(), sw.toString().contains("zeta.edit=false"));
        assertTrue(sw.toString(), sw.toString().contains("zeta.drag.starts=1"));
    }

    /** Without a menu open the same move is still a page swipe. */
    @Test
    public void aPlainSidewaysMoveStillTurnsThePage() {
        prefs("pages", "[[\"" + CALC + "\"]]");
        HomeActivity a = start();
        View icon = cell(a, "Clock");
        int[] l = onScreen(icon);
        float x = l[0] + icon.getWidth() / 2f, y = l[1] + icon.getHeight() / 2f;
        long down = SystemClock.uptimeMillis();
        touch(a, down, MotionEvent.ACTION_DOWN, x, y);
        int step = a.root.getWidth() / 12;
        for (int i = 1; i <= 8; i++) {
            Shot.advance(16);
            touch(a, down, MotionEvent.ACTION_MOVE, x - i * step, y);
        }
        assertTrue("the page follows the finger, scrollX=" + a.pager.getScrollX(), a.pager.getScrollX() > step);
        assertEquals(0, a.dragStarts);
        touch(a, down, MotionEvent.ACTION_UP, x - 8 * step, y);
        Shot.advance(600);
        assertEquals("letting go past the middle lands on the second page", 1, a.pager.page());
        assertNull("a swipe opens no menu", a.menu);
    }

    @Test
    public void dockFoldersAndDragging() {
        String contacts = "com.android.contacts/com.android.contacts.Main";
        prefs("pages", "[[\"" + CALC + "\",\"" + NOTES + "\",\"" + contacts + "\"]]");
        HomeActivity a = start();

        // The dock takes the first row of the first page; nothing is lost.
        a.setDock(true);
        Shot.settle();
        Shot.settle();
        assertEquals(View.VISIBLE, a.dockBar.getVisibility());
        assertEquals(4, a.dockBar.getChildCount());
        assertEquals(4, a.layout.first.size());
        Bitmap dock = Shot.render(a, wall);
        Shot.save(dock, "dock");
        int[] d = onScreen(a.dockBar);
        assertTrue("dock is above the search pill", d[1] + a.dockBar.getHeight() <= onScreen(a.homePill)[1]);
        assertTrue("dock is below the pages", d[1] >= onScreen(a.pager)[1] + a.pager.getHeight());

        // Calculator dropped onto Notes: a folder where Notes was.
        a.pager.goTo(1, false);
        Shot.settle();
        View notes = cell(a, "Notatki");
        int[] l = onScreen(notes);
        assertTrue(a.dropAt(1, 0, l[0] + notes.getWidth() / 2f, l[1] + notes.getHeight() / 2f));
        a.rebuildPages();
        Shot.settle();
        assertTrue(a.layout.pages.get(0).get(0).isFolder());
        assertEquals(2, a.layout.pages.get(0).get(0).items.size());
        Shot.save(Shot.render(a, wall), "folder_tile");

        // The folder opens as a card and Back closes it.
        a.openFolder(1, 0);
        Shot.advance(400);
        assertTrue(a.folderOpen());
        Shot.save(Shot.render(a, wall), "folder_open");
        a.onBackPressed();
        Shot.advance(400);
        Shot.settle();
        assertFalse(a.folderOpen());

        // Contacts dragged to the left of the folder: it becomes the first icon.
        View folder = cell(a, "Folder");
        int[] f = onScreen(folder);
        assertTrue(a.dropAt(1, 1, f[0] - 20, f[1] + folder.getHeight() / 2f));
        a.rebuildPages();
        Shot.settle();
        assertEquals(contacts, a.layout.pages.get(0).get(0).key);
        assertTrue(a.layout.pages.get(0).get(1).isFolder());

        // An app inside a folder lands on the folder's tile when it is closed with the gesture.
        Reply r = new Reply();
        a.onNewIntent(contract(CALC, r));
        Shot.settle();
        assertTrue(r.got);
        View tile = cell(a, "Folder");
        int[] t = onScreen(tile);
        assertEquals(t[0], r.rect.left, 1f);
        assertEquals(t[1], r.rect.top, 1f);

        // An icon dropped on the dock when it is full stays where it was.
        int[] dk = onScreen(a.dockBar);
        assertFalse(a.dropAt(1, 0, dk[0] + 40, dk[1] + a.dockBar.getHeight() / 2f));

        // What was saved is what is on screen.
        android.content.SharedPreferences p = app.getSharedPreferences("home", Context.MODE_PRIVATE);
        HomeLayout saved = HomeLayout.load(p.getString("first", null), p.getString("pages", "[]"),
                p.getString("dock", null), p.getBoolean("dock_on", false), new String[0]);
        assertEquals(a.layout.pagesJson(), saved.pagesJson());
        assertEquals(a.layout.dockJson(), saved.dockJson());

        // Dock off: its icons are back at the front of the first page.
        a.setDock(false);
        Shot.settle();
        Shot.settle();
        assertEquals(View.GONE, a.dockBar.getVisibility());
        assertEquals(8, a.layout.first.size());
        assertEquals("slot:phone", a.layout.first.get(0).key);
    }

    @Test
    public void aBigFolderScrollsInsideItsCard() {
        // 32 apps: eleven rows of three, more than the screen is tall.
        String[][] more = new String[14][];
        for (int i = 0; i < more.length; i++) more[i] = new String[] {"com.example.app" + i, "App " + i};
        FakeApps.install(more);
        StringBuilder items = new StringBuilder();
        int count = 0;
        for (String[][] set : new String[][][] {FakeApps.LINEAGE, more}) {
            for (String[] one : set) {
                if (count++ > 0) items.append(',');
                items.append('"').append(one[0]).append('/').append(one[0]).append(".Main\"");
            }
        }
        prefs("pages", "[[{\"folder\":\"Wszystko\",\"items\":[" + items + "]}]]");
        HomeActivity a = start();
        assertEquals(count, a.layout.pages.get(0).get(0).items.size());
        a.pager.goTo(1, false);
        a.openFolder(1, 0);
        Shot.advance(400);
        Shot.settle();
        Shot.save(Shot.render(a, wall), "folder_big");
        ViewGroup box = (ViewGroup) a.folderScrim.getChildAt(0);
        int[] at = onScreen(box);
        assertTrue("the card starts on the screen, top=" + at[1], at[1] > 0);
        assertTrue("the card ends on the screen, bottom=" + (at[1] + box.getHeight()),
                at[1] + box.getHeight() < a.root.getHeight());
        android.widget.ScrollView scroll = (android.widget.ScrollView) box.getChildAt(1);
        View grid = scroll.getChildAt(0);
        assertEquals("every app has its cell", count, ((ViewGroup) grid).getChildCount());
        assertTrue("the rows that do not fit are reached by scrolling: grid " + grid.getHeight()
                + ", window " + scroll.getHeight(), grid.getHeight() > scroll.getHeight());
        a.onBackPressed();
        Shot.advance(400);
        Shot.settle();

        // A small folder is not stretched: its card is only as tall as its one row.
        prefs("pages", "[[{\"folder\":\"Dwie\",\"items\":[\"" + CALC + "\",\"" + NOTES + "\"]}]]");
        HomeActivity b = start();
        b.pager.goTo(1, false);
        b.openFolder(1, 0);
        Shot.advance(400);
        Shot.settle();
        ViewGroup small = (ViewGroup) b.folderScrim.getChildAt(0);
        assertTrue("small card height " + small.getHeight(), small.getHeight() < b.root.getHeight() / 3);
        android.widget.ScrollView s2 = (android.widget.ScrollView) small.getChildAt(1);
        assertEquals("nothing to scroll", s2.getChildAt(0).getHeight(), s2.getHeight());
    }

    @Test
    public void uninstallingAnAppClosesTheFolderItWasIn() {
        prefs("pages", "[[{\"folder\":\"Dwie\",\"items\":[\"" + CALC + "\",\"" + NOTES + "\"]}]]");
        HomeActivity a = start();
        a.pager.goTo(1, false);
        a.openFolder(1, 0);
        Shot.advance(400);
        assertTrue(a.folderOpen());
        // No settle here: the icons must be right before the app list has been read again.
        app.sendBroadcast(new Intent(Intent.ACTION_PACKAGE_REMOVED,
                android.net.Uri.fromParts("package", "com.android.calculator2", null)));
        org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertFalse("the card that showed the app is gone", a.folderOpen());
        assertFalse(a.layout.contains(CALC));
        assertEquals("a folder of one is that app again", NOTES, a.layout.pages.get(0).get(0).key);
        assertNotNull("and its icon is on the page", cell(a, "Notatki"));
        Shot.settle();
    }

    @Test
    public void dumpTellsTheTestsWhatIsOnScreen() throws Exception {
        HomeActivity a = start();
        StringWriter sw = new StringWriter();
        a.dump("", null, new PrintWriter(sw, true), new String[] {"--zeta"});
        String d = sw.toString();
        assertTrue(d, d.contains("zeta.drawer.open=false"));
        assertTrue(d, d.contains("zeta.glass.ready=true"));
        assertTrue(d, d.contains("zeta.home.visible=true"));
        assertTrue(d, d.contains("zeta.icons=gold"));
        assertTrue(d, d.contains("zeta.cell.4=Clock|"));
        // The fingerprint the phone tests compare with the repository: the app must report
        // the one tools/build_apk.sh wrote for these sources.
        String src = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(
                System.getProperty("zt.root"), "packages/ZetaHome/assets/zeta_src.txt"))).trim();
        assertEquals(16, src.length());
        assertTrue(d, d.contains("zeta.src=" + src + "\n"));
        a.openDrawer(false);
        Shot.advance(600);
        sw = new StringWriter();
        a.dump("", null, new PrintWriter(sw, true), new String[] {"--zeta"});
        assertTrue(sw.toString(), sw.toString().contains("zeta.drawer.open=true"));
        assertTrue(sw.toString(), sw.toString().contains("zeta.home.visible=false"));
    }
}
