package com.linkup.linkupmobile;

import static org.junit.Assert.*;

import com.google.gson.JsonParser;
import com.linkup.linkupmobile.data.model.Poll;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.TreeSet;

public class PollTest {

    private static Poll.Result res(int voters, int... counts) {
        return new Poll.Result(counts, voters, Collections.emptySet(), false, null);
    }

    @Test public void roundTripKeepsEverything() {
        Poll p = Poll.parse(new Poll("Куди \"йдемо\"|?", Arrays.asList("Кіно <3", "Парк & кава"), true, false).encode());
        assertNotNull(p);
        assertEquals("Куди \"йдемо\"|?", p.question);
        assertEquals(Arrays.asList("Кіно <3", "Парк & кава"), p.options);
        assertTrue(p.multi);
        assertFalse(p.anonymous);
    }

    @Test public void brokenIsNotAPoll() {
        for (String s : new String[]{null, "привіт", "POLL:", "POLL:{}", "POLL:{\"q\":\"a\",\"o\":[\"1\"]}", "POLL:[1]", "POLL:{\"q\":\" \",\"o\":[\"1\",\"2\"]}"})
            assertNull(String.valueOf(s), Poll.parse(s));
    }

    @Test public void singleChoicePercentsSumTo100() {
        assertArrayEquals(new int[]{34, 33, 33}, res(3, 1, 1, 1).percents(false));
        assertArrayEquals(new int[]{67, 33}, res(3, 2, 1).percents(false));
        int sum = 0;
        for (int x : res(7, 1, 2, 3, 1, 0).percents(false)) sum += x;
        assertEquals(100, sum);
        assertArrayEquals(new int[]{0, 0}, res(0, 0, 0).percents(false));
    }

    @Test public void multiPercentsAreShareOfPeople() {
        assertArrayEquals(new int[]{100, 50}, res(2, 2, 1).percents(true));
    }

    @Test public void changingAndRemovingMyVote() {
        Poll.Result r = res(2, 2, 0).withMine(new TreeSet<>(Collections.singleton(1)));
        assertArrayEquals(new int[]{2, 1}, r.counts);
        assertEquals(3, r.voters);
        r = r.withMine(new TreeSet<>(Collections.singleton(0)));
        assertArrayEquals(new int[]{3, 0}, r.counts);
        assertEquals(3, r.voters);
        r = r.withMine(Collections.emptySet());
        assertArrayEquals(new int[]{2, 0}, r.counts);
        assertEquals(2, r.voters);
        assertFalse(r.voted());
    }

    @Test public void serverAnswerIsReadSafely() {
        Poll.Result r = Poll.Result.parse(JsonParser.parseString(
                "{\"counts\":[1,2,9],\"voters\":3,\"mine\":[1,7],\"closed\":true,\"who\":[[\"Аня\"],[\"Ігор\",null]]}").getAsJsonObject(), 2);
        assertArrayEquals(new int[]{1, 2}, r.counts);
        assertEquals(Collections.singleton(1), r.mine);
        assertTrue(r.closed);
        assertEquals(Collections.singletonList("Ігор"), r.who.get(1));
    }

    @Test public void optionsAreCleaned() {
        assertEquals(Arrays.asList("так", "ні або так"), Poll.cleanOptions(Arrays.asList(" так ", "", null, "так", "ні  або так")));
    }
}
