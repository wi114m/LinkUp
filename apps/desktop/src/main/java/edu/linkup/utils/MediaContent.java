package edu.linkup.utils;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Фото/відео в content (сумісно з мобільним LinkUp 1.6.1):
 * <pre>
 *   IMAGE:url|name|caption|album
 *   VIDEO:url|name|caption|album
 * </pre>
 * caption — URL-кодований UTF-8 (пробіли як %20), може бути порожнім; album — коротке id (латиниця/цифри).
 * Старий формат IMAGE:url|name теж розбирається (caption і album порожні).
 */
public record MediaContent(boolean video, String url, String name, String caption, String album) {

    /** null — це не фото/відео. */
    public static MediaContent parse(String content) {
        if (content == null) return null;
        boolean video;
        if (content.startsWith("IMAGE:")) video = false;
        else if (content.startsWith("VIDEO:")) video = true;
        else return null;
        String[] p = content.substring(6).split("\\|", -1);
        String url = p.length > 0 ? p[0] : "";
        String name = p.length > 1 ? p[1] : "";
        String caption = p.length > 2 ? decode(p[2]) : "";
        String album = p.length > 3 ? p[3].trim() : "";
        return new MediaContent(video, url, name, caption, album);
    }

    public boolean hasCaption() { return caption != null && !caption.isBlank(); }

    public boolean hasAlbum() { return album != null && !album.isEmpty(); }

    /** Зібрати content. Порожні caption/album у кінці не дописуються (короткий старий формат). */
    public static String build(boolean video, String url, String name, String caption, String album) {
        String safeName = name == null ? "" : name.replace('|', '_');
        StringBuilder sb = new StringBuilder(video ? "VIDEO:" : "IMAGE:").append(url).append('|').append(safeName);
        boolean hasCap = caption != null && !caption.isBlank();
        boolean hasAlb = album != null && !album.isBlank();
        if (hasCap || hasAlb) sb.append('|').append(hasCap ? encode(caption.strip()) : "");
        if (hasAlb) sb.append('|').append(album);
        return sb.toString();
    }

    /** Те саме повідомлення з новим підписом (для редагування). */
    public String withCaption(String newCaption) {
        return build(video, url, name, newCaption, album);
    }

    /** Нове коротке id альбому. */
    public static String newAlbumId() {
        return Long.toString(System.currentTimeMillis(), 36) + Integer.toString((int) (Math.random() * 1296), 36);
    }

    /** Прев'ю для списку чатів / сповіщень: «📷 підпис» / «🎬 підпис», без підпису — null. */
    public String captionPreview() {
        if (!hasCaption()) return null;
        return (video ? "🎬 " : "📷 ") + caption.replace('\n', ' ').trim();
    }

    public static boolean isImageFile(String fileName) {
        String n = fileName.toLowerCase(Locale.ROOT);
        return n.endsWith(".png") || n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".gif")
                || n.endsWith(".bmp") || n.endsWith(".jfif");
    }

    public static boolean isVideoFile(String fileName) {
        String n = fileName.toLowerCase(Locale.ROOT);
        return n.endsWith(".mp4") || n.endsWith(".m4v");
    }

    /** Кадр-прев'ю відео з Cloudinary (так само, як у бульбашці відео). */
    public static String videoThumbnail(String videoUrl) {
        String t = videoUrl;
        int dot = t.lastIndexOf('.');
        t = dot > t.lastIndexOf('/') ? t.substring(0, dot) + ".jpg" : t + ".jpg";
        t = t.replace("f_mp4", "f_jpg");
        if (t.contains("/upload/") && !t.contains("/upload/so_auto/")) t = t.replace("/upload/", "/upload/so_auto/");
        return t;
    }

    private static String decode(String s) {
        if (s == null || s.isEmpty()) return "";
        try {
            return URLDecoder.decode(s.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return s;
        }
    }

    private static String encode(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
