package com.linkup.linkupmobile.utils;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Чернетки: недописаний текст у кожному чаті (лише на цьому телефоні).
 * Ключ — id чату; для нового особистого чату, якого ще немає на сервері, — "u:" + id співрозмовника.
 */
public final class Drafts {

    private static final String PREFS = "lu_drafts";
    private static SharedPreferences sp;

    private Drafts() { }

    private static SharedPreferences sp(Context c) {
        if (sp == null) sp = c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return sp;
    }

    /** Чернетка або null. */
    public static String get(Context c, String key) {
        if (c == null || key == null) return null;
        String s = sp(c).getString(key, null);
        return s != null && !s.trim().isEmpty() ? s : null;
    }

    /** Зберегти (порожнє — прибрати). */
    public static void put(Context c, String key, String text) {
        if (c == null || key == null) return;
        if (text == null || text.trim().isEmpty()) sp(c).edit().remove(key).apply();
        else sp(c).edit().putString(key, text).apply();
    }

    public static void clear(Context c, String key) { put(c, key, null); }

    /** Вихід з акаунта — чернетки не переходять до іншої людини. */
    public static void clearAll(Context c) {
        if (c != null) sp(c).edit().clear().apply();
    }
}
