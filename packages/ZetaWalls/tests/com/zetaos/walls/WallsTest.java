package com.zetaos.walls;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import zt.Shot;

/** The drawn wallpapers: all there, none blank, all different, the same every time. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w411dp-h845dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WallsTest {
    @Test
    public void sixDrawnWallpapersPlusTheDefault() {
        assertEquals(7, Walls.COUNT);
        Set<String> names = new HashSet<>();
        for (int i = 0; i < Walls.COUNT; i++) {
            assertTrue(Walls.name(i).length() > 2);
            names.add(Walls.name(i));
        }
        assertEquals("every wallpaper has its own name", Walls.COUNT, names.size());
    }

    @Test
    public void noneIsBlankAndAllAreDifferent() {
        Bitmap[] b = new Bitmap[Walls.COUNT];
        for (int i = 1; i < Walls.COUNT; i++) {
            b[i] = Walls.render(i, 270, 585);
            assertEquals(270, b[i].getWidth());
            assertEquals(585, b[i].getHeight());
            assertTrue("wallpaper " + i + " is nearly flat", Shot.detail(b[i], 0, 0, 270, 585) > 12);
        }
        for (int i = 1; i < Walls.COUNT; i++) {
            for (int j = i + 1; j < Walls.COUNT; j++) {
                assertTrue("wallpapers " + i + " and " + j + " look the same",
                        Shot.changed(b[i], b[j], 0, 0, 270, 585) > 0.3);
            }
        }
    }

    @Test
    public void sameWallpaperTwiceIsPixelIdentical() {
        for (int i = 1; i < Walls.COUNT; i++) {
            Bitmap a = Walls.render(i, 135, 292), c = Walls.render(i, 135, 292);
            assertTrue("wallpaper " + i + " is not deterministic", a.sameAs(c));
        }
    }

    @Test
    public void wallpapersStayDarkEnoughForWhiteText() {
        // The lock screen clock is white: no wallpaper may be bright over the whole top.
        for (int i = 1; i < Walls.COUNT; i++) {
            Bitmap b = Walls.render(i, 270, 585);
            assertNotEquals("wallpaper " + i + " too bright at the top for a white clock", true,
                    Shot.mean(b, 0, 0, 270, 160) > 215);
        }
    }
}
