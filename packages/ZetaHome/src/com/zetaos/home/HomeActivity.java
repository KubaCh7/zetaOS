package com.zetaos.home;

import android.Manifest;
import android.app.Activity;
import android.content.ComponentName;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.IntentFilter;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.lang.ref.WeakReference;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** zetaOS home screen, laid out 1:1 after the "Ekran główny" mockup. */
public class HomeActivity extends Activity {

    private static final Locale PL = new Locale("pl", "PL");
    private static final int REQ_CALENDAR = 1;

    /** One mockup icon and the apps that can stand behind it. */
    private static final class Slot {
        final String id, name;
        final int glyph;
        final String[] packages;
        final Intent fallback;

        Slot(String id, String name, int glyph, Intent fallback, String... packages) {
            this.id = id; this.name = name; this.glyph = glyph; this.fallback = fallback; this.packages = packages;
        }
    }

    FrameLayout root;
    LinearLayout home;
    Pager pager;
    private LinearLayout dots;
    /** What is where: first page, other pages, dock, folders. */
    HomeLayout layout;
    private final java.util.LinkedHashMap<String, Slot> slotById = new java.util.LinkedHashMap<>();
    private GridLayout firstGrid;
    LinearLayout dockBar;
    FrameLayout folderScrim;           // the open folder card, if any
    private View menuCell;             // the icon whose menu is open: moving the finger drags it
    private boolean dragging;
    int dragStarts;  // how many times an icon asked the system for a drag (for the tests)
    int dragRefused; // how many of those the system refused
    /** Edit mode, as on iPhone: icons wiggle and follow the finger at once, taps open nothing. */
    boolean editing;
    private View doneChip;
    private final List<android.animation.Animator> wiggles = new ArrayList<>();
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    LinearLayout card;
    FrameLayout drawer;
    LinearLayout sheet, bestHit;
    private TextView bestLabel, bestName;
    private ImageView bestIcon;
    private GridView drawerGrid;
    private EditText search;
    private GestureDetector gestures, closeGesture;
    LinearLayout homePill;
    GlassMenu menu;
    private float downX, downY;       // where the finger last went down, for the menu
    private int insetTop, insetBottom;
    private boolean drawerOpen, resumed;
    private boolean wasStopped;  // the home screen was in the background since it last resumed
    private boolean menuWasOpen; // a menu was open when the home screen was paused
    private List<Event> cachedEvents = new ArrayList<>();
    private String cachedEventsKey; // null: today's events have not been read yet
    /** One worker for everything slow: the app list and the calendar. */
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private static WeakReference<HomeActivity> current = new WeakReference<>(null);

    /** The running home screen, if there is one. */
    static HomeActivity current() { return current.get(); }

    /** What a home icon stands for; kept as the tag of its cell. */
    private static final class CellInfo {
        final int page, index;  // page: HomeLayout.DOCK, 0 for the first page, 1.. for the others
        final String component; // a pinned app, or null for a slot or a folder
        final String[] packages;
        boolean isFolder;

        CellInfo(int page, int index, String component, String... packages) {
            this.page = page; this.index = index; this.component = component; this.packages = packages;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.readAccent(this);
        Ui.init(this);
        DropIcon.setStyle(getSharedPreferences("home", MODE_PRIVATE).getString("icons", "gold"));
        loadGlass(false);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);

        root = new FrameLayout(this);
        slots();
        loadLayout();
        // Figma: the home screen is the wallpaper itself, nothing painted over it.
        home = buildHome();
        root.addView(home, match());
        drawer = buildDrawer();
        drawer.setVisibility(View.INVISIBLE); // laid out now, so the first open is smooth
        root.addView(drawer, match());
        setContentView(root);
        current = new WeakReference<>(this);
        GestureContract.take(getIntent(), getPackageName()); // a cold start has no icon to land on yet
        root.setOnDragListener(this::onDrag);
        FirstBoot.claimHome(this); // until it has worked once; a later choice of the user is kept

        IntentFilter pf = new IntentFilter();
        pf.addAction(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addDataScheme("package");
        registerReceiver(packages, pf);
        registerReceiver(wallpaper, new IntentFilter(Intent.ACTION_WALLPAPER_CHANGED));
        loadAppsAsync(); // ready before the first swipe up

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = Math.max(Ui.u(54), insets.getSystemWindowInsetTop() + Ui.u(14));
            int bottom = insets.getSystemWindowInsetBottom();
            insetTop = insets.getSystemWindowInsetTop();
            insetBottom = bottom;
            // Side padding lives inside each page, so pages are not cut off while swiping.
            home.setPadding(0, top + Ui.u(16), 0, bottom + Ui.u(18));
            FrameLayout.LayoutParams sl = (FrameLayout.LayoutParams) sheet.getLayoutParams();
            sl.topMargin = top - Ui.u(10);
            sheet.setLayoutParams(sl);
            sheet.setPadding(Ui.u(20), Ui.u(12), Ui.u(20), bottom);
            root.post(() -> invalidateAll(root)); // the glass panels moved
            return insets.consumeSystemWindowInsets();
        });

        // Same move back: swipe down closes the drawer, like swiping up opened it.
        closeGesture = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                boolean down = vy > 1000 && Math.abs(vy) > Math.abs(vx) * 1.3f;
                // From the handle or the search row; lower down only when the list is at its top.
                boolean fromTop = a != null && a.getY() < sheet.getTop() + Ui.u(70);
                if (down && (listAtTop() || fromTop)) {
                    closeDrawer();
                    return true;
                }
                return false;
            }
        });

        gestures = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                if (!drawerOpen && vy < -1200 && Math.abs(vy) > Math.abs(vx)) {
                    openDrawer(false);
                    return true;
                }
                return false;
            }
        });
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = ev.getX();
            downY = ev.getY();
        }
        // A swipe on the open menu must not open or close the drawer underneath.
        if (menu != null && menu.showing()) return super.dispatchTouchEvent(ev);
        boolean took = (drawerOpen ? closeGesture : gestures).onTouchEvent(ev);
        if (took && ev.getActionMasked() == MotionEvent.ACTION_UP) {
            // The fling opened or closed the drawer: do not also click what is under the finger.
            MotionEvent cancel = MotionEvent.obtain(ev);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(cancel);
            cancel.recycle();
            return true;
        }
        return super.dispatchTouchEvent(ev);
    }

    /** Typing with the drawer open goes to the search field (hardware keys, adb input). */
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (drawerOpen && !search.hasFocus() && e.getAction() == KeyEvent.ACTION_DOWN
                && (e.isPrintingKey() || e.getKeyCode() == KeyEvent.KEYCODE_DEL)) {
            search.requestFocus();
        }
        return super.dispatchKeyEvent(e);
    }

    /** True when the app list is scrolled all the way up. */
    private boolean listAtTop() {
        if (drawerGrid.getFirstVisiblePosition() > 0) return false;
        View first = drawerGrid.getChildAt(0);
        return first == null || first.getTop() >= drawerGrid.getPaddingTop();
    }

    private static final android.view.animation.Interpolator EASE =
            new android.view.animation.PathInterpolator(0.2f, 0.9f, 0.1f, 1f);
    private static final android.view.animation.Interpolator LEAVE =
            new android.view.animation.AccelerateInterpolator(1.5f);
    private boolean launched;
    private View launchedFrom;
    private int contractCount;
    private String lastContract = "";

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        wasStopped = false;
        menuWasOpen = false;
        refreshCard();
        if (launched && !drawerOpen) {
            // Back from an app with no system animation into the icon (Back, Home button):
            // the icon it was opened from gives a small bounce.
            View from = launchedFrom;
            if (from != null && from.isShown()) bounce(iconOf(from));
        }
        launched = false;
        launchedFrom = null;
    }

    @Override
    protected void onPause() {
        resumed = false;
        menuWasOpen = menu != null && menu.showing(); // Home is delivered after this: it then only closes the menu
        closeMenu(false);
        super.onPause();
    }

    @Override
    protected void onStop() {
        wasStopped = true;
        super.onStop();
    }

    /** The icon inside a home cell (the cell itself when it has none). */
    private static View iconOf(View cell) {
        if (cell instanceof ViewGroup && ((ViewGroup) cell).getChildCount() > 0
                && ((ViewGroup) cell).getChildAt(0) instanceof ImageView) {
            return ((ViewGroup) cell).getChildAt(0);
        }
        return cell;
    }

    private static void bounce(View icon) {
        icon.animate().cancel();
        icon.setScaleX(0.86f);
        icon.setScaleY(0.86f);
        icon.animate().scaleX(1f).scaleY(1f).setDuration(260)
                .setInterpolator(new android.view.animation.OvershootInterpolator(3f)).start();
    }

    /**
     * Quickstep is closing an app with the swipe-up gesture and asks where its window
     * should land. All of this runs before onResume and in one go, because Quickstep aims
     * its animation as soon as the answer arrives; the home screen must already be in its
     * final state, with no animation of its own.
     */
    private void onContract(GestureContract gc) {
        View from = launchedFrom;
        launched = false;
        launchedFrom = null;
        closeMenu(false);
        closeFolder(false);
        closeDrawerNow();
        // Icons rebuilt while the home screen was in the background (an app was installed
        // or updated) have no place yet: Android lays out only what is visible.
        if (root.isLayoutRequested()) layoutNow();
        String pkg = gc.component.getPackageName();
        View cell = null;
        String kind = "none";
        if (android.os.Process.myUserHandle().equals(gc.user)) {
            if (from != null && from.isAttachedToWindow() && from.getTag() instanceof CellInfo
                    && stands((CellInfo) from.getTag(), pkg)) {
                cell = from; // the icon the app was opened from
                kind = "from";
            } else {
                List<View> cells = new ArrayList<>();
                List<TargetResolver.Entry> entries = new ArrayList<>();
                collectCells(pager, cells, entries);
                int hit = TargetResolver.find(entries, pager.page(), pkg, gc.component.flattenToString());
                if (hit >= 0) {
                    cell = cells.get(hit);
                    kind = entries.get(hit).component == null ? "slot" : "page";
                }
            }
        }
        RectF rect = null;
        int page = pager.page();
        if (cell != null) {
            int at = ((CellInfo) cell.getTag()).page;
            if (at >= 0) page = at; // an icon in the dock is on every page
            if (page != pager.page()) pager.goTo(page, false);
            if (iconOf(cell).getWidth() == 0) layoutNow();
            rect = restRect(iconOf(cell));
        }
        if (rect == null) {
            // No icon for this app on the home screen: land on the search pill.
            RectF pill = homePill == null ? null : restRect(homePill);
            if (pill != null) {
                float half = Ui.uf(64) / 2f;
                rect = new RectF(pill.centerX() - half, pill.centerY() - half,
                        pill.centerX() + half, pill.centerY() + half);
                kind = "fallback";
            }
        }
        boolean sent = rect != null && gc.send(rect, null);
        contractCount++;
        lastContract = "pkg=" + pkg + ";kind=" + kind + ";page=" + page
                + ";rect=" + (rect == null ? "none" : rectText(rect)) + ";sent=" + (sent ? 1 : 0);
    }

    /** Measures and places everything now, without waiting for the next frame. */
    private void layoutNow() {
        if (root.getWidth() == 0 || root.getHeight() == 0) return;
        root.measure(View.MeasureSpec.makeMeasureSpec(root.getWidth(), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(root.getHeight(), View.MeasureSpec.EXACTLY));
        root.layout(root.getLeft(), root.getTop(), root.getRight(), root.getBottom());
    }

    private static boolean stands(CellInfo c, String pkg) {
        if (c.component != null) return c.component.startsWith(pkg + "/");
        for (String p : c.packages) if (pkg.equals(p)) return true;
        return false;
    }

    private static void collectCells(View v, List<View> cells, List<TargetResolver.Entry> entries) {
        if (v.getTag() instanceof CellInfo) {
            CellInfo c = (CellInfo) v.getTag();
            cells.add(v);
            entries.add(new TargetResolver.Entry(c.page, c.index, c.component, c.packages));
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectCells(g.getChildAt(i), cells, entries);
        }
    }

    /** Where a view sits on the screen at rest: layout bounds, without scale or translation. */
    private RectF restRect(View v) {
        if (!v.isAttachedToWindow() || v.getWidth() == 0 || v.getHeight() == 0) return null;
        float x = 0, y = 0;
        View w = v;
        while (w != root) {
            x += w.getLeft();
            y += w.getTop();
            if (!(w.getParent() instanceof View)) return null;
            w = (View) w.getParent();
            x -= w.getScrollX();
            y -= w.getScrollY();
        }
        return new RectF(x, y, x + v.getWidth(), y + v.getHeight());
    }

    private static String rectText(RectF r) {
        return Math.round(r.left) + "," + Math.round(r.top) + "," + Math.round(r.right) + "," + Math.round(r.bottom);
    }

    private final android.content.BroadcastReceiver wallpaper = new android.content.BroadcastReceiver() {
        @Override public void onReceive(android.content.Context c, Intent i) { loadGlass(true); }
    };

    /** Blurs the wallpaper off the main thread, then repaints the glass. */
    private void loadGlass(boolean changed) {
        Glass.warm(this, changed, () -> { if (root != null && !isDestroyed()) invalidateAll(root); });
    }

    private static void invalidateAll(View v) {
        v.invalidate();
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) invalidateAll(g.getChildAt(i));
        }
    }

    /** How long a finger may rest on an icon whose menu is open before the icon comes along. */
    private static final int HOLD_TO_PICK_UP_MS = 450;

    /**
     * Icons sink a little under the finger and spring back. Picking an icon up works three ways,
     * like on iPhone and One UI: hold until the menu opens and move the finger; hold a moment
     * longer without moving; or, in edit mode, just touch and move.
     */
    private void pressable(View v) {
        final float[] down = new float[2];
        final int slop = android.view.ViewConfiguration.get(this).getScaledTouchSlop();
        final Runnable[] hold = new Runnable[1];
        final boolean[] tried = new boolean[1]; // one pick-up per touch, even if the system says no
        final boolean[] early = new boolean[1]; // the finger moved before the long press: a swipe, not a pick-up
        final int pressMs = android.view.ViewConfiguration.getLongPressTimeout();
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    tried[0] = false;
                    early[0] = false;
                    down[0] = e.getRawX();
                    down[1] = e.getRawY();
                    if (editing && view.getParent() != null) {
                        view.getParent().requestDisallowInterceptTouchEvent(true); // no page swipe from an icon
                    }
                    view.animate().scaleX(0.88f).scaleY(0.88f).setDuration(110)
                            .setInterpolator(EASE).start();
                    // The menu opens at the long press; resting the finger a bit longer picks the icon up.
                    hold[0] = () -> { if (menuCell == view && !dragging && !tried[0]) { tried[0] = true; startDrag(view); } };
                    ui.postDelayed(hold[0], android.view.ViewConfiguration.getLongPressTimeout() + HOLD_TO_PICK_UP_MS);
                    break;
                case MotionEvent.ACTION_MOVE:
                    boolean moved = Math.abs(e.getRawX() - down[0]) > slop || Math.abs(e.getRawY() - down[1]) > slop;
                    // Held still for the long press, then moved: that is a pick-up, even if the
                    // move came a moment before the menu had opened (fingers and adb are fast).
                    boolean held = !early[0] && e.getEventTime() - e.getDownTime() >= pressMs - 60;
                    if (moved && !held && menuCell != view && !editing) {
                        early[0] = true;
                        if (hold[0] != null) { ui.removeCallbacks(hold[0]); hold[0] = null; }
                    }
                    // The long press opened this icon's menu and the finger is still down:
                    // moving it picks the icon up. In edit mode moving is enough.
                    if (moved && !tried[0] && (menuCell == view || editing || held)) { tried[0] = true; startDrag(view); }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (hold[0] != null) { ui.removeCallbacks(hold[0]); hold[0] = null; }
                    view.animate().scaleX(1f).scaleY(1f).setDuration(320)
                            .setInterpolator(new android.view.animation.OvershootInterpolator(3f)).start();
                    if (editing) {
                        // A tap in edit mode opens nothing, except a folder.
                        if (e.getActionMasked() == MotionEvent.ACTION_UP && !dragging
                                && view.getTag() instanceof CellInfo && ((CellInfo) view.getTag()).isFolder) {
                            view.performClick();
                        }
                        return true;
                    }
                    break;
            }
            return editing; // in edit mode the icon's own click and long press stay quiet
        });
    }

    /** Edit mode on: icons wiggle, a "Gotowe" chip ends it (so do Back, Home and a tap on empty space). */
    void startEditing() {
        if (editing) return;
        closeMenu(false);
        closeFolder(false);
        editing = true;
        if (doneChip == null) {
            TextView t = Ui.text(this, L.t("Gotowe", "Done"), 15, Color.BLACK, Ui.semi());
            t.setGravity(Gravity.CENTER);
            GradientDrawable g = new GradientDrawable();
            g.setColor(Ui.ACCENT);
            g.setCornerRadius(Ui.uf(18));
            t.setBackground(g);
            t.setPadding(Ui.u(18), 0, Ui.u(18), 0);
            t.setOnClickListener(x -> stopEditing());
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.u(36),
                    Gravity.TOP | Gravity.END);
            lp.topMargin = insetTop + Ui.u(8);
            lp.rightMargin = Ui.u(20);
            root.addView(t, lp);
            doneChip = t;
        }
        doneChip.setVisibility(View.VISIBLE);
        rebuildPages(); // cells are built again with the wiggle
    }

    void stopEditing() {
        if (!editing) return;
        editing = false;
        if (doneChip != null) doneChip.setVisibility(View.GONE);
        rebuildPages();
    }

    /** The small iPhone-style wiggle, a little out of step from icon to icon. */
    private void wiggle(View cell, int i) {
        android.animation.ObjectAnimator a = android.animation.ObjectAnimator.ofFloat(cell, View.ROTATION, -1.6f, 1.6f);
        a.setDuration(130 + (i % 3) * 12);
        a.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        a.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        a.setStartDelay((i * 37) % 120);
        a.start();
        wiggles.add(a);
    }

    /**
     * The icon whose menu just opened can be picked up by moving the finger. Until the
     * finger lifts no parent may take the touch away: the pager would read a sideways
     * move as a page swipe and the icon would never see it.
     */
    private void holdForDrag(View cell) {
        menuCell = menu == null ? null : cell;
        if (menuCell != null && cell.getParent() != null) {
            cell.getParent().requestDisallowInterceptTouchEvent(true);
        }
    }

    private void closeMenu(boolean animate) {
        menuCell = null;
        if (menu == null) return;
        if (animate) menu.dismiss(); else menu.dismissNow();
        menu = null;
    }

    private void showMenu(RectF anchor, List<GlassMenu.Entry> entries) {
        closeMenu(false);
        if (anchor == null || root.getWidth() == 0) return;
        root.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        menu = GlassMenu.show(root, anchor, entries, insetTop, insetBottom, null);
    }

    /** Long press on an empty spot: icon look, wallpaper, drop settings. */
    private boolean homeMenu(View anchor) {
        if (editing) { stopEditing(); return true; }
        String[] looks = {"gold", "color", "glass"};
        String[] names = {L.t("Ikony: Złote", "Icons: Gold"), L.t("Ikony: Kolorowe", "Icons: Color"),
                L.t("Ikony: Szkło", "Icons: Glass")};
        String cur = DropIcon.styleName();
        List<GlassMenu.Entry> e = new ArrayList<>();
        for (int i = 0; i < looks.length; i++) {
            final String look = looks[i];
            e.add(new GlassMenu.Entry(names[i], () -> setIconStyle(look)).checked(look.equals(cur)));
        }
        e.add(GlassMenu.Entry.divider());
        e.add(new GlassMenu.Entry(L.t("Edytuj ekran główny", "Edit home screen"), this::startEditing));
        e.add(new GlassMenu.Entry(layout.dockOn ? L.t("Wyłącz dock", "Turn the dock off") : L.t("Włącz dock", "Turn the dock on"),
                () -> setDock(!layout.dockOn)));
        e.add(new GlassMenu.Entry(L.t("Tapeta", "Wallpaper"), () -> start(wallpaperIntent())));
        e.add(new GlassMenu.Entry(L.t("Ustawienia kropli", "Drop settings"),
                () -> start(new Intent().setClassName("com.zetaos.drop", "com.zetaos.drop.SettingsActivity"))));
        float d = Ui.uf(4);
        showMenu(new RectF(downX - d, downY - d, downX + d, downY + d), e);
        return true;
    }

    /** Long press on an app icon: its shortcuts, then what can be done with the icon and the app. */
    private boolean appMenu(View cell, final String pkg, final String component, boolean onHome) {
        List<GlassMenu.Entry> e = new ArrayList<>();
        if (onHome && cell.getTag() instanceof CellInfo && folderScrim == null) {
            final CellInfo ci = (CellInfo) cell.getTag();
            e.add(new GlassMenu.Entry(L.t("Edytuj ekran główny", "Edit home screen"), this::startEditing));
            e.add(new GlassMenu.Entry(L.t("Usuń z ekranu głównego", "Remove from home"),
                    () -> removeFromHome(ci.page, ci.index)));
        } else if (!onHome && component != null) {
            e.add(new GlassMenu.Entry(L.t("Dodaj do ekranu głównego", "Add to home screen"),
                    () -> addToHome(component)));
        }
        e.add(new GlassMenu.Entry(L.t("Informacje o aplikacji", "App info"), () -> appInfo(pkg)));
        if (!isSystemApp(pkg)) {
            e.add(new GlassMenu.Entry(L.t("Odinstaluj", "Uninstall"), () -> start(
                    new Intent(Intent.ACTION_DELETE, Uri.fromParts("package", pkg, null)))).destructive());
        }
        showMenu(restRect(iconOf(cell)), e);
        holdForDrag(onHome ? cell : null);
        addShortcuts(menu, pkg);
        return true;
    }

    private boolean isSystemApp(String pkg) {
        try {
            return (getPackageManager().getApplicationInfo(pkg, 0).flags
                    & android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0;
        } catch (PackageManager.NameNotFoundException e) {
            return true; // nothing to uninstall
        }
    }

    /** The app's own shortcuts (new message, new tab...) join the menu a moment after it opens. */
    private void addShortcuts(final GlassMenu m, final String pkg) {
        if (m == null) return;
        new Thread(() -> {
            final List<GlassMenu.Entry> out = new ArrayList<>();
            try {
                final android.content.pm.LauncherApps la = getSystemService(android.content.pm.LauncherApps.class);
                if (la == null || !la.hasShortcutHostPermission()) return;
                android.content.pm.LauncherApps.ShortcutQuery q = new android.content.pm.LauncherApps.ShortcutQuery()
                        .setPackage(pkg)
                        .setQueryFlags(android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC
                                | android.content.pm.LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST);
                List<android.content.pm.ShortcutInfo> found = la.getShortcuts(q, android.os.Process.myUserHandle());
                if (found == null) return;
                List<android.content.pm.ShortcutInfo> list = new ArrayList<>();
                for (android.content.pm.ShortcutInfo si : found) if (si.isEnabled()) list.add(si);
                Collections.sort(list, (a, b) -> a.isDeclaredInManifest() != b.isDeclaredInManifest()
                        ? (a.isDeclaredInManifest() ? -1 : 1) : Integer.compare(a.getRank(), b.getRank()));
                int dpi = getResources().getDisplayMetrics().densityDpi;
                for (int i = 0; i < Math.min(4, list.size()); i++) {
                    final android.content.pm.ShortcutInfo si = list.get(i);
                    CharSequence label = si.getShortLabel() != null ? si.getShortLabel() : si.getLongLabel();
                    if (label == null) continue;
                    out.add(new GlassMenu.Entry(label.toString(), () -> {
                        try {
                            la.startShortcut(si, null, null);
                        } catch (RuntimeException e) {
                            android.widget.Toast.makeText(this, L.t("Nie można otworzyć skrótu", "Cannot open the shortcut"),
                                    android.widget.Toast.LENGTH_SHORT).show();
                        }
                    }).icon(la.getShortcutIconDrawable(si, dpi)));
                }
            } catch (RuntimeException e) {
                return; // not the default home yet, or the user is locked: no shortcuts
            }
            if (!out.isEmpty()) runOnUiThread(() -> { if (m == menu && m.showing()) m.append(out); });
        }, "zeta-shortcuts").start();
    }

    /** Long press on one of the first-page icons: the app that stands behind it. */
    private boolean slotMenu(Slot s, View cell) {
        PackageManager pm = getPackageManager();
        for (String p : slotPackages(s)) {
            if (pm.getLaunchIntentForPackage(p) != null) return appMenu(cell, p, null, true);
        }
        // No app behind this icon on the phone: it can still be moved or removed.
        final CellInfo ci = (CellInfo) cell.getTag();
        List<GlassMenu.Entry> e = new ArrayList<>();
        e.add(new GlassMenu.Entry(L.t("Usuń z ekranu głównego", "Remove from home"),
                () -> removeFromHome(ci.page, ci.index)));
        showMenu(restRect(iconOf(cell)), e);
        holdForDrag(cell);
        return true;
    }

    /** zetaOS Tapety when it is installed, Android's own picker when it is not. */
    private Intent wallpaperIntent() {
        Intent walls = new Intent().setClassName("com.zetaos.walls", "com.zetaos.walls.WallsActivity");
        if (getPackageManager().resolveActivity(walls, 0) != null) return walls;
        return Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), L.t("Tapeta", "Wallpaper"));
    }

    private void setIconStyle(String look) {
        getSharedPreferences("home", MODE_PRIVATE).edit().putString("icons", look).apply();
        optionsChanged();
    }

    /** An option changed (menu, zetaOS Settings, tests): build the screen again with it. */
    void optionsChanged() { recreate(); }

    @Override
    protected void onDestroy() {
        if (current.get() == this) current = new WeakReference<>(null);
        io.shutdownNow();
        unregisterReceiver(packages);
        unregisterReceiver(wallpaper);
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Home pressed while already on the home screen, as opposed to coming back from an app.
        boolean alreadyHome = !wasStopped
                && (intent.getFlags() & Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT) == 0;
        GestureContract gc = GestureContract.take(intent, getPackageName());
        if (gc != null && !alreadyHome) {
            onContract(gc);
            return;
        }
        if (menuWasOpen || (menu != null && menu.showing())) { closeMenu(true); menuWasOpen = false; return; }
        if (folderScrim != null) { closeFolder(true); return; }
        if (editing) { stopEditing(); return; }
        if (alreadyHome && !drawerOpen) pager.goTo(0, true);
        closeDrawer();
    }

    @Override
    public void onBackPressed() {
        if (menu != null && menu.showing()) closeMenu(true);
        else if (folderScrim != null) closeFolder(true);
        else if (editing) stopEditing();
        else if (drawerOpen) closeDrawer(); // a home screen never finishes
        else if (pager.page() > 0) pager.goTo(0, true);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (code == REQ_CALENDAR) refreshCard();
    }

    /**
     * State for the test scripts, one zeta.key=value per line:
     *   adb shell dumpsys activity com.zetaos.home/.HomeActivity --zeta
     * No calendar texts and nothing personal in here.
     */
    @Override
    public void dump(String prefix, FileDescriptor fd, PrintWriter w, String[] args) {
        boolean only = args != null && args.length > 0 && "--zeta".equals(args[0]);
        if (!only) super.dump(prefix, fd, w, args);
        String version = "?";
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            version = pi.versionName + "/" + pi.getLongVersionCode();
        } catch (PackageManager.NameNotFoundException ignored) { }
        z(w, prefix, "version", version);
        z(w, prefix, "src", Ui.srcHash(this));
        z(w, prefix, "resumed", resumed);
        z(w, prefix, "focus", hasWindowFocus());
        z(w, prefix, "locale", Locale.getDefault().toLanguageTag());
        z(w, prefix, "icons", DropIcon.styleName());
        z(w, prefix, "glass.ready", Glass.ready());
        z(w, prefix, "home.visible", home.getVisibility() == View.VISIBLE);
        z(w, prefix, "home.alpha", home.getAlpha());
        z(w, prefix, "drawer.open", drawerOpen);
        z(w, prefix, "drawer.shown", adapter.getCount());
        z(w, prefix, "drawer.query", search.getText());
        z(w, prefix, "apps", allApps.size());
        z(w, prefix, "page", pager.page());
        z(w, prefix, "pages", pager.getChildCount());
        z(w, prefix, "dock.on", layout.dockOn);
        z(w, prefix, "dock.items", layout.dock.size());
        z(w, prefix, "folder.open", folderScrim != null);
        z(w, prefix, "edit", editing);
        z(w, prefix, "drag.starts", dragStarts);
        z(w, prefix, "drag.refused", dragRefused);
        z(w, prefix, "card.rect", rectOf(card));
        z(w, prefix, "pill.rect", rectOf(homePill));
        z(w, prefix, "sheet.rect", rectOf(sheet));
        z(w, prefix, "calendar.granted", checkSelfPermission(Manifest.permission.READ_CALENDAR)
                == PackageManager.PERMISSION_GRANTED);
        z(w, prefix, "contract.count", contractCount);
        z(w, prefix, "contract.last", lastContract);
        List<View> cells = new ArrayList<>();
        collectCells(pager, cells, new ArrayList<>());
        for (View cell : cells) {
            CellInfo c = (CellInfo) cell.getTag();
            if (c.page != pager.page() && c.page != HomeLayout.DOCK) continue;
            z(w, prefix, (c.page == HomeLayout.DOCK ? "dock." : "cell.") + c.index,
                    cell.getContentDescription() + "|" + rectOf(iconOf(cell)));
        }
    }

    private static void z(PrintWriter w, String prefix, String key, Object value) {
        w.println(prefix + "zeta." + key + "="
                + String.valueOf(value).replace('\n', ' ').replace('\r', ' '));
    }

    private String rectOf(View v) {
        RectF r = v == null ? null : restRect(v);
        return r == null ? "none" : rectText(r);
    }

    private static FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
    }

    // ------------------------------------------------------------------ home

    private LinearLayout buildHome() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        LinearLayout first = new LinearLayout(this);
        first.setOrientation(LinearLayout.VERTICAL);
        first.setPadding(Ui.u(24), 0, Ui.u(24), 0);
        first.setTag(Glass.PAGE);
        pager = new Pager(this);
        pager.addView(first);
        first.setOnLongClickListener(this::homeMenu);
        first.setOnClickListener(v -> stopEditing()); // a tap on empty space ends edit mode
        pager.setListener(p -> updateDots());
        col.addView(pager, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        // liquid glass: the blurred wallpaper under it, a dark film for the text, a lit rim
        card.setBackground(Glass.sampled(this, card, 0x59000000, Ui.uf(26)));
        card.setPadding(Ui.u(20), Ui.u(18), Ui.u(20), Ui.u(18));
        card.setOnClickListener(v -> launchSlot(CALENDAR, v));
        first.addView(card);

        firstGrid = new GridLayout(this);
        firstGrid.setColumnCount(4);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.topMargin = Ui.u(28);
        first.addView(firstGrid, glp);

        // Page dots, shown once there is more than one page.
        dots = new LinearLayout(this);
        dots.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dotsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(18));
        dotsLp.bottomMargin = Ui.u(6);
        col.addView(dots, dotsLp);

        // Dock: a glass bar for four favourites, switched on from the long-press menu.
        dockBar = new LinearLayout(this);
        dockBar.setGravity(Gravity.CENTER_VERTICAL);
        dockBar.setBackground(Glass.sampled(this, dockBar, 0x40000000, Ui.uf(30)));
        dockBar.setPadding(Ui.u(10), 0, Ui.u(10), 0);
        LinearLayout.LayoutParams dockLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(82));
        dockLp.leftMargin = dockLp.rightMargin = Ui.u(24);
        dockLp.bottomMargin = Ui.u(12);
        col.addView(dockBar, dockLp);
        rebuildPages();

        // Search pill, as in Figma: the drop's black, thin rim, accent magnifier.
        LinearLayout pill = homePill = new LinearLayout(this);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setBackground(Glass.sampled(this, pill, 0x4D000000, Ui.uf(22)));
        pill.setPadding(Ui.u(16), 0, Ui.u(16), 0);
        ImageView mag = new ImageView(this);
        mag.setImageResource(R.drawable.ic_search);
        mag.setColorFilter(Ui.ACCENT);
        pill.addView(mag, new LinearLayout.LayoutParams(Ui.u(20), Ui.u(20)));
        TextView ph = Ui.text(this, L.t("Szukaj aplikacji", "Search apps"), 15, GRAY, Ui.body());
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.leftMargin = Ui.u(12);
        pill.addView(ph, plp);
        pill.setOnClickListener(v -> openDrawer(true));
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(44));
        pillLp.leftMargin = pillLp.rightMargin = Ui.u(24);
        col.addView(pill, pillLp);
        return col;
    }

    /** The picture of an item: a slot's glyph, an app's icon, a folder's tile. Null when the app is gone. */
    private android.graphics.drawable.Drawable iconOf(HomeLayout.Item it, int tile) {
        if (it.isFolder()) {
            List<android.graphics.drawable.Drawable> kids = new ArrayList<>();
            for (HomeLayout.Item k : it.items) {
                android.graphics.drawable.Drawable d = iconOf(k, DropIcon.TILE_SHEET);
                if (d != null && kids.size() < 9) kids.add(d);
            }
            return new FolderIcon(kids);
        }
        if (it.isSlot()) {
            Slot s = slotById.get(it.key.substring(5));
            return s == null ? null : DropIcon.glyph(this, s.glyph, tile);
        }
        ComponentName cn = ComponentName.unflattenFromString(it.key);
        if (cn == null) return null;
        for (App a : allApps) {
            if (it.key.equals(a.launch.getComponent().flattenToString())) {
                return DropIcon.of(this, cn.getPackageName(), cn.getClassName(), fresh(a.raw), tile);
            }
        }
        try {
            return DropIcon.of(this, cn.getPackageName(), cn.getClassName(), getPackageManager().getActivityIcon(cn), tile);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private String labelOf(HomeLayout.Item it) {
        if (it.isFolder()) return it.name == null || it.name.isEmpty() ? L.t("Folder", "Folder") : it.name;
        if (it.isSlot()) {
            Slot s = slotById.get(it.key.substring(5));
            return s == null ? "" : s.name;
        }
        for (App a : allApps) if (it.key.equals(a.launch.getComponent().flattenToString())) return a.label;
        try {
            ComponentName cn = ComponentName.unflattenFromString(it.key);
            return getPackageManager().getActivityInfo(cn, 0).loadLabel(getPackageManager()).toString();
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return "";
        }
    }

    private String[] packagesOf(HomeLayout.Item it) {
        if (it.isFolder()) {
            List<String> out = new ArrayList<>();
            for (HomeLayout.Item k : it.items) out.addAll(java.util.Arrays.asList(packagesOf(k)));
            return out.toArray(new String[0]);
        }
        if (it.isSlot()) {
            Slot s = slotById.get(it.key.substring(5));
            return s == null ? new String[0] : slotPackages(s);
        }
        return new String[] {it.pkg()};
    }

    /** One icon with its label, for the first page, the other pages, the dock or a folder card. */
    private View buildCell(final HomeLayout.Item it, final int container, final int index, int size, boolean label) {
        android.graphics.drawable.Drawable d = iconOf(it, DropIcon.TILE_HOME);
        if (d == null) return null; // the app is gone
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(d);
        cell.addView(icon, new LinearLayout.LayoutParams(Ui.u(size), Ui.u(size)));
        String name = labelOf(it);
        if (label) {
            TextView t = Ui.text(this, name, 12, Color.WHITE, Ui.medium());
            t.setShadowLayer(Ui.uf(2), 0, Ui.uf(1), 0x66000000);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.u(7);
            cell.addView(t, lp);
        }
        cell.setContentDescription(name);
        CellInfo info = new CellInfo(container, index, it.isFolder() || it.isSlot() ? null : it.key, packagesOf(it));
        info.isFolder = it.isFolder();
        cell.setTag(info);
        if (it.isFolder()) {
            cell.setOnClickListener(v -> openFolder(container, index));
            cell.setOnLongClickListener(v -> folderMenu(v));
        } else if (it.isSlot()) {
            final Slot s = slotById.get(it.key.substring(5));
            cell.setOnClickListener(v -> launchSlot(s, v));
            cell.setOnLongClickListener(v -> slotMenu(s, v));
        } else {
            final ComponentName cn = ComponentName.unflattenFromString(it.key);
            final Intent launch = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(cn);
            cell.setOnClickListener(v -> start(launch, v));
            cell.setOnLongClickListener(v -> appMenu(v, cn.getPackageName(), it.key, true));
        }
        pressable(cell);
        if (editing && size != 60) wiggle(cell, index + container * 7);
        return cell;
    }

    /** Packages a first-page icon stands for: its known apps and whatever its intent opens. */
    private String[] slotPackages(Slot s) {
        List<String> out = new ArrayList<>(java.util.Arrays.asList(s.packages));
        if (s.fallback != null) {
            try {
                ResolveInfo ri = getPackageManager().resolveActivity(s.fallback, PackageManager.MATCH_DEFAULT_ONLY);
                if (ri != null && ri.activityInfo != null && !"android".equals(ri.activityInfo.packageName)) {
                    out.add(ri.activityInfo.packageName);
                }
            } catch (RuntimeException ignored) { }
        }
        return out.toArray(new String[0]);
    }

    private static final int GRAY = 0xFF8E8E93;
    private Slot CALENDAR;

    /** The eight apps of the mockup's first page. Each stands for whichever of its apps is installed. */
    private void slots() {
        Slot[] s = new Slot[] {
            new Slot("phone", L.t("Telefon", "Phone"), R.drawable.ic_phone,
                    new Intent(Intent.ACTION_DIAL), "com.android.dialer", "com.google.android.dialer"),
            new Slot("messages", L.t("Wiadomości", "Messages"), R.drawable.ic_messages,
                    category(Intent.CATEGORY_APP_MESSAGING),
                    "com.google.android.apps.messaging", "com.android.messaging"),
            new Slot("camera", L.t("Aparat", "Camera"), R.drawable.ic_camera,
                    new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
                    "org.lineageos.aperture", "org.lineageos.snap", "com.android.camera2"),
            new Slot("gallery", L.t("Galeria", "Gallery"), R.drawable.ic_gallery,
                    category(Intent.CATEGORY_APP_GALLERY),
                    "com.android.gallery3d", "org.lineageos.gallery", "com.google.android.apps.photos"),
            new Slot("clock", L.t("Zegar", "Clock"), R.drawable.ic_clock,
                    new Intent(AlarmClock.ACTION_SHOW_ALARMS),
                    "com.android.deskclock", "com.google.android.deskclock"),
            new Slot("music", L.t("Muzyka", "Music"), R.drawable.ic_music,
                    category(Intent.CATEGORY_APP_MUSIC),
                    "org.lineageos.eleven", "com.google.android.apps.youtube.music", "com.spotify.music"),
            new Slot("calendar", L.t("Kalendarz", "Calendar"), R.drawable.ic_calendar,
                    category(Intent.CATEGORY_APP_CALENDAR),
                    "org.lineageos.etar", "com.android.calendar", "com.google.android.calendar"),
            new Slot("settings", L.t("Ustawienia", "Settings"), R.drawable.ic_settings,
                    new Intent(Settings.ACTION_SETTINGS), "com.zetaos.drop"),
        };
        slotById.clear();
        for (Slot x : s) slotById.put(x.id, x);
        CALENDAR = s[6];
    }

    private void loadLayout() {
        android.content.SharedPreferences p = getSharedPreferences("home", MODE_PRIVATE);
        String[] defaults = new String[slotById.size()];
        int i = 0;
        for (String id : slotById.keySet()) defaults[i++] = "slot:" + id;
        layout = HomeLayout.load(p.getString("first", null), p.getString("pages", "[]"),
                p.getString("dock", null), p.getBoolean("dock_on", false), defaults);
    }

    private void saveLayout() {
        getSharedPreferences("home", MODE_PRIVATE).edit()
                .putString("first", layout.firstJson()).putString("pages", layout.pagesJson())
                .putString("dock", layout.dockJson()).putBoolean("dock_on", layout.dockOn).apply();
    }

    private static Intent category(String cat) {
        return Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, cat);
    }

    /** Old Lineage / Google apps and the zetaOS app that replaces each of them. */
    private static final String[][] OWN = {
        {"com.android.dialer", "PhoneActivity"}, {"com.google.android.dialer", "PhoneActivity"},
        {"com.android.messaging", "MessagesActivity"}, {"com.google.android.apps.messaging", "MessagesActivity"},
        {"org.lineageos.aperture", "CameraActivity"}, {"org.lineageos.snap", "CameraActivity"},
        {"com.android.camera2", "CameraActivity"},
        {"com.android.gallery3d", "GalleryActivity"}, {"org.lineageos.gallery", "GalleryActivity"},
        {"com.android.deskclock", "ClockActivity"},
        {"org.lineageos.eleven", "MusicActivity"},
        {"org.lineageos.etar", "CalendarActivity"}, {"com.android.calendar", "CalendarActivity"},
        {"com.android.contacts", "ContactsActivity"},
        {"org.lineageos.recorder", "RecorderActivity"},
        {"com.android.documentsui", "FilesActivity"},
        {"org.lineageos.jelly", "BrowserActivity"},
    };
    private static final String[][] OWN_SLOT = {
        {"phone", "PhoneActivity"}, {"messages", "MessagesActivity"}, {"camera", "CameraActivity"},
        {"gallery", "GalleryActivity"}, {"clock", "ClockActivity"}, {"music", "MusicActivity"},
        {"calendar", "CalendarActivity"},
    };

    private Intent ownIntent(String cls) {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName("com.zetaos.apps", "com.zetaos.apps." + cls);
        try {
            return getPackageManager().resolveActivity(i, 0) != null ? i : null;
        } catch (RuntimeException e) { return null; }
    }

    /** The zetaOS app standing in for this package, or null (not installed, or no stand-in). */
    private Intent ownFor(String pkg) {
        if (pkg == null) return null;
        for (String[] o : OWN) if (o[0].equals(pkg)) return ownIntent(o[1]);
        return null;
    }

    private void launchSlot(Slot s, View from) {
        PackageManager pm = getPackageManager();
        for (String[] o : OWN_SLOT) {
            if (!o[0].equals(s.id)) continue;
            Intent own = ownIntent(o[1]);
            if (own != null) { start(own, from); return; }
        }
        for (String p : s.packages) {
            Intent i = pm.getLaunchIntentForPackage(p);
            if (i != null) { start(i, from); return; }
        }
        if (s.fallback != null) start(new Intent(s.fallback), from);
    }

    private void start(Intent i) { start(i, null); }

    /** Opens an app growing out of its icon, like on iPhone. */
    private void start(Intent i, View from) {
        if (i.getComponent() != null && Intent.ACTION_MAIN.equals(i.getAction())) {
            Intent own = ownFor(i.getComponent().getPackageName());
            if (own != null) i = own;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            if (from != null && from.isAttachedToWindow()) {
                android.app.ActivityOptions o = android.app.ActivityOptions.makeScaleUpAnimation(
                        from, 0, 0, from.getWidth(), from.getHeight());
                startActivity(i, o.toBundle());
                launched = true;
                launchedFrom = from;
            } else startActivity(i);
        } catch (ActivityNotFoundException | SecurityException e) {
            android.widget.Toast.makeText(this, L.t("Brak aplikacji", "No app for this"), android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------- calendar

    private static final class Event {
        String title; long begin; boolean allDay; String where;
    }

    /** Shows what is known at once, then reads today's events off the main thread. */
    private void refreshCard() {
        final boolean allowed = checkSelfPermission(Manifest.permission.READ_CALENDAR)
                == PackageManager.PERMISSION_GRANTED;
        if (!allowed) {
            cachedEvents = new ArrayList<>();
            cachedEventsKey = null;
        }
        renderCard(cachedEvents, allowed);
        if (!allowed) return;
        final Calendar now = Calendar.getInstance();
        // On its own thread: the app scan can take seconds and must not hold this back.
        new Thread(() -> {
            final List<Event> found = todaysEvents(now);
            StringBuilder k = new StringBuilder();
            for (Event e : found) k.append(e.title).append('|').append(e.begin).append('|')
                    .append(e.allDay).append('|').append(e.where).append('\n');
            final String key = k.toString();
            runOnUiThread(() -> {
                if (isDestroyed() || key.equals(cachedEventsKey)) return;
                cachedEvents = found;
                cachedEventsKey = key;
                renderCard(found, true);
            });
        }, "zeta-calendar").start();
    }

    private void askCalendar() {
        android.content.SharedPreferences p = getSharedPreferences("home", MODE_PRIVATE);
        if (p.getBoolean("asked_calendar", false)
                && !shouldShowRequestPermissionRationale(Manifest.permission.READ_CALENDAR)) {
            // Refused for good: only the app's settings page can change that now.
            start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", getPackageName(), null)));
            return;
        }
        p.edit().putBoolean("asked_calendar", true).apply();
        requestPermissions(new String[] {Manifest.permission.READ_CALENDAR}, REQ_CALENDAR);
    }

    private void renderCard(List<Event> events, boolean allowed) {
        card.removeAllViews();
        Calendar now = Calendar.getInstance();

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.BOTTOM);
        LinearLayout date = new LinearLayout(this);
        date.setOrientation(LinearLayout.VERTICAL);
        String day = new java.text.SimpleDateFormat("EEEE", L.locale()).format(now.getTime()).toUpperCase(L.locale());
        TextView dayName = Ui.text(this, day, 11, Ui.ACCENT, Ui.semi());
        dayName.setLetterSpacing(0.08f);
        date.addView(dayName);
        String dm = L.pl()
                ? now.get(Calendar.DAY_OF_MONTH) + " " + MONTHS_PL[now.get(Calendar.MONTH)]
                : new java.text.SimpleDateFormat("MMMM d", L.locale()).format(now.getTime());
        TextView num = Ui.text(this, dm, 32, Color.WHITE, Typeface700());
        num.setLetterSpacing(-0.02f);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.u(6);
        date.addView(num, nlp);
        head.addView(date, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(head);

        if (allowed && cachedEventsKey == null) {
            // Not read yet: say nothing about the day rather than "no events".
            card.setOnClickListener(v -> launchSlot(CALENDAR, v));
            return;
        }
        if (events.isEmpty()) {
            addEventRow(allowed ? L.t("Brak wydarzeń", "No events") : L.t("Pokaż wydarzenia", "Show events"),
                    allowed ? L.t("Dzień wolny", "Free day") : L.t("Zezwól na dostęp do kalendarza", "Allow calendar access"), Ui.ACCENT);
            if (allowed) card.setOnClickListener(v -> launchSlot(CALENDAR, v));
            else card.setOnClickListener(v -> askCalendar());
            return;
        }
        card.setOnClickListener(v -> launchSlot(CALENDAR, v));
        int[] bars = {Ui.ACCENT, 0xFF3A3A3C};
        for (int i = 0; i < Math.min(2, events.size()); i++) {
            Event e = events.get(i);
            String when = e.allDay ? L.t("cały dzień", "all day")
                    : DateFormat.getTimeFormat(this).format(new java.util.Date(e.begin));
            if (e.where != null && !e.where.isEmpty()) when += " · " + e.where;
            addEventRow(e.title, when, bars[i]);
        }
    }

    private static final String[] MONTHS_PL = {"stycznia", "lutego", "marca", "kwietnia", "maja",
            "czerwca", "lipca", "sierpnia", "września", "października", "listopada", "grudnia"};

    private android.graphics.Typeface Typeface700() {
        return android.graphics.Typeface.create(Ui.body(), 700, false);
    }

    private void addEventRow(String title, String sub, int color) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        View bar = new View(this);
        GradientDrawable b = new GradientDrawable();
        b.setColor(color);
        b.setCornerRadius(Ui.uf(2));
        bar.setBackground(b);
        row.addView(bar, new LinearLayout.LayoutParams(Ui.u(4), Ui.u(34)));
        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(this, title, 15, Color.WHITE, Ui.semi());
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        txt.addView(t);
        TextView s = Ui.text(this, sub, 13, GRAY, Ui.body());
        s.setSingleLine(true);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.u(3);
        txt.addView(s, slp);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Ui.u(10);
        row.addView(txt, tlp);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = Ui.u(12);
        card.addView(row, rlp);
    }

    private List<Event> todaysEvents(Calendar now) {
        List<Event> out = new ArrayList<>();
        Calendar start = (Calendar) now.clone();
        start.set(Calendar.HOUR_OF_DAY, 0); start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0); start.set(Calendar.MILLISECOND, 0);
        long begin = start.getTimeInMillis();
        Calendar next = (Calendar) start.clone();
        next.add(Calendar.DAY_OF_MONTH, 1); // not +24 h: days are 23 or 25 hours long twice a year
        long end = next.getTimeInMillis();
        // All-day events are stored as whole UTC days: match them against today's date in UTC.
        Calendar utc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
        utc.clear();
        utc.set(start.get(Calendar.YEAR), start.get(Calendar.MONTH), start.get(Calendar.DAY_OF_MONTH));
        long utcDay = utc.getTimeInMillis();
        Uri uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
                .appendPath(Long.toString(begin)).appendPath(Long.toString(end)).build();
        String[] proj = {CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.END};
        try (Cursor cur = getContentResolver().query(uri, proj, null, null,
                CalendarContract.Instances.ALL_DAY + " DESC, " + CalendarContract.Instances.BEGIN)) {
            if (cur == null) return out;
            while (cur.moveToNext()) {
                long b = cur.getLong(1), e2 = cur.getLong(4);
                boolean allDay = cur.getInt(2) != 0;
                if (allDay ? !(b <= utcDay && e2 > utcDay) : e2 <= begin) continue;
                Event e = new Event();
                e.title = cur.getString(0) == null ? L.t("(bez tytułu)", "(no title)") : cur.getString(0);
                e.begin = b;
                e.allDay = allDay;
                e.where = cur.getString(3);
                out.add(e);
            }
        } catch (RuntimeException ignored) {
            // No calendar provider or no access: show the empty card.
        }
        return out;
    }

    // --------------------------------------------------------------- drawer

    private FrameLayout buildDrawer() {
        // Figma "Szuflada aplikacji": a dark sheet with round top corners over the wallpaper.
        FrameLayout d = new FrameLayout(this);
        d.setOnClickListener(v -> closeDrawer());

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClickable(true);
        float rr = Ui.uf(30);
        // Never see-through: without a readable wallpaper the sheet is a solid dark slab.
        col.setBackground(Glass.sampled(this, col, 0xB80A0A0B, rr, rr, 0, 0).solid(0xFF0E0E10));
        sheet = col;

        // Grab handle: swipe down anywhere at the top of the list to close.
        View handle = new View(this);
        GradientDrawable hd = new GradientDrawable();
        hd.setColor(0x66FFFFFF);
        hd.setCornerRadius(Ui.uf(3));
        handle.setBackground(hd);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(Ui.u(40), Ui.u(5));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.topMargin = 0;
        col.addView(handle, hlp);

        // Search pill in the drop style: black liquid, thin rim, accent glass.
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable pb = new GradientDrawable();
        pb.setColor(0x40000000);
        pb.setStroke(Math.max(1, Ui.u(1)), 0xFF2A2A2B);
        pb.setCornerRadius(Ui.uf(26));
        pill.setBackground(pb);
        pill.setPadding(Ui.u(16), 0, Ui.u(8), 0);

        ImageView mag = new ImageView(this);
        mag.setImageResource(R.drawable.ic_search);
        mag.setColorFilter(Ui.ACCENT);
        pill.addView(mag, new LinearLayout.LayoutParams(Ui.u(20), Ui.u(20)));

        search = new EditText(this);
        search.setHint(L.t("Szukaj aplikacji", "Search apps"));
        search.setHintTextColor(0x80FFFFFF);
        search.setTextColor(Color.WHITE);
        search.setTypeface(Ui.semi());
        search.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.uf(16));
        search.setSingleLine(true);
        search.setBackground(null);
        search.setPadding(Ui.u(12), 0, Ui.u(8), 0);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        search.setOnFocusChangeListener((v, has) -> pb.setStroke(Math.max(1, Ui.u(has ? 1.5f : 1f)),
                has ? Ui.ACCENT : 0xFF2A2A2B));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { fillDrawer(s.toString()); }
        });
        search.setOnEditorActionListener((v, action, ev) -> {
            if (adapter.getCount() > 0) {
                start(adapter.getItem(0).launch);
                closeDrawer();
            }
            return true;
        });
        pill.addView(search, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(46));
        slp.topMargin = Ui.u(14);
        col.addView(pill, slp);

        // Best match: the first result as a wide card, Enter opens it.
        bestLabel = section(L.t("NAJLEPSZE TRAFIENIE", "TOP HIT"));
        col.addView(bestLabel);
        bestHit = new LinearLayout(this);
        bestHit.setGravity(Gravity.CENTER_VERTICAL);
        bestHit.setBackground(Glass.panel(0x17FFFFFF, Ui.uf(20)));
        bestHit.setPadding(Ui.u(12), Ui.u(10), Ui.u(12), Ui.u(10));
        bestIcon = new ImageView(this);
        bestHit.addView(bestIcon, new LinearLayout.LayoutParams(Ui.u(42), Ui.u(42)));
        LinearLayout bt = new LinearLayout(this);
        bt.setOrientation(LinearLayout.VERTICAL);
        bestName = Ui.text(this, "", 16, Color.WHITE, Ui.semi());
        bestName.setSingleLine(true);
        bt.addView(bestName);
        TextView open = Ui.text(this, L.t("Otwórz · Enter", "Open · Enter"), 12, GRAY, Ui.body());
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        olp.topMargin = Ui.u(3);
        bt.addView(open, olp);
        LinearLayout.LayoutParams btl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        btl.leftMargin = Ui.u(14);
        bestHit.addView(bt, btl);
        bestHit.setOnClickListener(v -> {
            if (adapter.getCount() > 0) { start(adapter.getItem(0).launch, v); closeDrawer(); }
        });
        col.addView(bestHit);
        col.addView(section(L.t("WSZYSTKIE APLIKACJE", "ALL APPS")));

        drawerGrid = new GridView(this);
        drawerGrid.setNumColumns(4);
        drawerGrid.setVerticalSpacing(Ui.u(22));
        drawerGrid.setVerticalScrollBarEnabled(false);
        drawerGrid.setSelector(new android.graphics.drawable.ColorDrawable(0));
        drawerGrid.setPadding(0, Ui.u(10), 0, Ui.u(24));
        drawerGrid.setClipToPadding(false);
        drawerGrid.setAdapter(adapter);
        drawerGrid.setOnItemClickListener((parent, v, pos, id) -> {
            start(adapter.getItem(pos).launch, v);
            closeDrawer();
        });
        drawerGrid.setOnItemLongClickListener((parent, v, pos, id) -> {
            App a = adapter.getItem(pos);
            return appMenu(v, a.pkg, a.launch.getComponent().flattenToString(), false);
        });
        col.addView(drawerGrid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        d.addView(col, match());
        return d;
    }

    private TextView section(String s) {
        TextView t = Ui.text(this, s, 11, GRAY, Ui.semi());
        t.setLetterSpacing(0.06f);
        t.setPadding(Ui.u(8), Ui.u(18), 0, Ui.u(8));
        return t;
    }

    private void updateBestHit(String q) {
        boolean show = !q.trim().isEmpty() && adapter.getCount() > 0;
        bestLabel.setVisibility(show ? View.VISIBLE : View.GONE);
        bestHit.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) return;
        App a = adapter.getItem(0);
        bestName.setText(a.label);
        bestIcon.setImageDrawable(DropIcon.of(this, a.pkg, a.launch.getComponent().getClassName(), fresh(a.raw), 0xFF050506));
    }

    private static android.graphics.drawable.Drawable fresh(android.graphics.drawable.Drawable d) {
        if (d == null) return null;
        android.graphics.drawable.Drawable.ConstantState cs = d.getConstantState();
        return cs != null ? cs.newDrawable().mutate() : d;
    }

    // ---------------------------------------------------------------- pages

    private void appInfo(String pkg) {
        start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", pkg, null)));
    }

    /** How many rows of icons fit into a height. */
    private static int rowsThatFit(int heightPx) {
        int cell = Ui.u(64 + 7 + 16), gap = Ui.u(22);
        return Math.max(1, (heightPx + gap) / (cell + gap));
    }

    /** Icons a page holds; before the first layout pass, the 4 x 5 of the mockup. */
    private int pageCap() {
        int h = pager == null ? 0 : pager.getHeight();
        return h <= 0 ? 20 : 4 * rowsThatFit(h);
    }

    private int firstCap() {
        int h = pager == null ? 0 : pager.getHeight();
        if (h <= 0 || card.getHeight() <= 0) return 8;
        return 4 * rowsThatFit(h - card.getHeight() - Ui.u(28));
    }

    /** Adds an app to the first page while it has room, then to the last page, or a new one when that is full. */
    private void addToHome(String component) {
        int page = layout.add(component, firstCap(), pageCap());
        if (page < 0) {
            android.widget.Toast.makeText(this, L.t("Już jest na ekranie", "Already on home"),
                    android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        saveLayout();
        rebuildPages();
        closeDrawer();
        pager.post(() -> pager.goTo(page, true));
    }

    private void removeFromHome(int container, int index) {
        if (layout.remove(container, index) == null) return;
        saveLayout();
        rebuildPages();
    }

    /** Builds every icon again from the layout: first page, other pages, dock. */
    void rebuildPages() {
        for (android.animation.Animator a : wiggles) a.cancel();
        wiggles.clear();
        closeMenu(false); // its icon is about to be replaced
        closeFolder(false);
        fillGrid(firstGrid, layout.first, HomeLayout.FIRST);
        while (pager.getChildCount() > 1) pager.removeViewAt(1);
        for (int p = 1; p <= layout.pages.size(); p++) pager.addView(buildPage(p));
        dockBar.removeAllViews();
        dockBar.setVisibility(layout.dockOn ? View.VISIBLE : View.GONE);
        for (int i = 0; i < layout.dock.size(); i++) {
            View cell = buildCell(layout.dock.get(i), HomeLayout.DOCK, i, 58, false);
            if (cell != null) dockBar.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        if (pager.page() >= pager.getChildCount()) pager.goTo(pager.getChildCount() - 1, false);
        updateDots();
    }

    private void fillGrid(GridLayout grid, List<HomeLayout.Item> items, int container) {
        grid.removeAllViews();
        for (int i = 0; i < items.size(); i++) {
            HomeLayout.Item it = items.get(i);
            View cell = it.isSpace() ? null : buildCell(it, container, i, 64, true);
            // An empty cell (or an app that is gone) keeps its place: the icons around it stay put.
            if (cell == null) cell = new View(this);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                    GridLayout.spec(i / 4), GridLayout.spec(i % 4, 1f));
            lp.width = 0;
            lp.height = Ui.u(64 + 7 + 16);
            lp.topMargin = i >= 4 ? Ui.u(22) : 0;
            grid.addView(cell, lp);
        }
    }

    private View buildPage(int container) {
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(4);
        List<HomeLayout.Item> items = layout.container(container);
        if (items != null) fillGrid(grid, items, container);
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(Ui.u(24), 0, Ui.u(24), 0);
        wrap.setTag(Glass.PAGE);
        wrap.setOnLongClickListener(this::homeMenu);
        wrap.setOnClickListener(v -> stopEditing());
        wrap.addView(grid, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    /** Switches the dock and makes room for it: what no longer fits moves to the next page. */
    void setDock(boolean on) {
        if (on == layout.dockOn) return;
        layout.setDock(on);
        saveLayout();
        rebuildPages();
        // The pager changes height with the dock; fit the pages to it once that is known.
        root.post(() -> root.post(() -> {
            if (isDestroyed()) return;
            layout.reflow(firstCap(), pageCap());
            saveLayout();
            rebuildPages();
        }));
    }

    // ---------------------------------------------------------------- folders

    private boolean folderMenu(View cell) {
        final CellInfo ci = (CellInfo) cell.getTag();
        List<GlassMenu.Entry> e = new ArrayList<>();
        e.add(new GlassMenu.Entry(L.t("Otwórz i zmień nazwę", "Open and rename"), () -> openFolder(ci.page, ci.index)));
        e.add(new GlassMenu.Entry(L.t("Rozwiąż folder", "Ungroup"), () -> {
            if (layout.dissolve(ci.page, ci.index)) {
                layout.reflow(firstCap(), pageCap());
                saveLayout();
                rebuildPages();
            }
        }));
        showMenu(restRect(iconOf(cell)), e);
        holdForDrag(cell);
        return true;
    }

    /** The folder opens as a glass card in the middle of the screen. */
    void openFolder(final int container, final int index) {
        closeMenu(false);
        closeFolder(false);
        List<HomeLayout.Item> list = layout.container(container);
        if (list == null || index >= list.size() || !list.get(index).isFolder()) return;
        final HomeLayout.Item f = list.get(index);
        folderScrim = new FrameLayout(this);
        folderScrim.setBackgroundColor(0x66000000);
        folderScrim.setOnClickListener(v -> closeFolder(true));
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setClickable(true);
        box.setBackground(Glass.sampled(this, box, 0x59000000, Ui.uf(34)).solid(0xF2101012));
        box.setPadding(Ui.u(18), Ui.u(16), Ui.u(18), Ui.u(20));

        final EditText title = new EditText(this);
        title.setText(f.name);
        title.setHint(L.t("Folder", "Folder"));
        title.setHintTextColor(0x80FFFFFF);
        title.setTextColor(Color.WHITE);
        title.setTypeface(Ui.semi());
        title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.uf(20));
        title.setSingleLine(true);
        title.setBackground(null);
        title.setPadding(Ui.u(6), 0, Ui.u(6), Ui.u(12));
        title.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        title.setOnEditorActionListener((v, action, ev) -> {
            title.clearFocus();
            getSystemService(InputMethodManager.class).hideSoftInputFromWindow(title.getWindowToken(), 0);
            return true;
        });
        title.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                f.name = s.toString().trim();
                saveLayout();
            }
        });
        box.addView(title);

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        for (int j = 0; j < f.items.size(); j++) {
            final int child = j;
            final HomeLayout.Item k = f.items.get(j);
            View cell = buildCell(k, container, index, 60, true);
            if (cell == null) continue;
            // inside the card a long press takes the app back out of the folder
            cell.setOnLongClickListener(v -> {
                List<GlassMenu.Entry> e = new ArrayList<>();
                e.add(new GlassMenu.Entry(L.t("Wyjmij z folderu", "Take out of the folder"), () -> {
                    closeFolder(false);
                    if (layout.takeOut(container, index, child)) {
                        layout.reflow(firstCap(), pageCap());
                        saveLayout();
                        rebuildPages();
                    }
                }));
                if (k.pkg() != null) e.add(new GlassMenu.Entry(L.t("Informacje o aplikacji", "App info"), () -> appInfo(k.pkg())));
                showMenu(restRect(iconOf(v)), e);
                return true;
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                    GridLayout.spec(grid.getChildCount() / 3), GridLayout.spec(grid.getChildCount() % 3, 1f));
            lp.width = 0;
            lp.topMargin = grid.getChildCount() >= 3 ? Ui.u(18) : 0;
            grid.addView(cell, lp);
        }
        // A big folder scrolls inside the card instead of running off the screen.
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.addView(grid, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(Ui.u(334), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        blp.topMargin = insetTop + Ui.u(24);
        blp.bottomMargin = insetBottom + Ui.u(24);
        folderScrim.addView(box, blp);
        root.addView(folderScrim, match());
        folderScrim.setAlpha(0f);
        box.setScaleX(0.8f);
        box.setScaleY(0.8f);
        folderScrim.animate().alpha(1f).setDuration(200).start();
        box.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(EASE).start();
    }

    boolean folderOpen() { return folderScrim != null; }

    private void closeFolder(boolean animate) {
        if (folderScrim == null) return;
        final FrameLayout scrim = folderScrim;
        folderScrim = null;
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(scrim.getWindowToken(), 0);
        if (animate) {
            scrim.animate().alpha(0f).setDuration(160).withEndAction(() -> {
                root.removeView(scrim);
                rebuildPages(); // the folder's name or content may have changed
            }).start();
        } else {
            root.removeView(scrim);
        }
    }

    // ------------------------------------------------------------------ drag

    /** What is being dragged: where it came from in the layout. */
    private static final class DragInfo {
        final int container, index;
        DragInfo(int container, int index) { this.container = container; this.index = index; }
    }

    private Runnable edgeTurn;

    /** The finger moved while an icon's menu was open: the menu goes, the icon comes along. */
    private void startDrag(View cell) {
        if (dragging || !(cell.getTag() instanceof CellInfo) || folderScrim != null) return;
        CellInfo ci = (CellInfo) cell.getTag();
        closeMenu(false);
        dragStarts++;
        if (cell.startDragAndDrop(null, new View.DragShadowBuilder(iconOf(cell)),
                new DragInfo(ci.page, ci.index), View.DRAG_FLAG_OPAQUE)) {
            dragging = true;
            cell.setAlpha(0.25f);
            cell.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        } else {
            dragRefused++;
            android.util.Log.w("ZetaHome", "The system refused to start dragging an icon");
        }
    }

    private boolean onDrag(View v, android.view.DragEvent e) {
        if (!(e.getLocalState() instanceof DragInfo)) return false;
        DragInfo d = (DragInfo) e.getLocalState();
        switch (e.getAction()) {
            case android.view.DragEvent.ACTION_DRAG_LOCATION:
                edge(e.getX());
                break;
            case android.view.DragEvent.ACTION_DROP:
                dropAt(d.container, d.index, e.getX(), e.getY());
                break;
            case android.view.DragEvent.ACTION_DRAG_ENDED:
                dragging = false;
                if (edgeTurn != null) ui.removeCallbacks(edgeTurn);
                edgeTurn = null;
                root.post(() -> { if (!isDestroyed()) rebuildPages(); });
                break;
            default:
                break;
        }
        return true;
    }

    /** Holding the icon at the left or right edge turns the page, also onto a new last page. */
    private void edge(float x) {
        final int dir = x < Ui.u(24) ? -1 : x > root.getWidth() - Ui.u(24) ? 1 : 0;
        if (dir == 0) {
            if (edgeTurn != null) ui.removeCallbacks(edgeTurn);
            edgeTurn = null;
            return;
        }
        if (edgeTurn != null) return;
        edgeTurn = () -> {
            edgeTurn = null;
            int next = pager.page() + dir;
            if (next < 0) return;
            if (next >= pager.getChildCount()) {
                if (next > layout.pages.size() + 1) return;
                pager.addView(buildPage(next)); // an empty page to drop onto
                updateDots();
            }
            pager.goTo(next, true);
        };
        ui.postDelayed(edgeTurn, 500);
    }

    /**
     * Drops the dragged icon at a point of the screen: onto another icon (a folder), or
     * between icons (it moves there). Decided from where the icons really are.
     */
    boolean dropAt(int fromContainer, int fromIndex, float x, float y) {
        int target = pager.page();
        RectF dock = layout.dockOn ? restRect(dockBar) : null;
        if (dock != null && dock.contains(x, y)) target = HomeLayout.DOCK;
        List<View> cells = new ArrayList<>();
        collectCells(target == HomeLayout.DOCK ? dockBar : pager.getChildAt(Math.min(target, pager.getChildCount() - 1)),
                cells, new ArrayList<>());
        boolean done = false;
        int to = 0;
        for (View cell : cells) {
            CellInfo ci = (CellInfo) cell.getTag();
            RectF icon = restRect(iconOf(cell)), whole = restRect(cell);
            if (icon == null || whole == null) continue;
            float m = icon.width() * 0.2f;
            boolean self = ci.page == fromContainer && ci.index == fromIndex;
            if (!self && x > icon.left + m && x < icon.right - m && y > icon.top + m && y < icon.bottom - m) {
                done = layout.dropOnto(fromContainer, fromIndex, target, ci.index);
                if (done) break;
            }
            // reading order: rows above, and in the same row what lies left of the point
            if (y > whole.bottom || (y >= whole.top && x > whole.centerX())) to = ci.index + 1;
        }
        if (!done && target != HomeLayout.DOCK) done = dropIntoEmptyCell(fromContainer, fromIndex, target, cells, x, y);
        if (!done) done = layout.move(fromContainer, fromIndex, target, to);
        if (done) {
            layout.reflow(firstCap(), pageCap());
            saveLayout();
        }
        return done;
    }

    /** Where the icon grid of a page sits on the screen: the first page's grid, or a page minus its side padding. */
    private RectF gridRect(int container) {
        if (container == HomeLayout.FIRST) return firstGrid == null ? null : restRect(firstGrid);
        RectF r = restRect(pager.getChildAt(Math.min(container, pager.getChildCount() - 1)));
        if (r == null) return null;
        float pad = Ui.u(24);
        return new RectF(r.left + pad, r.top, r.right - pad, r.bottom);
    }

    /**
     * An icon let go over an empty cell of the grid stands exactly there; the cell it came
     * from stays empty. False when the point is on an icon's own cell: then it is a move
     * between icons.
     */
    private boolean dropIntoEmptyCell(int fc, int fi, int target, List<View> cells, float x, float y) {
        RectF g = gridRect(target);
        if (g == null || g.width() <= 0 || y < g.top) return false;
        float rowH = Ui.u(64 + 7 + 16);
        for (View c : cells) {
            RectF whole = restRect(c);
            if (whole != null) { rowH = whole.height(); break; }
        }
        int col = Math.max(0, Math.min(3, (int) ((x - g.left) / (g.width() / 4f))));
        int row = Math.max(0, (int) ((y - g.top) / (rowH + Ui.uf(22))));
        int cap = target == HomeLayout.FIRST ? firstCap() : pageCap();
        return layout.moveToCell(fc, fi, target, Math.min(row * 4 + col, cap - 1), cap);
    }

    private void updateDots() {
        if (dots == null || pager == null) return;
        dots.removeAllViews();
        int n = pager.getChildCount();
        dots.setVisibility(n > 1 ? View.VISIBLE : View.INVISIBLE);
        for (int i = 0; i < n; i++) {
            boolean on = i == pager.page();
            View d = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(Ui.uf(3));
            g.setColor(on ? Ui.ACCENT : 0x73FFFFFF);
            d.setBackground(g);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.u(on ? 18 : 5), Ui.u(5));
            lp.leftMargin = lp.rightMargin = Ui.u(3);
            dots.addView(d, lp);
        }
    }

    /** One launcher entry, read once and kept, so opening the drawer costs nothing. */
    private static final class App {
        String label, key, pkg;
        android.graphics.drawable.Drawable raw, icon;
        Intent launch;
    }

    private final List<App> allApps = new ArrayList<>();
    private final AppAdapter adapter = new AppAdapter();
    private volatile boolean appsDirty = true;
    private int appsRun; // only the newest scan may publish its result

    /** Reads apps, labels and icons off the main thread. */
    private void loadAppsAsync() {
        if (!appsDirty || io.isShutdown()) return;
        appsDirty = false;
        final int run = ++appsRun;
        final PackageManager pm = getPackageManager();
        final String self = getPackageName();
        io.execute(() -> {
            final List<App> list = new ArrayList<>();
            try {
                Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                List<ResolveInfo> found = pm.queryIntentActivities(main, 0);
                boolean zetaSettings = false;
                for (ResolveInfo ri : found) if (ri.activityInfo.packageName.equals("com.zetaos.drop")) zetaSettings = true;
                for (ResolveInfo ri : found) {
                    if (ri.activityInfo.packageName.equals(self)) continue;
                    // One "Ustawienia" in the drawer: ours, which links into Android's pages.
                    if (zetaSettings && ri.activityInfo.packageName.equals("com.android.settings")) continue;
                    if (ownFor(ri.activityInfo.packageName) != null) continue; // the zetaOS app replaces it
                    App a = new App();
                    a.label = ri.loadLabel(pm).toString();
                    a.key = Search.fold(a.label);
                    a.pkg = ri.activityInfo.packageName;
                    a.raw = ri.loadIcon(pm);
                    a.launch = new Intent(Intent.ACTION_MAIN)
                            .addCategory(Intent.CATEGORY_LAUNCHER)
                            .setClassName(a.pkg, ri.activityInfo.name);
                    a.icon = DropIcon.of(this, a.pkg, ri.activityInfo.name, fresh(a.raw), DropIcon.TILE_SHEET);
                    a.icon.setBounds(0, 0, Ui.u(60), Ui.u(60)); // shape and gradients built here, not while scrolling
                    list.add(a);
                }
                Collator col = Collator.getInstance(L.locale());
                Collections.sort(list, (x, y) -> col.compare(x.label, y.label));
            } catch (RuntimeException e) {
                android.util.Log.w("ZetaHome", "Reading the app list failed", e);
                appsDirty = true; // try again the next time the drawer opens
                return;
            }
            runOnUiThread(() -> {
                if (isDestroyed() || run != appsRun) return;
                allApps.clear();
                allApps.addAll(list);
                if (pager != null) rebuildPages();
                adapter.filter(search == null ? "" : search.getText().toString());
            });
        });
    }

    private final android.content.BroadcastReceiver packages = new android.content.BroadcastReceiver() {
        @Override public void onReceive(android.content.Context c, Intent i) {
            if (Intent.ACTION_PACKAGE_REMOVED.equals(i.getAction())
                    && !i.getBooleanExtra(Intent.EXTRA_REPLACING, false) && i.getData() != null) {
                forgetPackage(i.getData().getSchemeSpecificPart());
            }
            appsDirty = true;
            loadAppsAsync();
        }
    };

    /** An app was uninstalled: its icons leave the home screen for good. */
    private void forgetPackage(String pkg) {
        if (pkg == null || !layout.removePackage(pkg)) return;
        saveLayout();
        // At once, not when the app list has been read again: an open folder card or menu
        // would point at the wrong icon in between.
        if (pager != null) rebuildPages();
    }

    private void fillDrawer(String query) {
        adapter.filter(query);
    }

    /** Recycles cells, so scrolling and searching stay smooth. */
    private final class AppAdapter extends android.widget.BaseAdapter {
        private final List<App> shown = new ArrayList<>();

        void filter(String query) {
            List<String> keys = new ArrayList<>(allApps.size());
            for (App a : allApps) keys.add(a.key);
            shown.clear();
            for (int i : Search.rank(keys, query)) shown.add(allApps.get(i));
            notifyDataSetChanged();
            if (bestHit != null) updateBestHit(query);
        }

        @Override public int getCount() { return shown.size(); }
        @Override public App getItem(int i) { return shown.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override public View getView(int i, View convert, ViewGroup parent) {
            LinearLayout cell = (LinearLayout) convert;
            if (cell == null) {
                Context c = parent.getContext();
                cell = new LinearLayout(c);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                ImageView icon = new ImageView(c);
                cell.addView(icon, new LinearLayout.LayoutParams(Ui.u(60), Ui.u(60)));
                TextView t = Ui.text(c, "", 12, Color.WHITE, Ui.medium());
                t.setSingleLine(true);
                t.setEllipsize(android.text.TextUtils.TruncateAt.END);
                t.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tl.topMargin = Ui.u(7);
                cell.addView(t, tl);
            }
            App a = shown.get(i);
            ((ImageView) cell.getChildAt(0)).setImageDrawable(a.icon);
            ((TextView) cell.getChildAt(1)).setText(a.label);
            return cell;
        }
    }

    /**
     * The home screen steps back (fades and shrinks a little) and the sheet slides up from
     * the bottom. The sheet is never faded: it is solid from the first frame, so the home
     * screen cannot show through it.
     */
    void openDrawer(boolean focusSearch) {
        if (drawerOpen) return;
        drawerOpen = true;
        loadAppsAsync();
        // Only when something changed: filtering again rebinds every cell of the grid, and
        // the phone measured that as most of the first frames of the opening.
        if (search.length() > 0) search.setText("");
        if (drawerGrid.getFirstVisiblePosition() != 0) drawerGrid.setSelection(0);
        // The sheet is opaque and slides over the home screen, which stays still underneath
        // and is hidden once covered. (Fading and shrinking the home screen as well meant two
        // full-screen layers per frame, too much for this phone's GPU.)
        home.animate().cancel();
        home.setAlpha(1f);
        home.setScaleX(1f);
        home.setScaleY(1f);
        // Drawn once into a layer: the sheet moving over it would otherwise make the phone
        // redraw the whole home screen (card, glass, icons) on every frame.
        home.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        sheet.animate().cancel();
        if (drawer.getVisibility() != View.VISIBLE) {
            sheet.setTranslationY(root.getHeight());
            drawer.setVisibility(View.VISIBLE);
        }
        sheet.animate().translationY(0f).setDuration(320).setInterpolator(EASE).withLayer()
                .withEndAction(() -> {
                    if (drawerOpen) home.setVisibility(View.INVISIBLE);
                    home.setLayerType(View.LAYER_TYPE_NONE, null);
                }).start();
        if (focusSearch) {
            search.requestFocus();
            InputMethodManager imm = getSystemService(InputMethodManager.class);
            search.post(() -> imm.showSoftInput(search, InputMethodManager.SHOW_IMPLICIT));
        }
    }

    void closeDrawer() {
        if (!drawerOpen) return;
        drawerOpen = false;
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
        search.clearFocus();
        home.animate().cancel();
        home.setAlpha(1f);
        home.setScaleX(1f);
        home.setScaleY(1f);
        home.setVisibility(View.VISIBLE);
        home.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        sheet.animate().cancel();
        sheet.animate().translationY(sheet.getHeight()).setDuration(220).setInterpolator(LEAVE).withLayer()
                .withEndAction(() -> {
                    if (!drawerOpen) drawer.setVisibility(View.INVISIBLE);
                    home.setLayerType(View.LAYER_TYPE_NONE, null);
                }).start();
    }

    /** Closes the drawer with no animation and puts the home screen in its resting state. */
    private void closeDrawerNow() {
        if (drawerOpen) {
            InputMethodManager imm = getSystemService(InputMethodManager.class);
            imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
            search.clearFocus();
        }
        drawerOpen = false;
        sheet.animate().cancel();
        drawer.setVisibility(View.INVISIBLE);
        home.animate().cancel();
        home.setVisibility(View.VISIBLE);
        home.setAlpha(1f);
        home.setScaleX(1f);
        home.setScaleY(1f);
    }

}
