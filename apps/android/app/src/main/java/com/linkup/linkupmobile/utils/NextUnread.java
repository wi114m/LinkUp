package com.linkup.linkupmobile.utils;

import com.linkup.linkupmobile.data.model.Chat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * «Наступний непрочитаний чат»: дочитав чат до низу, потягнув ще вгору — відкривається наступний
 * чат із непрочитаними, у тому ж порядку, що й у списку чатів.
 *
 * <p>Чиста логіка без Android (перевіряється NextUnreadTest): вибір наступного чату і стан жесту.
 */
public final class NextUnread {

    private NextUnread() { }

    public static final String PREF = "next_unread_pull";

    /** Порядок чатів, як на головному екрані (закріплені, далі за часом). Лише з головного потоку. */
    private static List<Chat> order = Collections.emptyList();

    /** Головний екран оновив список — запам'ятовуємо той самий порядок (ті самі об'єкти Chat). */
    public static void publish(List<Chat> ordered) {
        order = ordered == null ? Collections.<Chat>emptyList() : new ArrayList<>(ordered);
    }

    public static List<Chat> order() { return order; }

    /** Чат прочитано — і в запам'ятованому списку (рядок на головному теж побачить 0). */
    public static void markRead(String chatId) {
        if (chatId == null) return;
        for (Chat c : order) if (chatId.equals(c.getId())) c.setUnreadCount(0);
    }

    /** Чи може чат бути «наступним»: є непрочитані, не архів, не нотатки. */
    static boolean candidate(Chat c) {
        return c != null && c.getId() != null && c.getUnreadCount() > 0 && !c.isArchived() && !"notes".equals(c.getType());
    }

    /**
     * Наступний чат із непрочитаними після поточного (по колу: дійшли до кінця — з початку списку).
     * Поточний чат пропускається завжди — його ми саме дочитали. null — непрочитаних більше немає.
     */
    public static Chat next(List<Chat> chats, String currentId) {
        if (chats == null || chats.isEmpty()) return null;
        int n = chats.size(), start = -1;
        if (currentId != null)
            for (int i = 0; i < n; i++) if (currentId.equals(chats.get(i).getId())) { start = i; break; }
        for (int k = 1; k <= n; k++) {
            Chat c = chats.get((start + k) % n); // start = -1, якщо поточного в списку немає: з початку
            if (currentId != null && currentId.equals(c.getId())) continue;
            if (candidate(c)) return c;
        }
        return null;
    }

    // жест «потягнути ще»

    /** Що сталося після руху пальця / відпускання. */
    public enum Event { NONE, ARMED, DISARMED, GO, CANCEL }

    /**
     * Стан витягування: скільки протягнули (px), чи пройшли поріг. Вібрація — лише в момент
     * перетину порога (ARMED), а не на кожному русі.
     */
    public static final class Pull {
        public final float threshold;
        private float distance;
        private boolean armed;

        public Pull(float threshold) { this.threshold = Math.max(1f, threshold); }

        public float distance() { return distance; }

        public boolean armed() { return armed; }

        /** 0..1 — заповнення індикатора «скільки ще тягнути». */
        public float progress() { return Math.min(1f, distance / threshold); }

        /** Новий рух: distance — скільки протягнули від нижнього краю (від'ємне = 0). */
        public Event move(float distance) {
            this.distance = Math.max(0f, distance);
            boolean now = this.distance >= threshold;
            if (now == armed) return Event.NONE;
            armed = now;
            return now ? Event.ARMED : Event.DISARMED;
        }

        /** Палець відпустили: за порогом і є куди йти — GO, інакше нічого (CANCEL). */
        public Event release(boolean hasNext) {
            Event e = armed && hasNext ? Event.GO : Event.CANCEL;
            reset();
            return e;
        }

        public void reset() {
            distance = 0f;
            armed = false;
        }
    }
}
