package com.zetaos.drop;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import java.io.File;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import zt.Shot;

/**
 * Every zetaOS settings page, the drop and the quick settings panel, drawn on a PC.
 * PNGs go to tests/out/render/ZetaDrop. A page that throws while opening fails the test.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w411dp-h845dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PagesRenderTest {
    private static final Class<?>[] PAGES = {
        SystemSettingsActivity.class, SettingsActivity.class, SoundActivity.class, DisplayActivity.class,
        BatteryActivity.class, SecurityActivity.class, NotificationsActivity.class, AppsActivity.class,
        AboutActivity.class, WifiActivity.class, BluetoothActivity.class, SettingsSearchActivity.class,
        LanguageActivity.class,
    };

    private Context app;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        Glass.testWallpaper = Shot.wallpaper();
        Glass.reload(app);
        Shot.realAnimations();
    }

    @After
    public void tearDown() {
        Glass.testWallpaper = null;
    }

    @SuppressWarnings("unchecked")
    private static Activity open(Class<?> c) {
        Activity a = Robolectric.buildActivity((Class<Activity>) c).setup().get();
        Shot.settle();
        return a;
    }

    private static String dump(Activity a, String... args) {
        StringWriter sw = new StringWriter();
        a.dump("", null, new PrintWriter(sw, true), args);
        return sw.toString();
    }

    @Test
    public void everyPageOpensAndDraws() throws Exception {
        StringBuilder links = new StringBuilder();
        for (Class<?> c : PAGES) {
            Activity a = open(c);
            Bitmap b = Shot.renderOver(a, Color.BLACK);
            Shot.save(b, "page_" + c.getSimpleName());
            assertTrue(c.getSimpleName() + " drew nothing", Shot.detail(b, 0, 0, b.getWidth(), b.getHeight()) > 3);
            if (a instanceof ZetaPage) {
                String d = dump(a, "--zeta", "links");
                assertTrue(d, d.contains("zeta.page=" + c.getSimpleName()));
                assertTrue(d, d.contains("zeta.backdrop=true"));
                for (String line : d.split("\n")) {
                    if (!line.startsWith("zeta.link.")) continue;
                    links.append(c.getSimpleName()).append(' ').append(line).append('\n');
                    // Our own pages must exist; Android's pages can only be checked on the phone.
                    if (line.contains("target=com.zetaos.drop/")) {
                        assertTrue("broken link: " + line, line.contains("=OK "));
                    }
                    assertFalse("a link row that opens nothing: " + line, line.contains("=NONE "));
                }
            }
            a.finish();
        }
        Files.write(new File(Shot.outDir(), "links.txt").toPath(), links.toString().getBytes(StandardCharsets.UTF_8));
    }

    @Test
    public void routerOpensPagesByName() {
        String[][] routes = {{"display", "DisplayActivity"}, {"wifi", "WifiActivity"}, {"language", "LanguageActivity"},
                {"drop", "SettingsActivity"}, {"about", "AboutActivity"}};
        for (String[] r : routes) {
            Intent i = new Intent(app, SystemSettingsActivity.class).putExtra("page", r[0]);
            Activity a = Robolectric.buildActivity(SystemSettingsActivity.class, i).setup().get();
            Intent next = Shadows.shadowOf(a).getNextStartedActivity();
            assertTrue("no page for " + r[0], next != null && next.getComponent() != null);
            assertEquals("com.zetaos.drop." + r[1], next.getComponent().getClassName());
            a.finish();
        }
        // An unknown name opens nothing and is recorded, and no extra can start another app.
        Intent bad = new Intent(app, SystemSettingsActivity.class).putExtra("page", "com.android.settings/.Settings");
        Activity a = Robolectric.buildActivity(SystemSettingsActivity.class, bad).setup().get();
        assertEquals(null, Shadows.shadowOf(a).getNextStartedActivity());
        assertTrue(dump(a, "--zeta").contains("zeta.err."));
    }

    @Test
    public void rimOnSettingsCardsIsAHairline() {
        Activity a = open(AppsActivity.class); // the tallest card: used to get the thickest frame
        Bitmap b = Shot.renderOver(a, Color.BLACK);
        // Walk down the left edge of the page; no run of bright pixels wider than a hairline.
        int widest = 0;
        for (int y = 400; y < b.getHeight() - 200; y += 37) {
            int run = 0, best = 0;
            double base = Shot.luma(b.getPixel(140, y));
            for (int x = 30; x < 80; x++) {
                if (Shot.luma(b.getPixel(x, y)) > base + 40) { run++; best = Math.max(best, run); } else run = 0;
            }
            widest = Math.max(widest, best);
        }
        assertTrue("card rim is " + widest + " px wide", widest <= 5);
    }

    @Test
    public void dropLooks() {
        Activity host = Robolectric.buildActivity(Activity.class).setup().get();
        DropView v = new DropView(host);
        host.setContentView(v, new ViewGroup.LayoutParams(1080, 473));
        Shot.settle();
        for (DropView.Kind k : DropView.Kind.values()) {
            DropView.State s = new DropView.State();
            s.kind = k;
            s.title = k == DropView.Kind.CHARGE || k == DropView.Kind.LOW ? "68%" : "Ola";
            s.subtitle = "zetaOS test";
            s.time = "4:12";
            s.level = 0.68f;
            s.progress = 0.6f;
            s.initials = "OL";
            s.palette = DropView.Palette.GOLD;
            v.show(s);
            Shot.advance(900);
            Bitmap b = Shot.render(v, 0xFF3A3A3C);
            Shot.save(b, "drop_" + k);
            assertEquals(k, v.kind());
        }
    }

    @Test
    public void panelHasEveryTileAndTheNotificationLine() {
        QsPanel qs = new QsPanel(app);
        qs.show();
        Shot.advance(900);
        java.io.StringWriter sw = new java.io.StringWriter();
        qs.dump(new java.io.PrintWriter(sw, true));
        String d = sw.toString();
        String[] names = {"wifi", "bluetooth", "torch", "dnd", "airplane", "location", "dark", "rotate", "saver",
                "hotspot", "data", "nfc", "record", "ringer"};
        for (int i = 0; i < names.length; i++) assertTrue(d, d.contains("zeta.qs.tile." + i + "=" + names[i] + ","));
        assertTrue(d, d.contains("zeta.qs.notes=0,music=false"));
        qs.destroy();
    }

    /**
     * The panel as the phone shows it: opened, closed, opened again while still closing.
     * One window, kept between openings and hidden (no surface, no touch) while closed.
     */
    @Test
    public void panelKeepsOneWindowHiddenBetweenOpenings() {
        QsPanel qs = new QsPanel(app);
        qs.show();
        Shot.advance(900);
        View first = qs.root;
        assertNotNull("the panel is a window", first.getParent());
        assertEquals("the window itself is never faded", 1f, first.getAlpha(), 0f);
        View panel = ((android.view.ViewGroup) ((android.view.ViewGroup) first).getChildAt(0)).getChildAt(0);
        assertEquals("panel fully open", 1f, panel.getScaleY(), 0.001f);
        assertEquals(1f, panel.getAlpha(), 0.001f);
        assertEquals("no layer is kept after the animation", View.LAYER_TYPE_NONE, panel.getLayerType());

        qs.hide();
        Shot.advance(60);
        qs.show(); // the finger was faster than the closing animation
        Shot.advance(900);
        assertTrue(qs.showing());
        assertTrue("the same window is used again", qs.root == first);
        assertEquals(View.VISIBLE, first.getVisibility());

        qs.hide();
        Shot.advance(600);
        assertFalse(qs.showing());
        assertNotNull("kept for the next opening", first.getParent());
        assertEquals("hidden: no surface, nothing drawn", View.GONE, first.getVisibility());
        qs.rebuildNextTime();
        qs.show();
        Shot.advance(900);
        assertTrue("built again when asked", qs.root != first);
        assertNull("and the old window is gone", first.getParent());
        qs.destroy();
        assertNull(qs.root.getParent());
    }

    @Test
    public void quickSettingsPanel() {
        QsPanel qs = new QsPanel(app);
        qs.build();
        qs.refresh();
        View root = qs.root;
        root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2220, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, 1080, 2220);
        Bitmap b = Shot.render(root, 0xFF202020);
        Shot.save(b, "quick_settings");
        assertTrue("panel drew nothing", Shot.detail(b, 0, 0, 1080, 900) > 3);
    }

    @Test
    public void paletteFollowsTheChosenStyle() {
        android.content.SharedPreferences p = Prefs.get(app);
        assertEquals("gold", Prefs.mode(p));
        assertTrue(Prefs.palette(p) == DropView.Palette.GOLD);
        p.edit().putString(Prefs.MODE, "black").commit();
        assertTrue(Prefs.palette(p) == DropView.Palette.BLACK);
        p.edit().putString(Prefs.MODE, "system").commit(); // the old name of "color"
        assertTrue(Prefs.palette(p) == DropView.Palette.COLOR);
        p.edit().putString(Prefs.MODE, "custom").putInt(Prefs.ACCENT, 0xFF30D158).commit();
        DropView.Palette c = Prefs.palette(p);
        assertNotEquals(DropView.Palette.GOLD.bars, c.bars);
    }
}
