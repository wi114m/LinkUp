package com.linkup.linkupmobile;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.linkup.linkupmobile.utils.OutboxQueue;
import com.linkup.linkupmobile.utils.OutboxQueue.Item;
import com.linkup.linkupmobile.utils.OutboxQueue.State;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class OutboxQueueTest {

    private static final String ME = "me";
    private long seq;

    private Item item(String chat, String text) {
        return new Item(ME, chat, null, text, null, ++seq, 1000L * seq);
    }

    private static List<String> texts(List<Item> l) {
        List<String> out = new ArrayList<>();
        for (Item i : l) out.add(i.text);
        return out;
    }

    @Test
    public void eachChatSendsOnlyItsOldestFirst() {
        Item a1 = item("A", "a1"), b1 = item("B", "b1"), a2 = item("A", "a2"), b2 = item("B", "b2");
        // перемішаний порядок у файлі не важить — важить порядок написання
        List<Item> q = Arrays.asList(a2, b2, a1, b1);
        assertEquals(Arrays.asList("a1", "b1"), texts(OutboxQueue.ready(q, ME, 0)));
    }

    @Test
    public void inFlightOrPausedHeadHoldsItsChat() {
        Item a1 = item("A", "a1"), a2 = item("A", "a2"), b1 = item("B", "b1");
        OutboxQueue.markSending(a1);
        assertEquals(Arrays.asList("b1"), texts(OutboxQueue.ready(Arrays.asList(a1, a2, b1), ME, 0)));
        a1.state = State.QUEUED;
        a1.nextAttemptAt = 5000;
        assertEquals(Arrays.asList("b1"), texts(OutboxQueue.ready(Arrays.asList(a1, a2, b1), ME, 4999)));
        assertEquals(Arrays.asList("a1", "b1"), texts(OutboxQueue.ready(Arrays.asList(a1, a2, b1), ME, 5000)));
    }

    @Test
    public void failedDoesNotBlockTheRestOfTheChat() {
        Item a1 = item("A", "a1"), a2 = item("A", "a2");
        a1.state = State.FAILED;
        assertEquals(Arrays.asList("a2"), texts(OutboxQueue.ready(Arrays.asList(a1, a2), ME, 0)));
    }

    @Test
    public void otherAccountsItemsAreNotSent() {
        Item mine = item("A", "mine");
        Item other = new Item("someone", "A", null, "other", null, 99, 0);
        assertEquals(Arrays.asList("mine"), texts(OutboxQueue.ready(Arrays.asList(other, mine), ME, 0)));
        assertTrue(OutboxQueue.ready(Arrays.asList(mine), null, 0).isEmpty());
    }

    @Test
    public void offlineIsNotAnAttempt() {
        Item a = item("A", "a");
        for (int k = 0; k < 20; k++) OutboxQueue.onFailure(a, OutboxQueue.STATUS_NETWORK, "offline", true, 0);
        assertEquals(State.QUEUED, a.state);
        assertEquals(0, a.attempts);
        assertEquals(0, a.nextAttemptAt);
    }

    @Test
    public void networkErrorsRetryWithGrowingPauseThenFail() {
        Item a = item("A", "a");
        OutboxQueue.onFailure(a, OutboxQueue.STATUS_NETWORK, "timeout", false, 10_000);
        assertEquals(State.QUEUED, a.state);
        assertEquals(10_000 + 2_000, a.nextAttemptAt);
        OutboxQueue.onFailure(a, 503, "busy", false, 20_000);
        assertEquals(20_000 + 4_000, a.nextAttemptAt);
        for (int k = a.attempts; k < OutboxQueue.MAX_ATTEMPTS; k++) OutboxQueue.onFailure(a, 500, "x", false, 0);
        assertEquals(State.FAILED, a.state);
        assertEquals("x", a.error);
    }

    @Test
    public void permanentServerErrorFailsAtOnce() {
        Item a = item("A", "a");
        OutboxQueue.onFailure(a, 403, "You are blocked by this user", false, 0);
        assertEquals(State.FAILED, a.state);
        assertFalse(OutboxQueue.retryable(400));
        assertTrue(OutboxQueue.retryable(429));
        assertTrue(OutboxQueue.retryable(502));
    }

    @Test
    public void backoffIsCappedAtAMinute() {
        assertEquals(2_000, OutboxQueue.backoffMs(1));
        assertEquals(60_000, OutboxQueue.backoffMs(10));
    }

    @Test
    public void retryResetsAndKeepsClientIdSoServerCanDedupe() {
        Item a = item("A", "a");
        String id = a.clientId;
        for (int k = 0; k < OutboxQueue.MAX_ATTEMPTS; k++) OutboxQueue.onFailure(a, 500, "x", false, 0);
        OutboxQueue.retry(a);
        assertEquals(State.QUEUED, a.state);
        assertEquals(0, a.attempts);
        assertNull(a.error);
        assertEquals(id, a.clientId);
        assertNotEquals(id, item("A", "b").clientId);
    }

    @Test
    public void inFlightBeforeRestartIsQueuedAgain() {
        Item a = item("A", "a");
        OutboxQueue.markSending(a);
        OutboxQueue.recoverAfterRestart(Arrays.asList(a));
        assertEquals(State.QUEUED, a.state);
    }

    @Test
    public void newPrivateChatGetsItsIdForAllWaitingMessages() {
        Item p1 = new Item(ME, null, "bob", "hi", null, 1, 0);
        Item p2 = new Item(ME, null, "bob", "there", null, 2, 0);
        List<Item> q = Arrays.asList(p1, p2);
        assertEquals(Arrays.asList("hi"), texts(OutboxQueue.ready(q, ME, 0))); // одна черга «чату з bob»
        assertEquals(2, OutboxQueue.forChat(q, ME, null, "bob").size());
        OutboxQueue.assignChat(q, "bob", "C1");
        assertEquals(Arrays.asList("hi", "there"), texts(OutboxQueue.forChat(q, ME, "C1", null)));
    }

    @Test
    public void forChatIsInWritingOrder() {
        Item a1 = item("A", "1"), b = item("B", "x"), a2 = item("A", "2");
        assertEquals(Arrays.asList("1", "2"), texts(OutboxQueue.forChat(Arrays.asList(a2, b, a1), ME, "A", null)));
    }

    @Test
    public void nextWakeIsTheEarliestPause() {
        Item a = item("A", "a"), b = item("B", "b");
        a.nextAttemptAt = 9000;
        b.nextAttemptAt = 7000;
        assertEquals(7000, OutboxQueue.nextWakeAt(Arrays.asList(a, b), ME));
        assertEquals(0, OutboxQueue.nextWakeAt(new ArrayList<Item>(), ME));
    }

    @Test
    public void newMessageIsReadyAtOnce() {
        Item a1 = new Item(ME, "A", null, "a1", null, 1, 10_000);
        assertEquals(Arrays.asList("a1"), texts(OutboxQueue.ready(Arrays.asList(a1), ME, 10_000)));
    }

    @Test
    public void onlyFlyingMessageMayStillReachTheServerAfterRemoval() {
        Item a = item("A", "a");
        assertFalse(OutboxQueue.inFlight(a));
        OutboxQueue.markSending(a);
        assertTrue(OutboxQueue.inFlight(a));
        OutboxQueue.onFailure(a, 500, "x", false, 0);
        assertFalse(OutboxQueue.inFlight(a));
        assertFalse(OutboxQueue.inFlight(null));
    }

    @Test
    public void withdrawTreats403AsGoneOnlyOnRepeat() {
        assertFalse(OutboxQueue.alreadyGone(403, 1));
        assertTrue(OutboxQueue.alreadyGone(403, 2));
        assertFalse(OutboxQueue.alreadyGone(500, 2));
    }

    @Test
    public void tempIdRoundTrip() {
        assertEquals("abc", OutboxQueue.clientIdOf(OutboxQueue.tempId("abc")));
        assertNull(OutboxQueue.clientIdOf("temp_123"));
        assertNull(OutboxQueue.clientIdOf(null));
    }

    @Test
    public void survivesSaveAndLoad() {
        Item a = item("A", "привіт");
        OutboxQueue.onFailure(a, 500, "x", false, 100);
        Gson g = new Gson();
        Item back = g.fromJson(g.toJson(a), Item.class);
        assertEquals(a.clientId, back.clientId);
        assertEquals("привіт", back.text);
        assertEquals(State.QUEUED, back.state);
        assertEquals(1, back.attempts);
        assertEquals(a.nextAttemptAt, back.nextAttemptAt);
    }

    // ── параметри відправки (відповідь на кілька повідомлень через чергу) ──

    private static Map<String, Object> params(Item i) {
        Object[] kv = OutboxQueue.sendParams(i);
        assertEquals(0, kv.length % 2);
        Map<String, Object> m = new HashMap<>();
        for (int k = 0; k < kv.length; k += 2) m.put((String) kv[k], kv[k + 1]);
        return m;
    }

    @Test
    public void sendParamsCarryClientIdAndSingleReply() {
        Item i = item("A", "hi");
        i.replyToId = "11111111-1111-1111-1111-111111111111";
        Map<String, Object> p = params(i);
        assertEquals("A", p.get("chatId"));
        assertEquals("hi", p.get("content"));
        assertEquals(i.clientId, p.get("clientId"));
        assertEquals(i.replyToId, p.get("replyToMessageId"));
        assertFalse(p.containsKey("replyToMessageIds"));
    }

    @Test
    public void sendParamsCarryMultiReplyInOrder() {
        Item i = item("A", "Тест");
        i.replyToId = "a";
        i.replyToIds = Arrays.asList("a", "b", "c");
        Object ids = params(i).get("replyToMessageIds");
        assertTrue(ids instanceof JsonArray);
        assertEquals("[\"a\",\"b\",\"c\"]", ids.toString());
    }

    @Test
    public void sendParamsDropTempQuotes() {
        Item i = item("A", "x");
        i.replyToId = "temp_1";
        i.replyToIds = Arrays.asList("temp_1", "b");
        Map<String, Object> p = params(i);
        assertNull(p.get("replyToMessageId"));
        assertFalse(p.containsKey("replyToMessageIds")); // справжня лишилась одна — це не відповідь на кілька
    }

    @Test
    public void multiReplySurvivesRestart() {
        Item i = item("A", "x");
        i.replyToIds = Arrays.asList("a", "b");
        Gson g = new Gson();
        Item back = g.fromJson(g.toJson(i), Item.class);
        assertEquals(Arrays.asList("a", "b"), back.replyToIds);
    }
}
