package com.linkup.linkupmobile.utils;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.linkup.linkupmobile.data.api.EdgeClient;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Дрібні зміни без оновлення в Google Play: вимикачі функцій, числа, тексти й оголошення з функції app-config.
 * Копія лежить на телефоні, тож діє з першої секунди й без інтернету. Немає ні сервера, ні копії —
 * усе працює, як зібрано. Код так не оновлюється (правила Google Play): лише дані.
 */
public final class RemoteConfig {

    public static final String PLAYER = "player", POLLS = "polls", FOLDERS = "folders", CALLS = "calls", NEARBY = "nearby";

    private static final String FILE = "lu_remote", JSON = "json", CLOSED = "banner_closed";
    private static final long EVERY_MS = 10 * 60_000L, RETRY_MS = 60_000L;

    private static volatile RemoteRules.Data data = new RemoteRules.Data();
    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
    private static Context app;
    private static long askedAt;
    private static String askedFor;
    private static boolean busy;

    private RemoteConfig() { }

    /** Після L.init і EdgeClient.init. */
    public static void install(Application a) {
        app = a;
        String raw = prefs().getString(JSON, null);
        if (raw != null) {
            try { apply(JsonParser.parseString(raw).getAsJsonObject()); }
            catch (Exception e) { Log.w("RemoteConfig", "saved copy: " + e); }
        }
        a.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityResumed(@NonNull Activity x) { refresh(); }
            @Override public void onActivityCreated(@NonNull Activity x, @Nullable Bundle b) { }
            @Override public void onActivityStarted(@NonNull Activity x) { }
            @Override public void onActivityPaused(@NonNull Activity x) { }
            @Override public void onActivityStopped(@NonNull Activity x) { }
            @Override public void onActivitySaveInstanceState(@NonNull Activity x, @NonNull Bundle b) { }
            @Override public void onActivityDestroyed(@NonNull Activity x) { }
        });
    }

    /** Не частіше ніж раз на 10 хвилин; щойно змінився сеанс — одразу (функція може бути ввімкнена лише декому). */
    private static void refresh() {
        long now = SystemClock.elapsedRealtime();
        String who = EdgeClient.getSessionToken();
        if (busy || askedAt != 0 && now - askedAt < EVERY_MS && Objects.equals(who, askedFor)) return;
        busy = true;
        askedAt = now;
        askedFor = who;
        EdgeClient.action("app-config", "get", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) {
                busy = false;
                if (EdgeClient.bool(r, "same") || !r.has("rev")) return;
                apply(r);
                prefs().edit().putString(JSON, r.toString()).apply();
                for (Runnable l : LISTENERS) l.run();
            }
            @Override public void onError(int status, @NonNull String error) { // діє збережене; спробуємо за хвилину
                busy = false;
                askedAt = now - EVERY_MS + RETRY_MS;
            }
        }, "rev", data.rev);
    }

    private static void apply(JsonObject o) {
        RemoteRules.Data d = RemoteRules.parse(o);
        data = d;
        L.setRemote(d.texts);
        OutboxQueue.undoMs = (long) d.num("undo_ms", OutboxQueue.UNDO_MS, 1000, 15_000);
    }

    // Читання

    public static boolean on(String flag) { return data.on(flag); }

    /** Функцію вимкнено — коротко пояснюємо; true — далі не йти. */
    public static boolean blocked(Context c, String flag) {
        if (on(flag)) return false;
        Toast.makeText(c, L.t("Тимчасово недоступно"), Toast.LENGTH_SHORT).show();
        return true;
    }

    /** Найбільший розмір GIF і фото «без стиснення», байти. */
    public static int rawImageLimit() { return (int) (data.num("raw_image_mb", 5, 1, 10) * 1_000_000); }

    /** Найстаріша версія, з якою ще можна працювати (0 — будь-яка). */
    public static int minVersion() { return (int) data.num("min_version", 0, 0, Integer.MAX_VALUE); }

    /** Хто робить LinkUp: імена вписує адмінка, тож нова версія застосунку для цього не потрібна. */
    public static List<String> developers() { return data.names("credits.dev"); }
    public static List<String> testers() { return data.names("credits.test"); }

    /** Оголошення, яке зараз треба показати, або null. */
    public static RemoteRules.Banner banner() {
        RemoteRules.Banner b = data.banner;
        if (b == null || !b.active(Instant.now()) || b.id.equals(prefs().getString(CLOSED, null))) return null;
        return b;
    }

    public static void closeBanner(String id) { prefs().edit().putString(CLOSED, id).apply(); }

    /** Прийшли нові налаштування (головний потік). */
    public static void listen(Runnable r) { LISTENERS.add(r); }
    public static void unlisten(Runnable r) { LISTENERS.remove(r); }

    static SharedPreferences prefs() { return app.getSharedPreferences(FILE, Context.MODE_PRIVATE); }
}
