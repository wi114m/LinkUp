package com.linkup.linkupmobile.utils;

/** Хто може видалити повідомлення: автор — своє; власник і адміни групи чи каналу — будь-чиє. */
public final class Moderation {

    private Moderation() { }

    public static boolean isModerator(String chatType, String role) {
        return ("group".equals(chatType) || "channel".equals(chatType)) && ("owner".equals(role) || "admin".equals(role));
    }

    public static boolean canDelete(boolean mine, String chatType, String role) {
        return mine || isModerator(chatType, role);
    }
}
