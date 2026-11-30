package edu.linkup.model;

public class User implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

    private String id;
    private String email;
    private String firstName;
    private String lastName;
    private String avatarUrl;
    private String birthDateEnc;
    private String aboutMe;
    private String bannerUrl;
    private boolean twoFactorEnabled;
    private boolean appLockEnabled;

    private String linkTag;
    private String auraColor;

    // 🔥 ДОДАНО ДЛЯ АДМІН-ПАНЕЛІ ТА СИСТЕМИ БАНІВ
    private String systemRole = "user";
    private java.time.LocalDateTime bannedUntil;
    private String banReason;

    public User() {
    }

    public User(String firstName, String lastName, String email, String avatarUrl) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email;
        this.avatarUrl = avatarUrl;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public void setEmail(String email) { this.email = email; }
    public String getEmail() { return email; }

    public String getFirstName() { return firstName; }
    public void setFirstName(String firstName) { this.firstName = firstName; }

    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }

    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }

    public String getBannerUrl() { return bannerUrl; }
    public void setBannerUrl(String bannerUrl) { this.bannerUrl = bannerUrl; }

    public String getBirthDateEnc() { return birthDateEnc; }
    public void setBirthDateEnc(String birthDateEnc) { this.birthDateEnc = birthDateEnc; }

    public String getAboutMe() { return aboutMe; }
    public void setAboutMe(String aboutMe) { this.aboutMe = aboutMe; }

    public boolean isTwoFactorEnabled() { return twoFactorEnabled; }
    public void setTwoFactorEnabled(boolean twoFactorEnabled) { this.twoFactorEnabled = twoFactorEnabled; }

    public boolean isAppLockEnabled() { return appLockEnabled; }
    public void setAppLockEnabled(boolean appLockEnabled) { this.appLockEnabled = appLockEnabled; }

    public String getLinkTag() { return linkTag; }
    public void setLinkTag(String linkTag) { this.linkTag = linkTag; }

    public String getAuraColor() { return auraColor; }
    public void setAuraColor(String auraColor) { this.auraColor = auraColor; }

    public String getFullName() {
        return (firstName != null ? firstName : "") + " " + (lastName != null ? lastName : "");
    }

    // ==========================================
    // 🔥 МЕТОДИ ДЛЯ АДМІН-ПАНЕЛІ ТА БАНІВ
    // ==========================================

    public String getSystemRole() { return systemRole; }
    public void setSystemRole(String systemRole) { this.systemRole = systemRole; }


    public java.time.LocalDateTime getBannedUntil() { return bannedUntil; }
    public void setBannedUntil(java.time.LocalDateTime bannedUntil) { this.bannedUntil = bannedUntil; }

    public String getBanReason() { return banReason; }
    public void setBanReason(String banReason) { this.banReason = banReason; }

    // Перевіряємо, чи юзер зараз у бані
    public boolean isBanned() {
        // Якщо дата бану є і вона в майбутньому -> юзер заблокований
        return bannedUntil != null && java.time.LocalDateTime.now().isBefore(bannedUntil);
    }

    // 🔥 ДОДАНИЙ СЕТТЕР: Потрібен для миттєвої зміни статусу в UI після натискання кнопки
    public void setBanned(boolean banned) {
        if (banned) {
            // Ставимо бан на 10 років вперед (синхронізація з SQL-запитом)
            this.bannedUntil = java.time.LocalDateTime.now().plusYears(10);
            this.banReason = "Заблоковано адміністратором";
        } else {
            // Скидаємо бан
            this.bannedUntil = null;
            this.banReason = null;
        }
    }

    // ───── Оформлення профілю ─────
    private ProfileStyle profileStyle;

    public ProfileStyle getProfileStyle() { return profileStyle; }
    public void setProfileStyle(ProfileStyle profileStyle) { this.profileStyle = profileStyle; }

    // Роль у конкретному чаті (owner/admin/member) — заповнюється лише у списку учасників
    private String chatRole;
    public String getChatRole() { return chatRole; }
    public void setChatRole(String chatRole) { this.chatRole = chatRole; }
}
