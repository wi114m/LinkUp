package edu.linkup.utils;

import java.io.IOException;
import java.net.http.HttpTimeoutException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

/** Дві спроби одного запиту: друга стартує, якщо перша мовчить або обірвалась. Береться перша вдала. */
final class Hedge {

    private Hedge() { }

    /** secondWon — відповіла друга спроба, отже перше з'єднання зіпсоване. */
    static <T> T run(Supplier<CompletableFuture<T>> first, Supplier<CompletableFuture<T>> second,
                     long delayMs, long limitMs, Runnable secondWon) throws IOException, InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(limitMs);
        CompletableFuture<T> a = first.get();
        CompletableFuture<T> b = null;
        try {
            try {
                return a.get(delayMs, TimeUnit.MILLISECONDS);
            } catch (ExecutionException e) {
                // Сервер недосяжний — друга спроба нічого не змінить
                if (!OutboxQueue.maybeDelivered(e.getCause())) throw io(e.getCause());
            } catch (TimeoutException ignored) { }

            b = second.get();
            CompletableFuture<T> winner = firstSuccess(a, b);
            T result = winner.get(Math.max(1, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
            if (!succeeded(a)) secondWon.run();
            return result;
        } catch (ExecutionException e) {
            throw io(e.getCause());
        } catch (TimeoutException e) {
            throw new HttpTimeoutException("No answer in " + limitMs + " ms");
        } finally {
            a.cancel(true);
            if (b != null) b.cancel(true);
        }
    }

    private static boolean succeeded(CompletableFuture<?> f) { return f.isDone() && !f.isCompletedExceptionally(); }

    private static <T> CompletableFuture<T> firstSuccess(CompletableFuture<T> a, CompletableFuture<T> b) {
        CompletableFuture<T> out = new CompletableFuture<>();
        a.thenAccept(out::complete);
        b.thenAccept(out::complete);
        // Обидві невдалі. Причина першої важливіша: саме вона могла дійти до сервера
        a.whenComplete((r, e) -> { if (e != null) b.whenComplete((r2, e2) -> { if (e2 != null) out.completeExceptionally(e); }); });
        return out;
    }

    private static IOException io(Throwable t) {
        while (t instanceof java.util.concurrent.CompletionException && t.getCause() != null) t = t.getCause();
        return t instanceof IOException e ? e : new IOException(t);
    }
}
