package com.linkup.linkupmobile.utils;

import java.time.LocalDate;
import java.time.MonthDay;
import java.time.format.DateTimeParseException;

/**
 * Свята, на які месенджер «реагує»: яке свято сьогодні і яким ефектом його показати.
 * Чиста логіка без Android — перевіряється юніт-тестами (HolidaysTest).
 *
 * <p>Порядок важливий: день народження людини важливіший за загальне свято того ж дня.
 */
public final class Holidays {

    private Holidays() { }

    /** Чим «посипати» екран. */
    public enum Effect { SNOW, CONFETTI }

    public enum Event {
        BIRTHDAY(Effect.CONFETTI, "🎂", "З днем народження! 🎉",
                new int[]{0xFFFF6B9A, 0xFFFFC542, 0xFF6C5CE7, 0xFF00CEC9, 0xFF55EFC4}),
        NEW_YEAR(Effect.SNOW, "❄️", "З Новим роком! ✨",
                new int[]{0xFFFFFFFF, 0xFFE3F2FD, 0xFFBBDEFB}),
        CHRISTMAS(Effect.SNOW, "🎄", "Веселого Різдва! 🎄",
                new int[]{0xFFFFFFFF, 0xFFE8F5E9, 0xFFFFF3E0}),
        INDEPENDENCE_DAY(Effect.CONFETTI, "🇺🇦", "З Днем Незалежності України! 💙💛",
                new int[]{0xFF0057B7, 0xFFFFD700}),
        KNOWLEDGE_DAY(Effect.CONFETTI, "📚", "З Днем знань! Гарного навчального року 📚",
                new int[]{0xFF6C5CE7, 0xFF00B894, 0xFFFDCB6E, 0xFFE17055});

        public final Effect effect;
        public final String emoji;
        /** Привітання українською; на інших мовах — через L.t (ключ — сам текст). */
        public final String greeting;
        /** Кольори частинок (ARGB). */
        public final int[] colors;

        Event(Effect effect, String emoji, String greeting, int[] colors) {
            this.effect = effect;
            this.emoji = emoji;
            this.greeting = greeting;
            this.colors = colors;
        }
    }

    /**
     * Свято на дату. birthday — день народження людини (лише день і місяць), null — не вказано.
     * Новий рік — 31 грудня і 1–2 січня (сніг «на межі року»), Різдво — 25 грудня,
     * День Незалежності — 24 серпня, День знань — 1 вересня.
     *
     * @return свято або null, якщо сьогодні звичайний день
     */
    public static Event on(LocalDate date, MonthDay birthday) {
        if (date == null) return null;
        if (birthday != null && isBirthday(date, birthday)) return Event.BIRTHDAY;
        int m = date.getMonthValue(), d = date.getDayOfMonth();
        if ((m == 12 && d == 31) || (m == 1 && d <= 2)) return Event.NEW_YEAR;
        if (m == 12 && d == 25) return Event.CHRISTMAS;
        if (m == 8 && d == 24) return Event.INDEPENDENCE_DAY;
        if (m == 9 && d == 1) return Event.KNOWLEDGE_DAY;
        return null;
    }

    /** 29 лютого в невисокосний рік святкуємо 28-го. */
    public static boolean isBirthday(LocalDate date, MonthDay birthday) {
        if (birthday.getMonthValue() == 2 && birthday.getDayOfMonth() == 29 && !date.isLeapYear()) {
            return date.getMonthValue() == 2 && date.getDayOfMonth() == 28;
        }
        return date.getMonthValue() == birthday.getMonthValue() && date.getDayOfMonth() == birthday.getDayOfMonth();
    }

    /**
     * День і місяць з дати народження, як її повертає сервер: «yyyy-MM-dd» (можливо, з часом після),
     * або «MM-dd». Порожньо чи не дата — null.
     */
    public static MonthDay parseBirthday(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        try {
            if (s.length() >= 10 && s.charAt(4) == '-') {
                LocalDate d = LocalDate.parse(s.substring(0, 10));
                return MonthDay.of(d.getMonthValue(), d.getDayOfMonth());
            }
            if (s.length() == 5 && s.charAt(2) == '-') {
                return MonthDay.of(Integer.parseInt(s.substring(0, 2)), Integer.parseInt(s.substring(3, 5)));
            }
        } catch (DateTimeParseException | NumberFormatException e) {
            return null;
        } catch (RuntimeException e) {   // MonthDay.of з неіснуючою датою (13-40)
            return null;
        }
        return null;
    }

    /** Ключ «уже показали»: кожне свято (чи день народження в конкретному чаті) — раз на день. */
    public static String shownKey(Event e, LocalDate date, String scope) {
        return "holiday_" + e.name() + "_" + date + (scope != null ? "_" + scope : "");
    }
}
