package com.linkup.linkupmobile;

import android.app.Application;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import android.os.StrictMode;
import android.util.Log;

import com.bumptech.glide.Glide;
import com.bumptech.glide.GlideBuilder;
import com.bumptech.glide.load.DecodeFormat;
import com.bumptech.glide.load.engine.cache.MemorySizeCalculator;
import com.bumptech.glide.request.RequestOptions;
import com.linkup.linkupmobile.call.CallManager;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.data.repository.LiveSync;
import com.linkup.linkupmobile.data.repository.Outbox;
import com.linkup.linkupmobile.service.ChatsWidget;
import com.linkup.linkupmobile.service.PlaybackService;
import com.linkup.linkupmobile.ui.chat.EarMode;
import com.linkup.linkupmobile.ui.chat.FloatingPlayer;
import com.linkup.linkupmobile.utils.AppLock;
import com.linkup.linkupmobile.utils.AppVisible;
import com.linkup.linkupmobile.utils.CrashLog;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LocalCache;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.NetState;
import com.linkup.linkupmobile.utils.Perf;
import com.linkup.linkupmobile.utils.PressFeedback;
import com.linkup.linkupmobile.utils.RemoteConfig;
import com.linkup.linkupmobile.utils.ScreenGuard;
import com.linkup.linkupmobile.utils.theme.SoftDepth;
import com.linkup.linkupmobile.utils.theme.ThemeRuntime;

import java.io.BufferedReader;
import java.io.FileReader;

/** Ініціалізація при старті процесу: відновлюємо токен сесії для EdgeClient. */
public class LinkUpApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        if (isRestartProcess()) return; // службовий процес перезапуску (перемикання акаунтів) — нічого не вантажимо
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) strictMode();
        CrashLog.install(this); // причина падіння — у звіт, який можна скопіювати
        L.init(this); // мова інтерфейсу — до всього іншого
        Perf.watchPowerSave(this);
        Log.i("LinkUpBoot", "1/3 Application.onCreate — процес запущено");
        EdgeClient.init(this);
        RemoteConfig.install(this); // вимикачі, числа й тексти з сервера (спершу — збережена копія)
        if (EdgeClient.hasSession()) EdgeClient.warmUp(); // з'єднання з сервером — паралельно із запуском
        LocalCache.init(this); // кеш чатів і повідомлень для миттєвого показу
        NetState.init(this);
        Outbox.init(this); // черга без інтернету: доносимо ненадіслане
        // Без апаратних bitmap: їх не можна малювати програмно (знімок для анімації переходу,
        // софтверні шари рамок/ефектів) — інакше IllegalStateException і виліт
        boolean low = Perf.isLowEnd(this);
        GlideBuilder gb = new GlideBuilder().setDefaultRequestOptions(
                new RequestOptions()
                        .format(low ? DecodeFormat.PREFER_RGB_565
                                : DecodeFormat.PREFER_ARGB_8888)
                        .disallowHardwareConfig());
        if (low) {
            // Менше кешу картинок у пам'яті — менше шансів, що систему "приб'є" процес
            gb.setMemorySizeCalculator(new MemorySizeCalculator.Builder(this)
                    .setMemoryCacheScreens(1.5f).setBitmapPoolScreens(1.5f).build());
        }
        Glide.init(this, gb);
        if (low) ChatRepository.shrinkMemo(12);
        ThemeRuntime.init(this); // тема з файлу (.lutheme), якщо обрана
        SoftDepth.install(this); // «м'який 3D» для тем з ефектом глибини
        LuTheme.install(this); // тема, акцент
        AppLock.install(this); // код-пароль при запуску / поверненні
        PressFeedback.install(this); // пружинний натиск кнопок і карток по всьому застосунку
        ScreenGuard.install(this); // захист від tapjacking на екранах входу, «Недавні» з код-паролем
        CallManager.install(this); // вхідні дзвінки, поки застосунок відкритий
        FloatingPlayer.install(this); // плаваючий міні-плеєр поверх усіх екранів
        AppVisible.install(this);
        PlaybackService.install(this); // плеєр на екрані блокування і в шторці
        ChatsWidget.install(this); // віджет на робочому столі
        EarMode.install(this); // голосове біля вуха — у розмовний динамік
        LiveSync.install(this); // живе оновлення на всіх екранах (+ миттєво з пушів)
        Log.i("LinkUpBoot", "2/3 EdgeClient готовий, сесія: " + (EdgeClient.hasSession() ? "є" : "немає"));
    }

    private boolean isRestartProcess() {
        String name = null;
        if (Build.VERSION.SDK_INT >= 28) name = Application.getProcessName();
        else {
            try (BufferedReader r = new BufferedReader(new FileReader("/proc/self/cmdline"))) {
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
        StrictMode.setThreadPolicy(new StrictMode.ThreadPolicy.Builder()
                .detectDiskReads().detectDiskWrites().detectNetwork().detectCustomSlowCalls()
                .penaltyLog().build());
        StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects().detectLeakedRegistrationObjects().detectActivityLeaks()
                .detectLeakedSqlLiteObjects().detectFileUriExposure()
                .penaltyLog().build());
    }

    /** Системі бракує пам'яті — віддаємо кеші в пам'яті (на диску все лишається), щоб процес не вбили. */
    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        ChatRepository.trimMemory(level);
        if (level >= TRIM_MEMORY_RUNNING_LOW) Glide.get(this).trimMemory(level);
    }
}
