package com.linkup.linkupmobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.linkup.linkupmobile.utils.MessageSearchFormat;

import org.junit.Test;

import java.time.Instant;
import java.time.ZoneId;

public class MessageSearchFormatTest {

    private static final ZoneId KYIV = ZoneId.of("Europe/Kyiv");
    private static final long NOW = Instant.parse("2026-12-13T12:00:00Z").toEpochMilli();

    @Test
    public void todayShowsTimeInLocalZone() {
        assertEquals("11:05", MessageSearchFormat.when("2026-12-13T09:05:00.123456+00:00", NOW, KYIV));
    }

    @Test
    public void thisYearShowsDayAndMonth() {
        assertEquals("02.03", MessageSearchFormat.when("2026-03-02T10:00:00+00:00", NOW, KYIV));
    }

    @Test
    public void olderShowsFullDate() {
        assertEquals("31.12.25", MessageSearchFormat.when("2025-12-31T10:00:00Z", NOW, KYIV));
    }

    @Test
    public void midnightBoundaryUsesLocalDay() {
        // 22:30 UTC 12-го = 00:30 13-го в Києві → «сьогодні»
        assertEquals("00:30", MessageSearchFormat.when("2026-12-12T22:30:00Z", NOW, KYIV));
    }

    @Test
    public void badInput() {
        assertNull(MessageSearchFormat.when(null, NOW, KYIV));
        assertNull(MessageSearchFormat.when("вчора", NOW, KYIV));
    }
}
