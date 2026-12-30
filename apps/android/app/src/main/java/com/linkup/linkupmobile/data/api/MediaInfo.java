package com.linkup.linkupmobile.data.api;

import com.linkup.linkupmobile.data.model.Poll;
import com.linkup.linkupmobile.utils.L;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Locale;

/**
 * Розбір медіа-повідомлень у форматі десктопа:
 *   IMAGE:url|name, WEBP:url|name, VIDEO:url|name, AUDIO:url|name, FILE:url|name,
 *   (фото й відео можуть мати ще два поля: IMAGE:url|name|підпис(url-кодований)|альбом —
 *    десктоп бере лише url, тож старі версії просто їх не бачать),
 *   VOICE:url|тривалістьМс|хвиля(hex), STICKER:URL:url | STICKER:file.png,
 *   CONTACT:id|ім'я|email|аватар|тег (url-кодовані), CALL:audio|video|статус|секунди.
 */
public final class MediaInfo {

    public enum Type { TEXT, IMAGE, STICKER, VIDEO, VOICE, AUDIO, FILE, CONTACT, CALL, CAPSULE, POLL }

    public Type type = Type.TEXT;
    public String url, name;
    /** Підпис до фото/відео (або null) і id альбому — кілька медіа, надісланих разом (або null). */
    public String caption, album;
    public long durationMs;
    public String wave;
    public String stickerLocal;
    public String contactId, contactName, contactEmail, contactAvatar;
    public boolean callVideo;
    public String callStatus;
    public int callSeconds;
    /** Капсула часу: коли відкривається (мс), чи вже відкрита, текст (лише відкритої). */
    public long capsuleAt;
    public boolean capsuleOpen;
    public String capsuleText;
    public Poll poll;

    private MediaInfo() { }

    public static MediaInfo parse(String raw) {
        MediaInfo m = new MediaInfo();
        if (raw == null) return m;
        try {
            if (raw.startsWith("IMAGE:") || raw.startsWith("WEBP:")) {
                m.type = Type.IMAGE;
                mediaFields(m, raw.substring(raw.indexOf(':') + 1));
            } else if (raw.startsWith("STICKER:")) {
                m.type = Type.STICKER;
                String s = raw.substring(8);
                if (s.startsWith("URL:")) m.url = s.substring(4);
                else m.stickerLocal = s;
            } else if (raw.startsWith("VIDEO:")) {
                m.type = Type.VIDEO;
                mediaFields(m, raw.substring(6));
            } else if (raw.startsWith("AUDIO:")) {
                m.type = Type.AUDIO;
                urlName(m, raw.substring(6));
            } else if (raw.startsWith("FILE:")) {
                m.type = Type.FILE;
                urlName(m, raw.substring(5));
            } else if (raw.startsWith("VOICE:")) {
                m.type = Type.VOICE;
                String[] p = raw.substring(6).split("\\|");
                m.url = p[0];
                if (p.length > 1) try { m.durationMs = Long.parseLong(p[1].trim()); } catch (NumberFormatException ignored) { }
                m.wave = p.length > 2 ? p[2] : null;
            } else if (raw.startsWith("CONTACT:")) {
                m.type = Type.CONTACT;
                String[] p = raw.substring(8).split("\\|", -1);
                m.contactId = p.length > 0 ? dec(p[0]) : "";
                m.contactName = p.length > 1 ? dec(p[1]) : "";
                m.contactEmail = p.length > 2 ? dec(p[2]) : "";
                m.contactAvatar = p.length > 3 ? dec(p[3]) : "";
            } else if (raw.startsWith("CAPSULE_OPEN:")) {
                m.type = Type.CAPSULE;
                m.capsuleOpen = true;
                String s = raw.substring(13);
                int i = s.indexOf('|');
                m.capsuleAt = iso(i >= 0 ? s.substring(0, i) : s);
                m.capsuleText = i >= 0 ? s.substring(i + 1) : "";
            } else if (raw.startsWith("CAPSULE:")) {
                m.type = Type.CAPSULE;
                m.capsuleAt = iso(raw.substring(8));
            } else if (raw.startsWith("POLL:")) {
                m.poll = Poll.parse(raw);
                if (m.poll != null) m.type = Type.POLL;
            } else if (raw.startsWith("CALL:")) {
                m.type = Type.CALL;
                String[] p = raw.substring(5).split("\\|", -1);
                m.callVideo = p.length > 0 && "video".equals(p[0]);
                m.callStatus = p.length > 1 ? p[1] : "ended";
                if (p.length > 2) try { m.callSeconds = Integer.parseInt(p[2].trim()); } catch (NumberFormatException ignored) { }
            }
        } catch (Exception e) {
            m.type = Type.TEXT;
        }
        return m;
    }

    public static boolean isMedia(String raw) {
        return parse(raw).type != Type.TEXT;
    }

    private static long iso(String s) {
        try { return OffsetDateTime.parse(s.trim()).toInstant().toEpochMilli(); }
        catch (Exception e) { try { return Instant.parse(s.trim()).toEpochMilli(); } catch (Exception e2) { return 0; } }
    }

    private static void urlName(MediaInfo m, String s) {
        int i = s.indexOf('|');
        m.url = i >= 0 ? s.substring(0, i) : s;
        m.name = i >= 0 ? s.substring(i + 1) : null;
        if (m.name != null && m.name.isEmpty()) m.name = null;
    }

    /** url|name|підпис|альбом — нові поля необов'язкові. */
    private static void mediaFields(MediaInfo m, String s) {
        String[] p = s.split("\\|", -1);
        m.url = p[0];
        m.name = p.length > 1 && !p[1].isEmpty() ? p[1] : null;
        if (p.length > 2) {
            String c = dec(p[2]);
            m.caption = c != null && !c.trim().isEmpty() ? c.trim() : null;
        }
        if (p.length > 3 && !p[3].trim().isEmpty()) m.album = p[3].trim();
    }

    /** Поля підпису й альбому для дописування до IMAGE:/VIDEO: ("" — нічого дописувати). */
    public static String extras(String caption, String album) {
        boolean c = caption != null && !caption.trim().isEmpty();
        boolean a = album != null && !album.isEmpty();
        if (!c && !a) return "";
        String enc = "";
        if (c) try { enc = URLEncoder.encode(caption.trim(), StandardCharsets.UTF_8.name()).replace("+", "%20"); } catch (Exception ignored) { }
        return "|" + enc + (a ? "|" + album : "");
    }

    /** Файл ще на телефоні (тимчасове повідомлення, що вантажиться). */
    public static boolean isLocal(String url) {
        return url != null && (url.startsWith("content:") || url.startsWith("file:"));
    }

    private static String dec(String s) {
        try {
            return URLDecoder.decode(s == null ? "" : s, StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return s;
        }
    }

    /**
     * Кадр-обкладинка відео: поруч із файлом під тим самим ім'ям .jpg. Cloudinary вирізав кадр сам
     * (so_auto), у сховище R2 його кладе телефон, що надіслав відео (MediaUploader.uploadVideoPoster).
     */
    public static String videoThumb(String url) {
        if (url == null) return null;
        if (isLocal(url)) return url; // Glide сам дістане кадр із локального відео
        String t = url;
        int q = t.indexOf('?');
        if (q >= 0) t = t.substring(0, q);
        int dot = t.lastIndexOf('.');
        int slash = t.lastIndexOf('/');
        t = dot > slash ? t.substring(0, dot) + ".jpg" : t + ".jpg";
        if (isCloudinary(t)) {
            t = t.replace("f_mp4", "f_jpg");
            if (t.contains("/upload/") && !t.contains("/upload/so_")) t = t.replace("/upload/", "/upload/so_auto/");
        }
        return t;
    }

    /** Голосові на Cloudinary зберігаються як .wav — програємо легший .mp3 (як десктоп). Інші сховища — як є. */
    public static String voicePlayUrl(String url) {
        if (url == null) return null;
        return isCloudinary(url) && url.toLowerCase(Locale.ROOT).endsWith(".wav") ? url.substring(0, url.length() - 4) + ".mp3" : url;
    }

    /** Старе сховище (до грудня 2026): ці файли зникли разом з акаунтом Cloudinary. */
    public static boolean isCloudinary(String url) {
        return url != null && url.startsWith("https://res.cloudinary.com/");
    }

    /** Хвиля голосового: 0..1 на кожен стовпчик; без даних — псевдовипадкова за url. */
    public static float[] waveBars(String wave, String seed, int bars) {
        float[] out = new float[bars];
        if (wave != null && !wave.isEmpty()) {
            int n = wave.length();
            for (int i = 0; i < bars; i++) {
                int idx = (int) ((long) i * n / bars);
                int d = Character.digit(wave.charAt(Math.min(idx, n - 1)), 16);
                out[i] = d < 0 ? 0.15f : Math.max(0.12f, d / 15f);
            }
            return out;
        }
        long h = seed != null ? seed.hashCode() : 7;
        for (int i = 0; i < bars; i++) {
            h = h * 6364136223846793005L + 1442695040888963407L;
            float r = ((h >>> 33) & 0xFFFF) / 65535f;
            out[i] = 0.2f + 0.8f * (0.5f + 0.5f * (float) Math.sin(i * 0.55)) * (0.4f + 0.6f * r);
        }
        return out;
    }

    public static String formatDuration(long ms) {
        long s = Math.max(0, ms / 1000);
        return s >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
                : String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    /** Розширення файлу для значка (PDF, ZIP, …). */
    public static String extension(String name) {
        if (name == null) return "FILE";
        int i = name.lastIndexOf('.');
        if (i < 0 || i == name.length() - 1) return "FILE";
        String e = name.substring(i + 1).toUpperCase();
        return e.length() > 4 ? e.substring(0, 4) : e;
    }

    /** Заголовок дзвінка з погляду того, хто дивиться (mine — я дзвонив). Логіка як на десктопі. */
    public String callTitle(boolean mine) {
        if ("ended".equals(callStatus)) {
            if (mine) return callVideo ? L.t("Вихідний відеодзвінок") : L.t("Вихідний дзвінок");
            return callVideo ? L.t("Вхідний відеодзвінок") : L.t("Вхідний дзвінок");
        }
        if ("declined".equals(callStatus)) return L.t("Відхилений дзвінок");
        if (!mine) return L.t("Пропущений дзвінок");
        switch (callStatus == null ? "" : callStatus) {
            case "canceled": return L.t("Скасований дзвінок");
            case "missed": return L.t("Без відповіді");
            case "busy": return L.t("Лінія зайнята");
            default: return L.t("Не вдалося з'єднатися");
        }
    }

    public boolean callOk() {
        return "ended".equals(callStatus);
    }
}
