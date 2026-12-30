package com.linkup.linkupmobile;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.linkup.linkupmobile.utils.Spoiler;

import org.junit.Test;

public class SpoilerTest {

    @Test
    public void parsesRangesWithoutMarkers() {
        Spoiler.Parsed p = Spoiler.parse("Кінець: ||він виживе|| і ||все||.");
        assertEquals("Кінець: він виживе і все.", p.text);
        assertEquals(2, p.ranges.size());
        assertArrayEquals(new int[]{8, 18}, p.ranges.get(0));
        assertEquals("все", p.text.substring(p.ranges.get(1)[0], p.ranges.get(1)[1]));
    }

    @Test
    public void multilineAndEmpty() {
        assertEquals("a\nb", Spoiler.parse("||a\nb||").text);
        assertFalse(Spoiler.has("||||"));
        assertEquals("||  ||", Spoiler.parse("||  ||").text); // порожній — лишаємо як є
        assertFalse(Spoiler.has("a | b || c"));
    }

    @Test
    public void maskHidesContentForPreviews() {
        assertEquals("Хто вбивця? ▒▒▒", Spoiler.mask("Хто вбивця? ||дворецький||"));
        assertEquals("звичайний текст", Spoiler.mask("звичайний текст"));
        assertTrue(Spoiler.has(Spoiler.wrap("x")));
    }
}
