package com.zetaos.drop;

import android.content.Context;
import android.os.LocaleList;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Switches the system language, the same way Android's own language picker does. */
final class Locales {
    private Locales() {}

    /** The list to hand to the system: the wanted language first, then the others as they were. */
    static List<Locale> order(Locale want, List<Locale> current) {
        List<Locale> out = new ArrayList<>();
        out.add(want);
        for (Locale l : current) {
            if (!l.getLanguage().equals(want.getLanguage())) out.add(l);
        }
        return out;
    }

    /**
     * Makes {@code tag} (for example "pl-PL") the first system language. The whole system
     * and every app switch; visible screens are rebuilt. Returns false when the system
     * refused, so the caller can open Android's language page instead.
     */
    static boolean set(Context c, String tag) {
        try {
            LocaleList cur = c.getResources().getConfiguration().getLocales();
            List<Locale> now = new ArrayList<>();
            for (int i = 0; i < cur.size(); i++) now.add(cur.get(i));
            List<Locale> next = order(Locale.forLanguageTag(tag), now);
            LocaleList list = new LocaleList(next.toArray(new Locale[0]));
            Class.forName("com.android.internal.app.LocalePicker")
                    .getMethod("updateLocales", LocaleList.class).invoke(null, list);
            return true;
        } catch (Throwable t) {
            ZetaPage.fail("language " + tag, t);
            return false;
        }
    }
}
