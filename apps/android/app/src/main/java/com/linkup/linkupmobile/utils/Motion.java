package com.linkup.linkupmobile.utils;

import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

/**
 * Єдина система руху LinkUp: кілька кривих і три тривалості на весь застосунок.
 * Однаковий ритм — те, що робить інтерфейс "передбачуваним" і спокійним (як у Telegram):
 * переходи без відскоку, пружинка — лише на дрібних акцентах (реакція, запис, тотем).
 */
public final class Motion {

    private Motion() { }

    /** Дрібниці: натискання, поява підказки, зміна іконки. */
    public static final int FAST = 170;
    /** Звичайні зміни: шторки, меню, перемикання вкладок. */
    public static final int NORMAL = 230;
    /** Великі переходи між екранами. */
    public static final int SLOW = 280;

    /** Стандартна крива: швидкий старт, м'яке гальмування. Для майже всього. */
    public static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    /** Поява: елемент "приїжджає" і плавно сідає. */
    public static final Interpolator DECEL = new PathInterpolator(0.05f, 0.7f, 0.1f, 1f);
    /** Зникнення: розганяється й іде. */
    public static final Interpolator ACCEL = new PathInterpolator(0.3f, 0f, 0.8f, 0.15f);
    /** Легка пружинка (≈4% перельоту) — лише для акцентів. */
    public static final Interpolator POP = new PathInterpolator(0.3f, 1.12f, 0.45f, 1f);
}
