package com.zetaos.drop;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.location.LocationManager;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Quick settings that pour out of the drop: Figma "System · 04 Szybkie ustawienia".
 * Opened by pulling the drop down. Everything here really switches.
 */
final class QsPanel {

    private static final int LIQ = 0xFF050506, CARD = 0x1FFFFFFF, GRAY = 0xFF8E8E93;
    private static final int G1 = 0xFFF0D79E, G2 = 0xFFA8844F, GOLD = 0xFFF2D18F, INK = 0xFF1F170A;
    private static final int TYPE = 2010; // above the status bar, like the drop

    private final Context c;
    private final WindowManager wm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final float dp;
    private final Typeface body, medium, semi, bold;
    FrameLayout root;
    private LinearLayout panel, notes;
    private static final int NT = 14, COLS = 4;
    private final Tile[] tiles = new Tile[NT];
    private android.widget.ScrollView notesScroll;
    private boolean showing;
    private static boolean torchOn;
    private String torchId;
    private CameraManager.TorchCallback torch;
    private boolean closerOn;
    /** Home, recents and screen off close the panel, like any system panel. */
    private final android.content.BroadcastReceiver closer = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context ctx, Intent i) { hide(); }
    };

    QsPanel(Context c) {
        this.c = c;
        wm = c.getSystemService(WindowManager.class);
        dp = c.getResources().getDisplayMetrics().density;
        body = Typeface.create("zeta-body", Typeface.NORMAL);
        medium = Typeface.create("zeta-body-medium", Typeface.NORMAL);
        semi = Typeface.create(medium, 600, false);
        bold = Typeface.create(Typeface.create("zeta-headline", Typeface.BOLD), 700, false);
        CameraManager cm = c.getSystemService(CameraManager.class);
        try {
            for (String id : cm.getCameraIdList()) {
                Boolean f = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (Boolean.TRUE.equals(f)) { torchId = id; break; }
            }
            torch = new CameraManager.TorchCallback() {
                @Override public void onTorchModeChanged(String id, boolean on) {
                    if (id.equals(torchId)) { torchOn = on; refresh(); }
                }
            };
            cm.registerTorchCallback(torch, handler);
        } catch (Exception ignored) { }
    }

    /** Lets go of what the panel registered, when the drop service ends. */
    void destroy() {
        showing = false;
        if (closerOn) {
            closerOn = false;
            try { c.unregisterReceiver(closer); } catch (IllegalArgumentException ignored) { }
        }
        removeWindow();
        try {
            if (torch != null) c.getSystemService(CameraManager.class).unregisterTorchCallback(torch);
        } catch (RuntimeException ignored) { }
        torch = null;
    }

    /** Tile states and where they are, for the test hook. */
    void dump(java.io.PrintWriter w) {
        if (!showing || root == null) return;
        w.println("zeta.qs.notes=" + shownNotes + ",music=" + (music != null));
        String[] names = {"wifi", "bluetooth", "torch", "dnd", "airplane", "location", "dark", "rotate", "saver",
                "hotspot", "data", "nfc", "record", "ringer"};
        for (int i = 0; i < tiles.length; i++) {
            if (tiles[i] == null) continue;
            int[] at = new int[2];
            tiles[i].view.getLocationOnScreen(at);
            w.println("zeta.qs.tile." + i + "=" + names[i] + "," + tiles[i].on + ","
                    + (at[0] + tiles[i].view.getWidth() / 2) + "," + (at[1] + tiles[i].view.getHeight() / 2));
        }
    }

    boolean showing() { return showing; }

    private int px(float v) { return Math.round(v * dp); }

    // ----------------------------------------------------------------- show

    /** The panel's window stays after the first opening: building it again each time cost frames. */
    private WindowManager.LayoutParams lp;
    private boolean added, blurOn;
    private int builtAccent;
    private android.animation.ValueAnimator scrimOut;
    private static final int HIDDEN_FLAGS = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;

    void show() {
        if (showing) return;
        showing = true;
        Ui.Accent.load(Prefs.get(c));
        if (added && builtAccent == Ui.Accent.stamp && !forceRebuild) {
            reopen();
        } else if (!create()) {
            return;
        }
        enter();
    }

    /** Built again on the next opening (the system blur was switched, the accent changed). */
    private boolean forceRebuild;
    void rebuildNextTime() { forceRebuild = true; }

    /** Shows the window that is already there: visible, touchable, blurred again. */
    private void reopen() {
        if (scrimOut != null) { scrimOut.cancel(); scrimOut = null; }
        root.setVisibility(View.VISIBLE);
        if ((lp.flags & HIDDEN_FLAGS) != 0) {
            lp.flags &= ~HIDDEN_FLAGS;
            try { wm.updateViewLayout(root, lp); } catch (RuntimeException ignored) { }
        }
        if (blurOn) Glass.blurBehind(root, 70);
    }

    private boolean create() {
        removeWindow();
        forceRebuild = false;
        builtAccent = Ui.Accent.stamp;
        build();
        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, TYPE,
                // Focusable while open, so Back closes it.
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                        | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP;
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        lp.setFitInsetsTypes(0);
        lp.setTitle("ZetaQs");
        DropService.trusted(lp);
        try {
            wm.addView(root, lp);
            added = true;
        } catch (RuntimeException e) {
            showing = false;
            return false;
        }
        return true;
    }

    private void removeWindow() {
        if (scrimOut != null) { scrimOut.cancel(); scrimOut = null; }
        if (added && root != null) {
            try { wm.removeView(root); } catch (RuntimeException ignored) { }
        }
        added = false;
    }

    /** The opening animation and what an open panel needs (Back, Home and screen off close it). */
    private void enter() {
        android.content.IntentFilter f = new android.content.IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        c.registerReceiver(closer, f);
        closerOn = true;
        refresh();
        fillNotifications();
        // Only the dimming fades, not the whole window: fading a full-screen view makes the
        // phone draw the screen into a buffer every frame. The panel and the notes move as
        // one picture each (a layer), so their content is drawn once, not on every frame.
        scrimIn = fadeScrim(root, 0, 255, 180, 0, null);
        panel.setAlpha(0f);
        notes.setAlpha(0f);
        panel.post(() -> {
            // pours out of the drop: grows from the top, settles with a small bounce
            panel.setPivotX(panel.getWidth() / 2f);
            panel.setPivotY(0);
            panel.setScaleX(0.3f);
            panel.setScaleY(0.05f);
            panel.animate().alpha(1f).setDuration(120).start();
            panel.animate().scaleX(1f).scaleY(1f).setDuration(460)
                    .setInterpolator(new OvershootInterpolator(0.9f)).withLayer().start();
            notes.setTranslationY(-px(20));
            notes.animate().alpha(1f).translationY(0).setStartDelay(220).setDuration(300)
                    .setInterpolator(new PathInterpolator(0.2f, 0.9f, 0.1f, 1f)).withLayer().start();
        });
    }

    private android.animation.ValueAnimator scrimIn;

    /** Fades the dimming behind the panel of one window; the window itself keeps full alpha. */
    private static android.animation.ValueAnimator fadeScrim(View window, int from, int to, long ms, long delay,
            Runnable end) {
        final Drawable bg = window.getBackground();
        bg.setAlpha(from);
        android.animation.ValueAnimator a = android.animation.ValueAnimator.ofInt(from, to);
        a.setDuration(ms);
        a.setStartDelay(delay);
        a.addUpdateListener(v -> bg.setAlpha((Integer) v.getAnimatedValue()));
        if (end != null) {
            a.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator x) { end.run(); }
            });
        }
        a.start();
        return a;
    }

    void hide() {
        if (!showing || root == null) return;
        showing = false;
        if (closerOn) {
            closerOn = false;
            try { c.unregisterReceiver(closer); } catch (IllegalArgumentException ignored) { }
        }
        final View r = root;
        handler.removeCallbacks(progressTick);
        panel.animate().cancel();
        notes.animate().cancel();
        panel.animate().scaleX(0.3f).scaleY(0.05f).alpha(0f).setStartDelay(0).setDuration(220)
                .setInterpolator(new PathInterpolator(0.4f, 0f, 1f, 1f)).withLayer().start();
        notes.animate().alpha(0f).setStartDelay(0).setDuration(140).withLayer().start();
        // Still fading in: go back from where it got to. (A ColorDrawable's own getAlpha()
        // is the mixed value, not the 0..255 that was set, so the animator is asked.)
        int from = 255;
        if (scrimIn != null) {
            if (scrimIn.isRunning() && scrimIn.getAnimatedValue() != null) from = (Integer) scrimIn.getAnimatedValue();
            scrimIn.cancel();
            scrimIn = null;
        }
        // The window stays, hidden and not touchable, ready for the next opening. A hidden
        // window has no surface, so it costs nothing and blurs nothing.
        scrimOut = fadeScrim(r, from, 0, 180, 60, () -> {
            scrimOut = null;
            if (showing || r != root) return;
            r.setVisibility(View.GONE);
            lp.flags |= HIDDEN_FLAGS;
            try { wm.updateViewLayout(r, lp); } catch (RuntimeException ignored) { }
        });
    }

    // ---------------------------------------------------------------- build

    private TextView text(String s, float sp, int color, Typeface tf) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTypeface(tf);
        t.setIncludeFontPadding(false);
        t.setSingleLine(true);
        return t;
    }

    private GradientDrawable round(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(px(r));
        return g;
    }

    private ImageView glyph(int res, int tint) {
        ImageView v = new ImageView(c);
        Drawable d = c.getDrawable(res).mutate();
        d.setTint(tint);
        v.setImageDrawable(d);
        return v;
    }

    void build() {
        root = new FrameLayout(c) {
            @Override public boolean dispatchKeyEvent(android.view.KeyEvent e) {
                if (e.getKeyCode() == android.view.KeyEvent.KEYCODE_BACK) {
                    if (e.getAction() == android.view.KeyEvent.ACTION_UP) hide();
                    return true;
                }
                return super.dispatchKeyEvent(e);
            }
        };
        root.setBackgroundColor(0x73000000);
        boolean blur = blurOn = Glass.blurBehind(root, 70);
        root.setOnClickListener(v -> hide());

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        root.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        panel = new LinearLayout(c);
        panel.setOrientation(LinearLayout.VERTICAL);
        float r = px(38);
        // liquid glass: dark enough to read without the system blur, rim catches the light
        // With the system blur the panel is a dark film over the blurred screen. Without it
        // (build without blur) it shows the blurred wallpaper instead: an honest stand-in.
        panel.setBackground(blur ? Glass.panel(0xC70B0B0E, 0, 0, r, r)
                : Glass.sampled(c, panel, 0xC70B0B0E, 0, 0, r, r).solid(0xF20B0B0E));
        panel.setClickable(true);
        int top = statusBar() + px(10);
        panel.setPadding(px(20), top, px(20), px(14));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.leftMargin = plp.rightMargin = px(6);
        col.addView(panel, plp);
        swipeUpCloses(panel);

        // time, date, battery
        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.BOTTOM);
        LinearLayout td = new LinearLayout(c);
        td.setOrientation(LinearLayout.VERTICAL);
        td.addView(text(DateFormat.format("HH:mm", System.currentTimeMillis()).toString(), 40, Color.WHITE, bold));
        String date = new java.text.SimpleDateFormat(L.pl() ? "EEEE, d MMMM" : "EEEE, MMMM d", L.locale())
                .format(new java.util.Date());
        if (L.pl()) date = polishDate();
        TextView dt = text(date, 14, GRAY, medium);
        dt.setPadding(0, px(6), 0, 0);
        td.addView(dt);
        head.addView(td, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView bat = text(battery(), 16, GOLD, semi);
        bat.setPadding(0, 0, 0, px(24));
        head.addView(bat);
        panel.addView(head);

        // fourteen tiles, four to a row
        LinearLayout grid = new LinearLayout(c);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.topMargin = px(14);
        panel.addView(grid, glp);
        String[] names = {"Wi-Fi", "Bluetooth", L.t("Latarka", "Torch"), L.t("Nie przesz.", "DND"),
                L.t("Samolot", "Airplane"), L.t("Lokaliz.", "Location"), L.t("Ciemny", "Dark"), L.t("Obrót", "Rotate"),
                L.t("Oszczędz.", "Saver"), "Hotspot", L.t("Dane", "Data"), "NFC", L.t("Nagryw.", "Record"),
                L.t("Dźwięk", "Sound")};
        int[] icons = {R.drawable.g_wifi, R.drawable.g_bt, R.drawable.g_flash, R.drawable.g_moon,
                R.drawable.g_plane, R.drawable.g_location, R.drawable.g_dark, R.drawable.g_rotate,
                R.drawable.g_leaf, R.drawable.g_hotspot, R.drawable.g_data, R.drawable.g_nfc,
                R.drawable.g_rec, R.drawable.g_ring};
        // What a long press opens: the page of that very setting.
        String[] pages = {Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_BLUETOOTH_SETTINGS, null,
                "android.settings.ZEN_MODE_SETTINGS", Settings.ACTION_AIRPLANE_MODE_SETTINGS,
                Settings.ACTION_LOCATION_SOURCE_SETTINGS, "android.settings.DARK_THEME_SETTINGS",
                Settings.ACTION_DISPLAY_SETTINGS, "android.settings.BATTERY_SAVER_SETTINGS",
                Settings.ACTION_WIRELESS_SETTINGS, Settings.ACTION_DATA_ROAMING_SETTINGS, Settings.ACTION_NFC_SETTINGS,
                null, Settings.ACTION_SOUND_SETTINGS};
        LinearLayout line = null;
        for (int i = 0; i < NT; i++) {
            int k = i % COLS;
            if (k == 0) {
                line = new LinearLayout(c);
                LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(66));
                if (i > 0) llp.topMargin = px(8);
                grid.addView(line, llp);
            }
            Tile t = new Tile(names[i], icons[i]);
            tiles[i] = t;
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (k > 0) tl.leftMargin = px(8);
            line.addView(t.view, tl);
            final int idx = i;
            t.view.setOnClickListener(v -> { toggle(idx); v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); });
            if (pages[i] != null) {
                final String page = pages[i];
                t.view.setOnLongClickListener(v -> { launch(new Intent(page)); return true; });
            }
        }
        // the last row is not full: keep the tiles the same size
        for (int k = NT % COLS; k != 0 && k < COLS; k++) {
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, 1, 1f);
            tl.leftMargin = px(8);
            line.addView(new View(c), tl);
        }

        // brightness and volume
        Slider bright = new Slider(c, R.drawable.g_sun, brightness());
        bright.setListener((v, done) -> setBrightness(v));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(54));
        slp.topMargin = px(18);
        panel.addView(bright, slp);
        AudioManager am = c.getSystemService(AudioManager.class);
        int max = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        Slider vol = new Slider(c, R.drawable.g_speaker, am.getStreamVolume(AudioManager.STREAM_MUSIC) / (float) max);
        final int[] lastStep = {-1};
        vol.setListener((v, done) -> {
            int step = Math.round(v * max);
            if (step == lastStep[0]) return; // one call per real step, not per touch event
            lastStep[0] = step;
            try { am.setStreamVolume(AudioManager.STREAM_MUSIC, step, 0); } catch (SecurityException ignored) { }
        });
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(54));
        vlp.topMargin = px(10);
        panel.addView(vol, vlp);

        // footer: Kropla, Ustawienia
        LinearLayout foot = new LinearLayout(c);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        TextView drop = text(L.t("Kropla", "Drop"), 14, GOLD, semi);
        drop.setPadding(px(4), px(14), px(14), px(14));
        drop.setOnClickListener(v -> launch(new Intent(c, SettingsActivity.class)));
        foot.addView(drop);
        foot.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView set = text(L.t("Ustawienia", "Settings"), 14, GOLD, semi);
        set.setPadding(px(14), px(14), px(4), px(14));
        set.setOnClickListener(v -> launch(new Intent(c, SystemSettingsActivity.class)));
        foot.addView(set);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = px(6);
        panel.addView(foot, flp);

        View handle = new View(c);
        handle.setBackground(round(0x4DFFFFFF, 3));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(px(40), px(5));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        panel.addView(handle, hlp);

        // notifications under the panel (hidden while the phone is locked)
        notes = new LinearLayout(c);
        notes.setOrientation(LinearLayout.VERTICAL);
        // the list may use what the panel leaves of the screen, and scrolls inside it
        notesScroll = new android.widget.ScrollView(c) {
            @Override protected void onMeasure(int w, int h) {
                int cap = Math.max(px(80), c.getResources().getDisplayMetrics().heightPixels - panel.getMeasuredHeight() - px(52));
                super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(cap, View.MeasureSpec.AT_MOST));
            }
        };
        notesScroll.setVerticalScrollBarEnabled(false);
        notesScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        notesScroll.addView(notes, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.leftMargin = nlp.rightMargin = px(14);
        nlp.topMargin = px(12);
        col.addView(notesScroll, nlp);
        fillNotifications();
    }

    private void swipeUpCloses(View v) {
        final float[] downY = new float[1];
        v.setOnTouchListener((view, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) downY[0] = e.getRawY();
            if (e.getActionMasked() == MotionEvent.ACTION_UP && downY[0] - e.getRawY() > px(60)) { hide(); return true; }
            return false;
        });
    }

    private int statusBar() {
        int id = c.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? c.getResources().getDimensionPixelSize(id) : px(24);
    }

    private String polishDate() {
        java.util.Calendar k = java.util.Calendar.getInstance();
        String[] days = {"niedziela", "poniedziałek", "wtorek", "środa", "czwartek", "piątek", "sobota"};
        String[] months = {"stycznia", "lutego", "marca", "kwietnia", "maja", "czerwca", "lipca",
                "sierpnia", "września", "października", "listopada", "grudnia"};
        return days[k.get(java.util.Calendar.DAY_OF_WEEK) - 1] + ", " + k.get(java.util.Calendar.DAY_OF_MONTH)
                + " " + months[k.get(java.util.Calendar.MONTH)];
    }

    private String battery() {
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b == null) return "";
        int l = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), s = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        return l < 0 ? "" : Math.round(l * 100f / Math.max(1, s)) + " %";
    }

    private void launch(Intent i) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { c.startActivity(i); } catch (RuntimeException ignored) { }
        hide();
    }

    // -------------------------------------------------------------- tiles

    private final class Tile {
        final LinearLayout view;
        final ImageView icon;
        final TextView name, sub;
        final int iconRes;
        final Glass.TileBg bg = new Glass.TileBg(px(20));
        final String label;
        boolean on;
        private boolean painted;

        Tile(String n, int res) {
            iconRes = res;
            label = n;
            view = new LinearLayout(c);
            view.setOrientation(LinearLayout.VERTICAL);
            view.setPadding(px(10), px(9), px(6), px(8));
            icon = glyph(res, GOLD);
            view.addView(icon, new LinearLayout.LayoutParams(px(22), px(22)));
            view.addView(new View(c), new LinearLayout.LayoutParams(1, 0, 1f));
            name = text(n, 11.5f, Color.WHITE, semi);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            view.addView(name);
            sub = text("", 1, GRAY, body); // the state is the colour; the text is kept for the tests
            sub.setVisibility(View.GONE);
            view.setBackground(bg);
            // sinks a little under the finger, like the home icons
            view.setOnTouchListener((v, e) -> {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start();
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.animate().scaleX(1f).scaleY(1f).setDuration(260)
                                .setInterpolator(new OvershootInterpolator(3f)).start();
                        break;
                }
                return false;
            });
        }

        void set(boolean on, String s) {
            if (!painted || on != this.on) {
                // Glass when off; when on, the accent gloss fades in over it.
                bg.setColors(Ui.Accent.a1, Ui.Accent.a2);
                bg.setOn(on, painted && showing);
                int ink = Ui.Accent.ink;
                icon.getDrawable().setTint(on ? ink : GOLD);
                name.setTextColor(on ? ink : Color.WHITE);
                sub.setTextColor(on ? (ink & 0x00FFFFFF) | 0xBF000000 : GRAY);
                painted = true;
            }
            this.on = on;
            if (!s.contentEquals(sub.getText())) sub.setText(s);
            name.setText(label);
        }

        /** A short word in place of the name ("Unlock first"); the next refresh puts the name back. */
        void flash(String word) { name.setText(word); }
    }

    private String onOff(boolean on) { return on ? L.t("Wł.", "On") : L.t("Wył.", "Off"); }

    void refresh() {
        if (!showing || tiles[0] == null) return;
        WifiManager w = c.getSystemService(WifiManager.class);
        boolean wifi = w != null && w.isWifiEnabled();
        String ws = onOff(wifi);
        if (wifi) {
            ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
            Network n = cm.getActiveNetwork();
            NetworkCapabilities nc = n == null ? null : cm.getNetworkCapabilities(n);
            if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) ws = L.t("Połączono", "Connected");
        }
        tiles[0].set(wifi, ws);
        BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
        boolean b = bt != null && bt.isEnabled();
        tiles[1].set(b, onOff(b));
        tiles[2].set(torchOn, onOff(torchOn));
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        boolean dnd = nm.getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL;
        tiles[3].set(dnd, onOff(dnd));
        boolean air = Settings.Global.getInt(c.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) != 0;
        tiles[4].set(air, onOff(air));
        LocationManager lm = c.getSystemService(LocationManager.class);
        boolean loc = lm != null && lm.isLocationEnabled();
        tiles[5].set(loc, onOff(loc));
        boolean dark = (c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        tiles[6].set(dark, onOff(dark));
        boolean rot = Settings.System.getInt(c.getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 0) != 0;
        tiles[7].set(rot, onOff(rot));
        android.os.PowerManager pm = c.getSystemService(android.os.PowerManager.class);
        boolean saver = pm != null && pm.isPowerSaveMode();
        tiles[8].set(saver, onOff(saver));
        boolean ap = false;
        try { ap = (Boolean) w.getClass().getMethod("isWifiApEnabled").invoke(w); } catch (Exception ignored) { }
        tiles[9].set(ap, onOff(ap));
        boolean data = Settings.Global.getInt(c.getContentResolver(), "mobile_data", 1) != 0;
        tiles[10].set(data, onOff(data));
        android.nfc.NfcAdapter nfc = android.nfc.NfcAdapter.getDefaultAdapter(c);
        tiles[11].set(nfc != null && nfc.isEnabled(), onOff(nfc != null && nfc.isEnabled()));
        tiles[12].set(false, "");
        AudioManager am = c.getSystemService(AudioManager.class);
        boolean loud = am.getRingerMode() == AudioManager.RINGER_MODE_NORMAL;
        tiles[13].set(loud, loud ? L.t("Dzwonek", "Ring") : am.getRingerMode() == AudioManager.RINGER_MODE_VIBRATE
                ? L.t("Wibracja", "Vibrate") : L.t("Cisza", "Silent"));
        tiles[13].name.setText(tiles[13].sub.getText());
    }

    /** The phone is locked with a PIN, pattern or password. */
    private boolean lockedSecure() {
        android.app.KeyguardManager km = c.getSystemService(android.app.KeyguardManager.class);
        return km != null && km.isKeyguardLocked() && km.isKeyguardSecure();
    }

    private void toggle(int i) {
        if ((i == 4 || i == 5) && lockedSecure()) {
            // Airplane mode and location decide whether a lost phone can be found:
            // not from the lock screen.
            tiles[i].flash(L.t("Odblokuj", "Unlock"));
            handler.postDelayed(this::refresh, 1500);
            return;
        }
        try {
            switch (i) {
                case 0: {
                    WifiManager w = c.getSystemService(WifiManager.class);
                    if (!w.setWifiEnabled(!w.isWifiEnabled())) launch(new Intent(Settings.ACTION_WIFI_SETTINGS));
                    break;
                }
                case 1: {
                    BluetoothAdapter bt = BluetoothAdapter.getDefaultAdapter();
                    if (bt != null) { if (bt.isEnabled()) bt.disable(); else bt.enable(); }
                    break;
                }
                case 2:
                    if (torchId != null) c.getSystemService(CameraManager.class).setTorchMode(torchId, !torchOn);
                    break;
                case 3: {
                    NotificationManager nm = c.getSystemService(NotificationManager.class);
                    boolean dnd = nm.getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL;
                    int f = dnd ? NotificationManager.INTERRUPTION_FILTER_ALL : NotificationManager.INTERRUPTION_FILTER_PRIORITY;
                    NotifListener l = NotifListener.instance;
                    if (l != null) l.requestInterruptionFilter(f);
                    else if (nm.isNotificationPolicyAccessGranted()) nm.setInterruptionFilter(f);
                    else launch(new Intent("android.settings.ZEN_MODE_SETTINGS"));
                    break;
                }
                case 4: {
                    boolean air = Settings.Global.getInt(c.getContentResolver(), Settings.Global.AIRPLANE_MODE_ON, 0) != 0;
                    ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
                    cm.getClass().getMethod("setAirplaneMode", boolean.class).invoke(cm, !air);
                    break;
                }
                case 5: {
                    LocationManager lm = c.getSystemService(LocationManager.class);
                    lm.getClass().getMethod("setLocationEnabledForUser", boolean.class, android.os.UserHandle.class)
                            .invoke(lm, !lm.isLocationEnabled(), android.os.Process.myUserHandle());
                    break;
                }
                case 6: {
                    android.app.UiModeManager um = c.getSystemService(android.app.UiModeManager.class);
                    boolean dark = (c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                            == android.content.res.Configuration.UI_MODE_NIGHT_YES;
                    um.setNightMode(dark ? android.app.UiModeManager.MODE_NIGHT_NO : android.app.UiModeManager.MODE_NIGHT_YES);
                    break;
                }
                case 7:
                    Settings.System.putInt(c.getContentResolver(), Settings.System.ACCELEROMETER_ROTATION,
                            Settings.System.getInt(c.getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 0) != 0 ? 0 : 1);
                    break;
                case 8: {
                    android.os.PowerManager pm = c.getSystemService(android.os.PowerManager.class);
                    pm.getClass().getMethod("setPowerSaveModeEnabled", boolean.class).invoke(pm, !pm.isPowerSaveMode());
                    break;
                }
                case 9: // switching the hotspot needs a privileged app: Android's page does it
                    launch(new Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings"));
                    break;
                case 10: {
                    boolean on = Settings.Global.getInt(c.getContentResolver(), "mobile_data", 1) != 0;
                    try {
                        android.telephony.TelephonyManager tm = c.getSystemService(android.telephony.TelephonyManager.class);
                        tm.getClass().getMethod("setDataEnabled", boolean.class).invoke(tm, !on);
                    } catch (Exception e) {
                        launch(new Intent(Settings.ACTION_DATA_ROAMING_SETTINGS));
                    }
                    break;
                }
                case 11: {
                    android.nfc.NfcAdapter nfc = android.nfc.NfcAdapter.getDefaultAdapter(c);
                    if (nfc == null) break;
                    try {
                        nfc.getClass().getMethod(nfc.isEnabled() ? "disable" : "enable").invoke(nfc);
                    } catch (Exception e) {
                        launch(new Intent(Settings.ACTION_NFC_SETTINGS));
                    }
                    break;
                }
                case 12: { // screen recording lives in the Recorder app: open it there
                    Intent rec = c.getPackageManager().getLaunchIntentForPackage("org.lineageos.recorder");
                    if (rec != null) launch(rec); else tiles[12].flash(L.t("Brak", "None"));
                    break;
                }
                case 13: {
                    AudioManager am = c.getSystemService(AudioManager.class);
                    int m = am.getRingerMode();
                    am.setRingerMode(m == AudioManager.RINGER_MODE_NORMAL ? AudioManager.RINGER_MODE_VIBRATE
                            : m == AudioManager.RINGER_MODE_VIBRATE ? AudioManager.RINGER_MODE_SILENT
                            : AudioManager.RINGER_MODE_NORMAL);
                    break;
                }
            }
        } catch (Exception e) {
            android.util.Log.w("ZetaDrop", "Quick setting " + i + " failed", e);
        }
        refresh();
        handler.postDelayed(this::refresh, 500);
        handler.postDelayed(this::refresh, 1500);
    }

    // ---------------------------------------------------------- settings

    private float brightness() {
        int b = Settings.System.getInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
        return (float) Math.sqrt(b / 255f);
    }

    private void setBrightness(float v) {
        try {
            Settings.System.putInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            Settings.System.putInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS,
                    Math.max(1, Math.round(v * v * 255)));
        } catch (SecurityException e) {
            android.util.Log.w("ZetaDrop", "No brightness access", e);
        }
    }

    // ------------------------------------------------------ music and notifications

    private final java.util.HashSet<String> openGroups = new java.util.HashSet<>();
    private android.media.session.MediaController music;
    private View musicFill;
    private ImageView playBtn;
    private int shownNotes;
    private final Runnable progressTick = new Runnable() {
        @Override public void run() {
            updateProgress();
            if (showing && music != null) handler.postDelayed(this, 1000);
        }
    };

    /** A notification came or went while the panel is open. */
    void refreshNotes() {
        if (showing && notes != null) fillNotifications();
    }

    private TextView chip(String label, Runnable r) {
        TextView t = text(label, 13, GOLD, semi);
        t.setPadding(px(12), px(8), px(12), px(8));
        t.setBackground(round(0x1FFFFFFF, 14));
        t.setOnClickListener(v -> r.run());
        return t;
    }

    private void fillNotifications() {
        notes.removeAllViews();
        handler.removeCallbacks(progressTick);
        shownNotes = 0;
        View m = musicCard();
        if (m != null) {
            notes.addView(m);
            handler.postDelayed(progressTick, 1000);
        }
        KeyguardManager km = c.getSystemService(KeyguardManager.class);
        final NotifListener l = NotifListener.instance;
        if (l == null || (km != null && km.isKeyguardLocked())) return;
        StatusBarNotification[] all;
        try { all = l.getActiveNotifications(); } catch (RuntimeException e) { return; }
        if (all == null) return;
        // newest first, grouped the way the apps grouped them
        java.util.LinkedHashMap<String, java.util.List<StatusBarNotification>> groups = new java.util.LinkedHashMap<>();
        final java.util.List<String> keys = new java.util.ArrayList<>();
        for (int i = all.length - 1; i >= 0; i--) {
            StatusBarNotification sbn = all[i];
            Notification n = sbn.getNotification();
            if (!sbn.isClearable() || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
            if (n.extras.getCharSequence(Notification.EXTRA_TITLE) == null
                    && n.extras.getCharSequence(Notification.EXTRA_TEXT) == null) continue;
            String g = sbn.getGroupKey();
            java.util.List<StatusBarNotification> list = groups.get(g);
            if (list == null) groups.put(g, list = new java.util.ArrayList<>());
            list.add(sbn);
            keys.add(sbn.getKey());
        }
        shownNotes = keys.size();
        if (keys.isEmpty()) return;
        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(L.t("Powiadomienia", "Notifications"), 13, GRAY, semi);
        head.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(chip(L.t("Wyczyść wszystko", "Clear all"), () -> {
            try { l.cancelNotifications(keys.toArray(new String[0])); } catch (RuntimeException ignored) { }
            notes.postDelayed(this::refreshNotes, 250);
        }));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = px(8);
        notes.addView(head, hlp);
        for (java.util.Map.Entry<String, java.util.List<StatusBarNotification>> e : groups.entrySet()) {
            final java.util.List<StatusBarNotification> g = e.getValue();
            final String gk = e.getKey();
            notes.addView(card(g.get(0), l));
            if (g.size() > 1) {
                final boolean open = openGroups.contains(gk);
                if (open) for (int i = 1; i < g.size(); i++) notes.addView(card(g.get(i), l));
                TextView more = chip(open ? L.t("Zwiń", "Collapse") : L.t("Jeszcze ", "More: ") + (g.size() - 1), () -> {
                    if (!openGroups.remove(gk)) openGroups.add(gk);
                    fillNotifications();
                });
                LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                mlp.bottomMargin = px(8);
                mlp.gravity = Gravity.CENTER_HORIZONTAL;
                notes.addView(more, mlp);
            }
        }
    }

    /**
     * One notification: swipe it sideways to dismiss it, tap to open it, hold for snooze and
     * the app's channel settings. Its action buttons work, and a reply action opens a text box.
     */
    private View card(final StatusBarNotification sbn, final NotifListener l) {
        final Notification n = sbn.getNotification();
        final LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Glass.panel(0xD90B0B0E, px(24)));
        box.setPadding(px(14), px(12), px(14), px(12));
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout tile = new FrameLayout(c);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {G1, G2});
        g.setCornerRadius(px(12));
        tile.setBackground(g);
        ImageView ic = new ImageView(c);
        try {
            Drawable d = n.getSmallIcon().loadDrawable(c.createPackageContext(sbn.getPackageName(), 0));
            if (d != null) { d.mutate().setTint(INK); ic.setImageDrawable(d); }
        } catch (Exception ignored) { }
        tile.addView(ic, new FrameLayout.LayoutParams(px(20), px(20), Gravity.CENTER));
        r.addView(tile, new LinearLayout.LayoutParams(px(38), px(38)));
        LinearLayout tx = new LinearLayout(c);
        tx.setOrientation(LinearLayout.VERTICAL);
        String app = sbn.getPackageName();
        try {
            app = c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(app, 0)).toString();
        } catch (Exception ignored) { }
        CharSequence title = n.extras.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence txt = n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
        if (txt == null) txt = n.extras.getCharSequence(Notification.EXTRA_TEXT);
        tx.addView(text(app + " · " + DateFormat.format("HH:mm", sbn.getPostTime()), 12, GRAY, medium));
        if (title != null) { TextView t = text(title.toString(), 15, Color.WHITE, semi); t.setPadding(0, px(3), 0, 0); tx.addView(t); }
        if (txt != null) {
            TextView t = text(txt.toString(), 14, 0xFFC7C7CC, body);
            t.setSingleLine(false);
            t.setMaxLines(3);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setPadding(0, px(2), 0, 0);
            tx.addView(t);
        }
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tl.leftMargin = px(12);
        r.addView(tx, tl);
        box.addView(r);

        // what the notification itself offers: its buttons, and a reply box
        final LinearLayout reply = new LinearLayout(c);
        reply.setVisibility(View.GONE);
        final android.widget.EditText input = new android.widget.EditText(c);
        input.setHint(L.t("Odpowiedz…", "Reply…"));
        input.setHintTextColor(GRAY);
        input.setTextColor(Color.WHITE);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        input.setSingleLine(true);
        input.setBackground(round(0x1FFFFFFF, 14));
        input.setPadding(px(12), px(8), px(12), px(8));
        reply.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final Notification.Action[] replyAction = new Notification.Action[1];
        TextView send = chip(L.t("Wyślij", "Send"), () -> {
            Notification.Action a = replyAction[0];
            if (a == null || input.getText().length() == 0) return;
            android.os.Bundle res = new android.os.Bundle();
            android.app.RemoteInput[] ris = a.getRemoteInputs();
            res.putCharSequence(ris[0].getResultKey(), input.getText().toString());
            Intent fill = new Intent();
            android.app.RemoteInput.addResultsToIntent(ris, fill, res);
            try { a.actionIntent.send(c, 0, fill); } catch (PendingIntent.CanceledException ignored) { }
            input.setText("");
            reply.setVisibility(View.GONE);
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = px(8);
        reply.addView(send, slp);
        if (n.actions != null && n.actions.length > 0) {
            LinearLayout acts = new LinearLayout(c);
            for (final Notification.Action a : n.actions) {
                if (a.actionIntent == null || a.title == null) continue;
                final boolean canReply = a.getRemoteInputs() != null && a.getRemoteInputs().length > 0;
                TextView ch = chip(a.title.toString(), () -> {
                    if (canReply) {
                        replyAction[0] = a;
                        reply.setVisibility(reply.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
                        if (reply.getVisibility() == View.VISIBLE) input.requestFocus();
                    } else {
                        try { a.actionIntent.send(); } catch (PendingIntent.CanceledException ignored) { }
                    }
                });
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.rightMargin = px(8);
                acts.addView(ch, clp);
            }
            if (acts.getChildCount() > 0) {
                LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                alp.topMargin = px(10);
                box.addView(acts, alp);
            }
        }
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = px(8);
        box.addView(reply, rlp);

        // hold: snooze and the channel's settings
        final LinearLayout menu = new LinearLayout(c);
        menu.setVisibility(View.GONE);
        menu.addView(chip(L.t("Odłóż 1 godz.", "Snooze 1 h"), () -> {
            try { l.snoozeNotification(sbn.getKey(), 3600000L); } catch (RuntimeException ignored) { }
            notes.postDelayed(this::refreshNotes, 250);
        }));
        TextView chan = chip(L.t("Ustawienia kanału", "Channel settings"), () -> {
            Intent i = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, sbn.getPackageName());
            if (n.getChannelId() != null) i.putExtra(Settings.EXTRA_CHANNEL_ID, n.getChannelId());
            launch(i);
        });
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ml.leftMargin = px(8);
        menu.addView(chan, ml);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = px(8);
        box.addView(menu, mlp);

        final PendingIntent pi = n.contentIntent;
        swipe(r, box, () -> {
            try { l.cancelNotification(sbn.getKey()); } catch (RuntimeException ignored) { }
            ViewGroup p = (ViewGroup) box.getParent();
            if (p != null) p.removeView(box);
        }, () -> {
            if (pi != null) try { pi.send(); } catch (PendingIntent.CanceledException ignored) { }
            hide();
        }, () -> menu.setVisibility(menu.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(8);
        box.setLayoutParams(lp);
        return box;
    }

    /** Touch on {@code card}: a sideways swipe moves {@code moving} away and calls dismiss; a tap or a hold call theirs. */
    private void swipe(final View card, final View moving, final Runnable dismiss, final Runnable tap, final Runnable hold) {
        final int slop = android.view.ViewConfiguration.get(c).getScaledTouchSlop();
        final float[] st = new float[2];
        final boolean[] swiping = {false}, held = {false};
        final Runnable holdRun = () -> {
            held[0] = true;
            card.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
            hold.run();
        };
        card.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    st[0] = e.getRawX();
                    st[1] = e.getRawY();
                    swiping[0] = false;
                    held[0] = false;
                    handler.postDelayed(holdRun, 450);
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - st[0], dy = e.getRawY() - st[1];
                    if (!swiping[0] && !held[0] && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy)) {
                        swiping[0] = true;
                        handler.removeCallbacks(holdRun);
                        if (v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(true);
                    } else if (!swiping[0] && Math.abs(dy) > slop) {
                        handler.removeCallbacks(holdRun);
                    }
                    if (swiping[0]) {
                        moving.setTranslationX(dx);
                        moving.setAlpha(1f - Math.min(1f, Math.abs(dx) / (moving.getWidth() * 0.9f)));
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    handler.removeCallbacks(holdRun);
                    boolean up = e.getActionMasked() == MotionEvent.ACTION_UP;
                    float dx = moving.getTranslationX();
                    if (swiping[0]) {
                        if (up && Math.abs(dx) > moving.getWidth() * 0.4f) {
                            moving.animate().translationX(Math.signum(dx) * moving.getWidth()).alpha(0f)
                                    .setDuration(160).withEndAction(dismiss).start();
                        } else {
                            moving.animate().translationX(0).alpha(1f).setDuration(220).start();
                        }
                    } else if (up && !held[0]) {
                        tap.run();
                    }
                    return true;
                }
                default:
                    return true;
            }
        });
    }

    /** The player card: cover, title, previous / play / next and a progress line. Null when nothing plays. */
    private View musicCard() {
        music = null;
        try {
            android.media.session.MediaSessionManager msm = c.getSystemService(android.media.session.MediaSessionManager.class);
            for (android.media.session.MediaController mc : msm.getActiveSessions(
                    new android.content.ComponentName(c, NotifListener.class))) {
                android.media.MediaMetadata md = mc.getMetadata();
                if (md == null || md.getString(android.media.MediaMetadata.METADATA_KEY_TITLE) == null) continue;
                android.media.session.PlaybackState ps = mc.getPlaybackState();
                boolean playing = ps != null && ps.getState() == android.media.session.PlaybackState.STATE_PLAYING;
                if (music == null || playing) music = mc;
                if (playing) break;
            }
        } catch (RuntimeException e) {
            return null;
        }
        if (music == null) return null;
        android.media.MediaMetadata md = music.getMetadata();
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Glass.panel(0xD90B0B0E, px(24)));
        box.setPadding(px(14), px(12), px(14), px(12));
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView art = new ImageView(c);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.setBackground(round(0x1FFFFFFF, 12));
        art.setClipToOutline(true);
        Bitmap cover = md.getBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (cover == null) cover = md.getBitmap(android.media.MediaMetadata.METADATA_KEY_ART);
        if (cover != null) art.setImageBitmap(cover);
        else { art.setImageDrawable(c.getDrawable(R.drawable.g_music).mutate()); art.getDrawable().setTint(GOLD); art.setScaleType(ImageView.ScaleType.CENTER); }
        art.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), px(12)); }
        });
        row.addView(art, new LinearLayout.LayoutParams(px(54), px(54)));
        LinearLayout tx = new LinearLayout(c);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.addView(text(md.getString(android.media.MediaMetadata.METADATA_KEY_TITLE), 15, Color.WHITE, semi));
        String artist = md.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST);
        if (artist != null) { TextView a = text(artist, 13, GRAY, body); a.setPadding(0, px(3), 0, 0); tx.addView(a); }
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tl.leftMargin = px(12);
        row.addView(tx, tl);
        final android.media.session.MediaController mc = music;
        row.addView(transport(R.drawable.g_prev, () -> mc.getTransportControls().skipToPrevious()));
        playBtn = transport(R.drawable.g_play, () -> {
            android.media.session.PlaybackState ps = mc.getPlaybackState();
            if (ps != null && ps.getState() == android.media.session.PlaybackState.STATE_PLAYING) mc.getTransportControls().pause();
            else mc.getTransportControls().play();
            handler.postDelayed(this::updateProgress, 250);
        });
        row.addView(playBtn);
        row.addView(transport(R.drawable.g_next, () -> mc.getTransportControls().skipToNext()));
        box.addView(row);
        FrameLayout track = new FrameLayout(c);
        track.setBackground(round(0x26FFFFFF, 2));
        musicFill = new View(c);
        musicFill.setBackground(round(GOLD, 2));
        musicFill.setPivotX(0);
        musicFill.setScaleX(0f);
        track.addView(musicFill, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(4));
        plp.topMargin = px(12);
        box.addView(track, plp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(10);
        box.setLayoutParams(lp);
        updateProgress();
        return box;
    }

    private ImageView transport(int res, final Runnable r) {
        ImageView v = glyph(res, Color.WHITE);
        v.setPadding(px(8), px(8), px(8), px(8));
        v.setOnClickListener(x -> {
            try { r.run(); } catch (RuntimeException ignored) { }
            x.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
        });
        v.setLayoutParams(new LinearLayout.LayoutParams(px(42), px(42)));
        return v;
    }

    /** Progress line and the play / pause glyph, from the player's own state. */
    private void updateProgress() {
        if (music == null || musicFill == null) return;
        android.media.session.PlaybackState ps = music.getPlaybackState();
        android.media.MediaMetadata md = music.getMetadata();
        boolean playing = ps != null && ps.getState() == android.media.session.PlaybackState.STATE_PLAYING;
        if (playBtn != null) {
            Drawable d = c.getDrawable(playing ? R.drawable.g_pause : R.drawable.g_play).mutate();
            d.setTint(Color.WHITE);
            playBtn.setImageDrawable(d);
        }
        long dur = md == null ? 0 : md.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION);
        if (ps == null || dur <= 0) { musicFill.setScaleX(0f); return; }
        long pos = ps.getPosition();
        if (playing) pos += (long) ((android.os.SystemClock.elapsedRealtime() - ps.getLastPositionUpdateTime()) * ps.getPlaybackSpeed());
        musicFill.setScaleX(Math.max(0f, Math.min(1f, pos / (float) dur)));
    }
}
