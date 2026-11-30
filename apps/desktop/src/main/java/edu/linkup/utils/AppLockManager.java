package edu.linkup.utils;

import java.util.prefs.Preferences;

/**
 * Локальні налаштування код-пароля: через скільки хвилин бездіяльності блокувати застосунок.
 * Сам PIN зберігається лише на сервері (хешем); тут — тільки зручності цього пристрою.
 */
public final class AppLockManager {

    /** Варіанти автоблокування в хвилинах (0 — лише при запуску). */
    public static final int[] AUTOLOCK_OPTIONS = {0, 1, 5, 15, 60};
    private static final int DEFAULT_MINUTES = 5;

    private static final Preferences PREFS = Preferences.userNodeForPackage(AppLockManager.class).node("security");

    private AppLockManager() { }

    private static String key(String userId) {
        return "autolock_" + (userId == null ? "default" : userId);
    }

    public static int getAutoLockMinutes(String userId) {
        return PREFS.getInt(key(userId), DEFAULT_MINUTES);
    }

    public static void setAutoLockMinutes(String userId, int minutes) {
        PREFS.putInt(key(userId), Math.max(0, minutes));
    }

    public static String label(int minutes) {
        if (minutes <= 0) return I18n.tr("lock.auto_on_start", "При запуску");
        if (minutes < 60) return minutes + " " + I18n.tr("unit.min", "хв");
        return (minutes / 60) + " " + I18n.tr("unit.hour", "год");
    }
}
