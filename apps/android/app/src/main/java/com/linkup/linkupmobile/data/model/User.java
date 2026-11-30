package com.linkup.linkupmobile.data.model;

import com.linkup.linkupmobile.utils.L;

import com.google.gson.annotations.SerializedName;
import java.io.Serializable;

public class User implements Serializable {

    @SerializedName("id")
    private String id;

    @SerializedName("email")
    private String email;

    @SerializedName("first_name")
    private String firstName;

    @SerializedName("last_name")
    private String lastName;

    @SerializedName("email_hash")
    private String emailHash;

    @SerializedName("password")
    private String passwordHash;

    @SerializedName("avatar_url")
    private String avatarUrl;

    @SerializedName("is_two_factor_enabled")
    private boolean isTwoFactorEnabled;

    private String name;

    @SerializedName(value = "about_me", alternate = {"aboutMe"})
    private String aboutMe;

    @SerializedName("token")
    private String token;

    // ~тег користувача (як на десктопі)
    @SerializedName("link_tag")
    private String linkTag;

    public String getLinkTag() { return linkTag; }
    public void setLinkTag(String linkTag) { this.linkTag = linkTag; }

    public String getId() { return id; }
    public String getEmail() { return email; }
    public String getFirstName() { return firstName; }
    public String getLastName() { return lastName; }
    public String getEmailHash() { return emailHash; }
    public String getPasswordHash() { return passwordHash; }
    public String getAvatarUrl() { return avatarUrl; }
    public boolean isTwoFactorEnabled() { return isTwoFactorEnabled; }
    public String getName() {
        // Якщо поле name явно задане — повертаємо його
        if (name != null && !name.isEmpty()) return name;

        // Якщо є ім'я та прізвище — склеюємо їх
        if (firstName != null) {
            return firstName + (lastName != null ? " " + lastName : "");
        }

        // Якщо взагалі нічого немає — повертаємо email або "Користувач"
        return (email != null) ? email : L.t("Користувач");
    }
    public String getAboutMe() { return aboutMe; }
    public String getToken() { return token; }

    public void setId(String id) { this.id = id; }
    public void setEmail(String email) { this.email = email; }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }
    public void setEmailHash(String emailHash) { this.emailHash = emailHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public void setTwoFactorEnabled(boolean twoFactorEnabled) { isTwoFactorEnabled = twoFactorEnabled; }
    public void setName(String name) { this.name = name; }
    public void setAboutMe(String aboutMe) { this.aboutMe = aboutMe; }
    public void setToken(String token) { this.token = token; }
}