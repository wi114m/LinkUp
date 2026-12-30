package com.linkup.linkupmobile.utils;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import com.google.gson.JsonObject;
import com.linkup.linkupmobile.data.api.EdgeClient;

import java.util.HashSet;
import java.util.Set;

/**
 * Вихід з акаунта, який сервер ще не підтвердив. Без мережі (чи коли процес одразу закрили) запит губився,
 * і сеанс висів у «Активних сеансах» ще місяць. Токен лежить зашифрованим, доки сервер не закриє той сеанс.
 */
public final class PendingLogout {

    private static final String PREFS = "lu_logout", KEY = "tokens";
    /** Уже в дорозі — щоб не слати двічі. */
    private static final Set<String> BUSY = new HashSet<>();

    private PendingLogout() { }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static Set<String> all(Context c) { return new HashSet<>(prefs(c).getStringSet(KEY, new HashSet<>())); }

    /** Закрити сеанс цього токена зараз, а якщо не вийде — за наступної нагоди. */
    public static void close(Context c, String token) {
        String enc = SecureStore.encrypt(token);
        if (enc == null) { EdgeClient.closeSession(token, null); return; } // Keystore недоступний: відкритим текстом не зберігаємо
        Set<String> s = all(c);
        s.add(enc);
        prefs(c).edit().putStringSet(KEY, s).commit(); // процес можуть перезапустити одразу після виходу
        send(c, enc, token);
    }

    /** Дослати те, що не дійшло. */
    public static void flush(Context c) {
        for (String enc : all(c)) {
            String token = SecureStore.decrypt(enc);
            if (token == null || token.equals(EdgeClient.getSessionToken())) drop(c, enc);
            else send(c, enc, token);
        }
    }

    private static void send(Context c, String enc, String token) {
        if (!BUSY.add(enc)) return;
        EdgeClient.closeSession(token, new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) { BUSY.remove(enc); drop(c, enc); }
            @Override public void onError(int status, @NonNull String error) {
                BUSY.remove(enc);
                if (status == 401 || status == 403) drop(c, enc); // сеансу вже немає
            }
        });
    }

    private static void drop(Context c, String enc) {
        Set<String> s = all(c);
        if (s.remove(enc)) prefs(c).edit().putStringSet(KEY, s).apply();
    }
}
