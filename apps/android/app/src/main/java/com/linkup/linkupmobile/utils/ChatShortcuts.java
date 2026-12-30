package com.linkup.linkupmobile.utils;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Looper;
import android.util.LruCache;
import androidx.annotation.Nullable;
import androidx.core.app.Person;
import androidx.core.content.LocusIdCompat;
import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.drawable.IconCompat;

import com.bumptech.glide.Glide;
import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.ui.auth.WelcomeActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Ярлики чатів (ShortcutManager): одні й ті самі для трьох речей —
 *  • довге натискання на іконку LinkUp → останні чати;
 *  • «Поділитися» (Direct Share) → чати прямо в системному меню;
 *  • сповіщення-розмови: «пріоритетні розмови», бульбашки, аватар у шторці.
 * Ярлик відкриває WelcomeActivity з chat_id — далі звичайний шлях (сесія, код-пароль, чат).
 */
public final class ChatShortcuts {

    public static final String SHARE_CATEGORY = "com.linkup.linkupmobile.category.SHARE_TARGET";
    private static final String PREFIX = "chat_";
    private static final int TOP = 4;
    private static final LruCache<String, Bitmap> AVATARS = new LruCache<>(24);
    private static String lastSig;

    private ChatShortcuts() { }

    public static String idOf(String chatId) { return PREFIX + chatId; }

    @Nullable
    public static String chatIdOf(@Nullable String shortcutId) {
        return shortcutId != null && shortcutId.startsWith(PREFIX) ? shortcutId.substring(PREFIX.length()) : null;
    }

    /** Головний екран завантажив список: перші кілька чатів — у ярлики й «Поділитися». У фоні. */
    public static void publish(Context ctx, List<Chat> chats) {
        if (ctx == null || chats == null || chats.isEmpty()) return;
        Context c = ctx.getApplicationContext();
        StringBuilder sig = new StringBuilder();
        int n = 0;
        ArrayList<Chat> top = new ArrayList<>();
        for (Chat ch : chats) {
            if (ch.getId() == null || ch.isSystem()) continue;
            top.add(ch);
            sig.append(ch.getId()).append('|').append(ch.getName()).append('|').append(ch.getAvatarUrl()).append(';');
            if (++n >= TOP) break;
        }
        String s = sig.toString();
        if (s.equals(lastSig)) return;
        lastSig = s;
        LocalCache.IO.execute(() -> {
            // у зворотному порядку: останній «проштовхнутий» — найвищий ранг
            for (int i = top.size() - 1; i >= 0; i--) {
                Chat ch = top.get(i);
                String name = "notes".equals(ch.getType()) ? L.t("Мої нотатки") : ch.getName();
                Bitmap av = avatarBlocking(c, ch.getId(), ch.getAvatarUrl(), name);
                try {
                    ShortcutManagerCompat.pushDynamicShortcut(c, build(c, ch.getId(), name, av, ch.isGroup() || "channel".equals(ch.getType())));
                } catch (Throwable ignored) { }
            }
        });
    }

    /** Ярлик розмови для сповіщення (створює/оновлює). Повертає id ярлика. */
    public static String ensure(Context c, String chatId, String name, @Nullable Bitmap avatar, boolean group) {
        try {
            ShortcutManagerCompat.pushDynamicShortcut(c, build(c, chatId, name, avatar, group));
        } catch (Throwable ignored) { }
        return idOf(chatId);
    }

    private static ShortcutInfoCompat build(Context c, String chatId, String name, @Nullable Bitmap avatar, boolean group) {
        String label = name != null && !name.trim().isEmpty() ? name.trim() : "LinkUp";
        IconCompat icon = IconCompat.createWithBitmap(avatar != null ? avatar : letter(label));
        Intent open = new Intent(c, WelcomeActivity.class)
                .setAction(Intent.ACTION_VIEW)
                .putExtra("chat_id", chatId);
        ShortcutInfoCompat.Builder b = new ShortcutInfoCompat.Builder(c, idOf(chatId))
                .setShortLabel(label.length() > 24 ? label.substring(0, 23) + "…" : label)
                .setLongLabel(label)
                .setIcon(icon)
                .setIntent(open)
                .setLongLived(true)
                .setLocusId(new LocusIdCompat(idOf(chatId)))
                .setCategories(Collections.singleton(SHARE_CATEGORY));
        if (!group) b.setPerson(new Person.Builder().setName(label).setKey(chatId).setIcon(icon).build());
        else b.setIsConversation();
        return b.build();
    }

    /** Кругла аватарка (кеш у пам'яті). З головного потоку — лише з кешу. */
    @Nullable
    public static Bitmap avatar(Context c, String chatId, @Nullable String url, String name) {
        Bitmap hit = chatId != null ? AVATARS.get(chatId) : null;
        if (hit != null) return hit;
        if (Looper.myLooper() == Looper.getMainLooper()) return null;
        return avatarBlocking(c, chatId, url, name);
    }

    private static Bitmap avatarBlocking(Context c, String chatId, @Nullable String url, String name) {
        Bitmap hit = chatId != null ? AVATARS.get(chatId) : null;
        if (hit != null) return hit;
        Bitmap out = null;
        if (url != null && !url.isEmpty()) {
            try {
                Bitmap src = Glide.with(c).asBitmap().load(url).centerCrop().submit(192, 192).get();
                out = circle(src);
            } catch (Throwable ignored) { }
        }
        if (out == null) out = letter(name);
        if (chatId != null) AVATARS.put(chatId, out);
        return out;
    }

    private static Bitmap circle(Bitmap src) {
        int s = Math.min(src.getWidth(), src.getHeight());
        Bitmap out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        cv.drawCircle(s / 2f, s / 2f, s / 2f, p);
        return out;
    }

    /** Без фото — коло з першою літерою (колір — від імені, щоб у кожного чату був свій). */
    private static Bitmap letter(String name) {
        int s = 192;
        Bitmap out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        int[] palette = {0xFF6C4CF1, 0xFF2F7BF5, 0xFF12A383, 0xFFE0802B, 0xFFD9466F, 0xFF8E44AD};
        String n = name != null && !name.trim().isEmpty() ? name.trim() : "L";
        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(palette[Math.abs(n.hashCode()) % palette.length]);
        cv.drawCircle(s / 2f, s / 2f, s / 2f, bg);
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(0xFFFFFFFF);
        t.setTextSize(s * 0.46f);
        t.setTextAlign(Paint.Align.CENTER);
        t.setFakeBoldText(true);
        String ch = n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT);
        Paint.FontMetrics fm = t.getFontMetrics();
        cv.drawText(ch, s / 2f, s / 2f - (fm.ascent + fm.descent) / 2f, t);
        return out;
    }

    /** Чат видалено / вийшли з акаунта — прибрати ярлики. */
    public static void clearAll(Context c) {
        lastSig = null;
        AVATARS.evictAll();
        try { ShortcutManagerCompat.removeAllDynamicShortcuts(c.getApplicationContext()); } catch (Throwable ignored) { }
    }

    static Set<String> categories() { return Collections.singleton(SHARE_CATEGORY); }
}
