package com.linkup.linkupmobile.ui.chat;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Interpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.Perf;

/**
 * Відправка "Морф капсули": область тексту в полі вводу перетікає в бульбашку повідомлення —
 * міняє форму (капсула → бульбашка з хвостиком), колір (поле → акцент) і розмір, з легкою пружиною;
 * текст разом із нею їде на своє місце й світлішає. Малюється на окремому шарі поверх вікна,
 * справжня бульбашка в списку прихована до кінця анімації.
 */
public final class SendMorph {

    private static final Interpolator SHAPE = com.linkup.linkupmobile.utils.Motion.POP;
    private static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);

    private SendMorph() { }

    /**
     * @param start      прямокутник поля вводу у координатах вікна
     * @param startTextX де починався текст у полі (вікно)
     * @param startTextY верх першого рядка тексту в полі (вікно)
     * @param startTextSize розмір шрифту поля, px
     * @param startTextColor колір тексту поля
     * @param startFill   колір заливки капсули
     */
    public static void run(Activity a, View bubble, TextView text, RectF start, float startTextX, float startTextY,
                           float startTextSize, int startTextColor, int startFill, Runnable done) {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        float d = a.getResources().getDisplayMetrics().density;
        Drawable bubbleBg = ContextCompat.getDrawable(a, R.drawable.lu_bubble_me);
        if (bubbleBg != null) bubbleBg = bubbleBg.mutate();
        GradientDrawable capsule = new GradientDrawable();
        capsule.setColor(startFill);
        final Drawable endBg = bubbleBg;

        final float[] st = {0f};
        final RectF cur = new RectF(start);
        final int[] loc = new int[2];
        final float[] textPos = new float[2];
        final float sizeK = text.getTextSize() > 0 ? startTextSize / text.getTextSize() : 1f;

        View layer = new View(a) {
            @Override
            protected void onDraw(Canvas c) {
                float t = st[0];
                float colorK = Math.min(1f, t / 0.55f);
                int l = Math.round(cur.left), tp = Math.round(cur.top), r = Math.round(cur.right), b = Math.round(cur.bottom);
                // форма капсули → бульбашки: кути від h/2 до 20/20/6/20dp
                float h0 = start.height() / 2f;
                float big = lerp(h0, 20 * d, EASE.getInterpolation(t)), tail = lerp(h0, 6 * d, EASE.getInterpolation(t));
                capsule.setCornerRadii(new float[]{big, big, big, big, tail, tail, big, big});
                capsule.setBounds(l, tp, r, b);
                capsule.setAlpha(Math.round(255 * (1f - colorK)));
                capsule.draw(c);
                if (endBg != null) {
                    endBg.setBounds(l, tp, r, b);
                    endBg.setAlpha(Math.round(255 * colorK));
                    endBg.draw(c);
                }
                Layout lay = text.getLayout();
                if (lay != null) {
                    c.save();
                    c.clipRect(l, tp, r, b);
                    c.translate(textPos[0], textPos[1]);
                    float s = lerp(sizeK, 1f, EASE.getInterpolation(t));
                    c.scale(s, s);
                    lay.getPaint().setColor(blend(startTextColor, text.getCurrentTextColor(), colorK));
                    lay.draw(c);
                    c.restore();
                }
            }
        };
        layer.setWillNotDraw(false);
        decor.addView(layer, new FrameLayout.LayoutParams(-1, -1));

        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(Perf.isLowEnd(a) ? 340 : 460);
        va.setInterpolator(new LinearInterpolator());
        va.addUpdateListener(an -> {
            float t = an.getAnimatedFraction();
            st[0] = t;
            float k = SHAPE.getInterpolation(t), e = EASE.getInterpolation(t);
            // ціль беремо щокадру: список ще може доїжджати
            bubble.getLocationInWindow(loc);
            float el = loc[0], et = loc[1], er = el + bubble.getWidth(), eb = et + bubble.getHeight();
            cur.set(lerp(start.left, el, e), lerp(start.top, et, k), lerp(start.right, er, e), lerp(start.bottom, eb, k));
            text.getLocationInWindow(loc);
            float tx = loc[0] + text.getTotalPaddingLeft(), ty = loc[1] + text.getTotalPaddingTop();
            textPos[0] = lerp(startTextX, tx, e);
            textPos[1] = lerp(startTextY, ty, k);
            layer.invalidate();
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator an) {
                decor.removeView(layer);
                if (done != null) done.run();
            }
        });
        va.start();
    }

    /** Капсула поля злегка "віддає" повідомлення: стискається й пружинить назад. */
    public static void squish(View capsule) {
        if (capsule == null) return;
        capsule.animate().cancel();
        capsule.animate().scaleX(0.97f).scaleY(0.92f).setDuration(90).withEndAction(() ->
                capsule.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW)
                        .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start()).start();
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    private static int blend(int a, int b, float t) {
        int aa = a >>> 24, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int ba = b >>> 24, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return ((int) (aa + (ba - aa) * t) << 24) | ((int) (ar + (br - ar) * t) << 16)
                | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }
}
