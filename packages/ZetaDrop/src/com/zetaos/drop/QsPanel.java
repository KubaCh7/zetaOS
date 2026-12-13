package com.zetaos.drop;

import android.app.KeyguardManager;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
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
    private final Tile[] tiles = new Tile[6];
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
        String[] names = {"wifi", "bluetooth", "torch", "dnd", "airplane", "location"};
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

        // six tiles
        LinearLayout grid = new LinearLayout(c);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.topMargin = px(18);
        panel.addView(grid, glp);
        String[] names = {"Wi-Fi", "Bluetooth", L.t("Latarka", "Torch"), L.t("Nie przeszk.", "Do not disturb"),
                L.t("Samolot", "Airplane"), L.t("Lokalizacja", "Location")};
        int[] icons = {R.drawable.g_wifi, R.drawable.g_bt, R.drawable.g_flash, R.drawable.g_moon,
                R.drawable.g_plane, R.drawable.g_location};
        String[] pages = {Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_BLUETOOTH_SETTINGS, null,
                "android.settings.ZEN_MODE_SETTINGS", Settings.ACTION_AIRPLANE_MODE_SETTINGS,
                Settings.ACTION_LOCATION_SOURCE_SETTINGS};
        for (int row = 0; row < 2; row++) {
            LinearLayout line = new LinearLayout(c);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(86));
            if (row > 0) llp.topMargin = px(10);
            grid.addView(line, llp);
            for (int k = 0; k < 3; k++) {
                int i = row * 3 + k;
                Tile t = new Tile(names[i], icons[i]);
                tiles[i] = t;
                LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                if (k > 0) tl.leftMargin = px(10);
                line.addView(t.view, tl);
                final int idx = i;
                t.view.setOnClickListener(v -> { toggle(idx); v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); });
                if (pages[i] != null) {
                    final String page = pages[i];
                    t.view.setOnLongClickListener(v -> { launch(new Intent(page)); return true; });
                }
            }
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
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.leftMargin = nlp.rightMargin = px(14);
        nlp.topMargin = px(12);
        col.addView(notes, nlp);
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
        final Glass.TileBg bg = new Glass.TileBg(px(24));
        boolean on;
        private boolean painted;

        Tile(String n, int res) {
            iconRes = res;
            view = new LinearLayout(c);
            view.setOrientation(LinearLayout.VERTICAL);
            view.setPadding(px(14), px(13), px(10), px(10));
            icon = glyph(res, GOLD);
            view.addView(icon, new LinearLayout.LayoutParams(px(24), px(24)));
            view.addView(new View(c), new LinearLayout.LayoutParams(1, 0, 1f));
            name = text(n, 14, Color.WHITE, semi);
            view.addView(name);
            sub = text("", 12, GRAY, body);
            sub.setPadding(0, px(3), 0, 0);
            view.addView(sub);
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
        }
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
            tiles[i].set(tiles[i].on, L.t("Odblokuj telefon", "Unlock first"));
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

    // ------------------------------------------------------ notifications

    private void fillNotifications() {
        notes.removeAllViews();
        KeyguardManager km = c.getSystemService(KeyguardManager.class);
        NotifListener l = NotifListener.instance;
        if (l == null || (km != null && km.isKeyguardLocked())) return;
        StatusBarNotification[] all;
        try { all = l.getActiveNotifications(); } catch (RuntimeException e) { return; }
        if (all == null) return;
        int shown = 0;
        for (int i = all.length - 1; i >= 0 && shown < 3; i--) {
            StatusBarNotification sbn = all[i];
            Notification n = sbn.getNotification();
            if (!sbn.isClearable() || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;
            CharSequence title = n.extras.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence txt = n.extras.getCharSequence(Notification.EXTRA_TEXT);
            if (title == null && txt == null) continue;
            notes.addView(card(sbn, title, txt));
            shown++;
        }
    }

    private View card(StatusBarNotification sbn, CharSequence title, CharSequence txt) {
        LinearLayout r = new LinearLayout(c);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setBackground(Glass.panel(0xD90B0B0E, px(24)));
        r.setPadding(px(14), px(12), px(14), px(12));
        FrameLayout tile = new FrameLayout(c);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {G1, G2});
        g.setCornerRadius(px(12));
        tile.setBackground(g);
        ImageView ic = new ImageView(c);
        try {
            Drawable d = sbn.getNotification().getSmallIcon().loadDrawable(c.createPackageContext(sbn.getPackageName(), 0));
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
        tx.addView(text(app + " · " + DateFormat.format("HH:mm", sbn.getPostTime()), 12, GRAY, medium));
        if (title != null) { TextView t = text(title.toString(), 15, Color.WHITE, semi); t.setPadding(0, px(3), 0, 0); tx.addView(t); }
        if (txt != null) { TextView t = text(txt.toString(), 14, 0xFFC7C7CC, body); t.setPadding(0, px(2), 0, 0); tx.addView(t); }
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tl.leftMargin = px(12);
        r.addView(tx, tl);
        PendingIntent pi = sbn.getNotification().contentIntent;
        r.setOnClickListener(v -> {
            if (pi != null) try { pi.send(); } catch (PendingIntent.CanceledException ignored) { }
            hide();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(8);
        r.setLayoutParams(lp);
        return r;
    }
}
