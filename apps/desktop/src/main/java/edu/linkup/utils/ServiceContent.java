package edu.linkup.utils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Службові формати content, спільні з Android (ContentFormat, Poll, AutoDelete):
 * <pre>
 *   POLL:{"q":"…","o":["…","…"],"m":true,"a":true}   m — кілька відповідей, a — анонімне
 *   CAPSULE:час                                      ще запечатана
 *   CAPSULE_OPEN:час|текст                           уже відкрита
 *   AUTO_DELETE:секунди                              0 — вимкнено
 *   MESH:…                                           зашифроване для телефона
 *   E2E:…                                            секретний чат без ключа на цьому пристрої
 * </pre>
 * Префікс, якого ця версія не знає, теж розпізнається — щоб не показувати сирий рядок.
 */
public final class ServiceContent {

    private ServiceContent() {}

    public enum Kind { POLL, CAPSULE, CAPSULE_OPEN, AUTO_DELETE, MESH, E2E, UNKNOWN }

    public record Poll(String question, List<String> options, boolean multi, boolean anonymous) {}

    /** Формати, які показують інші частини застосунку. */
    private static final Set<String> HANDLED = Set.of("IMAGE", "VIDEO", "WEBP", "AUDIO", "FILE", "VOICE",
            "STICKER", "CONTACT", "CALL", "SECRET_TTL");
    private static final Pattern PREFIXED = Pattern.compile("^([A-Z][A-Z0-9_]{2,23}):(\\S.*)$", Pattern.DOTALL);
    private static final ObjectMapper JSON = new ObjectMapper();

    /** null — звичайний текст або формат, який показують інші модулі. */
    public static Kind kind(String c) {
        if (c == null) return null;
        if (c.startsWith("POLL:")) return looksLikeJson(c.substring(5)) ? Kind.POLL : null;
        if (c.startsWith("CAPSULE_OPEN:")) return Kind.CAPSULE_OPEN;
        if (c.startsWith("CAPSULE:")) return time(c.substring(8)) != null ? Kind.CAPSULE : null;
        if (c.startsWith("AUTO_DELETE:")) return Kind.AUTO_DELETE;
        if (c.startsWith("MESH:")) return c.length() > 5 && !hasSpace(c) ? Kind.MESH : null;
        if (c.startsWith("E2E:")) return c.length() > 4 && !hasSpace(c) ? Kind.E2E : null;
        return isUnknown(c) ? Kind.UNKNOWN : null;
    }

    /**
     * Новіший формат, якого ще не знаємо. Людина теж може написати «TODO: …» чи «FYI:завтра»,
     * тому самого префікса мало: далі мають бути дані — JSON, поля через «|» або PREFIX_З_ПІДКРЕСЛЕННЯМ.
     */
    private static boolean isUnknown(String c) {
        Matcher m = PREFIXED.matcher(c);
        if (!m.matches() || HANDLED.contains(m.group(1))) return false;
        String data = m.group(2);
        int bar = data.indexOf('|');
        return looksLikeJson(data) && data.endsWith("}")
                || bar > 0 && !hasSpace(data.substring(0, bar)) && data.charAt(bar - 1) != '|'
                || m.group(1).indexOf('_') > 0 && !hasSpace(data);
    }

    private static boolean looksLikeJson(String s) { return s.startsWith("{\""); }

    private static boolean hasSpace(String s) { return s.chars().anyMatch(Character::isWhitespace); }

    /** Рядок для списку чатів, цитати й сповіщення; null — не службове. */
    public static String preview(String c) {
        Kind k = kind(c);
        if (k == null) return null;
        return switch (k) {
            case POLL -> {
                Poll p = poll(c);
                yield "📊 " + (p != null ? p.question() : I18n.tr("svc.poll", "Опитування"));
            }
            case CAPSULE -> "💌 " + I18n.tr("svc.capsule", "Капсула часу");
            case CAPSULE_OPEN -> {
                String t = capsuleText(c).replaceAll("\\s+", " ").trim();
                yield "💌 " + (t.isEmpty() ? I18n.tr("svc.capsule", "Капсула часу") : t);
            }
            case AUTO_DELETE -> "⏱ " + autoDelete(c);
            case MESH -> "📡 " + I18n.tr("svc.mesh", "Повідомлення з «Поруч»");
            case E2E -> "🔒 " + I18n.tr("secret.preview", "Секретне повідомлення");
            case UNKNOWN -> I18n.tr("svc.update", "Оновіть застосунок");
        };
    }

    /** Чи є в службовому повідомленні текст, який можна скопіювати, зберегти чи знайти. */
    public static boolean hasText(String c) {
        Kind k = kind(c);
        return k == Kind.POLL && poll(c) != null || k == Kind.CAPSULE_OPEN && !capsuleText(c).isBlank();
    }

    /** Те, що бачить людина: питання з варіантами, текст капсули; звичайне повідомлення — без змін. */
    public static String plainText(String c) {
        if (kind(c) == null) return c;
        if (!hasText(c)) return preview(c);
        if (kind(c) == Kind.CAPSULE_OPEN) return capsuleText(c);
        Poll p = poll(c);
        return p.question() + "\n• " + String.join("\n• ", p.options());
    }

    /** null — рядок зламано. */
    public static Poll poll(String c) {
        if (c == null || !c.startsWith("POLL:")) return null;
        try {
            JsonNode o = JSON.readTree(c.substring(5));
            String q = o.path("q").asText("").trim();
            List<String> options = new ArrayList<>();
            for (JsonNode n : o.path("o")) options.add(n.asText());
            if (q.isEmpty() || options.size() < 2 || options.size() > 10) return null;
            return new Poll(q, List.copyOf(options), o.path("m").asBoolean(false), o.path("a").asBoolean(false));
        } catch (Exception e) {
            return null;
        }
    }

    public static String capsuleText(String c) {
        int bar = c.indexOf('|');
        return c.startsWith("CAPSULE_OPEN:") && bar >= 0 ? c.substring(bar + 1) : "";
    }

    /** Коли капсула відкриється (місцевий час); порожньо, якщо дату не розібрано. */
    public static String capsuleWhen(String c) {
        OffsetDateTime t = c.startsWith("CAPSULE:") ? time(c.substring(8)) : null;
        return t == null ? "" : t.atZoneSameInstant(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", I18n.locale()));
    }

    /** Була запечатана, а сервер уже віддає її текст. */
    public static boolean capsuleOpened(String before, String now) {
        return kind(before) == Kind.CAPSULE && kind(now) == Kind.CAPSULE_OPEN;
    }

    private static OffsetDateTime time(String s) {
        try { return OffsetDateTime.parse(s.trim()); } catch (Exception e) { return null; }
    }

    private static String autoDelete(String c) {
        int ttl;
        try { ttl = Integer.parseInt(c.substring("AUTO_DELETE:".length()).trim()); } catch (NumberFormatException e) { ttl = 0; }
        String label = switch (ttl) {
            case 86_400 -> I18n.tr("svc.day1", "1 день");
            case 604_800 -> I18n.tr("svc.day7", "7 днів");
            case 2_592_000 -> I18n.tr("svc.day30", "30 днів");
            default -> null;
        };
        return label == null ? I18n.tr("svc.autodelete_off", "Автовидалення повідомлень вимкнено")
                : I18n.f("svc.autodelete", "Автовидалення повідомлень: {0}", label);
    }
}
