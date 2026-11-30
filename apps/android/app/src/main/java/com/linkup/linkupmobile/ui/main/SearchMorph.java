package com.linkup.linkupmobile.ui.main;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Interpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;

import androidx.core.content.ContextCompat;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Perf;

/**
 * "Морф із плитки": кнопка/плитка пошуку розгортається в поле пошуку (і згортається назад).
 * Малюється на шарі поверх вікна: знімок джерела розчиняється, з-під нього проступає біла капсула
 * з акцентною обвідкою, лупа їде на своє місце; справжнє поле з'являється в кінці.
 */
final class SearchMorph {

    private static final Interpolator SHAPE = com.linkup.linkupmobile.utils.Motion.POP;
    private static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);

    private SearchMorph() { }

    /** true — анімація пішла; false — джерела не видно, відкривайте без морфу. */
    static boolean open(Activity a, View source, View field, View icon, Runnable done) {
        return run(a, source, field, icon, false, done);
    }

    static boolean close(Activity a, View source, View field, View icon, Runnable done) {
        return run(a, source, field, icon, true, done);
    }

    private static boolean run(Activity a, View source, View field, View icon, boolean reverse, Runnable done) {
        if (source == null || field == null || !source.isAttachedToWindow() || source.getWidth() == 0 || field.getWidth() == 0) return false;
        Rect vis = new Rect();
        if (!source.getGlobalVisibleRect(vis) || vis.height() < source.getHeight() / 2) return false;
        float d = a.getResources().getDisplayMetrics().density;

        int[] l = new int[2];
        source.getLocationInWindow(l);
        RectF src = new RectF(l[0], l[1], l[0] + source.getWidth(), l[1] + source.getHeight());
        field.getLocationInWindow(l);
        RectF dst = new RectF(l[0], l[1], l[0] + field.getWidth(), l[1] + field.getHeight());
        RectF icDst = null;
        if (icon != null && icon.getWidth() > 0) {
            icon.getLocationInWindow(l);
            icDst = new RectF(l[0], l[1], l[0] + icon.getWidth(), l[1] + icon.getHeight());
        }
        final RectF iconTo = icDst;
        float r0 = Math.min(22 * d, src.height() / 2f), r1 = dst.height() / 2f;

        Bitmap snap;
        try {
            snap = Bitmap.createBitmap(source.getWidth(), source.getHeight(), Bitmap.Config.ARGB_8888);
            source.draw(new Canvas(snap));
        } catch (Throwable t) {
            return false;
        }
        int accent = LuTheme.accent(a);
        GradientDrawable capsule = new GradientDrawable();
        capsule.setColor(a.getColor(R.color.lu_g_ff));
        capsule.setStroke(Math.round(2 * d), accent);
        Drawable lupa = ContextCompat.getDrawable(a, R.drawable.lu_ic_search_dark);
        if (lupa != null) {
            lupa = lupa.mutate();
            lupa.setTint(accent);
        }
        final Drawable lens = lupa;
        final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG);
        final float[] t = {reverse ? 1f : 0f};
        final RectF cur = new RectF();

        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        View layer = new View(a) {
            @Override
            protected void onDraw(Canvas c) {
                float k = t[0];
                float s = SHAPE.getInterpolation(k), e = EASE.getInterpolation(k);
                cur.set(lerp(src.left, dst.left, s), lerp(src.top, dst.top, e), lerp(src.right, dst.right, s), lerp(src.bottom, dst.bottom, e));
                float rad = lerp(r0, r1, e);
                // біла капсула проступає
                float cap = Math.min(1f, k / 0.45f);
                capsule.setCornerRadius(rad);
                capsule.setBounds(Math.round(cur.left), Math.round(cur.top), Math.round(cur.right), Math.round(cur.bottom));
                capsule.setAlpha(Math.round(255 * cap));
                capsule.draw(c);
                // знімок джерела розчиняється (розтягнутий у поточну форму)
                float sa = 1f - Math.min(1f, k / 0.4f);
                if (sa > 0f) {
                    bmp.setAlpha(Math.round(255 * sa));
                    c.save();
                    android.graphics.Path clip = new android.graphics.Path();
                    clip.addRoundRect(cur, rad, rad, android.graphics.Path.Direction.CW);
                    c.clipPath(clip);
                    c.drawBitmap(snap, null, cur, bmp);
                    c.restore();
                }
                // лупа їде з центру джерела на своє місце в полі
                if (lens != null && iconTo != null) {
                    float sz0 = 26 * d, sz1 = iconTo.width();
                    float cx = lerp(src.centerX(), iconTo.centerX(), e), cy = lerp(src.centerY(), iconTo.centerY(), e);
                    float sz = lerp(sz0, sz1, e);
                    lens.setBounds(Math.round(cx - sz / 2), Math.round(cy - sz / 2), Math.round(cx + sz / 2), Math.round(cy + sz / 2));
                    lens.setAlpha(Math.round(255 * cap));
                    lens.draw(c);
                }
            }
        };
        layer.setWillNotDraw(false);
        decor.addView(layer, new FrameLayout.LayoutParams(-1, -1));
        field.setAlpha(0f);
        // оригінал ховаємо: інакше під час руху на екрані дві однакові смужки пошуку
        // справжня прозорість джерела (якщо його вже сховав попередній, ще не завершений морф — 1)
        Object kept = source.getTag(com.linkup.linkupmobile.R.id.lu_depth_radius);
        final float srcAlpha = kept instanceof Float ? (Float) kept : (source.getAlpha() > 0.01f ? source.getAlpha() : 1f);
        source.setTag(com.linkup.linkupmobile.R.id.lu_depth_radius, srcAlpha);
        if (pendingRestore != null) source.removeCallbacks(pendingRestore);
        source.setAlpha(0f);

        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(Perf.isLowEnd(a) ? (reverse ? 280 : 340) : (reverse ? 360 : 460));
        va.setInterpolator(new LinearInterpolator());
        va.addUpdateListener(an -> {
            float f = an.getAnimatedFraction();
            t[0] = reverse ? 1f - f : f;
            layer.invalidate();
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator an) {
                if (!reverse) {
                    field.setAlpha(1f);
                    layer.animate().alpha(0f).setDuration(90).withEndAction(() -> decor.removeView(layer)).start();
                    // під пошуком джерело вже не видно — повертаємо, щоб після закриття воно було на місці
                    pendingRestore = () -> { source.setAlpha(srcAlpha); source.setTag(com.linkup.linkupmobile.R.id.lu_depth_radius, null); };
                    source.postDelayed(pendingRestore, 120);
                } else {
                    source.setAlpha(srcAlpha);
                    source.setTag(com.linkup.linkupmobile.R.id.lu_depth_radius, null);
                    decor.removeView(layer);
                }
                if (done != null) done.run();
            }
        });
        va.start();
        return true;
    }

    private static Runnable pendingRestore;

    /** Страховка: після закриття пошуку джерело точно видиме. */
    static void restore(View source) {
        if (source == null) return;
        if (pendingRestore != null) source.removeCallbacks(pendingRestore);
        Object kept = source.getTag(com.linkup.linkupmobile.R.id.lu_depth_radius);
        source.setAlpha(kept instanceof Float ? (Float) kept : 1f);
        source.setTag(com.linkup.linkupmobile.R.id.lu_depth_radius, null);
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }
}
