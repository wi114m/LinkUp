package com.linkup.linkupmobile.ui.custom;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Perf;

/**
 * Скелети завантаження: сірі "кістки" на місці майбутнього вмісту і світла хвиля, що пробігає по них.
 * Показуються лише там, де ще немає збережених даних (усе інше відкривається одразу з кешу).
 * На слабких пристроях замість хвилі — м'яке пульсування (без додаткового шару малювання).
 */
public final class Skeleton {

    private Skeleton() { }

    /** Контейнер із хвилею-переливом поверх "кісток". */
    public static final class ShimmerFrame extends FrameLayout {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix matrix = new Matrix();
        private final boolean low;
        private final int highlight;
        private LinearGradient shader;
        private int shaderW = -1;
        private float t;
        private ValueAnimator wave;
        private ObjectAnimator pulse;

        public ShimmerFrame(Context c) {
            super(c);
            low = Perf.isLowEnd(c);
            highlight = LuTheme.isDark(c) ? 0x26FFFFFF : 0x99FFFFFF;
            paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
            setWillNotDraw(false);
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (low) {
                pulse = ObjectAnimator.ofFloat(this, View.ALPHA, 1f, 0.55f);
                pulse.setDuration(750);
                pulse.setRepeatMode(ValueAnimator.REVERSE);
                pulse.setRepeatCount(ValueAnimator.INFINITE);
                pulse.start();
            } else {
                wave = ValueAnimator.ofFloat(0f, 1f);
                wave.setDuration(1300);
                wave.setRepeatCount(ValueAnimator.INFINITE);
                wave.setInterpolator(new LinearInterpolator());
                wave.addUpdateListener(a -> { t = (float) a.getAnimatedValue(); invalidate(); });
                wave.start();
            }
        }

        /** Сховали (GONE / екран позаду) — пауза вічної анімації, щоб не тягнути кадри даремно. */
        @Override
        public void onVisibilityAggregated(boolean visible) {
            super.onVisibilityAggregated(visible);
            for (android.animation.Animator an : new android.animation.Animator[]{wave, pulse}) {
                if (an == null) continue;
                if (visible && an.isPaused()) an.resume();
                else if (!visible && an.isRunning()) an.pause();
            }
        }

        /** Зупинити анімацію (перед зникненням). */
        public void stop() {
            if (wave != null) wave.cancel();
            if (pulse != null) pulse.cancel();
        }

        @Override
        protected void onDetachedFromWindow() {
            if (wave != null) wave.cancel();
            if (pulse != null) pulse.cancel();
            super.onDetachedFromWindow();
        }

        @Override
        protected void dispatchDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (low || w == 0 || h == 0) { super.dispatchDraw(c); return; }
            int sc = c.saveLayer(0, 0, w, h, null);
            super.dispatchDraw(c);
            int band = Math.max(1, Math.round(w * 0.55f));
            if (shader == null || shaderW != band) {
                shader = new LinearGradient(0, 0, band, 0, new int[]{Color.TRANSPARENT, highlight, Color.TRANSPARENT},
                        new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
                shaderW = band;
                paint.setShader(shader);
            }
            matrix.setTranslate(-band + t * (w + band), 0);
            matrix.preSkew(-0.25f, 0f);
            shader.setLocalMatrix(matrix);
            c.drawRect(0, 0, w, h, paint);
            c.restoreToCount(sc);
        }
    }

    // ── будівельні блоки ──

    private static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    /** Сіра "кістка". widthDp < 0 — на всю ширину (або вагою, якщо weight > 0). */
    public static View bone(Context c, float widthDp, float heightDp, float radiusDp) {
        View v = new View(c);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(c, radiusDp));
        g.setColor(c.getColor(R.color.lu_k_14));
        v.setBackground(g);
        v.setLayoutParams(new LinearLayout.LayoutParams(widthDp < 0 ? -1 : dp(c, widthDp), dp(c, heightDp)));
        return v;
    }

    private static View circle(Context c, float sizeDp) {
        View v = new View(c);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(c.getColor(R.color.lu_k_14));
        v.setBackground(g);
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return v;
    }

    private static ShimmerFrame wrap(Context c, View inner) {
        ShimmerFrame f = new ShimmerFrame(c);
        f.addView(inner, new FrameLayout.LayoutParams(-1, -2));
        return f;
    }

    /** Рядки списку чатів: аватар, ім'я, прев'ю, час. */
    public static View chatRows(Context c, int count) {
        LinearLayout list = new LinearLayout(c);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(c, 6), dp(c, 6), dp(c, 6), dp(c, 6));
        float[] names = {150, 110, 170, 125, 95, 140, 160, 115};
        float[] previews = {210, 160, 120, 190, 170, 140, 200, 150};
        for (int i = 0; i < count; i++) {
            LinearLayout row = new LinearLayout(c);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(c, 12), dp(c, 10), dp(c, 14), dp(c, 10));
            row.addView(bone(c, 52, 52, 17)); // аватар — заокруглений квадрат, як у списку
            LinearLayout col = new LinearLayout(c);
            col.setOrientation(LinearLayout.VERTICAL);
            View n = bone(c, names[i % names.length], 13, 6);
            col.addView(n);
            View p = bone(c, previews[i % previews.length], 11, 5);
            ((LinearLayout.LayoutParams) p.getLayoutParams()).topMargin = dp(c, 9);
            col.addView(p);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1f);
            cl.setMarginStart(dp(c, 14));
            row.addView(col, cl);
            View time = bone(c, 32, 10, 5);
            row.addView(time);
            row.setAlpha(1f - i * 0.09f);
            list.addView(row);
        }
        return wrap(c, list);
    }

    /** Картка з рядками налаштувань: іконка + підпис. */
    public static View settingsRows(Context c, int cards, int rowsPerCard) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        float[] widths = {150, 120, 180, 100, 140, 160};
        for (int k = 0; k < cards; k++) {
            View cap = bone(c, 90, 10, 5);
            ((LinearLayout.LayoutParams) cap.getLayoutParams()).setMargins(dp(c, 10), dp(c, k == 0 ? 6 : 22), 0, dp(c, 10));
            box.addView(cap);
            LinearLayout card = new LinearLayout(c);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(c, 14), dp(c, 6), dp(c, 14), dp(c, 6));
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(c, 22));
            g.setColor(c.getColor(R.color.lu_g_fa));
            card.setBackground(g);
            for (int i = 0; i < rowsPerCard; i++) {
                LinearLayout row = new LinearLayout(c);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(c, 11), 0, dp(c, 11));
                row.addView(bone(c, 34, 34, 11));
                View t = bone(c, widths[(i + k) % widths.length], 12, 6);
                ((LinearLayout.LayoutParams) t.getLayoutParams()).setMarginStart(dp(c, 14));
                row.addView(t);
                card.addView(row);
            }
            box.addView(card, new LinearLayout.LayoutParams(-1, -2));
        }
        return wrap(c, box);
    }

    /** Великі блоки-картки (екран Premium, панелі): у кожному — кілька рядків тексту. */
    public static View cards(Context c, float... heightsDp) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < heightsDp.length; i++) {
            LinearLayout card = new LinearLayout(c);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(c, 18), dp(c, 18), dp(c, 18), dp(c, 18));
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(c, 26));
            g.setColor(c.getColor(i == 0 ? R.color.lu_k_14 : R.color.lu_g_fa));
            card.setBackground(g);
            if (i > 0) {
                card.addView(bone(c, 120, 14, 7));
                int lines = Math.max(1, Math.round((heightsDp[i] - 60) / 34));
                for (int l = 0; l < lines; l++) {
                    View b = bone(c, -1, 11, 5);
                    LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) b.getLayoutParams();
                    lp.topMargin = dp(c, 16);
                    lp.setMarginEnd(dp(c, l % 2 == 0 ? 40 : 90));
                    card.addView(b);
                }
            }
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, dp(c, heightsDp[i]));
            if (i > 0) cl.topMargin = dp(c, 14);
            box.addView(card, cl);
        }
        return wrap(c, box);
    }

    /** Плавно прибрати скелет із батька. */
    public static void dismiss(View skeleton) {
        if (skeleton == null || skeleton.getParent() == null) return;
        if (skeleton instanceof ShimmerFrame) ((ShimmerFrame) skeleton).stop();
        skeleton.animate().cancel();
        skeleton.animate().alpha(0f).setDuration(180).withEndAction(() -> {
            ViewGroup p = (ViewGroup) skeleton.getParent();
            if (p != null) p.removeView(skeleton);
        }).start();
    }
}
