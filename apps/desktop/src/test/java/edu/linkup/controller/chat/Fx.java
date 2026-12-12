package edu.linkup.controller.chat;

import javafx.application.Platform;
import org.junit.jupiter.api.Assumptions;

import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

/**
 * Запуск JavaFX для тестів і виконання коду в його потоці. Без дисплея (CI без Xvfb)
 * тести з вузлами JavaFX пропускаються, а не падають: {@code xvfb-run mvn test}.
 */
final class Fx {

    private static boolean started;

    private Fx() {}

    static synchronized void start() {
        if (started) return;
        boolean linux = System.getProperty("os.name", "").toLowerCase().contains("linux");
        if (linux && System.getenv("DISPLAY") == null && System.getenv("WAYLAND_DISPLAY") == null) {
            Assumptions.abort("JavaFX недоступний: немає дисплея (запустіть через xvfb-run)");
        }
        // Platform.startup без робочого дисплея може зависнути — запускаємо окремо й чекаємо з тайм-аутом
        CountDownLatch ready = new CountDownLatch(1);
        AtomicReference<Throwable> err = new AtomicReference<>();
        Thread boot = new Thread(() -> {
            try { Platform.startup(ready::countDown); }
            catch (IllegalStateException alreadyRunning) { ready.countDown(); }
            catch (Throwable t) { err.set(t); ready.countDown(); }
        }, "fx-test-boot");
        boot.setDaemon(true);
        boot.start();
        try {
            if (!ready.await(15, TimeUnit.SECONDS)) Assumptions.abort("JavaFX не стартував за 15 с");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            Assumptions.abort("перервано");
        }
        if (err.get() != null) Assumptions.abort("JavaFX недоступний: " + err.get());
        Platform.setImplicitExit(false);
        started = true;
    }

    /** Виконати в потоці JavaFX і повернути результат (винятки прокидаються). */
    static <T> T call(Callable<T> body) throws Exception {
        AtomicReference<T> out = new AtomicReference<>();
        AtomicReference<Throwable> err = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try { out.set(body.call()); } catch (Throwable t) { err.set(t); } finally { done.countDown(); }
        });
        if (!done.await(10, TimeUnit.SECONDS)) throw new AssertionError("потік JavaFX не відповів");
        if (err.get() instanceof Exception e) throw e;
        if (err.get() instanceof Error e) throw e;
        return out.get();
    }

    static void run(Runnable body) throws Exception {
        call(() -> { body.run(); return null; });
    }

    /** Чекати, поки умова (перевіряється в потоці JavaFX) стане істинною. */
    static void waitUntil(String what, BooleanSupplier cond) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < end) {
            if (call(cond::getAsBoolean)) return;
            Thread.sleep(20);
        }
        throw new AssertionError("не дочекалися: " + what);
    }
}
