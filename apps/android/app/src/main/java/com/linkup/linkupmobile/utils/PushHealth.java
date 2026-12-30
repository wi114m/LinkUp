package com.linkup.linkupmobile.utils;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;
import androidx.core.app.NotificationManagerCompat;

import com.linkup.linkupmobile.service.MyFirebaseMessagingService;

import java.util.Locale;

/**
 * Чи можуть до людини взагалі дійти сповіщення: системний дозвіл, вимкнений канал,
 * а на Xiaomi / Huawei / Oppo / Vivo — автозапуск і "економія батареї", без яких змахнутий
 * з недавніх застосунок не отримує пушів. Підказує один раз (і далі — з Налаштувань).
 */
public final class PushHealth {

    private static final String PREFS = "lu_push_health";
    private static final String K_AUTOSTART_SEEN = "autostart_seen";
    private static final String K_LAST_ASK = "last_ask";

    private PushHealth() { }

    /** Сповіщення дозволені системою (і хоч один канал не вимкнено). */
    public static boolean notificationsAllowed(Context c) {
        NotificationManagerCompat nm = NotificationManagerCompat.from(c);
        if (!nm.areNotificationsEnabled()) return false;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager m = c.getSystemService(NotificationManager.class);
            if (m != null) {
                boolean any = false, open = false;
                for (NotificationChannel ch : m.getNotificationChannels()) {
                    if (!ch.getId().startsWith("lu_msg")) continue;
                    any = true;
                    if (ch.getImportance() != NotificationManager.IMPORTANCE_NONE) open = true;
                }
                if (any && !open) return false;
            }
        }
        return true;
    }

    /** Оболонки, що "вбивають" змахнуті застосунки й не пропускають до них пуші без автозапуску. */
    public static boolean aggressiveVendor() {
        String m = (Build.MANUFACTURER + " " + Build.BRAND).toLowerCase(Locale.ROOT);
        return m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") || m.contains("huawei")
                || m.contains("honor") || m.contains("oppo") || m.contains("realme") || m.contains("vivo")
                || m.contains("oneplus") || m.contains("meizu") || m.contains("asus");
    }

    /**
     * Перевірка на головному екрані: не частіше раза на 3 дні, щоб не набридати.
     * force — з Налаштувань: показати все, що може заважати, навіть якщо вже показували.
     */
    public static void check(Activity a, boolean force) {
        if (a == null || a.isFinishing()) return;
        SharedPreferences p = a.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long now = System.currentTimeMillis();
        if (!force && now - p.getLong(K_LAST_ASK, 0) < 3 * 86_400_000L) return;
        if (!notificationsAllowed(a)) {
            p.edit().putLong(K_LAST_ASK, now).apply();
            Glass.dialog(new AlertDialog.Builder(a)
                    .setTitle(L.t("Сповіщення вимкнені"))
                    .setMessage(L.t("LinkUp не може показати, що вам написали. Увімкніть сповіщення для LinkUp у налаштуваннях телефона."))
                    .setPositiveButton(L.t("Увімкнути"), (d, w) -> openNotificationSettings(a))
                    .setNegativeButton(L.t("Пізніше"), null)
                    .show());
            return;
        }
        if (aggressiveVendor() && (force || !p.getBoolean(K_AUTOSTART_SEEN, false))) {
            p.edit().putLong(K_LAST_ASK, now).putBoolean(K_AUTOSTART_SEEN, true).apply();
            Glass.dialog(new AlertDialog.Builder(a)
                    .setTitle(L.t("Щоб повідомлення приходили завжди"))
                    .setMessage(L.t("На цьому телефоні система вимикає застосунки, змахнуті з недавніх, і сповіщення до них не доходять.\n\n1. Увімкніть «Автозапуск» для LinkUp.\n2. У «Контроль активності» / «Батарея» оберіть «Без обмежень»."))
                    .setPositiveButton(L.t("Відкрити налаштування"), (d, w) -> openAutostart(a))
                    .setNegativeButton(L.t("Готово"), null)
                    .show());
            return;
        }
        if (force) {
            // усе гаразд на боці телефона — показуємо тестове сповіщення, щоб людина побачила, як воно виглядає
            MyFirebaseMessagingService.showTest(a);
            Toast.makeText(a, L.t("Дозволи в порядку — надіслали тестове сповіщення"), Toast.LENGTH_LONG).show();
        }
    }

    public static void openNotificationSettings(Context c) {
        Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, c.getPackageName())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!tryStart(c, i)) openAppDetails(c);
    }

    /** Сторінка автозапуску конкретної оболонки; не знайшли — сторінка застосунку в налаштуваннях. */
    public static void openAutostart(Context c) {
        ComponentName[] known = {
                new ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
                new ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
                new ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
                new ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
                new ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
                new ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
                new ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
                new ComponentName("com.asus.mobilemanager", "com.asus.mobilemanager.autostart.AutoStartActivity"),
        };
        for (ComponentName cn : known) {
            if (tryStart(c, new Intent().setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) return;
        }
        openAppDetails(c);
    }

    private static void openAppDetails(Context c) {
        tryStart(c, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.getPackageName()))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private static boolean tryStart(Context c, Intent i) {
        try {
            c.startActivity(i);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
