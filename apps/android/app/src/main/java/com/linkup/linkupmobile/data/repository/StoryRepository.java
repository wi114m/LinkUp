package com.linkup.linkupmobile.data.repository;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.api.MediaUploader;
import com.linkup.linkupmobile.utils.L;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Історії (як у Telegram): фото чи відео на 24 години, бачать ті, з ким є особистий чат.
 * Сервер — Edge Function «stories» (feed / post / view / viewers / delete).
 */
public final class StoryRepository {

    public static final String FN = "stories";
    /** Відео в історії — не довше за хвилину й не більше 50 МБ. */
    public static final long MAX_VIDEO_MS = 60_000L;
    public static final long MAX_VIDEO_BYTES = 50L * 1024 * 1024;

    private StoryRepository() { }

    public static final class Story {
        public String id, mediaUrl, mediaType, caption, createdAt;
        public boolean seen;
        public int views;
        public boolean isVideo() { return "video".equals(mediaType); }
    }

    public static final class StoryUser {
        public String userId, name, avatarUrl;
        public boolean me, allSeen;
        public final List<Story> stories = new ArrayList<>();

        /** Перша непереглянута (з неї й починаємо перегляд), інакше — перша. */
        public int firstUnseen() {
            for (int i = 0; i < stories.size(); i++) if (!stories.get(i).seen) return i;
            return 0;
        }
    }

    public interface FeedCallback {
        void onFeed(@NonNull List<StoryUser> users);
        /** notDeployed — на сервері ще немає функції «stories». */
        void onError(@NonNull String message, boolean notDeployed);
    }

    public interface Done {
        void ok();
        void fail(@NonNull String message);
    }

    public interface ViewersCallback {
        void onViewers(@NonNull List<String[]> viewers); // {userId, name, avatarUrl, viewedAt}
        void onError(@NonNull String message);
    }

    /** Функції немає (ще не задеплоєна) або стара версія без потрібної дії. */
    static boolean notDeployed(int status, String error) {
        String e = error == null ? "" : error.toLowerCase();
        return status == 404 || e.contains("not found") && e.contains("function") || e.contains("unknown action");
    }

    private static String explain(int status, String error) {
        if (notDeployed(status, error)) return L.t("Історії ще не ввімкнені на сервері");
        if (error != null && error.contains("TOO_MANY_STORIES")) return L.t("Забагато історій за добу");
        return error == null || error.isEmpty() ? L.t("Не вдалося") : error;
    }

    public static void feed(FeedCallback cb) {
        EdgeClient.action(FN, "feed", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) {
                List<StoryUser> out = new ArrayList<>();
                JsonArray users = r.has("users") && r.get("users").isJsonArray() ? r.getAsJsonArray("users") : new JsonArray();
                for (JsonElement e : users) {
                    if (!e.isJsonObject()) continue;
                    JsonObject o = e.getAsJsonObject();
                    StoryUser u = new StoryUser();
                    u.userId = str(o, "userId");
                    u.name = str(o, "name");
                    u.avatarUrl = str(o, "avatarUrl");
                    u.me = bool(o, "me");
                    u.allSeen = bool(o, "allSeen");
                    JsonArray st = o.has("stories") && o.get("stories").isJsonArray() ? o.getAsJsonArray("stories") : new JsonArray();
                    for (JsonElement se : st) {
                        if (!se.isJsonObject()) continue;
                        JsonObject so = se.getAsJsonObject();
                        Story s = new Story();
                        s.id = str(so, "id");
                        s.mediaUrl = str(so, "mediaUrl");
                        s.mediaType = str(so, "mediaType");
                        s.caption = str(so, "caption");
                        s.createdAt = str(so, "createdAt");
                        s.seen = bool(so, "seen");
                        s.views = so.has("views") && so.get("views").isJsonPrimitive() ? so.get("views").getAsInt() : 0;
                        if (s.id != null && s.mediaUrl != null) u.stories.add(s);
                    }
                    if (u.userId != null && !u.stories.isEmpty()) out.add(u);
                }
                cb.onFeed(out);
            }
            @Override public void onError(int status, @NonNull String error) {
                cb.onError(explain(status, error), notDeployed(status, error));
            }
        });
    }

    public static void view(String storyId) {
        EdgeClient.action(FN, "view", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) { }
            @Override public void onError(int status, @NonNull String error) { }
        }, "storyId", storyId);
    }

    public static void delete(String storyId, Done cb) {
        EdgeClient.action(FN, "delete", simple(cb), "storyId", storyId);
    }

    public static void viewers(String storyId, ViewersCallback cb) {
        EdgeClient.action(FN, "viewers", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) {
                List<String[]> out = new ArrayList<>();
                if (r.has("viewers") && r.get("viewers").isJsonArray())
                    for (JsonElement e : r.getAsJsonArray("viewers")) {
                        if (!e.isJsonObject()) continue;
                        JsonObject o = e.getAsJsonObject();
                        out.add(new String[]{str(o, "userId"), str(o, "name"), str(o, "avatarUrl"), str(o, "viewedAt")});
                    }
                cb.onViewers(out);
            }
            @Override public void onError(int status, @NonNull String error) { cb.onError(explain(status, error)); }
        }, "storyId", storyId);
    }

    /** Завантажити фото/відео й опублікувати історію. */
    public static void publish(Context c, ChatRepository repo, Uri uri, boolean video, @Nullable String caption, Done cb) {
        MediaUploader.UploadCallback up = new MediaUploader.UploadCallback() {
            @Override public void onSuccess(@NonNull String url) {
                EdgeClient.action(FN, "post", simple(cb), "mediaUrl", url, "mediaType", video ? "video" : "image",
                        "caption", caption == null || caption.trim().isEmpty() ? null : caption.trim());
            }
            @Override public void onError(@NonNull String message) { cb.fail(message); }
        };
        if (!video) { repo.uploadImage(c, uri, up); return; }
        Context app = c.getApplicationContext();
        android.os.Handler main = new android.os.Handler(android.os.Looper.getMainLooper());
        new Thread(() -> {
            byte[] data = null;
            String err = null;
            try (InputStream in = app.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new java.io.IOException();
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[64 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) {
                    bo.write(buf, 0, n);
                    if (bo.size() > MAX_VIDEO_BYTES) { err = L.t("Відео завелике — до 50 МБ"); break; }
                }
                if (err == null) data = bo.toByteArray();
            } catch (Throwable t) {
                err = L.t("Не вдалося прочитати відео");
            }
            final byte[] bytes = data;
            final String e = err;
            String mime = app.getContentResolver().getType(uri);
            final String m = mime != null && mime.startsWith("video/") ? mime : "video/mp4";
            main.post(() -> {
                if (bytes == null) { cb.fail(e != null ? e : L.t("Не вдалося прочитати відео")); return; }
                String ext = m.endsWith("webm") ? ".webm" : m.endsWith("quicktime") ? ".mov" : ".mp4";
                MediaUploader.upload(bytes, "story_" + System.currentTimeMillis() + ext, m, MediaUploader.FOLDER_CHAT, true, up);
            });
        }, "lu-story").start();
    }

    private static EdgeClient.ResultCallback simple(Done cb) {
        return new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) { cb.ok(); }
            @Override public void onError(int status, @NonNull String error) { cb.fail(explain(status, error)); }
        };
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() ? o.get(k).getAsString() : null;
    }

    private static boolean bool(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsBoolean();
    }
}
