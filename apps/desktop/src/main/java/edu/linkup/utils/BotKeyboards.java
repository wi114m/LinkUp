package edu.linkup.utils;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/**
 * Кнопки під повідомленнями ботів (inline-клавіатура): кеш, завантаження (bots.markup), натискання (bots.press), вигляд.
 */
public final class BotKeyboards {

    /** Кнопка: data — дані для бота (callback), url — посилання. */
    public record Btn(String text, String data, String url) {
        public boolean isUrl() { return url != null; }
    }

    /** messageId → ряди кнопок (порожній список — кнопок немає). */
    private static final Map<String, List<List<Btn>>> CACHE = new ConcurrentHashMap<>();

    private BotKeyboards() {}

    public static boolean isKnown(String messageId) { return messageId != null && CACHE.containsKey(messageId); }

    public static List<List<Btn>> get(String messageId) {
        List<List<Btn>> k = messageId == null ? null : CACHE.get(messageId);
        return k == null ? List.of() : k;
    }

    @SuppressWarnings("unchecked")
    private static List<List<Btn>> parse(Object raw) {
        List<List<Btn>> rows = new ArrayList<>();
        if (!(raw instanceof List<?> rl)) return rows;
        for (Object r : rl) {
            if (!(r instanceof List<?> bl)) continue;
            List<Btn> row = new ArrayList<>();
            for (Object b : bl) {
                if (!(b instanceof Map<?, ?> m) || m.get("text") == null) continue;
                row.add(new Btn(String.valueOf(m.get("text")),
                        m.get("data") == null ? null : String.valueOf(m.get("data")),
                        m.get("url") == null ? null : String.valueOf(m.get("url"))));
            }
            if (!row.isEmpty()) rows.add(row);
        }
        return rows;
    }

    /**
     * Завантажити кнопки (блокуюче). ids — конкретні повідомлення, або since — усе змінене після цього часу.
     * @return id, у яких кнопки змінились, і серверний час для наступного since (або null при помилці).
     */
    @SuppressWarnings("unchecked")
    public static Result fetch(String chatId, Collection<String> ids, String since) {
        try {
            Map<String, Object> r = EdgeFunctionClient.action("bots", "markup", "chatId", chatId,
                    "ids", ids == null || ids.isEmpty() ? null : new ArrayList<>(ids), "since", since);
            List<String> changed = new ArrayList<>();
            if (r.get("markups") instanceof Map<?, ?> mk) {
                for (Map.Entry<?, ?> e : mk.entrySet()) {
                    String id = String.valueOf(e.getKey());
                    CACHE.put(id, parse(e.getValue()));
                    changed.add(id);
                }
            }
            if (r.get("removed") instanceof List<?> rem) {
                for (Object o : rem) {
                    String id = String.valueOf(o);
                    List<List<Btn>> old = CACHE.put(id, List.of());
                    if (old != null && !old.isEmpty()) changed.add(id);
                }
            }
            return new Result(changed, r.get("now") == null ? null : String.valueOf(r.get("now")));
        } catch (Exception e) {
            System.err.println("[bots:markup] " + e.getMessage());
            if (ids != null) for (String id : ids) CACHE.putIfAbsent(id, List.of());
            return new Result(List.of(), null);
        }
    }

    public record Result(List<String> changed, String now) {}

    /** Відповідь бота на натискання: text — коротка підказка (може бути null), alert — показати вікном. */
    public record Answer(boolean answered, String text, boolean alert, String error) {}

    public static Answer press(String messageId, String data) {
        try {
            Map<String, Object> r = EdgeFunctionClient.action("bots", "press", "messageId", messageId, "data", data);
            Object t = r.get("text");
            return new Answer(Boolean.TRUE.equals(r.get("answered")), t == null || t.toString().isBlank() ? null : t.toString(),
                    Boolean.TRUE.equals(r.get("alert")), null);
        } catch (Exception e) {
            return new Answer(false, null, false, e.getMessage() == null ? "" : e.getMessage());
        }
    }

    /** Вигляд клавіатури. onPress(кнопка, вузол) — натискання. */
    public static Node build(List<List<Btn>> rows, BiConsumer<Btn, Button> onPress) {
        VBox box = new VBox(5);
        box.setId("bot-kb");
        box.getStyleClass().add("bot-kb");
        for (List<Btn> row : rows) {
            HBox line = new HBox(5);
            line.setAlignment(Pos.CENTER);
            for (Btn b : row) {
                Button btn = new Button(b.isUrl() ? b.text() + "  ↗" : b.text());
                btn.getStyleClass().add("bot-kb-btn");
                btn.setMaxWidth(Double.MAX_VALUE);
                btn.setFocusTraversable(false);
                HBox.setHgrow(btn, Priority.ALWAYS);
                if (b.isUrl()) Tooltip.install(btn, new Tooltip(b.url()));
                btn.setOnAction(e -> { e.consume(); onPress.accept(b, btn); });
                line.getChildren().add(btn);
            }
            box.getChildren().add(line);
        }
        return box;
    }
}
