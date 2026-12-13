package com.zetaos.home;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

/** An icon drawn from its bitmap cache looks the same as one drawn path by path. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w411dp-h845dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class IconCacheTest {
    @After
    public void tearDown() {
        DropIcon.noCache = false;
        DropIcon.setStyle("gold");
    }

    private static Bitmap draw(Drawable d, int size) {
        Bitmap b = Bitmap.createBitmap(size + 20, size + 20, Bitmap.Config.ARGB_8888);
        b.eraseColor(Color.rgb(40, 32, 20));
        Canvas c = new Canvas(b);
        d.setBounds(10, 10, 10 + size, 10 + size);
        d.draw(c);
        d.draw(c); // a second frame comes from the cache
        return b;
    }

    @Test
    public void cachedIconLooksTheSame() {
        Context c = RuntimeEnvironment.getApplication();
        for (String look : new String[] {"gold", "color", "glass"}) {
            DropIcon.setStyle(look);
            int[] glyphs = {R.drawable.ic_phone, R.drawable.ic_camera, R.drawable.ic_settings};
            for (int g : glyphs) {
                DropIcon.noCache = true;
                Bitmap direct = draw(DropIcon.glyph(c, g, DropIcon.TILE_HOME), 176);
                DropIcon.noCache = false;
                Bitmap cached = draw(DropIcon.glyph(c, g, DropIcon.TILE_HOME), 176);
                int worst = 0;
                for (int y = 0; y < direct.getHeight(); y++) {
                    for (int x = 0; x < direct.getWidth(); x++) {
                        int p = direct.getPixel(x, y), q = cached.getPixel(x, y);
                        worst = Math.max(worst, Math.max(Math.abs(Color.red(p) - Color.red(q)),
                                Math.max(Math.abs(Color.green(p) - Color.green(q)), Math.abs(Color.blue(p) - Color.blue(q)))));
                    }
                }
                assertTrue(look + " glyph " + g + " differs by " + worst, worst <= 6);
            }
        }
    }
}
