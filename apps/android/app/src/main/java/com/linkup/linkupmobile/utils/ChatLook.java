package com.linkup.linkupmobile.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;

import androidx.annotation.Nullable;

/**
 * Оформлення чатів: тло і колір своїх бульбашок. Зберігається лише на цьому телефоні
 * (як шпалери в Telegram), співрозмовник його не бачить.
 */
public final class ChatLook {

    /** Тла: ключ → два кольори градієнта (світла / темна тема окремо). "none" — як у темі застосунку. */
    public static final String[] BACKS = {"none", "dawn", "lagoon", "mint", "dusk", "night", "peach"};
    private static final int[][] BACK_LIGHT = {
            null,
            {0xFFFFE9D6, 0xFFFBD3E9},
            {0xFFD8F1FF, 0xFFE4E2FF},
            {0xFFDDF7EA, 0xFFEFF8D9},
            {0xFFE9DDFF, 0xFFFFDDEB},
            {0xFFDCE1F0, 0xFFC9D2EA},
            {0xFFFFE4D2, 0xFFFFF2C7},
    };
    private static final int[][] BACK_DARK = {
            null,
            {0xFF2A1A22, 0xFF1A1424},
            {0xFF0E2233, 0xFF16163A},
            {0xFF0F2620, 0xFF16220F},
            {0xFF221636, 0xFF2E1424},
            {0xFF0B0F1E, 0xFF151B33},
            {0xFF2E1D12, 0xFF2A2410},
    };

    /** Кольори своїх бульбашок; 0 — колір теми. */
    public static final int[] BUBBLES = {0, 0xFF3B82F6, 0xFF10B981, 0xFFF43F5E, 0xFFF59E0B, 0xFF0EA5E9, 0xFFEC4899, 0xFF334155};

    private static String currentChat;
    private static int currentColor;

    private ChatLook() { }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("chat_look", Context.MODE_PRIVATE);
    }

    /** Відкрили чат — його бульбашки малюються його кольором. */
    public static void enter(Context c, @Nullable String chatId) {
        currentChat = chatId;
        currentColor = bubble(c, chatId);
    }

    public static void leave(@Nullable String chatId) {
        if (chatId != null && chatId.equals(currentChat)) { currentChat = null; currentColor = 0; }
    }

    // Одне оформлення на всі чати (Налаштування → Оформлення); chatId лишено на майбутнє — для окремих чатів
    private static final String ALL = "all";

    public static String back(Context c, @Nullable String chatId) {
        return prefs(c).getString("b_" + ALL, "none");
    }

    public static int bubble(Context c, @Nullable String chatId) {
        return prefs(c).getInt("c_" + ALL, 0);
    }

    public static void set(Context c, @Nullable String chatId, String back, int bubble) {
        prefs(c).edit().putString("b_" + ALL, back).putInt("c_" + ALL, bubble).apply();
    }

    /** Колір своїх бульбашок у відкритому чаті, або null — як у темі. */
    @Nullable
    public static Integer currentBubble() { return currentColor == 0 ? null : currentColor; }

    /** Колір своїх бульбашок: оформлення відкритого чату або запасний (колір теми). */
    public static int mine(int fallback) { return currentColor != 0 ? currentColor : fallback; }

    @Nullable
    public static Drawable backDrawable(Context c, String key) {
        int i = indexOf(key);
        int[] cols = (LuTheme.isDark(c) ? BACK_DARK : BACK_LIGHT)[Math.max(0, i)];
        if (cols == null) return null;
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, cols);
        return g;
    }

    public static int indexOf(String key) {
        for (int i = 0; i < BACKS.length; i++) if (BACKS[i].equals(key)) return i;
        return 0;
    }

    public static String backLabel(String key) {
        switch (key) {
            case "dawn": return L.t("Світанок");
            case "lagoon": return L.t("Лагуна");
            case "mint": return L.t("М'ята");
            case "dusk": return L.t("Сутінки");
            case "night": return L.t("Ніч");
            case "peach": return L.t("Персик");
            default: return L.t("Як у темі");
        }
    }
}
