package com.zetaos.drop;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import zt.Shot;

/** The liquid glass controls on their own: switch, segments, slider, at rest and in motion. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 30, qualifiers = "w411dp-h845dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class KitRenderTest {
    private Activity host;
    private LinearLayout col;
    private float dp;

    @Before
    public void setUp() {
        Shot.realAnimations();
        host = Robolectric.buildActivity(Activity.class).setup().get();
        dp = host.getResources().getDisplayMetrics().density;
        col = new LinearLayout(host);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(0xFF2A2622);
        col.setPadding(px(20), px(20), px(20), px(20));
        host.setContentView(col, new ViewGroup.LayoutParams(1080, 2000));
        Shot.watch(col);
    }

    @org.junit.After
    public void tearDown() {
        Shot.unwatchAll();
    }

    private int px(float v) { return Math.round(v * dp); }

    private void label(String s) {
        TextView t = new TextView(host);
        t.setText(s);
        t.setTextColor(0xFF8E8E93);
        t.setTextSize(12);
        t.setPadding(0, px(14), 0, px(6));
        col.addView(t);
    }

    private static void touch(View v, int action, float x, float y) {
        long now = SystemClock.uptimeMillis();
        MotionEvent e = MotionEvent.obtain(now, now, action, x, y, 0);
        v.dispatchTouchEvent(e);
        e.recycle();
    }

    @Test
    public void controls() {
        label("switch: off, on, half way");
        LinearLayout row = new LinearLayout(host);
        row.setGravity(Gravity.CENTER_VERTICAL);
        Toggle off = new Toggle(host, false), on = new Toggle(host, true), mid = new Toggle(host, false);
        for (Toggle t : new Toggle[] {off, on, mid}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(px(50), px(30));
            lp.rightMargin = px(24);
            row.addView(t, lp);
        }
        col.addView(row);

        label("segments: at rest, sliding");
        Segmented rest = new Segmented(host, new String[] {"15 s", "30 s", "1 min", "2 min"}, 1, px(3), px(11), 13, 0xFF8E8E93);
        rest.setBackground(ZetaPageRound.dark(px(14)));
        col.addView(rest, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(40)));
        Segmented slide = new Segmented(host, new String[] {"Polski", "English"}, 0, px(3), px(11), 13, 0xFF8E8E93);
        slide.setBackground(ZetaPageRound.dark(px(14)));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(40));
        sl.topMargin = px(10);
        col.addView(slide, sl);
        final int[] picked = {-1};
        slide.setListener(i -> picked[0] = i);

        label("volume: silent, low, high. brightness: dim, bright. being dragged fast");
        Slider[] s = {
            new Slider(host, R.drawable.g_speaker, 0f), new Slider(host, R.drawable.g_speaker, 0.3f),
            new Slider(host, R.drawable.g_speaker, 0.8f), new Slider(host, R.drawable.g_sun, 0.15f),
            new Slider(host, R.drawable.g_sun, 0.9f), new Slider(host, R.drawable.g_speaker, 0.4f),
        };
        for (Slider x : s) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(48));
            lp.bottomMargin = px(10);
            col.addView(x, lp);
        }
        final float[] heard = {-1f};
        final boolean[] done = {false};
        s[5].setListener((v, d) -> { heard[0] = v; done[0] = d; });
        Shot.settle();

        // set the last switch in motion and stop half way
        mid.set(true);
        Shot.advance(96);
        // tap the second segment and stop while the pill is on its way
        touch(slide, MotionEvent.ACTION_DOWN, slide.getWidth() * 0.75f, 10);
        touch(slide, MotionEvent.ACTION_UP, slide.getWidth() * 0.75f, 10);
        assertEquals(1, picked[0]);
        Shot.advance(64);
        // drag the last slider to the right, quickly
        Slider d = s[5];
        float y = d.getHeight() / 2f, x0 = d.getWidth() * 0.4f;
        touch(d, MotionEvent.ACTION_DOWN, x0, y);
        for (int i = 1; i <= 6; i++) {
            Shot.advance(16);
            touch(d, MotionEvent.ACTION_MOVE, x0 + i * 55, y);
        }
        assertTrue("slider did not move: " + heard[0], heard[0] > 0.45f);
        assertFalse(done[0]);
        Bitmap b = Shot.render(col, 0xFF000000);
        Shot.save(b, "kit");

        touch(d, MotionEvent.ACTION_UP, x0 + 330, y);
        assertTrue(done[0]);
        Shot.advance(900);
        Shot.save(Shot.render(col, 0xFF000000), "kit_settled");
        assertTrue(mid.on);

        // a vertical swipe that starts on a slider must not change it: the page scrolls
        float before = s[1].value();
        touch(s[1], MotionEvent.ACTION_DOWN, 300, y);
        for (int i = 1; i <= 6; i++) touch(s[1], MotionEvent.ACTION_MOVE, 304, y + i * 40);
        touch(s[1], MotionEvent.ACTION_CANCEL, 304, y + 240);
        assertEquals(before, s[1].value(), 0.0001f);
    }

    /** A plain dark rounded background, like the bar behind the segments on a page. */
    static final class ZetaPageRound {
        static android.graphics.drawable.GradientDrawable dark(float r) {
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setColor(0x47000000);
            g.setCornerRadius(r);
            return g;
        }
    }
}
