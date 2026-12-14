package com.zetaos.apps;

import android.Manifest;
import android.database.Cursor;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Telephony;
import android.telephony.SmsManager;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;

/** One conversation: the messages as bubbles, and a box to write a new one. */
public class ThreadActivity extends AppPage {
    private String address;
    private EditText to, input;
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        address = getIntent().getStringExtra("address");
        header(L.t("Wiadomości", "Messages"), address == null ? L.t("Nowa wiadomość", "New message") : MessagesActivity.nameOf(this, address));
        if (!need(L.t("Zezwól na dostęp do wiadomości", "Allow access to messages"), Manifest.permission.READ_SMS, Manifest.permission.SEND_SMS)) return;
        if (address == null) {
            to = box(L.t("Do (numer)", "To (number)"));
            to.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
            to.setSingleLine(true);
            to.requestFocus();
            root.addView(to, new LinearLayout.LayoutParams(-1, px(48)));
        }
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list, fill());
        input = box(L.t("Napisz wiadomość", "Write a message"));
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_AUTO_CORRECT);
        input.setMaxLines(4);
        LinearLayout send = new LinearLayout(this);
        send.setGravity(Gravity.CENTER_VERTICAL);
        send.addView(input, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView go = text(L.t("Wyślij", "Send"), 15, INK, semi);
        go.setBackground(goldGrad(24));
        go.setGravity(Gravity.CENTER);
        go.setPadding(px(18), px(14), px(18), px(14));
        go.setOnClickListener(v -> send());
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-2, -2);
        gl.leftMargin = px(8);
        send.addView(go, gl);
        // Pinned to the bottom of the window, so it rides on top of the system keyboard.
        send.setPadding(px(16), px(10), px(16), px(10));
        send.setBackgroundColor(0xF2000000);
        overlay.addView(send, new android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        root.setPadding(root.getPaddingLeft(), root.getPaddingTop(), root.getPaddingRight(), px(96));
        load();
    }

    private EditText box(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(GRAY);
        e.setTextColor(Color.WHITE);
        e.setTextSize(15);
        e.setBackground(glass(24));
        e.setPadding(px(18), px(12), px(18), px(12));
        return e;
    }

    private void load() {
        list.removeAllViews();
        if (address == null) return;
        try (Cursor c = getContentResolver().query(Telephony.Sms.CONTENT_URI, new String[] {Telephony.Sms.BODY, Telephony.Sms.DATE, Telephony.Sms.TYPE},
                Telephony.Sms.ADDRESS + "=?", new String[] {address}, Telephony.Sms.DATE + " ASC")) {
            while (c != null && c.moveToNext()) bubble(c.getString(0), c.getLong(1), c.getInt(2) != Telephony.Sms.MESSAGE_TYPE_INBOX);
        } catch (RuntimeException e) { fail("thread", e); }
        final ScrollView s = (ScrollView) root.getParent();
        s.post(() -> s.fullScroll(ScrollView.FOCUS_DOWN));
    }

    private void bubble(String msg, long when, boolean mine) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(mine ? Gravity.END : Gravity.START);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackground(mine ? goldGrad(20) : glass(20));
        col.setPadding(px(14), px(10), px(14), px(8));
        col.addView(text(msg == null ? "" : msg, 15, mine ? INK : Color.WHITE, medium));
        TextView t = text(DateFormat.format("d.MM HH:mm", when).toString(), 11, mine ? 0xFF5A4520 : GRAY, body);
        t.setPadding(0, px(3), 0, 0);
        col.addView(t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.leftMargin = mine ? px(60) : 0;
        lp.rightMargin = mine ? 0 : px(60);
        row.addView(col, lp);
        LinearLayout.LayoutParams rl = fill();
        rl.topMargin = px(8);
        list.addView(row, rl);
    }

    private void send() {
        String num = address != null ? address : to.getText().toString().trim();
        String msg = input.getText().toString();
        if (num.isEmpty() || msg.isEmpty()) return;
        try {
            SmsManager sm = SmsManager.getDefault();
            ArrayList<String> parts = sm.divideMessage(msg);
            sm.sendMultipartTextMessage(num, null, parts, null, null);
            if (address == null) address = num;
            bubble(msg, System.currentTimeMillis(), true);
            input.setText("");
        } catch (RuntimeException e) {
            fail("send sms", e);
        }
    }
}
