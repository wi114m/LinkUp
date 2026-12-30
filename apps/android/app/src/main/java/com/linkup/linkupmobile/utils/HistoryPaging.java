package com.linkup.linkupmobile.utils;

import com.linkup.linkupmobile.data.model.Message;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Завантаження чату частинами: спершу останні повідомлення, далі — порціями по PAGE старших,
 * коли догортаєш до верху (як у Telegram). Чиста логіка без Android — HistoryPagingTest.
 */
public final class HistoryPaging {

    private HistoryPaging() { }

    /** Скільки старших повідомлень довантажувати за раз. */
    public static final int PAGE = 60;

    /** Час повідомлення (мс) або 0, якщо невідомий. */
    public static long ms(Message m) {
        String iso = m != null ? m.getCreatedAt() : null;
        if (iso == null || iso.isEmpty()) return 0;
        try {
            return OffsetDateTime.parse(iso).toInstant().toEpochMilli();
        } catch (Exception e) {
            try { return Instant.parse(iso).toEpochMilli(); } catch (Exception e2) { return 0; }
        }
    }

    private static boolean real(Message m) {
        return m != null && m.getId() != null && !m.getId().startsWith("temp_");
    }

    /** Найстаріше справжнє повідомлення у списку — від нього просимо «ще старші». null — нема від чого. */
    public static Message oldest(List<Message> list) {
        Message best = null;
        long bestMs = Long.MAX_VALUE;
        for (Message m : list) {
            long t = ms(m);
            if (!real(m) || t == 0) continue;
            if (t < bestMs) { bestMs = t; best = m; }
        }
        return best;
    }

    /** Що прийшло у відповідь на «дай старші за cursor». */
    public static final class Page {
        /** Нові (ще не показані) старші повідомлення, у порядку часу. */
        public final List<Message> fresh;
        /** Сервер не знає параметра before (прислав не старші) — треба вантажити всю історію по-старому. */
        public final boolean serverIgnoredBefore;
        /** Старших більше немає — дійшли до початку чату. */
        public final boolean reachedStart;

        Page(List<Message> fresh, boolean ignored, boolean start) {
            this.fresh = fresh;
            this.serverIgnoredBefore = ignored;
            this.reachedStart = start;
        }
    }

    public static Page accept(List<Message> page, List<Message> shown, long cursorMs, int requested) {
        Set<String> have = new HashSet<>();
        for (Message m : shown) if (m.getId() != null) have.add(m.getId());
        List<Message> fresh = new ArrayList<>();
        boolean ignored = false;
        for (Message m : page) {
            long t = ms(m);
            if (t >= cursorMs && t != 0) { ignored = true; continue; } // не старше курсора — сервер before не знає
            if (m.getId() == null || have.contains(m.getId())) continue;
            fresh.add(m);
        }
        fresh.sort((a, b) -> Long.compare(ms(a), ms(b)));
        return new Page(fresh, ignored, !ignored && page.size() < requested);
    }

    /**
     * Фонове оновлення приносить лише «хвіст» (останні TAIL). Довантажене раніше старше — те, що
     * старше за найстаріше в хвості, — лишається на місці, інакше воно зникало б при кожному оновленні.
     * batchIsTail = false (прийшла вся історія) — нічого зберігати не треба.
     */
    public static List<Message> keepOlder(List<Message> shown, List<Message> batch, boolean batchIsTail) {
        List<Message> out = new ArrayList<>();
        if (!batchIsTail || batch == null || batch.isEmpty()) return out;
        long earliest = Long.MAX_VALUE;
        Set<String> inBatch = new HashSet<>();
        for (Message m : batch) {
            long t = ms(m);
            if (t > 0) earliest = Math.min(earliest, t);
            if (m.getId() != null) inBatch.add(m.getId());
        }
        if (earliest == Long.MAX_VALUE) return out;
        for (Message m : shown) {
            long t = ms(m);
            if (real(m) && t > 0 && t < earliest && !inBatch.contains(m.getId())) out.add(m);
        }
        return out;
    }
}
