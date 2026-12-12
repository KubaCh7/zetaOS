package com.zetaos.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * Figma "System zetaOS" app icon: a dark rounded tile with a line glyph in the
 * system accent. Apps without a glyph keep their own icon, shrunk onto the tile.
 */
final class DropIcon extends Drawable {
    /** Tile over the wallpaper (home) and on the drawer sheet. */
    static final int TILE_HOME = 0xE6050506;
    static final int TILE_SHEET = 0xFF1C1C1E;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable inner;
    private final boolean glyph;
    private final RectF r = new RectF();

    private DropIcon(int tile, Drawable inner, boolean glyph) {
        fill.setColor(tile);
        this.inner = inner;
        this.glyph = glyph;
    }

    /** Icon for a package: its glyph if we have one, else its own icon on the tile. */
    static Drawable of(Context c, String pkg, Drawable own, int tile) {
        int g = glyphFor(pkg);
        if (g != 0) {
            Drawable d = c.getDrawable(g).mutate();
            d.setTint(Ui.ACCENT);
            return new DropIcon(tile, d, true);
        }
        return new DropIcon(tile, own, false);
    }

    static Drawable glyph(Context c, int res, int tile) {
        Drawable d = c.getDrawable(res).mutate();
        d.setTint(Ui.ACCENT);
        return new DropIcon(tile, d, true);
    }

    /** Known apps get a glyph from the Figma set, matched on the package name. */
    static int glyphFor(String pkg) {
        if (pkg == null) return 0;
        String p = pkg.toLowerCase(java.util.Locale.ROOT);
        if (p.equals("com.zetaos.drop")) return R.drawable.ic_drop;
        if (p.contains("dialer")) return R.drawable.ic_phone;
        if (p.contains("contacts")) return R.drawable.ic_contacts;
        if (p.contains("messaging") || p.contains("mms")) return R.drawable.ic_messages;
        if (p.contains("aperture") || p.contains("snap") || p.contains("camera")) return R.drawable.ic_camera;
        if (p.contains("gallery") || p.contains("photos")) return R.drawable.ic_gallery;
        if (p.contains("deskclock")) return R.drawable.ic_clock;
        if (p.contains("eleven") || p.contains("music") || p.contains("spotify")) return R.drawable.ic_music;
        if (p.contains("calendar") || p.contains("etar")) return R.drawable.ic_calendar;
        if (p.equals("com.android.settings")) return R.drawable.ic_settings;
        if (p.contains("calculator")) return R.drawable.ic_calc;
        if (p.contains("email") || p.contains("android.gm")) return R.drawable.ic_mail;
        if (p.contains("maps")) return R.drawable.ic_maps;
        if (p.contains("jelly") || p.contains("chrome") || p.contains("browser") || p.contains("firefox")) return R.drawable.ic_browser;
        if (p.contains("documentsui") || p.contains("files")) return R.drawable.ic_files;
        if (p.contains("keep") || p.contains("notes")) return R.drawable.ic_notes;
        if (p.contains("recorder")) return R.drawable.ic_mic;
        if (p.contains("youtube")) return R.drawable.ic_play;
        if (p.contains("vending") || p.contains("aurora") || p.contains("fdroid")) return R.drawable.ic_bag;
        if (p.contains("fmradio") || p.contains("radio")) return R.drawable.ic_radio;
        if (p.contains("downloads")) return R.drawable.ic_download;
        return 0;
    }

    @Override
    protected void onBoundsChange(Rect b) {
        r.set(b);
        float k = glyph ? 0.42f : 0.66f;
        int s = Math.round(b.width() * k);
        int l = b.left + (b.width() - s) / 2, t = b.top + (b.height() - s) / 2;
        if (inner != null) inner.setBounds(l, t, l + s, t + s);
    }

    @Override
    public void draw(Canvas c) {
        float rad = r.width() * 0.325f; // 26 / 80 in Figma
        c.drawRoundRect(r, rad, rad, fill);
        if (inner != null) inner.draw(c);
    }

    @Override public void setAlpha(int a) { fill.setAlpha(a); }
    @Override public void setColorFilter(ColorFilter cf) { fill.setColorFilter(cf); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public int getIntrinsicWidth() { return -1; }
    @Override public int getIntrinsicHeight() { return -1; }
}
