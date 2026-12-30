package com.linkup.linkupmobile;

import static org.junit.Assert.assertEquals;

import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.utils.FirstUnread;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class FirstUnreadTest {

    private static Message m(String id, String sender) {
        return new Message(id, sender, "x", "", "n", null, null);
    }

    private final List<Message> chat = Arrays.asList(
            m("1", "bob"), m("2", "me"), m("3", "bob"), m("4", "bob"), m("5", "me"), m("6", "bob"));

    @Test
    public void countsOnlyOthersMessagesFromTheEnd() {
        assertEquals(5, FirstUnread.index(chat, "me", 1));
        assertEquals(3, FirstUnread.index(chat, "me", 2));   // 4 і 6; моє 5 між ними не рахується
        assertEquals(2, FirstUnread.index(chat, "me", 3));
    }

    @Test
    public void moreUnreadThanLoadedGoesToFirstForeignLoaded() {
        assertEquals(0, FirstUnread.index(chat, "me", 50));
    }

    @Test
    public void nothingUnread() {
        assertEquals(-1, FirstUnread.index(chat, "me", 0));
        assertEquals(-1, FirstUnread.index(null, "me", 3));
        assertEquals(-1, FirstUnread.index(Collections.singletonList(m("1", "me")), "me", 2));
    }

    @Test
    public void tempMessagesAreSkipped() {
        List<Message> l = Arrays.asList(m("1", "bob"), m("temp_9", "bob"));
        assertEquals(0, FirstUnread.index(l, "me", 1));
    }
}
