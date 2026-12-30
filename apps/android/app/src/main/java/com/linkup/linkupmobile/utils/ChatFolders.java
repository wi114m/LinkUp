package com.linkup.linkupmobile.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import androidx.annotation.NonNull;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.annotations.SerializedName;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.model.Chat;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Папки чатів — свої вкладки над списком. Зберігаються на телефоні окремо для кожного акаунта й працюють
 * без сервера; щойно там з'явиться функція "folders", набір синхронізується між пристроями
 * (перемагає новіша зміна).
 */
public final class ChatFolders {

    public static final int MAX = 10, MAX_NAME = 20;

    public static final class Folder {
        @SerializedName("id") public String id = UUID.randomUUID().toString();
        @SerializedName("name") public String name = "";
        /** Чати, додані вручну: видно завжди, фільтри нижче їх не ховають. */
        @SerializedName("chats") public Set<String> chats = new LinkedHashSet<>();
        /** Усі чати цих типів: private | group | channel. */
        @SerializedName("types") public Set<String> types = new LinkedHashSet<>();
        @SerializedName("unread") public boolean unreadOnly;
        @SerializedName("unmuted") public boolean skipMuted;

        public boolean matches(Chat c) {
            if (c == null || c.isArchived()) return false;
            if (c.getId() != null && chats.contains(c.getId())) return true;
            return c.getType() != null && types.contains(c.getType())
                    && (!unreadOnly || c.looksUnread()) && (!skipMuted || !c.isMuted());
        }

        public Folder copy() { return GSON.fromJson(GSON.toJson(this), Folder.class); }
    }

    /** Те, що лежить на телефоні й на сервері. */
    static final class Data {
        @SerializedName("at") long at;
        @SerializedName("folders") List<Folder> folders = new ArrayList<>();
    }

    private static final String PREFS = "lu_folders";
    private static final Gson GSON = new Gson();
    private static final long SYNC_MS = 60_000, RETRY_OFF_MS = 10 * 60_000;
    private static String owner;
    private static Data data = new Data();
    private static long nextSync;

    private ChatFolders() { }

    private static SharedPreferences sp(Context c) { return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    private static void load(Context c, String uid) {
        if (uid == null || uid.equals(owner)) return;
        owner = uid;
        nextSync = 0;
        data = parse(sp(c).getString(uid, null));
    }

    /** Зламане чи чуже — порожній набір; у папках без назви чи зайвих — нічого не падає. */
    static Data parse(String json) {
        Data d = null;
        try { d = GSON.fromJson(json, Data.class); } catch (Exception ignored) { }
        if (d == null) d = new Data();
        List<Folder> ok = new ArrayList<>();
        if (d.folders != null) for (Folder f : d.folders) {
            if (f == null || f.id == null || f.name == null || f.name.trim().isEmpty() || ok.size() == MAX) continue;
            if (f.chats == null) f.chats = new LinkedHashSet<>();
            if (f.types == null) f.types = new LinkedHashSet<>();
            ok.add(f);
        }
        d.folders = ok;
        return d;
    }

    /** Папки акаунта — копія, змінювати через save / remove. */
    public static List<Folder> list(Context c, String uid) {
        load(c, uid);
        return new ArrayList<>(data.folders);
    }

    public static Folder find(Context c, String uid, String id) {
        for (Folder f : list(c, uid)) if (f.id.equals(id)) return f;
        return null;
    }

    /** Нова папка — в кінець, наявна — на своє місце. */
    public static void save(Context c, String uid, Folder f) {
        load(c, uid);
        for (int i = 0; i < data.folders.size(); i++) if (data.folders.get(i).id.equals(f.id)) { data.folders.set(i, f); store(c, uid); return; }
        if (data.folders.size() >= MAX) return;
        data.folders.add(f);
        store(c, uid);
    }

    public static void remove(Context c, String uid, String id) {
        load(c, uid);
        data.folders.removeIf(f -> f.id.equals(id));
        store(c, uid);
    }

    private static void store(Context c, String uid) {
        data.at = Math.max(System.currentTimeMillis(), data.at + 1);
        sp(c).edit().putString(uid, GSON.toJson(data)).apply();
        push(uid);
    }

    /** Чи серверний набір новіший за наш. */
    static boolean serverWins(long local, long server) { return server > local; }

    private static void push(String uid) {
        if (SystemClock.elapsedRealtime() < nextSync && off) return;
        EdgeClient.action("folders", "set", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) { off = false; }
            @Override public void onError(int status, @NonNull String error) { if (status == 404) turnOff(); }
        }, "data", GSON.toJson(data), "at", data.at);
    }

    private static boolean off;

    private static void turnOff() {
        off = true;
        nextSync = SystemClock.elapsedRealtime() + RETRY_OFF_MS;
    }

    /** Звірити з сервером (не частіше ніж раз на хвилину). changed — набір папок став іншим. */
    public static void sync(Context c, String uid, Runnable changed) {
        load(c, uid);
        long now = SystemClock.elapsedRealtime();
        if (uid == null || now < nextSync || !EdgeClient.hasSession()) return;
        nextSync = now + SYNC_MS;
        Context app = c.getApplicationContext();
        EdgeClient.action("folders", "get", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) {
                off = false;
                if (!uid.equals(owner) || !uid.equals(EdgeClient.getMyUserId())) return;
                String json = EdgeClient.str(r, "data");
                Data d = parse(json);
                if (json != null && serverWins(data.at, d.at)) {
                    data = d;
                    sp(app).edit().putString(uid, GSON.toJson(d)).apply();
                    changed.run();
                } else if (data.at > d.at) push(uid); // зміни, зроблені без мережі або ще до появи функції
            }
            @Override public void onError(int status, @NonNull String error) { if (status == 404) turnOff(); }
        });
    }
}
