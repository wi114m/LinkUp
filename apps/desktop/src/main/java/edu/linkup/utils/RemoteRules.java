package edu.linkup.utils;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Розбір налаштувань із сервера (функція app-config). Помилка там одразу дійшла б до всіх,
 * тому кожне значення перевіряється окремо: хибне пропускаємо, решта діє.
 */
public final class RemoteRules {

    private RemoteRules() { }

    static final int MAX_TEXT = 2000;

    /** Оголошення над списком чатів. until == null — безстроково. */
    public record Banner(String id, boolean warn, Instant until, Map<String, String> texts) {
        /** Мовою інтерфейсу; немає — англійською, потім українською. */
        public String text(String lang) {
            for (String l : new String[]{lang, "en", "uk"}) if (texts.containsKey(l)) return texts.get(l);
            return null;
        }

        public boolean active(Instant now) { return until == null || now.isBefore(until); }
    }

    public static final class Data {
        public String rev = "";
        public final Map<String, Boolean> flags = new HashMap<>();
        public final Map<String, Double> numbers = new HashMap<>();
        /** мова → (український текст → заміна) */
        public final Map<String, Map<String, String>> texts = new HashMap<>();
        public Banner banner;

        /** Невідомий вимикач — увімкнено: без сервера все працює, як зібрано. */
        public boolean on(String flag) { return !Boolean.FALSE.equals(flags.get(flag)); }

        public double num(String key, double def, double min, double max) {
            Double v = numbers.get(key);
            return v == null ? def : Math.max(min, Math.min(max, v));
        }
    }

    public static Data parse(Map<String, Object> o) {
        Data d = new Data();
        if (o == null) return d;
        if (o.get("rev") instanceof String rev) d.rev = rev;
        map(o.get("flags")).forEach((k, v) -> { if (v instanceof Boolean b) d.flags.put(k, b); });
        map(o.get("numbers")).forEach((k, v) -> {
            if (v instanceof Number n && Double.isFinite(n.doubleValue())) d.numbers.put(k, n.doubleValue());
        });
        map(o.get("texts")).forEach((lang, all) -> {
            Map<String, String> ok = new HashMap<>();
            map(all).forEach((source, v) -> { if (v instanceof String s && safeText(source, s)) ok.put(source, s); });
            if (!ok.isEmpty()) d.texts.put(lang, ok);
        });
        d.banner = banner(o.get("banner"));
        return d;
    }

    private static Banner banner(Object e) {
        Map<String, Object> b = map(e);
        Map<String, String> text = new HashMap<>();
        map(b.get("text")).forEach((lang, v) -> {
            if (v instanceof String s && !s.isBlank() && s.length() <= MAX_TEXT) text.put(lang, s.trim());
        });
        if (!(b.get("id") instanceof String id) || text.isEmpty()) return null;
        Instant until = null;
        if (b.get("until") instanceof String u) {
            try { until = OffsetDateTime.parse(u).toInstant(); }
            catch (Exception ex) { return null; }   // незрозумілий строк: краще не показати, ніж показувати вічно
        }
        return new Banner(id, Boolean.TRUE.equals(b.get("warn")), until, text);
    }

    private static final Pattern SPEC = Pattern.compile("%(?:\\d+\\$)?[-#+0,(]*\\d*(?:\\.\\d+)?[a-zA-Z%]|\\{\\d+}");

    /** Заміна не порожня й має ті самі підстановки, що й оригінал. */
    static boolean safeText(String source, String value) {
        if (source == null || value == null || value.isBlank() || value.length() > MAX_TEXT) return false;
        return specs(source).equals(specs(value));
    }

    private static List<String> specs(String s) {
        List<String> out = new ArrayList<>();
        Matcher m = SPEC.matcher(s);
        while (m.find()) out.add(m.group());
        // порядок важливий лише для підстановок без номера
        if (out.stream().allMatch(x -> x.indexOf('$') >= 0 || x.startsWith("{"))) Collections.sort(out);
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return o instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }
}
