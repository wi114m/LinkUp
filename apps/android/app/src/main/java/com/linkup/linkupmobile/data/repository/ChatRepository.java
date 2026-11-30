package com.linkup.linkupmobile.data.repository;

import com.linkup.linkupmobile.utils.L;

import android.content.Context;
import android.net.Uri;

import androidx.annotation.NonNull;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.data.api.CloudinaryUploader;
import com.linkup.linkupmobile.data.api.ContentFormat;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.data.model.User;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Чати, повідомлення та профілі через Edge Functions (chat-actions, messages, user-profile, upload).
 * Публічні методи й колбеки збережено, щоб Activity працювали без змін.
 * Параметри userId/senderId лишились у сигнатурах для сумісності — сервер бере користувача із сесії.
 */
public class ChatRepository {

    // --- Інтерфейси Callback-ів ---
    public interface UsersCallback {
        void onSuccess(List<User> users);
        void onError(String message);
    }

    public interface ChatsCallback {
        void onSuccess(List<Chat> chats);
        void onError(String message);
    }

    public interface SendMessageCallback {
        void onSuccess();
        void onError(String message);
    }

    public interface LoadMessagesCallback {
        void onSuccess(List<Message> messages);
        void onError(String message);
    }

    public interface ActionCallback {
        void onSuccess();
        void onError(String message);
    }

    public interface StringCallback {
        void onResult(String data);
        void onError(String error);
    }

    public interface UserExistCallback {
        void onUserStatus(boolean exists, boolean isNetworkError);
    }

    /** Як Edge, але onSuccess — у фоновому потоці; результат віддаємо через EdgeClient.main(...). */
    private static abstract class BgEdge extends Edge implements EdgeClient.Background { }

    /**
     * Повідомлення в пам'яті (останні ~30 чатів): чат відкривається з них миттєво — без читання диска
     * й без очікування мережі. Свіжі дані з сервера потім тихо доповнюють список.
     */
    private static final android.util.LruCache<String, List<Message>> MEMO = new android.util.LruCache<>(30);

    /** Менший кеш повідомлень у пам'яті (слабкі телефони). */
    public static void shrinkMemo(int max) { MEMO.resize(max); }

    /** Відповідь на нестачу пам'яті: спершу ріжемо, у критичному випадку — звільняємо все. */
    public static void trimMemory(int level) {
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE
                || level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) MEMO.evictAll();
        else if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) MEMO.trimToSize(6);
    }

    public static List<Message> memo(String chatId) {
        return chatId == null ? null : MEMO.get(chatId);
    }

    public static void memoPut(String chatId, List<Message> list) {
        if (chatId != null && list != null && !list.isEmpty()) MEMO.put(chatId, list);
    }

    /**
     * Наперед підготувати чати, які людина найімовірніше відкриє: збережене з диска — у пам'ять,
     * а для чатів без збереженого (не більше networkMax) — тихо завантажити з сервера.
     */
    public void prefetchMessages(List<String> chatIds, int networkMax) {
        final List<String> ids = new ArrayList<>(chatIds);
        com.linkup.linkupmobile.utils.LocalCache.IO.execute(() -> {
            List<String> missing = new ArrayList<>();
            for (String id : ids) {
                if (MEMO.get(id) != null) continue;
                String raw = com.linkup.linkupmobile.utils.LocalCache.read("msgs_" + id);
                if (raw == null) { missing.add(id); continue; }
                try {
                    JsonArray arr = com.google.gson.JsonParser.parseString(raw).getAsJsonArray();
                    List<Message> out = new ArrayList<>(arr.size());
                    for (JsonElement e : arr) if (e.isJsonObject()) out.add(ContentFormat.toMessage(e.getAsJsonObject()));
                    memoPut(id, out);
                } catch (Exception ignored) { }
            }
            for (int i = 0; i < Math.min(networkMax, missing.size()); i++) {
                final String id = missing.get(i);
                EdgeClient.main(() -> getChatMessages(id, TAIL, new LoadMessagesCallback() {
                    @Override public void onSuccess(List<Message> messages) { }
                    @Override public void onError(String message) { }
                }));
            }
        });
    }

    /** Скільки останніх повідомлень вантажимо при відкритті чату (старіші — коли догорнули до верху). */
    public static final int TAIL = 120;

    /** Колбек, який передає помилку як рядок. */
    private static abstract class Edge implements EdgeClient.ResultCallback {
        abstract void fail(String message);

        @Override
        public void onError(int status, @NonNull String error) {
            fail(error);
        }
    }

    // ==========================================
    // 1. АКАУНТ І ПРОФІЛІ
    // ==========================================

    /** Перевірка сесії/акаунта. "DELETED" — акаунта немає; SESSION_INVALID обробляє EdgeClient. */
    public void verifyAccountExists(String userId, ActionCallback callback) {
        EdgeClient.action(EdgeClient.FN_PROFILE, "me", new EdgeClient.ResultCallback() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                callback.onSuccess();
            }

            @Override
            public void onError(int status, @NonNull String error) {
                if (status == 404) callback.onError("DELETED");
                else if (status == EdgeClient.STATUS_NETWORK) callback.onError("NETWORK");
                else callback.onError("SERVER_ERROR");
            }
        });
    }

    public void verifyUserExists(String userId, UserExistCallback callback) {
        EdgeClient.action(EdgeClient.FN_PROFILE, "me", new EdgeClient.ResultCallback() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                callback.onUserStatus(true, false);
            }

            @Override
            public void onError(int status, @NonNull String error) {
                // 404 — акаунт видалено. 401 (сесія) EdgeClient уже обробив сам → не дублюємо.
                if (status == 404) callback.onUserStatus(false, false);
                else callback.onUserStatus(true, true);
            }
        });
    }

    public void getUserProfile(String userId, UsersCallback callback) {
        String clean = userId != null ? userId.trim() : "";
        EdgeClient.action(EdgeClient.FN_PROFILE, "get", new EdgeClient.ResultCallback() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                JsonObject u = EdgeClient.obj(r, "user");
                if (u == null) {
                    callback.onError("DELETED");
                    return;
                }
                List<User> list = new ArrayList<>();
                list.add(AuthRepository.parseUser(u));
                callback.onSuccess(list);
            }

            @Override
            public void onError(int status, @NonNull String error) {
                callback.onError(status == 404 ? "DELETED" : error);
            }
        }, "userId", clean);
    }

    /** Усі користувачі, крім мене. */
    public void getRecommendations(String myEmail, UsersCallback callback) {
        EdgeClient.action(EdgeClient.FN_PROFILE, "list", new Edge() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                callback.onSuccess(parseUsers(EdgeClient.arr(r, "users")));
            }

            @Override
            void fail(String message) {
                callback.onError(message);
            }
        });
    }

    public interface ChannelsCallback {
        void onResult(JsonArray channels);
        void onError(String message);
    }

    /** Публічні канали за назвою або @handle (chat-actions/search-channels). */
    public void searchChannels(String query, ChannelsCallback cb) {
        if (query == null || query.trim().length() < 2) { cb.onResult(new JsonArray()); return; }
        EdgeClient.action(EdgeClient.FN_CHAT, "search-channels", new Edge() {
            @Override public void onSuccess(@NonNull JsonObject r) { cb.onResult(EdgeClient.arr(r, "channels")); }
            @Override void fail(String message) { cb.onError(message); }
        }, "query", query.trim());
    }

    /** Підписатися на публічний канал. */
    public void joinChannel(String chatId, ActionCallback cb) {
        EdgeClient.action(EdgeClient.FN_CHAT, "join-channel", simple(cb), "chatId", chatId);
    }

    /** Код запрошення в групу / канал (лише власник і адміни). */
    public void inviteLink(String chatId, StringCallback cb) {
        EdgeClient.action(EdgeClient.FN_CHAT, "invite-link", new Edge() {
            @Override public void onSuccess(@NonNull JsonObject r) {
                String code = EdgeClient.str(r, "code");
                if (code == null || code.isEmpty()) cb.onError("no code"); else cb.onResult(code);
            }
            @Override void fail(String message) { cb.onError(message); }
        }, "chatId", chatId);
    }

    /** Що за чат за запрошенням: { chatId, type, name, description, avatarUrl, membersCount, joined }. */
    public void inviteInfo(String code, JsonObjectCallback cb) {
        EdgeClient.action(EdgeClient.FN_CHAT, "invite-info", new Edge() {
            @Override public void onSuccess(@NonNull JsonObject r) { cb.onResult(r); }
            @Override void fail(String message) { cb.onError(message); }
        }, "code", code);
    }

    /** Приєднатися за запрошенням → chatId. */
    public void joinByLink(String code, StringCallback cb) {
        EdgeClient.action(EdgeClient.FN_CHAT, "join-link", new Edge() {
            @Override public void onSuccess(@NonNull JsonObject r) {
                String id = EdgeClient.str(r, "chatId");
                if (id == null || id.isEmpty()) cb.onError("no chat"); else cb.onResult(id);
            }
            @Override void fail(String message) { cb.onError(message); }
        }, "code", code);
    }

    /** Пошук за ім'ям/прізвищем/email/тегом (на сервері, до 20 результатів). */
    public void searchUsersLocally(String myEmail, String query, UsersCallback callback) {
        if (query == null || query.trim().length() < 2) {
            callback.onSuccess(new ArrayList<>());
            return;
        }
        EdgeClient.action(EdgeClient.FN_PROFILE, "search", new Edge() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                callback.onSuccess(parseUsers(EdgeClient.arr(r, "users")));
            }

            @Override
            void fail(String message) {
                callback.onError(message);
            }
        }, "query", query.trim());
    }

    private static List<User> parseUsers(JsonArray arr) {
        List<User> out = new ArrayList<>();
        for (JsonElement e : arr) {
            if (e.isJsonObject()) out.add(AuthRepository.parseUser(e.getAsJsonObject()));
        }
        return out;
    }

    public void updateUserProfile(String userId, String firstName, String lastName, String aboutMe, ActionCallback callback) {
        // update перезаписує всі текстові поля, тож дата народження береться з поточного профілю
        withMe(callback, me -> EdgeClient.action(EdgeClient.FN_PROFILE, "update", simple(callback),
                "firstName", firstName,
                "lastName", lastName != null ? lastName.trim() : "",
                "aboutMe", aboutMe != null ? aboutMe : "",
                "birthDate", EdgeClient.str(me, "birthDate")));
    }

    public void uploadUserAvatar(Context context, String userId, Uri imageUri, ActionCallback callback) {
        byte[] bytes;
        try {
            bytes = compressImage(context, imageUri);
        } catch (Exception e) {
            callback.onError("File Error: " + e.getMessage());
            return;
        }
        if (bytes == null) {
            callback.onError(L.t("Помилка обробки фото"));
            return;
        }
        CloudinaryUploader.upload(bytes, "avatar.jpg", "image/jpeg", CloudinaryUploader.FOLDER_AVATARS,
                new CloudinaryUploader.UploadCallback() {
                    @Override
                    public void onSuccess(@NonNull String url) {
                        withMe(callback, me -> EdgeClient.action(EdgeClient.FN_PROFILE, "update", simple(callback),
                                "firstName", EdgeClient.str(me, "firstName"),
                                "lastName", EdgeClient.str(me, "lastName"),
                                "aboutMe", EdgeClient.str(me, "aboutMe"),
                                "birthDate", EdgeClient.str(me, "birthDate"),
                                "avatarUrl", url));
                    }

                    @Override
                    public void onError(@NonNull String message) {
                        callback.onError(message);
                    }
                });
    }

    private interface MeConsumer { void accept(JsonObject me); }

    private void withMe(ActionCallback callback, MeConsumer next) {
        EdgeClient.action(EdgeClient.FN_PROFILE, "me", new Edge() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                JsonObject me = EdgeClient.obj(r, "user");
                next.accept(me != null ? me : new JsonObject());
            }

            @Override
            void fail(String message) {
                callback.onError(message);
            }
        });
    }

    private static EdgeClient.ResultCallback simple(ActionCallback callback) {
        return new EdgeClient.ResultCallback() {
            @Override
            public void onSuccess(@NonNull JsonObject result) {
                callback.onSuccess();
            }

            @Override
            public void onError(int status, @NonNull String error) {
                callback.onError(error);
            }
        };
    }

    // ==========================================
    // 2. СПИСОК ЧАТІВ
    // ==========================================

    public void getUserChats(String myUserId, ChatsCallback callback) {
        final String key = "sidebar_" + EdgeClient.getMyUserId();
        EdgeClient.action(EdgeClient.FN_CHAT, "sidebar", new BgEdge() {
            @Override
            public void onSuccess(@NonNull JsonObject data) {
                List<Chat> result = parseSidebar(data);
                com.linkup.linkupmobile.utils.LocalCache.put(key, data.toString());
                EdgeClient.main(() -> callback.onSuccess(result));
            }

            @Override
            void fail(String message) {
                callback.onError(message);
            }
        });
    }

    /** Збережений список чатів (показуємо миттєво, поки йде запит). Нічого не викликає, якщо кешу немає. */
    public void cachedChats(ChatsCallback callback) {
        final String key = "sidebar_" + EdgeClient.getMyUserId();
        com.linkup.linkupmobile.utils.LocalCache.IO.execute(() -> {
            String raw = com.linkup.linkupmobile.utils.LocalCache.read(key);
            if (raw == null) return;
            try {
                List<Chat> result = parseSidebar(com.google.gson.JsonParser.parseString(raw).getAsJsonObject());
                EdgeClient.main(() -> callback.onSuccess(result));
            } catch (Exception ignored) { }
        });
    }

    /** Чат зі збереженого списку — синхронно, лише з фонового потоку (сповіщення, ярлики). */
    public static Chat cachedChatSync(String chatId) {
        if (chatId == null) return null;
        String raw = com.linkup.linkupmobile.utils.LocalCache.read("sidebar_" + EdgeClient.getMyUserId());
        if (raw == null) return null;
        try {
            for (Chat c : parseSidebar(com.google.gson.JsonParser.parseString(raw).getAsJsonObject()))
                if (chatId.equals(c.getId())) return c;
        } catch (Exception ignored) { }
        return null;
    }

    private static List<Chat> parseSidebar(JsonObject data) {
        List<Chat> pinned = new ArrayList<>();
        List<Chat> rest = new ArrayList<>();

        // Особисті чати
        for (JsonElement e : EdgeClient.arr(data, "privateChats")) {
            JsonObject r = e.getAsJsonObject();
            String first = EdgeClient.str(r, "partner_first_name");
            String last = EdgeClient.str(r, "partner_last_name");
            String name = ((first != null ? first : "") + " " + (last != null ? last : "")).trim();
            Chat c = new Chat(EdgeClient.str(r, "chat_id"), name.isEmpty() ? L.t("Користувач") : name,
                    ContentFormat.previewText(EdgeClient.str(r, "last_message")),
                    EdgeClient.str(r, "last_message_at"),
                    EdgeClient.str(r, "partner_avatar_url"), false);
            c.setType("private");
            c.setPartnerId(EdgeClient.str(r, "partner_id"));
            c.setUnreadCount(EdgeClient.integer(r, "unread_count"));
            c.setLastSenderId(EdgeClient.str(r, "last_sender_id"));
            c.setPinned(EdgeClient.bool(r, "is_pinned"));
            c.setArchived(EdgeClient.bool(r, "is_archived"));
            c.setPinOrder(pinOrder(r));
            c.setMuted(EdgeClient.str(r, "muted_until") != null);
            c.setUnreadMentions(EdgeClient.integer(r, "unread_mentions"));
            c.setStreak(com.linkup.linkupmobile.data.model.Streak.from(r));
            if (c.getId() != null) { if (c.getStreak() != null) STREAKS.put(c.getId(), c.getStreak()); else STREAKS.remove(c.getId()); }
            (c.isPinned() ? pinned : rest).add(c);
        }

        // Групи та канали: формат { chats: {...} }
        addMulti(EdgeClient.arr(data, "groupChats"), "group", pinned, rest);
        addMulti(EdgeClient.arr(data, "channelChats"), "channel", pinned, rest);

        // Секретні чати (E2E) на мобільному поки не підтримуються — ключі живуть на десктопі.

        // «Мої нотатки» — звичайний чат: закріплений або на своєму місці за часом (як у Telegram)
        JsonObject notes = EdgeClient.obj(data, "notesChat");
        if (notes != null && EdgeClient.str(notes, "id") != null) {
            String at = EdgeClient.str(notes, "last_message_at");
            Chat n = new Chat(EdgeClient.str(notes, "id"), L.t("Мої нотатки 📝"),
                    ContentFormat.previewText(EdgeClient.str(notes, "last_message")),
                    at != null ? at : EdgeClient.str(notes, "created_at"), null, false);
            n.setType("notes");
            n.setLastSenderId(EdgeClient.str(notes, "last_sender_id"));
            n.setPinned(EdgeClient.bool(notes, "is_pinned"));
            n.setArchived(EdgeClient.bool(notes, "is_archived"));
            n.setPinOrder(pinOrder(notes));
            (n.isPinned() ? pinned : rest).add(n);
        }

        sortByTime(pinned);
        sortPinned(pinned);
        sortByTime(rest);

        List<Chat> result = new ArrayList<>();
        result.addAll(pinned);
        result.addAll(rest);
        return result;
    }

    private static Integer pinOrder(JsonObject o) {
        if (o == null || !o.has("pin_order") || o.get("pin_order").isJsonNull()) return null;
        try { return o.get("pin_order").getAsInt(); } catch (Exception e) { return null; }
    }

    /** Закріплені — за їхнім порядком (без порядку — нижче, за часом; сортування стабільне). */
    private static void sortPinned(List<Chat> list) {
        Collections.sort(list, (x, y) -> {
            Integer a = x.getPinOrder(), b = y.getPinOrder();
            if (a == null && b == null) return 0;
            if (a == null) return 1;
            if (b == null) return -1;
            return Integer.compare(a, b);
        });
    }

    /** Новий порядок закріплених (зверху вниз) — однаковий на всіх пристроях. */
    public void reorderPins(List<String> chatIds, ActionCallback cb) {
        JsonArray a = new JsonArray();
        for (String id : chatIds) if (id != null) a.add(id);
        EdgeClient.action(EdgeClient.FN_CHAT, "reorder-pins", simple(cb), "chatIds", a);
    }

    /** Сортування за часом (новіші вгорі); дату кожного чату розбираємо один раз, а не при кожному порівнянні. */
    private static void sortByTime(List<Chat> list) {
        java.util.IdentityHashMap<Chat, Long> t = new java.util.IdentityHashMap<>();
        for (Chat c : list) t.put(c, c.getTimestamp() == null ? Long.MIN_VALUE : epoch(c.getTimestamp()));
        Collections.sort(list, (x, y) -> Long.compare(t.get(y), t.get(x)));
    }

    private static void addMulti(JsonArray rows, String type, List<Chat> pinned, List<Chat> rest) {
        for (JsonElement e : rows) {
            JsonObject c = EdgeClient.obj(e.getAsJsonObject(), "chats");
            if (c == null) continue;
            String preview = ContentFormat.previewText(EdgeClient.str(c, "last_message"));
            String sender = EdgeClient.str(c, "last_sender_name");
            String lastSender = EdgeClient.str(c, "last_sender_id");
            boolean mine = lastSender != null && lastSender.equals(EdgeClient.getMyUserId());
            if (preview != null && sender != null && !sender.isEmpty() && "group".equals(type) && !mine) {
                preview = sender + ": " + preview;
            }
            String at = EdgeClient.str(c, "last_message_at");
            Chat chat = new Chat(EdgeClient.str(c, "id"), EdgeClient.str(c, "name"), preview,
                    at != null ? at : EdgeClient.str(c, "created_at"),
                    EdgeClient.str(c, "avatar_url"), true);
            chat.setType(type);
            chat.setUnreadCount(EdgeClient.integer(c, "unread_count"));
            chat.setLastSenderId(EdgeClient.str(c, "last_sender_id"));
            chat.setPinned(EdgeClient.bool(c, "is_pinned"));
            chat.setArchived(EdgeClient.bool(c, "is_archived"));
            chat.setPinOrder(pinOrder(c));
            chat.setMuted(EdgeClient.str(c, "muted_until") != null);
            chat.setUnreadMentions(EdgeClient.integer(c, "unread_mentions"));
            chat.setSystem(EdgeClient.bool(c, "is_system"));
            if ("group".equals(type)) {
                chat.setStreak(com.linkup.linkupmobile.data.model.Streak.from(c));
                if (chat.getId() != null) { if (chat.getStreak() != null) STREAKS.put(chat.getId(), chat.getStreak()); else STREAKS.remove(chat.getId()); }
            }
            (chat.isPinned() ? pinned : rest).add(chat);
        }
    }

    private static int byTimeDesc(Chat a, Chat b) {
        String ta = a.getTimestamp(), tb = b.getTimestamp();
        if (ta == null && tb == null) return 0;
        if (ta == null) return 1;
        if (tb == null) return -1;
        return Long.compare(epoch(tb), epoch(ta));
    }

    private static long epoch(String iso) {
        try {
            return java.time.OffsetDateTime.parse(iso).toInstant().toEpochMilli();
        } catch (Exception e) {
            return 0;
        }
    }

    // ==========================================
    // СИНХРОНІЗАЦІЯ (як у десктопа: messages/sync кожні кілька секунд)
    // ==========================================

    public interface SyncCallback {
        /** sig — "зліпок" списку чатів (змінився → перезавантажити); presence — хто зі співрозмовників онлайн. */
        void onSync(String sig, java.util.Map<String, Boolean> presence);
        void onError(String message);
    }

    public void sync(SyncCallback callback) {
        EdgeClient.action(EdgeClient.FN_MESSAGES, "sync", new Edge() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                java.util.Map<String, Boolean> presence = new java.util.HashMap<>();
                JsonObject p = EdgeClient.obj(r, "presence");
                if (p != null) for (String k : p.keySet()) presence.put(k, EdgeClient.bool(p, k));
                com.linkup.linkupmobile.call.CallManager.handleSync(r); // вхідний дзвінок
                callback.onSync(EdgeClient.str(r, "sig"), presence);
            }

            @Override
            void fail(String message) {
                callback.onError(message);
            }
        });
    }

    public interface JsonArrayCallback {
        void onResult(JsonArray items);
        void onError(String message);
    }

    /** Непрочитані повідомлення з усіх чатів (messages/sync → messages[], до 300 найсвіжіших). */
    public void unreadMessages(JsonArrayCallback cb) {
        EdgeClient.action(EdgeClient.FN_MESSAGES, "sync", new Edge() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                com.linkup.linkupmobile.call.CallManager.handleSync(r); // вхідний дзвінок не загубиться
                JsonArray msgs = EdgeClient.arr(r, "messages");
                com.linkup.linkupmobile.utils.LocalCache.put("unread_" + EdgeClient.getMyUserId(), msgs.toString());
                cb.onResult(msgs);
            }

            @Override
            void fail(String message) { cb.onError(message); }
        });
    }

    /** Збережені непрочитані (для миттєвого показу історії). */
    public void cachedUnread(JsonArrayCallback cb) {
        final String key = "unread_" + EdgeClient.getMyUserId();
        com.linkup.linkupmobile.utils.LocalCache.IO.execute(() -> {
            String raw = com.linkup.linkupmobile.utils.LocalCache.read(key);
            if (raw == null) return;
            try {
                JsonArray a = com.google.gson.JsonParser.parseString(raw).getAsJsonArray();
                EdgeClient.main(() -> cb.onResult(a));
            } catch (Exception ignored) { }
        });
    }

    /** Онлайн-сигнал (heartbeat), щоб інші бачили мене онлайн. */
    public interface PulseCallback {
        void onPulse(@NonNull JsonObject result);
        void onError(int status, @NonNull String message);
    }

    /**
     * Легкий пульс (messages/pulse): зліпок списку, онлайн, вхідний дзвінок, «зліпок» відкритого чату,
     * «друкує» співрозмовника; beat — заодно «я тут». Див. LiveSync.
     */
    public void pulse(String chatId, String partnerId, boolean beat, PulseCallback cb) {
        EdgeClient.action(EdgeClient.FN_MESSAGES, "pulse", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) { cb.onPulse(r); }
            @Override public void onError(int status, @NonNull String error) { cb.onError(status, error); }
        }, "chatId", chatId, "partnerId", partnerId, "beat", beat ? Boolean.TRUE : null);
    }

    public void heartbeat() {
        EdgeClient.action(EdgeClient.FN_PRESENCE, "heartbeat", null);
    }

    /** Особистий чат із користувачем: існуючий або новий (chat-actions/open-private). */
    public void findPrivateChat(String myId, String otherId, StringCallback callback) {
        EdgeClient.action(EdgeClient.FN_CHAT, "open-private", new Edge() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                callback.onResult(EdgeClient.str(r, "chatId"));
            }

            @Override
            void fail(String message) {
                if (message != null && message.contains("PRIVACY_MESSAGES")) {
                    android.content.Context c = EdgeClient.context();
                    if (c != null) android.widget.Toast.makeText(c, L.t("Ця людина приймає нові чати лише від своїх контактів"), android.widget.Toast.LENGTH_LONG).show();
                } else if (message != null && message.contains("ADMIN_INBOX_CLOSED")) {
                    android.content.Context c = EdgeClient.context();
                    if (c != null) android.widget.Toast.makeText(c, L.t("Адміністратору LinkUp писати не можна"), android.widget.Toast.LENGTH_LONG).show();
                }
                callback.onError(message);
            }
        }, "partnerId", otherId);
    }

    // ==========================================
    // 3. ПОВІДОМЛЕННЯ
    // ==========================================

    public void getChatMessages(String chatId, String myUserId, LoadMessagesCallback callback) {
        getChatMessages(chatId, TAIL, callback);
    }

    /**
     * Повідомлення чату. tail > 0 — лише N останніх (швидко: менше розшифровки й реакцій на сервері),
     * 0 — уся історія. Розбір — у фоні. Останні повідомлення зберігаються для миттєвого показу.
     */
    public void getChatMessages(String chatId, int tail, LoadMessagesCallback callback) {
        if (chatId == null) {
            callback.onSuccess(new ArrayList<>());
            return;
        }
        EdgeClient.action(EdgeClient.FN_MESSAGES, "list", new BgEdge() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                JsonArray arr = EdgeClient.arr(r, "messages");
                List<Message> out = new ArrayList<>(arr.size());
                for (JsonElement e : arr) {
                    if (e.isJsonObject()) out.add(ContentFormat.toMessage(e.getAsJsonObject()));
                }
                if (r.has("pinned")) { // старий сервер поля не має — тоді нічого не чіпаємо
                    JsonElement pe = r.get("pinned");
                    setPinned(chatId, pe != null && pe.isJsonObject() ? ContentFormat.toMessage(pe.getAsJsonObject()) : null);
                }
                if (tail == 0 || tail >= TAIL) {
                    memoPut(chatId, new ArrayList<>(out));
                    JsonArray keep = arr;
                    if (arr.size() > TAIL) {
                        keep = new JsonArray();
                        for (int i = arr.size() - TAIL; i < arr.size(); i++) keep.add(arr.get(i));
                    }
                    com.linkup.linkupmobile.utils.LocalCache.put("msgs_" + chatId, keep.toString());
                }
                EdgeClient.main(() -> callback.onSuccess(out));
            }

            @Override
            void fail(String message) {
                callback.onError(message);
            }
        }, "chatId", chatId, "tail", tail > 0 ? tail : null, "light", true);
    }

    /** Збережені останні повідомлення чату. Викликає onSuccess лише якщо кеш є. */
    public void cachedMessages(String chatId, LoadMessagesCallback callback) {
        if (chatId == null) return;
        com.linkup.linkupmobile.utils.LocalCache.IO.execute(() -> {
            String raw = com.linkup.linkupmobile.utils.LocalCache.read("msgs_" + chatId);
            if (raw == null) return;
            try {
                JsonArray arr = com.google.gson.JsonParser.parseString(raw).getAsJsonArray();
                List<Message> out = new ArrayList<>(arr.size());
                for (JsonElement e : arr) if (e.isJsonObject()) out.add(ContentFormat.toMessage(e.getAsJsonObject()));
                memoPut(chatId, new ArrayList<>(out));
                EdgeClient.main(() -> callback.onSuccess(out));
            } catch (Exception ignored) { }
        });
    }

    public void sendMessage(String chatId, String senderId, String content, String imageUrl, SendMessageCallback callback) {
        sendMessage(chatId, senderId, content, imageUrl, null, null, callback);
    }

    /** Переслати повідомлення: той самий вміст + позначка «Переслано від» (автор оригіналу). */
    public void forward(String chatId, String rawContent, String fromId, String fromName, SendMessageCallback callback) {
        JsonObject f = new JsonObject();
        if (fromId != null) f.addProperty("id", fromId);
        if (fromName != null) f.addProperty("name", fromName);
        sendMessage(chatId, null, rawContent, null, null, f, callback);
    }

    /**
     * @param replyToId    відповідь на повідомлення (або null)
     * @param forwardedFrom {id, name} автора оригіналу для пересланого (або null)
     */
    public void sendMessage(String chatId, String senderId, String content, String imageUrl, String replyToId,
                            JsonObject forwardedFrom, SendMessageCallback callback) {
        String body = imageUrl != null && !imageUrl.isEmpty() ? ContentFormat.image(imageUrl, "photo.jpg") : content;
        if (chatId == null || body == null || body.trim().isEmpty()) {
            callback.onError(L.t("Порожнє повідомлення"));
            return;
        }
        EdgeClient.action(EdgeClient.FN_MESSAGES, "send", new Edge() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                callback.onSuccess();
            }

            @Override
            void fail(String message) {
                if (message.contains("blocked")) callback.onError(L.t("Користувач вас заблокував"));
                else if (message.contains("Only channel admins")) callback.onError(L.t("У каналі пишуть лише адміністратори"));
                else callback.onError(message);
            }
        }, sendArgs(chatId, body, replyToId, forwardedFrom));
    }

    private static Object[] sendArgs(String chatId, String body, String replyToId, JsonObject forwardedFrom) {
        java.util.List<Object> kv = new ArrayList<>(java.util.Arrays.asList("chatId", chatId, "content", body));
        if (replyToId != null && !replyToId.startsWith("temp_")) { kv.add("replyToMessageId"); kv.add(replyToId); }
        if (forwardedFrom != null && forwardedFrom.size() > 0) { kv.add("forwardedFrom"); kv.add(forwardedFrom); }
        return kv.toArray();
    }

    /**
     * Раніше створювало чат і учасників вручну. Тепер чат створює сервер (open-private),
     * тож якщо chatId вже відомий — просто надсилаємо.
     */
    public void createChatAndSendMessage(String chatId, String myId, String otherUserId, String content, String imageUrl, SendMessageCallback callback) {
        createChatAndSendMessage(chatId, myId, otherUserId, content, imageUrl, null, callback);
    }

    public void createChatAndSendMessage(String chatId, String myId, String otherUserId, String content, String imageUrl,
                                         String replyToId, SendMessageCallback callback) {
        if (chatId != null) {
            sendMessage(chatId, myId, content, imageUrl, replyToId, null, callback);
            return;
        }
        if (otherUserId == null) {
            callback.onError(L.t("Чат не визначено"));
            return;
        }
        findPrivateChat(myId, otherUserId, new StringCallback() {
            @Override
            public void onResult(String id) {
                if (id == null) callback.onError(L.t("Не вдалося відкрити чат"));
                else sendMessage(id, myId, content, imageUrl, replyToId, null, callback);
            }

            @Override
            public void onError(String error) {
                callback.onError(error);
            }
        });
    }

    public void updateMessageText(String messageId, String newText, ActionCallback callback) {
        EdgeClient.action(EdgeClient.FN_MESSAGES, "edit", simple(callback), "messageId", messageId, "newContent", newText);
    }

    /** Видаляє власне повідомлення. */
    public interface ReactionsCallback {
        void onResult(java.util.List<Message.Reaction> reactions);
        void onError(String message);
    }

    /** Реакція (та сама ще раз — знімає). Сервер повертає актуальний набір. */
    public void react(String messageId, String emoji, ReactionsCallback cb) {
        EdgeClient.action(EdgeClient.FN_MESSAGES, "react", new EdgeClient.ResultCallback() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                cb.onResult(com.linkup.linkupmobile.data.api.ContentFormat.parseReactions(r.get("reactions")));
            }

            @Override
            public void onError(int status, @NonNull String error) { cb.onError(error); }
        }, "messageId", messageId, "emoji", emoji);
    }

    /** Скарга на повідомлення (модерація). */
    public void report(String chatId, String messageId, String reason, ActionCallback cb) {
        EdgeClient.action(EdgeClient.FN_CHAT, "report", simple(cb), "chatId", chatId, "messageId", messageId, "reason", reason);
    }

    /** Зберегти копію повідомлення в «Мої нотатки». */
    public void saveToNotes(String content, ActionCallback cb) {
        EdgeClient.action(EdgeClient.FN_CHAT, "notes", new EdgeClient.ResultCallback() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                String notesId = EdgeClient.str(r, "chatId");
                if (notesId == null) { cb.onError("notes"); return; }
                EdgeClient.action(EdgeClient.FN_MESSAGES, "send", simple(cb), "chatId", notesId, "content", content);
            }

            @Override
            public void onError(int status, @NonNull String error) { cb.onError(error); }
        });
    }

    public void deleteMessageSoft(String messageId, ActionCallback callback) {
        EdgeClient.action(EdgeClient.FN_MESSAGES, "delete", simple(callback), "messageId", messageId);
    }

    /** Останні відомі ланцюжки особистих чатів (із sidebar) — щоб шапка чату показала їх одразу. */
    public static final java.util.Map<String, com.linkup.linkupmobile.data.model.Streak> STREAKS = new java.util.concurrent.ConcurrentHashMap<>();

    public interface JsonObjectCallback {
        void onResult(JsonObject r);
        void onError(String message);
    }

    /** Картка групи / каналу: { chat, myRole, membersCount }. */
    public void chatInfo(String chatId, JsonObjectCallback cb) {
        EdgeClient.action(EdgeClient.FN_CHAT, "chat-info", new Edge() {
            @Override public void onSuccess(@NonNull JsonObject r) { cb.onResult(r); }
            @Override void fail(String message) { cb.onError(message); }
        }, "chatId", chatId);
    }

    /** Видалити чат: особистий — для обох; групу / канал — власник (або адміністратор LinkUp). */
    public void deleteChat(String chatId, ActionCallback cb) {
        EdgeClient.action(EdgeClient.FN_CHAT, "delete-chat", simple(cb), "chatId", chatId);
    }

    /** Видалити акаунт: userId == null — свій; чужий — лише адміністратор. */
    public void deleteAccount(String userId, String password, ActionCallback cb) {
        EdgeClient.action(EdgeClient.FN_PROFILE, "delete-account", simple(cb), "confirm", "DELETE", "userId", userId,
                "currentPassword", password);
    }

    public void leaveChat(String chatId, ActionCallback cb) {
        EdgeClient.action(EdgeClient.FN_CHAT, "leave-chat", simple(cb), "chatId", chatId);
    }

    public void removeMember(String chatId, String userId, ActionCallback cb) {
        EdgeClient.action(EdgeClient.FN_CHAT, "remove-member", simple(cb), "chatId", chatId, "userId", userId);
    }

    /** Змінити групу / канал (власник або адмін). avatarUrl == null — фото не міняємо. */
    public void updateChat(String chatId, String name, String description, String avatarUrl, ActionCallback cb) {
        java.util.List<Object> kv = new ArrayList<>(java.util.Arrays.asList("chatId", chatId, "name", name, "description", description != null ? description : ""));
        if (avatarUrl != null) { kv.add("avatarUrl"); kv.add(avatarUrl); }
        EdgeClient.action(EdgeClient.FN_CHAT, "update-chat", simple(cb), kv.toArray());
    }

    /** Капсула часу: текст запечатано до unlockIso (сервер не віддає його до того часу нікому). */
    public void sendCapsule(String chatId, String text, String unlockIso, ActionCallback cb) {
        EdgeClient.action(EdgeClient.FN_MESSAGES, "send", simple(cb), "chatId", chatId, "content", text, "unlockAt", unlockIso);
    }

    public void blockUser(String userId, ActionCallback cb) {
        EdgeClient.action(EdgeClient.FN_CHAT, "block-user", simple(cb), "blockedId", userId);
    }

    public void unblockUser(String userId, ActionCallback cb) {
        EdgeClient.action(EdgeClient.FN_CHAT, "unblock-user", simple(cb), "blockedId", userId);
    }

    public interface BlockCallback { void onResult(boolean blockedByMe, boolean blockedByPartner); }

    /** Співрозмовники, яким писати не можна (адміністратори LinkUp). Заповнює isBlocked. */
    private static final java.util.Set<String> INBOX_CLOSED = java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<>());

    public static boolean inboxClosed(String userId) { return userId != null && INBOX_CLOSED.contains(userId); }

    public void isBlocked(String userId, BlockCallback cb) {
        EdgeClient.action(EdgeClient.FN_CHAT, "is-blocked", new Edge() {
            @Override public void onSuccess(@NonNull JsonObject r) {
                if (EdgeClient.bool(r, "inboxClosed")) INBOX_CLOSED.add(userId); else INBOX_CLOSED.remove(userId);
                cb.onResult(EdgeClient.bool(r, "blockedByMe"), EdgeClient.bool(r, "blockedByPartner"));
            }
            @Override void fail(String message) { }
        }, "partnerId", userId);
    }

    /** role — admin | member (лише власник). */
    public void setRole(String chatId, String userId, String role, ActionCallback cb) {
        EdgeClient.action(EdgeClient.FN_CHAT, "set-role", simple(cb), "chatId", chatId, "userId", userId, "role", role);
    }

    public void addMembers(String chatId, List<String> userIds, ActionCallback cb) {
        JsonArray ids = new JsonArray();
        for (String id : userIds) ids.add(id);
        EdgeClient.action(EdgeClient.FN_CHAT, "add-members", simple(cb), "chatId", chatId, "userIds", ids);
    }

    public interface StreakCallback {
        void onResult(com.linkup.linkupmobile.data.model.Streak s);
        void onError(String message);
    }

    /** Ланцюжок і тотем особистого чату (свіжі з сервера). */
    public void totem(String chatId, StreakCallback cb) {
        EdgeClient.action(EdgeClient.FN_CHAT, "totem", new Edge() {
            @Override public void onSuccess(@NonNull JsonObject r) { cb.onResult(com.linkup.linkupmobile.data.model.Streak.from(r)); }
            @Override void fail(String message) { cb.onError(message); }
        }, "chatId", chatId);
    }

    /** Ім'я спільного тотема (1–20 символів). */
    public void renameTotem(String chatId, String name, ActionCallback cb) {
        EdgeClient.action(EdgeClient.FN_CHAT, "totem-rename", simple(cb), "chatId", chatId, "name", name);
    }

    /** Учасники чату (для підказок ~тегів): [{ id, first_name, last_name, avatar_url, link_tag, aura_color, role }]. */
    public void participants(String chatId, JsonArrayCallback cb) {
        EdgeClient.action(EdgeClient.FN_CHAT, "participants", new Edge() {
            @Override public void onSuccess(@NonNull JsonObject r) { cb.onResult(EdgeClient.arr(r, "participants")); }
            @Override void fail(String message) { cb.onError(message); }
        }, "chatId", chatId);
    }

    /** Закріпити / відкріпити чат (особисто для мене). */
    public void togglePin(String chatId, ActionCallback cb) {
        EdgeClient.action(EdgeClient.FN_CHAT, "toggle-pin", simple(cb), "chatId", chatId);
    }

    /** Вимкнути сповіщення назавжди (mute = true) або ввімкнути знову. */
    // ═════════════ Закріплене повідомлення, архів, «хто прочитав», відкладені ═════════════

    /** Закріплене повідомлення кожного чату (значення null — закріпленого немає; ключа немає — ще невідомо). */
    private static final java.util.Map<String, Message> PINNED = new java.util.HashMap<>();
    private static java.util.function.Consumer<String> pinListener;

    /** Хто слухає зміни закріпленого (відкритий чат); виклик — на головному потоці. */
    public static void setPinListener(java.util.function.Consumer<String> l) { pinListener = l; }

    public static synchronized boolean pinnedKnown(String chatId) { return PINNED.containsKey(chatId); }

    public static synchronized Message pinnedFor(String chatId) { return PINNED.get(chatId); }

    private static void setPinned(String chatId, Message m) {
        if (chatId == null) return;
        boolean changed;
        synchronized (ChatRepository.class) {
            Message old = PINNED.get(chatId);
            changed = !PINNED.containsKey(chatId) || (old == null) != (m == null)
                    || (old != null && (!java.util.Objects.equals(old.getId(), m.getId()) || !java.util.Objects.equals(old.getRaw(), m.getRaw())));
            PINNED.put(chatId, m);
        }
        if (changed) EdgeClient.main(() -> { if (pinListener != null) pinListener.accept(chatId); });
    }

    /** Закріпити повідомлення (null — відкріпити). Одразу на екрані; сервер підтверджує. */
    public void pinMessage(String chatId, Message m, ActionCallback cb) {
        final Message before = pinnedFor(chatId);
        setPinned(chatId, m);
        EdgeClient.action(EdgeClient.FN_MESSAGES, "pin", new Edge() {
            @Override public void onSuccess(@NonNull JsonObject r) { EdgeClient.main(cb::onSuccess); }
            @Override void fail(String message) {
                setPinned(chatId, before);
                EdgeClient.main(() -> cb.onError(message));
            }
        }, "chatId", chatId, "messageId", m != null ? (Object) m.getId() : com.google.gson.JsonNull.INSTANCE);
    }

    /** Кілька власних повідомлень одним запитом. */
    public void deleteMany(List<String> ids, ActionCallback cb) {
        JsonArray a = new JsonArray();
        for (String id : ids) if (id != null) a.add(id);
        EdgeClient.action(EdgeClient.FN_MESSAGES, "delete-many", simple(cb), "messageIds", a);
    }

    /** Хто з учасників групи прочитав моє повідомлення: [{ id, first_name, last_name, avatar_url, read_at }]. */
    public void readers(String messageId, JsonObjectCallback cb) {
        EdgeClient.action(EdgeClient.FN_MESSAGES, "readers", new Edge() {
            @Override public void onSuccess(@NonNull JsonObject r) { EdgeClient.main(() -> cb.onResult(r)); }
            @Override void fail(String message) { EdgeClient.main(() -> cb.onError(message)); }
        }, "messageId", messageId);
    }

    /** Архів (особисте). */
    public void setArchived(String chatId, boolean archived, ActionCallback cb) {
        EdgeClient.action(EdgeClient.FN_CHAT, "set-archive", simple(cb), "chatId", chatId, "archived", archived);
    }

    private static final String FN_PLANNER = "planner";

    /** Відкласти повідомлення: sendAt — ISO-час. */
    public void schedule(String chatId, String content, String sendAt, String replyId, ActionCallback cb) {
        EdgeClient.action(FN_PLANNER, "schedule", simple(cb), "chatId", chatId, "content", content, "sendAt", sendAt,
                "replyToMessageId", replyId);
    }

    /** Мої ще не надіслані відкладені в чаті: { scheduled: [{ id, content, sendAt }] }. */
    public void scheduled(String chatId, JsonObjectCallback cb) {
        EdgeClient.action(FN_PLANNER, "scheduled", new Edge() {
            @Override public void onSuccess(@NonNull JsonObject r) { EdgeClient.main(() -> cb.onResult(r)); }
            @Override void fail(String message) { EdgeClient.main(() -> cb.onError(message)); }
        }, "chatId", chatId);
    }

    public void scheduledCancel(String id, ActionCallback cb) {
        EdgeClient.action(FN_PLANNER, "scheduled-cancel", simple(cb), "id", id);
    }

    public void scheduledNow(String id, ActionCallback cb) {
        EdgeClient.action(FN_PLANNER, "scheduled-now", simple(cb), "id", id);
    }

    public void setMute(String chatId, boolean mute, ActionCallback cb) {
        EdgeClient.action(EdgeClient.FN_CHAT, "set-mute", simple(cb), "chatId", chatId,
                "until", mute ? (Object) "forever" : com.google.gson.JsonNull.INSTANCE);
    }

    public void markMessagesAsRead(String chatId, String myUserId) {
        if (chatId == null) return;
        EdgeClient.action(EdgeClient.FN_MESSAGES, "mark-read", null, "chatId", chatId);
    }

    public void sendImageMessage(Context context, String chatId, String senderId, Uri imageUri, SendMessageCallback callback) {
        sendImageMessage(context, chatId, senderId, imageUri, null, callback);
    }

    public void sendImageMessage(Context context, String chatId, String senderId, Uri imageUri, String replyToId, SendMessageCallback callback) {
        sendImageMessage(context, chatId, senderId, null, imageUri, replyToId, callback);
    }

    /** otherUserId — щоб надіслати й у приватний чат, якого ще немає на сервері (як текст). */
    public void sendImageMessage(Context context, String chatId, String senderId, String otherUserId, Uri imageUri, String replyToId, SendMessageCallback callback) {
        byte[] bytes;
        try {
            bytes = compressImage(context, imageUri);
        } catch (Exception e) {
            callback.onError("File Error: " + e.getMessage());
            return;
        }
        if (bytes == null) {
            callback.onError(L.t("Помилка обробки фото"));
            return;
        }
        String fileName = "img_" + System.currentTimeMillis() + ".jpg";
        CloudinaryUploader.upload(bytes, fileName, "image/jpeg", CloudinaryUploader.FOLDER_CHAT,
                new CloudinaryUploader.UploadCallback() {
                    @Override
                    public void onSuccess(@NonNull String url) {
                        createChatAndSendMessage(chatId, senderId, otherUserId, null, url, replyToId, callback);
                    }

                    @Override
                    public void onError(@NonNull String message) {
                        callback.onError("Upload Failed: " + message);
                    }
                });
    }

    /** Стиснути фото й завантажити (без надсилання) — для підписів і альбомів, де content складає чат. */
    public void uploadImage(Context context, Uri imageUri, CloudinaryUploader.UploadCallback cb) {
        new Thread(() -> {
            byte[] bytes;
            try {
                bytes = compressImage(context, imageUri);
            } catch (Throwable e) {
                bytes = null;
            }
            final byte[] data = bytes;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                if (data == null) { cb.onError(L.t("Помилка обробки фото")); return; }
                CloudinaryUploader.upload(data, "img_" + System.currentTimeMillis() + ".jpg", "image/jpeg", CloudinaryUploader.FOLDER_CHAT, cb);
            });
        }, "lu-photo").start();
    }

    private byte[] compressImage(Context context, Uri imageUri) throws java.io.IOException {
        android.graphics.Bitmap original = com.linkup.linkupmobile.utils.Perf.decode(context, imageUri, 1280);
        if (original == null) return null;

        int width = original.getWidth();
        int height = original.getHeight();
        float maxDimension = 1280.0f;
        if (width > maxDimension || height > maxDimension) {
            float ratio = Math.min(maxDimension / width, maxDimension / height);
            width = Math.round(width * ratio);
            height = Math.round(height * ratio);
        }
        android.graphics.Bitmap resized = android.graphics.Bitmap.createScaledBitmap(original, width, height, true);
        java.io.ByteArrayOutputStream outputStream = new java.io.ByteArrayOutputStream();
        resized.compress(android.graphics.Bitmap.CompressFormat.JPEG, 75, outputStream);
        return outputStream.toByteArray();
    }
}
