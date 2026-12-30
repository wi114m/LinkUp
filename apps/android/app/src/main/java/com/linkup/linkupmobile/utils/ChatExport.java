package com.linkup.linkupmobile.utils;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.data.api.ContentFormat;
import com.linkup.linkupmobile.data.api.MediaInfo;
import com.linkup.linkupmobile.data.model.Message;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Function;

/**
 * Експорт історії чату: TXT — щоб читати (дата, автор, текст; медіа — посиланням),
 * JSON — резервна копія з усіма полями, які знає застосунок. Чиста логіка — ChatExportTest.
 */
public final class ChatExport {

    private ChatExport() { }

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    /** Ім'я файлу без недозволених символів: LinkUp_<назва>_<yyyy-MM-dd>.<ext> */
    public static String fileName(String chatName, String isoDate, String ext) {
        String n = chatName == null ? "" : chatName.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "").trim().replaceAll("\\s+", "_");
        if (n.length() > 40) n = n.substring(0, 40);
        if (n.isEmpty()) n = "chat";
        return "LinkUp_" + n + "_" + isoDate + "." + ext;
    }

    /** Що показати замість тексту: звичайний текст, підпис до медіа або «📷 Фото: url». */
    public static String body(Message m) {
        String raw = m.getRaw() != null ? m.getRaw() : m.getContent();
        if (raw == null) return "";
        MediaInfo mi = MediaInfo.parse(raw);
        if (mi.type == null || mi.type == MediaInfo.Type.TEXT) return m.getContent() != null ? m.getContent() : raw;
        String label = ContentFormat.displayText(raw);
        boolean hasUrl = mi.url != null && !mi.url.isEmpty() && !MediaInfo.isLocal(mi.url);
        return hasUrl ? label + " — " + mi.url : label;
    }

    /** TXT: заголовок, потім по днях; name — ім'я автора за id (null — з повідомлення). */
    public static String text(String chatName, List<Message> list, Function<String, String> name, ZoneId zone) {
        StringBuilder b = new StringBuilder();
        b.append("LinkUp — ").append(chatName != null ? chatName : "").append('\n');
        b.append(L.t("Повідомлень:")).append(' ').append(list.size()).append("\n\n");
        String lastDay = null;
        for (Message m : list) {
            if (m.getId() != null && m.getId().startsWith("temp_")) continue;
            OffsetDateTime t = parse(m.getCreatedAt());
            if (t != null) {
                String day = t.atZoneSameInstant(zone).format(DAY);
                if (!day.equals(lastDay)) {
                    if (lastDay != null) b.append('\n');
                    b.append("—— ").append(day).append(" ——\n");
                    lastDay = day;
                }
            }
            String who = name != null ? name.apply(m.getSenderId()) : null;
            if (who == null || who.isEmpty()) who = m.getSenderName() != null ? m.getSenderName() : "?";
            b.append('[').append(t != null ? t.atZoneSameInstant(zone).format(TIME) : "--:--").append("] ")
                    .append(who).append(": ").append(body(m));
            if (m.isEdited()) b.append(' ').append(L.t("(ред.)"));
            b.append('\n');
        }
        return b.toString();
    }

    /** JSON: { app, version, chat, exported_at, messages: [{id, sender_id, sender_name, created_at, content, reply_to, edited}] } */
    public static JsonObject json(String chatId, String chatName, String exportedAt, List<Message> list) {
        JsonObject o = new JsonObject();
        o.addProperty("app", "LinkUp");
        o.addProperty("version", 1);
        JsonObject chat = new JsonObject();
        chat.addProperty("id", chatId);
        chat.addProperty("name", chatName);
        o.add("chat", chat);
        o.addProperty("exported_at", exportedAt);
        JsonArray arr = new JsonArray();
        for (Message m : list) {
            if (m.getId() == null || m.getId().startsWith("temp_")) continue;
            JsonObject x = new JsonObject();
            x.addProperty("id", m.getId());
            x.addProperty("sender_id", m.getSenderId());
            x.addProperty("sender_name", m.getSenderName());
            x.addProperty("created_at", m.getCreatedAt());
            x.addProperty("content", m.getRaw() != null ? m.getRaw() : m.getContent());
            if (m.getReplyToId() != null) x.addProperty("reply_to", m.getReplyToId());
            if (m.isEdited()) x.addProperty("edited", true);
            arr.add(x);
        }
        o.add("messages", arr);
        return o;
    }

    private static OffsetDateTime parse(String iso) {
        if (iso == null || iso.isEmpty()) return null;
        try { return OffsetDateTime.parse(iso); } catch (Exception e) { return null; }
    }
}
