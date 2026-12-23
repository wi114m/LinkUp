package edu.linkup.utils;

import edu.linkup.model.ChatHead;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Чиста логіка: налаштування із сервера, опитування, папки, історії, теми. */
class FeaturesTest {

    // ── налаштування із сервера ──

    @Test void remoteFlagsAndNumbers() {
        RemoteRules.Data d = RemoteRules.parse(Map.of("rev", "r1", "flags", Map.of("polls", false, "calls", "no"),
                "numbers", Map.of("undo_ms", 90_000)));
        assertFalse(d.on("polls"));
        assertTrue(d.on("calls"), "не булеве значення не вимикає");
        assertTrue(d.on("unknown"));
        assertEquals(15_000, d.num("undo_ms", 5000, 1000, 15_000));
        assertEquals(5, d.num("raw_image_mb", 5, 1, 10));
    }

    @Test void remoteTextsKeepPlaceholders() {
        assertTrue(RemoteRules.safeText("Голосів: {0}", "Votes: {0}"));
        assertFalse(RemoteRules.safeText("Голосів: {0}", "Votes"));
        assertFalse(RemoteRules.safeText("Так", " "));
    }

    @Test void remoteBanner() {
        RemoteRules.Banner b = RemoteRules.parse(Map.of("banner", Map.of("id", "b1", "text", Map.of("uk", "Роботи", "en", "Works"),
                "until", "2026-12-24T10:00:00Z"))).banner;
        assertEquals("Works", b.text("de"));
        assertTrue(b.active(Instant.parse("2026-12-24T09:00:00Z")));
        assertFalse(b.active(Instant.parse("2026-12-24T11:00:00Z")));
        assertNull(RemoteRules.parse(Map.of("banner", Map.of("id", "b1", "text", Map.of("uk", "x"), "until", "колись"))).banner);
    }

    // ── опитування ──

    @Test void pollEncodesAndReadsBack() {
        String c = Poll.encode(" Коли? ", List.of("Так", " так ", "", "Ні"), true, false);
        ServiceContent.Poll p = ServiceContent.poll(c);
        assertEquals("Коли?", p.question());
        assertEquals(List.of("Так", "Ні"), p.options());
        assertTrue(p.multi());
        assertFalse(p.anonymous());
        assertNull(Poll.encode("Коли?", List.of("Так", "ТАК"), false, false));
    }

    @Test void pollPercents() {
        Poll.Result r = Poll.Result.parse(Map.of("counts", List.of(1, 1, 1), "voters", 3, "mine", List.of(0, 9)), 3);
        assertEquals(Set.of(0), r.mine());
        int[] p = r.percents(false);
        assertEquals(100, p[0] + p[1] + p[2]);
        Poll.Result moved = r.withMine(Set.of(2));
        assertEquals(List.of(0, 1, 2), moved.counts());
        assertEquals(3, moved.voters());
        assertArrayEquals(new int[]{0, 33, 67}, moved.percents(true));
    }

    // ── папки ──

    private static ChatHead chat(String id, String type, int unread) {
        ChatHead c = new ChatHead(id, id, null, type);
        c.setUnreadCount(unread);
        return c;
    }

    @Test void folderMatching() {
        ChatFolders.Folder f = new ChatFolders.Folder();
        f.types.add("group");
        f.unreadOnly = true;
        f.chats.add("p1");
        assertTrue(f.matches(chat("p1", "private", 0)), "доданий вручну видно завжди");
        assertFalse(f.matches(chat("g1", "group", 0)));
        assertTrue(f.matches(chat("g1", "group", 2)));
        ChatHead marked = chat("g2", "group", 0);
        marked.setMarkedUnread(true);
        assertTrue(f.matches(marked));
        marked.setArchived(true);
        assertFalse(f.matches(marked));
        ChatHead muted = chat("g3", "group", 1);
        muted.setMutedUntil(java.time.LocalDateTime.now().plusHours(1));
        assertTrue(f.matches(muted));
        f.skipMuted = true;
        assertFalse(f.matches(muted));
    }

    @Test void folderJsonIsSharedWithPhone() {
        ChatFolders.Data d = ChatFolders.parse("{\"at\":5,\"new\":1,\"folders\":[{\"id\":\"a\",\"name\":\"Робота\",\"chats\":[\"c\"],"
                + "\"types\":[\"group\"],\"unread\":true,\"unmuted\":true},{\"id\":\"b\",\"name\":\" \"}]}");
        assertEquals(5, d.at);
        assertEquals(1, d.folders.size());
        assertTrue(d.folders.get(0).unreadOnly && d.folders.get(0).skipMuted);
        String json = ChatFolders.toJson(d);
        assertTrue(json.contains("\"unread\":true") && json.contains("\"unmuted\":true"), json);
        assertFalse(json.contains("unreadOnly") || json.contains("skipMuted"), json);
        assertEquals(0, ChatFolders.parse("сміття").folders.size());
    }

    // ── історії ──

    @Test void storiesFeed() {
        List<Stories.Author> a = Stories.parse(Map.of("users", List.of(
                Map.of("userId", "u", "name", "Анна", "stories", List.of(
                        Map.of("id", "1", "mediaUrl", "https://x/1.jpg", "mediaType", "image", "seen", true),
                        Map.of("id", "2", "mediaUrl", "https://x/2.mp4", "mediaType", "video", "createdAt", "2026-12-23T10:00:00Z"))),
                Map.of("userId", "e", "stories", List.of()))));
        assertEquals(1, a.size());
        assertEquals(1, a.get(0).firstUnseen());
        assertFalse(a.get(0).allSeen());
        assertTrue(a.get(0).stories().get(1).video);
    }

    @Test void storyAge() {
        OffsetDateTime t = OffsetDateTime.parse("2026-12-23T10:00:00Z");
        assertTrue(Stories.ago(t, t.plusMinutes(7)).contains("7"));
        assertTrue(Stories.ago(t, t.plusMinutes(185)).contains("3"));
        assertEquals("", Stories.ago(null, t));
    }

    // ── теми ──

    @Test void themeColors() {
        assertEquals(0xFFFFFFFF, ThemePack.color("#fff"));
        assertEquals(0x80102030, ThemePack.color("#80102030"));
        assertNull(ThemePack.color("red; -fx-x: 1"));
        assertEquals("моя-тема", ThemePack.slug(" ../Моя тема! "));
        assertEquals("#7F7F7F", ThemePack.css(ThemePack.mix(0xFF000000, 0xFFFEFEFE, 0.5)));
    }

    @Test void themeRejectsForeignFiles() {
        assertThrows(IOException.class, () -> ThemePack.parse("{\"name\":\"x\"}"));
        assertThrows(IOException.class, () -> ThemePack.parse("{\"lutheme\":2,\"colors\":{\"text\":\"#000\"}}"));
        assertThrows(IOException.class, () -> ThemePack.parse("{\"lutheme\":1,\"colors\":{\"text\":\"nope\"}}"));
        assertThrows(IOException.class, () -> ThemePack.parse("не json"));
    }

    @Test void builtInThemesAreReadable() {
        List<ThemePack> all = ThemePack.builtIn();
        assertEquals(ThemePack.BUILT_IN.size(), all.size());
        for (ThemePack t : all) {
            Design.Palette p = t.palette();
            assertTrue(contrast(p.ink(), p.bg()) >= 4.5, t.id + " текст у списку");
            assertTrue(contrast(p.secondary(), p.bg()) >= 3, t.id + " другорядний текст");
            assertTrue(contrast(t.bubbleInText(), p.bubbleIn()) >= 4.5, t.id + " чужа бульбашка");
            assertTrue(contrast("#FFFFFF", t.bubbleOut()) >= 4, t.id + " моя бульбашка");
        }
    }

    private static double contrast(String a, String b) { return ThemePack.contrast(ThemePack.color(a), ThemePack.color(b)); }
}
