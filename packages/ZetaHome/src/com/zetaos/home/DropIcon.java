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
 * zetaOS app icon on a squircle. Two looks, picked by long-pressing the home screen:
 * "Kropla" (Figma: dark tile, glyph in the system accent) and "Apple" (colored
 * gradient tile, white glyph). Apps without a glyph keep their own icon.
 */
final class DropIcon extends Drawable {
    /** Icon looks, picked by long-pressing the home screen. */
    static final int KROPLA = 0, APPLE = 1, GLASS = 2, DARK = 3;
    static int style = KROPLA;
    /** True for the looks where the app's own icon fills the squircle. */
    static boolean apple;

    static void setStyle(String name) {
        style = "apple".equals(name) ? APPLE : "glass".equals(name) ? GLASS : "dark".equals(name) ? DARK : KROPLA;
        apple = style == APPLE || style == DARK;
    }

    static String styleName() {
        return style == APPLE ? "apple" : style == GLASS ? "glass" : style == DARK ? "dark" : "drop";
    }

    /** Tile over the wallpaper (home) and on the drawer sheet. */
    static final int TILE_HOME = 0xE6050506;
    static final int TILE_SHEET = 0xFF1C1C1E;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int look = style;
    private final Drawable inner;
    private final boolean glyph;
    /** The app's own icon fills the whole squircle (Apple and Dark looks). */
    private final boolean full;
    private final int top, bottom; // apple gradient, 0 = flat tile color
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
        film.setColor(0x59000000);
        shine.setColor(0x40FFFFFF);
        fill.setDither(true);
        sheen.setDither(true);
        rim.setDither(true);
    }

    /** Icon for a package: its glyph if we have one, else its own icon on the tile. */
    static Drawable of(Context c, String pkg, Drawable own, int tile) {
        int g = glyphFor(pkg);
        if (g != 0) return glyph(c, g, tile);
        // Apple look: the app's own icon fills the squircle; Kropla look: shrunk onto the tile.
        if (style == GLASS) return new DropIcon(tile, own, false, 0x40FFFFFF, 0x14FFFFFF);
        return new DropIcon(tile, own, false, apple ? 1 : 0, 0);
    }

    static Drawable glyph(Context c, int res, int tile) {
        Drawable d = c.getDrawable(res).mutate();
        int[] col = appleColors(res);
        switch (style) {
            case APPLE:
                d.setTint(col[2]);
                return new DropIcon(tile, d, true, col[0], col[1]);
            case GLASS: {
                // frosted slab tinted with the app's color, white glyph
                d.setTint(0xFFFFFFFF);
                return new DropIcon(tile, d, true, (col[1] & 0x00FFFFFF) | 0x66000000,
                        (col[1] & 0x00FFFFFF) | 0x26000000);
            }
            case DARK:
                // iOS 18 dark: near-black tile, the glyph in the app's color
                d.setTint(darkGlyph(col));
                return new DropIcon(tile, d, true, 0xFF2C2C30, 0xFF0C0C0E);
            default:
                d.setTint(Ui.ACCENT);
                return new DropIcon(tile, d, true, 0, 0);
        }
    }

    private static float lum(int c) {
        return (0.299f * ((c >> 16) & 255) + 0.587f * ((c >> 8) & 255) + 0.114f * (c & 255)) / 255f;
    }

    private static int darkGlyph(int[] col) {
        // The glyph sits on a near-black tile: it needs a colour that is clearly lighter.
        if (col[2] != -1 && lum(col[2]) > 0.45f) return col[2];
        if (lum(col[1]) > 0.45f && lum(col[1]) < 0.92f) return col[1];
        if (lum(col[0]) > 0.45f && lum(col[0]) < 0.92f) return col[0];
        return 0xFFFFFFFF;
    }

    /** Top, bottom and glyph color of each tile in the Apple look. */
    private static int[] appleColors(int res) {
        if (res == R.drawable.ic_phone || res == R.drawable.ic_messages) return c(0xFF5BF675, 0xFF1EBE3C, -1);
        if (res == R.drawable.ic_camera) return c(0xFFD9DADF, 0xFF8E9099, 0xFF1C1C1E);
        if (res == R.drawable.ic_gallery) return c(0xFFFFFFFF, 0xFFF1F1F4, 0xFFFF9500);
        if (res == R.drawable.ic_clock) return c(0xFF2C2C2E, 0xFF000000, -1);
        if (res == R.drawable.ic_music) return c(0xFFFF5E7E, 0xFFFA233B, -1);
        if (res == R.drawable.ic_calendar) return c(0xFFFFFFFF, 0xFFF1F1F4, 0xFFFF3B30);
        if (res == R.drawable.ic_settings) return c(0xFFA8AAB3, 0xFF6C6E76, -1);
        if (res == R.drawable.ic_calc) return c(0xFF3A3A3C, 0xFF1C1C1E, 0xFFFF9F0A);
        if (res == R.drawable.ic_mail) return c(0xFF4FC3FF, 0xFF1A7CFF, -1);
        if (res == R.drawable.ic_maps) return c(0xFF7CE08F, 0xFF2FB85A, -1);
        if (res == R.drawable.ic_browser) return c(0xFFFFFFFF, 0xFFECECF0, 0xFF0A84FF);
        if (res == R.drawable.ic_files || res == R.drawable.ic_location || res == R.drawable.ic_download) {
            return c(0xFF64D2FF, 0xFF0A84FF, -1);
        }
        if (res == R.drawable.ic_notes) return c(0xFFFFE36B, 0xFFF7C600, 0xFF5A4500);
        if (res == R.drawable.ic_contacts) return c(0xFFC7C7CC, 0xFF8E8E93, -1);
        if (res == R.drawable.ic_mic || res == R.drawable.ic_play) return c(0xFFFF5147, 0xFFD70015, -1);
        if (res == R.drawable.ic_bag) return c(0xFF4FC3FF, 0xFF007AFF, -1);
        if (res == R.drawable.ic_radio) return c(0xFFFFB340, 0xFFFF6A00, -1);
        if (res == R.drawable.ic_drop) return c(0xFF2A2216, 0xFF050506, 0xFFF2D18F);
        return c(0xFF3A3A3C, 0xFF1C1C1E, -1);
    }

    private static int[] c(int a, int b, int g) { return new int[] {a, b, g}; }

    /**
     * The phone's own apps get a glyph from the zetaOS set, matched on the package name.
     * Apps the user installed (TikTok, WhatsApp, Chrome...) always keep their own icon:
     * only packages of the system (Android, LineageOS, zetaOS) are matched.
     */
    static int glyphFor(String pkg) {
        if (pkg == null) return 0;
        String p = pkg.toLowerCase(java.util.Locale.ROOT);
        if (!p.startsWith("com.android.") && !p.startsWith("org.lineageos.") && !p.startsWith("com.zetaos.")) return 0;
        if (p.equals("com.zetaos.drop")) return R.drawable.ic_settings; // zetaOS Ustawienia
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
        return 0;
    }

    @Override
    protected void onBoundsChange(Rect b) {
        dirty = true;
        r.set(b);
        shape = Ui.squircle(b.width());
        shape.offset(b.left, b.top);
        if (top != 0 && bottom != 0) {
            fill.setShader(new LinearGradient(0, b.top, 0, b.bottom, top, bottom, Shader.TileMode.CLAMP));
        }
        if (look == GLASS || look == DARK) {
            // Hairline rim, drawn just inside the outline so the view bounds do not cut it.
            float w = Math.max(1f, android.content.res.Resources.getSystem().getDisplayMetrics().density);
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(w);
            rimShape = Ui.squircle(b.width() - w);
            rimShape.offset(b.left + w / 2, b.top + w / 2);
            rim.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom,
                    look == GLASS ? new int[] {0x73FFFFFF, 0x1FFFFFFF, 0x0FFFFFFF}
                            : new int[] {0x40FFFFFF, 0x14FFFFFF, 0x0AFFFFFF},
                    new float[] {0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            sheen.setShader(new LinearGradient(0, b.top, 0, b.top + b.height() * 0.5f,
                    look == GLASS ? 0x40FFFFFF : 0x14FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        }
        float k = glyph ? (look == KROPLA ? 0.42f : 0.5f) : (full ? 1f : 0.66f);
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
            if (look == APPLE) {
                c.save();
                c.clipRect(r.left, r.top, r.right, r.top + Math.max(1f, r.height() / 64f));
                c.drawPath(shape, shine);
                c.restore();
            }
        }
        if (look == GLASS || look == DARK) {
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
