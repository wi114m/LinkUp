package com.linkup.linkupmobile.utils;

import android.text.InputFilter;
import android.text.Spanned;

import java.text.Normalizer;
import java.util.regex.Pattern;

/**
 * Правила імені й тегу (ті самі, що й на сервері — _shared/names.ts):
 * <ul>
 *   <li>ім'я / прізвище — латиниця й кирилиця (з діакритикою: é, ü, ñ, ї), цифри, пробіл і знаки
 *       {@code _ . ' ’ ʼ ! ? ( ) & -}; щонайменше одна літера чи цифра; без емодзі, ієрогліфів і декоративних шрифтів;</li>
 *   <li>тег — лише латиниця в нижньому регістрі, цифри й {@code _ . -}, від 2 до 32 символів.</li>
 * </ul>
 * Поля вводу просто не приймають недозволених символів, тож людина не натрапить на помилку при збереженні.
 */
public final class NameRules {

    public static final int NAME_MAX = 64;
    public static final int TAG_MIN = 2, TAG_MAX = 32;

    private static final Pattern NAME = Pattern.compile("[\\p{IsLatin}\\p{IsCyrillic}0-9 _.'’ʼ!?()&\\-]+");
    private static final Pattern HAS_ALNUM = Pattern.compile(".*[\\p{IsLatin}\\p{IsCyrillic}0-9].*");
    private static final Pattern TAG = Pattern.compile("[a-z0-9_.\\-]{" + TAG_MIN + "," + TAG_MAX + "}");

    private NameRules() { }

    /** Як на сервері: NFKC (декоративні шрифти → звичайні літери), зайві пробіли — один, обрізати краї й довжину. */
    public static String clean(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFKC).replaceAll("\\s+", " ").trim();
        return n.length() > NAME_MAX ? n.substring(0, NAME_MAX).trim() : n;
    }

    public static boolean validName(String s, boolean allowEmpty) {
        String c = clean(s);
        if (c.isEmpty()) return allowEmpty;
        return NAME.matcher(c).matches() && HAS_ALNUM.matcher(c).matches();
    }

    public static boolean validTag(String t) {
        return t == null || t.isEmpty() || (TAG.matcher(t).matches() && t.matches(".*[a-z0-9].*"));
    }

    /** Прибрати з імені все недозволене (напр., ім'я з Google з ієрогліфами чи емодзі). */
    public static String strip(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFKC);
        StringBuilder b = new StringBuilder(n.length());
        for (int i = 0; i < n.length(); ) {
            int cp = n.codePointAt(i);
            i += Character.charCount(cp);
            if (nameChar(cp)) b.appendCodePoint(cp);
        }
        String c = clean(b.toString());
        return HAS_ALNUM.matcher(c).matches() ? c : "";
    }

    private static boolean nameChar(int cp) {
        if (cp >= '0' && cp <= '9') return true;
        if (" _.'’ʼ!?()&-".indexOf(cp) >= 0) return true;
        Character.UnicodeScript sc;
        try { sc = Character.UnicodeScript.of(cp); } catch (IllegalArgumentException e) { return false; }
        return Character.isLetter(cp) && (sc == Character.UnicodeScript.LATIN || sc == Character.UnicodeScript.CYRILLIC);
    }

    private static boolean tagChar(int cp) {
        return (cp >= 'a' && cp <= 'z') || (cp >= '0' && cp <= '9') || cp == '_' || cp == '.' || cp == '-';
    }

    /** Фільтр поля імені: недозволені символи (емодзі, ієрогліфи…) просто не вводяться. */
    public static InputFilter[] nameFilters() {
        return new InputFilter[]{new CharFilter(false), new InputFilter.LengthFilter(NAME_MAX)};
    }

    /** Фільтр поля тегу: великі латинські літери стають малими, решта недозволеного не вводиться. */
    public static InputFilter[] tagFilters() {
        return new InputFilter[]{new CharFilter(true), new InputFilter.LengthFilter(TAG_MAX)};
    }

    private static final class CharFilter implements InputFilter {
        private final boolean tag;

        CharFilter(boolean tag) { this.tag = tag; }

        @Override
        public CharSequence filter(CharSequence src, int start, int end, Spanned dest, int dstart, int dend) {
            StringBuilder b = null;
            for (int i = start; i < end; ) {
                int cp = Character.codePointAt(src, i);
                int len = Character.charCount(cp);
                int use = tag && cp >= 'A' && cp <= 'Z' ? Character.toLowerCase(cp) : cp;
                boolean ok = tag ? tagChar(use) : nameChar(use);
                if (!ok || use != cp) {
                    if (b == null) b = new StringBuilder(src.subSequence(start, i));
                    if (ok) b.appendCodePoint(use);
                } else if (b != null) {
                    b.appendCodePoint(cp);
                }
                i += len;
            }
            return b; // null — прийняти як є
        }
    }
}
