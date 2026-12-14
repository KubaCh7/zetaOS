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

/** Telefon: a keypad that dials, the last calls and the favourites. Calls themselves are handled by Android. */
public class PhoneActivity extends AppPage {
    static int tab;
    /** Tests type a number and a name instead of a finger. */
    static String demoNumber, demoName;
    private final StringBuilder number = new StringBuilder();
    private TextView shown, who;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (demoNumber != null) number.append(demoNumber);
        build();
    }

    private void build() {
        root.removeAllViews();
        Ux.title(this, L.t("Telefon", "Phone"), null);
        Ux.seg(this, new String[] {L.t("Klawiatura", "Keypad"), L.t("Ostatnie", "Recent"), L.t("Ulubione", "Favourites")}, tab,
                i -> { tab = i; root.postDelayed(this::build, 260); });
        if (tab == 0) keypad(); else if (tab == 1) recent(); else favourites();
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
            t.setOnClickListener(v -> { number.append(k[0]); updateNumber(); });
            if (k[0].equals("0")) t.setOnLongClickListener(v -> { number.append('+'); updateNumber(); return true; });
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
}
