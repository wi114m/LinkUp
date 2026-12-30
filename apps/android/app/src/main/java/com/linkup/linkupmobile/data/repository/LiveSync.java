package com.linkup.linkupmobile.data.repository;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonObject;
import com.linkup.linkupmobile.call.CallManager;
import com.linkup.linkupmobile.data.api.EdgeClient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Одне "живе" оновлення на весь застосунок, поки він на екрані.
 *
 * Новий режим (messages/pulse): один легкий запит приносить усе — зліпок списку чатів, хто онлайн,
 * вхідний дзвінок, «зліпок» відкритого чату і «друкує»; заодно це «я тут» (beat). Як часто:
 *  • є Realtime-з'єднання (LiveSocket) — раз на 35 с: зміни й так приходять підказками миттєво;
 *  • без нього — у чаті 2,5 с, на головному 4 с; коли довго нічого не відбувається, рідшає до 10–15 с,
 *    а будь-яка дія (набір тексту, нове повідомлення, пуш, повернення на екран) знову пришвидшує.
 * Застосунок у фоні — нічого не опитуємо (нове приносить пуш).
 *
 * Якщо сервер ще без pulse — працюємо по-старому (messages/sync + heartbeat кожні 3 с).
 */
public final class LiveSync {

    public interface Listener {
        void onSync(String sig, Map<String, Boolean> presence);
    }

    /** Відкритий чат: його «зліпок» і «друкує» співрозмовника. */
    public interface ChatWatcher {
        @Nullable String chatId();
        /** Співрозмовник для «друкує» (null — не питати: група, бот, канал). */
        @Nullable String partnerId();
        void onStamp(@Nullable String stamp);
        void onTyping(boolean typing, boolean live);
    }

    private static final long LEGACY_MS = 3_000;
    /** З Realtime: зміни приходять підказками, тож опитування — лише «я тут» (сервер вважає онлайн 45 с). */
    private static final long RT_MS = 35_000;
    private static final long BEAT_MS = 30_000;

    private static final Handler H = new Handler(Looper.getMainLooper());
    private static final List<Listener> listeners = new ArrayList<>();
    private static final ChatRepository repo = new ChatRepository();
    private static ChatWatcher watcher;
    private static int started;
    private static boolean inFlight, again;
    private static long lastBeat, lastActivity = SystemClock.elapsedRealtime();
    /** null — ще не знаємо, true — сервер має pulse, false — старий сервер. */
    private static Boolean pulseOk;
    private static String inbox;
    private static String lastSig;
    private static long dueAt;

    private LiveSync() { }

    public static void install(Application app) {
        LiveSocket.setListener(new LiveSocket.Listener() {
            @Override public void onEvent(@NonNull String event, @NonNull JsonObject p) { onLive(event, p); }
            @Override public void onState(boolean ready) {
                // з'єднання зникло — одразу повертаємось до частішого опитування
                if (!ready) activity();
            }
        });
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityStarted(@NonNull Activity a) {
                if (started++ == 0) {
                    lastActivity = SystemClock.elapsedRealtime();
                    H.removeCallbacks(loop);
                    H.post(loop);
                    if (inbox != null) LiveSocket.start(inbox);
                }
            }
            @Override public void onActivityStopped(@NonNull Activity a) {
                if (--started <= 0) {
                    started = 0;
                    H.removeCallbacks(loop);
                    LiveSocket.stop();
                    EdgeClient.closeIdle();
                }
            }
            @Override public void onActivityCreated(@NonNull Activity a, @Nullable Bundle b) { }
            @Override public void onActivityResumed(@NonNull Activity a) { }
            @Override public void onActivityPaused(@NonNull Activity a) { }
            @Override public void onActivitySaveInstanceState(@NonNull Activity a, @NonNull Bundle b) { }
            @Override public void onActivityDestroyed(@NonNull Activity a) { }
        });
    }

    public static void addListener(Listener l) {
        if (l != null && !listeners.contains(l)) listeners.add(l);
    }

    public static void removeListener(Listener l) { listeners.remove(l); }

    /** Відкритий чат реєструє себе (null — чат закрили). */
    public static void setWatcher(@Nullable ChatWatcher w) {
        watcher = w;
        if (w != null) activity();
    }

    /** Чи працює новий режим (pulse): тоді чат не мусить сам часто питати сервер. */
    public static boolean pulseMode() { return Boolean.TRUE.equals(pulseOk); }

    /** Сервер ще без pulse — екрани опитують по-старому самі. */
    public static boolean legacyMode() { return Boolean.FALSE.equals(pulseOk); }

    /** Чи живе Realtime-з'єднання. */
    public static boolean live() { return LiveSocket.ready(); }

    /**
     * Користувач щось робить або щось змінилось — найближча перевірка за базовим (коротким) інтервалом.
     * Можна кликати з будь-якого потоку й часто: запит не дублюється.
     */
    public static void activity() {
        H.post(() -> {
            lastActivity = SystemClock.elapsedRealtime();
            if (started <= 0) return;
            long want = SystemClock.elapsedRealtime() + interval();
            if (dueAt > want) schedule(interval());
        });
    }

    /** Перевірити зараз (прийшов пуш, повернулись на екран). Можна кликати з будь-якого потоку. */
    public static void kick() {
        H.post(() -> {
            lastActivity = SystemClock.elapsedRealtime();
            if (started <= 0) return;
            H.removeCallbacks(loop);
            loop.run();
        });
    }

    private static long interval() {
        if (Boolean.FALSE.equals(pulseOk)) return LEGACY_MS;
        if (LiveSocket.ready()) return RT_MS;
        boolean chat = watcher != null;
        long idle = SystemClock.elapsedRealtime() - lastActivity;
        if (idle > 120_000) return chat ? 10_000 : 15_000;
        if (idle > 30_000) return chat ? 5_000 : 8_000;
        return chat ? 2_500 : 4_000;
    }

    private static void schedule(long delay) {
        H.removeCallbacks(loop);
        dueAt = SystemClock.elapsedRealtime() + delay;
        if (started > 0) H.postDelayed(loop, delay);
    }

    private static final Runnable loop = new Runnable() {
        @Override
        public void run() {
            schedule(interval());
            syncOnce();
        }
    };

    private static void syncOnce() {
        if (!EdgeClient.hasSession()) return;
        if (inFlight) { again = true; return; } // відповідь ще в дорозі — перевіримо одразу після неї
        inFlight = true;
        if (Boolean.FALSE.equals(pulseOk)) { legacy(); return; }
        long now = SystemClock.elapsedRealtime();
        boolean beat = now - lastBeat >= BEAT_MS - 1_000;
        ChatWatcher w = watcher;
        String chatId = w != null ? w.chatId() : null;
        // «друкує» питаємо лише без Realtime (з ним підказка приходить сама)
        String partnerId = w != null && !LiveSocket.ready() ? w.partnerId() : null;
        repo.pulse(chatId, partnerId, beat, new ChatRepository.PulseCallback() {
            @Override public void onPulse(@NonNull JsonObject r) {
                pulseOk = true;
                if (beat) lastBeat = SystemClock.elapsedRealtime();
                done();
                CallManager.handleSync(r); // вхідний дзвінок
                String box = EdgeClient.str(r, "inbox");
                if (box != null && !box.equals(inbox)) inbox = box;
                if (inbox != null && started > 0) LiveSocket.start(inbox);
                String sig = EdgeClient.str(r, "sig");
                if (sig != null && !sig.equals(lastSig)) {
                    if (lastSig != null) lastActivity = SystemClock.elapsedRealtime();
                    lastSig = sig;
                }
                Map<String, Boolean> presence = new HashMap<>();
                JsonObject p = EdgeClient.obj(r, "presence");
                if (p != null) for (String k : p.keySet()) presence.put(k, EdgeClient.bool(p, k));
                for (Listener l : new ArrayList<>(listeners)) l.onSync(sig, presence);
                ChatWatcher cw = watcher;
                if (cw != null && chatId != null && chatId.equals(cw.chatId())) {
                    JsonObject c = EdgeClient.obj(r, "chat");
                    if (c != null) cw.onStamp(EdgeClient.str(c, "stamp"));
                    if (partnerId != null && r.has("typing")) {
                        boolean t = EdgeClient.bool(r, "typing");
                        if (t) lastActivity = SystemClock.elapsedRealtime();
                        cw.onTyping(t, false);
                    }
                }
            }

            @Override public void onError(int status, @NonNull String message) {
                done();
                String m = message.toLowerCase(Locale.ROOT);
                if (pulseOk == null && (status == 400 || status == 404) && (m.contains("action") || m.contains("pulse"))) {
                    pulseOk = false; // старий сервер — далі по-старому
                    schedule(0);
                    RealtimeManager.kick(null); // відкритий чат — знову на частому опитуванні
                }
            }
        });
    }

    /** Старий сервер: messages/sync + окремий heartbeat. */
    private static void legacy() {
        long now = SystemClock.elapsedRealtime();
        if (now - lastBeat > BEAT_MS) {
            lastBeat = now;
            repo.heartbeat();
        }
        repo.sync(new ChatRepository.SyncCallback() {
            @Override public void onSync(String sig, Map<String, Boolean> presence) {
                done();
                for (Listener l : new ArrayList<>(listeners)) l.onSync(sig, presence);
            }
            @Override public void onError(String message) { done(); }
        });
    }

    private static void done() {
        inFlight = false;
        if (again) { again = false; H.post(LiveSync::syncOnce); }
    }

    // Підказки з Realtime

    private static long kickAt;

    private static void onLive(String event, JsonObject p) {
        switch (event) {
            case "chat": {
                String chatId = EdgeClient.str(p, "chatId");
                RealtimeManager.kick(chatId); // відкритий чат дотягне зміни
                ChatWatcher w = watcher;
                boolean inThisChat = w != null && chatId != null && chatId.equals(w.chatId());
                // список чатів (зліпок) — оновити, якщо його видно; кілька підказок поспіль — один запит
                if (!inThisChat || !listeners.isEmpty()) kickSoon();
                else activity();
                break;
            }
            case "typing": {
                ChatWatcher w = watcher;
                String from = EdgeClient.str(p, "from");
                if (w != null && from != null && from.equals(w.partnerId())) w.onTyping(true, true);
                break;
            }
            case "call":
                kick();
                break;
            default:
                break;
        }
    }

    private static void kickSoon() {
        long now = SystemClock.elapsedRealtime();
        if (now - kickAt < 400) return;
        kickAt = now;
        H.postDelayed(LiveSync::kick, 350);
    }
}
