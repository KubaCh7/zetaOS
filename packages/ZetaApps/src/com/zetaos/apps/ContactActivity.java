package com.zetaos.apps;

import android.Manifest;
import android.content.ContentUris;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.widget.LinearLayout;

/** One person: the numbers, each to call or to write to. */
public class ContactActivity extends AppPage {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        long id = getIntent().getLongExtra("id", 0);
        String name = "", photoKey = getIntent().getStringExtra("key");
        try (Cursor c = getContentResolver().query(ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id),
                new String[] {ContactsContract.Contacts.DISPLAY_NAME_PRIMARY}, null, null, null)) {
            if (c != null && c.moveToFirst()) name = c.getString(0);
        } catch (RuntimeException e) { fail("contact", e); }
        header(L.t("Kontakty", "Contacts"), name);
        LinearLayout hero = new LinearLayout(this);
        hero.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        ContactsActivity.avatar(this, hero, name, 96);
        hero.setPadding(0, px(8), 0, px(8));
        root.addView(hero, fill());
        LinearLayout g = group();
        int n = 0;
        try (Cursor c = getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[] {ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.LABEL},
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID + "=?", new String[] {String.valueOf(id)}, null)) {
            while (c != null && c.moveToNext()) {
                final String num = c.getString(0);
                CharSequence kind = ContactsContract.CommonDataKinds.Phone.getTypeLabel(getResources(), c.getInt(1), c.getString(2));
                linkRow(g, R.drawable.g_phone, num, kind.toString(), L.t("Zadzwoń", "Call"), n == 0, () -> call(num));
                n++;
            }
        } catch (RuntimeException e) { fail("contact numbers", e); }
        if (n == 0) infoRow(g, R.drawable.g_phone, L.t("Brak numeru", "No number"), "");
        LinearLayout m = group();
        for (int i = 0; i < 0; i++) { }
        final Uri edit = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_LOOKUP_URI, photoKey == null ? "" : photoKey);
        linkRow(m, R.drawable.g_gear, L.t("Edytuj", "Edit"), null, null, false, () -> open(new Intent(Intent.ACTION_EDIT, ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id))));
    }

    private void call(String num) {
        if (!granted(Manifest.permission.CALL_PHONE)) { requestPermissions(new String[] {Manifest.permission.CALL_PHONE}, 8); return; }
        open(new Intent(Intent.ACTION_CALL, Uri.fromParts("tel", num, null)));
    }
}
