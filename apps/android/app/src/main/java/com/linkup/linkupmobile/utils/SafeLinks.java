package com.linkup.linkupmobile.utils;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

/**
 * Відкриття посилань, що прийшли від інших людей (повідомлення, профілі, файли).
 * Лише https/http/mailto: жодних intent:, file:, content:, javascript: та внутрішніх схем інших застосунків,
 * якими можна запустити чужу дію або дістатися до файлів.
 */
public final class SafeLinks {

    private SafeLinks() { }

    public static boolean isSafe(String url) {
        if (url == null) return false;
        Uri u;
        try { u = Uri.parse(url.trim()); } catch (Exception e) { return false; }
        String s = u.getScheme();
        if (s == null) return false;
        s = s.toLowerCase(java.util.Locale.ROOT);
        if (s.equals("mailto")) return true;
        return (s.equals("https") || s.equals("http")) && u.getHost() != null && !u.getHost().isEmpty();
    }

    /** true — відкрили. Небезпечне посилання не відкриваємо й кажемо про це. */
    public static boolean open(Context c, String url) {
        if (c == null) return false;
        if (!isSafe(url)) {
            Toast.makeText(c, L.t("Це посилання не можна відкрити з міркувань безпеки"), Toast.LENGTH_SHORT).show();
            return false;
        }
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url.trim()));
            i.addCategory(Intent.CATEGORY_BROWSABLE);
            i.setComponent(null);
            i.setSelector(null);
            if (!(c instanceof android.app.Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
