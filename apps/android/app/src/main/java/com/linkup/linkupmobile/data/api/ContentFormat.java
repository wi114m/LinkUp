package com.linkup.linkupmobile.data.api;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.data.model.Poll;
import com.linkup.linkupmobile.mesh.Envelope;
import com.linkup.linkupmobile.utils.AutoDelete;
import com.linkup.linkupmobile.utils.L;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Формат вмісту повідомлень, спільний з десктопом.
 * Сервер зберігає один рядок content; медіа кодуються префіксами:
 *   IMAGE:url|name, WEBP:url|name, VIDEO:url|name, AUDIO:url|name, FILE:url|name,
 *   VOICE:..., STICKER:URL:url | STICKER:file.png, CONTACT:..., CALL:..., SECRET_TTL:..., E2E:...
 */
public final class ContentFormat {

    public static final String PHOTO_PLACEHOLDER = L.t("📷 Фото");
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private ContentFormat() { }

    /** Формує content для фото, як це робить десктоп. */
    public static String image(String url, String fileName) {
        return "IMAGE:" + url + "|" + (fileName != null ? fileName : "photo.jpg");
    }

    /** URL картинки з content (IMAGE/WEBP/STICKER:URL) або null. */
    public static String imageUrl(String content) {
        if (content == null) return null;
        if (content.startsWith("IMAGE:")) return firstPart(content.substring(6));
        if (content.startsWith("WEBP:")) return firstPart(content.substring(5));
        if (content.startsWith("STICKER:URL:")) return content.substring(12);
        return null;
    }

    /** Підпис фото/відео (або null). */
    public static String caption(String content) {
        if (content == null || !(content.startsWith("IMAGE:") || content.startsWith("VIDEO:"))) return null;
        return MediaInfo.parse(content).caption;
    }

    /** Текст для бульбашки: для картинок — підпис або плейсхолдер, для інших медіа — підпис. */
    public static String displayText(String content) {
        if (content == null) return "";
        String cap = caption(content);
        if (cap != null) return cap;
        if (imageUrl(content) != null) return PHOTO_PLACEHOLDER;
        return previewText(content);
    }

    /** Короткий текст для списку чатів і сповіщень. */
    public static String previewText(String content) {
        if (content == null) return null;
        String cap = caption(content);
        if (cap != null) return (content.startsWith("VIDEO:") ? "🎬 " : "📷 ") + cap;
        if (content.startsWith("IMAGE:") || content.startsWith("WEBP:")) return PHOTO_PLACEHOLDER;
        if (content.startsWith("STICKER:")) return L.t("🖼 Стікер");
        if (content.startsWith("VIDEO:")) return L.t("🎬 Відео");
        if (content.startsWith("AUDIO:")) return L.t("🎵 Аудіо");
        if (content.startsWith("VOICE:")) return L.t("🎤 Голосове повідомлення");
        if (content.startsWith("FILE:")) {
            String[] p = content.substring(5).split("\\|");
            return "📎 " + (p.length > 1 ? p[1] : L.t("Файл"));
        }
        if (content.startsWith("CONTACT:")) return L.t("👤 Контакт");
        if (content.startsWith("CAPSULE_OPEN:")) {
            int i = content.indexOf('|');
            String t = i >= 0 ? content.substring(i + 1).trim() : "";
            return "💌 " + (t.isEmpty() ? L.t("Капсула часу") : t);
        }
        if (content.startsWith("CAPSULE:")) return L.t("💌 Капсула часу");
        if (content.startsWith("POLL:")) {
            Poll p = Poll.parse(content);
            return "📊 " + (p != null ? p.question : L.t("Опитування"));
        }
        if (content.startsWith("CALL:")) return L.t("📞 Дзвінок");
        if (content.startsWith("SECRET_TTL:")) return L.t("⏱ Змінено таймер самознищення");
        if (content.startsWith(AutoDelete.PREFIX)) return AutoDelete.serviceText(content);
        if (content.startsWith("E2E:")) return L.t("🔒 Секретне повідомлення");
        if (content.startsWith("MESH:")) { // особисте з «Поруч», яке хтось доніс на сервер — розшифровуємо на телефоні
            String t = Envelope.openStored(EdgeClient.context(), content);
            return t != null ? "📡 " + t : L.t("📡 Повідомлення з «Поруч»");
        }
        return content;
    }

    private static String firstPart(String s) {
        int i = s.indexOf('|');
        return i >= 0 ? s.substring(0, i) : s;
    }

    /** ISO-час із сервера → локальний HH:mm. */
    public static String formatTime(String iso) {
        if (iso == null || iso.isEmpty()) return "";
        try {
            return OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()).format(HH_MM);
        } catch (Exception e) {
            return iso.length() >= 16 ? iso.substring(11, 16) : "";
        }
    }

    /** Повідомлення з відповіді messages/list (або sync/unread). */
    public static Message toMessage(JsonObject m) {
        String content = EdgeClient.str(m, "content");
        String img = imageUrl(content);
        Message msg = new Message(
                EdgeClient.str(m, "id"),
                EdgeClient.str(m, "sender_id"),
                displayText(content),
                formatTime(EdgeClient.str(m, "created_at")),
                EdgeClient.str(m, "sender_name"),
                EdgeClient.str(m, "avatar_url"),
                img,
                EdgeClient.bool(m, "is_read")
        );
        msg.setEdited(EdgeClient.bool(m, "is_edited"));
        msg.setChatId(EdgeClient.str(m, "chat_id"));
        msg.setCreatedAt(EdgeClient.str(m, "created_at"));
        msg.setRaw(content);
        msg.setReactions(parseReactions(m.get("reactions")));
        msg.setReplyToId(EdgeClient.str(m, "reply_to_message_id"));
        JsonElement rids = m.get("reply_to_message_ids"); // кілька цитат (новий сервер)
        if (rids != null && rids.isJsonArray()) {
            List<String> ids = new ArrayList<>();
            for (JsonElement e : rids.getAsJsonArray())
                if (e != null && e.isJsonPrimitive()) ids.add(e.getAsString());
            msg.setReplyToIds(ids);
        }
        msg.setMentionsMe(EdgeClient.bool(m, "mentions_me"));
        JsonElement fw = m.get("forwarded_from");
        if (fw != null && fw.isJsonObject()) {
            JsonObject f = fw.getAsJsonObject();
            msg.setForwardFrom(EdgeClient.str(f, "id"), EdgeClient.str(f, "name"));
        }
        return msg;
    }

    /** reactions: [{ emoji, count, mine, who[] }] */
    public static List<Message.Reaction> parseReactions(JsonElement e) {
        if (e == null || !e.isJsonArray()) return Collections.emptyList();
        List<Message.Reaction> out = new ArrayList<>();
        for (JsonElement x : e.getAsJsonArray()) {
            if (!x.isJsonObject()) continue;
            JsonObject o = x.getAsJsonObject();
            String emoji = EdgeClient.str(o, "emoji");
            if (emoji == null) continue;
            List<String> who = new ArrayList<>();
            JsonElement w = o.get("who");
            if (w != null && w.isJsonArray()) for (JsonElement n : w.getAsJsonArray()) if (!n.isJsonNull()) who.add(n.getAsString());
            out.add(new Message.Reaction(emoji, Math.max(1, EdgeClient.integer(o, "count")), EdgeClient.bool(o, "mine"), who));
        }
        return out;
    }
}
