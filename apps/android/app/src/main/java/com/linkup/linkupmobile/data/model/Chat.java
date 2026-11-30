package com.linkup.linkupmobile.data.model;

import com.google.gson.annotations.SerializedName;
import java.io.Serializable;

public class Chat implements Serializable {

    @SerializedName("id")
    private String id;

    @SerializedName("name")
    private String name;

    // 🔥 SQL повертає "last_message", а у нас "lastMessage"
    @SerializedName("last_message")
    private String lastMessage;

    // 🔥 SQL повертає "last_message_time", а у нас "timestamp"
    @SerializedName("last_message_time")
    private String timestamp;

    // 🔥 SQL повертає "avatar_url", а у нас "avatarUrl"
    @SerializedName("avatar_url")
    private String avatarUrl;

    // 🔥 SQL повертає "unread_count"
    @SerializedName("unread_count")
    private int unreadCount;

    // 🔥 SQL повертає "is_group"
    @SerializedName("is_group")
    private boolean isGroup;

    // Тип чату з сервера: private | group | channel | notes
    private String type;

    // Для особистих чатів — ID співрозмовника
    private String partnerId;

    // Хто надіслав останнє повідомлення (для позначки "Ви:")
    private String lastSenderId;

    // ✅ Пустий конструктор (обов'язковий для Gson/Supabase)
    public Chat() {
    }

    // Конструктор для ручного створення (наприклад, Глобальний чат)
    public Chat(String id, String name, String lastMessage, String timestamp, String avatarUrl, boolean isGroup) {
        this.id = id;
        this.name = name;
        this.lastMessage = lastMessage;
        this.timestamp = timestamp;
        this.avatarUrl = avatarUrl;
        this.isGroup = isGroup;
    }

    // Getters
    public String getId() { return id; }
    public String getName() { return name; }
    public String getLastMessage() { return lastMessage; }
    public String getTimestamp() { return timestamp; }
    public String getAvatarUrl() { return avatarUrl; }
    public boolean isGroup() { return isGroup; }
    public int getUnreadCount() { return unreadCount; }

    // Setters (потрібні для Gson іноді, і для оновлення вручну)
    public void setId(String id) { this.id = id; }
    public void setName(String name) { this.name = name; }
    public void setLastMessage(String lastMessage) { this.lastMessage = lastMessage; }
    public void setTimestamp(String timestamp) { this.timestamp = timestamp; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }
    public void setGroup(boolean group) { isGroup = group; }
    public void setUnreadCount(int unreadCount) { this.unreadCount = unreadCount; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getPartnerId() { return partnerId; }
    public void setPartnerId(String partnerId) { this.partnerId = partnerId; }
    public String getLastSenderId() { return lastSenderId; }
    public void setLastSenderId(String lastSenderId) { this.lastSenderId = lastSenderId; }

    /** В архіві (особисте, is_archived із sidebar): у основному списку не показується. */
    private boolean archived;
    public boolean isArchived() { return archived; }
    public void setArchived(boolean a) { archived = a; }

    // Закріплений у списку (is_pinned із sidebar)
    private boolean pinned;
    public boolean isPinned() { return pinned; }
    public void setPinned(boolean pinned) { this.pinned = pinned; }

    /** Позиція серед закріплених (менше — вище; спільна для телефона й комп'ютера) або null. */
    private Integer pinOrder;
    public Integer getPinOrder() { return pinOrder; }
    public void setPinOrder(Integer o) { pinOrder = o; }

    /** Ланцюжок і тотем (лише особисті чати) або null. */
    private Streak streak;
    public Streak getStreak() { return streak; }
    public void setStreak(Streak s) { streak = s; }

    /** Непрочитані повідомлення, де мене згадали (~тег або відповідь на моє). */
    private int unreadMentions;
    public int getUnreadMentions() { return unreadMentions; }
    public void setUnreadMentions(int n) { unreadMentions = n; }

    /** Сповіщення вимкнено (muted_until у майбутньому). */
    private boolean muted;
    public boolean isMuted() { return muted; }
    public void setMuted(boolean muted) { this.muted = muted; }

    /** Офіційний канал LinkUp: не покидається, писати можуть лише адміни. */
    private boolean system;
    public boolean isSystem() { return system; }
    public void setSystem(boolean system) { this.system = system; }
}