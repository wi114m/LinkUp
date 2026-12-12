package edu.linkup.utils;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Нормалізація й фрагменти пошуку. Ті самі випадки перевіряє сервер
 * ({@code supabase/functions/_shared/search_test.ts}) — реалізації мають збігатися.
 */
class SearchTextTest {

    private static String marked(SearchText.Snippet s, int i) {
        int[] h = s.hits().get(i);
        return s.text().substring(h[0], h[1]);
    }

    private static int[][] arr(List<int[]> l) { return l.toArray(new int[0][]); }

    @Test
    void foldKeepsLengthAndFoldsCaseYoApostrophesSpaces() {
        for (String s : List.of("Привіт, СВІТ", "Об’єкт", "ЁЛКА", "İstanbul 😀 Straße", "a\tb\nc d")) {
            assertEquals(s.length(), SearchText.fold(s).length(), s);
        }
        assertEquals("об'єкт об'єкт", SearchText.fold("Об’єкт ОБʼЄКТ"));
        assertEquals("еж", SearchText.fold("ЁЖ"));
        assertEquals("a b c d", SearchText.fold("a\tb\nc d"));
        assertEquals("", SearchText.fold(null));
    }

    @Test
    void foldQueryCollapsesSpaces() {
        assertEquals("зустріч завтра", SearchText.foldQuery("  Зустріч   ЗАВТРА "));
    }

    @Test
    void findHitsCaseInsensitiveAllNonOverlapping() {
        assertArrayEquals(new int[][]{{7, 14}, {16, 23}},
                arr(SearchText.findHits("Завтра зустріч. ЗУСТРІЧ о 10", SearchText.foldQuery("Зустріч"))));
        assertArrayEquals(new int[][]{{0, 2}, {2, 4}}, arr(SearchText.findHits("аааа", "аа")));
        assertArrayEquals(new int[][]{{0, 5}}, arr(SearchText.findHits("м'ясо", SearchText.foldQuery("М’ясо"))));
        assertArrayEquals(new int[][]{{0, 9}}, arr(SearchText.findHits("рядок\tтаб", SearchText.foldQuery("рядок таб"))));
        assertTrue(SearchText.findHits("нічого", "море").isEmpty());
        assertTrue(SearchText.findHits("море", "").isEmpty());
    }

    @Test
    void snippetHighlightsWordKeepsContextAndCutsOnSpaces() {
        String text = "Ну я тут подумала, і думаю, що найкраще поїхати на Море в серпні, поки ще тепло і не так багато людей, "
                + "а у вересні вже холодно, та й квитки на потяг до Одеси тоді дорожчають";
        SearchText.Snippet s = SearchText.snippet(text, SearchText.findHits(text, SearchText.foldQuery("море")));
        assertEquals("Море", marked(s, 0));
        assertTrue(s.text().startsWith("…") && s.text().endsWith("…"), s.text());
        assertTrue(s.hits().get(0)[0] > 20, "контекст перед словом: " + s.text());
        String body = s.text().substring(1, s.text().length() - 1);
        int at = text.indexOf(body);
        assertTrue(at > 0, "фрагмент — суцільний шматок тексту");
        assertEquals(' ', text.charAt(at - 1), "початок не рве слово");
        assertEquals(' ', text.charAt(at + body.length()), "кінець не рве слово");
    }

    @Test
    void snippetShortTextManyHitsAndEmoji() {
        SearchText.Snippet shortOne = SearchText.snippet("Купи хліб", SearchText.findHits("Купи хліб", "хліб"));
        assertEquals("Купи хліб", shortOne.text());
        assertArrayEquals(new int[][]{{5, 9}}, arr(shortOne.hits()));

        String three = "море, море і ще раз море";
        assertEquals(3, SearchText.snippet(three, SearchText.findHits(three, "море")).hits().size());

        String emo = "😀".repeat(30) + " слово " + "😀".repeat(60);
        SearchText.Snippet se = SearchText.snippet(emo, SearchText.findHits(emo, "слово"));
        assertEquals("слово", marked(se, 0));
        String t = se.text();
        assertFalse(Character.isLowSurrogate(t.charAt(t.startsWith("…") ? 1 : 0)), "початок розрізав емодзі");
        assertFalse(Character.isHighSurrogate(t.charAt(t.length() - (t.endsWith("…") ? 2 : 1))), "кінець розрізав емодзі");
    }

    @Test
    void searchableSkipsMediaPayloadButKeepsCaptionsAndText() {
        assertEquals("Привіт", SearchText.searchable("Привіт"));
        assertNull(SearchText.searchable("VOICE:https://res.cloudinary.com/x/море.wav|3000|abc"));
        assertNull(SearchText.searchable("IMAGE:https://res.cloudinary.com/x/море.jpg|море.jpg|"));
        assertNull(SearchText.searchable("STICKER:https://x/море.webp"));
        assertNull(SearchText.searchable("E2E:abcdef"));
        assertNull(SearchText.searchable(null));
        assertNull(SearchText.searchable("   "));
        String withCaption = MediaContent.build(false, "https://res.cloudinary.com/x/a.jpg", "a.jpg", "Ми на морі", "");
        assertEquals("Ми на морі", SearchText.searchable(withCaption));
        assertEquals("Відкрита капсула", SearchText.searchable("CAPSULE_OPEN:2026-12-01T00:00:00Z|Відкрита капсула"));
        assertNull(SearchText.searchable("CAPSULE:2027-01-01T00:00:00Z"));
        // звичайний текст із двокрапкою — не службовий префікс
        assertEquals("Нагадування: море", SearchText.searchable("Нагадування: море"));
    }
}
