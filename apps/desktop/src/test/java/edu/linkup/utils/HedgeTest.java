package edu.linkup.utils;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.ConnectException;
import java.net.http.HttpTimeoutException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class HedgeTest {

    private final AtomicInteger seconds = new AtomicInteger();
    private final AtomicInteger broken = new AtomicInteger();

    private String run(CompletableFuture<String> a, CompletableFuture<String> b) throws Exception {
        return Hedge.run(() -> a, () -> { seconds.incrementAndGet(); return b; }, 50, 300, broken::incrementAndGet);
    }

    @Test void fastAnswerNeedsNoSecondTry() throws Exception {
        assertEquals("a", run(CompletableFuture.completedFuture("a"), new CompletableFuture<>()));
        assertEquals(0, seconds.get());
    }

    @Test void silentConnectionIsReplaced() throws Exception {
        long t = System.nanoTime();
        assertEquals("b", run(new CompletableFuture<>(), CompletableFuture.completedFuture("b")));
        assertTrue(System.nanoTime() - t < 250_000_000L);
        assertEquals(1, broken.get());
    }

    @Test void resetConnectionIsReplacedAtOnce() throws Exception {
        assertEquals("b", run(CompletableFuture.failedFuture(new IOException("reset")), CompletableFuture.completedFuture("b")));
    }

    @Test void noNetworkFailsWithoutSecondTry() {
        assertThrows(ConnectException.class, () -> run(CompletableFuture.failedFuture(new ConnectException()), new CompletableFuture<>()));
        assertEquals(0, seconds.get());
    }

    @Test void secondFailureWaitsForSlowFirst() throws Exception {
        CompletableFuture<String> slow = new CompletableFuture<>();
        CompletableFuture.delayedExecutor(120, java.util.concurrent.TimeUnit.MILLISECONDS).execute(() -> slow.complete("a"));
        assertEquals("a", run(slow, CompletableFuture.failedFuture(new IOException("x"))));
        assertEquals(0, broken.get());
    }

    @Test void silenceEndsWithTimeout() {
        assertThrows(HttpTimeoutException.class, () -> run(new CompletableFuture<>(), new CompletableFuture<>()));
    }
}
