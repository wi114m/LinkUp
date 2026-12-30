package com.linkup.linkupmobile.utils;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Автовидалення повідомлень у чаті (chats.message_ttl): нові повідомлення зникають через вибраний час
 * від надсилання. Тут — варіанти, підписи і знане значення для кожного чату.
 */
public final class AutoDelete {

    private AutoDelete() { }

    public static final int OFF = 0, DAY = 86400, WEEK = 604800, MONTH = 2592000;
    public static final int[] OPTIONS = {OFF, DAY, WEEK, MONTH};
    public static final String PREFIX = "AUTO_DELETE:";

    private static final Map<String, Integer> KNOWN = new ConcurrentHashMap<>();

    public static Integer known(String chatId) { return chatId != null ? KNOWN.get(chatId) : null; }

    public static void remember(String chatId, int ttl) { if (chatId != null) KNOWN.put(chatId, valid(ttl) ? ttl : OFF); }

    public static boolean valid(int ttl) {
        for (int o : OPTIONS) if (o == ttl) return true;
        return false;
    }

    /** Коротко: «вимкнено», «1 день», «7 днів», «30 днів». */
    public static String label(int ttl) {
        switch (ttl) {
            case DAY: return L.t("1 день");
            case WEEK: return L.t("7 днів");
            case MONTH: return L.t("30 днів");
            default: return L.t("вимкнено");
        }
    }

    /** Текст службового повідомлення AUTO_DELETE:n або null, якщо це не воно. */
    public static String serviceText(String content) {
        if (content == null || !content.startsWith(PREFIX)) return null;
        int ttl;
        try { ttl = Integer.parseInt(content.substring(PREFIX.length()).trim()); } catch (NumberFormatException e) { ttl = OFF; }
        return ttl > 0 ? L.t("⏱ Автовидалення повідомлень:") + " " + label(ttl) : L.t("⏱ Автовидалення повідомлень вимкнено");
    }
}
