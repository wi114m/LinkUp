package com.linkup.linkupmobile;

import com.linkup.linkupmobile.utils.Holidays;
import com.linkup.linkupmobile.utils.Holidays.Event;

import org.junit.Test;

import java.time.LocalDate;
import java.time.MonthDay;

import static org.junit.Assert.*;

public class HolidaysTest {

    private static LocalDate d(String s) { return LocalDate.parse(s); }

    @Test
    public void fixedHolidays() {
        assertEquals(Event.NEW_YEAR, Holidays.on(d("2026-12-31"), null));
        assertEquals(Event.NEW_YEAR, Holidays.on(d("2027-01-01"), null));
        assertEquals(Event.NEW_YEAR, Holidays.on(d("2027-01-02"), null));
        assertNull(Holidays.on(d("2027-01-03"), null));
        assertEquals(Event.CHRISTMAS, Holidays.on(d("2026-12-25"), null));
        assertEquals(Event.INDEPENDENCE_DAY, Holidays.on(d("2026-08-24"), null));
        assertEquals(Event.KNOWLEDGE_DAY, Holidays.on(d("2026-09-01"), null));
        assertNull(Holidays.on(d("2026-12-12"), null));
        assertNull(Holidays.on(null, null));
    }

    @Test
    public void birthdayWinsOverHoliday() {
        assertEquals(Event.BIRTHDAY, Holidays.on(d("2026-12-25"), MonthDay.of(12, 25)));
        assertEquals(Event.BIRTHDAY, Holidays.on(d("2026-03-14"), MonthDay.of(3, 14)));
        assertNull(Holidays.on(d("2026-03-15"), MonthDay.of(3, 14)));
    }

    @Test
    public void leapDayBirthday() {
        MonthDay leap = MonthDay.of(2, 29);
        assertTrue(Holidays.isBirthday(d("2027-02-28"), leap));    // невисокосний — 28-го
        assertFalse(Holidays.isBirthday(d("2028-02-28"), leap));   // високосний — чекаємо 29-го
        assertTrue(Holidays.isBirthday(d("2028-02-29"), leap));
    }

    @Test
    public void parseBirthday() {
        assertEquals(MonthDay.of(5, 7), Holidays.parseBirthday("2004-05-07"));
        assertEquals(MonthDay.of(5, 7), Holidays.parseBirthday("2004-05-07T00:00:00Z"));
        assertEquals(MonthDay.of(12, 1), Holidays.parseBirthday("12-01"));
        assertNull(Holidays.parseBirthday(""));
        assertNull(Holidays.parseBirthday(null));
        assertNull(Holidays.parseBirthday("not a date"));
        assertNull(Holidays.parseBirthday("13-40"));
    }

    @Test
    public void shownKeyIsPerDayAndScope() {
        assertNotEquals(Holidays.shownKey(Event.BIRTHDAY, d("2026-05-07"), "chat1"),
                Holidays.shownKey(Event.BIRTHDAY, d("2026-05-07"), "chat2"));
        assertNotEquals(Holidays.shownKey(Event.NEW_YEAR, d("2026-12-31"), null),
                Holidays.shownKey(Event.NEW_YEAR, d("2027-01-01"), null));
    }
}
