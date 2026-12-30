package com.linkup.linkupmobile.utils;

import com.linkup.linkupmobile.data.model.Message;

/**
 * Тексти для TalkBack: повідомлення й рядок чату читаються одним реченням
 * («Оля, 10:05: Привіт. Прочитано»), а не набором окремих значків і цифр. Чиста логіка — A11yTest.
 */
public final class A11y {

    private A11y() { }

    /** Статус мого повідомлення словами (3 — «не надіслано» з черги без інтернету). */
    public static String status(int s) {
        switch (s) {
            case Message.STATUS_SENDING: return L.t("Надсилається");
            case Message.STATUS_READ: return L.t("Прочитано");
            case 3: return L.t("Не надіслано");
            default: return L.t("Надіслано");
        }
    }

    public static String message(String who, String body, String time, boolean mine, int status, boolean edited) {
        StringBuilder b = new StringBuilder();
        b.append(mine ? L.t("Ви") : (who != null && !who.isEmpty() ? who : L.t("Користувач")));
        if (time != null && !time.isEmpty()) b.append(", ").append(time);
        b.append(": ").append(body != null ? body.trim() : "");
        if (edited) b.append(". ").append(L.t("Змінено"));
        if (mine) b.append(". ").append(status(status));
        return b.toString();
    }

    public static String chat(String name, String type, int unread, boolean muted, boolean pinned, String preview, String time) {
        StringBuilder b = new StringBuilder();
        if ("group".equals(type)) b.append(L.t("Група")).append(' ');
        else if ("channel".equals(type)) b.append(L.t("Канал")).append(' ');
        b.append(name != null ? name : "");
        if (unread > 0) b.append(". ").append(L.t("Непрочитаних:")).append(' ').append(unread);
        if (pinned) b.append(". ").append(L.t("Закріплено"));
        if (muted) b.append(". ").append(L.t("Без звуку"));
        if (preview != null && !preview.isEmpty()) b.append(". ").append(preview);
        if (time != null && !time.isEmpty()) b.append(", ").append(time);
        return b.toString();
    }
}
