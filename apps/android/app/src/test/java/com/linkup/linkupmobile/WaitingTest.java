package com.linkup.linkupmobile;

import com.linkup.linkupmobile.utils.Waiting;
import com.linkup.linkupmobile.utils.Waiting.Item;
import com.linkup.linkupmobile.utils.Waiting.Kind;
import com.linkup.linkupmobile.utils.Waiting.Msg;
import org.junit.Test;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.Assert.*;

public class WaitingTest {

    private static final String ME = "me";
    private static final Instant NOW = Instant.parse("2026-12-12T12:00:00Z");
    private static final List<String> HANDLES = Arrays.asList("@sasha_k", "Саша");

    private static Msg m(String id, String sender, String text, int minutesAgo) {
        return new Msg(id, sender, sender, text, NOW.minusSeconds(minutesAgo * 60L), null);
    }

    private static Msg reply(String id, String sender, String text, int minutesAgo, String to) {
        return new Msg(id, sender, sender, text, NOW.minusSeconds(minutesAgo * 60L), to);
    }

    private static EnumSet<Kind> k(String text) { return Waiting.classify(text, HANDLES); }

    @Test
    public void questions() {
        assertTrue(k("Ти будеш завтра на парі?").contains(Kind.QUESTION));
        assertTrue(k("коли здаємо лабу").contains(Kind.QUESTION));
        assertTrue(k("Чи є в тебе конспект").contains(Kind.QUESTION));
        assertTrue(k("where are you").contains(Kind.QUESTION));
        assertFalse(k("Окей, дякую").contains(Kind.QUESTION));
        assertFalse(k("Я вдома").contains(Kind.QUESTION));
    }

    @Test
    public void requests() {
        assertTrue(k("Скинь, будь ласка, фото дошки").contains(Kind.REQUEST));
        assertTrue(k("можеш глянути мій код").contains(Kind.REQUEST));
        assertTrue(k("Please send me the file").contains(Kind.REQUEST));
        assertTrue(k("дай знати, як дійдеш").contains(Kind.REQUEST));
        assertFalse(k("Сьогодні гарна погода").contains(Kind.REQUEST));
    }

    @Test
    public void deadlines() {
        assertTrue(k("Треба здати до п'ятниці").contains(Kind.DEADLINE));
        assertTrue(k("дедлайн завтра").contains(Kind.DEADLINE));
        assertTrue(k("Скинь до 18:00").contains(Kind.DEADLINE));
        assertTrue(k("це терміново").contains(Kind.DEADLINE));
        assertTrue(k("до 15 грудня треба курсову").contains(Kind.DEADLINE));
        assertTrue(k("need it by tomorrow").contains(Kind.DEADLINE));
        assertFalse(k("Було до біса смішно").contains(Kind.DEADLINE));
    }

    @Test
    public void mentions() {
        assertTrue(k("@sasha_k глянь сюди").contains(Kind.MENTION));
        assertTrue(k("Саша, ти з нами?").contains(Kind.MENTION));
        assertFalse(k("Сашко прийде пізніше").contains(Kind.MENTION));     // інше слово, не «Саша»
        assertFalse(Waiting.classify("Саша, ти з нами?", null).contains(Kind.MENTION));
    }

    @Test
    public void mediaAndServiceMessagesAreIgnored() {
        assertTrue(k("VOICE:https://x/y.wav|3").isEmpty());
        assertTrue(k("IMAGE:https://x/y.jpg").isEmpty());
        assertTrue(k("CALL:missed").isEmpty());
        assertTrue(k("").isEmpty());
        assertTrue(k(null).isEmpty());
    }

    @Test
    public void privateChat_waitsUntilIReply() {
        List<Msg> msgs = Arrays.asList(
                m("1", "ola", "Привіт!", 50),
                m("2", "ola", "Скинеш конспект?", 40),
                m("3", "ola", "І коли пара?", 30));
        Item it = Waiting.forChat("c1", false, msgs, ME, HANDLES, NOW, null);
        assertNotNull(it);
        assertEquals("3", it.msg.id);
        assertEquals(2, it.count);
        assertTrue(it.kinds.contains(Kind.REQUEST));
        assertTrue(it.kinds.contains(Kind.QUESTION));

        // Я відповів — рядок зникає
        List<Msg> answered = new ArrayList<>(msgs);
        answered.add(m("4", ME, "Ось, тримай", 10));
        assertNull(Waiting.forChat("c1", false, answered, ME, HANDLES, NOW, null));

        // Після моєї відповіді — нове питання: знову чекає, але лише воно
        answered.add(m("5", "ola", "А друга частина де?", 5));
        Item again = Waiting.forChat("c1", false, answered, ME, HANDLES, NOW, null);
        assertNotNull(again);
        assertEquals("5", again.msg.id);
        assertEquals(1, again.count);
    }

    @Test
    public void oldMessagesAndChitchatDoNotWait() {
        assertNull(Waiting.forChat("c1", false, Collections.singletonList(m("1", "ola", "Скинеш конспект?", 8 * 24 * 60)), ME, HANDLES, NOW, null));
        assertNull(Waiting.forChat("c1", false, Collections.singletonList(m("1", "ola", "Хаха, класно", 5)), ME, HANDLES, NOW, null));
    }

    @Test
    public void group_onlyMentionsOrRepliesToMe() {
        List<Msg> msgs = Arrays.asList(
                m("1", ME, "Я зроблю презентацію", 60),
                m("2", "ivan", "Хто йде в їдальню?", 50),               // питання всім — не до мене
                reply("3", "ola", "А слайди будуть до вечора?", 40, "1"), // відповідь на моє
                m("4", "ivan", "@sasha_k глянь чат групи", 30));
        Item it = Waiting.forChat("g1", true, msgs, ME, HANDLES, NOW, null);
        assertNotNull(it);
        assertEquals("4", it.msg.id);
        assertEquals(2, it.count);
        assertTrue(it.kinds.contains(Kind.MENTION));
        assertTrue(it.kinds.contains(Kind.DEADLINE));
        assertEquals(Kind.DEADLINE, it.main());

        assertNull(Waiting.forChat("g1", true, Collections.singletonList(m("2", "ivan", "Хто йде в їдальню?", 50)), ME, HANDLES, NOW, null));
    }

    @Test
    public void dismissedHidesItAndEverythingBefore() {
        List<Msg> msgs = Arrays.asList(m("1", "ola", "Скинеш конспект?", 40), m("2", "ola", "Коли пара?", 30));
        assertNull(Waiting.forChat("c1", false, msgs, ME, HANDLES, NOW, new HashSet<>(Collections.singletonList("2"))));
        Item only2 = Waiting.forChat("c1", false, msgs, ME, HANDLES, NOW, new HashSet<>(Collections.singletonList("1")));
        assertNotNull(only2);
        assertEquals(1, only2.count);
    }

    @Test
    public void sortPutsDeadlinesFirstThenNewest() {
        Item a = Waiting.forChat("a", false, Collections.singletonList(m("a1", "x", "Коли пара?", 5)), ME, HANDLES, NOW, null);
        Item b = Waiting.forChat("b", false, Collections.singletonList(m("b1", "y", "Здати до п'ятниці", 50)), ME, HANDLES, NOW, null);
        Item c = Waiting.forChat("c", false, Collections.singletonList(m("c1", "z", "Де ти?", 1)), ME, HANDLES, NOW, null);
        List<Item> s = Waiting.sort(Arrays.asList(a, null, b, c));
        assertEquals(Arrays.asList("b", "c", "a"), Arrays.asList(s.get(0).chatId, s.get(1).chatId, s.get(2).chatId));
    }

    /** Android (ICU) не підтримує ці прапорці: Pattern.compile там кидає виняток і застосунок падає при запуску. */
    @Test
    public void patternsUseOnlyFlagsAndroidSupports() throws Exception {
        int found = 0;
        for (Field f : Waiting.class.getDeclaredFields()) {
            if (f.getType() != Pattern.class) continue;
            f.setAccessible(true);
            Pattern p = (Pattern) f.get(null);
            assertEquals(f.getName(), 0, p.flags() & (Pattern.UNICODE_CHARACTER_CLASS | Pattern.CANON_EQ));
            assertFalse(f.getName() + ": \\b/\\w латинські на JVM", p.pattern().contains("\\b") || p.pattern().contains("\\w"));
            found++;
        }
        assertTrue(found >= 4);
    }
}
