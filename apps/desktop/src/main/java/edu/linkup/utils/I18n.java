package edu.linkup.utils;

/**
 * Короткий доступ до перекладів.
 *   tr("key", "запасний текст")                — рядок поточною мовою;
 *   f("key", "Привіт, {0}!", name)             — з підстановкою {0}, {1}, …
 * Запасний текст показується лише якщо ключа немає в бандлі (не мав би траплятися).
 */
public final class I18n {

    private I18n() { }

    public static String tr(String key, String fallback) {
        try {
            String v = LanguageManager.getInstance().getString(key);
            return (v == null || v.isBlank() || v.equals(key)) ? fallback : v;
        } catch (Exception e) {
            return fallback;
        }
    }

    public static String f(String key, String fallback, Object... args) {
        String s = tr(key, fallback);
        for (int i = 0; i < args.length; i++) s = s.replace("{" + i + "}", String.valueOf(args[i]));
        return s;
    }

    /** Множина: для української — 3 форми (1 / 2-4 / 5+), для інших мов — однина лише для 1. */
    public static String plural(int n, String one, String few, String many) {
        if ("uk".equals(LanguageManager.getInstance().getCurrentLang())) {
            int m10 = Math.abs(n) % 10, m100 = Math.abs(n) % 100;
            if (m10 == 1 && m100 != 11) return one;
            if (m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14)) return few;
            return many;
        }
        return Math.abs(n) == 1 ? one : many;
    }

    /** Поточна мова як Locale — для форматування дат. */
    public static java.util.Locale locale() {
        return java.util.Locale.forLanguageTag(LanguageManager.getInstance().getCurrentLang());
    }
}
