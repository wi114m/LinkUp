package com.linkup.linkupmobile.utils;

import android.app.Activity;
import android.graphics.Color;
import android.os.Build;
import android.view.Window;
import android.view.WindowManager;


/**
 * Малювання під системними панелями (edge-to-edge) — правильний спосіб замість FLAG_LAYOUT_NO_LIMITS.
 * З NO_LIMITS частина телефонів (Android 11+, оболонки виробників) повідомляє нульові відступи
 * статус-бару, і шапка залазила під годинник та іконки. Тут система віддає справжні відступи.
 */
public final class EdgeToEdge {

    private EdgeToEdge() { }

    @SuppressWarnings("deprecation")
    public static void apply(Activity a) {
        Window w = a.getWindow();
        if (Build.VERSION.SDK_INT < 30) {
            // Android 8–10: старий спосіб працює коректно, а setDecorFitsSystemWindows тут створив би
            // вікно завчасно (до requestFeature у деяких екранах)
            w.setFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
            return;
        }
        w.clearFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                | WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
                | WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION);
        w.setDecorFitsSystemWindows(false); // API 30+: без створення decor'а
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        w.setStatusBarContrastEnforced(false);
        w.setNavigationBarContrastEnforced(false);
        WindowManager.LayoutParams lp = w.getAttributes();
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        w.setAttributes(lp);
    }
}
