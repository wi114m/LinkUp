package com.linkup.linkupmobile.utils;

import android.view.View;

import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

/**
 * Пружини для view (як рух в iOS / Telegram): анімація з фізикою замість фіксованої тривалості.
 * Перервана посеред руху (новий стан, палець) — підхоплює поточну швидкість, тож нічого не «смикається».
 * Одна пружина на властивість view: повторний виклик просто змінює ціль.
 *
 * stiffness — «жорсткість» (вище — швидше: 200 повільно, 500 звично, 1500 миттєво);
 * damping — загасання (1 — без перельоту, 0.7 — легкий переліт, 0.5 — помітний «стрибок»).
 */
public final class Springs {

    private Springs() { }

    private static final DynamicAnimation.ViewProperty[] PROPS = {
            DynamicAnimation.TRANSLATION_X, DynamicAnimation.TRANSLATION_Y, DynamicAnimation.SCALE_X, DynamicAnimation.SCALE_Y,
            DynamicAnimation.ROTATION, DynamicAnimation.ALPHA,
    };
    private static final int[] KEYS = {
            com.linkup.linkupmobile.R.id.lu_spring_tx, com.linkup.linkupmobile.R.id.lu_spring_ty,
            com.linkup.linkupmobile.R.id.lu_spring_sx, com.linkup.linkupmobile.R.id.lu_spring_sy,
            com.linkup.linkupmobile.R.id.lu_spring_rot, com.linkup.linkupmobile.R.id.lu_spring_alpha,
    };

    private static int key(DynamicAnimation.ViewProperty p) {
        for (int i = 0; i < PROPS.length; i++) if (PROPS[i] == p) return KEYS[i];
        throw new IllegalArgumentException("unsupported property");
    }

    /** Пружиною до значення. */
    public static SpringAnimation to(View v, DynamicAnimation.ViewProperty prop, float target, float stiffness, float damping) {
        int k = key(prop);
        Object o = v.getTag(k);
        SpringAnimation s;
        if (o instanceof SpringAnimation) {
            s = (SpringAnimation) o;
        } else {
            s = new SpringAnimation(v, prop);
            s.setSpring(new SpringForce());
            if (prop == DynamicAnimation.SCALE_X || prop == DynamicAnimation.SCALE_Y) {
                s.setMinimumVisibleChange(DynamicAnimation.MIN_VISIBLE_CHANGE_SCALE);
            } else if (prop == DynamicAnimation.ALPHA) {
                s.setMinimumVisibleChange(DynamicAnimation.MIN_VISIBLE_CHANGE_ALPHA);
            } else if (prop == DynamicAnimation.ROTATION) {
                s.setMinimumVisibleChange(DynamicAnimation.MIN_VISIBLE_CHANGE_ROTATION_DEGREES);
            }
            v.setTag(k, s);
        }
        s.getSpring().setStiffness(stiffness).setDampingRatio(damping).setFinalPosition(target);
        s.start();
        return s;
    }

    /** Те саме, але зі стартовою швидкістю (напр., після кидка пальцем). */
    public static SpringAnimation fling(View v, DynamicAnimation.ViewProperty prop, float target, float velocity,
                                        float stiffness, float damping) {
        SpringAnimation s = to(v, prop, target, stiffness, damping);
        s.setStartVelocity(velocity);
        return s;
    }

    /** Зупинити всі пружини view (напр., перевикористання рядка списку). */
    public static void cancel(View v) {
        for (int k : KEYS) {
            Object o = v.getTag(k);
            if (o instanceof SpringAnimation && ((SpringAnimation) o).isRunning()) ((SpringAnimation) o).cancel();
        }
    }
}
