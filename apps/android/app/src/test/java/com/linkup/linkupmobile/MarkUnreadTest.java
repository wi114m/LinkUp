package com.linkup.linkupmobile;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.linkup.linkupmobile.data.model.Chat;

import org.junit.Test;

public class MarkUnreadTest {

    @Test
    public void markedChatLooksUnreadWithoutMessages() {
        Chat c = new Chat("c1", "Друзі", "", "", null, true);
        assertFalse(c.looksUnread());
        c.setMarkedUnread(true);
        assertTrue(c.looksUnread());
        c.setMarkedUnread(false);
        c.setUnreadCount(2);
        assertTrue(c.looksUnread());
    }
}
