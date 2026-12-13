package com.zetaos.home;

import java.util.List;

/** Finds the icon a closing app should shrink into. Plain Java, no Android classes. */
final class TargetResolver {
    private TargetResolver() {}

    /** One icon on the home screen. */
    static final class Entry {
        final int page, index;
        /** "package/class" of a pinned app, or null for one of the first-page slots. */
        final String component;
        /** Packages this icon stands for. */
        final String[] packages;

        Entry(int page, int index, String component, String... packages) {
            this.page = page;
            this.index = index;
            this.component = component;
            this.packages = packages == null ? new String[0] : packages;
        }
    }

    /**
     * Position in {@code entries} of the best icon for the app, or -1.
     * The current page wins, then the nearest page (the lower one on a tie). On a page an
     * exact component beats the same package, which beats a slot that stands for the package.
     */
    static int find(List<Entry> entries, int currentPage, String pkg, String component) {
        if (pkg == null || entries == null) return -1;
        int best = -1;
        long bestScore = Long.MAX_VALUE;
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            int rank = rank(e, pkg, component);
            if (rank < 0) continue;
            long score = Math.abs(e.page - currentPage) * 1_000_000_000L
                    + e.page * 1_000_000L + rank * 100_000L + e.index;
            if (score < bestScore) {
                bestScore = score;
                best = i;
            }
        }
        return best;
    }

    private static int rank(Entry e, String pkg, String component) {
        if (e.component != null) {
            if (e.component.equals(component)) return 0;
            int slash = e.component.indexOf('/');
            String p = slash < 0 ? e.component : e.component.substring(0, slash);
            return p.equals(pkg) ? 1 : -1;
        }
        for (String p : e.packages) if (pkg.equals(p)) return 2;
        return -1;
    }
}
