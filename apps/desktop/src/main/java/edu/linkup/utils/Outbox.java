package edu.linkup.utils;

import edu.linkup.model.Message;
import edu.linkup.model.OutboxItem;
import edu.linkup.model.OutboxItem.State;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

/**
 * Черга надсилання: повідомлення показуємо одразу, а надсилаємо, коли є мережа.
 * Черга лежить у LocalCache (AES, ключ від сесії), тож переживає перезапуск і зникає після виходу з акаунта.
 * Слухачі викликаються у фонових потоках.
 */
public final class Outbox {

    public interface Listener {
        void onState(OutboxItem item);
        void onSent(OutboxItem item, String serverId);
        /** Відкликане повідомлення прибрано на сервері; error != null — не вдалося. */
        void onWithdrawn(OutboxItem item, String error);
    }

    interface Transport {
        String send(OutboxItem item) throws Exception;
        void delete(String serverId) throws Exception;
        /** Знайти на сервері повідомлення, відповідь на яке загубилась; null — його там немає. */
        String findDelivered(OutboxItem item, List<String> knownIds) throws Exception;
    }

    interface Store {
        List<OutboxItem> load();
        void save(ArrayList<OutboxItem> items);
    }

    private static final Outbox INSTANCE = new Outbox(new ServerTransport(), new CacheStore());

    public static Outbox get() { return INSTANCE; }

    private final Transport transport;
    private final Store store;
    private final List<OutboxItem> items = new ArrayList<>();
    /** Щойно надіслані — щоб «Скасувати» знало id на сервері. */
    private final Map<String, OutboxItem> sent = new LinkedHashMap<>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, OutboxItem> e) { return size() > 100; }
    };
    private final Map<String, CompletableFuture<String>> waiters = new HashMap<>();
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private final ExecutorService workers = Executors.newCachedThreadPool(daemon("outbox-send"));
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(daemon("outbox-timer"));
    private ScheduledFuture<?> wake;
    private String userId;
    private long seq;

    Outbox(Transport transport, Store store) {
        this.transport = transport;
        this.store = store;
    }

    private static ThreadFactory daemon(String name) {
        return r -> {
            Thread t = new Thread(r, name);
            t.setDaemon(true);
            return t;
        };
    }

    public void addListener(Listener l) { listeners.add(l); }

    public void removeListener(Listener l) { listeners.remove(l); }

    /** Увійшли в акаунт: підняти збережену чергу. null — вихід. */
    public synchronized void bindUser(String id) {
        if (id != null && id.equals(userId)) { pump(); return; }
        userId = id;
        items.clear();
        sent.clear();
        for (CompletableFuture<String> w : waiters.values()) w.cancel(false);
        waiters.clear();
        if (id == null) return;
        List<OutboxItem> saved = store.load();
        if (saved != null) {
            for (OutboxItem i : saved) {
                if (i == null || i.clientId == null || i.chatId == null || i.wire == null || !id.equals(i.userId)) continue;
                items.add(i);
                seq = Math.max(seq, i.seq);
            }
        }
        OutboxQueue.recoverAfterRestart(items);
        pump();
    }

    /** Поставити в чергу й одразу спробувати надіслати. Виняток — секретний чат без ключа. */
    public OutboxItem submit(String chatId, String content, String replyToId) throws Exception {
        OutboxItem i = new OutboxItem();
        i.clientId = UUID.randomUUID().toString();
        i.chatId = chatId;
        i.plain = content;
        i.wire = SecretVault.isSecret(chatId) ? SecretVault.encrypt(chatId, content) : content;
        i.replyToId = replyToId;
        i.createdAt = System.currentTimeMillis();
        synchronized (this) {
            if (userId == null) throw new IllegalStateException("No session");
            i.userId = userId;
            i.seq = ++seq;
            items.add(i);
            save();
            pump();
        }
        return i;
    }

    /** id на сервері, щойно повідомлення надішлеться. Помилка — «не надіслано» або скасовано. */
    public synchronized CompletableFuture<String> whenSent(String clientId) {
        OutboxItem done = sent.get(clientId);
        if (done != null) return CompletableFuture.completedFuture(done.serverId);
        OutboxItem i = find(clientId);
        if (i == null) return CompletableFuture.failedFuture(new IllegalStateException("Not queued"));
        if (i.state == State.FAILED) return CompletableFuture.failedFuture(new IllegalStateException(i.error));
        return waiters.computeIfAbsent(clientId, k -> new CompletableFuture<>());
    }

    public synchronized List<OutboxItem> forChat(String chatId) { return OutboxQueue.forChat(items, chatId); }

    /** Текст для показу (у секретному чаті — розшифрований). */
    public static String display(OutboxItem i) {
        if (i.plain == null) i.plain = SecretVault.decrypt(i.chatId, i.wire);
        return i.plain != null ? i.plain : SecretVault.LOCKED;
    }

    private OutboxItem find(String clientId) {
        for (OutboxItem i : items) if (i.clientId.equals(clientId)) return i;
        return null;
    }

    public synchronized void retry(String clientId) {
        OutboxItem i = find(clientId);
        if (i == null || i.state != State.FAILED) return;
        OutboxQueue.retry(i);
        save();
        notifyState(i);
        pump();
    }

    /** «Скасувати»: ще в черзі — прибрати; летить, могло дійти або вже надіслане — видалити на сервері. */
    public synchronized void undo(String clientId) {
        OutboxItem i = find(clientId);
        if (i == null) {
            i = sent.remove(clientId);
            if (i == null) return;
            items.add(i);
            startWithdraw(i);
        } else if (i.state == State.WITHDRAWING || i.withdraw) {
            return;
        } else if (i.state == State.SENDING) {
            i.withdraw = true;
        } else if (i.maybeDelivered) {
            startWithdraw(i);
        } else {
            items.remove(i);
            finishWithdraw(i, null);
        }
        CompletableFuture<String> w = waiters.remove(clientId);
        if (w != null) w.cancel(false);
        save();
        pump();
    }

    private static void startWithdraw(OutboxItem i) {
        i.state = State.WITHDRAWING;
        i.withdraw = false;
        i.attempts = 0;
        i.nextAttemptAt = 0;
    }

    /** Зв'язок відновився: паузи, викликані мережею, більше не потрібні. */
    public synchronized void networkBack() {
        for (OutboxItem i : items) if (i.waitingNetwork) i.nextAttemptAt = 0;
        pump();
    }

    private synchronized void pump() {
        if (userId == null) return;
        for (OutboxItem i : OutboxQueue.ready(items, System.currentTimeMillis())) {
            i.busy = true;
            if (i.state == State.WITHDRAWING) {
                workers.execute(() -> withdraw(i));
            } else {
                i.state = State.SENDING;
                workers.execute(() -> send(i));
            }
        }
        if (wake != null) wake.cancel(false);
        wake = null;
        long at = OutboxQueue.nextWakeAt(items);
        if (at > 0) wake = timer.schedule(this::pump, Math.max(100, at - System.currentTimeMillis()), TimeUnit.MILLISECONDS);
    }

    private void send(OutboxItem i) {
        String id = null;
        Exception failure = null;
        try {
            id = transport.send(i);
            if (id == null) failure = new EdgeFunctionClient.EdgeFunctionException(500, "No message id");
        } catch (Exception e) {
            failure = e;
        }
        synchronized (this) {
            i.busy = false;
            if (!items.contains(i)) return;   // вийшли з акаунта
            if (failure == null) {
                i.serverId = id;
                if (i.withdraw) {
                    startWithdraw(i);
                } else {
                    items.remove(i);
                    sent.put(i.clientId, i);
                    for (Listener l : listeners) l.onSent(i, id);
                    CompletableFuture<String> w = waiters.remove(i.clientId);
                    if (w != null) w.completeAsync(() -> i.serverId, workers);
                }
            } else {
                System.err.println("[outbox] " + failure);
                OutboxQueue.onFailure(i, failure, System.currentTimeMillis());
                if (i.withdraw) {
                    if (i.maybeDelivered) startWithdraw(i);
                    else { items.remove(i); finishWithdraw(i, null); }
                } else {
                    notifyState(i);
                    if (i.state == State.FAILED) {
                        CompletableFuture<String> w = waiters.remove(i.clientId);
                        String reason = i.error;
                        if (w != null) workers.execute(() -> w.completeExceptionally(new IllegalStateException(reason)));
                    }
                }
            }
            save();
            pump();
        }
    }

    private void withdraw(OutboxItem i) {
        Exception failure = null;
        boolean gone = false;
        try {
            if (i.serverId == null) {
                List<String> known = new ArrayList<>();
                synchronized (this) { for (OutboxItem s : sent.values()) known.add(s.serverId); }
                i.serverId = transport.findDelivered(i, known);
            }
            if (i.serverId == null) gone = true;
            else transport.delete(i.serverId);
        } catch (Exception e) {
            failure = e;
        }
        synchronized (this) {
            i.busy = false;
            if (!items.contains(i)) return;
            int status = failure == null ? 200 : OutboxQueue.statusOf(failure);
            // 403 на повторі: попередня спроба вже видалила, загубилась лише відповідь
            boolean done = failure == null || gone || (status == 403 && i.attempts > 0);
            if (done || !OutboxQueue.retryable(status)) {
                items.remove(i);
                finishWithdraw(i, done ? null : String.valueOf(failure.getMessage()));
            } else {
                OutboxQueue.onFailure(i, failure, System.currentTimeMillis());
            }
            save();
            pump();
        }
    }

    private void finishWithdraw(OutboxItem i, String error) {
        for (Listener l : listeners) l.onWithdrawn(i, error);
    }

    private void notifyState(OutboxItem i) {
        for (Listener l : listeners) l.onState(i);
    }

    private void save() { store.save(new ArrayList<>(items)); }

    // ───────────── сервер і диск ─────────────

    private static final class ServerTransport implements Transport {
        private final SupabaseService api = new SupabaseService();

        @Override public String send(OutboxItem i) throws Exception {
            Object id = EdgeFunctionClient.actionHedged("messages", "send",
                    "chatId", i.chatId, "content", i.wire, "replyToMessageId", i.replyToId, "clientId", i.clientId).get("id");
            return id == null ? null : id.toString();
        }

        @Override public void delete(String serverId) throws Exception {
            EdgeFunctionClient.action("messages", "delete", "messageId", serverId);
        }

        /** Сервер не віддає client_id в історії, тому впізнаємо за автором, текстом і часом. */
        @Override public String findDelivered(OutboxItem i, List<String> knownIds) throws Exception {
            List<Message> tail = api.getRecentMessages(i.chatId, 40);
            if (tail == null) throw new java.io.IOException("No history");
            String text = display(i);
            java.time.LocalDateTime from = java.time.LocalDateTime.ofInstant(
                    java.time.Instant.ofEpochMilli(i.createdAt), java.time.ZoneId.systemDefault()).minusMinutes(2);
            for (Message m : tail) {
                if (i.userId.equals(m.getSenderId()) && text.equals(m.getContent()) && !knownIds.contains(m.getId())
                        && m.getTimestamp() != null && m.getTimestamp().isAfter(from)) return m.getId();
            }
            return null;
        }
    }

    private static final class CacheStore implements Store {
        private static final String NAME = "outbox";
        @Override public List<OutboxItem> load() { return LocalCache.read(NAME); }
        @Override public void save(ArrayList<OutboxItem> items) {
            if (items.isEmpty()) LocalCache.remove(NAME);
            else LocalCache.write(NAME, items);
        }
    }
}
