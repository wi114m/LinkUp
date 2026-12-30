package com.linkup.linkupmobile.utils;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Спойлер у тексті: ||прихований текст|| (як у Telegram/Discord). У бульбашці — затертий, тап відкриває;
 * у списку чатів і сповіщеннях — «▒▒▒». Сервер і десктоп бачать звичайний текст з ||…||.
 */
public final class Spoiler {

    private Spoiler() { }

    private static final Pattern P = Pattern.compile("\\|\\|(.+?)\\|\\|", Pattern.DOTALL);

    public static boolean has(CharSequence s) {
        return s != null && s.length() >= 5 && P.matcher(s).find();
    }

    /** Текст без позначок ||…|| і межі прихованих шматків у ньому. */
    public static final class Parsed {
        public final String text;
        public final List<int[]> ranges;
        Parsed(String t, List<int[]> r) { text = t; ranges = r; }
    }

    public static Parsed parse(String s) {
        List<int[]> ranges = new ArrayList<>();
        if (s == null) return new Parsed("", ranges);
        StringBuilder b = new StringBuilder();
        Matcher m = P.matcher(s);
        int last = 0;
        while (m.find()) {
            if (m.group(1).trim().isEmpty()) continue; // «||  ||» — не спойлер
            b.append(s, last, m.start());
            int from = b.length();
            b.append(m.group(1));
            ranges.add(new int[]{from, b.length()});
            last = m.end();
        }
        b.append(s.substring(last));
        return new Parsed(b.toString(), ranges);
    }

    /** Для прев'ю й сповіщень: приховане — смужкою «▒▒▒» (довжина не видає вміст). */
    public static String mask(String s) {
        if (!has(s)) return s;
        Matcher m = P.matcher(s);
        StringBuffer out = new StringBuffer();
        while (m.find()) m.appendReplacement(out, m.group(1).trim().isEmpty() ? Matcher.quoteReplacement(m.group()) : "▒▒▒");
        m.appendTail(out);
        return out.toString();
    }

    /** Обгорнути виділене в полі вводу: «текст» → «||текст||». */
    public static String wrap(String s) {
        return "||" + (s == null ? "" : s) + "||";
    }
}
