package com.zetaos.apps;

import android.Manifest;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Telefon: Ulubione, Ostatnie, Kontakty, Klawiatura, Poczta głosowa. Calls themselves are handled by Android. */
public class PhoneActivity extends AppPage {
    static final int FAV = 0, RECENT = 1, CONTACTS = 2, KEYPAD = 3, VOICEMAIL = 4;
    static int tab = FAV;
    /** Tests type a number and a name instead of a finger. */
    static String demoNumber, demoName;
    private final StringBuilder number = new StringBuilder();
    private TextView shown, who;
    private android.view.View bar;
    private android.media.ToneGenerator tones;
    private String filter = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (demoNumber != null) number.append(demoNumber);
        try { tones = new android.media.ToneGenerator(android.media.AudioManager.STREAM_DTMF, 80); } catch (RuntimeException e) { fail("dtmf", e); }
        build();
    }

    @Override
    protected void onDestroy() {
        if (tones != null) tones.release();
        tones = null;
        super.onDestroy();
    }

    private void build() {
        root.removeAllViews();
        if (bar != null) overlay.removeView(bar);
        Ux.title(this, new String[] {L.t("Ulubione", "Favourites"), L.t("Ostatnie", "Recent"), L.t("Kontakty", "Contacts"),
                L.t("Klawiatura", "Keypad"), L.t("Poczta głosowa", "Voicemail")}[tab], null);
        Ux.bottomRoom(this);
        if (tab == FAV) favourites(); else if (tab == RECENT) recent(); else if (tab == CONTACTS) contacts();
        else if (tab == KEYPAD) keypad(); else voicemail();
        bar = Ux.tabBar(this, new int[] {R.drawable.g_star, R.drawable.g_clock, R.drawable.g_person, R.drawable.g_keypad, R.drawable.g_voicemail},
                tab, i -> { tab = i; build(); });
    }

    /** The system's key tone for a dial key, when the user has dial tones on. */
    private void beep(String key) {
        if (tones == null || android.provider.Settings.System.getInt(getContentResolver(), android.provider.Settings.System.DTMF_TONE_WHEN_DIALING, 1) == 0) return;
        int t;
        switch (key) {
            case "*": t = android.media.ToneGenerator.TONE_DTMF_S; break;
            case "#": t = android.media.ToneGenerator.TONE_DTMF_P; break;
            default: t = android.media.ToneGenerator.TONE_DTMF_0 + (key.charAt(0) - '0');
        }
        try { tones.startTone(t, 140); } catch (RuntimeException e) { fail("tone", e); }
    }

    private void keypad() {
        LinearLayout num = new LinearLayout(this);
        num.setOrientation(LinearLayout.VERTICAL);
        num.setGravity(Gravity.CENTER_HORIZONTAL);
        num.setPadding(0, px(22), 0, px(8));
        shown = text(number.length() == 0 ? " " : number.toString(), 32, Color.WHITE, bold);
        shown.setGravity(Gravity.CENTER);
        who = text(" ", 14, GOLD, medium);
        who.setGravity(Gravity.CENTER);
        num.addView(shown, new LinearLayout.LayoutParams(-1, -2));
        num.addView(who, new LinearLayout.LayoutParams(-1, -2));
        root.addView(num, new LinearLayout.LayoutParams(-1, -2));
        updateNumber();
        String[][] keys = {{"1", ""}, {"2", "ABC"}, {"3", "DEF"}, {"4", "GHI"}, {"5", "JKL"}, {"6", "MNO"}, {"7", "PQRS"}, {"8", "TUV"}, {"9", "WXYZ"}, {"*", ""}, {"0", "+"}, {"#", ""}};
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        int w = px(100), h = px(68), gap = px(6);
        for (String[] k : keys) {
            LinearLayout t = new LinearLayout(this);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setGravity(Gravity.CENTER);
            t.setBackground(round(0x21FFFFFF, 34));
            TextView d = text(k[0], 28, Color.WHITE, bold);
            d.setGravity(Gravity.CENTER);
            t.addView(d, new LinearLayout.LayoutParams(-1, -2));
            if (!k[1].isEmpty()) {
                TextView l = text(k[1], 10, GRAY, semi);
                l.setGravity(Gravity.CENTER);
                t.addView(l, new LinearLayout.LayoutParams(-1, -2));
            }
            t.setOnClickListener(v -> {
                beep(k[0]);
                v.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                number.append(k[0]);
                updateNumber();
            });
            if (k[0].equals("0")) t.setOnLongClickListener(v -> { number.setLength(Math.max(0, number.length() - 1)); number.append('+'); updateNumber(); return true; });
            if (k[0].equals("1")) t.setOnLongClickListener(v -> { callVoicemail(); return true; });
            GridLayout.LayoutParams p = new GridLayout.LayoutParams();
            p.width = w;
            p.height = h;
            p.setMargins(gap, gap, gap, gap);
            grid.addView(t, p);
        }
        LinearLayout wrap = new LinearLayout(this);
        wrap.setGravity(Gravity.CENTER);
        wrap.addView(grid);
        root.addView(wrap, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, px(8), 0, 0);
        row.addView(new android.view.View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        row.addView(Ux.bigGold(this, R.drawable.g_phone, 72, 32, () -> dial(number.toString())), new LinearLayout.LayoutParams(px(72), px(72)));
        LinearLayout back = new LinearLayout(this);
        back.setGravity(Gravity.CENTER);
        TextView del = text("⌫", 26, GOLD, bold);
        del.setPadding(px(18), px(10), px(18), px(10));
        del.setOnClickListener(v -> { if (number.length() > 0) number.setLength(number.length() - 1); updateNumber(); });
        del.setOnLongClickListener(v -> { number.setLength(0); updateNumber(); return true; });
        back.addView(del);
        row.addView(back, new LinearLayout.LayoutParams(0, -2, 1f));
        root.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void updateNumber() {
        shown.setText(number.length() == 0 ? " " : number.toString());
        String n = demoName != null ? demoName : (number.length() >= 3 && granted(Manifest.permission.READ_CONTACTS) ? MessagesActivity.nameOf(this, number.toString()) : "");
        who.setText(n == null || n.isEmpty() || n.equals(number.toString()) ? " " : n);
    }

    private void dial(String n) {
        if (n.isEmpty()) return;
        if (!granted(Manifest.permission.CALL_PHONE)) { requestPermissions(new String[] {Manifest.permission.CALL_PHONE}, 8); return; }
        open(new Intent(Intent.ACTION_CALL, Uri.fromParts("tel", n, null)));
    }

    private void recent() {
        if (!need(L.t("Zezwól na dostęp do historii połączeń", "Allow access to the call log"), Manifest.permission.READ_CALL_LOG)) return;
        LinearLayout g = Ux.card(this);
        int n = 0;
        try (Cursor c = getContentResolver().query(CallLog.Calls.CONTENT_URI, new String[] {CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME,
                CallLog.Calls.TYPE, CallLog.Calls.DATE}, null, null, CallLog.Calls.DATE + " DESC")) {
            while (c != null && c.moveToNext() && n < 60) {
                final String num = c.getString(0);
                String name = c.getString(1) == null || c.getString(1).isEmpty() ? num : c.getString(1);
                int type = c.getInt(2);
                String kind = type == CallLog.Calls.MISSED_TYPE ? L.t("Nieodebrane", "Missed") : type == CallLog.Calls.OUTGOING_TYPE ? L.t("Wychodzące", "Outgoing") : L.t("Przychodzące", "Incoming");
                Ux.row(this, g, initials(name), 0, name, kind, DateFormat.format("d.MM HH:mm", c.getLong(3)).toString(), type == CallLog.Calls.MISSED_TYPE)
                        .setOnClickListener(v -> dial(num));
                n++;
            }
        } catch (RuntimeException e) { fail("call log", e); }
        if (n == 0) Ux.row(this, g, null, R.drawable.g_phone, L.t("Brak połączeń", "No calls"), null, null, false);
    }

    private void favourites() {
        if (!need(L.t("Zezwól na dostęp do kontaktów", "Allow access to contacts"), Manifest.permission.READ_CONTACTS)) return;
        LinearLayout g = Ux.card(this);
        int n = 0;
        try (Cursor c = getContentResolver().query(ContactsContract.Contacts.CONTENT_URI, new String[] {ContactsContract.Contacts._ID,
                ContactsContract.Contacts.DISPLAY_NAME_PRIMARY, ContactsContract.Contacts.LOOKUP_KEY}, ContactsContract.Contacts.STARRED + "=1", null,
                ContactsContract.Contacts.SORT_KEY_PRIMARY + " ASC")) {
            while (c != null && c.moveToNext()) {
                final long id = c.getLong(0);
                final String key = c.getString(2);
                Ux.row(this, g, initials(c.getString(1)), 0, c.getString(1), null, null, false)
                        .setOnClickListener(v -> startActivity(new Intent(this, ContactActivity.class).putExtra("id", id).putExtra("key", key)));
                n++;
            }
        } catch (RuntimeException e) { fail("favourites", e); }
        if (n == 0) Ux.row(this, g, null, R.drawable.g_phone, L.t("Brak ulubionych", "No favourites"), null, null, false);
    }

    private void callVoicemail() {
        if (!granted(Manifest.permission.CALL_PHONE)) { requestPermissions(new String[] {Manifest.permission.CALL_PHONE}, 8); return; }
        open(new Intent(Intent.ACTION_CALL, Uri.fromParts("voicemail", "", null)));
    }

    private void voicemail() {
        LinearLayout g = Ux.card(this);
        Ux.row(this, g, null, R.drawable.g_voicemail, L.t("Odsłuchaj pocztę głosową", "Listen to voicemail"),
                L.t("Dzwoni na numer poczty głosowej operatora", "Calls your carrier's voicemail number"), null, false)
                .setOnClickListener(v -> callVoicemail());
        TextView hint = text(L.t("Na klawiaturze przytrzymaj 1, żeby zadzwonić tu od razu.", "On the keypad, hold 1 to call it right away."), 13, GRAY, body);
        hint.setPadding(px(6), px(14), px(6), 0);
        root.addView(hint, new LinearLayout.LayoutParams(-1, -2));
    }

    private void contacts() {
        if (!need(L.t("Zezwól na dostęp do kontaktów", "Allow access to contacts"), Manifest.permission.READ_CONTACTS)) return;
        android.widget.EditText s = Ux.search(this, L.t("Szukaj kontaktów", "Search contacts"));
        s.setText(filter);
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        root.addView(box, new LinearLayout.LayoutParams(-1, -2));
        s.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence a, int x, int y, int z) { }
            @Override public void onTextChanged(CharSequence a, int x, int y, int z) { }
            @Override public void afterTextChanged(android.text.Editable e) { filter = e.toString(); fillContacts(box); }
        });
        fillContacts(box);
    }

    private void fillContacts(LinearLayout box) {
        box.removeAllViews();
        Uri u = filter.isEmpty() ? ContactsContract.Contacts.CONTENT_URI : Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(filter));
        String last = "";
        LinearLayout g = null;
        int n = 0;
        try (Cursor c = getContentResolver().query(u, new String[] {ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                ContactsContract.Contacts.LOOKUP_KEY}, null, null, ContactsContract.Contacts.SORT_KEY_PRIMARY + " ASC")) {
            while (c != null && c.moveToNext() && n++ < 800) {
                String name = c.getString(1) == null ? "?" : c.getString(1);
                String letter = name.substring(0, 1).toUpperCase();
                if (!letter.equals(last)) {
                    last = letter;
                    TextView l = text(letter, 13, GRAY, semi);
                    l.setPadding(px(6), px(14), 0, px(6));
                    box.addView(l, new LinearLayout.LayoutParams(-1, -2));
                    g = Ux.card(this);
                    ((android.view.ViewGroup) g.getParent()).removeView(g);
                    box.addView(g, new LinearLayout.LayoutParams(-1, -2));
                }
                final long id = c.getLong(0);
                final String key = c.getString(2);
                Ux.row(this, g, initials(name), 0, name, null, null, false)
                        .setOnClickListener(v -> startActivity(new Intent(this, ContactActivity.class).putExtra("id", id).putExtra("key", key)));
            }
        } catch (RuntimeException e) { fail("contacts tab", e); }
        if (n == 0) {
            LinearLayout e = Ux.card(this);
            ((android.view.ViewGroup) e.getParent()).removeView(e);
            box.addView(e, new LinearLayout.LayoutParams(-1, -2));
            Ux.row(this, e, null, R.drawable.g_person, L.t("Brak kontaktów", "No contacts"), null, null, false);
        }
    }
}
