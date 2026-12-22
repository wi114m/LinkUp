package edu.linkup.utils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Пошук підрядка в тексті повідомлень: нормалізація й фрагмент із підсвіткою.
 * Повторює {@code supabase/functions/_shared/search.ts}: сервер шукає в розшифровках голосових,
 * клієнт — у тексті вже завантажених повідомлень, і збіги мають поводитися однаково.
 * Змінюючи правила тут, змініть їх і там.
 */
public final class SearchText {

    private SearchText() {}

    /** Префікси службового вмісту: у таких повідомленнях текст для пошуку — лише підпис (якщо є). */
    private static final Set<String> PAYLOAD = Set.of(
            "IMAGE", "VIDEO", "WEBP", "STICKER", "AUDIO", "VOICE", "FILE", "CONTACT", "CALL", "URL",
            "SECRET_TTL", "CAPSULE", "MESH", "E2E", "PIN_LOCKED");

    /**
     * Регістр, «ё»→«е», різні апострофи (’ ʼ ‘ ` ´ → '), перенос рядка, табуляція й нерозривний
     * пробіл → пробіл. Довжина не змінюється, тож позиції
     * збігів у нормалізованому рядку збігаються з позиціями в оригіналі.
     */
    public static String fold(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            String ch = new String(Character.toChars(cp));
            String c = ch.toLowerCase(Locale.ROOT);
            if (c.length() != ch.length()) c = ch;   // «розростання» при зміні регістру — лишаємо як є
            if (c.equals("ё")) c = "е";
            else if (c.equals("’") || c.equals("ʼ") || c.equals("‘") || c.equals("`") || c.equals("´")) c = "'";
            else if (c.equals("\n") || c.equals("\r") || c.equals("\t") || c.equals("\u00a0")) c = " ";
            out.append(c);
            i += Character.charCount(cp);
        }
        return out.toString();
    }

    /** Запит: зайві пробіли прибрано, регістр — через {@link #fold}. */
    public static String foldQuery(String q) {
        return q == null ? "" : fold(q.replaceAll("\\s+", " ").trim());
    }

    /** Усі неперетинні входження needle (уже нормалізованого) у текст: [start, end). */
    public static List<int[]> findHits(String text, String needle) {
        List<int[]> hits = new ArrayList<>();
        if (text == null || needle == null || needle.isEmpty()) return hits;
        String hay = fold(text);
        for (int i = hay.indexOf(needle); i >= 0; i = hay.indexOf(needle, i + needle.length())) {
            hits.add(new int[]{i, i + needle.length()});
        }
        return hits;
    }

    /** Фрагмент і позиції збігів у ньому. */
    public record Snippet(String text, List<int[]> hits) {}

    /** Фрагмент навколо першого збігу (~40 символів до, ~90 після), межі — по пробілах, з «…». */
    public static Snippet snippet(String text, List<int[]> hits) {
        return snippet(text, hits, 40, 90);
    }

    static Snippet snippet(String text, List<int[]> hits, int before, int after) {
        if (text == null) text = "";
        if (hits.isEmpty()) return new Snippet(flat(text.substring(0, Math.min(text.length(), before + after))), List.of());
        int s0 = hits.get(0)[0], e0 = hits.get(0)[1];
        int start = Math.max(0, s0 - before);
        int end = Math.min(text.length(), e0 + after);
        // Не рвемо слова на краях: зсуваємося всередину до найближчого пробілу, але не за межі збігу
        if (start > 0) {
            int sp = text.indexOf(' ', start);
            if (sp >= 0 && sp < s0) start = sp + 1;
        }
        if (end < text.length()) {
            int sp = text.lastIndexOf(' ', end);
            if (sp > e0) end = sp;
        }
        if (start > 0 && start < text.length() && Character.isLowSurrogate(text.charAt(start))) start--;
        if (end > 0 && end < text.length() && Character.isLowSurrogate(text.charAt(end))) end++;
        String head = start > 0 ? "…" : "";
        String tail = end < text.length() ? "…" : "";
        List<int[]> inner = new ArrayList<>();
        for (int[] h : hits) {
            if (h[0] >= start && h[1] <= end) inner.add(new int[]{h[0] - start + head.length(), h[1] - start + head.length()});
        }
        return new Snippet(head + flat(text.substring(start, end)) + tail, inner);
    }

    /** Переноси й табуляції → пробіл, 1:1, щоб позиції не зсувались. */
    private static String flat(String s) {
        return s.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ');
    }

    /**
     * Текст повідомлення, який бачить людина і в якому є сенс шукати: звичайний текст як є,
     * у фото/відео — підпис, у відкритій капсулі — її текст. Службовий вміст (посилання на медіа,
     * стікери, дзвінки, шифротекст секретного чату) — null: шукати там слова означало б знаходити URL.
     */
    public static String searchable(String content) {
        if (content == null || content.isBlank()) return null;
        if (content.startsWith("CAPSULE_OPEN:")) {
            int bar = content.indexOf('|');
            return bar >= 0 ? content.substring(bar + 1) : null;
        }
        if (ServiceContent.kind(content) != null) {   // в опитуванні шукаємо питання й варіанти
            return ServiceContent.hasText(content) ? ServiceContent.plainText(content) : null;
        }
        int colon = content.indexOf(':');
        if (colon > 0 && colon <= 16 && PAYLOAD.contains(content.substring(0, colon))) {
            MediaContent mc = MediaContent.parse(content);
            return mc != null && mc.hasCaption() ? mc.caption() : null;
        }
        if (content.equals(SecretVault.LOCKED)) return null;
        return content;
    }
}
