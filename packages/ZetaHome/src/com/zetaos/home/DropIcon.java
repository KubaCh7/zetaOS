package com.zetaos.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * zetaOS app icon on a squircle. Three looks, picked by long-pressing the home screen:
 * Gold (dark glossy tile, translucent gold glyph), Color (white glyph on a colored tile)
 * and Glass (frosted slab over the wallpaper). The glyphs are the vector set from
 * docs/mockups/ikony.html (1.75 line, round ends, translucent duotone fill).
 * Apps without a glyph keep their own icon.
 */
final class DropIcon extends Drawable {
    /** Icon looks, picked by long-pressing the home screen. */
    static final int GOLD = 0, COLOR = 1, GLASS = 2;
    static int style = GOLD;
    /** True for the look where the app's own icon fills the squircle. */
    static boolean apple;

    /** Unknown names (and the old drop, dark) fall back to Gold, the old apple becomes Color. */
    static void setStyle(String name) {
        style = "color".equals(name) || "apple".equals(name) ? COLOR : "glass".equals(name) ? GLASS : GOLD;
        apple = style == COLOR;
    }

    static String styleName() {
        return style == COLOR ? "color" : style == GLASS ? "glass" : "gold";
    }

    /** Gold tile: near-black, a little lighter at the top. */
    static final int GLASS_FILM = 0x4D141418;
    static final int GOLD_TOP = 0xFF1F1F23, GOLD_BOTTOM = 0xFF0A0A0C, GOLD_GLYPH = 0xFFF2D18F;

    /** Tile over the wallpaper (home) and on the drawer sheet. */
    static final int TILE_HOME = 0xE6050506;
    static final int TILE_SHEET = 0xFF1C1C1E;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int look = style;
    private final Drawable inner;
    private final boolean glyph;
    /** The app's own icon fills the whole squircle (Apple and Dark looks). */
    private final boolean full;
    private final int top, bottom; // tile gradient, 0 = flat tile color
    private final RectF r = new RectF();
    private Path shape, rimShape;
    /** Glass tiles on the home screen show the blurred wallpaper, like every glass panel. */
    private final Glass.Frost frost;
    private final Paint film = new Paint(Paint.ANTI_ALIAS_FLAG);
    /**
     * The tile, glyph, sheen and rim drawn once into a bitmap. Drawing several antialiased
     * paths with gradients for every icon on every frame cost the phone about 10 ms per frame
     * while swiping pages; a bitmap is one texture. Only the frost (it shows the wallpaper
     * under the icon's current place) is still drawn live.
     */
    private android.graphics.Bitmap cache;
    private final Paint blit = new Paint(Paint.FILTER_BITMAP_FLAG);
    private boolean dirty = true;
    /** Tests turn the cache off to compare it with drawing directly. */
    static boolean noCache;

    private DropIcon(int tile, Drawable inner, boolean glyph, int top, int bottom) {
        fill.setColor(tile);
        this.inner = inner;
        this.glyph = glyph;
        this.top = top;
        this.bottom = bottom;
        this.full = !glyph && apple;
        frost = look == GLASS && tile == TILE_HOME ? new Glass.Frost() : null;
        film.setColor(0x14000000); // the smoke is the tile fill; this only calms bright spots
        fill.setDither(true);
        sheen.setDither(true);
        rim.setDither(true);
    }

    /** Icon for a package: its glyph if we have one, else its own icon on the tile. */
    static Drawable of(Context c, String pkg, Drawable own, int tile) { return of(c, pkg, null, own, tile); }

    /** cls tells apart the apps that share a package (the zetaOS apps in com.zetaos.apps). */
    static Drawable of(Context c, String pkg, String cls, Drawable own, int tile) {
        int g = glyphFor(pkg, cls);
        if (g != 0) return glyph(c, g, tile);
        // Apple look: the app's own icon fills the squircle; Kropla look: shrunk onto the tile.
        if (style == GLASS) return new DropIcon(tile, own, false, GLASS_FILM, GLASS_FILM);
        return new DropIcon(tile, own, false, apple ? 1 : GOLD_TOP, apple ? 0 : GOLD_BOTTOM);
    }

    static Drawable glyph(Context c, int res, int tile) {
        Drawable d = c.getDrawable(res).mutate();
        int[] col = appleColors(res);
        switch (style) {
            case COLOR:
                d.setTint(col[2]);
                return new DropIcon(tile, d, true, col[0], col[1]);
            case GLASS: {
                // smoked glass as in the mockup: rgba(20,20,24,.30) over the blurred wallpaper, white glyph
                d.setTint(0xFFFFFFFF);
                return new DropIcon(tile, d, true, GLASS_FILM, GLASS_FILM);
            }
            default:
                d.setTint(res == R.drawable.ic_drop ? col[2] : GOLD_GLYPH);
                return new DropIcon(tile, d, true, GOLD_TOP, GOLD_BOTTOM);
        }
    }

    /**
     * Top-left, bottom-right and glyph color of each tile in the Color look. Two hues per tile
     * (a diagonal blend), glyph white. Glass tints its slab with the second color.
     */
    private static int[] appleColors(int res) {
        if (res == R.drawable.ic_phone) return c(0xFF6EE7A0, 0xFF0E9F6E, -1);
        if (res == R.drawable.ic_messages) return c(0xFF5EEAD4, 0xFF1D8FB8, -1);
        if (res == R.drawable.ic_camera) return c(0xFFC4C9D6, 0xFF565C70, -1);
        if (res == R.drawable.ic_gallery) return c(0xFFFFB86B, 0xFFE0436F, -1);
        if (res == R.drawable.ic_clock) return c(0xFF454A5E, 0xFF0B0C11, -1);
        if (res == R.drawable.ic_music) return c(0xFFFF8AA8, 0xFFC2216B, -1);
        if (res == R.drawable.ic_calendar) return c(0xFFFF9A6B, 0xFFE0314F, -1);
        if (res == R.drawable.ic_settings) return c(0xFFA3AABF, 0xFF4F566C, -1);
        if (res == R.drawable.ic_calc) return c(0xFFFFCB5C, 0xFFEE6A2B, -1);
        if (res == R.drawable.ic_mail) return c(0xFF62D2FF, 0xFF2A5BE8, -1);
        if (res == R.drawable.ic_maps || res == R.drawable.ic_location) return c(0xFF8AE98B, 0xFF12957F, -1);
        if (res == R.drawable.ic_browser) return c(0xFF5FC4FF, 0xFF5B3FE0, -1);
        if (res == R.drawable.ic_files) return c(0xFF78B0FF, 0xFF2D55D4, -1);
        if (res == R.drawable.ic_download) return c(0xFF62EBB5, 0xFF0F8F9C, -1);
        if (res == R.drawable.ic_notes) return c(0xFFFFE680, 0xFFF29A1D, -1);
        if (res == R.drawable.ic_contacts) return c(0xFFB5C0DA, 0xFF6A78A6, -1);
        if (res == R.drawable.ic_mic) return c(0xFFFF7B7B, 0xFFB8264F, -1);
        if (res == R.drawable.ic_play) return c(0xFFFF6E7A, 0xFFD41F52, -1);
        if (res == R.drawable.ic_bag) return c(0xFF55E3E8, 0xFF2D7CE6, -1);
        if (res == R.drawable.ic_radio) return c(0xFFC09CFF, 0xFF6240D6, -1);
        if (res == R.drawable.ic_weather) return c(0xFF6FD8FF, 0xFF3A6FF0, -1);
        if (res == R.drawable.ic_walls) return c(0xFFF6DDA2, 0xFFC4964A, -1);
        if (res == R.drawable.ic_flash) return c(0xFFFFD866, 0xFFF08A24, -1);
        if (res == R.drawable.ic_drop) return c(0xFF2A2216, 0xFF050506, 0xFFF2D18F);
        return c(0xFF454A5E, 0xFF1C1D24, -1);
    }

    private static int[] c(int a, int b, int g) { return new int[] {a, b, g}; }

    /**
     * The phone's own apps get a glyph from the zetaOS set, matched on the package name.
     * Apps the user installed (TikTok, WhatsApp, Chrome...) always keep their own icon:
     * only packages of the system (Android, LineageOS, zetaOS) are matched.
     */
    static int glyphFor(String pkg) { return glyphFor(pkg, null); }

    static int glyphFor(String pkg, String cls) {
        if (pkg == null) return 0;
        if ("com.zetaos.apps".equals(pkg) && cls != null) {
            if (cls.endsWith(".ClockActivity")) return R.drawable.ic_clock;
            if (cls.endsWith(".GalleryActivity")) return R.drawable.ic_gallery;
            if (cls.endsWith(".RecorderActivity")) return R.drawable.ic_mic;
            if (cls.endsWith(".CalendarActivity")) return R.drawable.ic_calendar;
            if (cls.endsWith(".FilesActivity")) return R.drawable.ic_files;
            if (cls.endsWith(".MusicActivity")) return R.drawable.ic_music;
            if (cls.endsWith(".BrowserActivity")) return R.drawable.ic_browser;
            if (cls.endsWith(".ContactsActivity")) return R.drawable.ic_contacts;
            if (cls.endsWith(".PhoneActivity")) return R.drawable.ic_phone;
            if (cls.endsWith(".MessagesActivity")) return R.drawable.ic_messages;
            if (cls.endsWith(".CameraActivity")) return R.drawable.ic_camera;
            return 0;
        }
        String p = pkg.toLowerCase(java.util.Locale.ROOT);
        if (!p.startsWith("com.android.") && !p.startsWith("org.lineageos.") && !p.startsWith("com.zetaos.")) return 0;
        if (p.equals("com.zetaos.drop")) return R.drawable.ic_settings; // zetaOS Ustawienia
        if (p.equals("com.zetaos.walls")) return R.drawable.ic_walls;
        if (p.contains("dialer")) return R.drawable.ic_phone;
        if (p.contains("contacts")) return R.drawable.ic_contacts;
        if (p.contains("messaging") || p.contains("mms")) return R.drawable.ic_messages;
        if (p.contains("aperture") || p.contains("snap") || p.contains("camera")) return R.drawable.ic_camera;
        if (p.contains("gallery") || p.contains("photos")) return R.drawable.ic_gallery;
        if (p.contains("deskclock")) return R.drawable.ic_clock;
        if (p.contains("eleven") || p.contains("music")) return R.drawable.ic_music;
        if (p.contains("calendar") || p.contains("etar")) return R.drawable.ic_calendar;
        if (p.equals("com.android.settings")) return R.drawable.ic_settings;
        if (p.contains("calculator")) return R.drawable.ic_calc;
        if (p.contains("email")) return R.drawable.ic_mail;
        if (p.contains("jelly") || p.contains("browser")) return R.drawable.ic_browser;
        if (p.contains("documentsui") || p.contains("files")) return R.drawable.ic_files;
        if (p.contains("notes")) return R.drawable.ic_notes;
        if (p.contains("recorder")) return R.drawable.ic_mic;
        if (p.contains("fmradio") || p.contains("radio")) return R.drawable.ic_radio;
        if (p.contains("downloads") || p.contains("updater")) return R.drawable.ic_download;
        if (p.equals("com.zetaos.walls")) return R.drawable.ic_walls;
        if (p.contains("weather")) return R.drawable.ic_weather;
        return 0;
    }

    @Override
    protected void onBoundsChange(Rect b) {
        dirty = true;
        r.set(b);
        shape = Ui.squircle(b.width());
        shape.offset(b.left, b.top);
        if (top != 0 && bottom != 0) {
            // Color: a diagonal blend of two hues; the other looks: top to bottom.
            fill.setShader(look == COLOR && glyph
                    ? new LinearGradient(b.left, b.top, b.right, b.bottom, top, bottom, Shader.TileMode.CLAMP)
                    : new LinearGradient(0, b.top, 0, b.bottom, top, bottom, Shader.TileMode.CLAMP));
        }
        {
            // Hairline rim, drawn just inside the outline so the view bounds do not cut it.
            float w = Math.max(1f, android.content.res.Resources.getSystem().getDisplayMetrics().density);
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(w);
            rimShape = Ui.squircle(b.width() - w);
            rimShape.offset(b.left + w / 2, b.top + w / 2);
            rim.setShader(new LinearGradient(look == COLOR ? b.left : 0, b.top, look == COLOR ? b.right : 0, b.bottom,
                    look == GLASS ? new int[] {0x73FFFFFF, 0x29FFFFFF, 0x29FFFFFF}
                            : look == COLOR ? new int[] {0x66FFFFFF, 0x1AFFFFFF, 0x0DFFFFFF}
                            : new int[] {0x24FFFFFF, 0x12FFFFFF, 0x12FFFFFF},
                    new float[] {0f, 0.22f, 1f}, Shader.TileMode.CLAMP));
            sheen.setShader(new LinearGradient(0, b.top, 0, b.top + b.height() * 0.5f,
                    look == COLOR ? 0x2EFFFFFF : 0x1AFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        }
        float k = glyph ? 0.5f : (full ? 1f : 0.66f);
        int s = Math.round(b.width() * k);
        int l = b.left + (b.width() - s) / 2, t = b.top + (b.height() - s) / 2;
        if (inner != null) inner.setBounds(l, t, l + s, t + s);
        // Adaptive icons: lay out the two layers so our squircle is the mask, not the system one.
        if (full && inner instanceof android.graphics.drawable.AdaptiveIconDrawable) {
            android.graphics.drawable.AdaptiveIconDrawable ad = (android.graphics.drawable.AdaptiveIconDrawable) inner;
            int pad = b.width() / 4; // layers are 108 units, 72 of them visible
            Rect big = new Rect(b.left - pad, b.top - pad, b.right + pad, b.bottom + pad);
            if (ad.getBackground() != null) ad.getBackground().setBounds(big);
            if (ad.getForeground() != null) ad.getForeground().setBounds(big);
        }
    }

    @Override
    public void draw(Canvas c) {
        if (shape == null) return;
        Rect b = getBounds();
        if (noCache || b.width() <= 0 || b.height() <= 0 || b.width() > 1024) {
            drawFrost(c);
            drawTile(c);
            return;
        }
        if (cache == null || cache.getWidth() != b.width() || cache.getHeight() != b.height()) {
            cache = android.graphics.Bitmap.createBitmap(b.width(), b.height(), android.graphics.Bitmap.Config.ARGB_8888);
            dirty = true;
        }
        if (dirty) {
            cache.eraseColor(0);
            Canvas cc = new Canvas(cache);
            cc.translate(-b.left, -b.top);
            drawTile(cc);
            dirty = false;
        }
        drawFrost(c);
        c.drawBitmap(cache, b.left, b.top, blit);
    }

    /** The wallpaper under the tile (Glass look on the home screen); drawn live, it moves. */
    private void drawFrost(Canvas c) {
        if (!full && frost != null && getCallback() instanceof android.view.View
                && frost.draw(c, shape, (android.view.View) getCallback())) {
            c.drawPath(shape, film);
        }
    }

    private void drawTile(Canvas c) {
        if (full) {
            // Only an icon that fills the tile needs the squircle as a mask.
            c.save();
            c.clipPath(shape);
            if (inner instanceof android.graphics.drawable.AdaptiveIconDrawable) {
                android.graphics.drawable.AdaptiveIconDrawable ad = (android.graphics.drawable.AdaptiveIconDrawable) inner;
                if (ad.getBackground() != null) ad.getBackground().draw(c);
                if (ad.getForeground() != null) ad.getForeground().draw(c);
            } else if (inner != null) inner.draw(c);
            c.restore();
        } else {
            // A glyph or a shrunk icon stays inside the tile: no clip, no mask to build.
            // (Glass: the frost under it is drawn by drawFrost.)
            c.drawPath(shape, fill);
            if (inner != null) inner.draw(c);
        }
        if (!full) {
            c.drawPath(shape, sheen);
            c.drawPath(rimShape, rim);
        }
    }

    @Override public void setAlpha(int a) { blit.setAlpha(a); fill.setAlpha(a); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter cf) { blit.setColorFilter(cf); fill.setColorFilter(cf); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    @Override public int getIntrinsicWidth() { return -1; }
    @Override public int getIntrinsicHeight() { return -1; }
}
