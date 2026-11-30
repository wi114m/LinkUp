package com.linkup.linkupmobile.data.repository;

import com.linkup.linkupmobile.utils.L;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;

import com.google.gson.JsonObject;
import com.linkup.linkupmobile.data.api.CloudinaryUploader;
import com.linkup.linkupmobile.data.api.EdgeClient;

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
        final String key = "api_" + EdgeClient.getMyUserId() + "_" + fn + "_" + action + "_"
                + Integer.toHexString(java.util.Arrays.deepToString(kv).hashCode());
        final boolean[] net = {false};
        final String[] shown = {null};
        com.linkup.linkupmobile.utils.LocalCache.IO.execute(() -> {
            String raw = com.linkup.linkupmobile.utils.LocalCache.read(key);
            if (raw == null) return;
            try {
                JsonObject o = com.google.gson.JsonParser.parseString(raw).getAsJsonObject();
                EdgeClient.main(() -> {
                    if (net[0]) return;
                    shown[0] = raw;
                    if (ok != null) ok.run(o);
                });
            } catch (Exception ignored) { }
        });
        call(fn, action, r -> {
            net[0] = true;
            String fresh = r.toString();
            com.linkup.linkupmobile.utils.LocalCache.put(key, fresh);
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
        call(EdgeClient.FN_PROFILE, action, ok, err, kv);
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
        if (e.contains("PREMIUM_REQUIRED")) return L.t("Потрібен LinkUp Premium");
        if (e.contains("Invalid tag")) return L.t("Тег: латинські літери, цифри, _ . - (2–32 символи)");
        if (e.contains("INVALID_NAME")) return L.t("Ім'я: літери, цифри й знаки _ . ' ! ? ( ) -");
        if (e.contains("PROFANITY")) return L.t("Без нецензурних слів, будь ласка");
        if (e.toLowerCase().contains("taken") || e.contains("TAG_TAKEN")) return L.t("Цей тег уже зайнятий");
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
            android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
            if (data == null) {
                main.post(() -> err.run(L.t("Не вдалося обробити зображення")));
                return;
            }
            main.post(() -> CloudinaryUploader.upload(data, "image.jpg", "image/jpeg", CloudinaryUploader.FOLDER_AVATARS,
                    new CloudinaryUploader.UploadCallback() {
                        @Override public void onSuccess(@NonNull String url) { ok.run(url); }
                        @Override public void onError(@NonNull String message) { err.run(message); }
                    }));
        }).start();
    }

    /** Файл як є (GIF для Premium-аватара/банера), до 15 МБ. */
    /** Cloudinary Free: картинки до 10 МБ (з невеликим запасом). */
    private static final int GIF_LIMIT = 9_700_000;

    public static void uploadRaw(Context context, Uri uri, String mime, String name, UrlOk ok, Err err) {
        new Thread(() -> {
            byte[] data = null;
            String problem = null;
            try (java.io.InputStream in = context.getContentResolver().openInputStream(uri)) {
                java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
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
            // GIF більший за ліміт Cloudinary (10 МБ) — зменшуємо тут, у фоні (аватар ~480 px, банер ~960 px)
            if (data != null && "image/gif".equals(mime) && data.length > GIF_LIMIT) {
                byte[] small = com.linkup.linkupmobile.utils.GifShrink.fit(context, data,
                        name != null && name.startsWith("banner") ? 960 : 480, GIF_LIMIT);
                if (small == null) problem = L.t("GIF завеликий: не вдалося стиснути до 10 МБ. Спробуйте коротший");
                data = small;
            }
            final byte[] bytes = data;
            final String pr = problem;
            android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
            if (bytes == null) {
                main.post(() -> err.run(pr != null ? pr : L.t("Порожній файл")));
                return;
            }
            CloudinaryUploader.UploadCallback cb = new CloudinaryUploader.UploadCallback() {
                @Override public void onSuccess(@NonNull String url) { ok.run(url); }
                @Override public void onError(@NonNull String message) { err.run(message); }
            };
            if ("image/gif".equals(mime)) main.post(() -> CloudinaryUploader.uploadAnimated(bytes, name, CloudinaryUploader.FOLDER_AVATARS, cb));
            else main.post(() -> CloudinaryUploader.upload(bytes, name, mime, CloudinaryUploader.FOLDER_AVATARS, cb));
        }).start();
    }

    private static byte[] compress(Context context, Uri uri, int maxDim) throws java.io.IOException {
        android.graphics.Bitmap src = com.linkup.linkupmobile.utils.Perf.decode(context, uri, maxDim);
        if (src == null) return null;
        int w = src.getWidth(), h = src.getHeight();
        if (w > maxDim || h > maxDim) {
            float r = Math.min((float) maxDim / w, (float) maxDim / h);
            w = Math.round(w * r);
            h = Math.round(h * r);
        }
        android.graphics.Bitmap out = android.graphics.Bitmap.createScaledBitmap(src, w, h, true);
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        out.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, bos);
        return bos.toByteArray();
    }
}
