package com.linkup.linkupmobile.utils;

import android.content.Context;
import android.content.SharedPreferences;

import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.model.User;
import com.linkup.linkupmobile.data.repository.AuthRepository;
import com.linkup.linkupmobile.service.ChatsWidget;

public class SessionManager {
    // Назва нашого файлу налаштувань (буде прихований у системі)
    private static final String PREF_NAME = "LinkUpSecureSession";
    private static final String KEY_IS_LOGGED_IN = "isLoggedIn";

    // Дані користувача
    private static final String KEY_USER_ID = "userId";
    // Повне ім'я: ім'я та прізвище
    private static final String KEY_USER_NAME = "userName";
    private static final String KEY_USER_EMAIL = "userEmail";
    private static final String KEY_USER_AVATAR = "userAvatar";

    private final Context appContext;
    private SharedPreferences prefs;
    private SharedPreferences.Editor editor;

    public SessionManager(Context context) {
        // MODE_PRIVATE гарантує, що інші додатки не матимуть доступу до цих даних
        appContext = context.getApplicationContext();
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        editor = prefs.edit();
    }

    // Збереження даних при успішному логіні/реєстрації
    public void saveUserSession(User user) {
        editor.putBoolean(KEY_IS_LOGGED_IN, true);
        editor.putString(KEY_USER_ID, user.getId());

        editor.putString(KEY_USER_NAME, user.getName());

        editor.putString(KEY_USER_EMAIL, user.getEmail());
        editor.putString(KEY_USER_AVATAR, user.getAvatarUrl());
        editor.apply(); // apply() працює асинхронно і безпечно
    }

    // Отримання поточного користувача для MainActivity
    public User getCurrentUser() {
        if (!isLoggedIn()) return null;

        User user = new User();
        user.setId(prefs.getString(KEY_USER_ID, ""));

        user.setName(prefs.getString(KEY_USER_NAME, L.t("Користувач")));

        user.setEmail(prefs.getString(KEY_USER_EMAIL, ""));
        user.setAvatarUrl(prefs.getString(KEY_USER_AVATAR, ""));

        return user;
    }

    // Перевірка статусу логіну
    public boolean isLoggedIn() {
        // Без токена сесії Edge Functions (старі встановлення до міграції) — вважаємо, що не увійшли
        String token = new TokenManager(appContext).getToken();
        return prefs.getBoolean(KEY_IS_LOGGED_IN, false) && token != null && token.length() >= 20;
    }

    // Очищення сесії (Вихід з акаунту)
    public void logoutUser() {
        // Завершуємо сесію на сервері (best effort), потім чистимо все локально
        new AuthRepository().logout();
        clearLocalSession();
    }

    /**
     * Лише локальне очищення (коли сервер уже відхилив сесію).
     * Якщо на телефоні є інші акаунти — одразу стає активним один із них (див. {@link #switchedToOther}).
     */
    public void clearLocalSession() {
        String was = getUserId();
        editor.clear();
        editor.commit();
        new TokenManager(appContext).clearSession();
        EdgeClient.setSessionToken(null);
        EdgeClient.setAdmin(false);
        ChatShortcuts.clearAll(appContext); // ярлики чатів — лише для свого акаунта
        Drafts.clearAll(appContext); // і чернетки
        if (was != null) switchedToOther = Accounts.onLoggedOut(appContext, was);
        ChatsWidget.refresh(appContext); // чатів цього акаунта на робочому столі більше не видно
        if (!switchedToOther) LocalCache.clear(); // кеш чатів/повідомлень (ключі з id акаунта — іншим не заважає)
    }

    /** Після виходу активним став інший акаунт цього телефона — треба перезапуститись, а не на екран входу. */
    public boolean switchedToOther;

    public void saveUser(User user) {
        if (user == null) return;

        editor.putBoolean(KEY_IS_LOGGED_IN, true);
        editor.putString(KEY_USER_ID, user.getId());
        editor.putString(KEY_USER_EMAIL, user.getEmail());

        // Формуємо повне ім'я з частин (безпечніше для редагування профілю)
        String fullName = "";
        if (user.getFirstName() != null) {
            fullName += user.getFirstName();
        }
        if (user.getLastName() != null && !user.getLastName().isEmpty()) {
            if (!fullName.isEmpty()) fullName += " ";
            fullName += user.getLastName();
        }

        // Якщо ім'я вийшло пустим, пробуємо взяти старе getName() або ставимо "Користувач"
        if (fullName.trim().isEmpty()) {
            fullName = user.getName() != null ? user.getName() : L.t("Користувач");
        }

        editor.putString(KEY_USER_NAME, fullName);

        if (user.getAvatarUrl() != null) {
            editor.putString(KEY_USER_AVATAR, user.getAvatarUrl());
        }

        editor.apply();
    }

    public String getUserId() {
        return prefs.getString(KEY_USER_ID, null);
    }

    /** Моє ім'я, як його збережено при вході (для "Переслано від"). */
    public String getUserName() {
        return prefs.getString(KEY_USER_NAME, null);
    }
}