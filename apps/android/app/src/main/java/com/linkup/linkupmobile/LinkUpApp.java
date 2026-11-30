package com.linkup.linkupmobile;

import android.app.Application;

import com.linkup.linkupmobile.data.api.EdgeClient;

/** Ініціалізація при старті процесу: відновлюємо токен сесії для EdgeClient. */
public class LinkUpApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        if (isRestartProcess()) return; // службовий процес перезапуску (перемикання акаунтів) — нічого не вантажимо
        if ((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0) strictMode();
        com.linkup.linkupmobile.utils.CrashLog.install(this); // причина падіння — у звіт, який можна скопіювати
        com.linkup.linkupmobile.utils.L.init(this); // мова інтерфейсу — до всього іншого
        com.linkup.linkupmobile.utils.Perf.watchPowerSave(this);
        android.util.Log.i("LinkUpBoot", "1/3 Application.onCreate — процес запущено");
        EdgeClient.init(this);
        if (EdgeClient.hasSession()) EdgeClient.warmUp(); // з'єднання з сервером — паралельно із запуском
        com.linkup.linkupmobile.utils.LocalCache.init(this); // кеш чатів і повідомлень для миттєвого показу
        // Без апаратних bitmap: їх не можна малювати програмно (знімок для анімації переходу,
        // софтверні шари рамок/ефектів) — інакше IllegalStateException і виліт
        boolean low = com.linkup.linkupmobile.utils.Perf.isLowEnd(this);
        com.bumptech.glide.GlideBuilder gb = new com.bumptech.glide.GlideBuilder().setDefaultRequestOptions(
                new com.bumptech.glide.request.RequestOptions()
                        .format(low ? com.bumptech.glide.load.DecodeFormat.PREFER_RGB_565
                                : com.bumptech.glide.load.DecodeFormat.PREFER_ARGB_8888)
                        .disallowHardwareConfig());
        if (low) {
            // Менше кешу картинок у пам'яті — менше шансів, що систему "приб'є" процес
            gb.setMemorySizeCalculator(new com.bumptech.glide.load.engine.cache.MemorySizeCalculator.Builder(this)
                    .setMemoryCacheScreens(1.5f).setBitmapPoolScreens(1.5f).build());
        }
        com.bumptech.glide.Glide.init(this, gb);
        if (low) com.linkup.linkupmobile.data.repository.ChatRepository.shrinkMemo(12);
        com.linkup.linkupmobile.utils.LuTheme.install(this); // тема, акцент
        com.linkup.linkupmobile.utils.AppLock.install(this); // код-пароль при запуску / поверненні
        com.linkup.linkupmobile.utils.PressFeedback.install(this); // пружинний натиск кнопок і карток по всьому застосунку
        com.linkup.linkupmobile.utils.ScreenGuard.install(this); // захист від tapjacking на екранах входу, «Недавні» з код-паролем
        com.linkup.linkupmobile.call.CallManager.install(this); // вхідні дзвінки, поки застосунок відкритий
        com.linkup.linkupmobile.ui.chat.FloatingPlayer.install(this); // плаваючий міні-плеєр поверх усіх екранів
        com.linkup.linkupmobile.data.repository.LiveSync.install(this); // живе оновлення на всіх екранах (+ миттєво з пушів)
        android.util.Log.i("LinkUpBoot", "2/3 EdgeClient готовий, сесія: " + (EdgeClient.hasSession() ? "є" : "немає"));
    }

    private boolean isRestartProcess() {
        String name = null;
        if (android.os.Build.VERSION.SDK_INT >= 28) name = Application.getProcessName();
        else {
            try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.FileReader("/proc/self/cmdline"))) {
                name = r.readLine();
            } catch (Exception ignored) { }
        }
        return name != null && name.trim().endsWith(":restart");
    }

    /**
     * Лише debug-збірка: StrictMode пише в Logcat (тег StrictMode), коли диск чи мережа чіпаються
     * в головному потоці (через це смикаються анімації) або щось не закрили / не відписали. Нічого не ламає — тільки лог.
     */
    private static void strictMode() {
        android.os.StrictMode.setThreadPolicy(new android.os.StrictMode.ThreadPolicy.Builder()
                .detectDiskReads().detectDiskWrites().detectNetwork().detectCustomSlowCalls()
                .penaltyLog().build());
        android.os.StrictMode.setVmPolicy(new android.os.StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects().detectLeakedRegistrationObjects().detectActivityLeaks()
                .detectLeakedSqlLiteObjects().detectFileUriExposure()
                .penaltyLog().build());
    }

    /** Системі бракує пам'яті — віддаємо кеші в пам'яті (на диску все лишається), щоб процес не вбили. */
    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        com.linkup.linkupmobile.data.repository.ChatRepository.trimMemory(level);
        if (level >= TRIM_MEMORY_RUNNING_LOW) com.bumptech.glide.Glide.get(this).trimMemory(level);
    }
}
