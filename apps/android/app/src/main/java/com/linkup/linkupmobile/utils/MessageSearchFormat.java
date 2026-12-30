package com.linkup.linkupmobile.utils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/** Дата знайденого повідомлення в пошуку: сьогодні — час, цього року — день і місяць, інакше — повна дата. */
public final class MessageSearchFormat {

    private MessageSearchFormat() { }

    public static String when(String iso, long nowMs) {
        return when(iso, nowMs, ZoneId.systemDefault());
    }

    public static String when(String iso, long nowMs, ZoneId zone) {
        if (iso == null || iso.isEmpty()) return null;
        ZonedDateTime t;
        try {
            t = OffsetDateTime.parse(iso).atZoneSameInstant(zone);
        } catch (Exception e) {
            try { t = Instant.parse(iso).atZone(zone); } catch (Exception e2) { return null; }
        }
        LocalDate today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate();
        LocalDate day = t.toLocalDate();
        if (day.equals(today)) return t.format(DateTimeFormatter.ofPattern("HH:mm"));
        if (day.getYear() == today.getYear()) return t.format(DateTimeFormatter.ofPattern("dd.MM"));
        return t.format(DateTimeFormatter.ofPattern("dd.MM.yy"));
    }
}
