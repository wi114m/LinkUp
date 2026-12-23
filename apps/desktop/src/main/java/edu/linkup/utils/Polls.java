package edu.linkup.utils;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/**
 * Голоси опитувань (функція polls). Стан — лише в потоці JavaFX, запити — у фоні й по кілька одразу.
 * Поки функції на сервері немає, опитування видно без результатів, а нові не створюються.
 */
public final class Polls {

    private Polls() { }

    /** Картка на екрані: дізнається про нові голоси, доки сама жива. */
    public interface View { void pollChanged(); }

    public static final String ERR_OFF = "off", ERR_NET = "net", ERR_CLOSED = "closed", ERR = "error";

    private static final String FN = "polls";
    private static final long FRESH_MS = 4_000, RETRY_OFF_MS = 5 * 60_000;

    private record Watch(String id, int options) { }

    /** Слабкі ключі: рядок прибрали з чату — картка зникає й звідси. */
    private static final Map<Node, Watch> views = new WeakHashMap<>();
    private static final Map<String, Poll.Result> results = new HashMap<>();
    private static final Map<String, Long> asked = new HashMap<>();
    private static final Map<String, Integer> queue = new LinkedHashMap<>();
    /** Мій голос ще в дорозі: результати, що прийшли тим часом, його не затирають. */
    private static final Map<String, Integer> voting = new HashMap<>();
    private static String owner;
    private static long offAt;
    private static boolean ready;
    private static PauseTransition soon;
    private static Timeline ticker;

    private static long now() { return System.nanoTime() / 1_000_000; }

    /** Інший акаунт — інші «мої» голоси. */
    private static void checkOwner() {
        String me = EdgeFunctionClient.getSessionToken();
        if (Objects.equals(me, owner)) return;
        owner = me;
        results.clear();
        asked.clear();
        voting.clear();
        queue.clear();
    }

    /** Картка стежить за опитуванням: голоси оновлюються, доки вона у вікні. */
    public static <T extends Node & View> void watch(T view, String id, int options) {
        views.put(view, new Watch(id, options));
        request(id, options);
        if (ticker == null) {
            ticker = new Timeline(new KeyFrame(Duration.seconds(6), e -> refreshShown()));
            ticker.setCycleCount(Animation.INDEFINITE);
            ticker.play();
        }
    }

    private static void refreshShown() {
        for (Map.Entry<Node, Watch> e : new ArrayList<>(views.entrySet())) {
            Node n = e.getKey();
            if (n != null && n.getScene() != null && n.getScene().getWindow() != null && n.getScene().getWindow().isFocused())
                request(e.getValue().id(), e.getValue().options());
        }
    }

    /** Відомі результати або null (ще не прийшли). */
    public static Poll.Result get(String id) {
        checkOwner();
        return results.get(id);
    }

    private static void request(String id, int options) {
        checkOwner();
        if (owner == null || offAt > 0 && now() - offAt < RETRY_OFF_MS) return;
        Long at = asked.get(id);
        if (at != null && now() - at < FRESH_MS) return;
        asked.put(id, now());
        queue.put(id, options);
        if (soon == null) {
            soon = new PauseTransition(Duration.millis(60));
            soon.setOnFinished(e -> flush());
        }
        soon.playFromStart();
    }

    private static void flush() {
        if (queue.isEmpty()) return;
        Map<String, Integer> batch = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> e : queue.entrySet()) if (batch.size() < 50) batch.put(e.getKey(), e.getValue());
        queue.keySet().removeAll(batch.keySet());
        if (!queue.isEmpty()) soon.playFromStart();
        call("results", (r, err) -> {
            if (err != null) {
                if (ERR_OFF.equals(err)) offAt = now();
                return;
            }
            if (!(r.get("results") instanceof Map<?, ?> all)) return;
            batch.forEach((id, n) -> {
                if (all.get(id) instanceof Map<?, ?> x && !voting.containsKey(id)) put(id, Poll.Result.parse(x, n));
            });
        }, "messageIds", new ArrayList<>(batch.keySet()));
    }

    private static void put(String id, Poll.Result r) {
        Poll.Result was = r == null ? results.remove(id) : results.put(id, r);
        if (Objects.equals(was, r)) return;
        for (Map.Entry<Node, Watch> e : new ArrayList<>(views.entrySet()))
            if (e.getKey() != null && e.getValue().id().equals(id)) ((View) e.getKey()).pollChanged();
    }

    /** Чи вміє сервер опитування — перед створенням, щоб не розіслати таке, за яке ніхто не проголосує. */
    public static void check(Consumer<String> done) {
        if (ready) { done.accept(null); return; }
        call("results", (r, err) -> done.accept(err), "messageIds", List.of());
    }

    /** Проголосувати (порожній вибір — зняти голос): одразу на екрані, при помилці — назад. */
    public static void vote(String id, int options, Set<Integer> pick, Consumer<String> done) {
        checkOwner();
        Poll.Result was = results.get(id);
        voting.merge(id, 1, Integer::sum);
        put(id, (was != null ? was : Poll.Result.empty(options)).withMine(pick));
        call("vote", answer(id, options, was, done), "messageId", id, "options", new ArrayList<>(pick));
    }

    /** Завершити опитування (лише автор). */
    public static void close(String id, int options, Consumer<String> done) {
        checkOwner();
        Poll.Result was = results.get(id);
        voting.merge(id, 1, Integer::sum);
        put(id, (was != null ? was : Poll.Result.empty(options)).asClosed());
        call("close", answer(id, options, was, done), "messageId", id);
    }

    private interface Reply { void on(Map<String, Object> r, String error); }

    private static Reply answer(String id, int options, Poll.Result was, Consumer<String> done) {
        return (r, err) -> {
            // Із кількох швидких голосів на екран іде лише останній
            Integer n = voting.get(id);
            boolean last = n == null || n <= 1;
            if (last) voting.remove(id); else voting.put(id, n - 1);
            if (last && err == null && r.get("result") instanceof Map<?, ?> x) put(id, Poll.Result.parse(x, options));
            if (last && err != null) {
                put(id, was);
                asked.remove(id);
                request(id, options);
            }
            done.accept(err);
        };
    }

    private static void call(String action, Reply reply, Object... params) {
        String me = owner;
        Thread t = new Thread(() -> {
            Map<String, Object> r = null;
            String err = null;
            try {
                r = EdgeFunctionClient.action(FN, action, params);
            } catch (EdgeFunctionClient.EdgeFunctionException e) {
                err = code(e.status, e.getMessage());
            } catch (Exception e) {
                err = ERR_NET;
            }
            Map<String, Object> result = r;
            String error = err;
            Platform.runLater(() -> {
                if (!Objects.equals(me, owner)) return;
                if (error == null) { ready = true; offAt = 0; }
                reply.on(result, error);
            });
        }, "polls");
        t.setDaemon(true);
        t.start();
    }

    static String code(int status, String error) {
        String e = error == null ? "" : error;
        if (e.contains("POLL_CLOSED")) return ERR_CLOSED;
        return status == 404 && !e.contains("Message") || e.contains("POLLS_NOT_READY") ? ERR_OFF : ERR;
    }
}
