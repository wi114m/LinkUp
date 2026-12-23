package edu.linkup.utils;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.linkup.model.ChatHead;
import javafx.application.Platform;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Папки чатів — свої вкладки над списком. Лежать на диску окремо для кожного акаунта, працюють без мережі
 * і синхронізуються між пристроями функцією folders (перемагає новіша зміна).
 */
public final class ChatFolders {

    public static final int MAX = 10, MAX_NAME = 20;

    @JsonIgnoreProperties(ignoreUnknown = true)
    public static final class Folder {
        public String id = UUID.randomUUID().toString();
        public String name = "";
        /** Чати, додані вручну: видно завжди, фільтри нижче їх не ховають. */
        public Set<String> chats = new LinkedHashSet<>();
        /** Усі чати цих типів: private | group | channel. */
        public Set<String> types = new LinkedHashSet<>();
        @JsonProperty("unread") public boolean unreadOnly;
        @JsonProperty("unmuted") public boolean skipMuted;

        public boolean matches(ChatHead c) {
            if (c == null || c.isArchived()) return false;
            if (c.getChatId() != null && chats.contains(c.getChatId())) return true;
            return c.getType() != null && types.contains(c.getType())
                    && (!unreadOnly || c.looksUnread()) && (!skipMuted || !c.isMuted());
        }

        public Folder copy() {
            Folder f = new Folder();
            f.id = id;
            f.name = name;
            f.chats.addAll(chats);
            f.types.addAll(types);
            f.unreadOnly = unreadOnly;
            f.skipMuted = skipMuted;
            return f;
        }
    }

    /** Те, що лежить на диску й на сервері. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    static final class Data {
        public long at;
        public List<Folder> folders = new ArrayList<>();
    }

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final long SYNC_MS = 60_000, RETRY_OFF_MS = 10 * 60_000;
    private static String owner;
    private static Data data = new Data();
    private static long nextSync;

    private ChatFolders() { }

    private static String file(String uid) { return "linkup_folders_" + uid + ".dat"; }

    private static void load(String uid) {
        if (uid == null || uid.equals(owner)) return;
        owner = uid;
        nextSync = 0;
        data = parse(LocalCache.read(file(uid)));
    }

    /** Зламане чи чуже — порожній набір; папки без назви й зайві пропускаємо. */
    static Data parse(String json) {
        Data d = null;
        try { if (json != null) d = JSON.readValue(json, Data.class); } catch (Exception ignored) { }
        if (d == null) d = new Data();
        List<Folder> ok = new ArrayList<>();
        if (d.folders != null) for (Folder f : d.folders) {
            if (f == null || f.id == null || f.name == null || f.name.isBlank() || ok.size() == MAX) continue;
            if (f.chats == null) f.chats = new LinkedHashSet<>();
            if (f.types == null) f.types = new LinkedHashSet<>();
            ok.add(f);
        }
        d.folders = ok;
        return d;
    }

    static String toJson(Data d) {
        try { return JSON.writeValueAsString(d); } catch (Exception e) { throw new IllegalStateException(e); }
    }

    /** Папки акаунта; змінювати — копією через save / remove. */
    public static synchronized List<Folder> list(String uid) {
        load(uid);
        return new ArrayList<>(data.folders);
    }

    /** Нова папка — в кінець, наявна — на своє місце. */
    public static synchronized void save(String uid, Folder f) {
        load(uid);
        for (int i = 0; i < data.folders.size(); i++) {
            if (data.folders.get(i).id.equals(f.id)) { data.folders.set(i, f); store(uid); return; }
        }
        if (data.folders.size() >= MAX) return;
        data.folders.add(f);
        store(uid);
    }

    public static synchronized void remove(String uid, String id) {
        load(uid);
        data.folders.removeIf(f -> f.id.equals(id));
        store(uid);
    }

    private static void store(String uid) {
        data.at = Math.max(System.currentTimeMillis(), data.at + 1);
        String json = toJson(data);
        long at = data.at;
        LocalCache.write(file(uid), json);
        Thread t = new Thread(() -> push(json, at), "folders");
        t.setDaemon(true);
        t.start();
    }

    private static void push(String json, long at) {
        EdgeFunctionClient.actionOk("folders", "set", "data", json, "at", at);
    }

    /** Звірити з сервером, не частіше ніж раз на хвилину. Блокує потік — лише з фону. */
    public static void sync(String uid, Runnable changed) {
        synchronized (ChatFolders.class) {
            load(uid);
            long now = System.nanoTime() / 1_000_000;
            if (uid == null || nextSync != 0 && now < nextSync || EdgeFunctionClient.getSessionToken() == null) return;
            nextSync = now + SYNC_MS;
        }
        try {
            Map<String, Object> r = EdgeFunctionClient.action("folders", "get");
            String json = r.get("data") instanceof String s ? s : null;
            Data d = parse(json);
            String mine = null;
            long at = 0;
            synchronized (ChatFolders.class) {
                if (!uid.equals(owner)) return;
                if (json != null && d.at > data.at) {
                    data = d;
                    LocalCache.write(file(uid), toJson(d));
                    Platform.runLater(changed);
                } else if (data.at > d.at) {   // зміни, зроблені без мережі
                    mine = toJson(data);
                    at = data.at;
                }
            }
            if (mine != null) push(mine, at);
        } catch (EdgeFunctionClient.EdgeFunctionException e) {
            if (e.status == 404) synchronized (ChatFolders.class) { nextSync = System.nanoTime() / 1_000_000 + RETRY_OFF_MS; }
        } catch (Exception ignored) { /* мережа: спробуємо за хвилину */ }
    }
}
