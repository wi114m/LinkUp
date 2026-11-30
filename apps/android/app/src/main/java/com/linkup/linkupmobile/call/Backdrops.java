package com.linkup.linkupmobile.call;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import com.linkup.linkupmobile.utils.L;

import java.util.Random;

/**
 * Фони для відеодзвінка: людина лишається, а все позаду неї розмивається (як портретний режим)
 * або замінюється сценою. Сцени малюються кодом (вертикальні, 720×1280), без файлів.
 */
public final class Backdrops {

    public static final String NONE = "none", BLUR = "blur";

    public static final class Backdrop {
        public final String id, icon, name;
        Backdrop(String id, String icon, String name) { this.id = id; this.icon = icon; this.name = name; }
        boolean isBlur() { return BLUR.equals(id); }
    }

    private static Backdrop[] all;

    private Backdrops() { }

    public static synchronized Backdrop[] all() {
        if (all == null) all = new Backdrop[]{
                new Backdrop(NONE, "🚫", L.t("Без фону")),
                new Backdrop(BLUR, "🌫️", L.t("Розмиття")),
                new Backdrop("sunset", "🌅", L.t("Захід сонця")),
                new Backdrop("space", "🌌", L.t("Космос")),
                new Backdrop("ocean", "🌊", L.t("Океан")),
                new Backdrop("neon", "🟣", L.t("Неон")),
                new Backdrop("lights", "✨", L.t("Вечірні вогні")),
        };
        return all;
    }

    public static Backdrop byId(String id) {
        if (id == null || NONE.equals(id)) return null;
        for (Backdrop b : all()) if (b.id.equals(id)) return b;
        return null;
    }

    static final int W = 720, H = 1280;

    /** Картинка сцени (для розмиття — null: фоном слугує сам кадр). */
    static Bitmap scene(String id) {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        switch (id) {
            case "sunset": sunset(c); break;
            case "space": space(c); break;
            case "ocean": ocean(c); break;
            case "neon": neon(c); break;
            case "lights": lights(c); break;
            default: return null;
        }
        return b;
    }

    private static Paint fill() { return new Paint(Paint.ANTI_ALIAS_FLAG); }

    private static void vgrad(Canvas c, int[] colors, float[] stops) {
        Paint p = fill();
        p.setShader(new LinearGradient(0, 0, 0, H, colors, stops, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, p);
    }

    private static void bokeh(Canvas c, Random r, int n, int[] palette, float minR, float maxR, float yFrom, float yTo) {
        Paint p = fill();
        for (int i = 0; i < n; i++) {
            float x = r.nextFloat() * W, y = yFrom + r.nextFloat() * (yTo - yFrom);
            float rad = minR + r.nextFloat() * (maxR - minR);
            int col = palette[r.nextInt(palette.length)];
            int a = 60 + r.nextInt(110);
            p.setShader(new RadialGradient(x, y, rad, new int[]{(col & 0xFFFFFF) | (a << 24), (col & 0xFFFFFF) | ((a / 2) << 24), col & 0xFFFFFF},
                    new float[]{0f, 0.7f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(x, y, rad, p);
        }
        p.setShader(null);
    }

    private static void sunset(Canvas c) {
        vgrad(c, new int[]{0xFF2B1B54, 0xFF7B2F7A, 0xFFE0536B, 0xFFFF9A55, 0xFFFFD27A},
                new float[]{0f, 0.32f, 0.58f, 0.78f, 1f});
        Paint sun = fill();
        sun.setShader(new RadialGradient(W / 2f, H * 0.74f, 300, new int[]{0xFFFFF3C4, 0xCCFFC26B, 0x00FF9A55},
                new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(W / 2f, H * 0.74f, 300, sun);
        Paint hill = fill();
        hill.setColor(0xFF3A1F4A);
        Path p = new Path();
        p.moveTo(0, H * 0.86f);
        p.quadTo(W * 0.3f, H * 0.80f, W * 0.55f, H * 0.87f);
        p.quadTo(W * 0.8f, H * 0.92f, W, H * 0.84f);
        p.lineTo(W, H);
        p.lineTo(0, H);
        p.close();
        c.drawPath(p, hill);
        bokeh(c, new Random(3), 10, new int[]{0xFFFFE0A0, 0xFFFFB0C8}, 18, 46, 0, H * 0.6f);
    }

    private static void space(Canvas c) {
        vgrad(c, new int[]{0xFF04061A, 0xFF0B1240, 0xFF1A0E3A}, new float[]{0f, 0.6f, 1f});
        Paint neb = fill();
        neb.setShader(new RadialGradient(W * 0.3f, H * 0.35f, 420, 0x806B3BFF, 0x006B3BFF, Shader.TileMode.CLAMP));
        c.drawCircle(W * 0.3f, H * 0.35f, 420, neb);
        neb.setShader(new RadialGradient(W * 0.75f, H * 0.65f, 380, 0x70FF3BA7, 0x00FF3BA7, Shader.TileMode.CLAMP));
        c.drawCircle(W * 0.75f, H * 0.65f, 380, neb);
        Random r = new Random(5);
        Paint star = fill();
        for (int i = 0; i < 260; i++) {
            float x = r.nextFloat() * W, y = r.nextFloat() * H, s = r.nextFloat();
            star.setColor((((int) (120 + s * 135)) << 24) | 0xFFFFFF);
            c.drawCircle(x, y, 0.6f + s * s * 2.6f, star);
        }
        Paint glow = fill();
        glow.setMaskFilter(new BlurMaskFilter(10, BlurMaskFilter.Blur.NORMAL));
        glow.setColor(0xCCFFFFFF);
        for (int i = 0; i < 8; i++) c.drawCircle(r.nextFloat() * W, r.nextFloat() * H, 4 + r.nextFloat() * 4, glow);
        Paint planet = fill();
        planet.setShader(new RadialGradient(W * 0.82f, H * 0.16f, 120, 0xFFFFB86B, 0xFF7A3B9E, Shader.TileMode.CLAMP));
        c.drawCircle(W * 0.84f, H * 0.17f, 88, planet);
    }

    private static void ocean(Canvas c) {
        vgrad(c, new int[]{0xFF8FD8FF, 0xFF4FB3E8, 0xFF1C7FC2, 0xFF0B4F86, 0xFF062E55},
                new float[]{0f, 0.35f, 0.55f, 0.8f, 1f});
        Paint rays = fill();
        rays.setShader(new LinearGradient(0, 0, 0, H * 0.8f, 0x55FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        Random r = new Random(9);
        for (int i = 0; i < 6; i++) {
            float x = r.nextFloat() * W;
            Path p = new Path();
            p.moveTo(x - 30, 0);
            p.lineTo(x + 30, 0);
            p.lineTo(x + 160 + r.nextFloat() * 80, H * 0.8f);
            p.lineTo(x + 40, H * 0.8f);
            p.close();
            c.drawPath(p, rays);
        }
        bokeh(c, new Random(10), 40, new int[]{0xFFFFFFFF, 0xFFBFEFFF}, 4, 18, H * 0.2f, H);
    }

    private static void neon(Canvas c) {
        vgrad(c, new int[]{0xFF150B2E, 0xFF3A0F5C, 0xFF0F2D5C, 0xFF07142B}, new float[]{0f, 0.4f, 0.7f, 1f});
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(10);
        line.setMaskFilter(new BlurMaskFilter(14, BlurMaskFilter.Blur.NORMAL));
        int[] cols = {0xFFFF3BD4, 0xFF27E8FF, 0xFF8A5CFF};
        for (int i = 0; i < 6; i++) {
            line.setColor(cols[i % 3]);
            float y = H * (0.15f + i * 0.14f);
            c.drawLine(-40, y + 120, W + 40, y - 120, line);
        }
        bokeh(c, new Random(12), 26, cols, 14, 52, 0, H);
    }

    private static void lights(Canvas c) {
        vgrad(c, new int[]{0xFF1E140C, 0xFF3A2516, 0xFF241710}, new float[]{0f, 0.5f, 1f});
        bokeh(c, new Random(14), 34, new int[]{0xFFFFC46B, 0xFFFFE3A3, 0xFFFF9248, 0xFFFFF1D6}, 26, 90, 0, H);
    }
}
