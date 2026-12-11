package com.zetaos.drop;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** "Ustawienia kropli": colors, size and which activities show in the drop. */
public class SettingsActivity extends Activity {

    private SharedPreferences prefs;
    private LinearLayout root;
    private float dp;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        startService(new Intent(this, DropService.class));
        prefs = Prefs.get(this);
        dp = getResources().getDisplayMetrics().density;

        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = px(20);
        root.setPadding(pad, px(28), pad, pad);
        scroll.addView(root);
        setContentView(scroll);

        TextView title = new TextView(this);
        title.setText(L.t("Kropla", "Drop"));
        title.setTextSize(30);
        title.setTypeface(Typeface.create("zeta-headline", Typeface.BOLD));
        root.addView(title);

        addSwitch(L.t("Kropla na górze", "Drop at the top"), Prefs.ENABLED);

        header(L.t("Styl systemu", "System style"));
        addChoice(Prefs.MODE, "gold",
                new String[] {"gold", "black", "color"},
                new String[] {L.t("Złoty (wszystko złote)", "Gold (everything gold)"),
                        L.t("Czarny ze złotem (czerwony i zielony przy połączeniach)",
                                "Black and gold (red and green for calls)"),
                        L.t("Kolorowy (kolory systemowe, jak w iPhonie)",
                                "Colored (system colors, like on iPhone)")});

        header(L.t("Aktywności", "Activities"));
        addSwitch(L.t("Ładowanie", "Charging"), Prefs.ACT_CHARGE);
        addSwitch(L.t("Słaba bateria", "Low battery"), Prefs.ACT_LOW);
        addSwitch(L.t("Muzyka", "Music"), Prefs.ACT_MUSIC);
        addSwitch(L.t("Powiadomienia", "Notifications"), Prefs.ACT_NOTIFICATION);
        addSwitch(L.t("Połączenia", "Calls"), Prefs.ACT_CALL);
        addSwitch(L.t("Minutnik", "Timer"), Prefs.ACT_TIMER);
        addSwitch(L.t("Głośność", "Volume"), Prefs.ACT_VOLUME);
        addSwitch(L.t("Odblokowanie", "Unlock"), Prefs.ACT_UNLOCK);

        header(L.t("Rozmiar kropli", "Drop size"));
        addChoice(Prefs.SIZE, "auto",
                new String[] {"small", "medium", "large", "auto"},
                new String[] {L.t("Mała", "Small"), L.t("Średnia", "Medium"), L.t("Duża", "Large"), "Auto"});

        header(L.t("Podgląd", "Preview"));
        addDemo(L.t("Muzyka (kropla)", "Music (drop)"), DropView.Kind.MUSIC);
        addDemo(L.t("Muzyka (karta)", "Music (card)"), DropView.Kind.MUSIC_CARD);
        addDemo(L.t("Połączenie", "Call"), DropView.Kind.CALL);
        addDemo(L.t("Powiadomienie", "Notification"), DropView.Kind.NOTIFICATION);
        addDemo(L.t("Minutnik", "Timer"), DropView.Kind.TIMER);
        addDemo(L.t("Ładowanie", "Charging"), DropView.Kind.CHARGE);
        addDemo(L.t("Słaba bateria", "Low battery"), DropView.Kind.LOW);
        addDemo(L.t("Dwie aktywności", "Two activities"), DropView.Kind.TWO);
        addDemo(L.t("Głośność", "Volume"), DropView.Kind.VOLUME);
        addDemo(L.t("Odblokowanie", "Unlock"), DropView.Kind.UNLOCK);
    }

    private int px(float v) { return Math.round(v * dp); }

    private void header(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setAllCaps(true);
        t.setLetterSpacing(0.08f);
        t.setAlpha(0.6f);
        t.setPadding(0, px(26), 0, px(6));
        root.addView(t);
    }

    private void addSwitch(String label, String key) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextSize(17);
        s.setMinHeight(px(52));
        s.setGravity(Gravity.CENTER_VERTICAL);
        s.setChecked(prefs.getBoolean(key, true));
        s.setOnCheckedChangeListener((b, on) -> prefs.edit().putBoolean(key, on).apply());
        root.addView(s, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void addChoice(String key, String def, String[] values, String[] labels) {
        RadioGroup g = new RadioGroup(this);
        String current = prefs.getString(key, def);
        for (int i = 0; i < values.length; i++) {
            RadioButton b = new RadioButton(this);
            b.setId(1000 + i);
            b.setText(labels[i]);
            b.setTextSize(17);
            b.setMinHeight(px(48));
            g.addView(b);
            if (values[i].equals(current)) b.setChecked(true);
        }
        g.setOnCheckedChangeListener((group, id) -> {
            int i = id - 1000;
            if (i >= 0 && i < values.length) prefs.edit().putString(key, values[i]).apply();
        });
        root.addView(g);
    }

    private void addDemo(String label, DropView.Kind kind) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(v -> {
            DropService s = DropService.instance;
            if (s != null) s.demo(kind);
        });
        root.addView(b, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }
}
