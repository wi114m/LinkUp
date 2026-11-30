package com.linkup.linkupmobile.ui.custom;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.OvershootInterpolator;

public class FluidBottomNavigation extends View {
    private Paint paint;
    private Path mainPath;
    private Path cutoutPath; // Наша точна "гумка"
    private float cutoutX = -1f;

    public FluidBottomNavigation(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.parseColor("#F2FFFFFF")); // Світле матове скло (як панелі десктопа)
        paint.setStyle(Paint.Style.FILL);

        // Тінь для об'єму
        paint.setShadowLayer(dpToPx(10f), 0f, dpToPx(4f), Color.parseColor("#335966F2"));
        setLayerType(LAYER_TYPE_SOFTWARE, paint); // Вимикаємо апаратне прискорення для тіней

        mainPath = new Path();
        cutoutPath = new Path();
    }

    private float dpToPx(float dp) {
        return dp * getResources().getDisplayMetrics().density;
    }

    public void animateCutoutTo(float x) {
        if (cutoutX == -1f) {
            cutoutX = x;
            invalidate();
            return;
        }
        ValueAnimator animator = ValueAnimator.ofFloat(cutoutX, x);
        animator.setDuration(com.linkup.linkupmobile.utils.Motion.SLOW);
        animator.setInterpolator(com.linkup.linkupmobile.utils.Motion.POP);
        animator.addUpdateListener(animation -> {
            cutoutX = (float) animation.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (cutoutX == -1f) return;

        int width = getWidth();
        int height = getHeight();

        float cornerRadius = dpToPx(30f); // Заокруглення країв панелі
        float craterRadius = dpToPx(42f); // Ширина половини ямки
        float craterDepth = dpToPx(36f);  // Глибина ямки

        // 1. Створюємо ідеальну базу (звичайний закруглений прямокутник)
        mainPath.reset();
        mainPath.addRoundRect(0, 0, width, height, cornerRadius, cornerRadius, Path.Direction.CW);

        // 2. Створюємо локальну "гумку" (Cutout). Вона буде праювати тільки в зоні ямки!
        cutoutPath.reset();
        // Починаємо трохи вище панелі (щоб гарантовано стерти верхній край)
        cutoutPath.moveTo(cutoutX - craterRadius * 1.5f, -dpToPx(10f));
        cutoutPath.lineTo(cutoutX - craterRadius * 1.5f, 0);

        // Лівий спуск ямки
        cutoutPath.cubicTo(
                cutoutX - craterRadius * 0.8f, 0,
                cutoutX - craterRadius * 0.8f, craterDepth,
                cutoutX, craterDepth
        );
        // Правий підйом ямки
        cutoutPath.cubicTo(
                cutoutX + craterRadius * 0.8f, craterDepth,
                cutoutX + craterRadius * 0.8f, 0,
                cutoutX + craterRadius * 1.5f, 0
        );

        // Повертаємося вгору, закриваючи фігуру "гумки"
        cutoutPath.lineTo(cutoutX + craterRadius * 1.5f, -dpToPx(10f));
        cutoutPath.close();

        // 3. МАГІЯ: Віднімаємо "гумку" від базової фігури
        mainPath.op(cutoutPath, Path.Op.DIFFERENCE);

        // Малюємо фінальний результат!
        canvas.drawPath(mainPath, paint);
    }
}