package com.linkup.linkupmobile.data.repository;

import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.NonNull;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.api.MediaUploader;
import com.linkup.linkupmobile.utils.GifShrink;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LocalCache;
import com.linkup.linkupmobile.utils.Perf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Locale;

/**
 * Налаштування акаунта через Edge Functions — ті самі дії, що й у десктопі (SupabaseService):
 * user-profile: me, update, update-identity, check-tag, security-status, 2fa-*, enable/disable-app-lock, set-privacy;
 * auth: sessions, revoke-session, logout-others; chat-actions: blocked-list, unblock-user.
 */
public final class SettingsRepository {

    public interface Ok { void run(@NonNull JsonObject r); }
    public interface Err { void run(@NonNull String message); }
    public interface UrlOk { void run(@NonNull String url); }

    private SettingsRepository() { }

    public static void call(String fn, String action, Ok ok, Err err, Object... kv) {
        EdgeClient.action(fn, action, new EdgeClient.ResultCallback() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                if (ok != null) ok.run(r);
            }

            @Override
            public void onError(int status, @NonNull String error) {
                if (err != null) err.run(human(status, error));
            }
        }, kv);
    }

    /**
     * Як call, але спершу миттєво віддає збережену відповідь (якщо є), потім — свіжу з сервера, і зберігає її.
     * Якщо свіжа нічим не відрізняється від збереженої, вдруге не викликається (без зайвого перемальовування).
     * Помилку мережі показуємо лише тоді, коли збереженого не було.
     */
    public static void cached(String fn, String action, Ok ok, Err err, Object... kv) {
        final String key = cacheKey(fn, action, kv);
        final int edits = profileEdits;
        final boolean[] net = {false};
        final String[] shown = {null};
        LocalCache.IO.execute(() -> {
            String raw = LocalCache.read(key);
            if (raw == null) return;
            try {
                JsonObject o = JsonParser.parseString(raw).getAsJsonObject();
                EdgeClient.main(() -> {
                    if (net[0]) return;
                    shown[0] = raw;
                    if (ok != null) ok.run(o);
                });
            } catch (Exception ignored) { }
        });
        call(fn, action, r -> {
            net[0] = true;
            if (EdgeClient.FN_PROFILE.equals(fn) && edits != profileEdits) { // відповідь старіша за збережену зміну
                cached(fn, action, ok, err, kv);
                return;
            }
            String fresh = r.toString();
            LocalCache.put(key, fresh);
            if (fresh.equals(shown[0])) return;
            if (ok != null) ok.run(r);
        }, e -> {
            net[0] = true;
            if (shown[0] == null && err != null) err.run(e);
        }, kv);
    }

    public static void cachedProfile(String action, Ok ok, Err err, Object... kv) {
        cached(EdgeClient.FN_PROFILE, action, ok, err, kv);
    }

    public static void profile(String action, Ok ok, Err err, Object... kv) {
        call(EdgeClient.FN_PROFILE, action, r -> {
            if (action.startsWith("update")) {
                profileEdits++;
                if ("update-style".equals(action) && kv.length == 2) cacheStyle(kv[1]);
            }
            if (ok != null) ok.run(r);
        }, err, kv);
    }

    /** Скільки разів профіль змінено: запит, відправлений до зміни, не має повернути старий вигляд. */
    private static volatile int profileEdits;

    private static String cacheKey(String fn, String action, Object... kv) {
        return "api_" + EdgeClient.getMyUserId() + "_" + fn + "_" + action + "_"
                + Integer.toHexString(Arrays.deepToString(kv).hashCode());
    }

    /** Нове оформлення — одразу й у збережену копію профілю, інакше наступний екран на мить показав би старе. */
    private static void cacheStyle(Object style) {
        final String key = cacheKey(EdgeClient.FN_PROFILE, "me");
        final String json = String.valueOf(style); // JsonObject або JsonNull
        LocalCache.IO.execute(() -> {
            String raw = LocalCache.read(key);
            if (raw == null) return;
            try {
                JsonObject o = JsonParser.parseString(raw).getAsJsonObject();
                o.getAsJsonObject("user").add("profile_style", JsonParser.parseString(json));
                LocalCache.write(key, o.toString());
            } catch (Exception ignored) { }
        });
    }

    /** Коди помилок сервера → зрозумілий текст. */
    public static String human(int status, String e) {
        if (status == EdgeClient.STATUS_NETWORK) return L.t("Немає з'єднання з сервером");
        if (e == null) return L.t("Щось пішло не так");
        if (e.contains("WRONG_PASSWORD")) return L.t("Невірний пароль");
        if (e.contains("PASSWORD_TOO_SHORT")) return L.t("Пароль має бути щонайменше 6 символів");
        if (e.contains("PASSWORD_TOO_LONG")) return L.t("Пароль задовгий");
        if (e.contains("TWO_FACTOR_ALREADY_ENABLED")) return L.t("Хмарний пароль уже ввімкнено");
        if (e.contains("WRONG_PIN")) return L.t("Невірний код-пароль");
        if (e.contains("PIN_REQUIRED")) return L.t("Введіть поточний код-пароль");
        if (e.contains("PIN must be")) return L.t("Код-пароль — від 4 до 8 цифр");
        if (e.contains("DECOR_LOCKED")) return L.t("Цю прикрасу ще треба вибити з боксу за серію");
        if (e.contains("PREMIUM_REQUIRED")) return L.t("Потрібен LinkUp Premium");
        if (e.contains("Invalid tag")) return L.t("Тег: латинські літери, цифри, _ . - (2–32 символи)");
        if (e.contains("INVALID_NAME")) return L.t("Ім'я: літери, цифри й знаки _ . ' ! ? ( ) -");
        if (e.contains("PROFANITY")) return L.t("Без нецензурних слів, будь ласка");
        if (e.toLowerCase(Locale.ROOT).contains("taken") || e.contains("TAG_TAKEN")) return L.t("Цей тег уже зайнятий");
        return e;
    }

    /** Стискає зображення і вантажить у Cloudinary (avatars). maxDim — найбільша сторона. */
    public static void uploadImage(Context context, Uri uri, int maxDim, UrlOk ok, Err err) {
        new Thread(() -> {
            byte[] bytes;
            try {
                bytes = compress(context, uri, maxDim);
            } catch (Exception e) {
                bytes = null;
            }
            final byte[] data = bytes;
            Handler main = new Handler(Looper.getMainLooper());
            if (data == null) {
                main.post(() -> err.run(L.t("Не вдалося обробити зображення")));
                return;
            }
            main.post(() -> MediaUploader.upload(data, "image.jpg", "image/jpeg", MediaUploader.FOLDER_AVATARS,
                    new MediaUploader.UploadCallback() {
                        @Override public void onSuccess(@NonNull String url) { ok.run(url); }
                        @Override public void onError(@NonNull String message) { err.run(message); }
                    }));
        }).start();
    }

    /** Файл як є (GIF для Premium-аватара/банера), до 15 МБ. */
    /** Сховище приймає GIF до 5 МБ (місця — 1 ГБ на всіх). */
    private static final int GIF_LIMIT = 5_000_000;

    public static void uploadRaw(Context context, Uri uri, String mime, String name, UrlOk ok, Err err) {
        new Thread(() -> {
            byte[] data = null;
            String problem = null;
            try (InputStream in = context.getContentResolver().openInputStream(uri)) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while (in != null && (n = in.read(buf)) > 0) {
                    bos.write(buf, 0, n);
                    if (bos.size() > 40 * 1024 * 1024) { problem = L.t("Файл завеликий (до 40 МБ)"); break; }
                }
                if (problem == null) data = bos.toByteArray();
            } catch (Exception e) {
                problem = L.t("Не вдалося прочитати файл");
            }
            // GIF більший за ліміт сховища (5 МБ) — зменшуємо тут, у фоні (аватар ~480 px, банер ~960 px)
            if (data != null && "image/gif".equals(mime) && data.length > GIF_LIMIT) {
                byte[] small = GifShrink.fit(context, data,
                        name != null && name.startsWith("banner") ? 960 : 480, GIF_LIMIT);
                if (small == null) problem = L.t("GIF завеликий: не вдалося стиснути до 5 МБ. Спробуйте коротший");
                data = small;
            }
            final byte[] bytes = data;
            final String pr = problem;
            Handler main = new Handler(Looper.getMainLooper());
            if (bytes == null) {
                main.post(() -> err.run(pr != null ? pr : L.t("Порожній файл")));
                return;
            }
            MediaUploader.UploadCallback cb = new MediaUploader.UploadCallback() {
                @Override public void onSuccess(@NonNull String url) { ok.run(url); }
                @Override public void onError(@NonNull String message) { err.run(message); }
            };
            if ("image/gif".equals(mime)) main.post(() -> MediaUploader.uploadAnimated(bytes, name, MediaUploader.FOLDER_AVATARS, cb));
            else main.post(() -> MediaUploader.upload(bytes, name, mime, MediaUploader.FOLDER_AVATARS, cb));
        }).start();
    }

    private static byte[] compress(Context context, Uri uri, int maxDim) throws IOException {
        Bitmap src = Perf.decode(context, uri, maxDim);
        if (src == null) return null;
        int w = src.getWidth(), h = src.getHeight();
        if (w > maxDim || h > maxDim) {
            float r = Math.min((float) maxDim / w, (float) maxDim / h);
            w = Math.round(w * r);
            h = Math.round(h * r);
        }
        Bitmap out = Bitmap.createScaledBitmap(src, w, h, true);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        out.compress(Bitmap.CompressFormat.JPEG, 82, bos);
        return bos.toByteArray();
    }
}
