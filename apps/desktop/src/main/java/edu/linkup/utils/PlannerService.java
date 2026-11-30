package edu.linkup.utils;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Нагадування з повідомлень, відкладене надсилання і «Мої нотатки» (Edge Function `planner`,
 * чат нотаток — `chat-actions`). Усі методи блокуючі — викликати не з потоку JavaFX.
 */
public final class PlannerService {

    private static final String FN = "planner";

    private PlannerService() {}

    public record Reminder(String id, String chatId, String messageId, String text, LocalDateTime remindAt) {}

    public record Scheduled(String id, String content, LocalDateTime sendAt, String replyToMessageId) {}

    // ───────────── нагадування ─────────────

    /** Нагадати про повідомлення (messageId) або просто з текстом. Повертає час нагадування або кидає виняток. */
    public static LocalDateTime remind(String chatId, String messageId, String text, LocalDateTime when) throws Exception {
        Map<String, Object> r = EdgeFunctionClient.action(FN, "remind",
                "chatId", chatId, "messageId", messageId, "text", text, "remindAt", iso(when));
        return parseTime(r.get("remindAt"));
    }

    public static List<Reminder> reminders() {
        List<Reminder> out = new ArrayList<>();
        try {
            for (Map<String, Object> m : list(EdgeFunctionClient.action(FN, "reminders"), "reminders")) out.add(reminder(m));
        } catch (Exception e) {
            System.err.println("[planner:reminders] " + e.getMessage());
        }
        return out;
    }

    public static boolean cancelReminder(String id) {
        return EdgeFunctionClient.actionOk(FN, "reminder-cancel", "id", id);
    }

    // ───────────── відкладені повідомлення ─────────────

    public static LocalDateTime schedule(String chatId, String content, LocalDateTime when, String replyTo) throws Exception {
        Map<String, Object> r = EdgeFunctionClient.action(FN, "schedule",
                "chatId", chatId, "content", content, "sendAt", iso(when), "replyToMessageId", replyTo);
        return parseTime(r.get("sendAt"));
    }

    public static List<Scheduled> scheduled(String chatId) {
        List<Scheduled> out = new ArrayList<>();
        try {
            for (Map<String, Object> m : list(EdgeFunctionClient.action(FN, "scheduled", "chatId", chatId), "scheduled")) {
                out.add(new Scheduled(s(m, "id"), s(m, "content"), parseTime(m.get("sendAt")), s(m, "replyToMessageId")));
            }
        } catch (Exception e) {
            System.err.println("[planner:scheduled] " + e.getMessage());
        }
        return out;
    }

    public static boolean cancelScheduled(String id) {
        return EdgeFunctionClient.actionOk(FN, "scheduled-cancel", "id", id);
    }

    public static boolean sendScheduledNow(String id) {
        return EdgeFunctionClient.actionOk(FN, "scheduled-now", "id", id);
    }

    // ───────────── «Мої нотатки» ─────────────

    /** ID чату нотаток (сервер створює його за потреби). */
    public static String notesChatId() {
        try {
            Object id = EdgeFunctionClient.action("chat-actions", "notes").get("chatId");
            return id != null ? String.valueOf(id) : null;
        } catch (Exception e) {
            System.err.println("[notes] " + e.getMessage());
            return null;
        }
    }

    // ───────────── допоміжне ─────────────

    static Reminder reminder(Map<String, Object> m) {
        return new Reminder(s(m, "id"), s(m, "chatId"), s(m, "messageId"), s(m, "text"), parseTime(m.get("remindAt")));
    }

    /** Нагадування, що «спрацювали», з відповіді messages/sync. */
    @SuppressWarnings("unchecked")
    static List<Reminder> fromSync(Object raw) {
        List<Reminder> out = new ArrayList<>();
        if (raw instanceof List<?> l) {
            for (Object o : l) if (o instanceof Map<?, ?> m) out.add(reminder((Map<String, Object>) m));
        }
        return out;
    }

    private static String iso(LocalDateTime t) {
        return t.atZone(ZoneId.systemDefault()).toOffsetDateTime().toString();
    }

    public static LocalDateTime parseTime(Object raw) {
        if (raw == null) return null;
        String s = String.valueOf(raw).replace(' ', 'T');
        try {
            return OffsetDateTime.parse(s).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        } catch (Exception e) {
            try {
                return LocalDateTime.ofInstant(Instant.parse(s), ZoneId.systemDefault());
            } catch (Exception e2) {
                return null;
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> list(Map<String, Object> m, String key) {
        Object v = m.get(key);
        List<Map<String, Object>> out = new ArrayList<>();
        if (v instanceof List<?> l) for (Object o : l) if (o instanceof Map<?, ?> mm) out.add((Map<String, Object>) mm);
        return out;
    }

    private static String s(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v == null ? null : String.valueOf(v);
    }
}
