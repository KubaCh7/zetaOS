package com.zetaos.home;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.IntentFilter;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Color;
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

import java.text.Collator;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** zetaOS home screen, laid out 1:1 after the "Ekran główny" mockup. */
public class HomeActivity extends Activity {

    private static final Locale PL = new Locale("pl", "PL");
    private static final int REQ_CALENDAR = 1;

    /** One mockup icon and the apps that can stand behind it. */
    private static final class Slot {
        final String name;
        final int glyph;
        final int top, bottom, fg;
        final String[] packages;
        final Intent fallback;

        Slot(String name, int glyph, int top, int bottom, int fg, Intent fallback, String... packages) {
            this.name = name; this.glyph = glyph; this.top = top; this.bottom = bottom;
            this.fg = fg; this.fallback = fallback; this.packages = packages;
        }
    }

    private FrameLayout root;
    private LinearLayout home;
    private Pager pager;
    private LinearLayout dots;
    /** Extra home pages after the first: each a list of "package/activity". */
    private final List<List<String>> pages = new ArrayList<>();
    private static final int PAGE_SIZE = 20; // 4 x 5
    private LinearLayout card;
    private FrameLayout drawer;
    private GridView drawerGrid;
    private EditText search;
    private GestureDetector gestures, closeGesture;
    private boolean askedCalendar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Ui.readAccent(this);
        Ui.init(this);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);

        root = new FrameLayout(this);
        // Figma: the home screen is the wallpaper itself, nothing painted over it.
        home = buildHome();
        root.addView(home, match());
        drawer = buildDrawer();
        drawer.setVisibility(View.GONE);
        root.addView(drawer, match());
        setContentView(root);

        IntentFilter pf = new IntentFilter();
        pf.addAction(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addDataScheme("package");
        registerReceiver(packages, pf);
        loadAppsAsync(); // ready before the first swipe up

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = Math.max(Ui.u(54), insets.getSystemWindowInsetTop() + Ui.u(14));
            int bottom = insets.getSystemWindowInsetBottom();
            home.setPadding(Ui.u(24), top + Ui.u(16), Ui.u(24), bottom + Ui.u(18));
            drawer.setPadding(Ui.u(20), top, Ui.u(20), bottom);
            return insets.consumeSystemWindowInsets();
        });

        // Same move back: swipe down closes the drawer, like swiping up opened it.
        closeGesture = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent a, MotionEvent b, float vx, float vy) {
                boolean down = vy > 1000 && Math.abs(vy) > Math.abs(vx) * 1.3f;
                boolean fromTop = a != null && a.getY() < drawer.getHeight() * 0.3f;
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
                if (drawer.getVisibility() != View.VISIBLE && vy < -1200 && Math.abs(vy) > Math.abs(vx)) {
                    openDrawer(false);
                    return true;
                }
                return false;
            }
        });
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (drawer.getVisibility() != View.VISIBLE) gestures.onTouchEvent(ev);
        else closeGesture.onTouchEvent(ev);
        return super.dispatchTouchEvent(ev);
    }

    /** True when the app list is scrolled all the way up. */
    private boolean listAtTop() {
        if (drawerGrid.getFirstVisiblePosition() > 0) return false;
        View first = drawerGrid.getChildAt(0);
        return first == null || first.getTop() >= drawerGrid.getPaddingTop();
    }

    @Override
    protected void onResume() {
        super.onResume();
        fillCard();
    }

    @Override
    protected void onDestroy() {
        unregisterReceiver(packages);
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (drawer.getVisibility() != View.VISIBLE && pager != null) pager.goTo(0, true);
        closeDrawer();
    }

    @Override
    public void onBackPressed() {
        closeDrawer(); // a home screen never finishes
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (code == REQ_CALENDAR) fillCard();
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
        pager = new Pager(this);
        pager.addView(first);
        pager.setListener(p -> updateDots());
        col.addView(pager, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.glass(Ui.GLASS, 30));
        card.setPadding(Ui.u(20), Ui.u(18), Ui.u(20), Ui.u(18));
        card.setOnClickListener(v -> launchSlot(slots()[3]));
        first.addView(card);

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(4);
        Slot[] apps = slots();
        for (int i = 0; i < apps.length; i++) {
            View cell = appCell(apps[i], 62, true);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                    GridLayout.spec(i / 4), GridLayout.spec(i % 4, 1f));
            lp.width = 0;
            lp.topMargin = i >= 4 ? Ui.u(22) : 0;
            grid.addView(cell, lp);
        }
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.topMargin = Ui.u(28);
        first.addView(grid, glp);

        // Page dots, shown once there is more than one page.
        dots = new LinearLayout(this);
        dots.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dotsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(18));
        dotsLp.bottomMargin = Ui.u(6);
        col.addView(dots, dotsLp);
        rebuildPages();

        // Search pill
        LinearLayout pill = new LinearLayout(this);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setColor(Ui.GLASS);
        pillBg.setCornerRadius(Ui.uf(16));
        pill.setBackground(pillBg);
        pill.setPadding(Ui.u(14), 0, Ui.u(14), 0);
        ImageView mag = new ImageView(this);
        mag.setImageResource(R.drawable.ic_search);
        pill.addView(mag, new LinearLayout.LayoutParams(Ui.u(14), Ui.u(14)));
        TextView ph = Ui.text(this, L.t("Szukaj", "Search"), 13, Color.WHITE, Ui.semi());
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.leftMargin = Ui.u(6);
        pill.addView(ph, plp);
        pill.setOnClickListener(v -> openDrawer(true));
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.u(32));
        pillLp.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(pill, pillLp);

        // Dock
        LinearLayout dock = new LinearLayout(this);
        dock.setBackground(Ui.glass(Ui.GLASS_DOCK, 34));
        dock.setPadding(Ui.u(10), Ui.u(14), Ui.u(10), Ui.u(14));
        for (Slot s : dockSlots()) {
            View cell = appCell(s, 60, false);
            dock.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = Ui.u(14);
        col.addView(dock, dlp);
        return col;
    }

    private View appCell(Slot s, int size, boolean label) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(new SquircleIcon(s.top, s.bottom, getDrawable(s.glyph), s.fg));
        cell.addView(icon, new LinearLayout.LayoutParams(Ui.u(size), Ui.u(size)));
        if (label) {
            TextView t = Ui.text(this, s.name, 12, Color.WHITE, Ui.medium());
            t.setShadowLayer(Ui.uf(2), 0, Ui.uf(1), 0x66000000);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.u(7);
            cell.addView(t, lp);
        }
        cell.setContentDescription(s.name);
        cell.setOnClickListener(v -> launchSlot(s));
        return cell;
    }

    private static int c(String hex) { return Color.parseColor(hex); }

    private Slot[] slots() {
        return new Slot[] {
            new Slot(L.t("Galeria", "Gallery"), R.drawable.ic_gallery, c("#FFB340"), c("#FF6A1A"), Color.WHITE,
                    category(Intent.CATEGORY_APP_GALLERY),
                    "com.android.gallery3d", "org.lineageos.gallery", "com.google.android.apps.photos"),
            new Slot(L.t("Muzyka", "Music"), R.drawable.ic_music, c("#FF6F8E"), c("#E5244E"), Color.WHITE,
                    category(Intent.CATEGORY_APP_MUSIC),
                    "org.lineageos.eleven", "com.google.android.apps.youtube.music", "com.spotify.music"),
            new Slot(L.t("Mapy", "Maps"), R.drawable.ic_maps, c("#5DD39E"), c("#1E9E60"), Color.WHITE,
                    category(Intent.CATEGORY_APP_MAPS), "com.google.android.apps.maps"),
            new Slot(L.t("Kalendarz", "Calendar"), R.drawable.ic_calendar, c("#FFFFFF"), c("#E9E9EC"), c("#E5244E"),
                    category(Intent.CATEGORY_APP_CALENDAR),
                    "org.lineageos.etar", "com.android.calendar", "com.google.android.calendar"),
            new Slot(L.t("Pliki", "Files"), R.drawable.ic_files, c("#5AAEFF"), c("#1F6FEB"), Color.WHITE,
                    null, "com.android.documentsui", "com.google.android.documentsui"),
            new Slot(L.t("Zegar", "Clock"), R.drawable.ic_clock, c("#34363E"), c("#0E0F13"), Color.WHITE,
                    new Intent(AlarmClock.ACTION_SHOW_ALARMS),
                    "com.android.deskclock", "com.google.android.deskclock"),
            new Slot(L.t("Notatki", "Notes"), R.drawable.ic_notes, c("#FFE36B"), c("#F4C000"), c("#3A2E00"),
                    new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.keep")),
                    "com.google.android.keep", "org.lineageos.notes"),
            new Slot(L.t("Ustawienia", "Settings"), R.drawable.ic_settings, c("#A3A6B0"), c("#5E616B"), Color.WHITE,
                    new Intent(Settings.ACTION_SETTINGS)),
        };
    }

    private Slot[] dockSlots() {
        return new Slot[] {
            new Slot(L.t("Telefon", "Phone"), R.drawable.ic_phone, Ui.ACCENT, Ui.ACCENT, c("#0B0C10"),
                    new Intent(Intent.ACTION_DIAL), "com.android.dialer", "com.google.android.dialer"),
            new Slot(L.t("Wiadomości", "Messages"), R.drawable.ic_messages, c("#6FA8FF"), c("#2F6BFF"), Color.WHITE,
                    category(Intent.CATEGORY_APP_MESSAGING),
                    "com.google.android.apps.messaging", "com.android.messaging"),
            new Slot(L.t("Przeglądarka", "Browser"), R.drawable.ic_browser, c("#FFFFFF"), c("#E9E9EC"), c("#2F6BFF"),
                    category(Intent.CATEGORY_APP_BROWSER), "org.lineageos.jelly", "com.android.chrome"),
            new Slot(L.t("Aparat", "Camera"), R.drawable.ic_camera, c("#C9CBD2"), c("#8A8D96"), c("#1A1B20"),
                    new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
                    "org.lineageos.aperture", "org.lineageos.snap", "com.android.camera2"),
        };
    }

    private static Intent category(String cat) {
        return Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, cat);
    }

    private void launchSlot(Slot s) {
        PackageManager pm = getPackageManager();
        for (String p : s.packages) {
            Intent i = pm.getLaunchIntentForPackage(p);
            if (i != null) { start(i); return; }
        }
        if (s.fallback != null) start(new Intent(s.fallback));
    }

    private void start(Intent i) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
        } catch (ActivityNotFoundException | SecurityException e) {
            android.widget.Toast.makeText(this, L.t("Brak aplikacji", "No app for this"), android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------- calendar

    private static final class Event {
        String title; long begin; boolean allDay; String where;
    }

    private void fillCard() {
        card.removeAllViews();
        Calendar now = Calendar.getInstance();
        List<Event> events = new ArrayList<>();
        boolean allowed = checkSelfPermission(Manifest.permission.READ_CALENDAR)
                == PackageManager.PERMISSION_GRANTED;
        if (allowed) events = todaysEvents(now);
        else if (!askedCalendar) {
            askedCalendar = true;
            requestPermissions(new String[] {Manifest.permission.READ_CALENDAR}, REQ_CALENDAR);
        }

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.BOTTOM);
        LinearLayout date = new LinearLayout(this);
        date.setOrientation(LinearLayout.VERTICAL);
        String day = new java.text.SimpleDateFormat("EEEE", L.locale()).format(now.getTime()).toUpperCase(L.locale());
        TextView dayName = Ui.text(this, day, 12, c("#FF5A5F"), Typeface700());
        dayName.setLetterSpacing(0.06f);
        date.addView(dayName);
        TextView num = Ui.text(this, String.valueOf(now.get(Calendar.DAY_OF_MONTH)), 38, Color.WHITE, Ui.semi());
        num.setLetterSpacing(-0.04f);
        date.addView(num);
        head.addView(date, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        String count = allowed ? plural(events.size()) : L.t("Kalendarz", "Calendar");
        TextView cnt = Ui.text(this, count, 13, Ui.TEXT_DIM, Ui.body());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.bottomMargin = Ui.u(4);
        head.addView(cnt, clp);
        card.addView(head);

        if (events.isEmpty()) {
            addEventRow(allowed ? L.t("Brak wydarzeń", "No events") : L.t("Pokaż wydarzenia", "Show events"),
                    allowed ? L.t("Dzień wolny", "Free day") : L.t("Zezwól na dostęp do kalendarza", "Allow calendar access"), Ui.ACCENT);
            if (!allowed) {
                card.setOnClickListener(v -> requestPermissions(
                        new String[] {Manifest.permission.READ_CALENDAR}, REQ_CALENDAR));
            }
            return;
        }
        card.setOnClickListener(v -> launchSlot(slots()[3]));
        int[] bars = {Ui.ACCENT, c("#6E7BFF")};
        for (int i = 0; i < Math.min(2, events.size()); i++) {
            Event e = events.get(i);
            String when = e.allDay ? L.t("cały dzień", "all day")
                    : DateFormat.format("HH:mm", e.begin).toString();
            if (e.where != null && !e.where.isEmpty()) when += " · " + e.where;
            addEventRow(e.title, when, bars[i]);
        }
    }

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
        TextView s = Ui.text(this, sub, 13, Ui.TEXT_DIM, Ui.body());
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

    private static String plural(int n) {
        if (!L.pl()) return n == 0 ? "No events" : n == 1 ? "1 event" : n + " events";
        if (n == 0) return "Brak wydarzeń";
        if (n == 1) return "1 wydarzenie";
        int d = n % 10, h = n % 100;
        if (d >= 2 && d <= 4 && (h < 12 || h > 14)) return n + " wydarzenia";
        return n + " wydarzeń";
    }

    private List<Event> todaysEvents(Calendar now) {
        List<Event> out = new ArrayList<>();
        Calendar start = (Calendar) now.clone();
        start.set(Calendar.HOUR_OF_DAY, 0); start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0); start.set(Calendar.MILLISECOND, 0);
        long begin = start.getTimeInMillis();
        long end = begin + 24L * 3600 * 1000;
        Uri uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
                .appendPath(Long.toString(begin)).appendPath(Long.toString(end)).build();
        String[] proj = {CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_LOCATION};
        try (Cursor cur = getContentResolver().query(uri, proj, null, null,
                CalendarContract.Instances.ALL_DAY + " DESC, " + CalendarContract.Instances.BEGIN)) {
            if (cur == null) return out;
            while (cur.moveToNext()) {
                Event e = new Event();
                e.title = cur.getString(0) == null ? L.t("(bez tytułu)", "(no title)") : cur.getString(0);
                e.begin = cur.getLong(1);
                e.allDay = cur.getInt(2) != 0;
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
        FrameLayout d = new FrameLayout(this);
        d.setBackgroundColor(0xF5050506); // the drop's black
        d.setClickable(true);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        // Grab handle: swipe down anywhere at the top of the list to close.
        View handle = new View(this);
        GradientDrawable hd = new GradientDrawable();
        hd.setColor(0x66FFFFFF);
        hd.setCornerRadius(Ui.uf(3));
        handle.setBackground(hd);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(Ui.u(40), Ui.u(5));
        hlp.gravity = Gravity.CENTER_HORIZONTAL;
        hlp.topMargin = Ui.u(2);
        col.addView(handle, hlp);

        // Search pill in the drop style: black liquid, thin rim, accent glass.
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable pb = new GradientDrawable();
        pb.setColor(0xFF0D0D0F);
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
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(52));
        slp.topMargin = Ui.u(12);
        col.addView(pill, slp);

        drawerGrid = new GridView(this);
        drawerGrid.setNumColumns(4);
        drawerGrid.setVerticalSpacing(Ui.u(22));
        drawerGrid.setVerticalScrollBarEnabled(false);
        drawerGrid.setSelector(new android.graphics.drawable.ColorDrawable(0));
        drawerGrid.setPadding(0, Ui.u(18), 0, Ui.u(24));
        drawerGrid.setClipToPadding(false);
        drawerGrid.setAdapter(adapter);
        drawerGrid.setOnItemClickListener((parent, v, pos, id) -> {
            start(adapter.getItem(pos).launch);
            closeDrawer();
        });
        drawerGrid.setOnItemLongClickListener((parent, v, pos, id) -> {
            App a = adapter.getItem(pos);
            android.widget.PopupMenu m = new android.widget.PopupMenu(this, v);
            m.getMenu().add(0, 1, 0, L.t("Dodaj do ekranu głównego", "Add to home screen"));
            m.getMenu().add(0, 2, 1, L.t("Informacje o aplikacji", "App info"));
            m.setOnMenuItemClickListener(item -> {
                if (item.getItemId() == 1) addToHome(a.launch.getComponent().flattenToString());
                else appInfo(a.pkg);
                return true;
            });
            m.show();
            return true;
        });
        col.addView(drawerGrid, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        d.addView(col, match());
        return d;
    }

    // ---------------------------------------------------------------- pages

    private void appInfo(String pkg) {
        start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", pkg, null)));
    }

    private void loadPages() {
        pages.clear();
        String raw = getSharedPreferences("home", MODE_PRIVATE).getString("pages", "[]");
        try {
            org.json.JSONArray arr = new org.json.JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONArray pg = arr.getJSONArray(i);
                List<String> list = new ArrayList<>();
                for (int j = 0; j < pg.length(); j++) list.add(pg.getString(j));
                if (!list.isEmpty()) pages.add(list);
            }
        } catch (org.json.JSONException ignored) { }
    }

    private void savePages() {
        org.json.JSONArray arr = new org.json.JSONArray();
        for (List<String> pg : pages) {
            if (pg.isEmpty()) continue;
            org.json.JSONArray a = new org.json.JSONArray();
            for (String c : pg) a.put(c);
            arr.put(a);
        }
        getSharedPreferences("home", MODE_PRIVATE).edit().putString("pages", arr.toString()).apply();
    }

    /** Adds an app to the last page, or starts a new page when that one is full. */
    private void addToHome(String component) {
        for (List<String> pg : pages) if (pg.contains(component)) {
            android.widget.Toast.makeText(this, L.t("Już jest na ekranie", "Already on home"),
                    android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        if (pages.isEmpty() || pages.get(pages.size() - 1).size() >= PAGE_SIZE) {
            pages.add(new ArrayList<>());
        }
        pages.get(pages.size() - 1).add(component);
        savePages();
        rebuildPages();
        closeDrawer();
        pager.post(() -> pager.goTo(pages.size(), true));
    }

    private void removeFromHome(String component) {
        for (List<String> pg : pages) pg.remove(component);
        savePages();
        loadPages(); // drops empty pages
        rebuildPages();
    }

    private void rebuildPages() {
        if (pages.isEmpty()) loadPages();
        while (pager.getChildCount() > 1) pager.removeViewAt(1);
        for (List<String> pg : pages) pager.addView(buildPage(pg));
        if (pager.page() >= pager.getChildCount()) pager.goTo(pager.getChildCount() - 1, false);
        updateDots();
    }

    private View buildPage(List<String> comps) {
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(4);
        PackageManager pm = getPackageManager();
        int i = 0;
        for (String comp : comps) {
            android.content.ComponentName cn = android.content.ComponentName.unflattenFromString(comp);
            if (cn == null) continue;
            android.graphics.drawable.Drawable icon = null;
            String label = null;
            for (App a : allApps) if (comp.equals(a.launch.getComponent().flattenToString())) {
                icon = a.icon; label = a.label;
            }
            try {
                if (icon == null) icon = pm.getActivityIcon(cn);
                if (label == null) label = pm.getActivityInfo(cn, 0).loadLabel(pm).toString();
            } catch (PackageManager.NameNotFoundException e) {
                continue; // uninstalled
            }
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(icon);
            cell.addView(iv, new LinearLayout.LayoutParams(Ui.u(58), Ui.u(58)));
            TextView t = Ui.text(this, label, 12, Color.WHITE, Ui.medium());
            t.setShadowLayer(Ui.uf(2), 0, Ui.uf(1), 0x66000000);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tl.topMargin = Ui.u(7);
            cell.addView(t, tl);
            final Intent launch = new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER).setComponent(cn);
            cell.setOnClickListener(v -> start(launch));
            cell.setOnLongClickListener(v -> {
                android.widget.PopupMenu m = new android.widget.PopupMenu(this, v);
                m.getMenu().add(0, 1, 0, L.t("Usuń z ekranu głównego", "Remove from home"));
                m.getMenu().add(0, 2, 1, L.t("Informacje o aplikacji", "App info"));
                m.setOnMenuItemClickListener(item -> {
                    if (item.getItemId() == 1) removeFromHome(comp);
                    else appInfo(cn.getPackageName());
                    return true;
                });
                m.show();
                return true;
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                    GridLayout.spec(i / 4), GridLayout.spec(i % 4, 1f));
            lp.width = 0;
            lp.topMargin = i >= 4 ? Ui.u(22) : 0;
            grid.addView(cell, lp);
            i++;
        }
        FrameLayout wrap = new FrameLayout(this);
        wrap.addView(grid, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return wrap;
    }

    private void updateDots() {
        if (dots == null || pager == null) return;
        dots.removeAllViews();
        int n = pager.getChildCount();
        dots.setVisibility(n > 1 ? View.VISIBLE : View.INVISIBLE);
        for (int i = 0; i < n; i++) {
            View d = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(i == pager.page() ? Color.WHITE : 0x66FFFFFF);
            d.setBackground(g);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.u(7), Ui.u(7));
            lp.leftMargin = lp.rightMargin = Ui.u(4);
            dots.addView(d, lp);
        }
    }

    /** One launcher entry, read once and kept, so opening the drawer costs nothing. */
    private static final class App {
        String label, key, pkg;
        android.graphics.drawable.Drawable icon;
        Intent launch;
    }

    private final List<App> allApps = new ArrayList<>();
    private final AppAdapter adapter = new AppAdapter();
    private volatile boolean appsDirty = true;

    /** Reads apps, labels and icons off the main thread. */
    private void loadAppsAsync() {
        if (!appsDirty) return;
        appsDirty = false;
        final PackageManager pm = getPackageManager();
        final String self = getPackageName();
        new Thread(() -> {
            Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<App> list = new ArrayList<>();
            for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
                if (ri.activityInfo.packageName.equals(self)) continue;
                App a = new App();
                a.label = ri.loadLabel(pm).toString();
                a.key = a.label.toLowerCase(L.locale());
                a.pkg = ri.activityInfo.packageName;
                a.icon = ri.loadIcon(pm);
                a.launch = new Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LAUNCHER)
                        .setClassName(a.pkg, ri.activityInfo.name);
                list.add(a);
            }
            Collator col = Collator.getInstance(L.locale());
            Collections.sort(list, (x, y) -> col.compare(x.label, y.label));
            runOnUiThread(() -> {
                allApps.clear();
                allApps.addAll(list);
                if (pager != null) rebuildPages();
                adapter.filter(search == null ? "" : search.getText().toString());
            });
        }, "zeta-apps").start();
    }

    private final android.content.BroadcastReceiver packages = new android.content.BroadcastReceiver() {
        @Override public void onReceive(android.content.Context c, Intent i) {
            appsDirty = true;
            loadAppsAsync();
        }
    };

    private void fillDrawer(String query) {
        adapter.filter(query);
    }

    /** Recycles cells, so scrolling and searching stay smooth. */
    private final class AppAdapter extends android.widget.BaseAdapter {
        private final List<App> shown = new ArrayList<>();

        void filter(String query) {
            String q = query.trim().toLowerCase(L.locale());
            shown.clear();
            for (App a : allApps) if (q.isEmpty() || a.key.contains(q)) shown.add(a);
            notifyDataSetChanged();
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
                cell.addView(icon, new LinearLayout.LayoutParams(Ui.u(56), Ui.u(56)));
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

    private void openDrawer(boolean focusSearch) {
        if (drawer.getVisibility() == View.VISIBLE) return;
        loadAppsAsync();
        search.setText("");
        drawerGrid.setSelection(0);
        drawer.setVisibility(View.VISIBLE);
        drawer.setAlpha(0f);
        drawer.setTranslationY(Ui.uf(80));
        drawer.animate().alpha(1f).translationY(0f).setDuration(260).withLayer()
                .setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
        if (focusSearch) {
            search.requestFocus();
            InputMethodManager imm = getSystemService(InputMethodManager.class);
            search.post(() -> imm.showSoftInput(search, InputMethodManager.SHOW_IMPLICIT));
        }
    }

    private void closeDrawer() {
        if (drawer.getVisibility() != View.VISIBLE) return;
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        imm.hideSoftInputFromWindow(search.getWindowToken(), 0);
        search.clearFocus();
        drawer.animate().alpha(0f).translationY(Ui.uf(60)).setDuration(180).withLayer()
                .withEndAction(() -> drawer.setVisibility(View.GONE)).start();
    }
}
