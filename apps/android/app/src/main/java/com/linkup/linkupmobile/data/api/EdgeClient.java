package com.linkup.linkupmobile.data.api;

import com.linkup.linkupmobile.utils.L;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.linkup.linkupmobile.utils.TokenManager;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * HTTP-клієнт до Supabase Edge Functions (той самий контракт, що й у десктопного EdgeFunctionClient).
 *
 * Клієнт знає лише публічні URL та anon key. Доступ до даних — тільки через функції:
 * після входу сервер видає токен сесії, який іде в заголовку x-session-token з кожним запитом.
 * Шифрування полів і повідомлень повністю на сервері.
 *
 * Усі колбеки викликаються в головному потоці (як було з Retrofit), тож UI-код не змінюється.
 */
public final class EdgeClient {

    public static final String SUPABASE_URL = "https://xaamrjtilqulkgnyearz.supabase.co";
    public static final String SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InhhYW1yanRpbHF1bGtnbnllYXJ6Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3Njg0MDM2OTUsImV4cCI6MjA4Mzk3OTY5NX0.pfcSp-qwGyAfo-KQL0NqgGFB25phsOdOacg-w4PH7eA";
    private static final String FUNCTIONS_BASE = SUPABASE_URL + "/functions/v1/";
    /**
     * База даних LinkUp — у West EU (Ireland). Без цього заголовка функція запускається в найближчому
     * до телефона регіоні (для України — Франкфурт), і кожен із 5–8 запитів до бази летить в Ірландію й назад.
     * З ним функція працює поруч із базою: запити до неї майже миттєві.
     */
    private static final String FUNCTIONS_REGION = "eu-west-1";

    // Назви функцій
    public static final String FN_AUTH = "auth";
    public static final String FN_SEND_CODE = "send-verification-email";
    public static final String FN_CHAT = "chat-actions";
    public static final String FN_MESSAGES = "messages";
    public static final String FN_PROFILE = "user-profile";
    public static final String FN_UPLOAD = "upload";
    public static final String FN_PRESENCE = "presence";

    /** Коди помилок сесії, після яких треба вийти з акаунта. */
    public static final String SESSION_INVALID = "SESSION_INVALID";
    public static final String ACCOUNT_BANNED = "ACCOUNT_BANNED";

    /** Статус для мережевих помилок (немає відповіді від сервера). */
    public static final int STATUS_NETWORK = -1;

    private static final MediaType JSON_TYPE = MediaType.parse("application/json; charset=utf-8");
    private static final Gson GSON = new Gson();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build();

    private static volatile String sessionToken;
    private static volatile Context appContext;

    private EdgeClient() { }

    public interface ResultCallback {
        void onSuccess(@NonNull JsonObject result);
        void onError(int status, @NonNull String error);
    }

    /** Позначка: onSuccess такого колбека викликається у фоновому потоці (важкий розбір JSON не гальмує UI). */
    public interface Background { }

    public static Context context() { return appContext; }

    /** Виконати на головному потоці. */
    public static void main(Runnable r) { MAIN.post(r); }

    // ══════════════════════════════════════════════
    // Сесія
    // ══════════════════════════════════════════════

    /** Викликається з LinkUpApp.onCreate: підтягує збережений токен сесії. */
    public static void init(Context context) {
        appContext = context.getApplicationContext();
        String saved = new TokenManager(appContext).getToken();
        if (saved != null && !saved.isEmpty()) sessionToken = saved;
    }

    public static void setSessionToken(String token) {
        sessionToken = token;
    }

    public static String getSessionToken() {
        return sessionToken;
    }

    private static volatile String myUserId;

    /** ID поточного користувача (для позначки "Ви:" у прев'ю тощо). */
    public static void setMyUserId(String id) { myUserId = id; }
    public static String getMyUserId() { return myUserId; }

    private static volatile boolean myAdmin;
    /** Я — адміністратор LinkUp (system_role = admin, з профілю «me»). */
    public static boolean isAdmin() { return myAdmin; }
    public static void setAdmin(boolean admin) { myAdmin = admin; }

    public static boolean hasSession() {
        String t = sessionToken;
        return t != null && t.length() >= 20;
    }

    /**
     * Прогрів: відкриваємо TLS/HTTP2-з'єднання з Supabase ще під час заставки, щоб перший справжній
     * запит (список чатів) не чекав рукостискання (на мобільному — 200–500 мс).
     */
    public static void warmUp() {
        Request r = new Request.Builder().url(FUNCTIONS_BASE + FN_PRESENCE)
                .method("OPTIONS", null)
                .header("x-region", FUNCTIONS_REGION)
                .build();
        HTTP.newCall(r).enqueue(new okhttp3.Callback() {
            @Override public void onFailure(@NonNull Call c, @NonNull IOException e) { }
            @Override public void onResponse(@NonNull Call c, @NonNull Response response) { response.close(); }
        });
    }

    public static OkHttpClient http() {
        return HTTP;
    }

    /** Назва пристрою для списку активних сеансів (як на десктопі). */
    public static String deviceInfo() {
        String model = Build.MANUFACTURER + " " + Build.MODEL;
        return "LinkUp Android · " + model.trim() + " (Android " + Build.VERSION.RELEASE + ")";
    }

    // ══════════════════════════════════════════════
    // Запити
    // ══════════════════════════════════════════════

    /** Виклик action-функції: { "action": ..., ...params }. null-значення пропускаються. */
    public static Call action(String function, String action, ResultCallback callback, Object... keyValues) {
        if (keyValues.length % 2 != 0) throw new IllegalArgumentException("keyValues must be key/value pairs");
        JsonObject body = new JsonObject();
        body.addProperty("action", action);
        for (int i = 0; i < keyValues.length; i += 2) {
            Object value = keyValues[i + 1];
            if (value == null) continue;
            body.add((String) keyValues[i], value instanceof JsonElement ? (JsonElement) value : GSON.toJsonTree(value));
        }
        return post(function, body, callback);
    }

    /** Базовий POST на /functions/v1/{function}. */
    public static Call post(String function, JsonObject body, ResultCallback callback) {
        Request.Builder rb = new Request.Builder()
                .url(FUNCTIONS_BASE + function)
                .header("apikey", SUPABASE_ANON_KEY)
                .header("Authorization", "Bearer " + SUPABASE_ANON_KEY)
                .header("x-region", FUNCTIONS_REGION)
                .post(RequestBody.create(GSON.toJson(body), JSON_TYPE));

        final String token = sessionToken;
        if (token != null && !token.isEmpty()) rb.header("x-session-token", token);

        final String action = body.has("action") ? body.get("action").getAsString() : "";
        Call call = HTTP.newCall(rb.build());
        call.enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(@NonNull Call c, @NonNull IOException e) {
                if (c.isCanceled()) return;
                Log.w("EdgeClient", function + ":" + action + " network: " + e.getMessage());
                deliverError(callback, STATUS_NETWORK, L.t("Немає з'єднання з сервером"));
            }

            @Override
            public void onResponse(@NonNull Call c, @NonNull Response response) {
                int status = response.code();
                String raw;
                try {
                    raw = response.body() != null ? response.body().string() : "";
                } catch (IOException e) {
                    deliverError(callback, STATUS_NETWORK, L.t("Обрив з'єднання"));
                    return;
                } finally {
                    response.close();
                }

                JsonObject json = null;
                try {
                    JsonElement el = raw.isEmpty() ? null : JsonParser.parseString(raw);
                    if (el != null && el.isJsonObject()) json = el.getAsJsonObject();
                } catch (Exception ignored) { }

                if (json == null) {
                    deliverError(callback, status, L.t("Порожня або некоректна відповідь сервера (") + status + ")");
                    return;
                }

                if (json.has("error") && !json.get("error").isJsonNull()) {
                    String error = json.get("error").getAsString();
                    Log.w("EdgeClient", function + ":" + action + " → " + status + " " + error);
                    if (token != null && (SESSION_INVALID.equals(error) || ACCOUNT_BANNED.equals(error))
                            && token.equals(sessionToken)) {
                        handleSessionInvalid(error);
                    }
                    deliverError(callback, status, error);
                    return;
                }

                if (status / 100 != 2) {
                    deliverError(callback, status, L.t("Помилка сервера (") + status + ")");
                    return;
                }

                final JsonObject result = json;
                if (callback instanceof Background) {
                    try {
                        callback.onSuccess(result);
                    } catch (Throwable t) {
                        Log.e("EdgeClient", function + ":" + action + " parse", t);
                        deliverError(callback, status, L.t("Порожня або некоректна відповідь сервера (") + status + ")");
                    }
                } else {
                    MAIN.post(() -> { if (callback != null) callback.onSuccess(result); });
                }
            }
        });
        return call;
    }

    private static void deliverError(ResultCallback cb, int status, String error) {
        MAIN.post(() -> { if (cb != null) cb.onError(status, error); });
    }

    /** Сервер відхилив сесію (прострочена, відкликана, бан): чистимо все і повертаємо на вітальний екран. */
    private static void handleSessionInvalid(String reason) {
        sessionToken = null;
        Context ctx = appContext;
        if (ctx == null) return;
        MAIN.post(() -> {
            com.linkup.linkupmobile.utils.SessionManager sm = new com.linkup.linkupmobile.utils.SessionManager(ctx);
            sm.clearLocalSession();
            if (sm.switchedToOther) { com.linkup.linkupmobile.utils.Accounts.relaunch(ctx, null, 300); return; }
            Intent intent = new Intent(ctx, com.linkup.linkupmobile.ui.auth.WelcomeActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            intent.putExtra("SESSION_ENDED_REASON", reason);
            ctx.startActivity(intent);
        });
    }

    // ══════════════════════════════════════════════
    // JSON-хелпери
    // ══════════════════════════════════════════════

    public static String str(JsonObject o, String key) {
        if (o == null || !o.has(key) || o.get(key).isJsonNull()) return null;
        JsonElement e = o.get(key);
        return e.isJsonPrimitive() ? e.getAsString() : e.toString();
    }

    public static boolean bool(JsonObject o, String key) {
        if (o == null || !o.has(key) || o.get(key).isJsonNull()) return false;
        try { return o.get(key).getAsBoolean(); } catch (Exception e) { return false; }
    }

    public static int integer(JsonObject o, String key) {
        if (o == null || !o.has(key) || o.get(key).isJsonNull()) return 0;
        try { return o.get(key).getAsInt(); } catch (Exception e) { return 0; }
    }

    public static JsonObject obj(JsonObject o, String key) {
        if (o == null || !o.has(key) || !o.get(key).isJsonObject()) return null;
        return o.getAsJsonObject(key);
    }

    public static com.google.gson.JsonArray arr(JsonObject o, String key) {
        if (o == null || !o.has(key) || !o.get(key).isJsonArray()) return new com.google.gson.JsonArray();
        return o.getAsJsonArray(key);
    }

    public static Gson gson() {
        return GSON;
    }
}
