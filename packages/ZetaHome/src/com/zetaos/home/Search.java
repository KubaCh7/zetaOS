package com.zetaos.home;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** App search in the drawer. Plain Java, no Android classes. */
final class Search {
    private Search() {}

    private static final Pattern MARKS = Pattern.compile("\\p{M}+");

    /** Lower case without accents, so "wiadomosci" finds "Wiadomości". */
    static String fold(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD);
        n = MARKS.matcher(n).replaceAll("");
        return n.replace('ł', 'l').replace('Ł', 'L').toLowerCase(Locale.ROOT).trim();
    }

    /**
     * Which of the folded names match the query, as positions in {@code keys}: names that
     * start with the query first, then names that contain it, each group in the given order.
     * An empty query matches everything.
     */
    static List<Integer> rank(List<String> keys, String query) {
        String q = fold(query);
        List<Integer> starts = new ArrayList<>(), rest = new ArrayList<>();
        for (int i = 0; i < keys.size(); i++) {
            String k = keys.get(i);
            if (q.isEmpty() || k.startsWith(q)) starts.add(i);
            else if (k.contains(q)) rest.add(i);
        }
        starts.addAll(rest);
        return starts;
    }
}
