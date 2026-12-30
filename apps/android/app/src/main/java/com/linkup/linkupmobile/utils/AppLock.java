package com.linkup.linkupmobile.utils;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import androidx.annotation.NonNull;

import com.linkup.linkupmobile.service.ChatsWidget;
import com.linkup.linkupmobile.ui.auth.PinLockActivity;

/**
 * Код-пароль (як на десктопі): якщо в акаунті ввімкнено is_app_lock_enabled, LinkUp просить PIN
 * під час запуску і після повернення з фону (довше за GRACE_MS). Перевіряє сервер (verify-pin).
 */
public final class AppLock implements Application.ActivityLifecycleCallbacks {

    private static final String KEY = "app_lock_enabled";
    private static final long GRACE_MS = 30_000;

    private static AppLock instance;
    private final Application app;
    private int started = 0;
    private long backgroundAt = -1;  // -1 — холодний старт
    private boolean unlocked = false;

    private AppLock(Application app) { this.app = app; }

    public static void install(Application app) {
        if (instance != null) return;
        instance = new AppLock(app);
        app.registerActivityLifecycleCallbacks(instance);
        // Перезапуск після зміни мови — PIN щойно вводили, не питаємо знову
        SharedPreferences sp = app.getSharedPreferences("lu_settings", Context.MODE_PRIVATE);
        long until = sp.getLong("lock_skip_until", 0);
        if (until > 0) {
            sp.edit().remove("lock_skip_until").apply();
            if (System.currentTimeMillis() < until) markUnlocked();
        }
    }

    public static boolean enabled(Context c) {
        return AppPrefs.bool(c, KEY, false);
    }

    /** Кешуємо прапорець з me / security-status. */
    public static void setEnabled(Context c, boolean on) {
        boolean was = enabled(c);
        AppPrefs.put(c, KEY, on);
        if (was != on) ChatsWidget.refresh(c); // з код-паролем віджет ховає чати
        if (!on && instance != null) instance.unlocked = true;
    }

    /** Щойно увійшли через пошту — PIN у цій сесії не потрібен (як "свіжа сесія" на сервері). */
    public static void markUnlocked() {
        if (instance != null) {
            instance.unlocked = true;
            instance.backgroundAt = 0;
        }
    }

    /** Наступний холодний старт (протягом 20 с) — без PIN: застосунок перезапускаємо самі. */
    public static void skipNextColdStart(Context c) {
        c.getApplicationContext().getSharedPreferences("lu_settings", Context.MODE_PRIVATE).edit()
                .putLong("lock_skip_until", System.currentTimeMillis() + 20_000).commit();
    }

    public static void onUnlocked() {
        if (instance != null) instance.unlocked = true;
    }

    @Override
    public void onActivityStarted(@NonNull Activity a) {
        boolean fromBackground = started == 0;
        started++;
        if (!fromBackground || a instanceof PinLockActivity) return;
        long away = backgroundAt < 0 ? Long.MAX_VALUE : System.currentTimeMillis() - backgroundAt;
        if (backgroundAt > 0 && away < GRACE_MS && unlocked) return;
        if (!enabled(a) || !new SessionManager(a).isLoggedIn()) return;
        if (backgroundAt == 0 && unlocked) return; // щойно увійшли
        unlocked = false;
        Intent i = new Intent(a, PinLockActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
        a.startActivity(i);
    }

    @Override
    public void onActivityStopped(@NonNull Activity a) {
        started = Math.max(0, started - 1);
        if (started == 0) backgroundAt = System.currentTimeMillis();
    }

    // Мініатюри «Недавніх» з увімкненим код-паролем ховає ScreenGuard
    @Override public void onActivityCreated(@NonNull Activity a, Bundle b) { }
    @Override public void onActivityResumed(@NonNull Activity a) { }
    @Override public void onActivityPaused(@NonNull Activity a) { }
    @Override public void onActivitySaveInstanceState(@NonNull Activity a, @NonNull Bundle b) { }
    @Override public void onActivityDestroyed(@NonNull Activity a) { }
}
