package com.linkup.linkupmobile.data.repository;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import androidx.annotation.NonNull;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.model.Poll;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Голоси опитувань (функція "polls"). Усе — на головному потоці. Запити результатів збираються в один.
 * Поки функції на сервері немає, опитування показуються без результатів, а нові не створюються.
 */
public final class Polls {

    public interface Listener { void onPoll(String messageId); }
    /** null — вдалося, інакше — код із ERR_*. */
    public interface Done { void done(String error); }

    public static final String ERR_OFF = "off", ERR_NET = "net", ERR_CLOSED = "closed", ERR = "error";

    private static final String FN = "polls";
    private static final long FRESH_MS = 4_000, RETRY_OFF_MS = 5 * 60_000;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private static final Map<String, Poll.Result> results = new HashMap<>();
    private static final Map<String, Long> asked = new HashMap<>();
    private static final Map<String, Integer> queue = new LinkedHashMap<>();
    /** Мій голос ще летить: відповідь опитування результатів його не затирає. */
    private static final Map<String, Integer> voting = new HashMap<>();
    private static String owner;
    private static long offAt;
    private static boolean ready;

    private Polls() { }

    public static void addListener(Listener l) { listeners.addIfAbsent(l); }
    public static void removeListener(Listener l) { listeners.remove(l); }

    /** Інший акаунт — інші «мої» голоси. */
    private static void checkOwner() {
        String me = EdgeClient.getMyUserId();
        if (Objects.equals(me, owner)) return;
        owner = me;
        results.clear();
        asked.clear();
        voting.clear();
        queue.clear();
    }

    /** Відомі результати або null (ще не прийшли). */
    public static Poll.Result get(String id) {
        checkOwner();
        return results.get(id);
    }

    private static boolean off() { return offAt > 0 && SystemClock.elapsedRealtime() - offAt < RETRY_OFF_MS; }

    /** Попросити свіжі результати (не частіше, ніж раз на кілька секунд для одного опитування). */
    public static void request(String id, int options) {
        checkOwner();
        if (id == null || id.startsWith("temp_") || off() || !EdgeClient.hasSession()) return;
        long now = SystemClock.elapsedRealtime();
        Long at = asked.get(id);
        if (at != null && now - at < FRESH_MS) return;
        asked.put(id, now);
        queue.put(id, options);
        MAIN.removeCallbacks(flush);
        MAIN.postDelayed(flush, 60);
    }

    private static final Runnable flush = Polls::flush;

    private static void flush() {
        if (queue.isEmpty()) return;
        Map<String, Integer> batch = new HashMap<>();
        for (Map.Entry<String, Integer> e : queue.entrySet()) if (batch.size() < 50) batch.put(e.getKey(), e.getValue());
        queue.keySet().removeAll(batch.keySet());
        if (!queue.isEmpty()) MAIN.postDelayed(flush, 60);
        final String me = owner;
        EdgeClient.action(FN, "results", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) {
                if (!Objects.equals(me, owner)) return;
                online();
                JsonElement all = r.get("results");
                if (all == null || !all.isJsonObject()) return;
                for (Map.Entry<String, Integer> e : batch.entrySet()) {
                    JsonElement x = all.getAsJsonObject().get(e.getKey());
                    if (x != null && x.isJsonObject() && !voting.containsKey(e.getKey()))
                        put(e.getKey(), Poll.Result.parse(x.getAsJsonObject(), e.getValue()));
                }
            }
            @Override public void onError(int status, @NonNull String error) {
                if (status == 404) offAt = SystemClock.elapsedRealtime();
            }
        }, "messageIds", new ArrayList<>(batch.keySet()));
    }

    private static void online() { ready = true; offAt = 0; }

    private static void put(String id, Poll.Result r) {
        Poll.Result was = results.put(id, r);
        if (was != null && was.signature().equals(r.signature())) return;
        for (Listener l : listeners) l.onPoll(id);
    }

    /** Чи вміє сервер опитування — перед створенням, щоб не розіслати таке, за яке ніхто не проголосує. */
    public static void check(Done cb) {
        if (ready) { cb.done(null); return; }
        List<String> none = new ArrayList<>();
        EdgeClient.action(FN, "results", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) { online(); cb.done(null); }
            @Override public void onError(int status, @NonNull String error) { cb.done(code(status, error)); }
        }, "messageIds", none);
    }

    /** Проголосувати (порожній вибір — зняти голос): одразу на екрані, при помилці — назад. */
    public static void vote(String id, int options, Set<Integer> pick, Done cb) {
        checkOwner();
        Poll.Result was = results.get(id), base = was != null ? was : Poll.Result.empty(options);
        begin(id);
        put(id, base.withMine(pick));
        EdgeClient.action(FN, "vote", answer(id, options, was, cb), "messageId", id, "options", new ArrayList<>(pick));
    }

    /** Завершити опитування (лише автор). */
    public static void close(String id, int options, Done cb) {
        checkOwner();
        Poll.Result was = results.get(id);
        begin(id);
        put(id, (was != null ? was : Poll.Result.empty(options)).asClosed());
        EdgeClient.action(FN, "close", answer(id, options, was, cb), "messageId", id);
    }

    private static void begin(String id) { voting.merge(id, 1, Integer::sum); }

    /** Відповіді на кілька швидких голосів: на екран іде лише остання. */
    private static boolean end(String id) {
        Integer n = voting.get(id);
        if (n == null || n <= 1) { voting.remove(id); return true; }
        voting.put(id, n - 1);
        return false;
    }

    private static EdgeClient.ResultCallback answer(String id, int options, Poll.Result was, Done cb) {
        final String me = owner;
        return new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) {
                if (!Objects.equals(me, owner)) return;
                online();
                boolean last = end(id);
                JsonElement x = r.get("result");
                if (last && x != null && x.isJsonObject()) put(id, Poll.Result.parse(x.getAsJsonObject(), options));
                cb.done(null);
            }
            @Override public void onError(int status, @NonNull String error) {
                if (!Objects.equals(me, owner)) return;
                if (end(id)) {
                    if (was != null) put(id, was);
                    else { // результатів і не знали — не вигадуємо «голосів ще немає»
                        results.remove(id);
                        for (Listener l : listeners) l.onPoll(id);
                    }
                    asked.remove(id);
                    request(id, options); // як є насправді
                }
                cb.done(code(status, error));
            }
        };
    }

    private static String code(int status, String error) {
        if (error.contains("POLL_CLOSED")) return ERR_CLOSED;
        if (status == EdgeClient.STATUS_NETWORK) return ERR_NET;
        // «немає такої функції» і «таблиць ще немає» (функцію залили раніше за міграцію)
        return (status == 404 && !error.contains("Message")) || error.contains("POLLS_NOT_READY") ? ERR_OFF : ERR;
    }
}
