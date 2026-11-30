package com.linkup.linkupmobile.ui.custom;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.PathParser;

import com.linkup.linkupmobile.data.model.Streak;
import com.linkup.linkupmobile.utils.Perf;

/**
 * Тотем пари — маленька істота LinkUp, що росте від спільних днів ланцюжка (порт TotemView з десктопа).
 * Малюється векторно в полі 100×100 і масштабується до розміру view.
 * species 0..4 — Іскра, Крапля, Паросток, Зірочка, Кристал; stage 0..6 — яйце → легенда;
 * настрій: HAPPY (сьогодні обидва написали), WAITING (ланцюжок під загрозою), SLEEP (ланцюжка немає).
 */
public class TotemView extends View {

    /** EXCITED — підстрибує (голосові, сердечка); GRUMPY — супиться (сварка). */
    public enum Mood { HAPPY, WAITING, SLEEP, EXCITED, GRUMPY }

    public static final int SPECIES_COUNT = 5;

    private static final int[][] PALETTE = {
            {0xFFFFD27A, 0xFFFF7A3D, 0xFFFF4F2B},   // Іскра
            {0xFF8EF0E0, 0xFF4AA8F0, 0xFF2F6FD6},   // Крапля
            {0xFFC6F27A, 0xFF6CC24A, 0xFF3D8F2F},   // Паросток
            {0xFFFFE39A, 0xFFFFB35C, 0xFFF7797D},   // Зірочка
            {0xFFE3B8FF, 0xFFA974F5, 0xFF6F45C9},   // Кристал
    };
    private static final int INK = 0xFF2D3436;

    private int species, stage;
    private Mood mood = Mood.SLEEP;
    private Mood override;      // настрій із розмови (TotemMood), null — звичайний
    private Streak lastStreak;
    private boolean animated;
    private ValueAnimator clock;
    private float t; // секунди

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path tmp = new Path();
    private static Path WING, FLAME_OUT, FLAME_IN, DROP, TEAR, CRACK, SPARKLE;

    public TotemView(Context c) {
        super(c);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        if (WING == null) {
            WING = PathParser.createPathFromPathData("M0 0 C 10 -14, 24 -10, 22 4 C 16 2, 8 6, 0 8 Z");
            FLAME_OUT = PathParser.createPathFromPathData("M0 6 C-10 -2 -6 -14 -2 -22 C0 -14 4 -16 3 -26 C12 -16 12 -2 0 6 Z");
            FLAME_IN = PathParser.createPathFromPathData("M0 5 C-4 0 -2 -6 0 -10 C3 -6 4 0 0 5 Z");
            DROP = PathParser.createPathFromPathData("M0 -24 C6 -14 9 -8 6 -2 C3 3 -3 3 -6 -2 C-9 -8 -6 -14 0 -24 Z");
            TEAR = PathParser.createPathFromPathData("M0 -5 C2 -2 3 0 3 1.5 C3 3.3 1.6 4.5 0 4.5 C-1.6 4.5 -3 3.3 -3 1.5 C-3 0 -2 -2 0 -5 Z");
            CRACK = PathParser.createPathFromPathData("M36 50 L42 46 L46 52 L52 45 L57 51 L63 47");
            SPARKLE = PathParser.createPathFromPathData("M12 2l2.4 7.6L22 12l-7.6 2.4L12 22l-2.4-7.6L2 12l7.6-2.4z");
        }
    }

    /** animated — живі рухи (на слабких телефонах однаково статично). */
    public void set(Streak s, boolean animated) {
        species = s != null && s.hatched() ? Math.floorMod(s.species, SPECIES_COUNT) : 0;
        stage = s != null ? Math.min(6, s.stage()) : 0;
        lastStreak = s;
        mood = override != null ? override : moodOf(s);
        this.animated = animated && !Perf.isLowEnd(getContext());
        if (isAttachedToWindow()) restart();
        invalidate();
    }

    /** Настрій із розмови поверх звичайного (null — повернути звичайний). */
    public void setMood(Mood m) {
        override = m;
        Mood nm = m != null ? m : moodOf(lastStreak);
        if (nm != mood) { mood = nm; invalidate(); }
    }

    public Mood mood() { return mood; }

    public static Mood moodOf(Streak s) {
        if (s == null || !s.visible()) return Mood.SLEEP;
        return s.todayDone() ? Mood.HAPPY : Mood.WAITING;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        restart();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (clock != null) clock.cancel();
        clock = null;
        super.onDetachedFromWindow();
    }

    private void restart() {
        if (clock != null) clock.cancel();
        clock = null;
        if (!animated) return;
        clock = ValueAnimator.ofFloat(0f, 1f);
        clock.setDuration(36000);
        clock.setRepeatCount(ValueAnimator.INFINITE);
        clock.setInterpolator(new LinearInterpolator());
        clock.addUpdateListener(a -> { t = a.getCurrentPlayTime() / 1000f; invalidate(); });
        clock.start();
    }

    // ═════════════ Допоміжне ═════════════

    private static int alpha(int c, float a) { return ColorUtils.setAlphaComponent(c, Math.round(255 * a)); }

    /** Менш насичений колір (сплячий тотем). */
    private static int desat(int c, float k) {
        float[] hsl = new float[3];
        ColorUtils.colorToHSL(c, hsl);
        hsl[1] *= k;
        return ColorUtils.HSLToColor(hsl);
    }

    private static int darker(int c) {
        return Color.rgb(Math.round(Color.red(c) * 0.7f), Math.round(Color.green(c) * 0.7f), Math.round(Color.blue(c) * 0.7f));
    }

    /** Плавне туди-назад: 0..1..0 з періодом period с. */
    private float swing(float period) {
        float p = (t % period) / period;
        float x = p < 0.5f ? p * 2f : 2f - p * 2f;
        return x * x * (3f - 2f * x);
    }

    private void heart(Canvas c, float x, float y, float s, int color) {
        tmp.reset();
        tmp.moveTo(x, y + s * 0.9f);
        tmp.cubicTo(x - s * 1.6f, y - s * 0.2f, x - s * 0.9f, y - s * 1.4f, x, y - s * 0.55f);
        tmp.cubicTo(x + s * 0.9f, y - s * 1.4f, x + s * 1.6f, y - s * 0.2f, x, y + s * 0.9f);
        tmp.close();
        fill.setShader(null);
        fill.setColor(color);
        c.drawPath(tmp, fill);
    }

    private void oval(Canvas c, float cx, float cy, float rx, float ry, Paint p) {
        r.set(cx - rx, cy - ry, cx + rx, cy + ry);
        c.drawOval(r, p);
    }

    private int[] pal(boolean sleepy) {
        int[] p = PALETTE[species];
        return sleepy ? new int[]{desat(p[0], 0.7f), desat(p[1], 0.7f), desat(p[2], 0.7f)} : p;
    }

    // ═════════════ Малювання ═════════════

    @Override
    protected void onDraw(Canvas c) {
        float k = Math.min(getWidth(), getHeight()) / 100f;
        if (k <= 0) return;
        c.save();
        c.translate((getWidth() - 100 * k) / 2f, (getHeight() - 100 * k) / 2f);
        c.scale(k, k);
        if (stage <= 0) drawEgg(c);
        else drawCreature(c);
        c.restore();
    }

    private void drawEgg(Canvas c) {
        fill.setShader(null);
        fill.setColor(alpha(Color.BLACK, 0.16f));
        oval(c, 50, 90, 22, 5, fill);
        c.save();
        if (animated) {
            float p = t % 3.2f;
            if (p < 1.5f) c.rotate((float) (6 * Math.sin(p / 0.25f * Math.PI)), 50, 88);
        }
        fill.setShader(new LinearGradient(0, 24, 0, 88, 0xFFFFFDF6, 0xFFEFE6D2, Shader.TileMode.CLAMP));
        oval(c, 50, 56, 26, 32, fill);
        fill.setShader(null);
        stroke.setColor(alpha(Color.BLACK, 0.08f));
        stroke.setStrokeWidth(1f);
        oval(c, 50, 56, 26, 32, stroke);
        fill.setColor(alpha(PALETTE[species][1], 0.75f));
        float[][] pos = {{40, 44, 5}, {60, 52, 6.5f}, {46, 68, 4.5f}, {62, 72, 3.5f}, {52, 36, 3}};
        for (float[] p : pos) c.drawCircle(p[0], p[1], p[2], fill);
        stroke.setColor(Color.argb(140, 90, 70, 50));
        stroke.setStrokeWidth(1.4f);
        c.drawPath(CRACK, stroke);
        c.save();
        c.rotate(-20, 40, 40);
        fill.setColor(alpha(Color.WHITE, 0.7f));
        oval(c, 40, 40, 6, 10, fill);
        c.restore();
        c.restore();
    }

    private void drawCreature(Canvas c) {
        boolean sleepy = mood == Mood.SLEEP;
        int[] p = pal(sleepy);
        float rr = 20 + stage * 2.6f, cx = 50, cy = 60 - stage * 0.8f, ry = rr * 0.93f;

        // Аура (етап 5+)
        if (stage >= 5) {
            float sc = animated && !sleepy ? 1f + 0.08f * swing(2.8f) : 1f;
            float R = (rr + 14) * sc;
            int col = alpha(PALETTE[species][1], sleepy ? 0.08f : 0.35f);
            fill.setShader(new RadialGradient(cx, cy, R, new int[]{col, col, Color.TRANSPARENT}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, R, fill);
            fill.setShader(null);
        }
        fill.setColor(alpha(Color.BLACK, 0.16f));
        oval(c, cx, cy + ry + 6, rr * 0.8f, 4.5f, fill);

        c.save();
        if (animated) {
            if (sleepy) {
                float s = 1f + 0.04f * swing(3.6f);
                c.scale(s, s, cx, cy + ry);
            } else {
                if (mood == Mood.EXCITED) {
                    float j = swing(0.8f);
                    c.translate(0, 2f - 10f * j);
                    c.scale(1f + 0.05f * (1f - j), 1f - 0.05f * (1f - j), cx, cy + ry);
                } else if (mood == Mood.GRUMPY) {
                    float ph = t % 3.2f;
                    float sh = ph < 0.5f ? (float) Math.sin(ph * 40) * 1.6f * (1f - ph / 0.5f) : 0f;
                    c.translate(sh, 1.5f);
                } else {
                    float per = mood == Mood.HAPPY ? 1.8f : 2.6f;
                    c.translate(0, 1.5f - 4f * swing(per));
                }
            }
        }

        // Крильця (етап 4+)
        if (stage >= 4) {
            for (int side : new int[]{-1, 1}) {
                c.save();
                c.translate(cx + side * (rr - 4), cy - 2);
                float ang = animated && !sleepy ? -side * 6 + (side * 16) * swing(1.2f) : 0;
                c.rotate(ang);
                c.scale(side, 1);
                fill.setShader(new LinearGradient(0, -14, 0, 8, new int[]{p[0], p[1], p[2]}, new float[]{0, 0.55f, 1}, Shader.TileMode.CLAMP));
                fill.setAlpha(230);
                c.drawPath(WING, fill);
                fill.setShader(null);
                fill.setAlpha(255);
                c.restore();
            }
        }

        // Ручки (етап 3+)
        if (stage >= 3) {
            for (int side : new int[]{-1, 1}) {
                c.save();
                float ax = cx + side * (rr - 1), ay = cy + ry * 0.3f;
                float ang = side * 25;
                if (animated && side == 1 && mood == Mood.HAPPY) {
                    float ph = t % 4.5f;
                    if (ph < 1.4f) ang = 25 - 40 * (float) Math.abs(Math.sin(ph / 0.35f * Math.PI / 2));
                }
                if (mood == Mood.EXCITED) ang = side * (-40 + (animated ? 18 * swing(0.4f) : 0)); // ручки вгору
                if (mood == Mood.GRUMPY) ang = side * 55;                                         // руки в боки
                c.rotate(ang, ax, ay);
                fill.setColor(sleepy ? desat(PALETTE[species][2], 0.4f) : PALETTE[species][2]);
                oval(c, ax, ay, 5, 7.5f, fill);
                c.restore();
            }
        }

        feature(c, cx, cy - ry, sleepy);

        // Тіло
        fill.setShader(new LinearGradient(0, cy - ry, 0, cy + ry, new int[]{p[0], p[1], p[2]}, new float[]{0, 0.55f, 1}, Shader.TileMode.CLAMP));
        oval(c, cx, cy, rr, ry, fill);
        fill.setShader(null);
        fill.setColor(alpha(Color.WHITE, 0.28f));
        oval(c, cx, cy + ry * 0.35f, rr * 0.55f, ry * 0.42f, fill);
        c.save();
        c.rotate(-30, cx - rr * 0.45f, cy - ry * 0.45f);
        fill.setColor(alpha(Color.WHITE, 0.55f));
        oval(c, cx - rr * 0.45f, cy - ry * 0.45f, rr * 0.22f, ry * 0.14f, fill);
        c.restore();

        // Очі
        float eyeDx = rr * 0.36f, eyeY = cy - ry * 0.12f, eyeR = 2.6f + stage * 0.35f;
        stroke.setColor(INK);
        stroke.setStrokeWidth(1.6f);
        if (sleepy) {
            for (int side : new int[]{-1, 1}) {
                float ex = cx + side * eyeDx;
                r.set(ex - eyeR - 0.8f, eyeY - eyeR * 0.7f, ex + eyeR + 0.8f, eyeY + eyeR * 0.7f);
                c.drawArc(r, 20, 140, false, stroke);
            }
        } else {
            c.save();
            if (animated) {
                float b = t % 3.46f;
                float sy = b < 3.3f ? 1f : (b < 3.38f ? 1f - 0.9f * (b - 3.3f) / 0.08f : 0.1f + 0.9f * (b - 3.38f) / 0.08f);
                c.scale(1f, sy, cx, eyeY);
            }
            for (int side : new int[]{-1, 1}) {
                float ex = cx + side * eyeDx;
                fill.setColor(INK);
                oval(c, ex, eyeY, eyeR, eyeR * 1.2f, fill);
                fill.setColor(Color.WHITE);
                c.drawCircle(ex + eyeR * 0.35f, eyeY - eyeR * 0.45f, eyeR * 0.38f, fill);
            }
            c.restore();
        }

        // Рум'янець (етап 2+)
        if (stage >= 2 && !sleepy) {
            fill.setColor(alpha(0xFFFF7B9C, 0.55f));
            for (int side : new int[]{-1, 1}) oval(c, cx + side * (eyeDx + 4.5f), eyeY + 6, 3.6f, 2.2f, fill);
        }

        // Рот
        if (mood == Mood.EXCITED) {
            fill.setColor(INK);
            oval(c, cx, eyeY + 7.5f, 3.4f, 3.8f, fill);
            fill.setColor(0xFFFF7B9C);
            oval(c, cx, eyeY + 9.6f, 2.2f, 1.4f, fill);
        } else if (mood == Mood.GRUMPY) {
            stroke.setColor(INK);
            stroke.setStrokeWidth(1.6f);
            r.set(cx - 4f, eyeY + 7f, cx + 4f, eyeY + 13f);
            c.drawArc(r, 200, 140, false, stroke);
            // насуплені брови
            stroke.setStrokeWidth(1.8f);
            for (int side : new int[]{-1, 1}) {
                float ex = cx + side * eyeDx;
                c.drawLine(ex + side * (eyeR + 1.2f), eyeY - eyeR * 2.1f, ex - side * (eyeR + 0.6f), eyeY - eyeR * 1.35f, stroke);
            }
            // знак "сердиться" біля голови
            stroke.setColor(0xFFFF5F57);
            stroke.setStrokeWidth(1.5f);
            float ax = cx + rr * 0.78f, ay = cy - ry * 0.78f, k = animated ? 1f + 0.15f * swing(0.9f) : 1f;
            c.drawLine(ax - 3 * k, ay - 1 * k, ax - 1 * k, ay - 1 * k, stroke);
            c.drawLine(ax - 1 * k, ay - 3 * k, ax - 1 * k, ay - 1 * k, stroke);
            c.drawLine(ax + 1 * k, ay - 3 * k, ax + 1 * k, ay - 1 * k, stroke);
            c.drawLine(ax + 1 * k, ay - 1 * k, ax + 3 * k, ay - 1 * k, stroke);
            c.drawLine(ax - 3 * k, ay + 1 * k, ax - 1 * k, ay + 1 * k, stroke);
            c.drawLine(ax - 1 * k, ay + 1 * k, ax - 1 * k, ay + 3 * k, stroke);
            c.drawLine(ax + 1 * k, ay + 1 * k, ax + 1 * k, ay + 3 * k, stroke);
            c.drawLine(ax + 1 * k, ay + 1 * k, ax + 3 * k, ay + 1 * k, stroke);
            stroke.setColor(INK);
        } else if (mood == Mood.HAPPY) {
            r.set(cx - 4.2f, eyeY + 6 - 3.6f, cx + 4.2f, eyeY + 6 + 3.6f);
            c.drawArc(r, 20, 140, false, stroke);
        } else if (mood == Mood.WAITING) {
            fill.setColor(INK);
            oval(c, cx, eyeY + 8, 2, 2.4f, fill);
            c.save();
            c.translate(cx + rr * 0.72f, cy - ry * 0.55f);
            fill.setColor(0xFF7EC8FF);
            c.drawPath(TEAR, fill);
            c.restore();
        } else {
            stroke.setStrokeWidth(1.4f);
            c.drawLine(cx - 2.5f, eyeY + 8, cx + 2.5f, eyeY + 8, stroke);
        }

        // Сердечка злітають, поки радіє
        if (mood == Mood.EXCITED) {
            for (int i = 0; i < 2; i++) {
                float ph = animated ? ((t * 0.55f + i * 0.5f) % 1f) : 0.3f + i * 0.3f;
                float hx = cx + (i == 0 ? -rr - 5 : rr + 5), hy = cy - ry * 0.1f - ph * 24f;
                heart(c, hx, hy, 3.6f + i * 0.6f, alpha(0xFFFF4D6D, 1f - ph));
            }
        }

        // Німб (етап 5+)
        if (stage >= 5) {
            stroke.setColor(alpha(stage >= 6 ? 0xFFFFE066 : Color.WHITE, sleepy ? 0.4f : 0.95f));
            stroke.setStrokeWidth(2.2f);
            oval(c, cx, cy - ry - 13, rr * 0.42f, 3.4f, stroke);
        }
        c.restore();

        // Іскорки навколо легенди
        if (stage >= 6 && !sleepy) {
            float spin = animated ? (t % 9f) / 9f * 360f : 0f;
            fill.setColor(0xFFFFE066);
            for (int i = 0; i < 4; i++) {
                double a = Math.toRadians(i * 90 + spin);
                c.save();
                c.translate(cx + (float) Math.cos(a) * (rr + 13), cy + (float) Math.sin(a) * (rr + 13));
                c.scale(0.42f, 0.42f);
                c.translate(-12, -12);
                c.drawPath(SPARKLE, fill);
                c.restore();
            }
        }

        // Zz для сплячого
        if (sleepy) {
            fill.setColor(0xFFA0A8B8);
            fill.setTextSize(10);
            fill.setFakeBoldText(true);
            float dy = animated ? 4f - 8f * swing(3.6f) : 0f;
            c.drawText("z z", cx + rr * 0.55f, cy - ry - 2 + dy, fill);
            fill.setFakeBoldText(false);
        }
    }

    /** Відмітна риса виду над головою; більшає з етапом. */
    private void feature(Canvas c, float x, float topY, boolean sleepy) {
        float k = 0.75f + stage * 0.12f;
        int main = sleepy ? desat(PALETTE[species][2], 0.4f) : PALETTE[species][2];
        int light = sleepy ? desat(PALETTE[species][0], 0.4f) : PALETTE[species][0];
        c.save();
        c.translate(x, topY + 3);
        c.scale(k, k);
        switch (species) {
            case 0: { // Іскра — вогняний чубчик
                c.save();
                if (animated && !sleepy) c.scale(1f, 1f + 0.12f * swing(0.5f), 0, 6);
                fill.setShader(new LinearGradient(0, 6, 0, -26, main, light, Shader.TileMode.CLAMP));
                c.drawPath(FLAME_OUT, fill);
                fill.setShader(null);
                c.restore();
                fill.setColor(alpha(0xFFFFF3B0, sleepy ? 0.5f : 0.95f));
                c.drawPath(FLAME_IN, fill);
                break;
            }
            case 1: // Крапля
                fill.setShader(new LinearGradient(0, -24, 0, 2, light, main, Shader.TileMode.CLAMP));
                c.drawPath(DROP, fill);
                fill.setShader(null);
                break;
            case 2: // Паросток
                stroke.setColor(darker(main));
                stroke.setStrokeWidth(2f);
                c.drawLine(0, 4, 0, -14, stroke);
                c.save();
                c.rotate(-30, -6, -15);
                fill.setColor(light);
                oval(c, -6, -15, 7, 3.6f, fill);
                c.restore();
                c.save();
                c.rotate(30, 6, -18);
                fill.setColor(main);
                oval(c, 6, -18, 7, 3.6f, fill);
                c.restore();
                break;
            case 3: { // Зірочка — антенка з зіркою
                stroke.setColor(main);
                stroke.setStrokeWidth(1.8f);
                c.drawLine(0, 4, 0, -14, stroke);
                tmp.reset();
                for (int i = 0; i < 10; i++) {
                    double a = Math.toRadians(-90 + i * 36);
                    float rad = i % 2 == 0 ? 7 : 3;
                    float px = (float) Math.cos(a) * rad, py = -18 + (float) Math.sin(a) * rad;
                    if (i == 0) tmp.moveTo(px, py); else tmp.lineTo(px, py);
                }
                tmp.close();
                fill.setColor(sleepy ? 0xFFD9CF9A : 0xFFFFE066);
                c.drawPath(tmp, fill);
                break;
            }
            default: // Кристал — ріжки
                for (int side : new int[]{-1, 1}) {
                    tmp.reset();
                    tmp.moveTo(side * 4f, 6f);
                    tmp.lineTo(side * 14f, 4f);
                    tmp.lineTo(side * 11f, -16f);
                    tmp.close();
                    fill.setShader(new LinearGradient(0, 6, 0, -16, main, light, Shader.TileMode.CLAMP));
                    c.drawPath(tmp, fill);
                    fill.setShader(null);
                    stroke.setColor(alpha(Color.WHITE, 0.5f));
                    stroke.setStrokeWidth(0.8f);
                    c.drawPath(tmp, stroke);
                }
        }
        c.restore();
    }
}
