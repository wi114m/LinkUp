package com.linkup.linkupmobile.utils;

import android.content.Context;
import android.net.ConnectivityManager;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Автозавантаження медіа окремо для Wi-Fi і мобільної мережі (як у Telegram).
 * Вимкнено — у чаті лише те, що вже є в кеші; решта чекає натискання «завантажити».
 */
public final class AutoDownload {

    private AutoDownload() { }

    public enum Kind { PHOTO, VIDEO }

    public static final String PHOTO_WIFI = "auto_photo_wifi", PHOTO_CELL = "auto_photo_cell",
            VIDEO_WIFI = "auto_video_wifi", VIDEO_CELL = "auto_video_cell";

    /** Типово: через Wi-Fi усе, через мобільну — лише фото. */
    public static boolean def(String key) {
        return !VIDEO_CELL.equals(key);
    }

    public static String key(Kind k, boolean metered) {
        if (k == Kind.PHOTO) return metered ? PHOTO_CELL : PHOTO_WIFI;
        return metered ? VIDEO_CELL : VIDEO_WIFI;
    }

    /**
     * Чи вантажити одразу. Своє, локальне (ще не надіслане) і вже дозволене вручну — завжди.
     * Мережі немає — нічого не відкладаємо: однаково не завантажиться, а кеш покаже, що є.
     */
    public static boolean decide(Kind k, boolean online, boolean metered, boolean mine, boolean manual, boolean pref) {
        if (mine || manual || !online) return true;
        return pref;
    }

    /** Що користувач уже натиснув «завантажити» (на час роботи застосунку). */
    private static final Set<String> MANUAL = Collections.synchronizedSet(new HashSet<>());

    public static void allow(String url) { if (url != null) MANUAL.add(url); }

    public static boolean allowed(String url) { return url != null && MANUAL.contains(url); }

    public static boolean shouldLoad(Context c, Kind k, String url, boolean mine) {
        ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
        boolean online = cm != null && cm.getActiveNetwork() != null;
        boolean metered = cm == null || cm.isActiveNetworkMetered(); // мобільна мережа або Wi-Fi з лімітом
        String key = key(k, metered);
        return decide(k, online, metered, mine, allowed(url), AppPrefs.bool(c, key, def(key)));
    }
}
