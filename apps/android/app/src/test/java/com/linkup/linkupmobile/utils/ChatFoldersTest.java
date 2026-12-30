package com.linkup.linkupmobile.utils;

import static org.junit.Assert.*;

import com.linkup.linkupmobile.data.model.Chat;

import org.junit.Test;

public class ChatFoldersTest {

    private static Chat chat(String id, String type) {
        Chat c = new Chat(id, id, "", "", null, "group".equals(type));
        c.setType(type);
        return c;
    }

    @Test public void typesAndFilters() {
        ChatFolders.Folder f = new ChatFolders.Folder();
        f.types.add("group");
        f.unreadOnly = true;
        f.skipMuted = true;
        Chat g = chat("g", "group");
        assertFalse(f.matches(g));
        g.setUnreadCount(1);
        assertTrue(f.matches(g));
        g.setMuted(true);
        assertFalse(f.matches(g));
        assertFalse(f.matches(chat("p", "private")));
    }

    @Test public void pickedChatIsAlwaysThereUnlessArchived() {
        ChatFolders.Folder f = new ChatFolders.Folder();
        f.chats.add("p");
        f.unreadOnly = true;
        Chat p = chat("p", "private");
        p.setMuted(true);
        assertTrue(f.matches(p));
        p.setArchived(true);
        assertFalse(f.matches(p));
    }

    @Test public void brokenDataIsEmptyNotCrash() {
        assertTrue(ChatFolders.parse(null).folders.isEmpty());
        assertTrue(ChatFolders.parse("{oops").folders.isEmpty());
        ChatFolders.Data d = ChatFolders.parse("{\"at\":5,\"folders\":[null,{\"id\":\"1\"},{\"id\":\"2\",\"name\":\"Робота\"}]}");
        assertEquals(5, d.at);
        assertEquals(1, d.folders.size());
        assertNotNull(d.folders.get(0).chats);
        assertFalse(d.folders.get(0).matches(chat("x", "group")));
    }

    @Test public void newerSetWins() {
        assertTrue(ChatFolders.serverWins(1, 2));
        assertFalse(ChatFolders.serverWins(2, 2));
        assertFalse(ChatFolders.serverWins(3, 2));
    }
}
