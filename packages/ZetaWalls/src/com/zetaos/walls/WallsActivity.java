package com.zetaos.walls;

import android.app.Activity;
import android.app.WallpaperManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * zetaOS wallpapers: a grid of the wallpapers from {@link Walls}, a full-screen preview, and
 * "set on home screen / lock screen / both" through WallpaperManager. ZetaHome and ZetaDrop
 * reload their glass on WALLPAPER_CHANGED, so a change shows up everywhere at once.
 *
 * Opened with --ei preview N (tests, adb) it goes straight to the preview of wallpaper N.
 */
public class WallsActivity extends Activity {
    static final int GOLD = 0xFFF2D18F, INK = 0xFF050506, GRAY = 0xFF8E8E93, TEXT_ON_GOLD = 0xFF1F170A;
    static final String EXTRA_PREVIEW = "preview";

    private final ExecutorService pool = Executors.newSingleThreadExecutor();
    private FrameLayout root;
    private ScrollView scroll;
    private FrameLayout preview;
    private ImageView previewImage;
    private TextView previewName, previewStatus;
    private int insetTop, insetBottom;
    private int shown = -1;
    private int screenW, screenH;
    private boolean destroyed;
    /** What the last "set" did, for tests and the phone (dumpsys). */
    private String lastSet = "";

    private float dp(float v) { return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }
    private int px(float v) { return Math.round(dp(v)); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setDecorFitsSystemWindows(false);
        DisplayMetrics dm = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(dm);
        screenW = Math.min(dm.widthPixels, dm.heightPixels);
        screenH = Math.max(dm.widthPixels, dm.heightPixels);

        root = new FrameLayout(this);
        root.setBackgroundColor(INK);
        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        buildGrid();
        root.setOnApplyWindowInsetsListener((v, in) -> {
            insetTop = in.getInsets(WindowInsets.Type.systemBars()).top;
            insetBottom = in.getInsets(WindowInsets.Type.systemBars()).bottom;
            scroll.setPadding(0, insetTop, 0, insetBottom);
            if (preview != null) preview.requestLayout();
            return in;
        });
        setContentView(root);
        handle(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        handle(i);
    }

    private void handle(Intent i) {
        int id = i == null ? -1 : i.getIntExtra(EXTRA_PREVIEW, -1);
        if (id >= 0 && id < Walls.COUNT) showPreview(id); else if (shown >= 0) closePreview();
    }

    // ---- grid ----

    private void buildGrid() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(px(20), px(24), px(20), px(32));

        TextView title = text(L.t("Tapety", "Wallpapers"), 30, GOLD, true);
        col.addView(title);
        TextView sub = text(L.t("Złote, czarne i szklane. Dotknij, żeby zobaczyć i ustawić.",
                "Gold, black and glass. Tap one to preview and set it."), 14, GRAY, false);
        sub.setPadding(0, px(6), 0, px(18));
        col.addView(sub);

        int gap = px(14);
        int tileW = (getResources().getDisplayMetrics().widthPixels - px(40) - gap) / 2;
        int tileH = Math.round(tileW * (screenH / (float) screenW));
        for (int row = 0; row * 2 < Walls.COUNT; row++) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            for (int k = 0; k < 2; k++) {
                int id = row * 2 + k;
                if (id >= Walls.COUNT) break;
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setTag("wall." + id);
                ImageView img = new ImageView(this);
                img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                img.setBackgroundColor(0xFF14110C);
                img.setClipToOutline(true);
                img.setOutlineProvider(new ViewOutlineProvider() {
                    @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(26)); }
                });
                cell.addView(img, new LinearLayout.LayoutParams(tileW, tileH));
                TextView n = text(Walls.name(id), 14, 0xFFDDDDDD, false);
                n.setGravity(Gravity.CENTER);
                n.setPadding(0, px(8), 0, px(16));
                cell.addView(n, new LinearLayout.LayoutParams(tileW, -2));
                cell.setOnClickListener(v -> showPreview(id));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(tileW, -2);
                if (k == 0) lp.rightMargin = gap;
                r.addView(cell, lp);
                loadThumb(img, id, tileW, tileH);
            }
            col.addView(r);
        }
        scroll.addView(col, new ScrollView.LayoutParams(-1, -2));
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        t.setIncludeFontPadding(false);
        return t;
    }

    /** The wallpaper at the size of the tile, off the main thread. */
    private void loadThumb(ImageView into, int id, int w, int h) {
        pool.execute(() -> {
            Bitmap bm = bitmap(id, w, h);
            runOnUiThread(() -> { if (!destroyed) into.setImageBitmap(bm); });
        });
    }

    /** The gold wallpaper of the mockup, shipped inside the app, cropped to fill w x h. Null if unreadable. */
    private Bitmap gold(int w, int h) {
        try (java.io.InputStream in = getAssets().open("gold.jpg")) {
            Bitmap src = android.graphics.BitmapFactory.decodeStream(in);
            if (src == null) return null;
            float k = Math.max(w / (float) src.getWidth(), h / (float) src.getHeight());
            Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bm);
            c.translate((w - src.getWidth() * k) / 2f, (h - src.getHeight() * k) / 2f);
            c.scale(k, k);
            c.drawBitmap(src, 0, 0, new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG));
            src.recycle();
            return bm;
        } catch (java.io.IOException | RuntimeException e) {
            return null;
        }
    }

    /** Wallpaper id at w x h; id 0 is the gold one. */
    private Bitmap bitmap(int id, int w, int h) {
        if (id != Walls.DEFAULT) return Walls.render(id, w, h);
        Bitmap bm = gold(w, h);
        if (bm != null) return bm;
        bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        try {
            Drawable d = WallpaperManager.getInstance(this).getBuiltInDrawable(w, h, true, 0.5f, 0.5f);
            if (d != null) {
                d.setBounds(0, 0, w, h);
                d.draw(new Canvas(bm));
                return bm;
            }
        } catch (RuntimeException e) {
            // fall through to the stand-in below
        }
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {0xFF1F1608, 0xFFE2B66B, 0xFF3A2A10});
        g.setBounds(0, 0, w, h);
        g.draw(new Canvas(bm));
        return bm;
    }

    // ---- preview ----

    private void showPreview(int id) {
        shown = id;
        if (preview == null) {
            preview = new FrameLayout(this);
            preview.setBackgroundColor(INK);
            previewImage = new ImageView(this);
            previewImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
            preview.addView(previewImage, new FrameLayout.LayoutParams(-1, -1));

            LinearLayout panel = new LinearLayout(this);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setPadding(px(18), px(16), px(18), px(18));
            GradientDrawable pg = new GradientDrawable();
            pg.setColor(0xB3090909);
            pg.setCornerRadius(dp(30));
            pg.setStroke(Math.max(1, px(1)), 0x33FFFFFF);
            panel.setBackground(pg);
            previewName = text("", 20, GOLD, true);
            panel.addView(previewName);
            previewStatus = text("", 13, GRAY, false);
            previewStatus.setPadding(0, px(4), 0, px(12));
            panel.addView(previewStatus);
            panel.addView(button(L.t("Ustaw na ekranie głównym", "Set on home screen"), false, WallpaperManager.FLAG_SYSTEM, "home"));
            panel.addView(button(L.t("Ustaw na ekranie blokady", "Set on lock screen"), false, WallpaperManager.FLAG_LOCK, "lock"));
            panel.addView(button(L.t("Ustaw na obu", "Set on both"), true,
                    WallpaperManager.FLAG_SYSTEM | WallpaperManager.FLAG_LOCK, "both"));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
            lp.leftMargin = lp.rightMargin = px(14);
            panel.setTag("panel");
            preview.addView(panel, lp);
            preview.setOnApplyWindowInsetsListener((v, in) -> {
                ((FrameLayout.LayoutParams) panel.getLayoutParams()).bottomMargin = px(14) + in.getInsets(WindowInsets.Type.systemBars()).bottom;
                panel.requestLayout();
                return in;
            });
            root.addView(preview, new FrameLayout.LayoutParams(-1, -1));
            preview.requestApplyInsets();
        }
        preview.setVisibility(View.VISIBLE);
        previewName.setText(Walls.name(id));
        previewStatus.setText(id == Walls.DEFAULT
                ? L.t("Domyślna tapeta zetaOS", "The zetaOS default wallpaper")
                : L.t("Narysowana w telefonie, bez zdjęć", "Drawn on the phone, no pictures"));
        previewImage.setImageBitmap(null);
        final int want = id;
        // A preview the size of a quarter screen shows at once; the phone then does the rest.
        pool.execute(() -> {
            Bitmap bm = bitmap(want, screenW / 2, screenH / 2);
            runOnUiThread(() -> { if (!destroyed && shown == want) previewImage.setImageBitmap(bm); });
        });
    }

    private void closePreview() {
        shown = -1;
        if (preview != null) preview.setVisibility(View.GONE);
    }

    private View button(String label, boolean primary, int which, String where) {
        TextView t = text(label, 16, primary ? TEXT_ON_GOLD : 0xFFFFFFFF, true);
        t.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                primary ? new int[] {0xFFF7DFA6, 0xFFB88E52} : new int[] {0x1FFFFFFF, 0x1FFFFFFF});
        g.setCornerRadius(dp(24));
        if (!primary) g.setStroke(Math.max(1, px(1)), 0x2EFFFFFF);
        t.setBackground(g);
        t.setTag("set." + where);
        t.setOnClickListener(v -> apply(shown, which, where));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, px(48));
        lp.topMargin = px(8);
        t.setLayoutParams(lp);
        return t;
    }

    /** Sets wallpaper id on the home screen, the lock screen or both. */
    void apply(int id, int which, String where) {
        if (id < 0) return;
        previewStatus.setText(L.t("Ustawiam…", "Setting…"));
        pool.execute(() -> {
            String result;
            try {
                WallpaperManager wm = WallpaperManager.getInstance(this);
                int w = Math.max(screenW, wm.getDesiredMinimumWidth());
                int h = Math.max(screenH, wm.getDesiredMinimumHeight());
                Bitmap bm = bitmap(id, w, h);
                wm.setBitmap(bm, null, true, which);
                bm.recycle();
                lastSet = id + ":" + where;
                result = null;
            } catch (java.io.IOException | RuntimeException e) {
                result = e.getClass().getSimpleName();
            }
            final String err = result;
            runOnUiThread(() -> {
                if (destroyed) return;
                previewStatus.setText(err != null ? L.t("Nie udało się ustawić tapety.", "Could not set the wallpaper.")
                        : where.equals("home") ? L.t("Ustawiono na ekranie głównym", "Set on the home screen")
                        : where.equals("lock") ? L.t("Ustawiono na ekranie blokady", "Set on the lock screen")
                        : L.t("Ustawiono na obu ekranach", "Set on both screens"));
            });
        });
    }

    @Override
    public void onBackPressed() {
        if (shown >= 0 && getIntent().getIntExtra(EXTRA_PREVIEW, -1) < 0) closePreview(); else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        pool.shutdown();
        super.onDestroy();
    }

    /** State for tests: adb shell dumpsys activity com.zetaos.walls/.WallsActivity --zeta */
    @Override
    public void dump(String prefix, FileDescriptor fd, PrintWriter w, String[] args) {
        super.dump(prefix, fd, w, args);
        if (args == null) return;
        for (String a : args) {
            if (!"--zeta".equals(a)) continue;
            w.println("zeta.src=" + src());
            w.println("zeta.walls.count=" + Walls.COUNT);
            w.println("zeta.walls.preview=" + shown);
            w.println("zeta.walls.last=" + lastSet);
        }
    }

    private String src() {
        try (java.io.InputStream in = getAssets().open("zeta_src.txt")) {
            byte[] b = new byte[64];
            int n = in.read(b);
            return n <= 0 ? "" : new String(b, 0, n, java.nio.charset.StandardCharsets.US_ASCII).trim();
        } catch (java.io.IOException | RuntimeException e) {
            return "";
        }
    }
}
