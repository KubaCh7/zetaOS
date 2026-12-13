package com.zetaos.home;

/** Where a long-press menu goes on the screen. Plain Java, no Android classes. */
final class MenuPlacement {
    private MenuPlacement() {}

    /**
     * Places a menu next to what was pressed. It opens below the anchor when there is room,
     * otherwise above it; it lines up with the anchor's left edge when the anchor is in the
     * left half of the screen, with its right edge otherwise; it never leaves the screen.
     *
     * @return {x, y, pivotX, pivotY}: top-left corner, and the point (inside the menu) it grows from
     */
    static float[] place(float al, float at, float ar, float ab, float menuW, float menuH,
            float screenW, float screenH, float insetTop, float insetBottom, float margin, float gap) {
        float cx = (al + ar) / 2f;
        float x = cx < screenW / 2f ? al : ar - menuW;
        x = Math.max(margin, Math.min(screenW - margin - menuW, x));
        float lowest = screenH - insetBottom - margin - menuH; // top of the menu when it sits at the bottom
        float highest = insetTop + margin;
        boolean below = ab + gap <= lowest;
        float y = below ? ab + gap : at - gap - menuH;
        y = Math.max(highest, Math.min(lowest, y));
        if (lowest < highest) y = highest; // taller than the screen: start at the top
        float pivotX = Math.max(0f, Math.min(menuW, cx - x));
        float pivotY = below ? 0f : menuH;
        return new float[] {x, y, pivotX, pivotY};
    }
}
