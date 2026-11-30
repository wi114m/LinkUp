package edu.linkup.model;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Objects;

// 🔥 ФІКС: Обов'язково імплементуємо Serializable, щоб повідомлення могли "запікатися" в локальний бінарний кеш
public class Message implements Serializable {

    // 🔥 ФІКС: Унікальний ідентифікатор версії серіалізації класу
    private static final long serialVersionUID = 2L;

    private String id;
    private String chatId;
    private String senderId;
    private String senderEmail;
    private String content;
    private LocalDateTime timestamp;
    private boolean isRead;
    private String avatarUrl;

    private String replyToMessageId;
    private boolean isEdited;

    // Повний конструктор
    public Message(String id, String chatId, String senderId, String senderEmail,
                   String content, LocalDateTime timestamp, boolean isRead,
                   String avatarUrl, String replyToMessageId, boolean isEdited) {
        this.id = id;
        this.chatId = chatId;
        this.senderId = senderId;
        this.senderEmail = senderEmail;
        this.content = content;
        this.timestamp = timestamp;
        this.isRead = isRead;
        this.avatarUrl = avatarUrl;
        this.replyToMessageId = replyToMessageId;
        this.isEdited = isEdited;
    }

    // ─────────────────────────────────────────────────────────────
    // ГЕТТЕРИ ТА СЕТТЕРИ (🔥 ДОДАНО КРИТИЧНІ СЕТТЕРИ ДЛЯ UI СИНХРОНІЗАЦІЇ)
    // ─────────────────────────────────────────────────────────────

    public String getId() { return id; }

    // 🔥 КРИТИЧНО: Потрібно, щоб підмінити локальну заглушку реальним UUID від Supabase!
    public void setId(String id) { this.id = id; }

    public String getChatId() { return chatId; }
    public void setChatId(String chatId) { this.chatId = chatId; }

    public String getSenderId() { return senderId; }
    public void setSenderId(String senderId) { this.senderId = senderId; }

    public String getSenderEmail() { return senderEmail; }
    public void setSenderEmail(String senderEmail) { this.senderEmail = senderEmail; }

    public String getContent() { return content; }
    // Знадобиться в UI при успішному редагуванні без перезапиту всієї бази
    public void setContent(String content) { this.content = content; }

    public LocalDateTime getTimestamp() { return timestamp; }
    public void setTimestamp(LocalDateTime timestamp) { this.timestamp = timestamp; }

    public boolean isRead() { return isRead; }
    public void setRead(boolean read) { this.isRead = read; }

    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }

    public String getReplyToMessageId() { return replyToMessageId; }
    public void setReplyToMessageId(String replyToMessageId) { this.replyToMessageId = replyToMessageId; }

    public boolean isEdited() { return isEdited; }
    public void setEdited(boolean edited) { this.isEdited = edited; }

    // ─────────────────────────────────────────────────────────────
    // 🔥 ДОДАНО: EQUALS & HASHCODE (Захист від дублікатів у Maps та Sets)
    // ─────────────────────────────────────────────────────────────
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Message message = (Message) o;
        return Objects.equals(id, message.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    // Ім'я та колір аури автора (для підписів у групах)
    // ─── Секретні чати: самознищення ───
    private Integer ttlSeconds;                 // таймер, з яким надіслано (null — без таймера)
    private java.time.LocalDateTime expiresAt;  // коли зникне (з'являється після прочитання)

    public Integer getTtlSeconds() { return ttlSeconds; }
    public void setTtlSeconds(Integer ttl) { this.ttlSeconds = ttl; }
    public java.time.LocalDateTime getExpiresAt() { return expiresAt; }
    public void setExpiresAt(java.time.LocalDateTime t) { this.expiresAt = t; }

    private String senderName;
    private String senderAura;

    // Згадує мене (~тег або відповідь на моє повідомлення) — сповіщення навіть у вимкненому чаті
    private boolean mentionsMe;
    public boolean isMentionsMe() { return mentionsMe; }
    public void setMentionsMe(boolean mentionsMe) { this.mentionsMe = mentionsMe; }
    public String getSenderName() { return senderName; }
    public void setSenderName(String senderName) { this.senderName = senderName; }
    public String getSenderAura() { return senderAura; }
    public void setSenderAura(String senderAura) { this.senderAura = senderAura; }

    // ─────────────────────────────────────────────────────────────
    // Реакції (приходять із сервера разом зі списком повідомлень)
    // ─────────────────────────────────────────────────────────────

    /** Одна реакція під повідомленням: емодзі, скільки людей, чи є серед них я, хто саме (для підказки). */
    public static final class Reaction implements Serializable {
        private static final long serialVersionUID = 1L;
        public final String emoji;
        public final int count;
        public final boolean mine;
        public final java.util.List<String> who;

        public Reaction(String emoji, int count, boolean mine, java.util.List<String> who) {
            this.emoji = emoji;
            this.count = count;
            this.mine = mine;
            this.who = who != null ? java.util.List.copyOf(who) : java.util.List.of();
        }
    }

    private java.util.List<Reaction> reactions;   // зберігається і в локальному кеші чату

    public java.util.List<Reaction> getReactions() { return reactions != null ? reactions : java.util.List.of(); }
    public void setReactions(java.util.List<Reaction> reactions) { this.reactions = reactions != null ? new java.util.ArrayList<>(reactions) : null; }

    /** Короткий «відбиток» реакцій — щоб поллер помічав зміни. */
    public String reactionsSignature() {
        StringBuilder sb = new StringBuilder();
        for (Reaction r : getReactions()) sb.append(r.emoji).append(r.count).append(r.mine ? '*' : '-').append(String.join(",", r.who)).append(';');
        return sb.toString();
    }
}
