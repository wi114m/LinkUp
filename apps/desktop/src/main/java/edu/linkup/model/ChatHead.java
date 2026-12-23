package edu.linkup.model;

import java.io.Serializable;

// 🔥 ДОДАНО: імплементація Serializable для можливості збереження в локальний файловий кеш
public class ChatHead implements Serializable {

    // 🔥 ДОДАНО: унікальний ідентифікатор версії серіалізації для стабільності версіонування класу
    private static final long serialVersionUID = 1L;

    private String chatId;
    private String name;
    private String avatarUrl;
    private String type;
    private String lastMessage;

    private String partnerEmail;
    private String partnerId;

    // 🔥 ДОДАНО: Статус закріплення чату в бічній панелі
    private boolean isPinned = false;

    public ChatHead(String chatId, String name, String avatarUrl, String type) {
        this.chatId = chatId;
        this.name = name;
        this.avatarUrl = avatarUrl;
        this.type = type;
    }

    public String getChatId() { return chatId; }
    public String getName() { return name; }
    public String getAvatarUrl() { return avatarUrl; }
    public String getType() { return type; }

    public void setLastMessage(String lastMessage) { this.lastMessage = lastMessage; }
    public String getLastMessage() { return lastMessage; }

    public void setPartnerEmail(String email) { this.partnerEmail = email; }
    public String getPartnerEmail() { return partnerEmail; }

    public void setPartnerId(String id) { this.partnerId = id; }
    public String getPartnerId() { return partnerId; }

    // 🔥 ДОДАНО: Гетер та сетер для закріплення чату
    public boolean isPinned() { return isPinned; }
    public void setPinned(boolean pinned) { isPinned = pinned; }

    // ─── Групи та канали ───
    private String description;
    private String handle;          // @handle публічного каналу
    private boolean isPublic;
    private String ownerId;
    private String myRole = "member"; // owner / admin / member
    private int membersCount;

    // ─── Прев'ю в списку чатів ───
    private java.time.LocalDateTime lastMessageAt;
    private String lastSenderId;
    private String lastSenderName;
    private int unreadCount;

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getHandle() { return handle; }
    public void setHandle(String handle) { this.handle = handle; }
    public boolean isPublic() { return isPublic; }
    public void setPublic(boolean aPublic) { isPublic = aPublic; }
    public String getOwnerId() { return ownerId; }
    public void setOwnerId(String ownerId) { this.ownerId = ownerId; }
    public String getMyRole() { return myRole != null ? myRole : "member"; }
    public void setMyRole(String myRole) { this.myRole = myRole; }
    public int getMembersCount() { return membersCount; }
    public void setMembersCount(int membersCount) { this.membersCount = membersCount; }
    public java.time.LocalDateTime getLastMessageAt() { return lastMessageAt; }
    public void setLastMessageAt(java.time.LocalDateTime lastMessageAt) { this.lastMessageAt = lastMessageAt; }
    public String getLastSenderId() { return lastSenderId; }
    public void setLastSenderId(String lastSenderId) { this.lastSenderId = lastSenderId; }
    public String getLastSenderName() { return lastSenderName; }
    public void setLastSenderName(String lastSenderName) { this.lastSenderName = lastSenderName; }
    public int getUnreadCount() { return unreadCount; }
    public void setUnreadCount(int unreadCount) { this.unreadCount = unreadCount; }

    /** «Позначити непрочитаним»: особиста позначка, що спільна для всіх моїх пристроїв. */
    private boolean markedUnread;
    public boolean isMarkedUnread() { return markedUnread; }
    public void setMarkedUnread(boolean v) { markedUnread = v; }
    public boolean looksUnread() { return unreadCount > 0 || markedUnread; }

    private boolean archived;
    public boolean isArchived() { return archived; }
    public void setArchived(boolean v) { archived = v; }

    // Непрочитані згадки мене (~тег / відповідь) — значок «~» у списку і кнопка «до згадки» в чаті
    private int unreadMentions;
    public int getUnreadMentions() { return unreadMentions; }
    public void setUnreadMentions(int unreadMentions) { this.unreadMentions = unreadMentions; }

    // ─── Вимкнені сповіщення (особисте налаштування) ───
    private java.time.LocalDateTime mutedUntil;
    public java.time.LocalDateTime getMutedUntil() { return mutedUntil; }
    public void setMutedUntil(java.time.LocalDateTime mutedUntil) { this.mutedUntil = mutedUntil; }
    public boolean isMuted() { return mutedUntil != null && mutedUntil.isAfter(java.time.LocalDateTime.now()); }

    public void setName(String name) { this.name = name; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }

    public boolean isGroup() { return "group".equals(type); }
    public boolean isChannel() { return "channel".equals(type); }
    /** Секретний чат із наскрізним шифруванням. */
    public boolean isSecret() { return "secret".equals(type); }

    // ─── Секретний чат ───
    private String secretState;       // pending | active
    private int secretTtl;            // таймер самознищення, с
    private String secretInitiatorId;
    private String secretMyDevice;    // пристрій, на якому я відкрив цей чат (null — ще ніде)
    private boolean secretPartnerReady;

    public String getSecretState() { return secretState; }
    public void setSecretState(String s) { secretState = s; }
    public int getSecretTtl() { return secretTtl; }
    public void setSecretTtl(int t) { secretTtl = t; }
    public String getSecretInitiatorId() { return secretInitiatorId; }
    public void setSecretInitiatorId(String id) { secretInitiatorId = id; }
    public String getSecretMyDevice() { return secretMyDevice; }
    public void setSecretMyDevice(String d) { secretMyDevice = d; }
    public boolean isSecretPartnerReady() { return secretPartnerReady; }
    public void setSecretPartnerReady(boolean r) { secretPartnerReady = r; }

    // ─── Вогник і тотем ───
    private Streak streak;
    public Streak getStreak() { return streak; }
    public void setStreak(Streak s) { streak = s; }

    /** «Мої нотатки» — особистий чат лише з собою. */
    public boolean isNotes() { return "notes".equals(type); }
    /** Чи може поточний користувач керувати чатом (назва, учасники, публікація в каналі). */
    public boolean canManage() { return "owner".equals(getMyRole()) || "admin".equals(getMyRole()); }
}