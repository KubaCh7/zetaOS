package com.zetaos.apps;

import java.util.Locale;

/** Tiny translation helper: Polish when the phone is set to Polish, English otherwise. */
final class L {
    private L() {}

    static boolean pl() { return "pl".equals(Locale.getDefault().getLanguage()); }

    static String t(String pl, String en) { return pl() ? pl : en; }

    static Locale locale() { return Locale.getDefault(); }
}
