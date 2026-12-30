package com.linkup.linkupmobile.data.model;

import com.linkup.linkupmobile.utils.MultiReply;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class Message {
    private String id;
    private String senderId;
    private String content;
    private String timestamp;

    private boolean isEdited = false;
    private String senderName;
    private String senderAvatarUrl;

    private String chatId;
    private String createdAt; // ISO-час із сервера

    // Поле для фотографій
    private String imageUrl;

    // Статус доставки
    private boolean isRead; // Чи прочитано (з БД)
    private int localStatus; // Для UI: Годинник, 1 галочка, 2 галочки

    // Бульбашка ще летить із поля вводу
    // Використовується, щоб сховати реальну бульбашку в RecyclerView, поки летить "клон"
    private boolean isAnimating = false;

    /** Реакція (як на десктопі): емодзі, скільки людей, чи моя, імена (до 10). */
    public static final class Reaction {
        public final String emoji;
        public final int count;
        public final boolean mine;
        public final List<String> who;

        public Reaction(String emoji, int count, boolean mine, List<String> who) {
            this.emoji = emoji;
            this.count = count;
            this.mine = mine;
            this.who = who != null ? who : Collections.emptyList();
        }
    }

    private List<Reaction> reactions = Collections.emptyList();

    public List<Reaction> getReactions() { return reactions; }

    public void setReactions(List<Reaction> r) { reactions = r != null ? r : Collections.emptyList(); }

    /** Підпис для порівняння (змінились реакції — перемалювати). */
    public String reactionsSignature() {
        StringBuilder sb = new StringBuilder();
        for (Reaction r : reactions) sb.append(r.emoji).append(':').append(r.count).append(r.mine ? '*' : ' ').append(';');
        return sb.toString();
    }

    /** Моя реакція або null. */
    public String myReaction() {
        for (Reaction r : reactions) if (r.mine) return r.emoji;
        return null;
    }

    // Константи статусів
    public static final int STATUS_SENDING = 0; // Годинник 🕒
    public static final int STATUS_SENT = 1;    // Одна галочка ✓
    public static final int STATUS_READ = 2;    // Дві галочки ✓✓
    public static final int STATUS_FAILED = 3;  // Не надіслано (черга без інтернету): червоний значок, «Повторити»

    // Старий конструктор (для сумісності)
    public Message(String id, String senderId, String content, String timestamp, String senderName, String senderAvatarUrl) {
        this(id, senderId, content, timestamp, senderName, senderAvatarUrl, null, false);
    }

    // Конструктор з фото (для сумісності)
    public Message(String id, String senderId, String content, String timestamp, String senderName, String senderAvatarUrl, String imageUrl) {
        this(id, senderId, content, timestamp, senderName, senderAvatarUrl, imageUrl, false);
    }

    public Message(String id, String senderId, String content, String timestamp, String senderName, String senderAvatarUrl, String imageUrl, boolean isRead) {
        this.id = id;
        this.senderId = senderId;
        this.content = content;
        this.timestamp = timestamp;
        this.senderName = senderName;
        this.senderAvatarUrl = senderAvatarUrl;
        this.imageUrl = imageUrl;
        this.isRead = isRead;
        this.localStatus = isRead ? STATUS_READ : STATUS_SENT;
        this.isAnimating = false; // За замовчуванням анімація вимкнена
    }

    // Геттери та Сеттери

    public String getId() { return id; }
    public void setId(String id) { this.id = id; } // Додав сеттер, знадобиться для оновлення temp-id

    public String getSenderId() { return senderId; }
    public String getContent() { return content; }
    public String getTimestamp() { return timestamp; }
    public void setTimestamp(String timestamp) { this.timestamp = timestamp; }
    public String getSenderName() { return senderName; }
    public String getSenderAvatarUrl() { return senderAvatarUrl; }

    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }

    public void setContent(String content) { this.content = content; }

    public boolean isEdited() { return isEdited; }
    public void setEdited(boolean edited) { isEdited = edited; }

    public boolean isRead() { return isRead; }
    public void setRead(boolean read) { isRead = read; }

    public int getLocalStatus() { return localStatus; }
    public void setLocalStatus(int localStatus) { this.localStatus = localStatus; }

    public boolean isAnimating() { return isAnimating; }
    public void setAnimating(boolean animating) { isAnimating = animating; }

    public void setSenderName(String senderName) {
        this.senderName = senderName;
    }

    public String getChatId() { return chatId; }
    public void setChatId(String chatId) { this.chatId = chatId; }
    public String getCreatedAt() { return createdAt; }

    // ── Відповідь і пересилання ──
    private String replyToId;        // id повідомлення, на яке це — відповідь
    private String forwardFromId;    // хто автор оригіналу (переслане)
    private String forwardFromName;

    public String getReplyToId() { return replyToId; }
    public void setReplyToId(String id) { replyToId = id != null && !id.isEmpty() ? id : null; }

    /** Відповідь на кілька повідомлень (2–5, у порядку чату) або null; replyToId — перша з них. */
    private List<String> replyToIds;
    public List<String> getReplyToIds() { return replyToIds; }
    public void setReplyToIds(List<String> ids) {
        replyToIds = ids != null && ids.size() >= 2 ? new ArrayList<>(ids) : null;
    }
    /** Усі цитати цього повідомлення (порожньо — не відповідь). */
    public List<String> quoteIds() {
        return MultiReply.quoteIds(replyToIds, replyToId);
    }
    public String getForwardFromId() { return forwardFromId; }
    public String getForwardFromName() { return forwardFromName; }
    public void setForwardFrom(String id, String name) {
        forwardFromId = id != null && !id.isEmpty() ? id : null;
        forwardFromName = name != null && !name.trim().isEmpty() ? name.trim() : null;
    }
    public boolean isForwarded() { return forwardFromId != null || forwardFromName != null; }

    /** Повідомлення згадує мене (~мій тег або відповідь на моє). */
    private boolean mentionsMe;
    public boolean isMentionsMe() { return mentionsMe; }
    public void setMentionsMe(boolean v) { mentionsMe = v; }

    // Сирий content із сервера (з префіксами медіа: VOICE:, VIDEO:, FILE: …)
    private String raw;
    public String getRaw() { return raw; }
    public void setRaw(String raw) { this.raw = raw; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public void setSenderAvatarUrl(String senderAvatarUrl) {
        this.senderAvatarUrl = senderAvatarUrl;
    }
}