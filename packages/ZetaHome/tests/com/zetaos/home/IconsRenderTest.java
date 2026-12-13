package com.zetaos.home;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import zt.Shot;

/**
 * One sheet with every glyph in the four icon looks, on the zetaOS wallpaper: the quick
 * look before a build (tests/out/render/ZetaHome/icons_sheet.png).
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w411dp-h845dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class IconsRenderTest {
    private static final int[] GLYPHS = {
        R.drawable.ic_phone, R.drawable.ic_messages, R.drawable.ic_camera, R.drawable.ic_gallery,
        R.drawable.ic_clock, R.drawable.ic_music, R.drawable.ic_calendar, R.drawable.ic_settings,
        R.drawable.ic_calc, R.drawable.ic_mail, R.drawable.ic_maps, R.drawable.ic_browser,
        R.drawable.ic_files, R.drawable.ic_notes, R.drawable.ic_contacts, R.drawable.ic_mic,
        R.drawable.ic_play, R.drawable.ic_bag, R.drawable.ic_radio, R.drawable.ic_download,
        R.drawable.ic_weather, R.drawable.ic_walls, R.drawable.ic_flash, R.drawable.ic_drop,
    };

    @Test
    public void sheet() {
        Activity a = Robolectric.buildActivity(Activity.class).setup().get();
        Ui.testAccent = Shot.GOLD;
        Ui.readAccent(a);
        Ui.init(a);
        int cols = 12, size = 150, gap = 36, rowsPerLook = (GLYPHS.length + cols - 1) / cols;
        int w = gap + cols * (size + gap), lookH = rowsPerLook * (size + gap) + 70;
        String[] looks = {"gold", "color", "glass"};
        Bitmap wall = Shot.wallpaper();
        Bitmap out = Bitmap.createBitmap(w, looks.length * lookH + gap, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawBitmap(Shot.renderOverWallpaperOnly(wall, out.getWidth(), out.getHeight()), 0, 0, null);
        Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
        label.setColor(0xFFFFFFFF);
        label.setTextSize(34);
        label.setShadowLayer(6, 0, 2, 0xAA000000);
        for (int l = 0; l < looks.length; l++) {
            DropIcon.setStyle(looks[l]);
            int top = l * lookH + 60;
            c.drawText(looks[l], gap, top - 16, label);
            for (int i = 0; i < GLYPHS.length; i++) {
                Drawable d = DropIcon.glyph(a, GLYPHS[i], DropIcon.TILE_HOME);
                int x = gap + (i % cols) * (size + gap), y = top + (i / cols) * (size + gap);
                d.setBounds(x, y, x + size, y + size);
                d.draw(c);
            }
        }
        DropIcon.setStyle("gold");
        Shot.save(out, "icons_sheet");
    }
}
