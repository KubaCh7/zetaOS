package com.zetaos.drop;

import android.app.KeyguardManager;
import android.app.admin.DevicePolicyManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Zabezpieczenia: lock state card, screen lock, fingerprint, privacy switches. */
public class SecurityActivity extends ZetaPage {

    private TextView[] hero;
    private TextView lock;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        header(L.t("Ustawienia", "Settings"), L.t("Zabezpieczenia", "Security"));
        hero = hero(R.drawable.g_shield, "", "");

        LinearLayout g = group();
        lock = linkRow(g, R.drawable.g_lock, L.t("Blokada ekranu", "Screen lock"), null, "", false,
                () -> open(DevicePolicyManager.ACTION_SET_NEW_PASSWORD));
        linkRow(g, R.drawable.g_finger, L.t("Odcisk palca", "Fingerprint"), null, null, false,
                () -> open("android.settings.FINGERPRINT_ENROLL"));

        section(L.t("Ekran blokady", "Lock screen"));
        g = group();
        toggleRow(g, R.drawable.g_bell, L.t("Powiadomienia na blokadzie", "Notifications on lock screen"), null,
                secOn("lock_screen_show_notifications", 1), on -> secPut("lock_screen_show_notifications", on ? 1 : 0));
        toggleRow(g, R.drawable.g_eye, L.t("Treść powiadomień", "Notification content"),
                L.t("Pokaż, co jest w środku", "Show what's inside"),
                secOn("lock_screen_allow_private_notifications", 1),
                on -> secPut("lock_screen_allow_private_notifications", on ? 1 : 0));
        toggleRow(g, R.drawable.g_key, L.t("Pokazuj wpisywane hasła", "Show passwords"), null,
                sysOn(Settings.System.TEXT_SHOW_PASSWORD, 1), on -> sysPut(Settings.System.TEXT_SHOW_PASSWORD, on ? 1 : 0));

        section(L.t("Prywatność", "Privacy"));
        g = group();
        linkRow(g, R.drawable.g_shield, L.t("Uprawnienia aplikacji", "App permissions"), null, null, false,
                () -> open("android.intent.action.MANAGE_PERMISSIONS"));
        linkRow(g, R.drawable.g_location, L.t("Lokalizacja", "Location"), null, null, false,
                () -> open(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        linkRow(g, R.drawable.g_apps, L.t("Instalowanie nieznanych aplikacji", "Install unknown apps"), null, null, false,
                () -> open(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES));
        linkRow(g, R.drawable.g_eye, L.t("Więcej prywatności", "More privacy"), null, null, false,
                () -> open(Settings.ACTION_PRIVACY_SETTINGS));

        g = group();
        DevicePolicyManager dpm = getSystemService(DevicePolicyManager.class);
        int enc = dpm == null ? 0 : dpm.getStorageEncryptionStatus();
        infoRow(g, R.drawable.g_storage, L.t("Szyfrowanie", "Encryption"),
                enc >= DevicePolicyManager.ENCRYPTION_STATUS_ACTIVE ? L.t("Włączone", "On") : L.t("Wyłączone", "Off"));
        linkRow(g, R.drawable.g_gear, L.t("Więcej zabezpieczeń", "More security"), null, null, false,
                () -> open(Settings.ACTION_SECURITY_SETTINGS));
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean secure = getSystemService(KeyguardManager.class).isDeviceSecure();
        hero[0].setText(secure ? L.t("Chroniony", "Protected") : L.t("Bez blokady", "No lock"));
        hero[1].setText(L.t("Poprawki: ", "Patch: ") + Build.VERSION.SECURITY_PATCH);
        lock.setText(secure ? L.t("Wł.", "On") : L.t("Brak", "None"));
    }
}
