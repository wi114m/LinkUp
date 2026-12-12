package edu.linkup.utils;

import javafx.application.Platform;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Повернення файлів з архіву.
 *
 * <p>Старі файли з чатів сервер переносить на архівний сервер і прибирає з Supabase. Коли наше медіа не
 * завантажилось (404/400), просимо його назад: Edge Function {@code upload}, дія {@code restore}.
 * <ul>
 *   <li>{@code available} — файл уже на місці: завантажити ще раз;</li>
 *   <li>{@code queued} — архів на зв'язку, файл повернеться за 1–2 хв: перевіряємо кожні 15 с, до 10 разів;</li>
 *   <li>{@code offline} — архів без світла: заглушка з підказкою, спитаємо знову не раніше ніж за 20 с;</li>
 *   <li>{@code missing} або помилка мережі — «Файл більше недоступний», більше не питаємо.</li>
 * </ul>
 * Питаємо лише для наших адрес; старі адреси Cloudinary — одразу заглушка. Стан тримається в пам'яті,
 * файл, що відкрився, забувається ({@link #forget}). Колбеки — у потоці JavaFX.
 */
public final class MediaRestore {

    private MediaRestore() {}

    /** Чим закінчилась спроба (для заглушки й підказки). */
    public enum Outcome {
        /** Повертається з архіву: показати «повертається…», колбек onBack спрацює сам. */
        RESTORING,
        /** Архів зараз недоступний. */
        OFFLINE,
        /** Файлу більше немає (або це старий Cloudinary / чужа адреса). */
        GONE
    }

    static final long ASK_INTERVAL_MS = 20_000;
    static final long POLL_INTERVAL_MS = 15_000;
    static final int POLL_TRIES = 10;

    private static final class Entry {
        Outcome outcome;
        long askedAt;
        boolean polling;
        /** missing: більше не питаємо до кінця сеансу. */
        boolean dead;
        final List<Waiter> waiters = new ArrayList<>();
    }

    private record Waiter(Runnable onBack, Consumer<Outcome> outcome) {}

    private static final Map<String, Entry> STATE = new ConcurrentHashMap<>();
    private static final ScheduledExecutorService EXEC = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "media-restore");
        t.setDaemon(true);
        return t;
    });
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    /** Підказка для заглушки. */
    public static String hint(Outcome o) {
        return switch (o) {
            case RESTORING -> I18n.tr("media.restoring", "Файл повертається з архіву…");
            case OFFLINE -> I18n.tr("media.archive_offline", "Файл в архіві, а архів зараз недоступний. Відкриється, щойно він повернеться");
            case GONE -> I18n.tr("media.gone", "Файл більше недоступний");
        };
    }

    /** Файл відкрився — забути його стан. */
    public static void forget(String url) {
        if (url != null) STATE.remove(url);
    }

    /**
     * Медіа не завантажилось. Для наших файлів просимо повернення з архіву.
     *
     * @param url     publicUrl файлу (як у повідомленні)
     * @param onBack  файл знову доступний — завантажити ще раз (потік JavaFX)
     * @param outcome що показати тим часом / замість файлу (потік JavaFX; може не викликатись, якщо одразу onBack)
     */
    public static void recover(String url, Runnable onBack, Consumer<Outcome> outcome) {
        if (!MediaUrls.isOurs(url)) { fx(() -> outcome.accept(Outcome.GONE)); return; }
        String key = MediaUrls.stripQuery(url);
        Entry e = STATE.computeIfAbsent(key, k -> new Entry());
        long now = System.currentTimeMillis();
        synchronized (e) {
            if (e.dead) { fx(() -> outcome.accept(Outcome.GONE)); return; }
            if (e.polling) {
                e.waiters.add(new Waiter(onBack, outcome));
                fx(() -> outcome.accept(Outcome.RESTORING));
                return;
            }
            if (e.askedAt > 0 && now - e.askedAt < ASK_INTERVAL_MS) {
                // Щойно питали: не смикаємо сервер (і не крутимо «available → знову 404» по колу)
                Outcome o = e.outcome == null ? Outcome.GONE : e.outcome;
                fx(() -> outcome.accept(o));
                return;
            }
            e.askedAt = now;
        }
        // На сервер — лише адреса без фрагмента: ключ зашифрованого вкладення (#lk=…) нікуди не йде
        EXEC.execute(() -> ask(key, key, e, onBack, outcome));
    }

    private static void ask(String key, String url, Entry e, Runnable onBack, Consumer<Outcome> outcome) {
        String state;
        try {
            Map<String, Object> r = EdgeFunctionClient.action("upload", "restore", "url", url);
            state = String.valueOf(r.get("state"));
        } catch (Exception ex) {
            System.err.println("[restore] " + ex.getMessage());
            state = "missing";   // помилка мережі / старий сервер — більше не питаємо
        }
        switch (state) {
            case "available" -> {
                synchronized (e) { e.outcome = Outcome.GONE; }   // якщо за 20 с знову не відкриється — заглушка
                if (onBack != null) fx(onBack);
                else fx(() -> outcome.accept(Outcome.GONE));
            }
            case "queued" -> {
                synchronized (e) {
                    e.outcome = Outcome.RESTORING;
                    e.polling = true;
                    e.waiters.add(new Waiter(onBack, outcome));
                }
                fx(() -> outcome.accept(Outcome.RESTORING));
                EXEC.schedule(() -> poll(key, url, e, 1), POLL_INTERVAL_MS, TimeUnit.MILLISECONDS);
            }
            case "offline" -> {
                synchronized (e) { e.outcome = Outcome.OFFLINE; }
                fx(() -> outcome.accept(Outcome.OFFLINE));
            }
            default -> {
                synchronized (e) { e.outcome = Outcome.GONE; e.dead = true; }
                fx(() -> outcome.accept(Outcome.GONE));
            }
        }
    }

    /** Файл у дорозі з архіву: перевіряємо, чи вже на місці. */
    private static void poll(String key, String url, Entry e, int attempt) {
        if (status(url) / 100 == 2) {
            List<Waiter> run;
            synchronized (e) {
                run = new ArrayList<>(e.waiters);
                e.waiters.clear();
                e.polling = false;
            }
            STATE.remove(key);
            for (Waiter w : run) fx(() -> { if (w.onBack() != null) w.onBack().run(); });
            return;
        }
        if (attempt >= POLL_TRIES) {
            List<Waiter> waiting;
            synchronized (e) {
                e.polling = false;
                e.outcome = Outcome.OFFLINE;
                e.askedAt = System.currentTimeMillis();
                waiting = new ArrayList<>(e.waiters);
                e.waiters.clear();
            }
            System.err.println("[restore] не повернувся за " + POLL_TRIES + " спроб: " + url);
            for (Waiter w : waiting) fx(() -> w.outcome().accept(Outcome.OFFLINE));
            return;
        }
        EXEC.schedule(() -> poll(key, url, e, attempt + 1), POLL_INTERVAL_MS, TimeUnit.MILLISECONDS);
    }

    /** HTTP-статус файлу (HEAD), 0 — мережа недоступна. Блокує — не з потоку JavaFX. */
    public static int status(String url) {
        try {
            HttpResponse<Void> r = HTTP.send(HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .method("HEAD", HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.discarding());
            return r.statusCode();
        } catch (Exception e) {
            return 0;
        }
    }

    private static void fx(Runnable r) {
        if (Platform.isFxApplicationThread()) r.run();
        else Platform.runLater(r);
    }
}
