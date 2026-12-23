package edu.linkup.utils;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Історії: фото чи відео на 24 години, бачать ті, з ким є особистий чат (функція stories).
 * Методи з мережею блокують потік — викликати лише з фону.
 */
public final class Stories {

    private Stories() { }

    private static final String FN = "stories";
    public static final int MAX_CAPTION = 200;
    /** Як на телефоні: історію дивляться всі контакти, тож файл має бути невеликим. */
    public static final long MAX_VIDEO_BYTES = 15L * 1024 * 1024;
    public static final double MAX_VIDEO_SECONDS = 60.5;

    public static final class Story {
        public final String id, mediaUrl, caption;
        public final boolean video;
        public final OffsetDateTime createdAt;
        public final int views;
        public boolean seen;

        Story(String id, String mediaUrl, boolean video, String caption, OffsetDateTime createdAt, boolean seen, int views) {
            this.id = id;
            this.mediaUrl = mediaUrl;
            this.video = video;
            this.caption = caption;
            this.createdAt = createdAt;
            this.seen = seen;
            this.views = views;
        }
    }

    public record Author(String userId, String name, String avatarUrl, boolean me, List<Story> stories) {
        /** З неї починаємо перегляд: перша непереглянута, інакше найперша. */
        public int firstUnseen() {
            for (int i = 0; i < stories.size(); i++) if (!stories.get(i).seen) return i;
            return 0;
        }

        public boolean allSeen() { return stories.stream().allMatch(s -> s.seen); }
    }

    public record Viewer(String userId, String name) { }

    public static List<Author> feed() throws Exception { return parse(EdgeFunctionClient.action(FN, "feed")); }

    static List<Author> parse(Map<String, Object> r) {
        List<Author> out = new ArrayList<>();
        if (!(r.get("users") instanceof List<?> users)) return out;
        for (Object x : users) {
            if (!(x instanceof Map<?, ?> u)) continue;
            List<Story> list = new ArrayList<>();
            if (u.get("stories") instanceof List<?> all) for (Object y : all) {
                if (!(y instanceof Map<?, ?> s) || str(s, "id") == null || str(s, "mediaUrl") == null) continue;
                list.add(new Story(str(s, "id"), str(s, "mediaUrl"), "video".equals(s.get("mediaType")), str(s, "caption"),
                        time(str(s, "createdAt")), Boolean.TRUE.equals(s.get("seen")), s.get("views") instanceof Number n ? n.intValue() : 0));
            }
            if (str(u, "userId") != null && !list.isEmpty()) {
                String name = str(u, "name");
                out.add(new Author(str(u, "userId"), name == null ? "LinkUp" : name, str(u, "avatarUrl"), Boolean.TRUE.equals(u.get("me")), list));
            }
        }
        return out;
    }

    private static String str(Map<?, ?> m, String k) {
        return m.get(k) instanceof String s && !s.isBlank() ? s : null;
    }

    private static OffsetDateTime time(String s) {
        try { return s == null ? null : OffsetDateTime.parse(s); } catch (Exception e) { return null; }
    }

    public static void view(String storyId) { EdgeFunctionClient.actionOk(FN, "view", "storyId", storyId); }

    public static boolean delete(String storyId) { return EdgeFunctionClient.actionOk(FN, "delete", "storyId", storyId); }

    public static List<Viewer> viewers(String storyId) throws Exception {
        List<Viewer> out = new ArrayList<>();
        if (EdgeFunctionClient.action(FN, "viewers", "storyId", storyId).get("viewers") instanceof List<?> all)
            for (Object x : all) if (x instanceof Map<?, ?> v) out.add(new Viewer(str(v, "userId"), str(v, "name")));
        return out;
    }

    /** @return null — опубліковано, інакше пояснення для людини */
    public static String publish(java.io.File file, boolean video, String caption, MediaUploader.Progress progress) {
        try {
            java.io.File ready = video ? file : CompressionUtils.prepareForUpload(file, true);
            String url = MediaUploader.getInstance().upload(ready, "chat-files", progress);
            EdgeFunctionClient.action(FN, "post", "mediaUrl", url, "mediaType", video ? "video" : "image",
                    "caption", caption == null || caption.isBlank() ? null : caption.trim());
            return null;
        } catch (MediaUploader.UploadException e) {
            return e.getMessage();
        } catch (Exception e) {
            if (String.valueOf(e.getMessage()).contains("TOO_MANY_STORIES"))
                return I18n.tr("story.too_many", "Забагато історій за добу");
            return I18n.tr("create_group.err_generic", "Не вдалося. Спробуйте ще раз.");
        }
    }

    /** «щойно», «5 хв», «3 год». */
    public static String ago(OffsetDateTime at, OffsetDateTime now) {
        if (at == null) return "";
        long m = Math.max(0, java.time.Duration.between(at, now).toMinutes());
        if (m < 1) return I18n.tr("story.now", "щойно");
        return m < 60 ? I18n.f("story.min", "{0} хв", m) : I18n.f("story.hour", "{0} год", m / 60);
    }
}
