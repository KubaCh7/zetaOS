package com.zetaos.drop;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.LinearLayout;

import java.util.Locale;

/** Language: a quick Polski / English switch, the rest goes to Android's pages. */
public class LanguageActivity extends ZetaPage {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        header(L.t("Ustawienia", "Settings"), L.t("Język", "Language"));
        Locale now = Locale.getDefault();
        String name = now.getDisplayLanguage(now);
        if (!name.isEmpty()) name = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        hero(R.drawable.g_lang, name, L.t("Język systemu", "System language"));

        LinearLayout g = group();
        String lang = now.getLanguage();
        int sel = "pl".equals(lang) ? 0 : "en".equals(lang) ? 1 : -1;
        segRow(g, L.t("Szybki wybór", "Quick switch"), new String[] {"Polski", "English"}, sel, i -> {
            final String tag = i == 0 ? "pl-PL" : "en-US";
            if (Locale.getDefault().getLanguage().equals(i == 0 ? "pl" : "en")) return; // already this language
            // A moment later, so the tap is seen before every screen is rebuilt.
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (!Locales.set(getApplicationContext(), tag)) open(Settings.ACTION_LOCALE_SETTINGS);
            }, 220);
        });
        note(L.t("Zmienia język całego systemu i wszystkich aplikacji.",
                "Changes the language of the whole system and of every app."));

        g = group();
        linkRow(g, R.drawable.g_lang, L.t("Więcej języków", "More languages"), null, null, false,
                () -> open(Settings.ACTION_LOCALE_SETTINGS));
        linkRow(g, R.drawable.g_gear, L.t("Klawiatura", "Keyboard"), null, null, false,
                () -> open(Settings.ACTION_INPUT_METHOD_SETTINGS));
    }
}
