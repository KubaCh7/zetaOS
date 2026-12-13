package com.zetaos.home;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class MenuPlacementTest {
    private static final float W = 1080, H = 2220, MW = 690, MH = 500, M = 33, G = 22;

    private static float[] place(float l, float t, float r, float b, float mh) {
        return MenuPlacement.place(l, t, r, b, MW, mh, W, H, 80, 60, M, G);
    }

    @Test
    public void opensBelowAndLeftAlignedForAnIconOnTheLeft() {
        float[] p = place(96, 657, 273, 834, MH);
        assertEquals(96, p[0], 0.01);
        assertEquals(834 + G, p[1], 0.01);
        assertEquals(0, p[3], 0.01); // grows from its top edge
        assertEquals((96 + 273) / 2f - 96, p[2], 0.01);
    }

    @Test
    public void rightAlignedForAnIconOnTheRight() {
        float[] p = place(805, 657, 982, 834, MH);
        assertEquals(982 - MW, p[0], 0.01);
        assertEquals(MW - (982 - (805 + 982) / 2f), p[2], 0.01);
    }

    @Test
    public void opensAboveWhenThereIsNoRoomBelow() {
        float[] p = place(96, 1900, 273, 2077, MH);
        assertEquals(1900 - G - MH, p[1], 0.01);
        assertEquals(MH, p[3], 0.01); // grows from its bottom edge
    }

    @Test
    public void staysOnTheScreen() {
        float[] left = place(-50, 400, 20, 470, MH);
        assertEquals(M, left[0], 0.01);
        float[] right = place(1060, 400, 1130, 470, MH);
        assertEquals(W - M - MW, right[0], 0.01);
        // pressed inside the status bar area: the menu still starts below the bar and its margin
        float[] top = place(400, 0, 500, 60, MH);
        assertEquals(80 + M, top[1], 0.01);
        // a menu taller than the free space starts at the top margin
        float[] tall = place(400, 1000, 500, 1100, 2400);
        assertEquals(80 + M, tall[1], 0.01);
    }

    @Test
    public void pivotStaysInsideTheMenu() {
        float[] p = place(-50, 400, 20, 470, MH);
        assertEquals(0, p[2], 0.01);
        p = place(1060, 400, 1130, 470, MH);
        assertEquals(MW, p[2], 0.01);
    }
}
