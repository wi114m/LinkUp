package com.linkup.linkupmobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.linkup.linkupmobile.utils.MultiReply;
import com.linkup.linkupmobile.utils.MultiReply.Status;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class MultiReplyTest {

    @Test
    public void replyButtonNeedsTwoToFiveRealMessages() {
        assertFalse(MultiReply.canReply(Collections.singletonList("a")));
        assertTrue(MultiReply.canReply(Arrays.asList("a", "b")));
        assertTrue(MultiReply.canReply(Arrays.asList("a", "b", "c", "d", "e")));
        assertFalse(MultiReply.canReply(Arrays.asList("a", "b", "c", "d", "e", "f")));
        assertFalse(MultiReply.canReply(Arrays.asList("a", "temp_123")));  // ще не на сервері
        assertFalse(MultiReply.canReply(Arrays.asList("a", "a")));
        assertFalse(MultiReply.canReply(null));
    }

    @Test
    public void quotesFollowChatOrderNotTapOrder() {
        List<String> chat = Arrays.asList("m1", "m2", "m3", "m4");
        assertEquals(Arrays.asList("m1", "m3", "m4"), MultiReply.ordered(Arrays.asList("m4", "m1", "m3"), chat));
        // невідомий у списку — в кінець
        assertEquals(Arrays.asList("m2", "x"), MultiReply.ordered(Arrays.asList("x", "m2"), chat));
    }

    @Test
    public void quoteIdsPreferArrayAndFallBackToSingleReply() {
        assertEquals(Arrays.asList("a", "b"), MultiReply.quoteIds(Arrays.asList("a", "b"), "a"));
        assertEquals(Collections.singletonList("z"), MultiReply.quoteIds(null, "z"));       // старий формат / десктоп
        assertEquals(Collections.singletonList("z"), MultiReply.quoteIds(Collections.<String>emptyList(), "z"));
        assertTrue(MultiReply.quoteIds(null, null).isEmpty());
        assertEquals(Arrays.asList("a", "b"), MultiReply.quoteIds(Arrays.asList("a", null, "a", "b"), null));
        assertEquals(5, MultiReply.quoteIds(Arrays.asList("1", "2", "3", "4", "5", "6"), null).size());
    }

    @Test
    public void deletedOriginalOnlyWhenWholeHistoryIsLoaded() {
        assertEquals(Status.FOUND, MultiReply.resolve(true, false));
        assertEquals(Status.FOUND, MultiReply.resolve(true, true));
        assertEquals(Status.DELETED, MultiReply.resolve(false, true));
        assertEquals(Status.UNKNOWN, MultiReply.resolve(false, false));
    }

    @Test
    public void stackRemovesWithCrossAndFallsBackToSingleReply() {
        MultiReply.Stack s = new MultiReply.Stack(Arrays.asList("a", "b", "c"));
        assertTrue(s.multi());
        assertEquals("a", s.first());
        assertTrue(s.remove("a"));
        assertEquals("b", s.first());          // перша з тих, що лишились, — у старе поле
        assertTrue(s.remove("c"));
        assertFalse(s.multi());                 // лишилась одна — звичайна відповідь
        assertTrue(s.remove("b"));
        assertNull(s.first());
        assertFalse(s.remove("nope"));
    }

    @Test
    public void stackSkipsTempDuplicatesAndCapsAtFive() {
        MultiReply.Stack s = new MultiReply.Stack(Arrays.asList("a", "temp_1", "a", "b", "c", "d", "e", "f"));
        assertEquals(Arrays.asList("a", "b", "c", "d", "e"), s.ids());
    }

    @Test
    public void sendPutsFirstQuoteIntoLegacyFieldAndArrayOnlyForMany() {
        assertEquals(Arrays.asList("a", "b", "c"), MultiReply.forSend("zzz", Arrays.asList("a", "b", "c")));
        assertEquals(Collections.singletonList("s"), MultiReply.forSend("s", null));
        // з масиву лишилась одна справжня — це звичайна відповідь на неї
        assertEquals(Collections.singletonList("a"), MultiReply.forSend(null, Arrays.asList("a", "temp_9")));
        assertTrue(MultiReply.forSend("temp_1", null).isEmpty());
        assertEquals(5, MultiReply.forSend(null, Arrays.asList("1", "2", "3", "4", "5", "6", "7")).size());
    }

    @Test
    public void stackCollapses() {
        MultiReply.Stack s = new MultiReply.Stack(Arrays.asList("a", "b"));
        assertFalse(s.collapsed());
        assertTrue(s.toggleCollapsed());
        assertFalse(s.toggleCollapsed());
    }
}
