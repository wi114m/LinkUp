package com.linkup.linkupmobile.data.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import android.util.Log;
import androidx.annotation.NonNull;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.utils.NetState;
import com.linkup.linkupmobile.utils.OutboxQueue;
import com.linkup.linkupmobile.utils.OutboxQueue.Item;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * «Черга без інтернету»: кожне текстове повідомлення спершу лягає сюди (файл outbox.json — переживає
 * закриття застосунку й перезапуск телефона), а потім надсилається, щойно є мережа: у кожному чаті
 * в порядку написання. clientId у запиті не дає серверу створити дубль при повторі.
 *
 * <p>Усе — на головному потоці (відповіді EdgeClient теж приходять туди). Правила — в OutboxQueue.
 */
public final class Outbox {

    private Outbox() { }

    /** Зміни для екрана чату. */
    public interface Listener {
        /** Стан змінився (у черзі / летить / не надіслано). */
        void onState(Item item);
        /** Сервер прийняв: serverId — id повідомлення на сервері (може бути null на старому сервері). */
        void onSent(Item item, String serverId);
        /** Скасоване сервер уже прийняв — видаляємо його й там (у чаті більше не показувати). */
        void onWithdrawing(String clientId, String serverId);
        /** Видалення скінчилось: error — null, якщо вдалося. */
        void onWithdrawn(String clientId, String serverId, String error);
    }

    private static final String TAG = "Outbox";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Gson GSON = new Gson();
    private static final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private static final List<Item> items = new ArrayList<>();
    private static AtomicFile file;
    private static long seq;
    private static boolean pumping;
    private static final int WITHDRAW_ATTEMPTS = 4;
    /** Прибрані з черги, поки летіли: щойно сервер відповість id — видаляємо їх там. */
    private static final Set<String> withdrawn = new HashSet<>();
    /** Щойно надіслані: clientId → id на сервері (для «Скасувати»); тримаємо лише останні. */
    private static final Map<String, String> sentIds = new LinkedHashMap<String, String>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, String> e) { return size() > 100; }
    };
    private static final Runnable pumpTask = Outbox::pump;

    /** З Application.onCreate: підняти чергу з диска й почати надсилати, щойно буде мережа. */
    public static void init(Context ctx) {
        if (file != null) return;
        app = ctx.getApplicationContext();
        file = new AtomicFile(new File(app.getFilesDir(), "outbox.json"));
        try {
            byte[] raw = file.readFully();
            List<Item> saved = GSON.fromJson(new String(raw, StandardCharsets.UTF_8), new TypeToken<List<Item>>() { }.getType());
            if (saved != null) for (Item i : saved) if (i != null && i.clientId != null && i.text != null) items.add(i);
        } catch (FileNotFoundException ignored) {
        } catch (Exception e) {
            Log.w(TAG, "load: " + e.getMessage());
        }
        OutboxQueue.recoverAfterRestart(items);
        for (Item i : items) seq = Math.max(seq, i.seq);
        NetState.add(online -> { if (online) kick(); });
        kick();
        if (hasPending()) scheduleBackground();
    }

    public static void addListener(Listener l) { listeners.addIfAbsent(l); }

    public static void removeListener(Listener l) { listeners.remove(l); }

    /** Поставити повідомлення в чергу (і одразу спробувати, якщо мережа є). */
    public static Item enqueue(String chatId, String otherUserId, String text, String replyToId) {
        return enqueue(chatId, otherUserId, text, replyToId, null);
    }

    /** replyToIds — відповідь на кілька повідомлень (2–5), перша має збігатися з replyToId. */
    public static Item enqueue(String chatId, String otherUserId, String text, String replyToId,
                               List<String> replyToIds) {
        long now = System.currentTimeMillis();
        Item i = new Item(EdgeClient.getMyUserId(), chatId, otherUserId, text, replyToId, ++seq, now);
        if (replyToIds != null && replyToIds.size() >= 2) i.replyToIds = new ArrayList<>(replyToIds);
        items.add(i);
        save();
        kick();
        scheduleBackground();
        return i;
    }

    private static Context app;

    /** Фонове надсилання (WorkManager): спрацює, щойно є мережа, навіть якщо застосунок закрито чи телефон перезапущено. */
    private static void scheduleBackground() {
        if (app != null) OutboxWorker.schedule(app);
    }

    /** Чи лишилось щось, що ще треба надіслати (не «не надіслане» — те чекає «Повторити»). Лише з головного потоку. */
    static boolean hasPending() {
        String me = EdgeClient.getMyUserId();
        for (Item i : items) if (me != null && me.equals(i.userId) && i.state != OutboxQueue.State.FAILED) return true;
        return false;
    }

    /** Ненадіслані цього чату — щоб показати їх у чаті (і після перезапуску). Копії не потрібні: лише читати. */
    public static List<Item> forChat(String chatId, String otherUserId) {
        return OutboxQueue.forChat(items, EdgeClient.getMyUserId(), chatId, otherUserId);
    }

    public static Item find(String clientId) {
        if (clientId == null) return null;
        for (Item i : items) if (clientId.equals(i.clientId)) return i;
        return null;
    }

    /** «Повторити» для не надісланого. */
    public static void retry(String clientId) {
        Item i = find(clientId);
        if (i == null) return;
        OutboxQueue.retry(i);
        save();
        notifyState(i);
        kick();
    }

    /**
     * «Скасувати надсилання»: у черзі — просто прибираємо; летить — видалимо, щойно сервер відповість;
     * вже надіслане — видаляємо на сервері (у співрозмовника воно теж зникає).
     */
    public static void undo(String clientId) {
        String serverId = sentIds.remove(clientId);
        if (serverId != null) withdraw(clientId, serverId, 1);
        else remove(clientId);
    }

    /** «Видалити» ще не надіслане. Якщо воно саме летить і сервер його прийме — видалимо і там. */
    public static void remove(String clientId) {
        Item i = find(clientId);
        if (i == null) return;
        if (OutboxQueue.inFlight(i)) withdrawn.add(clientId);
        items.remove(i);
        save();
    }

    private static void withdraw(String clientId, String serverId, int attempt) {
        if (attempt == 1) for (Listener l : listeners) l.onWithdrawing(clientId, serverId);
        EdgeClient.action(EdgeClient.FN_MESSAGES, "delete", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) { done(null); }
            @Override public void onError(int status, @NonNull String error) {
                if (OutboxQueue.alreadyGone(status, attempt)) { done(null); return; }
                if (OutboxQueue.retryable(status) && attempt < WITHDRAW_ATTEMPTS) {
                    MAIN.postDelayed(() -> withdraw(clientId, serverId, attempt + 1), OutboxQueue.backoffMs(attempt));
                    return;
                }
                Log.w(TAG, "withdraw failed " + status + " " + error);
                done(error);
            }
            private void done(String error) {
                for (Listener l : listeners) l.onWithdrawn(clientId, serverId, error);
            }
        }, "messageId", serverId);
    }

    /** Спробувати надіслати те, що готове (мережа з'явилась, нове повідомлення, пауза минула). */
    public static void kick() {
        MAIN.removeCallbacks(pumpTask);
        MAIN.post(pumpTask);
    }

    private static void pump() {
        if (pumping || file == null) return;
        String me = EdgeClient.getMyUserId();
        if (me == null) return;
        if (!NetState.online()) return; // повернемось, коли NetState скаже «є мережа»
        List<Item> ready = OutboxQueue.ready(items, me, System.currentTimeMillis());
        if (ready.isEmpty()) {
            long wake = OutboxQueue.nextWakeAt(items, me);
            if (wake > 0) MAIN.postDelayed(pumpTask, Math.max(200, wake - System.currentTimeMillis()));
            return;
        }
        // по одному за раз: простіше гарантувати порядок і не засипати сервер після довгого офлайну
        Item i = ready.get(0);
        pumping = true;
        OutboxQueue.markSending(i);
        notifyState(i);
        if (i.chatId == null) openChatThenSend(i);
        else send(i);
    }

    /** Особистий чат ще не існує — спершу відкрити його (той самий виклик, що й звичайне відкриття). */
    private static void openChatThenSend(Item i) {
        EdgeClient.action(EdgeClient.FN_CHAT, "open-private", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) {
                String id = EdgeClient.str(r, "chatId");
                if (id == null) { failed(i, 500, "open-private: no chatId"); return; }
                if (!items.contains(i)) { // скасували, поки відкривався чат — повідомлення ще нікуди не пішло
                    withdrawn.remove(i.clientId);
                    pumping = false;
                    OutboxQueue.assignChat(items, i.otherUserId, id);
                    save();
                    kick();
                    return;
                }
                OutboxQueue.assignChat(items, i.otherUserId, id);
                save();
                send(i);
            }
            @Override public void onError(int status, @NonNull String error) { failed(i, status, error); }
        }, "partnerId", i.otherUserId);
    }

    private static void send(Item i) {
        EdgeClient.actionTwice(EdgeClient.FN_MESSAGES, "send", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) {
                pumping = false;
                boolean known = items.remove(i);
                save();
                String serverId = EdgeClient.str(r, "id");
                if (known) {
                    if (serverId != null) sentIds.put(i.clientId, serverId);
                    for (Listener l : listeners) l.onSent(i, serverId);
                } else if (withdrawn.remove(i.clientId) && serverId != null) {
                    withdraw(i.clientId, serverId, 1);
                }
                kick();
            }
            @Override public void onError(int status, @NonNull String error) { failed(i, status, error); }
        }, sendArgs(i));
    }

    private static Object[] sendArgs(Item i) { return OutboxQueue.sendParams(i); }

    private static void failed(Item i, int status, String error) {
        pumping = false;
        if (!items.contains(i)) { withdrawn.remove(i.clientId); kick(); return; } // поки летіло — видалили
        OutboxQueue.onFailure(i, status, error, !NetState.online(), System.currentTimeMillis());
        Log.w(TAG, "send failed " + status + " " + error + " → " + i.state + " (" + i.attempts + ")");
        save();
        notifyState(i);
        kick();
    }

    private static void notifyState(Item i) {
        for (Listener l : listeners) l.onState(i);
    }

    private static void save() {
        if (file == null) return;
        FileOutputStream out = null;
        try {
            out = file.startWrite();
            out.write(GSON.toJson(items).getBytes(StandardCharsets.UTF_8));
            file.finishWrite(out);
        } catch (Exception e) {
            if (out != null) file.failWrite(out);
            Log.w(TAG, "save: " + e.getMessage());
        }
    }
}
