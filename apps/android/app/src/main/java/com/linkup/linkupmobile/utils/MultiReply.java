package com.linkup.linkupmobile.utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * «Відповідь на кілька повідомлень»: вибрати 2–5 повідомлень → стопка цитат над полем вводу →
 * у надісланому повідомленні компактний блок усіх цитат.
 *
 * <p>Сервер зберігає порядок цитат у messages.reply_to_message_ids, а в старому
 * reply_to_message_id — першу цитату (десктоп і старі версії показують хоча б її).
 *
 * <p>Чиста логіка без Android — перевіряється MultiReplyTest.
 */
public final class MultiReply {

    private MultiReply() { }

    public static final int MIN = 2;
    public static final int MAX = 5;

    /** Чи можна на це повідомлення відповісти (є справжній серверний id). */
    public static boolean quotable(String id) {
        return id != null && !id.isEmpty() && !id.startsWith("temp_");
    }

    /** Кнопка «Відповісти» в режимі вибору: 2–5 повідомлень, усі вже на сервері. */
    public static boolean canReply(List<String> pickedIds) {
        if (pickedIds == null || pickedIds.size() < MIN || pickedIds.size() > MAX) return false;
        for (String id : pickedIds) if (!quotable(id)) return false;
        return new LinkedHashSet<>(pickedIds).size() == pickedIds.size();
    }

    /** Цитати в порядку появи в чаті (а не в порядку тапів); невідомі — у кінець, як вибрали. */
    public static List<String> ordered(List<String> pickedIds, List<String> chatIds) {
        List<String> out = new ArrayList<>(new LinkedHashSet<>(pickedIds));
        Map<String, Integer> pos = new HashMap<>();
        for (int i = 0; i < chatIds.size(); i++) pos.put(chatIds.get(i), i);
        final int last = Integer.MAX_VALUE;
        // стабільне сортування: невідомі зберігають взаємний порядок
        Collections.sort(out, (a, b) -> Integer.compare(
                pos.containsKey(a) ? pos.get(a) : last, pos.containsKey(b) ? pos.get(b) : last));
        return out;
    }

    /**
     * Усі цитати повідомлення: масив із сервера, а якщо його немає — одна стара відповідь.
     * Порожній список — повідомлення ні на що не відповідає.
     */
    public static List<String> quoteIds(List<String> ids, String single) {
        List<String> out = new ArrayList<>();
        if (ids != null) for (String id : ids) if (id != null && !id.isEmpty() && !out.contains(id)) out.add(id);
        if (out.isEmpty() && single != null && !single.isEmpty()) out.add(single);
        if (out.size() > MAX) return new ArrayList<>(out.subList(0, MAX));
        return out;
    }

    /**
     * Що надіслати на сервер: перша — у старе поле replyToMessageId, решта (якщо їх 2–5) — масивом.
     * Кілька цитат важливіші за одиночну; temp_ і повтори відкидаються, понад 5 — обрізаються.
     */
    public static List<String> forSend(String single, List<String> ids) {
        List<String> out = new ArrayList<>();
        if (ids != null) for (String id : ids) if (quotable(id) && !out.contains(id) && out.size() < MAX) out.add(id);
        if (out.size() >= MIN) return out;
        return quotable(single) ? Collections.singletonList(single) : new ArrayList<>(out);
    }

    /** Що показати в цитаті. */
    public enum Status { FOUND, DELETED, UNKNOWN }

    /**
     * Оригінал є у списку — FOUND. Немає, а історія чату завантажена вся — його видалили (DELETED).
     * Немає, а історія ще не вся — UNKNOWN («натисніть, щоб знайти»: довантажимо й перейдемо).
     */
    public static Status resolve(boolean found, boolean historyComplete) {
        if (found) return Status.FOUND;
        return historyComplete ? Status.DELETED : Status.UNKNOWN;
    }

    /** Стопка цитат над полем вводу: порядок, прибирання хрестиком, згортання. */
    public static final class Stack {
        private final List<String> ids = new ArrayList<>();
        private boolean collapsed;

        public Stack(List<String> ids) {
            for (String id : ids) if (quotable(id) && !this.ids.contains(id) && this.ids.size() < MAX) this.ids.add(id);
        }

        public List<String> ids() { return Collections.unmodifiableList(ids); }

        public int size() { return ids.size(); }

        /** Перша цитата — вона ж іде в старе поле reply_to_message_id. */
        public String first() { return ids.isEmpty() ? null : ids.get(0); }

        /** Кілька цитат (масив на сервер) чи вже звичайна відповідь на одне. */
        public boolean multi() { return ids.size() >= MIN; }

        public boolean remove(String id) { return ids.remove(id); }

        public boolean collapsed() { return collapsed; }

        public boolean toggleCollapsed() { return collapsed = !collapsed; }
    }
}
