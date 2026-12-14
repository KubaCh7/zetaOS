package com.zetaos.apps;

import android.Manifest;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.provider.Telephony;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.widget.EditText;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Wiadomości: the SMS conversations on the phone, newest first. Android's own app still receives and stores new ones. */
public class MessagesActivity extends AppPage {
    private static final Map<String, String> names = new HashMap<>();
    /** Tests give rows (address or name, snippet, time text, unread 1/0) instead of the SMS database. */
    static String[][] demoThreads;
    private final List<String[]> threads = new ArrayList<>();
    private LinearLayout card;
    private String filter = "";

    static String nameOf(android.content.Context c, String number) {
        if (number == null) return "";
        String hit = names.get(number);
        if (hit != null) return hit;
        String out = number;
        try (Cursor q = c.getContentResolver().query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)),
                new String[] {ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null)) {
            if (q != null && q.moveToFirst() && q.getString(0) != null) out = q.getString(0);
        } catch (RuntimeException ignored) { }
        names.put(number, out);
        return out;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ux.title(this, L.t("Wiadomości", "Messages"), Ux.pill(this, R.drawable.g_plus, true, () -> startActivity(new Intent(this, ThreadActivity.class))));
        if (demoThreads != null) {
            for (String[] t : demoThreads) threads.add(t);
        } else {
            if (!need(L.t("Zezwól na dostęp do wiadomości", "Allow access to messages"), Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS,
                    Manifest.permission.READ_CONTACTS)) return;
            load();
        }
        EditText s = Ux.search(this, L.t("Szukaj w wiadomościach", "Search messages"));
        s.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence a, int x, int y, int z) { }
            @Override public void onTextChanged(CharSequence a, int x, int y, int z) { }
            @Override public void afterTextChanged(Editable e) { filter = e.toString().toLowerCase(); refill(); }
        });
        card = Ux.card(this);
        refill();
    }

    private void load() {
        java.util.LinkedHashSet<Long> seen = new java.util.LinkedHashSet<>();
        try (Cursor c = getContentResolver().query(Telephony.Sms.CONTENT_URI, new String[] {Telephony.Sms.THREAD_ID, Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.READ, Telephony.Sms.TYPE}, null, null, Telephony.Sms.DATE + " DESC")) {
            while (c != null && c.moveToNext() && threads.size() < 200) {
                if (!seen.add(c.getLong(0))) continue;
                threads.add(new String[] {c.getString(1), c.getString(2), DateFormat.format("HH:mm", c.getLong(3)).toString(),
                        c.getInt(4) == 0 && c.getInt(5) == 1 ? "1" : "0"});
            }
        } catch (RuntimeException e) { fail("sms", e); }
    }

    private void refill() {
        card.removeAllViews();
        int n = 0;
        for (String[] t : threads) {
            final String addr = t[0];
            String name = demoThreads != null ? addr : nameOf(this, addr);
            String snip = t[1] == null ? "" : t[1].replace('\n', ' ');
            if (!filter.isEmpty() && !name.toLowerCase().contains(filter) && !snip.toLowerCase().contains(filter)) continue;
            Ux.row(this, card, initials(name), 0, name, snip, t[2], "1".equals(t[3]))
                    .setOnClickListener(v -> startActivity(new Intent(this, ThreadActivity.class).putExtra("address", addr)));
            n++;
        }
        if (n == 0) Ux.row(this, card, null, R.drawable.g_msg, L.t("Brak wiadomości", "No messages"), null, null, false);
    }
}
