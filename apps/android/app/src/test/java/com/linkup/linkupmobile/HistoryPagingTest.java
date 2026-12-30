package com.linkup.linkupmobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.utils.HistoryPaging;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class HistoryPagingTest {

    /** Повідомлення о 10:00 + minute хвилин (UTC). */
    private static Message msg(String id, int minute) {
        Message m = new Message(id, "u", "t" + id, "", "n", null, null);
        m.setCreatedAt(String.format("2026-12-13T10:%02d:00.123456+00:00", minute));
        return m;
    }

    private static List<String> ids(List<Message> l) {
        List<String> out = new ArrayList<>();
        for (Message m : l) out.add(m.getId());
        return out;
    }

    @Test
    public void parsesSupabaseTimestamps() {
        assertTrue(HistoryPaging.ms(msg("a", 1)) > 0);
        Message z = new Message("z", "u", "", "", "n", null, null);
        z.setCreatedAt("2026-12-13T10:00:00Z");
        assertTrue(HistoryPaging.ms(z) > 0);
        z.setCreatedAt("nonsense");
        assertEquals(0, HistoryPaging.ms(z));
    }

    @Test
    public void oldestIgnoresTempsAndUnknownTimes() {
        Message temp = msg("temp_1", 0);
        Message noTime = new Message("x", "u", "", "", "n", null, null);
        List<Message> l = Arrays.asList(temp, noTime, msg("b", 5), msg("a", 3));
        assertEquals("a", HistoryPaging.oldest(l).getId());
        assertNull(HistoryPaging.oldest(Collections.singletonList(temp)));
    }

    @Test
    public void acceptsOnlyOlderNewMessagesInTimeOrder() {
        List<Message> shown = Arrays.asList(msg("c", 30), msg("d", 31));
        long cursor = HistoryPaging.ms(shown.get(0));
        List<Message> page = Arrays.asList(msg("b", 20), msg("a", 10));
        HistoryPaging.Page p = HistoryPaging.accept(page, shown, cursor, 60);
        assertEquals(Arrays.asList("a", "b"), ids(p.fresh));
        assertFalse(p.serverIgnoredBefore);
        assertTrue(p.reachedStart); // прийшло менше, ніж просили
    }

    @Test
    public void fullPageMeansThereMayBeMore() {
        List<Message> shown = Collections.singletonList(msg("z", 59));
        List<Message> page = new ArrayList<>();
        for (int i = 0; i < 3; i++) page.add(msg("p" + i, i));
        HistoryPaging.Page p = HistoryPaging.accept(page, shown, HistoryPaging.ms(shown.get(0)), 3);
        assertFalse(p.reachedStart);
        assertEquals(3, p.fresh.size());
    }

    @Test
    public void oldServerWithoutBeforeIsDetected() {
        List<Message> shown = Arrays.asList(msg("c", 30), msg("d", 31));
        // старий сервер ігнорує before і знову шле хвіст
        HistoryPaging.Page p = HistoryPaging.accept(Arrays.asList(msg("c", 30), msg("d", 31)), shown, HistoryPaging.ms(shown.get(0)), 60);
        assertTrue(p.serverIgnoredBefore);
        assertFalse(p.reachedStart);
        assertTrue(p.fresh.isEmpty());
    }

    @Test
    public void duplicatesAreSkipped() {
        List<Message> shown = Arrays.asList(msg("b", 20), msg("c", 30));
        HistoryPaging.Page p = HistoryPaging.accept(Arrays.asList(msg("a", 10), msg("b", 20)), shown, HistoryPaging.ms(msg("c", 30)), 60);
        assertEquals(Collections.singletonList("a"), ids(p.fresh));
    }

    @Test
    public void tailRefreshKeepsPagedOlderMessages() {
        List<Message> shown = Arrays.asList(msg("old1", 1), msg("old2", 2), msg("t1", 10), msg("t2", 11), msg("temp_x", 0));
        List<Message> tail = Arrays.asList(msg("t1", 10), msg("t2", 11), msg("t3", 12));
        assertEquals(Arrays.asList("old1", "old2"), ids(HistoryPaging.keepOlder(shown, tail, true)));
    }

    @Test
    public void fullHistoryOrEmptyTailKeepsNothing() {
        List<Message> shown = Arrays.asList(msg("old1", 1), msg("t1", 10));
        assertTrue(HistoryPaging.keepOlder(shown, Arrays.asList(msg("t1", 10)), false).isEmpty());
        assertTrue(HistoryPaging.keepOlder(shown, Collections.<Message>emptyList(), true).isEmpty());
    }
}
