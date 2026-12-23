package edu.linkup.utils;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

import static edu.linkup.utils.ServiceContent.Kind;
import static edu.linkup.utils.ServiceContent.kind;
import static org.junit.jupiter.api.Assertions.*;

class ServiceContentTest {

    private static final String POLL = "POLL:{\"q\":\"Коли?\",\"o\":[\"Сьогодні\",\"Завтра\"],\"m\":true}";

    @Test void knownFormats() {
        assertEquals(Kind.POLL, kind(POLL));
        assertEquals(Kind.CAPSULE, kind("CAPSULE:2027-01-01T10:00:00.000Z"));
        assertEquals(Kind.CAPSULE_OPEN, kind("CAPSULE_OPEN:2026-01-01T10:00:00.000Z|привіт | світ"));
        assertEquals(Kind.AUTO_DELETE, kind("AUTO_DELETE:86400"));
        assertEquals(Kind.MESH, kind("MESH:AbC+/="));
        assertEquals(Kind.E2E, kind("E2E:v1.AbC"));
    }

    @Test void unknownFormatsAreNotShownRaw() {
        assertEquals(Kind.UNKNOWN, kind("LOCATION:50.45|30.52|Київ"));
        assertEquals(Kind.UNKNOWN, kind("GAME:{\"id\":1}"));
        assertEquals(Kind.UNKNOWN, kind("GROUP_CALL:4f1c"));
    }

    @Test void humanTextStaysText() {
        for (String s : new String[]{"TODO: купити хліб", "FYI:завтра о 9", "УВАГА: тест", "HTTPS://EXAMPLE.COM", "NOTE:так | ні",
                "POLL: хто за?", "MESH: сітка", "CAPSULE:кава", "Привіт", "", "12:30", "LINK:https://example.com/a?b=1"})
            assertNull(kind(s), s);
        assertNull(kind(null));
    }

    @Test void otherModulesKeepTheirFormats() {
        for (String s : new String[]{"IMAGE:https://a/b.jpg|b.jpg", "VOICE:https://a/v.wav|1200|123", "CALL:audio|ended|10",
                "CONTACT:1|a|b|c|d", "SECRET_TTL:60", "STICKER:URL:https://a/s.png", SecretVault.LOCKED})
            assertNull(kind(s), s);
    }

    @Test void pollIsParsedLikeOnAndroid() {
        ServiceContent.Poll p = ServiceContent.poll(POLL);
        assertEquals("Коли?", p.question());
        assertEquals(2, p.options().size());
        assertTrue(p.multi());
        assertFalse(p.anonymous());
        assertNull(ServiceContent.poll("POLL:{\"q\":\"a\",\"o\":[\"одна\"]}"));
        assertEquals("📊 Коли?", ServiceContent.preview(POLL));
        assertEquals("Коли?\n• Сьогодні\n• Завтра", ServiceContent.plainText(POLL));
    }

    @Test void capsuleKeepsBarsInText() {
        String open = "CAPSULE_OPEN:2026-01-01T10:00:00Z|а | б";
        assertEquals("а | б", ServiceContent.capsuleText(open));
        assertTrue(ServiceContent.capsuleOpened("CAPSULE:2026-01-01T10:00:00Z", open));
        assertFalse(ServiceContent.hasText("CAPSULE:2026-01-01T10:00:00Z"));
    }

    @Test void searchSeesPollButNotServicePayload() {
        assertTrue(SearchText.searchable(POLL).contains("Завтра"));
        assertNull(SearchText.searchable("GROUP_CALL:4f1c"));
        assertNull(SearchText.searchable("AUTO_DELETE:86400"));
    }

    @Test void everyLanguageHasTheSameKeys() throws Exception {
        Set<String> uk = keys("uk");
        assertEquals(16, uk.size());
        for (String l : new String[]{"en", "de", "es", "fr", "it", "pt"}) assertEquals(uk, keys(l), l);
    }

    private static Set<String> keys(String lang) throws Exception {
        Properties p = new Properties();
        try (InputStream in = ServiceContentTest.class.getResourceAsStream("/bundles/messages_" + lang + ".properties")) { p.load(in); }
        return p.stringPropertyNames().stream().filter(k -> k.startsWith("svc.")).collect(Collectors.toSet());
    }
}
