package edu.linkup.utils;

import edu.linkup.model.OutboxItem;
import edu.linkup.model.OutboxItem.State;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ConnectException;
import java.net.http.HttpTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

class OutboxTest {

    /** Сервер у пам'яті: дублі за clientId відсіює, як справжній. */
    private static class Server implements Outbox.Transport {
        final List<String> texts = new CopyOnWriteArrayList<>();
        final List<String> clientIds = new CopyOnWriteArrayList<>();
        final List<String> deleted = new CopyOnWriteArrayList<>();
        final AtomicInteger calls = new AtomicInteger();
        volatile Exception fail;
        volatile boolean loseAnswer;
        volatile CountDownLatch hold;

        @Override public String send(OutboxItem i) throws Exception {
            calls.incrementAndGet();
            if (hold != null) hold.await(5, TimeUnit.SECONDS);
            if (fail != null) throw fail;
            synchronized (this) {
                if (!clientIds.contains(i.clientId)) { clientIds.add(i.clientId); texts.add(i.wire); }
            }
            if (loseAnswer) throw new HttpTimeoutException("lost");
            return "srv-" + i.clientId;
        }
        @Override public void delete(String id) { deleted.add(id); }
        @Override public String findDelivered(OutboxItem i, List<String> known) {
            return clientIds.contains(i.clientId) ? "srv-" + i.clientId : null;
        }
    }

    private static class Disk implements Outbox.Store {
        volatile List<OutboxItem> saved = new ArrayList<>();
        @Override public List<OutboxItem> load() { return new ArrayList<>(saved); }
        @Override public void save(ArrayList<OutboxItem> items) { saved = items; }
    }

    private final Server server = new Server();
    private final Disk disk = new Disk();
    private final Outbox outbox = start();

    private Outbox start() {
        Outbox o = new Outbox(server, disk);
        o.bindUser("me");
        return o;
    }

    private static void until(BooleanSupplier ok) throws Exception {
        long end = System.currentTimeMillis() + 5000;
        while (!ok.getAsBoolean()) {
            assertTrue(System.currentTimeMillis() < end, "не дочекались");
            Thread.sleep(10);
        }
    }

    @Test void keepsOrderInChat() throws Exception {
        for (int n = 0; n < 20; n++) outbox.submit("c1", "m" + n, null);
        until(() -> server.texts.size() == 20);
        for (int n = 0; n < 20; n++) assertEquals("m" + n, server.texts.get(n));
        until(() -> disk.saved.isEmpty());
    }

    @Test void waitsForNetworkWithoutSpendingAttempts() throws Exception {
        server.fail = new ConnectException("offline");
        OutboxItem i = outbox.submit("c1", "hi", null);
        for (int n = 0; n < 8; n++) {
            int before = server.calls.get();
            until(() -> i.state == State.QUEUED && !i.busy);
            outbox.networkBack();
            until(() -> server.calls.get() > before);
        }
        until(() -> !i.busy);
        assertNotEquals(State.FAILED, i.state);
        assertFalse(i.maybeDelivered);
        server.fail = null;
        outbox.networkBack();
        until(() -> server.texts.equals(List.of("hi")));
    }

    @Test void lostAnswerDoesNotDuplicate() throws Exception {
        server.loseAnswer = true;
        OutboxItem i = outbox.submit("c1", "once", null);
        until(() -> i.maybeDelivered && !i.busy);
        server.loseAnswer = false;
        outbox.networkBack();
        assertEquals("srv-" + i.clientId, outbox.whenSent(i.clientId).get(5, TimeUnit.SECONDS));
        assertEquals(1, server.texts.size());
    }

    @Test void refusedMessageFailsAndDoesNotBlockChat() throws Exception {
        server.fail = new EdgeFunctionClient.EdgeFunctionException(403, "blocked");
        OutboxItem bad = outbox.submit("c1", "bad", null);
        until(() -> bad.state == State.FAILED);
        server.fail = null;
        outbox.submit("c1", "next", null);
        until(() -> server.texts.contains("next"));
        outbox.retry(bad.clientId);
        until(() -> server.texts.contains("bad"));
    }

    @Test void survivesRestart() throws Exception {
        server.fail = new ConnectException("offline");
        OutboxItem i = outbox.submit("c1", "later", null);
        until(() -> i.waitingNetwork && !i.busy);
        outbox.bindUser(null);
        server.fail = null;
        assertEquals(1, disk.saved.size());
        start();
        until(() -> server.texts.equals(List.of("later")));
        assertEquals(i.clientId, server.clientIds.get(0));
    }

    @Test void undoOfWaitingNeverReachesServer() throws Exception {
        server.fail = new ConnectException("offline");
        OutboxItem i = outbox.submit("c1", "oops", null);
        until(() -> i.waitingNetwork && !i.busy);
        outbox.undo(i.clientId);
        server.fail = null;
        outbox.networkBack();
        Thread.sleep(150);
        assertTrue(server.texts.isEmpty());
        assertTrue(disk.saved.isEmpty());
    }

    @Test void undoOfSentAndInFlightDeletesOnServer() throws Exception {
        OutboxItem done = outbox.submit("c1", "sent", null);
        outbox.whenSent(done.clientId).get(5, TimeUnit.SECONDS);
        outbox.undo(done.clientId);
        until(() -> server.deleted.contains("srv-" + done.clientId));

        server.hold = new CountDownLatch(1);
        OutboxItem flying = outbox.submit("c1", "flying", null);
        until(() -> server.calls.get() == 2);
        outbox.undo(flying.clientId);
        server.hold.countDown();
        until(() -> server.deleted.contains("srv-" + flying.clientId));
        until(() -> disk.saved.isEmpty());
    }

    @Test void undoAfterLostAnswerFindsDeliveredMessage() throws Exception {
        server.loseAnswer = true;
        OutboxItem i = outbox.submit("c1", "lost", null);
        until(() -> i.maybeDelivered && !i.busy);
        outbox.undo(i.clientId);
        until(() -> server.deleted.equals(List.of("srv-" + i.clientId)));
        assertEquals(1, server.calls.get());
    }

    @Test void serverErrorsAreLimited() {
        OutboxItem i = new OutboxItem();
        i.state = State.SENDING;
        for (int n = 0; n < OutboxQueue.MAX_ATTEMPTS; n++) OutboxQueue.onFailure(i, new EdgeFunctionClient.EdgeFunctionException(503, "x"), 0);
        assertEquals(State.FAILED, i.state);
        assertTrue(OutboxQueue.maybeDelivered(new IOException("reset")));
        assertFalse(OutboxQueue.maybeDelivered(new IOException(new ConnectException("x"))));
    }
}
