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
        title.setText("Kropla");
        title.setTextSize(30);
        title.setTypeface(Typeface.create("zeta-headline", Typeface.BOLD));
        root.addView(title);

        addSwitch("Kropla na górze", Prefs.ENABLED);

        header("Styl systemu");
        addChoice(Prefs.MODE, "gold",
                new String[] {"gold", "black", "color"},
                new String[] {"Złoty (wszystko złote)", "Czarny ze złotem (czerwony i zielony przy połączeniach)",
                        "Kolorowy (kolory systemowe, jak w iPhonie)"});

        header("Aktywności");
        addSwitch("Ładowanie", Prefs.ACT_CHARGE);
        addSwitch("Słaba bateria", Prefs.ACT_LOW);
        addSwitch("Muzyka", Prefs.ACT_MUSIC);
        addSwitch("Powiadomienia", Prefs.ACT_NOTIFICATION);
        addSwitch("Połączenia", Prefs.ACT_CALL);
        addSwitch("Minutnik", Prefs.ACT_TIMER);
        addSwitch("Odblokowanie", Prefs.ACT_UNLOCK);

        header("Rozmiar kropli");
        addChoice(Prefs.SIZE, "auto",
                new String[] {"small", "medium", "large", "auto"},
                new String[] {"Mała", "Średnia", "Duża", "Auto"});

        header("Podgląd");
        addDemo("Muzyka (kropla)", DropView.Kind.MUSIC);
        addDemo("Muzyka (karta)", DropView.Kind.MUSIC_CARD);
        addDemo("Połączenie", DropView.Kind.CALL);
        addDemo("Powiadomienie", DropView.Kind.NOTIFICATION);
        addDemo("Minutnik", DropView.Kind.TIMER);
        addDemo("Ładowanie", DropView.Kind.CHARGE);
        addDemo("Słaba bateria", DropView.Kind.LOW);
        addDemo("Dwie aktywności", DropView.Kind.TWO);
        addDemo("Odblokowanie", DropView.Kind.UNLOCK);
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
