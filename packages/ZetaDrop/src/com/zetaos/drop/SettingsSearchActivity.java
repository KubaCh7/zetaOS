package com.zetaos.drop;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

/** Settings search in the drop style: finds our pages and Android's, in Polish and English. */
public class SettingsSearchActivity extends ZetaPage {

    private static final class Entry {
        final String title, path, words;
        final int icon;
        final Runnable open;
        Entry(String title, String path, int icon, String words, Runnable open) {
            this.title = title; this.path = path; this.icon = icon; this.open = open;
            this.words = norm(title + " " + path + " " + words);
        }
    }

    private final List<Entry> all = new ArrayList<>();
    private LinearLayout results;
    private EditText field;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        header(L.t("Ustawienia", "Settings"), L.t("Szukaj", "Search"));
        index();

        LinearLayout pill = new LinearLayout(this);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable pb = round(0x33000000, 24);
        pb.setStroke(px(1.5f), GOLD);
        pill.setBackground(pb);
        pill.setPadding(px(16), 0, px(12), 0);
        pill.addView(glyph(R.drawable.g_search, GOLD), new LinearLayout.LayoutParams(px(20), px(20)));
        field = new EditText(this);
        field.setHint(L.t("Wi-Fi, jasność, dzwonek…", "Wi-Fi, brightness, ringtone…"));
        field.setHintTextColor(GRAY);
        field.setTextColor(0xFFFFFFFF);
        field.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        field.setTypeface(medium);
        field.setBackground(null);
        field.setSingleLine(true);
        field.setPadding(px(12), 0, 0, 0);
        field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        field.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { show(s.toString()); }
        });
        field.setOnEditorActionListener((v, a, e) -> {
            if (!shown.isEmpty()) shown.get(0).open.run();
            return true;
        });
        pill.addView(field, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        root.addView(pill, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, px(50)));

        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        root.addView(results, fill());
        show("");

        field.requestFocus();
        field.postDelayed(() -> getSystemService(InputMethodManager.class)
                .showSoftInput(field, InputMethodManager.SHOW_IMPLICIT), 150);
    }

    private final List<Entry> shown = new ArrayList<>();

    private void show(String q) {
        listing = true; // result rows come and go with every letter
        String n = norm(q).trim();
        shown.clear();
        if (n.isEmpty()) {
            for (Entry e : all) if (shown.size() < 6) shown.add(e);
        } else {
            List<Entry> starts = new ArrayList<>();
            for (Entry e : all) {
                boolean hit = true;
                for (String w : n.split("\\s+")) if (!e.words.contains(w)) { hit = false; break; }
                if (!hit) continue;
                if (norm(e.title).startsWith(n)) starts.add(e); else shown.add(e);
            }
            shown.addAll(0, starts);
        }
        results.removeAllViews();
        TextView label = text((n.isEmpty() ? L.t("Popularne", "Popular")
                : shown.isEmpty() ? L.t("Brak wyników", "No results") : L.t("Wyniki", "Results")).toUpperCase(L.locale()),
                12, GRAY, semi);
        label.setLetterSpacing(0.06f);
        label.setPadding(px(16), px(24), 0, px(0));
        results.addView(label);
        if (shown.isEmpty()) {
            LinearLayout g = groupIn(results);
            linkRow(g, R.drawable.g_gear, L.t("Szukaj w ustawieniach Androida", "Search Android settings"),
                    q, null, false, () -> open("com.android.settings.action.SETTINGS_SEARCH"));
            return;
        }
        LinearLayout g = groupIn(results);
        for (int i = 0; i < Math.min(shown.size(), 30); i++) {
            Entry e = shown.get(i);
            linkRow(g, e.icon, e.title, e.path, null, i == 0 && !n.isEmpty(), e.open);
        }
    }

    private LinearLayout groupIn(LinearLayout parent) {
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setBackground(glass(22));
        g.setClipToOutline(true);
        LinearLayout.LayoutParams lp = fill();
        lp.topMargin = px(12);
        parent.addView(g, lp);
        return g;
    }

    static String norm(String s) {
        String d = Normalizer.normalize(s.toLowerCase(java.util.Locale.ROOT), Normalizer.Form.NFD);
        return d.replaceAll("\\p{M}", "").replace('ł', 'l');
    }

    private void add(String pl, String en, String pathPl, String pathEn, int icon, String words, Runnable open) {
        all.add(new Entry(L.t(pl, en), L.t(pathPl, pathEn), icon, pl + " " + en + " " + words, open));
    }

    private void act(String pl, String en, String pathPl, String pathEn, int icon, String words, String action) {
        add(pl, en, pathPl, pathEn, icon, words, () -> open(action));
    }

    private void index() {
        Runnable drop = () -> startActivity(new Intent(this, SettingsActivity.class));
        Runnable sound = () -> startActivity(new Intent(this, SoundActivity.class));
        add("Kropla", "Drop", "Styl, kolor, animacje", "Style, color, animations", R.drawable.g_drop,
                "dynamic island wyspa styl zloty czarny kolorowy wlasny kolor animacja rozmiar", drop);
        add("Wi-Fi", "Wi-Fi", "Sieć i internet", "Network", R.drawable.g_wifi, "siec internet wifi wlan", () -> startActivity(new Intent(this, WifiActivity.class)));
        add("Bluetooth", "Bluetooth", "Połączone urządzenia", "Connected devices", R.drawable.g_bt,
                "sluchawki glosnik parowanie bt", () -> startActivity(new Intent(this, BluetoothActivity.class)));
        add("Głośność", "Volume", "Dźwięk", "Sound", R.drawable.g_speaker, "glosnosc muzyka multimedia ciszej glosniej", sound);
        add("Dzwonek", "Ringtone", "Dźwięk", "Sound", R.drawable.g_phone, "dzwonek melodia polaczenie wibracje", sound);
        act("Nie przeszkadzać", "Do not disturb", "Dźwięk", "Sound", R.drawable.g_moon, "cisza dnd wyciszenie", "android.settings.ZEN_MODE_SETTINGS");
        add("Powiadomienia", "Notifications", "Ustawienia", "Settings", R.drawable.g_bell, "powiadomienia alerty", () -> startActivity(new Intent(this, NotificationsActivity.class)));
        add("Jasność", "Brightness", "Wyświetlacz", "Display", R.drawable.g_sun, "jasnosc ekran adaptacyjna", () -> startActivity(new Intent(this, DisplayActivity.class)));
        add("Wyświetlacz", "Display", "Ekran", "Screen", R.drawable.g_display, "ekran wygaszanie czcionka rozmiar obracanie", () -> startActivity(new Intent(this, DisplayActivity.class)));
        add("Tryb ciemny", "Dark theme", "Wyświetlacz", "Display", R.drawable.g_moon, "ciemny motyw dark", () -> startActivity(new Intent(this, DisplayActivity.class)));
        add("Tapeta", "Wallpaper", "Wygląd", "Look", R.drawable.g_display, "tapeta tlo wallpaper",
                () -> open(Intent.createChooser(new Intent(Intent.ACTION_SET_WALLPAPER), L.t("Tapeta", "Wallpaper"))));
        add("Bateria", "Battery", "Zużycie energii", "Power use", R.drawable.g_battery, "bateria energia procent temperatura", () -> startActivity(new Intent(this, BatteryActivity.class)));
        add("Oszczędzanie baterii", "Battery saver", "Bateria", "Battery", R.drawable.g_low, "oszczedzanie tryb", () -> startActivity(new Intent(this, BatteryActivity.class)));
        act("Pamięć", "Storage", "Urządzenie", "Device", R.drawable.g_apps, "pamiec miejsce pliki storage", Settings.ACTION_INTERNAL_STORAGE_SETTINGS);
        add("Aplikacje", "Apps", "Wszystkie aplikacje", "All apps", R.drawable.g_apps, "aplikacje apki odinstaluj", () -> startActivity(new Intent(this, AppsActivity.class)));
        act("Domyślne aplikacje", "Default apps", "Aplikacje", "Apps", R.drawable.g_apps, "domyslne przegladarka launcher ekran glowny", Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS);
        act("Uprawnienia", "Permissions", "Prywatność", "Privacy", R.drawable.g_lock, "uprawnienia aparat mikrofon", Settings.ACTION_PRIVACY_SETTINGS);
        add("Zabezpieczenia", "Security", "Blokada, odcisk palca", "Lock, fingerprint", R.drawable.g_shield, "blokada ekranu pin haslo wzor odcisk palca security", () -> startActivity(new Intent(this, SecurityActivity.class)));
        act("Prywatność", "Privacy", "Zabezpieczenia", "Security", R.drawable.g_lock, "prywatnosc", Settings.ACTION_PRIVACY_SETTINGS);
        act("Lokalizacja", "Location", "Prywatność", "Privacy", R.drawable.g_location, "gps lokalizacja", Settings.ACTION_LOCATION_SOURCE_SETTINGS);
        act("Tryb samolotowy", "Airplane mode", "Sieć", "Network", R.drawable.g_plane, "samolot", Settings.ACTION_AIRPLANE_MODE_SETTINGS);
        act("Dane mobilne", "Mobile data", "Sieć", "Network", R.drawable.g_wifi, "dane lte sim internet roaming", Settings.ACTION_DATA_ROAMING_SETTINGS);
        act("Hotspot", "Hotspot", "Sieć", "Network", R.drawable.g_wifi, "hotspot tethering udostepnianie", "android.settings.TETHER_SETTINGS");
        act("NFC", "NFC", "Połączone urządzenia", "Connected devices", R.drawable.g_bt, "nfc platnosci", Settings.ACTION_NFC_SETTINGS);
        act("Konta", "Accounts", "Synchronizacja", "Sync", R.drawable.g_info, "konto google synchronizacja", Settings.ACTION_SYNC_SETTINGS);
        act("Ułatwienia dostępu", "Accessibility", "System", "System", R.drawable.g_info, "dostepnosc", Settings.ACTION_ACCESSIBILITY_SETTINGS);
        act("Język", "Language", "System", "System", R.drawable.g_lang, "jezyk polski angielski", Settings.ACTION_LOCALE_SETTINGS);
        act("Klawiatura", "Keyboard", "System", "System", R.drawable.g_lang, "klawiatura pisanie", Settings.ACTION_INPUT_METHOD_SETTINGS);
        act("Data i godzina", "Date and time", "System", "System", R.drawable.g_clock, "data godzina strefa czas", Settings.ACTION_DATE_SETTINGS);
        add("O telefonie", "About phone", "zetaOS 1.0", "zetaOS 1.0", R.drawable.g_info, "wersja telefon model android ram procesor", () -> startActivity(new Intent(this, AboutActivity.class)));
        act("Opcje programisty", "Developer options", "System", "System", R.drawable.g_gear, "programista debugowanie usb adb", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
    }
}
