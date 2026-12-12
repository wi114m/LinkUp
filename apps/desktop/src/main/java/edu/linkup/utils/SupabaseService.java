package edu.linkup.utils;

import edu.linkup.model.ChatHead;
import edu.linkup.model.Message;
import edu.linkup.model.User;

import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.*;

/**
 * Шар доступу до бекенду LinkUp.
 * JDBC повністю прибрано — всі операції йдуть через Supabase Edge Functions
 * (секрети шифрування та service role ключ живуть тільки на сервері).
 *
 * Функції: login, register, get-sidebar, get-messages, send-message, edit-message, delete-message,
 * get-users, create-private-chat, mark-read, user-profile, chat-actions, presence, broadcasts, admin-actions.
 */
public class SupabaseService {

    private static final String SUPABASE_URL = "https://xaamrjtilqulkgnyearz.supabase.co";
    private static final String SUPABASE_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InhhYW1yanRpbHF1bGtnbnllYXJ6Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3Njg0MDM2OTUsImV4cCI6MjA4Mzk3OTY5NX0.pfcSp-qwGyAfo-KQL0NqgGFB25phsOdOacg-w4PH7eA";

    private static final String FN_PROFILE   = "user-profile";
    private static final String FN_CHAT      = "chat-actions";
    private static final String FN_PRESENCE  = "presence";
    private static final String FN_BROADCAST = "broadcasts";
    private static final String FN_MESSAGES  = "messages";

    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_2)
            .connectTimeout(java.time.Duration.ofSeconds(10))
            .build();

    private static final java.util.logging.Logger LOGGER =
            java.util.logging.Logger.getLogger(SupabaseService.class.getName());

    /** ID поточного користувача — потрібен для адмін-дій і перевірки прав на сервері. */
    private static volatile String currentUserId;

    public static void setCurrentUserId(String userId) {
        currentUserId = userId;
    }

    public static String getCurrentUserId() {
        return currentUserId;
    }

    public static void ensureConnection() {
        // JDBC відключений — всі операції через Edge Functions. Метод лишено для сумісності.
    }

    // ══════════════════════════════════════════════════════════
    // Допоміжні методи
    // ══════════════════════════════════════════════════════════

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> listOf(Map<String, Object> result, String key) {
        Object v = result.get(key);
        return v instanceof List ? (List<Map<String, Object>>) v : new ArrayList<>();
    }

    private static String str(Map<String, Object> m, String... keys) {
        for (String k : keys) {
            Object v = m.get(k);
            if (v != null) return v.toString();
        }
        return null;
    }

    private static boolean bool(Map<String, Object> m, String key) {
        return Boolean.TRUE.equals(m.get(key));
    }

    /** Парсить timestamptz від Supabase ("2026-10-22T15:31:00.123+00:00") у локальний час. */
    public static LocalDateTime parseTimestamp(Object value) {
        if (value == null) return null;
        String s = value.toString();
        try {
            return OffsetDateTime.parse(s).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        } catch (Exception ignored) { }
        try {
            return LocalDateTime.parse(s.replace("Z", ""));
        } catch (Exception ignored) { }
        return null;
    }

    /** Мапить відповідь Edge Function (camelCase від login/user-profile або snake_case від get-users) у User. */
    public User mapToUser(Map<String, Object> data) {
        if (data == null) return null;

        User user = new User(
                str(data, "firstName", "first_name"),
                str(data, "lastName", "last_name"),
                str(data, "email"),
                str(data, "avatar_url")
        );
        user.setId(str(data, "id"));
        user.setAvatarUrl(str(data, "avatar_url"));
        user.setBannerUrl(str(data, "banner_url"));
        user.setLinkTag(str(data, "link_tag"));
        user.setAuraColor(str(data, "aura_color"));
        user.setAboutMe(str(data, "aboutMe", "about_me"));
        // birthDate приходить уже розшифрованим (ISO yyyy-MM-dd); поле в моделі історично зветься birthDateEnc
        user.setBirthDateEnc(str(data, "birthDate"));

        String role = str(data, "system_role");
        if (role != null) user.setSystemRole(role);

        LocalDateTime bannedUntil = parseTimestamp(data.get("banned_until"));
        if (bannedUntil != null) user.setBannedUntil(bannedUntil);
        user.setBanReason(str(data, "ban_reason"));

        user.setChatRole(str(data, "role"));
        if (data.get("is_two_factor_enabled") instanceof Boolean b) user.setTwoFactorEnabled(b);
        if (data.get("is_app_lock_enabled") instanceof Boolean b) user.setAppLockEnabled(b);
        user.setProfileStyle(edu.linkup.model.ProfileStyle.fromMap(data.get("profile_style")));
        return user;
    }

    private Message mapToMessage(Map<String, Object> m) {
        String content = str(m, "content");
        // Секретний чат: розшифровуємо на пристрої; без ключа — позначка «недоступно»
        if (content != null && content.startsWith(SecretVault.PREFIX)) {
            String plain = SecretVault.decrypt(str(m, "chat_id"), content);
            content = plain != null ? plain : SecretVault.LOCKED;
        }
        LocalDateTime ts = parseTimestamp(m.get("created_at"));
        Message msg = new Message(
                str(m, "id"),
                str(m, "chat_id"),
                str(m, "sender_id"),
                str(m, "sender_email"),
                content != null ? content : "🔒 ...",
                ts != null ? ts : LocalDateTime.now(),
                bool(m, "is_read"),
                str(m, "avatar_url"),
                str(m, "reply_to_message_id"),
                bool(m, "is_edited")
        );
        msg.setSenderName(str(m, "sender_name"));
        msg.setSenderAura(str(m, "sender_aura"));
        msg.setReactions(parseReactions(m.get("reactions")));
        if (m.get("ttl_seconds") instanceof Number n && n.intValue() > 0) msg.setTtlSeconds(n.intValue());
        msg.setMentionsMe(Boolean.TRUE.equals(m.get("mentions_me")));
        msg.setExpiresAt(parseTimestamp(m.get("expires_at")));
        return msg;
    }

    @SuppressWarnings("unchecked")
    private static List<Message.Reaction> parseReactions(Object raw) {
        List<Message.Reaction> out = new ArrayList<>();
        if (!(raw instanceof List<?> list)) return out;
        for (Object o : list) {
            if (!(o instanceof Map)) continue;
            Map<String, Object> r = (Map<String, Object>) o;
            String emoji = str(r, "emoji");
            Object c = r.get("count");
            int count = c instanceof Number n ? n.intValue() : 0;
            List<String> who = new ArrayList<>();
            if (r.get("who") instanceof List<?> w) for (Object x : w) if (x != null) who.add(x.toString());
            if (emoji != null && count > 0) out.add(new Message.Reaction(emoji, count, bool(r, "mine"), who));
        }
        return out;
    }

    /** Поставити/змінити/зняти реакцію (та сама емодзі вдруге — знімає). Повертає актуальний список або null при помилці. */
    public List<Message.Reaction> reactToMessage(String messageId, String emoji) {
        try {
            return parseReactions(EdgeFunctionClient.action(FN_MESSAGES, "react", "messageId", messageId, "emoji", emoji).get("reactions"));
        } catch (Exception e) {
            System.err.println("[reactToMessage] " + e.getMessage());
            return null;
        }
    }

    // ══════════════════════════════════════════════════════════
    // Авторизація (сесії): вхід лише після коду з пошти або QR
    // ══════════════════════════════════════════════════════════

    /** Результат входу: користувач + токен сесії. */
    public record AuthResult(User user, String sessionToken) { }

    @SuppressWarnings("unchecked")
    private AuthResult toAuthResult(Map<String, Object> result) {
        Object u = result.get("user");
        User user = u instanceof Map ? mapToUser((Map<String, Object>) u) : null;
        return new AuthResult(user, str(result, "sessionToken"));
    }

    /** Вхід за квитком, отриманим після правильного коду з пошти. */
    public AuthResult loginWithTicket(String email, String ticket, boolean remember) throws Exception {
        return toAuthResult(EdgeFunctionClient.login(email, ticket, remember));
    }

    /** Результат входу: або сесія, або вимога хмарного пароля (2FA). */
    public record LoginResult(AuthResult auth, boolean twoFactorRequired, String hint, LocalDateTime resetAt) { }

    /** Вхід з урахуванням хмарного пароля. password = null на першому кроці. */
    public LoginResult login(String email, String ticket, boolean remember, String password) throws Exception {
        Map<String, Object> r = EdgeFunctionClient.login(email, ticket, remember, password);
        if (bool(r, "twoFactorRequired")) {
            return new LoginResult(null, true, str(r, "hint"), parseTimestamp(r.get("resetAt")));
        }
        return new LoginResult(toAuthResult(r), false, null, null);
    }

    /** Запит на скидання хмарного пароля (спрацює через 7 днів). Повертає дату скидання. */
    public LocalDateTime requestTwoFactorReset(String email, String ticket) throws Exception {
        return parseTimestamp(EdgeFunctionClient.action("auth", "2fa-reset-request", "email", email, "ticket", ticket).get("resetAt"));
    }

    // ══════════════════════════════════════════════════════════
    // Безпека: хмарний пароль, код-пароль, сеанси, приватність
    // ══════════════════════════════════════════════════════════

    /** Стан безпеки акаунта. */
    public record SecurityStatus(boolean twoFactorEnabled, String twoFactorHint, LocalDateTime twoFactorResetAt,
                                 boolean appLockEnabled, String lastSeenPrivacy, boolean freshSession) { }

    @SuppressWarnings("unchecked")
    public SecurityStatus getSecurityStatus() throws Exception {
        Map<String, Object> r = EdgeFunctionClient.action(FN_PROFILE, "security-status");
        Map<String, Object> tf = r.get("twoFactor") instanceof Map ? (Map<String, Object>) r.get("twoFactor") : Map.of();
        Map<String, Object> al = r.get("appLock") instanceof Map ? (Map<String, Object>) r.get("appLock") : Map.of();
        return new SecurityStatus(bool(tf, "enabled"), str(tf, "hint"), parseTimestamp(tf.get("resetAt")),
                bool(al, "enabled"), str(r, "lastSeenPrivacy") != null ? str(r, "lastSeenPrivacy") : "everybody",
                bool(r, "freshSession"));
    }

    public void enableTwoFactor(String password, String hint) throws Exception {
        EdgeFunctionClient.action(FN_PROFILE, "2fa-enable", "password", password, "hint", hint);
    }

    public void changeTwoFactor(String currentPassword, String newPassword, String hint) throws Exception {
        EdgeFunctionClient.action(FN_PROFILE, "2fa-change", "currentPassword", currentPassword, "newPassword", newPassword, "hint", hint);
    }

    public void disableTwoFactor(String currentPassword) throws Exception {
        EdgeFunctionClient.action(FN_PROFILE, "2fa-disable", "currentPassword", currentPassword);
    }

    public void cancelTwoFactorReset() throws Exception {
        EdgeFunctionClient.action(FN_PROFILE, "2fa-cancel-reset");
    }

    /** Увімкнути або змінити код-пароль. currentPin — старий PIN (null одразу після входу через пошту). */
    public void setAppLockPin(String pin, String currentPin) throws Exception {
        EdgeFunctionClient.action(FN_PROFILE, "enable-app-lock", "pin", pin, "currentPin", currentPin);
    }

    public void disableAppLock(String currentPin) throws Exception {
        EdgeFunctionClient.action(FN_PROFILE, "disable-app-lock", "currentPin", currentPin);
    }

    /** Перевірка PIN на екрані блокування. */
    public record PinCheck(boolean valid, int attemptsLeft, LocalDateTime lockedUntil) { }

    public PinCheck verifyPin(String pin) throws Exception {
        try {
            Map<String, Object> r = EdgeFunctionClient.action(FN_PROFILE, "verify-pin", "pin", pin);
            Object left = r.get("attemptsLeft");
            return new PinCheck(bool(r, "valid"), left instanceof Number n ? n.intValue() : -1, parseTimestamp(r.get("lockedUntil")));
        } catch (EdgeFunctionClient.EdgeFunctionException e) {
            String m = e.getMessage();
            if (m != null && m.startsWith("PIN_LOCKED:")) {
                return new PinCheck(false, 0, parseTimestamp(m.substring("PIN_LOCKED:".length())));
            }
            throw e;
        }
    }

    /** everybody / contacts / nobody */
    public void setLastSeenPrivacy(String value) throws Exception {
        EdgeFunctionClient.action(FN_PROFILE, "set-privacy", "lastSeen", value);
    }

    /** Активний сеанс (пристрій). */
    public record DeviceSession(String id, String deviceInfo, LocalDateTime createdAt, LocalDateTime lastUsedAt, boolean current) { }

    public List<DeviceSession> getSessions() throws Exception {
        List<DeviceSession> out = new ArrayList<>();
        for (Map<String, Object> s : listOf(EdgeFunctionClient.action("auth", "sessions"), "sessions")) {
            out.add(new DeviceSession(str(s, "id"), str(s, "device_info"),
                    parseTimestamp(s.get("created_at")), parseTimestamp(s.get("last_used_at")), bool(s, "current")));
        }
        return out;
    }

    public void revokeSession(String sessionId) throws Exception {
        EdgeFunctionClient.action("auth", "revoke-session", "sessionId", sessionId);
    }

    public void logoutOtherSessions() throws Exception {
        EdgeFunctionClient.action("auth", "logout-others");
    }

    public List<User> getBlockedUsers() {
        try {
            return listOf(EdgeFunctionClient.action(FN_CHAT, "blocked-list"), "users").stream()
                    .map(this::mapToUser).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        } catch (Exception e) {
            System.err.println("[blocked-list] " + e.getMessage());
            return new ArrayList<>();
        }
    }

    /** Реєстрація за квитком. */
    public AuthResult register(String firstName, String lastName, String email, String ticket,
                               String avatarUrl, boolean remember) throws Exception {
        return toAuthResult(EdgeFunctionClient.register(firstName, lastName, email, ticket, avatarUrl, remember));
    }

    /** Сервер недоступний (немає мережі, тайм-аут, 5xx): сесію не можна ні підтвердити, ні відхилити. */
    public static class OfflineException extends RuntimeException {
        public OfflineException(Throwable cause) { super(cause.getMessage(), cause); }
    }

    /**
     * Відновлення сесії за збереженим токеном.
     * null — сервер відхилив сесію. OfflineException — сервер недоступний: сесію не чіпаємо.
     */
    public User resumeSession(String token) {
        if (token == null || token.isBlank()) return null;
        try {
            AuthResult r = toAuthResult(EdgeFunctionClient.resume(token));
            if (r.user() != null) {
                EdgeFunctionClient.setSessionToken(token);
                setCurrentUserId(r.user().getId());
            }
            return r.user();
        } catch (EdgeFunctionClient.EdgeFunctionException e) {
            System.err.println("[resume] " + e.status + " " + e.getMessage());
            // Сесію відхилено (прострочена, відкликана, бан, акаунт видалено) — тільки тоді виходимо
            String m = String.valueOf(e.getMessage());
            if (e.status == 401 || e.status == 403 || e.status == 404
                    || m.contains("SESSION_INVALID") || m.contains("ACCOUNT_BANNED")) return null;
            throw new OfflineException(e);
        } catch (Exception e) {
            System.err.println("[resume] offline: " + e);
            throw new OfflineException(e);
        }
    }

    /** Робить сесію активною для всіх подальших запитів. */
    public static void activateSession(AuthResult r) {
        EdgeFunctionClient.setSessionToken(r.sessionToken());
        if (r.user() != null) setCurrentUserId(r.user().getId());
    }

    /** Завершує сесію на сервері та локально. */
    public static void logout() {
        EdgeFunctionClient.logout();
        setCurrentUserId(null);
        SessionManager.clearSession();
    }

    // ══════════════════════════════════════════════════════════
    // Користувачі та профіль (user-profile)
    // ══════════════════════════════════════════════════════════

    @SuppressWarnings("unchecked")
    private User fetchProfile(String key, String value) {
        if (value == null || value.isBlank()) return null;
        try {
            Map<String, Object> result = EdgeFunctionClient.action(FN_PROFILE, "get",
                    key, value);
            Object u = result.get("user");
            return u instanceof Map ? mapToUser((Map<String, Object>) u) : null;
        } catch (Exception e) {
            System.err.println("[user-profile:get] " + e.getMessage());
            return null;
        }
    }

    public User getUserById(String userId) {
        return fetchProfile("userId", userId);
    }

    public User findUserByEmail(String email) {
        return fetchProfile("email", email);
    }

    /** Користувач за ~тегом (для згадок): пошук і точний збіг тегу. null — тег нікому не належить або помилка мережі. */
    public User findUserByTag(String tag) {
        if (tag == null || tag.isBlank()) return null;
        String t = tag.trim().replaceFirst("^~", "");
        for (User u : searchUsers(null, t)) {
            if (u.getLinkTag() != null && u.getLinkTag().equalsIgnoreCase(t)) return u;
        }
        return null;
    }

    public List<User> getOtherUsers(String myUserId) {
        try {
            return listOf(EdgeFunctionClient.action(FN_PROFILE, "list"), "users").stream()
                    .map(this::mapToUser).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        } catch (Exception e) {
            System.err.println("[getOtherUsers] " + e.getMessage());
            return new ArrayList<>();
        }
    }

    public List<User> searchUsers(String myUserId, String query) {
        try {
            return listOf(EdgeFunctionClient.action(FN_PROFILE, "search", "query", query), "users").stream()
                    .map(this::mapToUser).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        } catch (Exception e) {
            System.err.println("[searchUsers] " + e.getMessage());
            return new ArrayList<>();
        }
    }

    public boolean isLinkTagAvailable(String tag) {
        if (tag == null || tag.trim().isEmpty()) return false;
        try {
            Map<String, Object> result = EdgeFunctionClient.action(FN_PROFILE, "check-tag",
                    "tag", tag.trim());
            return bool(result, "available");
        } catch (Exception e) {
            System.err.println("[check-tag] " + e.getMessage());
            return false;
        }
    }

    /** Оновлює тег і колір аури. Перший параметр лишено для сумісності — використовується поточний userId. */
    public boolean updateHexIdentity(String email, String newTag, String hexColor) {
        String tag = (newTag != null && !newTag.trim().isEmpty()) ? newTag.trim().toLowerCase() : null;
        return EdgeFunctionClient.actionOk(FN_PROFILE, "update-identity",
                "linkTag", tag, "auraColor", hexColor);
    }

    /**
     * Оновлює профіль. birthDate — дата у форматі yyyy-MM-dd (відкритим текстом, шифрується на сервері).
     */
    public boolean updateUserProfile(String email, String name, String surname, String avatarUrl,
                                     String bannerUrl, String birthDate, String aboutMe) {
        return EdgeFunctionClient.actionOk(FN_PROFILE, "update",
                "firstName", name,
                "lastName", surname,
                "avatarUrl", avatarUrl != null ? avatarUrl : "",
                "bannerUrl", bannerUrl != null ? bannerUrl : "",
                "birthDate", birthDate,
                "aboutMe", aboutMe);
    }

    /** Те саме, що updateUserProfile, але повертає код помилки сервера (null — успіх), напр. PREMIUM_REQUIRED. */
    public String updateUserProfileError(String name, String surname, String avatarUrl,
                                         String bannerUrl, String birthDate, String aboutMe) {
        try {
            EdgeFunctionClient.action(FN_PROFILE, "update",
                    "firstName", name,
                    "lastName", surname,
                    "avatarUrl", avatarUrl != null ? avatarUrl : "",
                    "bannerUrl", bannerUrl != null ? bannerUrl : "",
                    "birthDate", birthDate,
                    "aboutMe", aboutMe);
            return null;
        } catch (EdgeFunctionClient.EdgeFunctionException e) {
            return e.getMessage();
        } catch (Exception e) {
            return "NETWORK";
        }
    }

    /**
     * Зберегти оформлення профілю. style == null або порожній — скинути.
     * Повертає збережений стиль (як його нормалізував сервер); кидає EdgeFunctionException (PREMIUM_REQUIRED тощо).
     */
    public edu.linkup.model.ProfileStyle updateProfileStyle(edu.linkup.model.ProfileStyle style) throws Exception {
        Map<String, Object> res = EdgeFunctionClient.action(FN_PROFILE, "update-style",
                "style", style == null || style.isEmpty() ? null : style.toMap());
        return edu.linkup.model.ProfileStyle.fromMap(res.get("profile_style"));
    }

    /** Зміна email. ticket — з перевірки коду, надісланого на НОВУ адресу. */
    public boolean updateUserEmail(String newEmail, String ticket) {
        return EdgeFunctionClient.actionOk(FN_PROFILE, "update-email", "newEmail", newEmail, "ticket", ticket);
    }

    public boolean updateSecuritySetting(String email, String columnName, boolean value) {
        return EdgeFunctionClient.actionOk(FN_PROFILE, "update-security",
                "setting", columnName, "value", value);
    }

    public boolean enableAppLock(String email, String pin) {
        return EdgeFunctionClient.actionOk(FN_PROFILE, "enable-app-lock",
                "pin", pin);
    }

    public boolean disableAppLock() {
        return EdgeFunctionClient.actionOk(FN_PROFILE, "disable-app-lock");
    }

    // ══════════════════════════════════════════════════════════
    // Файли (Supabase Storage)
    // ══════════════════════════════════════════════════════════

    public String uploadAvatar(File file) {
        return uploadFile(file, "avatars");
    }

    public String uploadChannelAvatar(File file) {
        return uploadFile(file, "channels");
    }

    /**
     * Завантаження зображень (аватари, банери, аватари чатів) — через підписаний аплоад у Cloudinary.
     * Прямий запис у Supabase Storage з анонімним ключем закритий політиками безпеки.
     */
    public String uploadFile(File file, String bucketName) {
        if (file == null) return null;
        String folder = switch (bucketName == null ? "" : bucketName) {
            case "banners" -> "banners";
            case "channels", "chats" -> "channels";
            default -> "avatars";
        };
        try {
            String url = CloudinaryService.getInstance().uploadFile(file, folder);
            if (url != null) return url;
        } catch (Exception e) {
            System.err.println("[upload] Cloudinary: " + e.getMessage());
        }
        return uploadToStorageLegacy(file, bucketName);
    }

    private String uploadToStorageLegacy(File file, String bucketName) {
        if (file == null) return null;
        if (file.length() > 50L * 1024 * 1024) {
            System.out.println("Файл завеликий! Максимум 50 МБ.");
            return null;
        }
        try {
            String originalName = file.getName();
            int dot = originalName.lastIndexOf('.');
            String extension = dot > 0 ? originalName.substring(dot) : "";
            String fileName = UUID.randomUUID() + extension;

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(SUPABASE_URL + "/storage/v1/object/" + bucketName + "/" + fileName))
                    .header("Authorization", "Bearer " + SUPABASE_KEY)
                    .header("Content-Type", determineContentType(file))
                    .POST(HttpRequest.BodyPublishers.ofFile(file.toPath()))
                    .build();

            HttpResponse<String> response = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200 || response.statusCode() == 201) {
                return SUPABASE_URL + "/storage/v1/object/public/" + bucketName + "/" + fileName;
            }
            System.out.println("Помилка завантаження: " + response.body());
            return null;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    private String determineContentType(File file) {
        String name = file.getName().toLowerCase();
        if (name.endsWith(".png")) return "image/png";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) return "image/jpeg";
        if (name.endsWith(".gif")) return "image/gif";
        if (name.endsWith(".webp")) return "image/webp";
        if (name.endsWith(".pdf")) return "application/pdf";
        if (name.endsWith(".txt")) return "text/plain";
        if (name.endsWith(".zip")) return "application/zip";
        return "application/octet-stream";
    }

    // ══════════════════════════════════════════════════════════
    // Чати
    // ══════════════════════════════════════════════════════════

    public String createPrivateChatIfNotExists(String currentUserId, String targetUserId) {
        if (currentUserId == null || targetUserId == null) return null;
        try {
            Map<String, Object> result = EdgeFunctionClient.action(FN_CHAT, "open-private", "partnerId", targetUserId);
            return str(result, "chatId");
        } catch (Exception e) {
            LOGGER.warning("create-private-chat failed: " + e.getMessage());
            return null;
        }
    }

    public boolean createGroupChat(String groupName, List<String> participantIds, File avatarFile, String ownerId) {
        try {
            return createGroup(groupName, null, participantIds, avatarFile) != null;
        } catch (Exception e) {
            System.err.println("[create-group] " + e.getMessage());
            return false;
        }
    }

    /** Створює групу; повертає chatId. Кидає виняток з текстом помилки сервера. */
    public String createGroup(String name, String description, List<String> participantIds, File avatarFile) throws Exception {
        String avatarUrl = avatarFile != null ? uploadFile(avatarFile, "channels") : null;
        List<String> ids = participantIds == null ? new ArrayList<>()
                : participantIds.stream().filter(Objects::nonNull).distinct().collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        return str(EdgeFunctionClient.action(FN_CHAT, "create-group",
                "name", name, "description", description, "participantIds", ids, "avatarUrl", avatarUrl), "chatId");
    }

    public void createChannel(String name, String description, String avatarUrl, String creatorId) throws Exception {
        createChannel(name, description, avatarUrl, null, false, null);
    }

    /** Створює канал; повертає chatId. */
    public String createChannel(String name, String description, String avatarUrl, String handle,
                                boolean isPublic, List<String> subscriberIds) throws Exception {
        return str(EdgeFunctionClient.action(FN_CHAT, "create-channel",
                "name", name, "description", description, "avatarUrl", avatarUrl,
                "handle", handle, "isPublic", isPublic,
                "subscriberIds", subscriberIds != null ? subscriberIds : new ArrayList<String>()), "chatId");
    }

    /** {valid, available} для @handle каналу. */
    public boolean[] checkChannelHandle(String handle, String chatId) {
        try {
            Map<String, Object> r = EdgeFunctionClient.action(FN_CHAT, "check-handle", "handle", handle, "chatId", chatId);
            return new boolean[]{bool(r, "valid"), bool(r, "available")};
        } catch (Exception e) {
            return new boolean[]{false, false};
        }
    }

    /** Пошук публічних каналів за назвою або @handle. */
    public List<ChatHead> searchChannels(String query) {
        List<ChatHead> out = new ArrayList<>();
        try {
            for (Map<String, Object> c : listOf(EdgeFunctionClient.action(FN_CHAT, "search-channels", "query", query), "channels")) {
                ChatHead h = new ChatHead(str(c, "id"), str(c, "name"), str(c, "avatar_url"), "channel");
                h.setDescription(str(c, "description"));
                h.setHandle(str(c, "handle"));
                h.setPublic(true);
                h.setMembersCount(intOf(c.get("members_count")));
                h.setMyRole(bool(c, "joined") ? "member" : null);
                out.add(h);
            }
        } catch (Exception e) {
            System.err.println("[search-channels] " + e.getMessage());
        }
        return out;
    }

    public boolean joinChannel(String chatId) {
        return EdgeFunctionClient.actionOk(FN_CHAT, "join-channel", "chatId", chatId);
    }

    public boolean leaveChat(String chatId) {
        return EdgeFunctionClient.actionOk(FN_CHAT, "leave-chat", "chatId", chatId);
    }

    public int addChatMembers(String chatId, List<String> userIds) throws Exception {
        return intOf(EdgeFunctionClient.action(FN_CHAT, "add-members", "chatId", chatId, "userIds", userIds).get("added"));
    }

    public boolean removeChatMember(String chatId, String userId) {
        return EdgeFunctionClient.actionOk(FN_CHAT, "remove-member", "chatId", chatId, "userId", userId);
    }

    public boolean setChatRole(String chatId, String userId, String role) {
        return EdgeFunctionClient.actionOk(FN_CHAT, "set-role", "chatId", chatId, "userId", userId, "role", role);
    }

    public void updateChat(String chatId, String name, String description, String avatarUrl) throws Exception {
        EdgeFunctionClient.action(FN_CHAT, "update-chat", "chatId", chatId,
                "name", name, "description", description, "avatarUrl", avatarUrl);
    }

    private static int intOf(Object v) {
        if (v instanceof Number n) return n.intValue();
        try { return v != null ? Integer.parseInt(v.toString()) : 0; } catch (Exception e) { return 0; }
    }

    private static void applyPreview(ChatHead head, Map<String, Object> row) {
        head.setLastMessage(str(row, "last_message"));
        head.setLastMessageAt(parseTimestamp(row.get("last_message_at")));
        head.setLastSenderId(str(row, "last_sender_id"));
        head.setLastSenderName(str(row, "last_sender_name"));
        head.setUnreadCount(intOf(row.get("unread_count")));
        head.setUnreadMentions(intOf(row.get("unread_mentions")));
        head.setMutedUntil(parseTimestamp(row.get("muted_until")));
    }

    /** Вимкнути сповіщення до часу until (null — увімкнути, "forever" — назавжди). */
    public boolean setChatMute(String chatId, String until) {
        return EdgeFunctionClient.actionOk(FN_CHAT, "set-mute", "chatId", chatId, "until", until);
    }

    /** Очистити історію: для мене або (лише приватний чат) для обох. */
    public boolean clearChatHistory(String chatId, boolean forEveryone) {
        return EdgeFunctionClient.actionOk(FN_CHAT, "clear-history", "chatId", chatId, "forEveryone", forEveryone);
    }

    public List<ChatHead> getUserChats(String userId) {
        List<ChatHead> result = new ArrayList<>();
        try {
            Map<String, Object> data = EdgeFunctionClient.action(FN_CHAT, "sidebar");

            for (Map<String, Object> row : listOf(data, "privateChats")) {
                String firstName = str(row, "partner_first_name");
                String lastName = str(row, "partner_last_name");
                String name = ((firstName != null ? firstName : "") + " " + (lastName != null ? lastName : "")).trim();

                ChatHead head = new ChatHead(str(row, "chat_id"), name, str(row, "partner_avatar_url"), "private");
                head.setPartnerId(str(row, "partner_id"));
                String email = str(row, "partner_email");
                head.setPartnerEmail(email != null ? email : "");
                head.setPinned(bool(row, "is_pinned"));
                applyPreview(head, row);
                head.setStreak(parseStreak(row));
                result.add(head);
            }
            addNestedChats(result, listOf(data, "groupChats"), "group");
            addNestedChats(result, listOf(data, "channelChats"), "channel");

            // Секретні чати (наскрізне шифрування)
            for (Map<String, Object> row : listOf(data, "secretChats")) {
                String firstName = str(row, "partner_first_name");
                String lastName = str(row, "partner_last_name");
                String name = ((firstName != null ? firstName : "") + " " + (lastName != null ? lastName : "")).trim();
                ChatHead head = new ChatHead(str(row, "chat_id"), name, str(row, "partner_avatar_url"), "secret");
                head.setPartnerId(str(row, "partner_id"));
                String email = str(row, "partner_email");
                head.setPartnerEmail(email != null ? email : "");
                head.setPinned(bool(row, "is_pinned"));
                head.setSecretState(str(row, "secret_state"));
                head.setSecretTtl(intOf(row.get("secret_ttl")));
                head.setSecretInitiatorId(str(row, "initiator_id"));
                head.setSecretMyDevice(str(row, "my_device"));
                head.setSecretPartnerReady(bool(row, "partner_ready"));
                applyPreview(head, row);
                // Прев'ю — шифротекст: показуємо лише «секретне повідомлення» (і не кешуємо текст на диск)
                if (head.getLastMessage() != null) {
                    String t = LanguageManager.getInstance().getString("secret.preview");
                    head.setLastMessage("🔒 " + (t == null || t.equals("secret.preview") ? "Секретне повідомлення" : t));
                }
                if (head.getLastMessageAt() == null) head.setLastMessageAt(parseTimestamp(row.get("created_at")));
                SecretVault.markSecret(head.getChatId());
                result.add(head);
            }

            // «Мої нотатки» — завжди перші в списку
            Object notes = data.get("notesChat");
            if (notes instanceof Map<?, ?> nm) {
                @SuppressWarnings("unchecked") Map<String, Object> n = (Map<String, Object>) nm;
                String title = LanguageManager.getInstance().getString("notes.title");
                if (title == null || title.isBlank() || title.equals("notes.title")) title = "Мої нотатки";
                ChatHead head = new ChatHead(str(n, "id"), title, null, "notes");
                head.setPinned(bool(n, "is_pinned"));
                applyPreview(head, n);
                if (head.getLastMessageAt() == null) head.setLastMessageAt(parseTimestamp(n.get("created_at")));
                result.add(head);
            }

            // Закріплені зверху, далі — за часом останнього повідомлення
            result.sort((a, b) -> {
                int notesFirst = Boolean.compare(b.isNotes(), a.isNotes());
                if (notesFirst != 0) return notesFirst;
                int pin = Boolean.compare(b.isPinned(), a.isPinned());
                if (pin != 0) return pin;
                LocalDateTime ta = a.getLastMessageAt(), tb = b.getLastMessageAt();
                if (ta == null && tb == null) return 0;
                if (ta == null) return 1;
                if (tb == null) return -1;
                return tb.compareTo(ta);
            });
        } catch (Exception e) {
            System.err.println("[getUserChats] " + e.getMessage());
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private void addNestedChats(List<ChatHead> out, List<Map<String, Object>> rows, String type) {
        for (Map<String, Object> row : rows) {
            Object c = row.get("chats");
            if (!(c instanceof Map)) continue;
            Map<String, Object> chat = (Map<String, Object>) c;
            ChatHead head = new ChatHead(str(chat, "id"), str(chat, "name"), str(chat, "avatar_url"), type);
            head.setPinned(bool(chat, "is_pinned"));
            head.setDescription(str(chat, "description"));
            head.setHandle(str(chat, "handle"));
            head.setPublic(bool(chat, "is_public"));
            head.setOwnerId(str(chat, "owner_id"));
            String role = str(chat, "my_role");
            head.setMyRole(role != null ? role : "member");
            head.setMembersCount(intOf(chat.get("members_count")));
            applyPreview(head, chat);
            // Чат без повідомлень сортуємо за часом створення
            if (head.getLastMessageAt() == null) head.setLastMessageAt(parseTimestamp(chat.get("created_at")));
            out.add(head);
        }
    }

    /** Повертає ID усіх чатів користувача (використовується для виявлення нових чатів). */
    public Set<String> getActiveChatEmails(String myUserId) {
        Set<String> ids = new HashSet<>();
        try {
            Map<String, Object> result = EdgeFunctionClient.action(FN_CHAT, "my-chat-ids");
            Object list = result.get("chatIds");
            if (list instanceof List<?> l) l.forEach(x -> ids.add(String.valueOf(x)));
        } catch (Exception e) {
            System.err.println("[my-chat-ids] " + e.getMessage());
        }
        return ids;
    }

    public boolean deleteChat(String chatId) {
        return EdgeFunctionClient.actionOk(FN_CHAT, "delete-chat", "chatId", chatId);
    }

    public boolean pinChat(String chatId) {
        return EdgeFunctionClient.actionOk(FN_CHAT, "toggle-pin", "chatId", chatId);
    }

    public List<User> getChatParticipants(String chatId) {
        try {
            Map<String, Object> result = EdgeFunctionClient.action(FN_CHAT, "participants", "chatId", chatId);
            return listOf(result, "participants").stream().map(this::mapToUser).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        } catch (Exception e) {
            System.err.println("[participants] " + e.getMessage());
            return new ArrayList<>();
        }
    }

    // ══════════════════════════════════════════════════════════
    // Повідомлення
    // ══════════════════════════════════════════════════════════

    public String sendMessageToChat(String chatId, String senderId, String content, String replyToMessageId) {
        try {
            // Секретний чат: на сервер іде лише шифротекст
            if (SecretVault.isSecret(chatId)) content = SecretVault.encrypt(chatId, content);
            return str(EdgeFunctionClient.action(FN_MESSAGES, "send",
                    "chatId", chatId, "content", content, "replyToMessageId", replyToMessageId), "id");
        } catch (Exception e) {
            System.err.println("[sendMessageToChat] " + e.getMessage());
            return null;
        }
    }

    public boolean editMessage(String messageId, String newContent, String currentUserId) {
        return EdgeFunctionClient.actionOk(FN_MESSAGES, "edit", "messageId", messageId, "newContent", newContent);
    }

    public List<Message> getMessagesByChatId(String chatId) {
        try {
            return listOf(EdgeFunctionClient.action(FN_MESSAGES, "list", "chatId", chatId), "messages").stream()
                    .map(this::mapToMessage).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        } catch (Exception e) {
            System.err.println("[getMessagesByChatId] " + e.getMessage());
            return new ArrayList<>();
        }
    }

    /** Лише N останніх повідомлень, без списку учасників — для частого опитування відкритого чату. */
    public List<Message> getRecentMessages(String chatId, int tail) {
        try {
            return listOf(EdgeFunctionClient.action(FN_MESSAGES, "list", "chatId", chatId, "tail", tail, "light", true), "messages").stream()
                    .map(this::mapToMessage).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        } catch (Exception e) {
            System.err.println("[getRecentMessages] " + e.getMessage());
            return null;   // null = помилка мережі (не плутати з «повідомлень немає»)
        }
    }

    public List<Message> getChatHistory(String myUserId, String partnerUserId) {
        String chatId = createPrivateChatIfNotExists(myUserId, partnerUserId);
        return chatId != null ? getMessagesByChatId(chatId) : new ArrayList<>();
    }

    public String getLastMessagePreview(String chatId) {
        List<Message> messages = getMessagesByChatId(chatId);
        if (messages.isEmpty()) return I18n.tr("chat_info.no_messages", "Немає повідомлень");
        String c = messages.get(messages.size() - 1).getContent();
        if (c == null) return "🔒 " + I18n.tr("alert.error.title", "Помилка");
        if (c.startsWith("STICKER:")) return I18n.tr("chat_info.sticker", "Стікер");
        if (c.startsWith("AUDIO:")) return I18n.tr("chat_info.voice", "Аудіоповідомлення");
        if (c.startsWith("VOICE:")) return I18n.tr("voice.title", "Голосове повідомлення");
        if (c.startsWith("FILE:")) return I18n.tr("chat_info.file", "Файл");
        return c.length() > 20 ? c.substring(0, 20) + "..." : c;
    }

    public void markMessagesAsRead(String chatId, String myUserId) {
        EdgeFunctionClient.actionOk(FN_MESSAGES, "mark-read", "chatId", chatId);
    }

    /** Результат синхронізації: нові чужі повідомлення, «зліпок» списку чатів і онлайн співрозмовників. */
    public record SyncState(List<Message> messages, String sig, Map<String, Boolean> presence,
                            List<PlannerService.Reminder> reminders) {}

    /**
     * Одна «синхронізація» замість кількох запитів: messages/sync.
     * Повертає null, якщо сервер недоступний (тоді клієнт спробує пізніше).
     */
    @SuppressWarnings("unchecked")
    public SyncState sync() {
        try {
            Map<String, Object> result = EdgeFunctionClient.action(FN_MESSAGES, "sync");
            Object call = result.get("incomingCall");
            incomingCall = call instanceof Map ? (Map<String, Object>) call : null;
            List<Message> msgs = listOf(result, "messages").stream().map(this::mapToMessage)
                    .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
            Map<String, Boolean> presence = new HashMap<>();
            if (result.get("presence") instanceof Map<?, ?> pm) {
                for (Map.Entry<?, ?> e : pm.entrySet()) presence.put(String.valueOf(e.getKey()), Boolean.TRUE.equals(e.getValue()));
            }
            return new SyncState(msgs, str(result, "sig"), presence, PlannerService.fromSync(result.get("reminders")));
        } catch (Exception e) {
            System.err.println("[sync] " + e.getMessage());
            return null;
        }
    }

    /** Дзвінок, що зараз дзвонить мені (з останнього опитування unread), або null. */
    private volatile Map<String, Object> incomingCall;

    public Map<String, Object> getIncomingCall() {
        return incomingCall;
    }

    @SuppressWarnings("unchecked")
    public List<Message> getUnreadMessagesForUser(String myUserId) {
        try {
            Map<String, Object> result = EdgeFunctionClient.action(FN_MESSAGES, "unread");
            Object call = result.get("incomingCall");
            incomingCall = call instanceof Map ? (Map<String, Object>) call : null;
            return listOf(result, "messages").stream().map(this::mapToMessage).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        } catch (Exception e) {
            System.err.println("[unread-messages] " + e.getMessage());
            return new ArrayList<>();
        }
    }

    // ══════════════════════════════════════════════════════════
    // Секретні чати
    // ══════════════════════════════════════════════════════════

    /** Новий секретний чат: повертає chatId (ключ уже згенеровано на пристрої). */
    public String secretStart(String partnerId, String pubKey) throws Exception {
        return str(EdgeFunctionClient.action(FN_CHAT, "secret-start",
                "partnerId", partnerId, "pubKey", pubKey, "deviceId", SecretVault.deviceId()), "chatId");
    }

    /** Прийняти секретний чат на цьому пристрої. Кидає OTHER_DEVICE, якщо його вже відкрито деінде. */
    public void secretAccept(String chatId, String pubKey) throws Exception {
        EdgeFunctionClient.action(FN_CHAT, "secret-accept", "chatId", chatId, "pubKey", pubKey, "deviceId", SecretVault.deviceId());
    }

    public Map<String, Object> secretInfo(String chatId) throws Exception {
        return EdgeFunctionClient.action(FN_CHAT, "secret-info", "chatId", chatId);
    }

    // ══════════════════════════════════════════════════════════
    // Вогник і тотем
    // ══════════════════════════════════════════════════════════

    private static edu.linkup.model.Streak parseStreak(Map<String, Object> row) {
        Object sp = row.get("totem_species");
        return new edu.linkup.model.Streak(intOf(row.get("streak")), intOf(row.get("streak_best")), intOf(row.get("streak_xp")),
                bool(row, "streak_today_me"), bool(row, "streak_today_other"),
                sp instanceof Number n ? n.intValue() : null, str(row, "totem_name"));
    }

    public edu.linkup.model.Streak totemInfo(String chatId) throws Exception {
        return parseStreak(EdgeFunctionClient.action(FN_CHAT, "totem", "chatId", chatId));
    }

    public boolean renameTotem(String chatId, String name) {
        return EdgeFunctionClient.actionOk(FN_CHAT, "totem-rename", "chatId", chatId, "name", name);
    }

    /** Розпізнати голосове в текст (кешується на сервері). Кидає EdgeFunctionException (503 — не налаштовано). */
    public String transcribeVoice(String messageId) throws Exception {
        return str(EdgeFunctionClient.action("voice", "transcribe", "messageId", messageId), "text");
    }

    /**
     * Голосові чату, у розшифровці яких є query (від найновіших). Шукає лише серед уже розшифрованих
     * («в текст» хтось натискав). Блокуючий; кидає EdgeFunctionException при помилці сервера.
     */
    public List<edu.linkup.model.SearchHit> searchVoice(String chatId, String query) throws Exception {
        List<edu.linkup.model.SearchHit> out = new ArrayList<>();
        for (Map<String, Object> r : listOf(EdgeFunctionClient.action("voice", "search", "chatId", chatId, "query", query), "results")) {
            List<int[]> hits = new ArrayList<>();
            if (r.get("hits") instanceof List<?> hl) {
                for (Object h : hl) {
                    if (h instanceof List<?> p && p.size() == 2 && p.get(0) instanceof Number a && p.get(1) instanceof Number b) {
                        hits.add(new int[]{a.intValue(), b.intValue()});
                    }
                }
            }
            out.add(new edu.linkup.model.SearchHit(str(r, "id"), edu.linkup.model.SearchHit.Kind.VOICE,
                    str(r, "sender_id"), str(r, "sender_name"), parseTimestamp(r.get("created_at")),
                    Objects.requireNonNullElse(str(r, "snippet"), ""), hits, intOf(r.get("count")), str(r, "text")));
        }
        return out;
    }

    public boolean secretSetTtl(String chatId, int ttl) {
        return EdgeFunctionClient.actionOk(FN_CHAT, "secret-ttl", "chatId", chatId, "ttl", ttl);
    }

    /** Видалення власного повідомлення. */
    public boolean deleteMessage(String messageId, String currentUserId) {
        return EdgeFunctionClient.actionOk(FN_MESSAGES, "delete", "messageId", messageId);
    }

    // ══════════════════════════════════════════════════════════
    // Онлайн-статус і "друкує..." (presence)
    // ══════════════════════════════════════════════════════════

    public void sendHeartbeat(String email) {
        EdgeFunctionClient.actionOk(FN_PRESENCE, "heartbeat");
    }

    public void setUserOffline(String email) {
        EdgeFunctionClient.actionOk(FN_PRESENCE, "offline");
    }

    public boolean isUserOnline(String email) {
        if (email == null || email.isBlank()) return false;
        try {
            return bool(EdgeFunctionClient.action(FN_PRESENCE, "is-online", "email", email), "online");
        } catch (Exception e) {
            return false;
        }
    }

    /** Онлайн-статуси кількох користувачів одним запитом: email → online. */
    public Map<String, Boolean> getOnlineStatuses(Collection<String> emails) {
        Map<String, Boolean> out = new HashMap<>();
        if (emails == null || emails.isEmpty()) return out;
        try {
            Map<String, Object> result = EdgeFunctionClient.action(FN_PRESENCE, "status", "emails", new ArrayList<>(emails));
            Object s = result.get("statuses");
            if (s instanceof Map<?, ?> m) m.forEach((k, v) -> out.put(String.valueOf(k), Boolean.TRUE.equals(v)));
        } catch (Exception e) {
            System.err.println("[presence:status] " + e.getMessage());
        }
        return out;
    }

    public void setTypingStatus(String myEmail, String partnerEmail) {
        if (myEmail == null || partnerEmail == null) return;
        EdgeFunctionClient.actionOk(FN_PRESENCE, "typing", "partnerEmail", partnerEmail);
    }

    /** Чи друкує senderEmail повідомлення для receiverEmail просто зараз. */
    public boolean isUserTyping(String senderEmail, String receiverEmail) {
        if (senderEmail == null || receiverEmail == null) return false;
        try {
            return bool(EdgeFunctionClient.action(FN_PRESENCE, "is-typing",
                    "senderEmail", senderEmail), "typing");
        } catch (Exception e) {
            return false;
        }
    }

    // ══════════════════════════════════════════════════════════
    // Блокування та скарги
    // ══════════════════════════════════════════════════════════

    public boolean blockUser(String blockerId, String blockedId, String reason) {
        return EdgeFunctionClient.actionOk(FN_CHAT, "block-user",
                "blockedId", blockedId, "reason", reason);
    }

    public boolean unblockUser(String blockerId, String blockedId) {
        return EdgeFunctionClient.actionOk(FN_CHAT, "unblock-user", "blockedId", blockedId);
    }

    /** true, якщо partnerId заблокував мене. */
    public boolean isBlockedBy(String myId, String partnerId) {
        if (myId == null || partnerId == null) return false;
        try {
            return bool(EdgeFunctionClient.action(FN_CHAT, "is-blocked", "partnerId", partnerId),
                    "blockedByPartner");
        } catch (Exception e) {
            return false;
        }
    }

    public boolean reportContent(String chatId, String messageId, String reporterId, String reason) {
        return EdgeFunctionClient.actionOk(FN_CHAT, "report",
                "chatId", chatId, "messageId", messageId, "reason", reason);
    }

    // ══════════════════════════════════════════════════════════
    // Системні сповіщення (broadcasts)
    // ══════════════════════════════════════════════════════════

    public List<edu.linkup.model.SystemBroadcast> getAllBroadcasts() {
        try {
            return listOf(EdgeFunctionClient.action(FN_BROADCAST, "list"), "broadcasts").stream()
                    .map(b -> new edu.linkup.model.SystemBroadcast(
                            str(b, "id"), str(b, "title"), str(b, "content"), str(b, "type"),
                            Objects.requireNonNullElse(parseTimestamp(b.get("created_at")), LocalDateTime.now())))
                    .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        } catch (Exception e) {
            System.err.println("[broadcasts:list] " + e.getMessage());
            return new ArrayList<>();
        }
    }

    public boolean hasUnreadBroadcasts(String userId) {
        try {
            return bool(EdgeFunctionClient.action(FN_BROADCAST, "has-unread"), "hasUnread");
        } catch (Exception e) {
            return false;
        }
    }

    public void markBroadcastsAsRead(String userId) {
        EdgeFunctionClient.actionOk(FN_BROADCAST, "mark-read");
    }

    public edu.linkup.model.AppVersion getLatestVersion() {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(SUPABASE_URL + "/rest/v1/app_versions?select=*&order=id.desc&limit=1"))
                    .header("apikey", SUPABASE_KEY)
                    .header("Authorization", "Bearer " + SUPABASE_KEY)
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            String json = HTTP_CLIENT.send(request, HttpResponse.BodyHandlers.ofString()).body();
            if (json == null || json.length() < 10) return null;

            String version = extractValueFromJson(json, "\"version\":\"");
            String notes = extractValueFromJson(json, "\"release_notes\":\"");
            String url = extractValueFromJson(json, "\"download_url\":\"");
            boolean isCritical = json.contains("\"is_critical\":true");

            if (version != null && url != null) {
                if (notes == null || notes.isEmpty()) {
                    notes = I18n.tr("update.default_notes", "Містить важливі виправлення та покращення стабільності.");
                }
                return new edu.linkup.model.AppVersion(version, notes, url, isCritical);
            }
        } catch (Exception e) {
            System.err.println("Помилка перевірки оновлень: " + e.getMessage());
        }
        return null;
    }

    private String extractValueFromJson(String json, String keyPattern) {
        int start = json.indexOf(keyPattern);
        if (start == -1) return null;
        start += keyPattern.length();
        int end = json.indexOf("\"", start);
        if (end == -1) return null;
        return json.substring(start, end).replace("\\n", "\n").replace("\\r", "");
    }

    /** Нова QR-сесія для входу з телефону. Повертає { token, pollSecret, expiresAt }. */
    public Map<String, Object> createQrSession() throws Exception {
        return EdgeFunctionClient.qrCreate();
    }

    /**
     * Опитує статус QR-сесії. null — ще чекаємо; AuthResult — телефон підтвердив вхід.
     * Кидає виняток, якщо сесія прострочена.
     */
    public AuthResult pollQrSession(String token, String pollSecret, boolean remember) throws Exception {
        Map<String, Object> r = EdgeFunctionClient.qrPoll(token, pollSecret, remember);
        String status = str(r, "status");
        if ("approved".equals(status)) return toAuthResult(r);
        if ("pending".equals(status)) return null;
        throw new IllegalStateException("QR " + status);
    }
}
