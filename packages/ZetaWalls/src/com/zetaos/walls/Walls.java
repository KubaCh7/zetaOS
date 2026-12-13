package com.zetaos.walls;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import java.util.Random;

/**
 * The zetaOS wallpapers, drawn in code (no pictures in the APK). Id 0 is the system default
 * (the gold one from the ROM); 1..6 are drawn here. Every wallpaper is a pure function of its
 * id and size, so the grid, the preview and the result on the phone always match.
 */
final class Walls {
    private Walls() {}

    static final int DEFAULT = 0;
    static final int COUNT = 7;

    static final int GOLD = 0xFFF2D18F, GOLD_DEEP = 0xFFB88E52, INK = 0xFF050506;

    static String name(int id) {
        switch (id) {
            case 0: return L.t("Złota", "Gold");
            case 1: return L.t("Czarne fale", "Black waves");
            case 2: return L.t("Złoty zmierzch", "Golden dusk");
            case 3: return L.t("Szkło", "Glass");
            case 4: return L.t("Bursztyn", "Amber");
            case 5: return L.t("Północ", "Midnight");
            default: return L.t("Warstwice", "Contours");
        }
    }

    /** One of the drawn wallpapers (1..COUNT-1) at the given size. */
    static Bitmap render(int id, int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        switch (id) {
            case 1: waves(c, w, h); break;
            case 2: dusk(c, w, h); break;
            case 3: glass(c, w, h); break;
            case 4: amber(c, w, h); break;
            case 5: midnight(c, w, h); break;
            default: contours(c, w, h); break;
        }
        return b;
    }

    private static Paint paint() {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setDither(true);
        return p;
    }

    private static int alpha(int color, float a) {
        return ((Math.round(255 * Math.max(0f, Math.min(1f, a))) & 0xFF) << 24) | (color & 0x00FFFFFF);
    }

    private static void fill(Canvas c, int w, int h, int... colors) {
        Paint p = paint();
        p.setShader(new LinearGradient(0, 0, 0, h, colors, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
    }

    private static void glow(Canvas c, float x, float y, float r, int color, float a) {
        Paint p = paint();
        p.setShader(new RadialGradient(x, y, r, alpha(color, a), alpha(color, 0f), Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, p);
    }

    /** 1. Black waves: vertical gold ribbons that flow down the screen, like the default. */
    private static void waves(Canvas c, int w, int h) {
        fill(c, w, h, INK, 0xFF120E08, INK);
        int n = 6;
        for (int k = 0; k < n; k++) {
            float t = k / (float) (n - 1);
            float base = w * (0.05f + 0.95f * t);
            float amp = w * (0.14f + 0.05f * (k % 3));
            float freq = (float) (2 * Math.PI / (h * (0.85f + 0.12f * (k % 2))));
            float phase = k * 1.3f;
            Path ribbon = new Path();
            Path edge = new Path();
            for (int y = -8; y <= h + 8; y += 8) {
                float x = base + amp * (float) Math.sin(y * freq + phase)
                        + amp * 0.35f * (float) Math.sin(y * freq * 2.3f + phase * 1.7f);
                if (y == -8) { ribbon.moveTo(x, y); edge.moveTo(x, y); } else { ribbon.lineTo(x, y); edge.lineTo(x, y); }
            }
            ribbon.lineTo(w * 1.4f, h + 8);
            ribbon.lineTo(w * 1.4f, -8);
            ribbon.close();
            Paint p = paint();
            p.setShader(new LinearGradient(base - amp, 0, base + w * 0.35f, 0,
                    alpha(GOLD, 0.05f + 0.06f * k), alpha(GOLD_DEEP, 0.0f), Shader.TileMode.CLAMP));
            c.drawPath(ribbon, p);
            Paint e = paint();
            e.setStyle(Paint.Style.STROKE);
            e.setStrokeWidth(Math.max(2f, w / 360f));
            e.setShader(new LinearGradient(0, 0, 0, h, new int[] {alpha(GOLD, 0.15f), alpha(0xFFFCEBC4, 0.95f), alpha(GOLD, 0.25f)},
                    new float[] {0f, 0.5f + 0.1f * (k % 3 - 1), 1f}, Shader.TileMode.CLAMP));
            c.drawPath(edge, e);
        }
        glow(c, w * 0.78f, h * 0.3f, w * 0.9f, GOLD, 0.16f);
    }

    /** 2. Golden dusk: a warm horizon with layered hills. */
    private static void dusk(Canvas c, int w, int h) {
        fill(c, w, h, INK, 0xFF1B140A, 0xFF7A5A2C, 0xFFE2B66B);
        glow(c, w * 0.5f, h * 0.74f, w * 0.9f, 0xFFFFE9B8, 0.55f);
        for (int k = 0; k < 4; k++) {
            float y0 = h * (0.66f + 0.075f * k);
            float amp = h * (0.035f - 0.004f * k);
            Path hill = new Path();
            hill.moveTo(0, h);
            for (int x = 0; x <= w; x += 8) {
                float y = y0 + amp * (float) Math.sin(x * (2 * Math.PI) / (w * (1.1f + 0.3f * k)) + k * 1.7f)
                        + amp * 0.5f * (float) Math.sin(x * (2 * Math.PI) / (w * 0.43f) + k * 0.6f);
                hill.lineTo(x, y);
            }
            hill.lineTo(w, h);
            hill.close();
            Paint p = paint();
            p.setColor(alpha(INK, 0.35f + 0.2f * k));
            c.drawPath(hill, p);
            Paint rim = paint();
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(Math.max(1.5f, w / 540f));
            rim.setColor(alpha(0xFFFCEBC4, 0.28f - 0.05f * k));
            Path line = new Path(hill);
            c.drawPath(line, rim);
        }
    }

    /** 3. Glass: dark base, soft glows and tilted frosted slabs with bright rims. */
    private static void glass(Canvas c, int w, int h) {
        Paint bg = paint();
        bg.setShader(new LinearGradient(0, 0, w, h, 0xFF08080A, 0xFF1F1A12, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, bg);
        glow(c, w * 0.2f, h * 0.22f, w * 0.85f, 0xFFE9C987, 0.55f);
        glow(c, w * 0.85f, h * 0.55f, w * 0.8f, 0xFFD98A5B, 0.40f);
        glow(c, w * 0.3f, h * 0.88f, w * 0.9f, 0xFFB89A5A, 0.45f);
        float[][] slabs = {
            {0.30f, 0.26f, 0.62f, 0.30f, -14}, {0.72f, 0.46f, 0.58f, 0.26f, 10},
            {0.34f, 0.68f, 0.66f, 0.28f, 6}, {0.80f, 0.86f, 0.5f, 0.22f, -18},
        };
        for (float[] s : slabs) {
            c.save();
            c.rotate(s[4], w * s[0], h * s[1]);
            float sw = w * s[2], sh = h * s[3];
            RectF r = new RectF(w * s[0] - sw / 2, h * s[1] - sh / 2, w * s[0] + sw / 2, h * s[1] + sh / 2);
            float rad = Math.min(sw, sh) * 0.22f;
            Paint f = paint();
            f.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom, 0x38FFFFFF, 0x0EFFFFFF, Shader.TileMode.CLAMP));
            c.drawRoundRect(r, rad, rad, f);
            Paint rim = paint();
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(Math.max(2f, w / 400f));
            rim.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom, 0x8CFFFFFF, 0x10FFFFFF, Shader.TileMode.CLAMP));
            c.drawRoundRect(r, rad, rad, rim);
            c.restore();
        }
    }

    /** 4. Amber: a slanted gold-to-brown gradient with soft light streaks. */
    private static void amber(Canvas c, int w, int h) {
        Paint bg = paint();
        bg.setShader(new LinearGradient(0, 0, w, h, new int[] {0xFFF6D690, 0xFFC48A3A, 0xFF5A3A14, 0xFF1A0F05},
                new float[] {0f, 0.35f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, bg);
        float[][] streaks = {{0.1f, 0.14f, 0.16f}, {0.42f, 0.09f, 0.10f}, {0.62f, 0.2f, 0.07f}, {0.9f, 0.05f, 0.12f}};
        for (float[] s : streaks) {
            Path p = new Path();
            float x = w * s[0], wd = w * s[1];
            p.moveTo(x, -h * 0.1f);
            p.lineTo(x + wd, -h * 0.1f);
            p.lineTo(x + wd - w * 0.9f, h * 1.1f);
            p.lineTo(x - w * 0.9f, h * 1.1f);
            p.close();
            Paint f = paint();
            f.setShader(new LinearGradient(0, 0, 0, h, alpha(0xFFFFF1CC, s[2]), alpha(0xFFFFF1CC, 0f), Shader.TileMode.CLAMP));
            c.drawPath(p, f);
        }
        Paint vignette = paint();
        vignette.setShader(new RadialGradient(w * 0.5f, h * 0.45f, h * 0.75f, 0x00000000, 0x99000000, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, vignette);
    }

    /** 5. Midnight: near black with a gold halo and a scatter of dust. */
    private static void midnight(Canvas c, int w, int h) {
        fill(c, w, h, 0xFF020203, 0xFF0A0806, 0xFF020203);
        glow(c, w * 0.5f, h * 0.24f, w * 1.0f, GOLD, 0.45f);
        glow(c, w * 0.5f, h * 0.24f, w * 0.38f, 0xFFFFF1CC, 0.30f);
        Paint ring = paint();
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(Math.max(1.5f, w / 600f));
        for (int k = 1; k <= 5; k++) {
            ring.setColor(alpha(GOLD, 0.28f / k));
            c.drawCircle(w * 0.5f, h * 0.24f, w * (0.16f + 0.17f * k), ring);
        }
        Random rnd = new Random(5);
        Paint dot = paint();
        for (int i = 0; i < 140; i++) {
            float x = rnd.nextFloat() * w, y = rnd.nextFloat() * h;
            float near = 1f - Math.min(1f, (float) Math.hypot(x - w * 0.5f, y - h * 0.24f) / (h * 0.7f));
            dot.setColor(alpha(GOLD, 0.15f + 0.6f * near * rnd.nextFloat()));
            c.drawCircle(x, y, (0.7f + 1.8f * rnd.nextFloat()) * (w / 1080f), dot);
        }
    }

    /** 6. Contours: thin gold lines that flow around a bright point, like a map of heights. */
    private static void contours(Canvas c, int w, int h) {
        fill(c, w, h, INK, 0xFF0E0B07);
        glow(c, w * 0.8f, h * 0.78f, w * 1.1f, GOLD_DEEP, 0.38f);
        int n = 30;
        for (int k = 0; k < n; k++) {
            float t = k / (float) (n - 1);
            float y0 = h * (0.04f + 0.92f * t);
            Path p = new Path();
            for (int x = -8; x <= w + 8; x += 8) {
                float u = x / (float) w;
                float y = y0 + h * 0.05f * (float) Math.sin(u * 5.2f + t * 7f) * (0.4f + t)
                        + h * 0.03f * (float) Math.sin(u * 11f - t * 5f)
                        - h * 0.09f * (float) Math.exp(-((u - 0.78f) * (u - 0.78f)) * 9f) * (0.4f + t);
                if (x == -8) p.moveTo(x, y); else p.lineTo(x, y);
            }
            Paint l = paint();
            l.setStyle(Paint.Style.STROKE);
            l.setStrokeWidth(Math.max(1.6f, w / 420f));
            float a = 0.10f + 0.80f * t * t;
            l.setShader(new LinearGradient(0, 0, w, 0, alpha(GOLD, a * 0.35f), alpha(0xFFFCEBC4, a), Shader.TileMode.CLAMP));
            c.drawPath(p, l);
        }
    }
}
