package edu.linkup.utils;

import edu.linkup.model.OutboxItem;
import edu.linkup.model.OutboxItem.State;

import java.net.ConnectException;
import java.net.UnknownHostException;
import java.net.http.HttpConnectTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Правила черги надсилання (ті самі, що в Android OutboxQueue).
 * У кожному чаті — суворо в порядку написання; різні чати одне одного не чекають.
 * «Не надіслане» чергу не тримає. Без мережі спроби не витрачаються: повідомлення чекає скільки треба.
 */
public final class OutboxQueue {

    private OutboxQueue() { }

    public static final int MAX_ATTEMPTS = 5;
    /** Скільки показувати «Скасувати» після надсилання. */
    public static final long UNDO_MS = 5000;
    public static final int STATUS_NETWORK = -1;
    private static final long MAX_NETWORK_PAUSE_MS = 15_000;

    /** Що надсилати зараз: у кожному чаті — найстаріше, якщо воно не летить і не на паузі. */
    public static List<OutboxItem> ready(List<OutboxItem> items, long now) {
        List<OutboxItem> sorted = new ArrayList<>(items);
        sorted.sort(Comparator.comparingLong(i -> i.seq));
        Set<String> seenChats = new HashSet<>();
        List<OutboxItem> out = new ArrayList<>();
        for (OutboxItem i : sorted) {
            if (i.state == State.FAILED) continue;
            if (i.state != State.WITHDRAWING && !seenChats.add(i.chatId)) continue;
            if (i.busy || i.state == State.SENDING || i.nextAttemptAt > now) continue;
            out.add(i);
        }
        return out;
    }

    /** Коли закінчиться найближча пауза (мс) або 0. */
    public static long nextWakeAt(List<OutboxItem> items) {
        long best = 0;
        for (OutboxItem i : items) {
            boolean waits = i.state == State.QUEUED || i.state == State.WITHDRAWING;
            if (waits && !i.busy && i.nextAttemptAt > 0) best = best == 0 ? i.nextAttemptAt : Math.min(best, i.nextAttemptAt);
        }
        return best;
    }

    public static boolean retryable(int status) {
        return status == STATUS_NETWORK || status >= 500 || status == 408 || status == 429;
    }

    /** 2, 4, 8, 16 с… не більше хвилини. */
    public static long backoffMs(int attempts) {
        return Math.min(60_000L, (1L << Math.min(6, Math.max(1, attempts))) * 1000L);
    }

    public static int statusOf(Throwable e) {
        return e instanceof EdgeFunctionClient.EdgeFunctionException x ? x.status : STATUS_NETWORK;
    }

    /** Чи міг сервер прийняти запит, хоча відповіді немає. Без з'єднання — точно ні. */
    public static boolean maybeDelivered(Throwable e) {
        if (e instanceof EdgeFunctionClient.EdgeFunctionException x) return x.status >= 500;
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof ConnectException || t instanceof HttpConnectTimeoutException
                    || t instanceof UnresolvedAddressException || t instanceof UnknownHostException) return false;
        }
        return true;
    }

    public static void onFailure(OutboxItem i, Throwable e, long now) {
        int status = statusOf(e);
        i.error = e.getMessage();
        i.maybeDelivered |= maybeDelivered(e);
        i.waitingNetwork = status == STATUS_NETWORK;
        boolean withdrawing = i.state == State.WITHDRAWING;
        if (!retryable(status)) {
            if (!withdrawing) i.state = State.FAILED;
            return;
        }
        i.attempts++;
        long pause = backoffMs(i.attempts);
        if (i.waitingNetwork) {
            pause = Math.min(pause, MAX_NETWORK_PAUSE_MS);
        } else if (!withdrawing && i.attempts >= MAX_ATTEMPTS) {
            i.state = State.FAILED;
            return;
        }
        if (!withdrawing) i.state = State.QUEUED;
        i.nextAttemptAt = now + pause;
    }

    /** «Повторити». */
    public static void retry(OutboxItem i) {
        i.state = State.QUEUED;
        i.attempts = 0;
        i.nextAttemptAt = 0;
        i.error = null;
        i.waitingNetwork = false;
    }

    /** Після перезапуску: те, що летіло, знову в черзі (дубль сервер відсіє за clientId). */
    public static void recoverAfterRestart(List<OutboxItem> items) {
        for (OutboxItem i : items) {
            if (i.state == State.SENDING) {
                i.state = State.QUEUED;
                i.maybeDelivered = true;
            }
            i.nextAttemptAt = 0;
        }
    }

    /** Ненадіслані повідомлення чату в порядку написання. */
    public static List<OutboxItem> forChat(List<OutboxItem> items, String chatId) {
        List<OutboxItem> out = new ArrayList<>();
        for (OutboxItem i : items) if (i.state != State.WITHDRAWING && !i.withdraw && i.chatId.equals(chatId)) out.add(i);
        out.sort(Comparator.comparingLong(i -> i.seq));
        return out;
    }
}
