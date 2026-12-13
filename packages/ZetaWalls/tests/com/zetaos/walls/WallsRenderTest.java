package com.zetaos.walls;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;
import java.io.PrintWriter;
import java.io.StringWriter;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import zt.Shot;

/** The real screens drawn to PNG (tests/out/render/ZetaWalls), and the buttons that set a wallpaper. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w411dp-h845dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WallsRenderTest {
    private static WallsActivity open(Intent i) {
        WallsActivity a = Robolectric.buildActivity(WallsActivity.class, i).setup().get();
        Shot.settle();
        return a;
    }

    private static String dump(Activity a) {
        StringWriter sw = new StringWriter();
        a.dump("", null, new PrintWriter(sw, true), new String[] {"--zeta"});
        return sw.toString();
    }

    @Test
    public void sheetWithEveryWallpaper() {
        int w = 360, h = 780, gap = 24;
        Bitmap out = Bitmap.createBitmap(gap + 6 * (w + gap), h + 2 * gap, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(0xFF050506);
        for (int i = 1; i < Walls.COUNT; i++) c.drawBitmap(Walls.render(i, w, h), gap + (i - 1) * (w + gap), gap, new Paint());
        Shot.save(out, "walls_sheet");
    }

    @Test
    public void gridShowsEveryWallpaper() {
        Activity a = open(new Intent());
        Shot.save(Shot.renderOver(a, Color.BLACK), "walls_grid");
        View decor = a.getWindow().getDecorView();
        for (int i = 0; i < Walls.COUNT; i++) {
            assertNotNull("tile " + i, decor.findViewWithTag("wall." + i));
        }
        assertTrue(dump(a), dump(a).contains("zeta.walls.count=7"));
        assertTrue(dump(a), dump(a).contains("zeta.walls.preview=-1"));
    }

    @Test
    public void tapOpensPreviewAndBackClosesIt() {
        Activity a = open(new Intent());
        a.getWindow().getDecorView().findViewWithTag("wall.3").performClick();
        Shot.settle();
        assertTrue(dump(a), dump(a).contains("zeta.walls.preview=3"));
        Shot.save(Shot.renderOver(a, Color.BLACK), "walls_preview");
        a.onBackPressed();
        assertTrue(dump(a), dump(a).contains("zeta.walls.preview=-1"));
    }

    @Test
    public void previewByIntentAndSetOnEachScreen() {
        Activity a = open(new Intent().putExtra("preview", 2));
        assertTrue(dump(a), dump(a).contains("zeta.walls.preview=2"));
        String[][] ways = {{"set.home", "home"}, {"set.lock", "lock"}, {"set.both", "both"}};
        for (String[] way : ways) {
            a.getWindow().getDecorView().findViewWithTag(way[0]).performClick();
            Shot.settle();
            assertTrue(way[1] + ": " + dump(a), dump(a).contains("zeta.walls.last=2:" + way[1]));
        }
        Shot.save(Shot.renderOver(a, Color.BLACK), "walls_set");
    }

    @Test
    public void defaultWallpaperIsRestoredNotRedrawn() {
        Activity a = open(new Intent().putExtra("preview", 0));
        a.getWindow().getDecorView().findViewWithTag("set.both").performClick();
        Shot.settle();
        assertTrue(dump(a), dump(a).contains("zeta.walls.last=0:both"));
    }
}
