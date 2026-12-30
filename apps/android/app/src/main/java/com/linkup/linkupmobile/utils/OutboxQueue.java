package com.linkup.linkupmobile.utils;

import com.google.gson.JsonArray;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * «Черга без інтернету» — правила черги без Android (перевіряє OutboxQueueTest).
 *
 * <ul>
 *   <li>Кожне повідомлення має свій clientId (UUID): сервер за ним не створює дубль, якщо відповідь
 *       на першу спробу загубилась, а ми надіслали ще раз.</li>
 *   <li>У кожному чаті — суворо в порядку написання: поки перше не пішло (чекає мережу або паузу між
 *       спробами), наступні в цьому чаті теж чекають. Різні чати одне одному не заважають.</li>
 *   <li>Мережева помилка й 5xx/408/429 — повторюємо з паузою, що росте; після MAX_ATTEMPTS — «не надіслано».
 *       Інші помилки сервера (заблоковано, немає прав) — одразу «не надіслано»: повтор нічого не змінить.</li>
 *   <li>«Не надіслане» не тримає чергу чату: наступні повідомлення йдуть, а це чекає «Повторити».</li>
 * </ul>
 */
public final class OutboxQueue {

    private OutboxQueue() { }

    public static final int MAX_ATTEMPTS = 5;
    /** «Скасувати надсилання»: стільки показуємо кнопку. Саме повідомлення йде одразу, скасування його відкликає. */
    public static final long UNDO_MS = 5000;
    /** Чинна тривалість (її можна змінити з сервера, див. RemoteConfig). */
    public static volatile long undoMs = UNDO_MS;
    /** Статус «немає мережі» (як EdgeClient.STATUS_NETWORK). */
    public static final int STATUS_NETWORK = -1;

    public enum State { QUEUED, SENDING, FAILED }

    /** Одне повідомлення в черзі. Поля публічні — для Gson (зберігається у файл). */
    public static final class Item {
        public String clientId;     // UUID: і локальний id, і ключ від дублів на сервері
        public String userId;       // чий акаунт (на телефоні може бути кілька)
        public String chatId;       // null — особистий чат ще не створено, тоді otherUserId
        public String otherUserId;
        public String text;
        public String replyToId;
        public List<String> replyToIds; // відповідь на кілька (2–5) або null; перша = replyToId
        public long seq;            // порядок написання (глобальний лічильник)
        public long createdAt;      // мс, для часу в бульбашці
        public State state = State.QUEUED;
        public int attempts;
        public long nextAttemptAt;  // мс; до цього моменту — пауза між спробами
        public String error;        // текст останньої помилки (для «не надіслано»)

        public Item() { }

        public Item(String userId, String chatId, String otherUserId, String text, String replyToId, long seq, long now) {
            this.clientId = UUID.randomUUID().toString();
            this.userId = userId;
            this.chatId = chatId;
            this.otherUserId = otherUserId;
            this.text = text;
            this.replyToId = replyToId;
            this.seq = seq;
            this.createdAt = now;
        }

        /** Ключ черги чату: id чату або «ще не створений чат з цією людиною». */
        public String chatKey() { return chatId != null ? chatId : "user:" + otherUserId; }
    }

    /**
     * Що надсилати зараз: у кожному чаті — найстаріше ненадіслане, якщо воно не на паузі;
     * «не надіслані» пропускаються. Результат — у порядку написання.
     */
    public static List<Item> ready(List<Item> items, String userId, long now) {
        List<Item> sorted = new ArrayList<>(items);
        sorted.sort(Comparator.comparingLong(i -> i.seq));
        Set<String> seenChats = new HashSet<>();
        List<Item> out = new ArrayList<>();
        for (Item i : sorted) {
            if (userId == null || !userId.equals(i.userId)) continue;
            if (i.state == State.FAILED) continue;
            if (!seenChats.add(i.chatKey())) continue;           // перед ним у цьому чаті є старше — чекаємо
            if (i.state == State.SENDING) continue;              // уже летить
            if (i.nextAttemptAt > now) continue;                 // пауза між спробами (чат стоїть)
            out.add(i);
        }
        return out;
    }

    /** Коли наступна пауза закінчиться (мс) або 0 — немає на що чекати. */
    public static long nextWakeAt(List<Item> items, String userId) {
        long best = 0;
        for (Item i : items)
            if (userId != null && userId.equals(i.userId) && i.state == State.QUEUED && i.nextAttemptAt > 0)
                best = best == 0 ? i.nextAttemptAt : Math.min(best, i.nextAttemptAt);
        return best;
    }

    /** Чи варто пробувати ще раз після такої помилки. */
    public static boolean retryable(int status) {
        return status == STATUS_NETWORK || status >= 500 || status == 408 || status == 429;
    }

    /** Пауза перед спробою № attempts (1, 2, 3…): 2, 4, 8, 16 с… не більше хвилини. */
    public static long backoffMs(int attempts) {
        long s = 1L << Math.min(6, Math.max(1, attempts));
        return Math.min(60_000L, s * 1000L);
    }

    public static void markSending(Item i) { i.state = State.SENDING; }

    /**
     * Невдала спроба. offline — мережі в телефона немає зовсім: це не спроба, просто чекаємо мережу
     * (інакше в режимі польоту повідомлення «псувались» би за хвилину).
     */
    public static void onFailure(Item i, int status, String error, boolean offline, long now) {
        i.error = error;
        if (offline && status == STATUS_NETWORK) {
            i.state = State.QUEUED;
            i.nextAttemptAt = 0;
            return;
        }
        if (!retryable(status)) {
            i.state = State.FAILED;
            return;
        }
        i.attempts++;
        if (i.attempts >= MAX_ATTEMPTS) {
            i.state = State.FAILED;
            return;
        }
        i.state = State.QUEUED;
        i.nextAttemptAt = now + backoffMs(i.attempts);
    }

    /**
     * Параметри messages/send для повідомлення з черги (ключ, значення, …). Цитати з тимчасовим id
     * (temp_…) не надсилаємо: сервер їх не знає. Кілька цитат — лише якщо справжніх лишилось 2+.
     */
    public static Object[] sendParams(Item i) {
        List<Object> kv = new ArrayList<>();
        kv.add("chatId"); kv.add(i.chatId);
        kv.add("content"); kv.add(i.text);
        kv.add("replyToMessageId"); kv.add(i.replyToId != null && !i.replyToId.startsWith("temp_") ? i.replyToId : null);
        kv.add("clientId"); kv.add(i.clientId);
        if (i.replyToIds != null) {
            List<String> real = new ArrayList<>();
            for (String id : i.replyToIds) if (id != null && !id.startsWith("temp_")) real.add(id);
            if (real.size() >= 2) {
                JsonArray arr = new JsonArray();
                for (String id : real) arr.add(id);
                kv.add("replyToMessageIds"); kv.add(arr);
            }
        }
        return kv.toArray();
    }

    /** Саме летить: прибрати з черги мало — сервер може його прийняти, тоді видаляємо й там. */
    public static boolean inFlight(Item i) { return i != null && i.state == State.SENDING; }

    /** Видалення відкликаного: 403 на повторній спробі — його вже нема (відповідь на попередню загубилась). */
    public static boolean alreadyGone(int status, int attempt) { return status == 403 && attempt > 1; }

    /** «Повторити»: знову в чергу, з чистого аркуша. */
    public static void retry(Item i) {
        i.state = State.QUEUED;
        i.attempts = 0;
        i.nextAttemptAt = 0;
        i.error = null;
    }

    /** Після перезапуску застосунку «летіли» — тепер просто в черзі (сервер відсіє дубль за clientId). */
    public static void recoverAfterRestart(List<Item> items) {
        for (Item i : items) if (i.state == State.SENDING) i.state = State.QUEUED;
    }

    /** Особистий чат створено — його id отримують усі повідомлення цій людині, що ще чекають. */
    public static void assignChat(List<Item> items, String otherUserId, String chatId) {
        if (otherUserId == null || chatId == null) return;
        for (Item i : items) if (i.chatId == null && otherUserId.equals(i.otherUserId)) i.chatId = chatId;
    }

    /** Ненадіслані повідомлення одного чату — в порядку написання (для показу в чаті). */
    public static List<Item> forChat(List<Item> items, String userId, String chatId, String otherUserId) {
        List<Item> out = new ArrayList<>();
        for (Item i : items) {
            if (userId == null || !userId.equals(i.userId)) continue;
            boolean same = chatId != null ? chatId.equals(i.chatId)
                    : i.chatId == null && otherUserId != null && otherUserId.equals(i.otherUserId);
            if (same) out.add(i);
        }
        out.sort(Comparator.comparingLong(x -> x.seq));
        return out;
    }

    /** Локальний id бульбашки в чаті (починається з temp_, щоб решта коду вважала її ще не надісланою). */
    public static String tempId(String clientId) { return "temp_q_" + clientId; }

    /** clientId із локального id бульбашки або null. */
    public static String clientIdOf(String tempId) {
        return tempId != null && tempId.startsWith("temp_q_") ? tempId.substring(7) : null;
    }
}
