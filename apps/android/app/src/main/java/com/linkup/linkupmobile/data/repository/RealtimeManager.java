package com.linkup.linkupmobile.data.repository;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.data.api.ContentFormat;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.model.Message;

import java.util.HashSet;
import java.util.Set;

/**
 * "Realtime" для відкритого чату.
 *
 * Після закриття прямого доступу до БД Supabase Realtime більше не віддає зміни таблиці messages
 * (RLS + revoke для anon), тож, як і десктоп, опитуємо messages/list { tail, light } кожні кілька секунд.
 * Інтерфейс класу збережено: connect / disconnect / setCallback.
 */
public class RealtimeManager {

    private static final String TAG = "RealtimeManager";
    private static final long POLL_MS = 2_000;
    /** Часте опитування після надсилання ботові чи натискання його кнопки — відповідь з'являється майже одразу. */
    private static final long FAST_MS = 300;
    /** Чат, відкритий зараз (для миттєвої перевірки, коли приходить пуш). */
    private static java.lang.ref.WeakReference<RealtimeManager> active;
    private static final long HEARTBEAT_MS = 20_000;
    /** Новий режим: зміни підказують пульс / Realtime; повний «хвіст» — раз на 30 с (реакції, правки старих). */
    private static final long SAFETY_MS = 30_000;
    private static final int TAIL = 30;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<String> seenIds = new HashSet<>();

    private RealtimeCallback callback;
    private String currentChatId;
    private String myUserId;
    private boolean running = false;
    private boolean primed = false;
    private boolean inFlight = false;
    private long lastHeartbeat = 0;
    private long boostUntil = 0;
    private int round = 0;

    /** Нові повідомлення перед показом (напр., дочекатися кнопок бота); release — показати. */
    public interface Gate { void hold(java.util.List<Message> fresh, Runnable release); }
    /** Кожне успішне коло опитування (round — номер кола). */
    public interface Tick { void onRound(int round); }
    /** Власне повідомлення повернулося із сервера (з серверним id і часом). */
    public interface OwnListener { void onOwn(Message message); }

    private Gate gate;
    private Tick tick;
    private OwnListener own;

    public void setGate(Gate g) { this.gate = g; }
    public void setTick(Tick t) { this.tick = t; }
    public void setOwnListener(OwnListener l) { this.own = l; }

    /** Кілька секунд опитувати часто (кожні ~300 мс), потім — звичайний інтервал. */
    public void boost(long ms) {
        boostUntil = Math.max(boostUntil, System.currentTimeMillis() + ms);
        if (!running) return;
        handler.removeCallbacks(pollRunnable);
        handler.postDelayed(pollRunnable, FAST_MS);
    }

    private long nextDelay() {
        if (System.currentTimeMillis() < boostUntil) return FAST_MS;
        return LiveSync.legacyMode() ? POLL_MS : SAFETY_MS;
    }

    public interface RealtimeCallback {
        void onNewMessage(Message message);
    }

    /** Зміни вже показаних повідомлень (у межах останніх TAIL): видалили чи відредагували — на будь-якому пристрої. */
    public interface ChangeListener {
        void onDeleted(String id);
        void onEdited(Message message);
    }

    private ChangeListener changes;
    /** Попереднє коло: id → «підпис» вмісту і час створення — щоб помітити правку чи зникнення. */
    private java.util.Map<String, String> tailSigs = new java.util.HashMap<>();
    private java.util.Map<String, String> tailCreated = new java.util.HashMap<>();

    public void setChangeListener(ChangeListener l) { this.changes = l; }

    /** Аргументи лишились для сумісності зі старим кодом ChatActivity — більше не використовуються. */
    public RealtimeManager(String supabaseUrl, String apiKey) { }

    public RealtimeManager() { }

    public void setCallback(RealtimeCallback callback) {
        this.callback = callback;
    }

    /** Мій ID — щоб не дублювати власні повідомлення (їх ChatActivity додає сама). */
    public void setMyUserId(String myUserId) {
        this.myUserId = myUserId;
    }

    public void connect(String chatId, String ignoredToken) {
        if (chatId == null) return;
        if (running && chatId.equals(currentChatId)) return;
        if (!chatId.equals(currentChatId)) {
            seenIds.clear();
            primed = false;
            tailSigs = new java.util.HashMap<>();
            tailCreated = new java.util.HashMap<>();
        }
        currentChatId = chatId;
        running = true;
        active = new java.lang.ref.WeakReference<>(this);
        handler.removeCallbacks(pollRunnable);
        handler.postDelayed(pollRunnable, POLL_MS); // історію щойно вантажить ChatActivity
    }

    /** Вже показані повідомлення (після завантаження історії), щоб не показати їх вдруге. */
    public void markSeen(Iterable<Message> messages) {
        if (messages == null) return;
        for (Message m : messages) {
            if (m.getId() != null) seenIds.add(m.getId());
        }
        primed = true;
    }

    private final Runnable pollRunnable = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            poll();
            long now = System.currentTimeMillis();
            if (LiveSync.legacyMode() && now - lastHeartbeat > HEARTBEAT_MS) { // у новому режимі «я тут» — у пульсі
                lastHeartbeat = now;
                EdgeClient.action(EdgeClient.FN_PRESENCE, "heartbeat", null);
            }
            handler.postDelayed(this, nextDelay());
        }
    };

    private void poll() {
        if (inFlight || currentChatId == null || !EdgeClient.hasSession()) return;
        inFlight = true;
        final String chatId = currentChatId;

        EdgeClient.action(EdgeClient.FN_MESSAGES, "list", new EdgeClient.ResultCallback() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                inFlight = false;
                if (!running || !chatId.equals(currentChatId)) return;

                boolean firstRound = !primed;
                java.util.List<Message> fresh = new java.util.ArrayList<>();
                for (JsonElement e : EdgeClient.arr(r, "messages")) {
                    if (!e.isJsonObject()) continue;
                    JsonObject m = e.getAsJsonObject();
                    String id = EdgeClient.str(m, "id");
                    if (id == null || !seenIds.add(id)) continue;
                    // Перший прохід лише запам'ятовує вже наявні повідомлення
                    if (firstRound) continue;
                    String sender = EdgeClient.str(m, "sender_id");
                    if (myUserId != null && myUserId.equals(sender)) {
                        // власне: ChatActivity вже показала його сама — лише підставляємо серверний id і час
                        if (own != null) own.onOwn(ContentFormat.toMessage(m));
                        continue;
                    }
                    fresh.add(ContentFormat.toMessage(m));
                }
                detectChanges(EdgeClient.arr(r, "messages"), firstRound);
                primed = true;
                round++;
                if (!firstRound && tick != null) tick.onRound(round);
                deliver(chatId, fresh);
            }

            @Override
            public void onError(int status, @NonNull String error) {
                inFlight = false;
                Log.w(TAG, "poll failed: " + error);
            }
        }, "chatId", chatId, "tail", TAIL, "light", true);
    }

    private void deliver(String chatId, java.util.List<Message> fresh) {
        if (fresh.isEmpty()) return;
        LiveSync.activity(); // розмова жива — пульс частіше
        Runnable go = () -> {
            if (!chatId.equals(currentChatId) || callback == null) return;
            for (Message m : fresh) callback.onNewMessage(m);
        };
        if (gate != null) gate.hold(fresh, go);
        else go.run();
    }

    /**
     * Порівнюємо «хвіст» з попереднім колом: змінився вміст — правка (або відкрилась капсула);
     * зникло повідомлення, не старіше за найстаріше в новому хвості, — його видалили
     * (а не просто витіснили новими повідомленнями).
     */
    private void detectChanges(Iterable<JsonElement> arr, boolean firstRound) {
        java.util.Map<String, String> sigs = new java.util.HashMap<>(), created = new java.util.HashMap<>();
        java.util.Map<String, JsonObject> byId = new java.util.HashMap<>();
        String oldest = null;
        for (JsonElement e : arr) {
            if (!e.isJsonObject()) continue;
            JsonObject m = e.getAsJsonObject();
            String id = EdgeClient.str(m, "id");
            if (id == null) continue;
            String c = EdgeClient.str(m, "created_at");
            sigs.put(id, String.valueOf(EdgeClient.str(m, "content")) + "|" + EdgeClient.bool(m, "is_edited"));
            if (c != null) {
                created.put(id, c);
                if (oldest == null || c.compareTo(oldest) < 0) oldest = c;
            }
            byId.put(id, m);
        }
        if (!firstRound && changes != null) {
            for (java.util.Map.Entry<String, String> en : tailSigs.entrySet()) {
                String id = en.getKey(), now = sigs.get(id);
                if (now == null) {
                    String c = tailCreated.get(id);
                    if (c != null && (oldest == null || c.compareTo(oldest) >= 0)) changes.onDeleted(id);
                } else if (!now.equals(en.getValue())) {
                    changes.onEdited(ContentFormat.toMessage(byId.get(id)));
                }
            }
        }
        tailSigs = sigs;
        tailCreated = created;
    }

    /** Прийшов пуш про цей чат — перевіряємо одразу, не чекаючи наступного кола. Будь-який потік. */
    public static void kick(String chatId) {
        RealtimeManager m = active != null ? active.get() : null;
        if (m == null) return;
        m.handler.post(() -> {
            if (!m.running || (chatId != null && !chatId.equals(m.currentChatId))) return;
            m.handler.removeCallbacks(m.pollRunnable);
            m.pollRunnable.run();
        });
    }

    public void disconnect() {
        running = false;
        handler.removeCallbacks(pollRunnable);
    }
}
