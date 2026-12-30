package com.linkup.linkupmobile.utils;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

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
 * Розбір налаштувань із сервера (без Android — щоб перевіряти тестами). Помилка на сервері одразу дійшла б
 * до всіх, тому кожне значення перевіряється окремо: хибне пропускаємо, решта діє.
 */
public final class RemoteRules {

    private RemoteRules() { }

    static final int MAX_TEXT = 2000;

    /** Оголошення на головному. until == null — безстроково. */
    public static final class Banner {
        public final String id;
        public final boolean warn;
        public final Instant until;
        private final Map<String, String> text;

        Banner(String id, boolean warn, Instant until, Map<String, String> text) {
            this.id = id;
            this.warn = warn;
            this.until = until;
            this.text = text;
        }

        /** Мовою інтерфейсу; немає — англійською, потім українською. */
        public String text(String lang) {
            for (String l : new String[]{lang, "en", "uk"}) if (text.containsKey(l)) return text.get(l);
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

        /** Список імен (по одному в рядку) з розділу текстів: українською, бо імена не перекладаються. */
        public List<String> names(String key) {
            List<String> out = new ArrayList<>();
            Map<String, String> uk = texts.get("uk");
            String raw = uk != null ? uk.get(key) : null;
            if (raw != null) for (String n : raw.split("\n")) if (!n.trim().isEmpty()) out.add(n.trim());
            return out;
        }

        public double num(String key, double def, double min, double max) {
            Double v = numbers.get(key);
            return v == null ? def : Math.max(min, Math.min(max, v));
        }
    }

    public static Data parse(JsonObject o) {
        Data d = new Data();
        if (o == null) return d;
        String rev = string(o.get("rev"));
        if (rev != null) d.rev = rev;
        for (Map.Entry<String, JsonElement> e : entries(o.get("flags")))
            if (e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isBoolean())
                d.flags.put(e.getKey(), e.getValue().getAsBoolean());
        for (Map.Entry<String, JsonElement> e : entries(o.get("numbers")))
            if (e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber()) {
                double v = e.getValue().getAsDouble();
                if (!Double.isNaN(v) && !Double.isInfinite(v)) d.numbers.put(e.getKey(), v);
            }
        for (Map.Entry<String, JsonElement> l : entries(o.get("texts"))) {
            Map<String, String> m = new HashMap<>();
            for (Map.Entry<String, JsonElement> e : entries(l.getValue())) {
                String v = string(e.getValue());
                if (safeText(e.getKey(), v)) m.put(e.getKey(), v);
            }
            if (!m.isEmpty()) d.texts.put(l.getKey(), m);
        }
        d.banner = banner(o.get("banner"));
        return d;
    }

    private static Banner banner(JsonElement e) {
        if (e == null || !e.isJsonObject()) return null;
        JsonObject b = e.getAsJsonObject();
        String id = string(b.get("id"));
        Map<String, String> text = new HashMap<>();
        for (Map.Entry<String, JsonElement> t : entries(b.get("text"))) {
            String v = string(t.getValue());
            if (v != null && !v.trim().isEmpty() && v.length() <= MAX_TEXT) text.put(t.getKey(), v.trim());
        }
        if (id == null || text.isEmpty()) return null;
        Instant until = null;
        String u = string(b.get("until"));
        if (u != null) {
            try { until = OffsetDateTime.parse(u).toInstant(); }
            catch (Exception ex) { return null; } // незрозумілий строк — краще не показати, ніж показувати вічно
        }
        JsonElement warn = b.get("warn");
        return new Banner(id, warn != null && warn.isJsonPrimitive() && warn.getAsBoolean(), until, text);
    }

    private static final Pattern SPEC = Pattern.compile("%(?:\\d+\\$)?[-#+0,(]*\\d*(?:\\.\\d+)?[a-zA-Z%]");

    /** Заміна не порожня й має ті самі підстановки (%s, %d…), що й оригінал, — інакше String.format упав би. */
    static boolean safeText(String source, String value) {
        if (source == null || value == null || value.trim().isEmpty() || value.length() > MAX_TEXT) return false;
        return specs(source).equals(specs(value));
    }

    private static List<String> specs(String s) {
        List<String> out = new ArrayList<>();
        Matcher m = SPEC.matcher(s);
        while (m.find()) out.add(m.group());
        // порядок важливий для %s без номера; з номерами (%1$s) слова можна переставляти
        boolean numbered = !out.isEmpty();
        for (String x : out) if (x.indexOf('$') < 0) numbered = false;
        if (numbered) Collections.sort(out);
        return out;
    }

    private static Iterable<Map.Entry<String, JsonElement>> entries(JsonElement e) {
        return e != null && e.isJsonObject() ? e.getAsJsonObject().entrySet() : Collections.<Map.Entry<String, JsonElement>>emptySet();
    }

    private static String string(JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString() : null;
    }
}
