package com.linkup.linkupmobile.call;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

import java.util.Random;

/**
 * Намальовані частини AR-масок (без файлів-картинок: усе малюється кодом при виборі маски).
 * Кожен спрайт — прозора картинка з об'ємом: градієнти, відблиски, м'яке сяйво.
 */
final class MaskArt {

    static final int DOG_EAR = 1, DOG_NOSE = 2, DOG_TONGUE = 3, CAT_EAR = 4, CAT_NOSE = 5, WHISKERS = 6, BLUSH = 7,
            BUNNY_EAR = 8, BUNNY_TEETH = 9, HORN = 10, EYE_GLOW = 11, EMBER = 12, HALO = 13, SPARKLE = 14,
            ANTLER = 15, RED_NOSE = 16, SNOWFLAKE = 17, VISOR = 18, SCANLINE = 19, HEART = 20, FLAME = 21,
            SMOKE = 22, DOMINO = 23, FRECKLES = 24;

    private MaskArt() { }

    static Bitmap draw(int id) {
        switch (id) {
            case DOG_EAR: return dogEar();
            case DOG_NOSE: return dogNose();
            case DOG_TONGUE: return tongue();
            case CAT_EAR: return catEar();
            case CAT_NOSE: return catNose();
            case WHISKERS: return whiskers();
            case BLUSH: return glow(128, new int[]{0x8CFF5C8A, 0x40FF5C8A, 0x00FF5C8A});
            case BUNNY_EAR: return bunnyEar();
            case BUNNY_TEETH: return teeth();
            case HORN: return horn();
            case EYE_GLOW: return glow(128, new int[]{0xFFFFE08A, 0xE6FF5A1E, 0x66FF1E00, 0x00FF0000});
            case EMBER: return glow(48, new int[]{0xFFFFF1B8, 0xFFFF9A1F, 0x66FF4A00, 0x00FF2A00});
            case HALO: return halo();
            case SPARKLE: return sparkle();
            case ANTLER: return antler();
            case RED_NOSE: return redNose();
            case SNOWFLAKE: return snowflake();
            case VISOR: return visor();
            case SCANLINE: return scanline();
            case HEART: return heart();
            case FLAME: return glow(96, new int[]{0xFFFFFBD0, 0xFFFFC23A, 0xD9FF6A00, 0x66E62E00, 0x00C01E00});
            case SMOKE: return glow(96, new int[]{0x59D9D9DE, 0x33A6A6AD, 0x00808088});
            case DOMINO: return domino();
            case FRECKLES: return freckles();
        }
        return Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888);
    }

    private static Paint fill() {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        return p;
    }

    private static Paint stroke(float w, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(color);
        return p;
    }

    /** М'яка кругла пляма / сяйво. */
    private static Bitmap glow(int size, int[] colors) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = fill();
        float[] stops = new float[colors.length];
        for (int i = 0; i < colors.length; i++) stops[i] = i / (float) (colors.length - 1);
        p.setShader(new RadialGradient(size / 2f, size / 2f, size / 2f, colors, stops, Shader.TileMode.CLAMP));
        c.drawCircle(size / 2f, size / 2f, size / 2f, p);
        return b;
    }

    /** Відблиск: білий напівпрозорий овал. */
    private static void shine(Canvas c, float l, float t, float r, float b, int alpha) {
        Paint p = fill();
        p.setColor(Color.argb(alpha, 255, 255, 255));
        p.setMaskFilter(new BlurMaskFilter(Math.max(1f, (r - l) * 0.18f), BlurMaskFilter.Blur.NORMAL));
        c.drawOval(new RectF(l, t, r, b), p);
    }

    private static void shadowed(Canvas c, Path path, Paint fill, float blur) {
        Paint sh = fill();
        sh.setColor(0x55000000);
        sh.setMaskFilter(new BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL));
        c.save();
        c.translate(0, blur * 0.4f);
        c.drawPath(path, sh);
        c.restore();
        c.drawPath(path, fill);
    }

    // ───────── песик ─────────

    private static Bitmap dogEar() {
        int w = 220, h = 340;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Path ear = new Path();
        ear.moveTo(110, 14);
        ear.cubicTo(175, 10, 206, 70, 200, 150);
        ear.cubicTo(196, 230, 172, 300, 118, 322);
        ear.cubicTo(70, 330, 30, 300, 22, 240);
        ear.cubicTo(12, 160, 30, 60, 110, 14);
        ear.close();
        Paint f = fill();
        f.setShader(new LinearGradient(0, 0, w, h, 0xFF8A5530, 0xFF4A2A12, Shader.TileMode.CLAMP));
        shadowed(c, ear, f, 10);
        Path inner = new Path();
        inner.moveTo(110, 60);
        inner.cubicTo(150, 70, 168, 130, 160, 200);
        inner.cubicTo(154, 255, 136, 290, 112, 296);
        inner.cubicTo(84, 296, 64, 262, 60, 210);
        inner.cubicTo(56, 140, 74, 72, 110, 60);
        inner.close();
        Paint fi = fill();
        fi.setShader(new LinearGradient(0, 60, 0, 300, 0xFFB57A47, 0xFF8C5631, Shader.TileMode.CLAMP));
        c.drawPath(inner, fi);
        c.drawPath(ear, stroke(4, 0x553A1E08));
        shine(c, 46, 70, 86, 170, 60);
        return b;
    }

    private static Bitmap dogNose() {
        int w = 240, h = 170;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Path n = new Path();
        n.moveTo(120, 152);
        n.cubicTo(60, 150, 14, 110, 18, 64);
        n.cubicTo(22, 24, 70, 12, 120, 14);
        n.cubicTo(170, 12, 218, 24, 222, 64);
        n.cubicTo(226, 110, 180, 150, 120, 152);
        n.close();
        Paint f = fill();
        f.setShader(new RadialGradient(100, 60, 150, 0xFF3A3A3E, 0xFF070708, Shader.TileMode.CLAMP));
        shadowed(c, n, f, 8);
        Paint nos = fill();
        nos.setColor(0xFF000000);
        c.drawOval(new RectF(68, 86, 108, 112), nos);
        c.drawOval(new RectF(132, 86, 172, 112), nos);
        shine(c, 70, 30, 140, 62, 150);
        shine(c, 150, 36, 176, 52, 90);
        return b;
    }

    private static Bitmap tongue() {
        int w = 150, h = 230;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Path t = new Path();
        t.moveTo(18, 0);
        t.lineTo(132, 0);
        t.cubicTo(136, 70, 140, 150, 118, 194);
        t.cubicTo(100, 228, 50, 228, 32, 194);
        t.cubicTo(10, 150, 14, 70, 18, 0);
        t.close();
        Paint f = fill();
        f.setShader(new LinearGradient(0, 0, 0, h, 0xFFE84870, 0xFFFF7FA2, Shader.TileMode.CLAMP));
        shadowed(c, t, f, 6);
        c.drawLine(75, 18, 75, 150, stroke(5, 0x66B0204A));
        shine(c, 30, 70, 58, 160, 70);
        return b;
    }

    // ───────── котик ─────────

    private static Bitmap catEar() {
        int w = 230, h = 250;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Path ear = new Path();
        ear.moveTo(14, 238);
        ear.cubicTo(30, 150, 70, 50, 104, 18);
        ear.quadTo(118, 6, 130, 20);
        ear.cubicTo(166, 60, 204, 150, 216, 238);
        ear.quadTo(115, 214, 14, 238);
        ear.close();
        Paint f = fill();
        f.setShader(new LinearGradient(0, 0, 0, h, 0xFFF0A048, 0xFFB8601E, Shader.TileMode.CLAMP));
        shadowed(c, ear, f, 8);
        Path in = new Path();
        in.moveTo(56, 222);
        in.cubicTo(70, 160, 92, 90, 116, 56);
        in.cubicTo(142, 92, 164, 160, 176, 222);
        in.quadTo(116, 206, 56, 222);
        in.close();
        Paint fi = fill();
        fi.setShader(new LinearGradient(0, 56, 0, 222, 0xFFFF9EBB, 0xFFFFC7D6, Shader.TileMode.CLAMP));
        c.drawPath(in, fi);
        Paint fur = stroke(3.5f, 0xE6FFFFFF);
        Random r = new Random(7);
        for (int i = 0; i < 9; i++) {
            float x = 80 + r.nextFloat() * 72, y = 200 - r.nextFloat() * 50;
            c.drawLine(x, y, x + (r.nextFloat() - 0.5f) * 18, y - 22 - r.nextFloat() * 16, fur);
        }
        shine(c, 40, 120, 70, 200, 50);
        return b;
    }

    private static Bitmap catNose() {
        int w = 130, h = 100;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Path n = new Path();
        n.moveTo(14, 18);
        n.quadTo(65, 0, 116, 18);
        n.quadTo(118, 30, 70, 86);
        n.quadTo(65, 92, 60, 86);
        n.quadTo(12, 30, 14, 18);
        n.close();
        Paint f = fill();
        f.setShader(new LinearGradient(0, 0, 0, h, 0xFFFF9DBA, 0xFFE85C88, Shader.TileMode.CLAMP));
        shadowed(c, n, f, 5);
        shine(c, 34, 14, 70, 32, 160);
        return b;
    }

    private static Bitmap whiskers() {
        int w = 260, h = 130;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float[][] lines = {{250, 52, 130, 30, 8, 18}, {250, 66, 130, 64, 6, 66}, {250, 80, 130, 100, 8, 116}};
        Paint dark = stroke(11, 0x66000000);
        Paint white = stroke(6.5f, 0xFFFFFFFF);
        for (float[] l : lines) {
            Path p = new Path();
            p.moveTo(l[0], l[1]);
            p.quadTo(l[2], l[3], l[4], l[5]);
            c.drawPath(p, dark);
            c.drawPath(p, white);
        }
        return b;
    }

    // ───────── зайчик ─────────

    private static Bitmap bunnyEar() {
        int w = 140, h = 440;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Path ear = new Path();
        ear.moveTo(70, 432);
        ear.cubicTo(22, 430, 10, 300, 14, 180);
        ear.cubicTo(18, 70, 40, 10, 70, 10);
        ear.cubicTo(100, 10, 122, 70, 126, 180);
        ear.cubicTo(130, 300, 118, 430, 70, 432);
        ear.close();
        Paint f = fill();
        f.setShader(new LinearGradient(0, 0, w, 0, 0xFFFFFFFF, 0xFFE4E0EC, Shader.TileMode.CLAMP));
        shadowed(c, ear, f, 8);
        c.drawPath(ear, stroke(3, 0x40806A90));
        Path in = new Path();
        in.moveTo(70, 400);
        in.cubicTo(44, 396, 38, 300, 40, 190);
        in.cubicTo(42, 100, 54, 48, 70, 48);
        in.cubicTo(86, 48, 98, 100, 100, 190);
        in.cubicTo(102, 300, 96, 396, 70, 400);
        in.close();
        Paint fi = fill();
        fi.setShader(new LinearGradient(0, 48, 0, 400, 0xFFFFB3CA, 0xFFFFD6E2, Shader.TileMode.CLAMP));
        c.drawPath(in, fi);
        shine(c, 22, 80, 40, 260, 120);
        return b;
    }

    private static Bitmap teeth() {
        int w = 130, h = 100;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint f = fill();
        f.setShader(new LinearGradient(0, 0, 0, h, 0xFFFFFFFF, 0xFFF1EEE6, Shader.TileMode.CLAMP));
        RectF l = new RectF(14, 0, 63, 88), r = new RectF(67, 0, 116, 88);
        Path p = new Path();
        p.addRoundRect(l, new float[]{4, 4, 4, 4, 16, 16, 16, 16}, Path.Direction.CW);
        p.addRoundRect(r, new float[]{4, 4, 4, 4, 16, 16, 16, 16}, Path.Direction.CW);
        shadowed(c, p, f, 5);
        c.drawPath(p, stroke(3, 0x66A09A90));
        shine(c, 22, 10, 36, 50, 160);
        shine(c, 75, 10, 89, 50, 160);
        return b;
    }

    // ───────── демон ─────────

    private static Bitmap horn() {
        int w = 160, h = 240;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Path p = new Path();
        p.moveTo(22, 232);
        p.cubicTo(8, 150, 40, 60, 128, 12);
        p.cubicTo(100, 70, 104, 150, 138, 232);
        p.quadTo(80, 214, 22, 232);
        p.close();
        Paint f = fill();
        f.setShader(new LinearGradient(0, h, 120, 0, new int[]{0xFF6E0A0A, 0xFFC4161C, 0xFFFF5A3C},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        shadowed(c, p, f, 8);
        Paint ring = stroke(4, 0x40000000);
        for (int i = 1; i <= 4; i++) {
            float y = 232 - i * 40;
            c.drawLine(28 + i * 10, y, 124 - i * 2, y + 8, ring);
        }
        Path hl = new Path();
        hl.moveTo(40, 200);
        hl.cubicTo(34, 140, 60, 80, 112, 30);
        c.drawPath(hl, stroke(5, 0x55FFFFFF));
        return b;
    }

    // ───────── ангел ─────────

    private static Bitmap halo() {
        int w = 400, h = 160;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        RectF o = new RectF(40, 40, 360, 120);
        Paint g = stroke(34, 0x80FFD54F);
        g.setMaskFilter(new BlurMaskFilter(22, BlurMaskFilter.Blur.NORMAL));
        c.drawOval(o, g);
        Paint ring = stroke(15, 0xFFFFC107);
        ring.setShader(new LinearGradient(0, 40, 0, 120, 0xFFFFF6C2, 0xFFFFB300, Shader.TileMode.CLAMP));
        c.drawOval(o, ring);
        c.drawArc(new RectF(52, 46, 348, 112), 200, 120, false, stroke(4, 0xCCFFFFFF));
        return b;
    }

    private static Bitmap sparkle() {
        int s = 72;
        Bitmap b = glow(s, new int[]{0xCCFFF6D0, 0x40FFE38A, 0x00FFD54F});
        Canvas c = new Canvas(b);
        Path p = new Path();
        float m = s / 2f;
        p.moveTo(m, 4);
        p.quadTo(m + 5, m - 5, s - 4, m);
        p.quadTo(m + 5, m + 5, m, s - 4);
        p.quadTo(m - 5, m + 5, 4, m);
        p.quadTo(m - 5, m - 5, m, 4);
        p.close();
        Paint f = fill();
        f.setColor(0xFFFFFFFF);
        c.drawPath(p, f);
        return b;
    }

    // ───────── олень ─────────

    private static Bitmap antler() {
        int w = 260, h = 320;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Path beam = new Path();
        beam.moveTo(200, 312);
        beam.cubicTo(190, 220, 120, 150, 60, 28);
        Path t1 = new Path(); t1.moveTo(168, 222); t1.quadTo(220, 196, 244, 140);
        Path t2 = new Path(); t2.moveTo(128, 152); t2.quadTo(184, 120, 200, 64);
        Path t3 = new Path(); t3.moveTo(92, 92); t3.quadTo(116, 50, 150, 22);
        Path t4 = new Path(); t4.moveTo(150, 190); t4.quadTo(110, 170, 70, 180);
        Paint outline = stroke(30, 0xFF4A3220);
        Paint body = stroke(22, 0xFF9A7350);
        body.setShader(new LinearGradient(0, 0, 0, h, 0xFFC49A6C, 0xFF7A5534, Shader.TileMode.CLAMP));
        for (Path p : new Path[]{beam, t1, t2, t3, t4}) c.drawPath(p, outline);
        for (Path p : new Path[]{beam, t1, t2, t3, t4}) c.drawPath(p, body);
        c.drawPath(beam, stroke(5, 0x40FFFFFF));
        return b;
    }

    private static Bitmap redNose() {
        int s = 150;
        Bitmap b = glow(s, new int[]{0x99FF3B30, 0x40FF3B30, 0x00FF3B30});
        Canvas c = new Canvas(b);
        Paint f = fill();
        f.setShader(new RadialGradient(62, 60, 60, 0xFFFF6A5E, 0xFFB80F0F, Shader.TileMode.CLAMP));
        c.drawCircle(75, 75, 44, f);
        shine(c, 52, 46, 82, 66, 200);
        return b;
    }

    private static Bitmap snowflake() {
        int s = 64;
        Bitmap b = glow(s, new int[]{0x66FFFFFF, 0x1AFFFFFF, 0x00FFFFFF});
        Canvas c = new Canvas(b);
        Paint p = stroke(3.2f, 0xF2FFFFFF);
        float m = s / 2f;
        for (int i = 0; i < 6; i++) {
            c.save();
            c.rotate(i * 60, m, m);
            c.drawLine(m, m, m, 8, p);
            c.drawLine(m, 18, m - 7, 12, p);
            c.drawLine(m, 18, m + 7, 12, p);
            c.restore();
        }
        return b;
    }

    // ───────── кібер ─────────

    private static Bitmap visor() {
        int w = 560, h = 200;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Path v = new Path();
        v.moveTo(30, 70);
        v.quadTo(280, 20, 530, 70);
        v.quadTo(546, 110, 520, 146);
        v.quadTo(420, 170, 330, 150);
        v.quadTo(280, 128, 230, 150);
        v.quadTo(140, 170, 40, 146);
        v.quadTo(14, 110, 30, 70);
        v.close();
        Paint glowP = stroke(18, 0xB300E5FF);
        glowP.setMaskFilter(new BlurMaskFilter(16, BlurMaskFilter.Blur.NORMAL));
        c.drawPath(v, glowP);
        Paint f = fill();
        f.setShader(new LinearGradient(0, 0, w, 0, new int[]{0xB300C8FF, 0x9926E0FF, 0xB3B44CFF},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawPath(v, f);
        Paint edge = stroke(5, 0xFFB8F6FF);
        c.drawPath(v, edge);
        Paint refl = stroke(6, 0x59FFFFFF);
        c.drawLine(90, 82, 200, 64, refl);
        c.drawLine(360, 64, 420, 72, stroke(4, 0x40FFFFFF));
        return b;
    }

    private static Bitmap scanline() {
        int w = 560, h = 36;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint f = fill();
        f.setShader(new LinearGradient(0, 0, 0, h, new int[]{0x0000FFFF, 0xCCB8FFFF, 0x0000FFFF},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, f);
        return b;
    }

    // ───────── закоханість ─────────

    private static Bitmap heart() {
        int s = 110;
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Path p = new Path();
        p.moveTo(55, 96);
        p.cubicTo(18, 70, 6, 46, 12, 30);
        p.cubicTo(20, 8, 48, 6, 55, 30);
        p.cubicTo(62, 6, 90, 8, 98, 30);
        p.cubicTo(104, 46, 92, 70, 55, 96);
        p.close();
        Paint f = fill();
        f.setShader(new LinearGradient(0, 0, 0, s, 0xFFFF6B8B, 0xFFE0164A, Shader.TileMode.CLAMP));
        shadowed(c, p, f, 5);
        shine(c, 24, 20, 44, 38, 170);
        return b;
    }

    private static Bitmap freckles() {
        int w = 200, h = 120;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint f = fill();
        Random r = new Random(11);
        for (int i = 0; i < 16; i++) {
            f.setColor(Color.argb(110 + r.nextInt(60), 150, 86, 50));
            float x = 30 + r.nextFloat() * 140, y = 25 + r.nextFloat() * 70;
            c.drawCircle(x, y, 3 + r.nextFloat() * 3.5f, f);
        }
        return b;
    }

    // ───────── супергерой ─────────

    private static Bitmap domino() {
        int w = 560, h = 210;
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Path m = new Path();
        m.moveTo(10, 60);
        m.quadTo(140, 18, 280, 70);
        m.quadTo(420, 18, 550, 60);
        m.quadTo(540, 150, 430, 178);
        m.quadTo(330, 190, 290, 140);
        m.quadTo(280, 128, 270, 140);
        m.quadTo(230, 190, 130, 178);
        m.quadTo(20, 150, 10, 60);
        m.close();
        Paint f = fill();
        f.setShader(new LinearGradient(0, 0, 0, h, 0xFFE53935, 0xFF7F0000, Shader.TileMode.CLAMP));
        shadowed(c, m, f, 10);
        Paint hole = fill();
        hole.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        hole.setMaskFilter(new BlurMaskFilter(3, BlurMaskFilter.Blur.NORMAL));
        c.drawOval(new RectF(110, 72, 240, 150), hole);
        c.drawOval(new RectF(320, 72, 450, 150), hole);
        Paint rim = stroke(5, 0x66000000);
        c.drawOval(new RectF(110, 72, 240, 150), rim);
        c.drawOval(new RectF(320, 72, 450, 150), rim);
        c.drawLine(60, 66, 200, 44, stroke(7, 0x59FFFFFF));
        c.drawLine(360, 44, 470, 58, stroke(5, 0x40FFFFFF));
        return b;
    }
}
