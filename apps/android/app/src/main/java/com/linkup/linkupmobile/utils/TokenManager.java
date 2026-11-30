package com.linkup.linkupmobile.utils;

import android.content.Context;
import android.content.SharedPreferences;

public class TokenManager {
    private static final String PREF_NAME = "LinkUpPrefs"; // Єдина назва файлу
    private static final String KEY_JWT_TOKEN = "KEY_JWT_TOKEN";
    private static final String KEY_USER_ID = "KEY_USER_ID";
    private static final String KEY_USER_NAME = "KEY_USER_NAME";
    private static final String KEY_USER_AVATAR = "KEY_USER_AVATAR";

    private final SharedPreferences prefs;

    public TokenManager(Context context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    /** Розшифрований токен у пам'яті процесу — щоб не звертатися до Keystore на кожну перевірку. */
    private static volatile String cached;

    public void saveSession(String userId, String token, String name, String avatarUrl) {
        SharedPreferences.Editor editor = prefs.edit();
        if (userId != null) editor.putString(KEY_USER_ID, userId);
        if (token != null) {
            String enc = SecureStore.encrypt(token);
            // Keystore недоступний (рідкісні прошивки) — лишаємо як було, щоб людину не викидало з акаунта
            editor.putString(KEY_JWT_TOKEN, enc != null ? enc : token);
            cached = token;
        }
        if (name != null) editor.putString(KEY_USER_NAME, name);
        if (avatarUrl != null) editor.putString(KEY_USER_AVATAR, avatarUrl);
        editor.apply();
    }

    public String getUserId() {
        return prefs.getString(KEY_USER_ID, null);
    }

    public String getToken() {
        String c = cached;
        if (c != null) return c;
        String stored = prefs.getString(KEY_JWT_TOKEN, null);
        if (stored == null) return null;
        if (SecureStore.isEncrypted(stored)) {
            c = SecureStore.decrypt(stored);
            if (c == null) { // ключ зник (скидання, перенесення на інший телефон) — сесія недійсна
                prefs.edit().remove(KEY_JWT_TOKEN).apply();
                return null;
            }
        } else {
            c = stored; // старі встановлення: токен ще відкритим текстом — шифруємо на місці
            String enc = SecureStore.encrypt(stored);
            if (enc != null) prefs.edit().putString(KEY_JWT_TOKEN, enc).apply();
        }
        cached = c;
        return c;
    }

    /** Забути розшифрований токен у пам'яті (файл сесії щойно підмінили — перемикання акаунтів). */
    public static void resetCache() { cached = null; }

    public void clearSession() {
        cached = null;
        prefs.edit().clear().apply();
    }

    public String getUserName() {
        return prefs.getString(KEY_USER_NAME, null);
    }
}