package com.linkup.linkupmobile.ui.custom;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import androidx.core.graphics.ColorUtils;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.Holidays;

import java.util.Random;

/**
 * Святковий «дощ» поверх екрана: сніжинки (Новий рік, Різдво) або конфеті (день народження,
 * День Незалежності, День знань). Легкий: кілька десятків частинок, кілька секунд, потім
 * плавно гасне й сам себе прибирає. Дотики не перехоплює — під ним усе працює як завжди.
 */
@SuppressLint("ViewConstructor")
public final class CelebrationView extends View {

    /** Скільки йде «дощ» (без згасання). */
    private static final long RUN_MS = 4200;
    private static final long FADE_MS = 900;

    private final Holidays.Effect effect;
    private final int[] colors;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random rnd = new Random();
    private final float dp;
    private final boolean lightBg;

    // Частинки — у паралельних масивах (без об'єктів на кожен кадр)
    private int n;
    private float[] x, y, vx, vy, size, rot, vrot, phase;
    private int[] color;
    private long start, last;
    private boolean seeded;

    public CelebrationView(Context c, Holidays.Effect effect, int[] colors) {
        super(c);
        this.effect = effect;
        this.colors = colors;
        this.dp = c.getResources().getDisplayMetrics().density;
        // світле тло (стандартна тема, світлі теми з файлу): білий сніг на ньому не видно
        int bg = c.getColor(R.color.lu_bg_solid);
        this.lightBg = ColorUtils.calculateLuminance(bg) > 0.55;
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    /** Чи варто показувати ефекти: людина не вимкнула анімації в системі. */
    public static boolean motionAllowed() {
        return ValueAnimator.areAnimatorsEnabled();
    }

    /** Покласти поверх root (зазвичай android.R.id.content) і запустити. */
    public static CelebrationView attach(ViewGroup root, Holidays.Event event) {
        for (int i = root.getChildCount() - 1; i >= 0; i--) { // попередній ефект (повернулись до його кінця) — геть
            if (root.getChildAt(i) instanceof CelebrationView) root.removeViewAt(i);
        }
        CelebrationView v = new CelebrationView(root.getContext(), event.effect, event.colors);
        root.addView(v, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return v;
    }

    private void seed(int w, int h) {
        boolean snow = effect == Holidays.Effect.SNOW;
        n = snow ? 46 : 64;
        x = new float[n]; y = new float[n]; vx = new float[n]; vy = new float[n];
        size = new float[n]; rot = new float[n]; vrot = new float[n]; phase = new float[n];
        color = new int[n];
        for (int i = 0; i < n; i++) {
            color[i] = colors[rnd.nextInt(colors.length)];
            phase[i] = rnd.nextFloat() * 6.283f;
            if (snow) {
                // Сніг: уже «в повітрі» по всій висоті, падає повільно й гойдається
                x[i] = rnd.nextFloat() * w;
                y[i] = (rnd.nextFloat() * 1.2f - 0.25f) * h; // від трохи вище екрана до самого низу
                vy[i] = (45 + rnd.nextFloat() * 70) * dp;
                vx[i] = (rnd.nextFloat() - 0.5f) * 14 * dp;
                size[i] = (1.8f + rnd.nextFloat() * 3.2f) * dp;
            } else {
                // Конфеті: «вистрілює» з-під верхнього краю і падає під дією тяжіння
                x[i] = w * (0.1f + rnd.nextFloat() * 0.8f);
                y[i] = -rnd.nextFloat() * 60 * dp;
                vy[i] = (40 + rnd.nextFloat() * 160) * dp;
                vx[i] = (rnd.nextFloat() - 0.5f) * 220 * dp;
                size[i] = (5 + rnd.nextFloat() * 4) * dp;
                rot[i] = rnd.nextFloat() * 360;
                vrot[i] = (rnd.nextFloat() - 0.5f) * 540;
            }
        }
        start = last = SystemClock.uptimeMillis();
        seeded = true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        if (!seeded) seed(w, h);
        long now = SystemClock.uptimeMillis();
        float dt = Math.min(0.05f, (now - last) / 1000f);
        last = now;
        long age = now - start;
        if (age > RUN_MS + FADE_MS) { remove(); return; }
        float alpha = age <= RUN_MS ? 1f : 1f - (age - RUN_MS) / (float) FADE_MS;
        boolean snow = effect == Holidays.Effect.SNOW;
        if (snow) alpha *= Math.min(1f, age / 450f); // сніг уже в повітрі по всьому екрану — проявляється, а не вискакує
        float t = age / 1000f;

        for (int i = 0; i < n; i++) {
            if (snow) {
                x[i] += (vx[i] + (float) Math.sin(t * 1.6f + phase[i]) * 18 * dp) * dt;
                y[i] += vy[i] * dt;
                if (y[i] > h + size[i] && age < RUN_MS - 1200) { y[i] = -size[i]; x[i] = rnd.nextFloat() * w; }
                if (lightBg) {
                    // на світлому: м'який блакитно-сірий ореол і блакитна сніжинка
                    paint.setColor(0xFF5B7FA6);
                    paint.setAlpha((int) (alpha * 46));
                    canvas.drawCircle(x[i], y[i], size[i] * 1.45f, paint);
                    paint.setColor(ColorUtils.blendARGB(color[i], 0xFF8DB7E3, 0.62f));
                } else {
                    paint.setColor(color[i]);
                }
                paint.setAlpha((int) (alpha * 230));
                canvas.drawCircle(x[i], y[i], size[i], paint);
            } else {
                vy[i] += 420 * dp * dt;               // тяжіння
                vx[i] *= (1 - 0.9f * dt);             // опір повітря
                vy[i] = Math.min(vy[i], 260 * dp);
                x[i] += vx[i] * dt;
                y[i] += vy[i] * dt;
                rot[i] += vrot[i] * dt;
                if (y[i] > h + 20 * dp) continue;
                paint.setColor(color[i]);
                paint.setAlpha((int) (alpha * 255));
                // «Перевертання» в повітрі: ширина пульсує, як у справжнього паперу
                float flip = Math.abs((float) Math.cos(t * 6 + phase[i]));
                float hw = size[i] * 0.5f * (0.25f + 0.75f * flip), hh = size[i] * 0.8f;
                canvas.save();
                canvas.rotate(rot[i], x[i], y[i]);
                canvas.drawRect(x[i] - hw, y[i] - hh, x[i] + hw, y[i] + hh, paint);
                canvas.restore();
            }
        }
        postInvalidateOnAnimation();
    }

    /** Прибрати з екрана (і зупинити кадри). */
    public void remove() {
        if (getParent() instanceof ViewGroup g) post(() -> g.removeView(this));
    }
}
