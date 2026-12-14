package com.zetaos.apps;

import android.Manifest;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Kontakty: the address book with a search, my card on top, letters, and a page for each person. */
public class ContactsActivity extends AppPage {
    /** Tests give names (and "me" as the first) instead of the address book. */
    static String[] demoContacts;
    static String demoMe, demoMeNumber;
    private String filter = "";
    private LinearLayout listBox;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ux.title(this, L.t("Kontakty", "Contacts"), Ux.pill(this, R.drawable.g_plus, true,
                () -> open(new Intent(Intent.ACTION_INSERT, ContactsContract.Contacts.CONTENT_URI))));
        if (demoContacts == null && !need(L.t("Zezwól na dostęp do kontaktów", "Allow access to contacts"), Manifest.permission.READ_CONTACTS)) return;
        EditText s = Ux.search(this, L.t("Szukaj kontaktów", "Search contacts"));
        s.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence a, int x, int y, int z) { }
            @Override public void onTextChanged(CharSequence a, int x, int y, int z) { }
            @Override public void afterTextChanged(Editable e) { filter = e.toString(); refill(); }
        });
        String me = demoMe, meNum = demoMeNumber;
        if (demoContacts == null) {
            try (Cursor c = getContentResolver().query(ContactsContract.Profile.CONTENT_URI, new String[] {ContactsContract.Profile.DISPLAY_NAME_PRIMARY}, null, null, null)) {
                if (c != null && c.moveToFirst()) me = c.getString(0);
            } catch (RuntimeException ignored) { }
        }
        if (me != null) {
            LinearLayout mine = Ux.card(this);
            Ux.row(this, mine, L.t("Ty", "Me"), 0, L.t("Moja karta", "My card"), meNum != null ? meNum : me, null, false);
        }
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        root.addView(listBox, new LinearLayout.LayoutParams(-1, -2));
        refill();
    }

    private static long id0(Cursor c) { return c.getLong(0); }

    private void refill() {
        listBox.removeAllViews();
        String last = "";
        LinearLayout g = null;
        int n = 0;
        if (demoContacts != null) {
            for (String entry : demoContacts) {
                String name = entry.split("\\|")[0], kind = entry.contains("|") ? entry.split("\\|")[1] : null;
                if (!filter.isEmpty() && !name.toLowerCase().contains(filter.toLowerCase())) continue;
                String letter = name.substring(0, 1).toUpperCase();
                if (!letter.equals(last)) { last = letter; g = group(letter); }
                Ux.row(this, g, initials(name), 0, name, kind, null, false);
                n++;
            }
            return;
        }
        java.util.Map<Long, String> kinds = new java.util.HashMap<>();
        try (Cursor k = getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, new String[] {ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.LABEL}, null, null, null)) {
            while (k != null && k.moveToNext()) if (!kinds.containsKey(k.getLong(0)))
                kinds.put(k.getLong(0), ContactsContract.CommonDataKinds.Phone.getTypeLabel(getResources(), k.getInt(1), k.getString(2)).toString());
        } catch (RuntimeException ignored) { }
        Uri u = filter.isEmpty() ? ContactsContract.Contacts.CONTENT_URI : Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(filter));
        try (Cursor c = getContentResolver().query(u, new String[] {ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
                ContactsContract.Contacts.LOOKUP_KEY}, null, null, ContactsContract.Contacts.SORT_KEY_PRIMARY + " ASC")) {
            while (c != null && c.moveToNext() && n++ < 800) {
                String name = c.getString(1) == null ? "?" : c.getString(1);
                String letter = name.substring(0, 1).toUpperCase();
                if (!letter.equals(last)) { last = letter; g = group(letter); }
                final long id = c.getLong(0);
                final String key = c.getString(2);
                Ux.row(this, g, initials(name), 0, name, kinds.get(id0(c)), null, false)
                        .setOnClickListener(v -> startActivity(new Intent(this, ContactActivity.class).putExtra("id", id).putExtra("key", key)));
            }
        } catch (RuntimeException e) {
            fail("contacts", e);
        }
        if (n == 0) { TextView t = text(L.t("Brak kontaktów", "No contacts"), 15, GRAY, body); t.setPadding(px(16), px(40), 0, 0); listBox.addView(t); }
    }

    /** A gray letter and the glass card under it. */
    private LinearLayout group(String letter) {
        TextView t = text(letter, 12, GRAY, semi);
        t.setPadding(px(6), px(12), 0, 0);
        listBox.addView(t);
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setBackground(glass(22));
        g.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        g.setClipToOutline(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = px(8);
        listBox.addView(g, lp);
        return g;
    }

    static void avatar(ZetaPage p, LinearLayout row, String name, int size) {
        TextView a = p.text(initials(name), size * 0.38f, INK, p.bold);
        a.setGravity(Gravity.CENTER);
        a.setBackground(p.goldGrad(size / 2f));
        row.addView(a, new LinearLayout.LayoutParams(p.px(size), p.px(size)));
    }
}
