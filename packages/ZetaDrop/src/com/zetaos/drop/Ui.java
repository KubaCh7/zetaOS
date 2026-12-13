package com.zetaos.drop;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.provider.Settings;
import android.view.animation.AnimationUtils;

/** Colours, the accent and the spring shared by the zetaOS controls (switch, slider, segments, tiles). */
final class Ui {
    private Ui() {}

    /**
     * Fingerprint of the sources this build was made from (assets/zeta_src.txt, written by
     * tools/build_apk.sh), or "" when the build has none. The phone tests compare it with
     * the repository to tell whether the phone runs the code under test.
     */
    static String srcHash(Context c) {
        try (java.io.InputStream in = c.getAssets().open("zeta_src.txt")) {
            byte[] b = new byte[64];
            int n = in.read(b);
            return n <= 0 ? "" : new String(b, 0, n, java.nio.charset.StandardCharsets.US_ASCII).trim();
        } catch (java.io.IOException | RuntimeException e) {
            return "";
        }
    }

    static final int CARD = 0x17FFFFFF, LIQ = 0x59000000, SEP = 0x1FFFFFFF;
    static final int GRAY = 0xFF8E8E93, CHEV = 0xFF5A5A5E;
    static final int G1 = 0xFFF0D79E, G2 = 0xFFA8844F, GOLD = 0xFFF2D18F, INK = 0xFF1F170A;

    static float clamp01(float v) { return v < 0f ? 0f : v > 1f ? 1f : v; }

    /** Mixes two colours channel by channel, t = 0 gives a, t = 1 gives b. */
    static int lerpColor(int a, int b, float t) {
        t = clamp01(t);
        int aa = Color.alpha(a), ar = Color.red(a), ag = Color.green(a), ab = Color.blue(a);
        return Color.argb(Math.round(aa + (Color.alpha(b) - aa) * t), Math.round(ar + (Color.red(b) - ar) * t),
                Math.round(ag + (Color.green(b) - ag) * t), Math.round(ab + (Color.blue(b) - ab) * t));
    }

    /** Seconds since the last frame, capped so one late frame does not make things jump. */
    static float dt(long now, long last) {
        if (last == 0) return 1f / 60f;
        return Math.max(0.001f, Math.min(1f / 30f, (now - last) / 1000f));
    }

    static long now() { return AnimationUtils.currentAnimationTimeMillis(); }

    /** True when animations are switched off in developer options: controls then jump. */
    static boolean animOff(Context c) {
        try {
            return Settings.Global.getFloat(c.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * A damped spring moved one frame at a time: what makes the controls feel like liquid.
     * Nothing is allocated after it is created.
     */
    static final class Spring {
        float x, v, target;

        Spring(float at) { x = target = at; }

        /** Moves on by dt seconds. True while it is still moving. */
        boolean step(float dt, float stiffness, float damping) {
            float h = dt * 0.5f; // two half steps: stable also when a frame is late
            for (int i = 0; i < 2; i++) {
                v += (-stiffness * (x - target) - damping * v) * h;
                x += v * h;
            }
            if (Math.abs(x - target) < 0.001f && Math.abs(v) < 0.01f) {
                x = target;
                v = 0f;
                return false;
            }
            return true;
        }

        void snap(float to) {
            x = target = to;
            v = 0f;
        }
    }

    /**
     * The accent of the chosen system style (Settings > Kropla): gold for the gold and black
     * styles, the picked colour for "custom", green switches in the colour style.
     */
    static final class Accent {
        private Accent() {}

        /** Left and right colour of filled parts. */
        static int a1 = G1, a2 = G2;
        /** Flat colour of a switch that is on, or 0 to use the gradient. */
        static int toggleFlat;
        /** Thumb colour of a switch that is on, and of text on a filled part. */
        static int ink = INK;
        /** Goes up whenever the accent changes, so views know to rebuild their shaders. */
        static int stamp;

        static void load(SharedPreferences p) {
            int o1 = a1, o2 = a2, of = toggleFlat, oi = ink;
            String mode = Prefs.mode(p);
            a1 = G1;
            a2 = G2;
            toggleFlat = 0;
            ink = INK;
            if ("custom".equals(mode)) {
                int c = Prefs.accent(p);
                a1 = DropView.Palette.mix(c, 0xFFFFFFFF, 0.28f);
                a2 = DropView.Palette.mix(c, 0xFF000000, 0.32f);
            } else if ("color".equals(mode)) {
                toggleFlat = 0xFF30D158;
                ink = 0xFFFFFFFF;
            }
            if (o1 != a1 || o2 != a2 || of != toggleFlat || oi != ink) stamp++;
        }
    }
}
