package com.linkup.linkupmobile.utils;

import com.linkup.linkupmobile.data.model.Message;

import java.util.List;

/**
 * Відкриття чату з першого непрочитаного (як у Telegram): лічильник непрочитаних — це чужі повідомлення
 * в кінці чату, тож з кінця відраховуємо стільки чужих і отримуємо перше непрочитане.
 * Чиста логіка без Android — FirstUnreadTest.
 */
public final class FirstUnread {

    private FirstUnread() { }

    /**
     * Позиція першого непрочитаного або -1 (нічого не непрочитано / не знайшли).
     * Якщо непрочитаних більше, ніж завантажено, — перше чуже із завантажених.
     */
    public static int index(List<Message> list, String myId, int unread) {
        if (list == null || unread <= 0) return -1;
        int seen = 0, last = -1;
        for (int i = list.size() - 1; i >= 0; i--) {
            Message m = list.get(i);
            if (m == null || m.getId() == null || m.getId().startsWith("temp_")) continue;
            if (myId != null && myId.equals(m.getSenderId())) continue; // свої не бувають непрочитаними
            last = i;
            if (++seen == unread) return i;
        }
        return last;
    }
}
