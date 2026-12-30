package com.linkup.linkupmobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.utils.NextUnread;
import com.linkup.linkupmobile.utils.NextUnread.Event;

import org.junit.After;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class NextUnreadTest {

    private static Chat chat(String id, int unread) {
        Chat c = new Chat(id, "Chat " + id, null, null, null, false);
        c.setType("private");
        c.setUnreadCount(unread);
        return c;
    }

    @After
    public void clearOrder() { NextUnread.publish(null); }

    @Test
    public void picksNextUnreadAfterCurrentInListOrder() {
        List<Chat> list = Arrays.asList(chat("a", 2), chat("b", 0), chat("c", 0), chat("d", 5), chat("e", 1));
        assertEquals("d", NextUnread.next(list, "b").getId());
        assertEquals("d", NextUnread.next(list, "a").getId());
        assertEquals("e", NextUnread.next(list, "d").getId());
    }

    @Test
    public void wrapsAroundToTopOfList() {
        List<Chat> list = Arrays.asList(chat("a", 3), chat("b", 0), chat("c", 0));
        assertEquals("a", NextUnread.next(list, "c").getId());
    }

    @Test
    public void neverReturnsCurrentChatEvenIfItStillHasUnread() {
        List<Chat> list = Arrays.asList(chat("a", 0), chat("b", 4), chat("c", 0));
        assertNull(NextUnread.next(list, "b"));
    }

    @Test
    public void unknownCurrentStartsFromTop() {
        List<Chat> list = Arrays.asList(chat("a", 0), chat("b", 1), chat("c", 2));
        assertEquals("b", NextUnread.next(list, "zzz").getId());
        assertEquals("b", NextUnread.next(list, null).getId());
    }

    @Test
    public void skipsArchivedAndNotes() {
        Chat archived = chat("b", 9);
        archived.setArchived(true);
        Chat notes = chat("c", 9);
        notes.setType("notes");
        List<Chat> list = Arrays.asList(chat("a", 0), archived, notes, chat("d", 1));
        assertEquals("d", NextUnread.next(list, "a").getId());
    }

    @Test
    public void nothingUnreadMeansAllRead() {
        assertNull(NextUnread.next(Arrays.asList(chat("a", 0), chat("b", 0)), "a"));
        assertNull(NextUnread.next(Collections.<Chat>emptyList(), "a"));
        assertNull(NextUnread.next(null, "a"));
    }

    @Test
    public void markReadUpdatesPublishedOrderSoNextSkipsIt() {
        Chat a = chat("a", 2), b = chat("b", 3), c = chat("c", 1);
        NextUnread.publish(Arrays.asList(a, b, c));
        NextUnread.markRead("b");
        assertEquals(0, b.getUnreadCount());
        assertEquals("c", NextUnread.next(NextUnread.order(), "a").getId());
    }

    @Test
    public void pullArmsOnceAtThresholdAndDisarmsWhenBack() {
        NextUnread.Pull p = new NextUnread.Pull(100f);
        assertEquals(Event.NONE, p.move(40f));
        assertEquals(0.4f, p.progress(), 0.001f);
        assertEquals(Event.ARMED, p.move(100f));   // тут — вібрація
        assertEquals(Event.NONE, p.move(160f));    // не вібрує вдруге
        assertEquals(1f, p.progress(), 0.001f);
        assertEquals(Event.DISARMED, p.move(90f));
        assertEquals(Event.ARMED, p.move(120f));
    }

    @Test
    public void releaseBeforeThresholdDoesNothing() {
        NextUnread.Pull p = new NextUnread.Pull(100f);
        p.move(99f);
        assertEquals(Event.CANCEL, p.release(true));
        assertFalse(p.armed());
        assertEquals(0f, p.distance(), 0f);
    }

    @Test
    public void releasePastThresholdGoesOnlyIfThereIsANextChat() {
        NextUnread.Pull p = new NextUnread.Pull(100f);
        p.move(130f);
        assertTrue(p.armed());
        assertEquals(Event.GO, p.release(true));
        p.move(130f);
        assertEquals(Event.CANCEL, p.release(false)); // «Усе прочитано» — нікуди не веде
    }

    @Test
    public void negativeDistanceIsZero() {
        NextUnread.Pull p = new NextUnread.Pull(100f);
        p.move(-50f);
        assertEquals(0f, p.progress(), 0f);
    }
}
