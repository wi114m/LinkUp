package com.linkup.linkupmobile.utils;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import androidx.core.view.OneShotPreDrawListener;

/**
 * Зміна теми "як у Telegram": перед перемиканням знімаємо екран, після перестворення вікна кладемо
 * знімок поверх, і нова тема проступає колом, що росте з натиснутої кнопки.
 */
public final class ThemeSwitch {

    private static Bitmap shot;
    private static float cx, cy;
    private static long at;

    private ThemeSwitch() { }

    /** Зняти поточний екран; from — кнопка, з якої піде коло. */
    public static void capture(Activity a, View from) {
        try {
            View decor = a.getWindow().getDecorView();
            int w = decor.getWidth(), h = decor.getHeight();
            if (w <= 0 || h <= 0) return;
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            decor.draw(new Canvas(b));
            clear();
            shot = b;
            int[] l = new int[2];
            if (from != null) {
                from.getLocationInWindow(l);
                cx = l[0] + from.getWidth() / 2f;
                cy = l[1] + from.getHeight() / 2f;
            } else {
                cx = w / 2f;
                cy = h / 2f;
            }
            at = SystemClock.uptimeMillis();
        } catch (Throwable t) {
            clear(); // мало пам'яті тощо — просто без анімації
        }
    }

    /** Викликати в onCreate після setContentView: якщо щойно змінили тему — показати перехід. */
    public static void play(Activity a) {
        if (shot == null) return;
        if (SystemClock.uptimeMillis() - at > 2500) { clear(); return; } // знімок застарів (тема не змінилась)
        final Bitmap b = shot;
        shot = null;
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        final Cover cover = new Cover(a, b, cx, cy);
        decor.addView(cover, new ViewGroup.LayoutParams(-1, -1));
        OneShotPreDrawListener.add(cover, () -> {
            float w = decor.getWidth(), h = decor.getHeight();
            float max = (float) Math.hypot(Math.max(cx, w - cx), Math.max(cy, h - cy));
            ValueAnimator va = ValueAnimator.ofFloat(0f, max);
            va.setDuration(Perf.isLowEnd(a) ? 340 : 420); // повільніше за звичайну анімацію — зміна всього екрана
            va.setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f));
            va.addUpdateListener(an -> cover.setHole((float) an.getAnimatedValue()));
            va.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator an) {
                    ViewGroup p = (ViewGroup) cover.getParent();
                    if (p != null) p.removeView(cover);
                    b.recycle();
                }
            });
            va.start();
        });
    }

    private static void clear() {
        if (shot != null && !shot.isRecycled()) shot.recycle();
        shot = null;
    }

    /** Старий екран з "діркою", крізь яку видно нову тему. */
    private static final class Cover extends View {
        private final Bitmap b;
        private final float x, y;
        private final Path hole = new Path();
        private float r;

        Cover(Context c, Bitmap b, float x, float y) {
            super(c);
            this.b = b;
            this.x = x;
            this.y = y;
            setClickable(true); // поки йде перехід — тапи не проходять у старий знімок
        }

        void setHole(float r) {
            this.r = r;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            if (b.isRecycled()) return;
            c.save();
            if (r > 0f) {
                hole.reset();
                hole.addCircle(x, y, r, Path.Direction.CW);
                c.clipOutPath(hole);
            }
            c.drawBitmap(b, 0f, 0f, null);
            c.restore();
        }
    }
}
