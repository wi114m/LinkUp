package com.linkup.linkupmobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonObject;
import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.utils.ChatExport;

import org.junit.Test;

import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;

public class ChatExportTest {

    private static Message m(String id, String sender, String name, String raw, String iso) {
        Message x = new Message(id, sender, raw, "", name, null, null);
        x.setRaw(raw);
        x.setCreatedAt(iso);
        return x;
    }

    private final List<Message> chat = Arrays.asList(
            m("1", "a", "Оля", "Привіт", "2026-12-12T21:30:00Z"),
            m("2", "b", "Тарас", "IMAGE:https://cdn/x.jpg|x.jpg", "2026-12-13T08:05:00Z"),
            m("temp_3", "b", "Тарас", "ще летить", "2026-12-13T08:06:00Z"));

    @Test
    public void safeFileName() {
        assertEquals("LinkUp_Мій_чат_2026-12-13.txt", ChatExport.fileName("Мій  чат", "2026-12-13", "txt"));
        assertEquals("LinkUp_ab_2026-12-13.json", ChatExport.fileName("a/b:", "2026-12-13", "json"));
        assertEquals("LinkUp_chat_2026-12-13.txt", ChatExport.fileName(null, "2026-12-13", "txt"));
    }

    @Test
    public void textGroupsByLocalDayAndSkipsTemps() {
        String t = ChatExport.text("Друзі", chat, id -> null, ZoneId.of("Europe/Kyiv"));
        assertTrue(t.contains("—— 12.12.2026 ——\n[23:30] Оля: Привіт"));
        assertTrue(t.contains("—— 13.12.2026 ——\n[10:05] Тарас: "));
        assertTrue(t.contains("https://cdn/x.jpg"));
        assertFalse(t.contains("ще летить"));
    }

    @Test
    public void namesComeFromLookupFirst() {
        String t = ChatExport.text("x", chat.subList(0, 1), id -> "a".equals(id) ? "Ольга К." : null, ZoneId.of("UTC"));
        assertTrue(t.contains("] Ольга К.: Привіт"));
    }

    @Test
    public void jsonKeepsRawContent() {
        JsonObject o = ChatExport.json("c1", "Друзі", "2026-12-13T10:00:00Z", chat);
        assertEquals(2, o.getAsJsonArray("messages").size());
        assertEquals("IMAGE:https://cdn/x.jpg|x.jpg",
                o.getAsJsonArray("messages").get(1).getAsJsonObject().get("content").getAsString());
        assertEquals("c1", o.getAsJsonObject("chat").get("id").getAsString());
    }
}
