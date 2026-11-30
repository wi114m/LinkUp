package com.linkup.linkupmobile.utils;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.os.Build;
import android.os.Bundle;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;

import androidx.annotation.NonNull;

/**
 * Захист екрана (як в iOS):
 * <ul>
 *   <li>скріншоти й запис екрана дозволені на всіх екранах; кнопки екранів входу, коду з пошти
 *       й код-пароля не натиснути крізь чуже вікно поверх (захист від tapjacking);</li>
 *   <li>з увімкненим код-паролем вміст застосунку не видно в «Недавніх»: на Android 13+ система просто
 *       не робить мініатюру, на старіших — вікно стає захищеним, поки воно не на передньому плані
 *       (мініатюра робиться саме тоді), тож скріншоти всередині застосунку не заборонені;</li>
 *   <li>поля паролів і PIN — без запам'ятовування клавіатурою (режим інкогніто IME).</li>
 * </ul>
 */
public final class ScreenGuard implements Application.ActivityLifecycleCallbacks {

    private static final String[] SENSITIVE = {
            "com.linkup.linkupmobile.ui.auth.LoginActivity",
            "com.linkup.linkupmobile.ui.auth.OtpActivity",
            "com.linkup.linkupmobile.ui.auth.PinLockActivity",
    };

    private static boolean installed;

    private ScreenGuard() { }

    public static void install(Application app) {
        if (installed) return;
        installed = true;
        app.registerActivityLifecycleCallbacks(new ScreenGuard());
    }

    private static boolean sensitive(Activity a) {
        String n = a.getClass().getName();
        for (String s : SENSITIVE) if (s.equals(n)) return true;
        return false;
    }

    /**
     * Раніше: вікно без скріншотів і запису екрана (FLAG_SECURE).
     * Тепер скріншоти й запис екрана дозволені всюди (щоб тестери й користувачі могли показувати баги),
     * тож лишається тільки захист від натискань крізь чуже вікно поверх.
     */
    public static void secure(Window w) {
        if (w != null) w.getDecorView().setFilterTouchesWhenObscured(true);
    }

    /** Діалог із паролем / PIN: без скріншотів, без tapjacking. Викликати після show(). */
    public static void secure(Dialog d) {
        if (d == null) return;
        secure(d.getWindow());
        if (d.getWindow() != null) d.getWindow().getDecorView().setFilterTouchesWhenObscured(true);
    }

    /** Поле пароля / PIN / коду: клавіатура не запам'ятовує й не підказує введене. */
    public static void sensitiveField(EditText e) {
        if (e == null) return;
        e.setImeOptions(e.getImeOptions() | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
    }

    @Override
    public void onActivityCreated(@NonNull Activity a, Bundle b) {
        if (!sensitive(a)) return;
        a.getWindow().getDecorView().setFilterTouchesWhenObscured(true); // без tapjacking; скріншоти — можна
    }

    @Override
    public void onActivityResumed(@NonNull Activity a) {
        boolean locked = AppLock.enabled(a);
        if (Build.VERSION.SDK_INT >= 33) {
            // перевіряємо на кожному поверненні: код-пароль могли щойно ввімкнути чи вимкнути
            a.setRecentsScreenshotEnabled(!locked);
        } else {
            a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
    }

    @Override
    public void onActivityPaused(@NonNull Activity a) {
        // До Android 13: мініатюра «Недавніх» робиться після паузи — захищене вікно в ній порожнє
        // (тільки на мить, поки застосунок іде у фон; повернувшись, вікно знову дозволяє скріншоти)
        if (Build.VERSION.SDK_INT < 33 && AppLock.enabled(a)) a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    @Override public void onActivityStarted(@NonNull Activity a) { }
    @Override public void onActivityStopped(@NonNull Activity a) { }
    @Override public void onActivitySaveInstanceState(@NonNull Activity a, @NonNull Bundle b) { }
    @Override public void onActivityDestroyed(@NonNull Activity a) { }
}
