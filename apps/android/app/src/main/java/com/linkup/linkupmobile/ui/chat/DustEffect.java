package com.linkup.linkupmobile.ui.chat;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;
import android.view.ViewGroup;

import java.util.Random;

/**
 * Видалення повідомлення «пилом» (як у Telegram): знімок повідомлення розсипається на дрібні частинки,
 * що хвилею зліва направо злітають угору-вправо й тануть. Частинки малюються поверх вікна (overlay),
 * тож сам рядок можна прибрати зі списку одразу — сусіди з'їжджають, поки пил ще летить.
 *
 * Що ще не розсипалось — малюється звичайним знімком (чіткий текст), а не грубими квадратиками.
 */
public final class DustEffect {

    private static final long SWEEP_MS = 340;  // хвиля проходить повідомлення
    private static final long LIFE_MS = 620;   // скільки летить одна частинка

    private DustEffect() { }

    /**
     * @param v        що розсипати (рядок повідомлення); стане невидимим одразу
     * @param collapse прибрати рядок зі списку — викликається, коли хвиля пройшла частину шляху
     */
    public static void play(View v, Runnable collapse) {
        View rv = v.getRootView();
        int w = v.getWidth(), h = v.getHeight();
        if (!(rv instanceof ViewGroup) || w <= 0 || h <= 0 || !v.isAttachedToWindow()) { collapse.run(); return; }
        ViewGroup decor = (ViewGroup) rv;
        float d = v.getResources().getDisplayMetrics().density;

        // знімок (великі повідомлення — у зменшеному масштабі, щоб не тримати величезний бітмап)
        float scale = Math.min(1f, 1400f / Math.max(w, h));
        Bitmap bm;
        try {
            bm = Bitmap.createBitmap(Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bm);
            c.scale(scale, scale);
            v.draw(c);
        } catch (Throwable t) {
            collapse.run();
            return;
        }
        int[] loc = new int[2];
        v.getLocationInWindow(loc);

        // частинки: клітинки знімка, порожні (прозорі) пропускаємо
        int cell = Math.max(2, Math.round(2.6f * d * scale));
        int cols = (bm.getWidth() + cell - 1) / cell, rows = (bm.getHeight() + cell - 1) / cell;
        while ((long) cols * rows > 6000) { cell++; cols = (bm.getWidth() + cell - 1) / cell; rows = (bm.getHeight() + cell - 1) / cell; }
        int max = cols * rows, n = 0;
        float[] px = new float[max], py = new float[max], vx = new float[max], vy = new float[max], delay = new float[max];
        int[] color = new int[max];
        Random r = new Random();
        float inv = 1f / scale;
        for (int j = 0; j < rows; j++) {
            for (int i = 0; i < cols; i++) {
                int sx = Math.min(bm.getWidth() - 1, i * cell + cell / 2), sy = Math.min(bm.getHeight() - 1, j * cell + cell / 2);
                int col = bm.getPixel(sx, sy);
                if ((col >>> 24) < 24) continue;
                px[n] = i * cell * inv;
                py[n] = j * cell * inv;
                color[n] = col;
                // хвиля зліва направо з легким «шумом», щоб край не був рівною лінією
                delay[n] = (px[n] / w) * SWEEP_MS + r.nextFloat() * 70f;
                vx[n] = (40f + r.nextFloat() * 90f) * d;   // px/с — вправо
                vy[n] = -(30f + r.nextFloat() * 110f) * d; // і вгору
                n++;
            }
        }
        final int count = n;
        final float cellPx = cell * inv;

        final long[] start = {0};
        View dust = new View(v.getContext()) {
            final Paint p = new Paint();
            final Paint img = new Paint(Paint.FILTER_BITMAP_FLAG);
            final Rect src = new Rect();
            final RectF dst = new RectF();

            @Override protected void onDraw(Canvas c) {
                float t = start[0] == 0 ? 0 : System.currentTimeMillis() - start[0];
                c.save();
                c.translate(loc[0], loc[1]);
                // ще не зачеплена хвилею частина — чіткий знімок
                float sweepX = Math.max(0f, Math.min(1f, (t - 20f) / SWEEP_MS)) * w;
                if (sweepX < w) {
                    src.set(Math.round(sweepX * scale), 0, bm.getWidth(), bm.getHeight());
                    dst.set(sweepX, 0, w, h);
                    c.drawBitmap(bm, src, dst, img);
                }
                for (int k = 0; k < count; k++) {
                    float lt = t - delay[k];
                    if (lt < 0) {
                        if (px[k] < sweepX) drawCell(c, k, 0f, 1f, 1f);
                        continue;
                    }
                    float q = lt / LIFE_MS;
                    if (q >= 1f) continue;
                    float e = 1f - (1f - q) * (1f - q); // сповільнення наприкінці
                    float a = (1f - q);
                    drawCell(c, k, e, a * a, 1f - 0.45f * q);
                }
                c.restore();
            }

            private void drawCell(Canvas c, int k, float e, float alpha, float size) {
                float secs = LIFE_MS / 1000f;
                float x = px[k] + vx[k] * secs * e, y = py[k] + vy[k] * secs * e;
                float s = cellPx * size;
                p.setColor(color[k]);
                p.setAlpha(Math.round(((color[k] >>> 24) & 0xFF) * alpha));
                c.drawRect(x, y, x + s, y + s, p);
            }
        };
        dust.layout(0, 0, decor.getWidth(), decor.getHeight());
        decor.getOverlay().add(dust);
        v.setAlpha(0f);

        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(SWEEP_MS + 70 + LIFE_MS);
        va.addUpdateListener(a -> {
            if (start[0] == 0) start[0] = System.currentTimeMillis();
            dust.invalidate();
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                decor.getOverlay().remove(dust);
                bm.recycle();
            }
        });
        va.start();
        // сусіди з'їжджають, поки пил ще летить
        decor.postDelayed(collapse, SWEEP_MS * 2 / 3);
    }
}
