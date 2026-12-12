package com.zetaos.drop;

import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.LinearLayout;

/** Powiadomienia: do not disturb, lock screen, dots, the drop. */
public class NotificationsActivity extends ZetaPage {

    private Toggle dnd;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        header(L.t("Ustawienia", "Settings"), L.t("Powiadomienia", "Notifications"));

        LinearLayout g = group();
        dnd = toggleRow(g, R.drawable.g_moon, L.t("Nie przeszkadzać", "Do not disturb"),
                L.t("Wycisza wszystko poza ważnymi", "Silences all but important"), false, on -> {
                    int f = on ? NotificationManager.INTERRUPTION_FILTER_PRIORITY : NotificationManager.INTERRUPTION_FILTER_ALL;
                    NotificationManager nm = getSystemService(NotificationManager.class);
                    NotifListener l = NotifListener.instance;
                    if (l != null) l.requestInterruptionFilter(f);
                    else if (nm.isNotificationPolicyAccessGranted()) nm.setInterruptionFilter(f);
                    else open("android.settings.ZEN_MODE_SETTINGS");
                });
        linkRow(g, R.drawable.g_timer, L.t("Harmonogram ciszy", "Quiet schedule"), null, null, false,
                () -> open("android.settings.ZEN_MODE_SETTINGS"));

        g = group();
        SharedPreferences p = Prefs.get(this);
        toggleRow(g, R.drawable.g_drop, L.t("Pokazuj w kropli", "Show in the drop"),
                L.t("Nowe powiadomienie wypływa z kropli", "New notifications pour out of the drop"),
                p.getBoolean(Prefs.ACT_NOTIFICATION, true), on -> p.edit().putBoolean(Prefs.ACT_NOTIFICATION, on).apply());
        toggleRow(g, R.drawable.g_lock, L.t("Na ekranie blokady", "On lock screen"), null,
                secOn("lock_screen_show_notifications", 1), on -> secPut("lock_screen_show_notifications", on ? 1 : 0));
        toggleRow(g, R.drawable.g_apps, L.t("Kropki na ikonach", "Icon dots"), null,
                secOn("notification_badging", 1), on -> secPut("notification_badging", on ? 1 : 0));

        g = group();
        linkRow(g, R.drawable.g_clock, L.t("Historia powiadomień", "Notification history"), null, null, false,
                () -> open("android.settings.NOTIFICATION_HISTORY"));
        linkRow(g, R.drawable.g_bell, L.t("Powiadomienia aplikacji", "App notifications"),
                L.t("Wybierz aplikację w Aplikacjach", "Pick an app in Apps"), null, false,
                () -> startActivity(new Intent(this, AppsActivity.class)));
        linkRow(g, R.drawable.g_gear, L.t("Więcej ustawień powiadomień", "More notification settings"), null, null, false,
                () -> open("android.settings.NOTIFICATION_SETTINGS"));
    }

    @Override
    protected void onResume() {
        super.onResume();
        NotificationManager nm = getSystemService(NotificationManager.class);
        dnd.set(nm.getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL);
    }
}
