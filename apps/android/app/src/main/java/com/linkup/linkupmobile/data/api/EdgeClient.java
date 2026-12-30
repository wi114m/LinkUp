package com.linkup.linkupmobile.data.api;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.annotation.NonNull;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.linkup.linkupmobile.ui.auth.WelcomeActivity;
import com.linkup.linkupmobile.utils.Accounts;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.SessionManager;
import com.linkup.linkupmobile.utils.TokenManager;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.ConnectionPool;
import okhttp3.Dispatcher;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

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

    /**
     * pingInterval: з'єднання одне на всі запити, і після зміни мережі (Wi-Fi → мобільний) воно може «померти» мовчки —
     * без перевірки запити чекали б на ньому до 30 с. Так за 5–10 с воно закривається, а запит іде новим.
     */
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .pingInterval(5, TimeUnit.SECONDS)
            .dispatcher(dispatcher(16)) // усі йдуть одним з'єднанням; типові 5 змушували б повідомлення чекати на чужі запити
            .build();

    /**
     * Файли — окремими з'єднаннями: велике відео не стоїть перед повідомленнями, і без перевірок —
     * на повільній мережі відповідь на них застрягла б за самим файлом і обірвала вивантаження.
     */
    private static final OkHttpClient FILES = HTTP.newBuilder()
            .pingInterval(0, TimeUnit.SECONDS)
            .connectionPool(new ConnectionPool())
            .dispatcher(dispatcher(5))
            .build();

    /** Друга спроба — завжди свіжим з'єднанням: нічого не тримає про запас. */
    private static final OkHttpClient FRESH = HTTP.newBuilder()
            .pingInterval(0, TimeUnit.SECONDS)
            .connectionPool(new ConnectionPool(0, 1, TimeUnit.SECONDS))
            .dispatcher(dispatcher(5))
            .build();
    private static final long SECOND_TRY_MS = 3000;

    private static Dispatcher dispatcher(int perHost) {
        Dispatcher d = new Dispatcher();
        d.setMaxRequestsPerHost(perHost);
        return d;
    }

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

    // Сесія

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
        HTTP.newCall(r).enqueue(new Callback() {
            @Override public void onFailure(@NonNull Call c, @NonNull IOException e) { }
            @Override public void onResponse(@NonNull Call c, @NonNull Response response) { response.close(); }
        });
    }

    public static OkHttpClient http() {
        return HTTP;
    }

    /** Для вивантаження й завантаження файлів та чужих сайтів. */
    public static OkHttpClient files() {
        return FILES;
    }

    /** Застосунок пішов у фон: вільні з'єднання закриваємо, щоб перевірки не будили радіо. */
    public static void closeIdle() {
        new Thread(() -> HTTP.connectionPool().evictAll(), "close-idle").start(); // закриття TLS — це мережа, не на головному
    }

    /** Назва пристрою для списку активних сеансів (як на десктопі). */
    public static String deviceInfo() {
        String model = Build.MANUFACTURER + " " + Build.MODEL;
        return "LinkUp Android · " + model.trim() + " (Android " + Build.VERSION.RELEASE + ")";
    }

    // Запити

    /** Виклик action-функції: { "action": ..., ...params }. null-значення пропускаються. */
    public static Call action(String function, String action, ResultCallback callback, Object... keyValues) {
        return post(function, body(action, keyValues), callback);
    }

    /**
     * Те саме, але якщо відповіді немає SECOND_TRY_MS — паралельно ще раз свіжим з'єднанням; береться перша вдала відповідь.
     * Лише для дій, які сервер упізнає як повтор (messages/send з clientId). Викликати з головного потоку.
     */
    public static void actionTwice(String function, String action, ResultCallback callback, Object... keyValues) {
        final JsonObject body = body(action, keyValues);
        final String token = sessionToken;
        final Call[] calls = new Call[2];
        final int[] waiting = {1};
        final boolean[] done = {false};
        final Runnable[] second = new Runnable[1];
        final ResultCallback once = new ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject result) {
                if (done[0]) return;
                finish();
                callback.onSuccess(result);
            }
            @Override public void onError(int status, @NonNull String error) {
                if (done[0] || --waiting[0] > 0) return; // друга ще летить — може, їй пощастить
                finish();
                callback.onError(status, error);
            }
            private void finish() {
                done[0] = true;
                MAIN.removeCallbacks(second[0]);
                for (Call c : calls) if (c != null) c.cancel();
            }
        };
        second[0] = () -> {
            if (done[0]) return;
            waiting[0]++;
            calls[1] = post(FRESH, function, body, once, token);
        };
        calls[0] = post(HTTP, function, body, once, token);
        MAIN.postDelayed(second[0], SECOND_TRY_MS);
    }

    private static JsonObject body(String action, Object... keyValues) {
        if (keyValues.length % 2 != 0) throw new IllegalArgumentException("keyValues must be key/value pairs");
        JsonObject body = new JsonObject();
        body.addProperty("action", action);
        for (int i = 0; i < keyValues.length; i += 2) {
            Object value = keyValues[i + 1];
            if (value == null) continue;
            body.add((String) keyValues[i], value instanceof JsonElement ? (JsonElement) value : GSON.toJsonTree(value));
        }
        return body;
    }

    /** Базовий POST на /functions/v1/{function}. */
    public static Call post(String function, JsonObject body, ResultCallback callback) {
        return post(function, body, callback, sessionToken);
    }

    /** Закрити сеанс за його власним токеном (вихід, який не дійшов до сервера, — уже без активного акаунта чи з іншим). */
    public static void closeSession(String token, ResultCallback callback) {
        JsonObject body = new JsonObject();
        body.addProperty("action", "logout");
        post(FN_AUTH, body, callback, token);
    }

    private static Call post(String function, JsonObject body, ResultCallback callback, final String token) {
        return post(HTTP, function, body, callback, token);
    }

    private static Call post(OkHttpClient client, String function, JsonObject body, ResultCallback callback, final String token) {
        Request.Builder rb = new Request.Builder()
                .url(FUNCTIONS_BASE + function)
                .header("apikey", SUPABASE_ANON_KEY)
                .header("Authorization", "Bearer " + SUPABASE_ANON_KEY)
                .header("x-region", FUNCTIONS_REGION)
                .post(RequestBody.create(GSON.toJson(body), JSON_TYPE));

        if (token != null && !token.isEmpty()) rb.header("x-session-token", token);

        final String action = body.has("action") ? body.get("action").getAsString() : "";
        Call call = client.newCall(rb.build());
        call.enqueue(new Callback() {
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
            SessionManager sm = new SessionManager(ctx);
            sm.clearLocalSession();
            if (sm.switchedToOther) { Accounts.relaunch(ctx, null, 300); return; }
            Intent intent = new Intent(ctx, WelcomeActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            intent.putExtra("SESSION_ENDED_REASON", reason);
            ctx.startActivity(intent);
        });
    }

    // JSON-хелпери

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

    public static JsonArray arr(JsonObject o, String key) {
        if (o == null || !o.has(key) || !o.get(key).isJsonArray()) return new JsonArray();
        return o.getAsJsonArray(key);
    }

    public static Gson gson() {
        return GSON;
    }
}
