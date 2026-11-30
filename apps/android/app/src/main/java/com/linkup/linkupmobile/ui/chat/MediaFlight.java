package com.linkup.linkupmobile.ui.chat;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewGroupOverlay;
import android.view.animation.PathInterpolator;

import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Motion;

/**
 * Політ мініатюри зі шторки вкладень у бульбашку чату: картинка відривається від клітинки галереї,
 * летить невеликою дугою, по дорозі набуває розміру й заокруглення своєї плитки і "сідає" на місце.
 * Малюється в оверлеї вікна — над шторкою, що саме від'їжджає вниз.
 */
public final class MediaFlight {

    private static final PathInterpolator MOVE = new PathInterpolator(0.3f, 0f, 0.1f, 1f);

    private MediaFlight() { }

    /**
     * @param from   звідки (координати вікна); null — виринає трохи нижче цілі
     * @param target куди сісти (плитка альбому чи картка фото); null — одразу landed
     * @param landed коли сіла — показати справжню плитку
     */
    public static void fly(Activity a, Bitmap thumb, RectF from, View target, long delay, Runnable landed) {
        if (a == null || target == null || target.getWidth() == 0 || a.isFinishing()) {
            if (landed != null) landed.run();
            return;
        }
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        ViewGroupOverlay overlay = decor.getOverlay();
        float d = a.getResources().getDisplayMetrics().density;
        RectF end0 = rectOf(target);
        RectF start = from != null ? new RectF(from) : new RectF(end0.left + end0.width() * 0.2f, end0.top + end0.height() * 0.6f,
                end0.right - end0.width() * 0.2f, end0.bottom + end0.height() * 0.4f);
        Thumb v = new Thumb(a, thumb, LuTheme.accent(a, 0x40));
        v.radius = 10 * d;
        v.layout(Math.round(start.left), Math.round(start.top), Math.round(start.right), Math.round(start.bottom));
        if (from == null) v.setAlpha(0f);
        overlay.add(v);
        final float arc = Math.min(64 * d, Math.abs(start.centerY() - end0.centerY()) * 0.18f + 18 * d);
        final float r1 = 16 * d;
        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setStartDelay(delay);
        va.setDuration(Motion.SLOW + 80);
        va.addUpdateListener(an -> {
            float t = (float) an.getAnimatedValue();
            float e = MOVE.getInterpolation(t);
            RectF end = target.isAttachedToWindow() ? rectOf(target) : end0; // список може ще доїжджати
            float l = lerp(start.left, end.left, e), tp = lerp(start.top, end.top, e);
            float r = lerp(start.right, end.right, e), b = lerp(start.bottom, end.bottom, e);
            float lift = (float) Math.sin(Math.PI * t) * arc; // невелика дуга вгору
            v.layout(Math.round(l), Math.round(tp - lift), Math.round(r), Math.round(b - lift));
            v.radius = lerp(10 * d, r1, e);
            v.setRotation(-5f * (1f - e));
            if (from == null) v.setAlpha(Math.min(1f, t * 3f));
            v.invalidate();
        });
        va.addListener(new AnimatorListenerAdapter() {
            boolean done;

            @Override public void onAnimationEnd(Animator an) {
                if (done) return;
                done = true;
                if (landed != null) landed.run();
                v.animate().alpha(0f).setDuration(90).withEndAction(() -> overlay.remove(v)).start();
            }

            @Override public void onAnimationCancel(Animator an) { onAnimationEnd(an); }
        });
        va.start();
    }

    /** Маленький "присід" плитки, на яку сіла мініатюра. */
    public static void settle(View tile) {
        if (tile == null) return;
        tile.setAlpha(1f);
        tile.setScaleX(0.94f);
        tile.setScaleY(0.94f);
        tile.animate().scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL).setInterpolator(Motion.POP).start();
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    private static RectF rectOf(View v) {
        int[] l = new int[2];
        v.getLocationInWindow(l);
        return new RectF(l[0], l[1], l[0] + v.getWidth() * v.getScaleX(), l[1] + v.getHeight() * v.getScaleY());
    }

    /** Мініатюра: картинка "по центру з обрізанням" у заокругленому прямокутнику. */
    private static final class Thumb extends View {
        private final Bitmap bm;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Matrix m = new Matrix();
        private final RectF box = new RectF();
        float radius;

        Thumb(Activity a, Bitmap bm, int fill) {
            super(a);
            this.bm = bm != null && !bm.isRecycled() ? bm : null;
            if (this.bm != null) paint.setShader(new BitmapShader(this.bm, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            else paint.setColor(fill);
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            if (bm != null) {
                float s = Math.max(w / (float) bm.getWidth(), h / (float) bm.getHeight());
                m.setScale(s, s);
                m.postTranslate((w - bm.getWidth() * s) / 2f, (h - bm.getHeight() * s) / 2f);
                paint.getShader().setLocalMatrix(m);
            }
            box.set(0, 0, w, h);
            c.drawRoundRect(box, radius, radius, paint);
        }
    }
}
