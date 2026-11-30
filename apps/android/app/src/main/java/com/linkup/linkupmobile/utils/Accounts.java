package com.linkup.linkupmobile.utils;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Кілька акаунтів на одному телефоні (як у Telegram): до {@link #MAX}.
 *
 * «Активний» акаунт живе там, де й раніше (сесія, токен, PIN, чернетки) — решта коду про акаунти не знає.
 * Неактивні лежать знімками в окремому файлі; перемикання = зберегти знімок активного, розгорнути знімок
 * потрібного й перезапустити процес (так жоден кеш у пам'яті не змішає дані двох акаунтів).
 * Токен сесії у знімку — той самий зашифрований Keystore-рядок, що й у TokenManager.
 */
public final class Accounts {

    private Accounts() { }

    public static final int MAX = 3;

    private static final String FILE = "lu_accounts";
    private static final String K_LIST = "list";
    private static final String K_ADDING = "adding_from";

    private static final String SESSION = "LinkUpSecureSession";
    private static final String TOKENS = "LinkUpPrefs";
    private static final String DRAFTS = "lu_drafts";
    private static final String FCM_CACHE = "FCM_TOKEN_CACHE"; // належить телефону, не акаунту
    private static final String LOCK_KEY = "app_lock_enabled";

    public static final class Account {
        public final String id, name, email, avatar;
        public final boolean lock;
        Account(JsonObject o) {
            id = str(o, "id");
            name = str(o, "name");
            email = str(o, "email");
            avatar = str(o, "avatar");
            lock = o.has("lock") && o.get("lock").getAsBoolean();
        }
    }

    private static SharedPreferences p(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : null;
    }

    private static JsonArray raw(Context c) {
        try {
            JsonElement e = JsonParser.parseString(p(c).getString(K_LIST, "[]"));
            if (e.isJsonArray()) return e.getAsJsonArray();
        } catch (Exception ignored) { }
        return new JsonArray();
    }

    private static void save(Context c, JsonArray a) {
        p(c).edit().putString(K_LIST, a.toString()).commit();
    }

    private static int indexOf(JsonArray a, String id) {
        for (int i = 0; i < a.size(); i++) if (id != null && id.equals(str(a.get(i).getAsJsonObject(), "id"))) return i;
        return -1;
    }

    // ───────── знімки ─────────

    private static JsonObject dump(SharedPreferences sp, String skip) {
        JsonObject o = new JsonObject();
        for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
            if (e.getKey().equals(skip)) continue;
            Object v = e.getValue();
            JsonObject x = new JsonObject();
            if (v instanceof Boolean) { x.addProperty("t", "b"); x.addProperty("v", (Boolean) v); }
            else if (v instanceof Integer) { x.addProperty("t", "i"); x.addProperty("v", (Integer) v); }
            else if (v instanceof Long) { x.addProperty("t", "l"); x.addProperty("v", (Long) v); }
            else if (v instanceof Float) { x.addProperty("t", "f"); x.addProperty("v", (Float) v); }
            else if (v instanceof String) { x.addProperty("t", "s"); x.addProperty("v", (String) v); }
            else continue;
            o.add(e.getKey(), x);
        }
        return o;
    }

    private static void load(SharedPreferences sp, JsonObject o, String keep) {
        SharedPreferences.Editor ed = sp.edit();
        String kept = keep != null ? sp.getString(keep, null) : null;
        ed.clear();
        if (kept != null) ed.putString(keep, kept);
        if (o != null) for (Map.Entry<String, JsonElement> e : o.entrySet()) {
            JsonObject x = e.getValue().getAsJsonObject();
            String t = str(x, "t");
            JsonElement v = x.get("v");
            if ("b".equals(t)) ed.putBoolean(e.getKey(), v.getAsBoolean());
            else if ("i".equals(t)) ed.putInt(e.getKey(), v.getAsInt());
            else if ("l".equals(t)) ed.putLong(e.getKey(), v.getAsLong());
            else if ("f".equals(t)) ed.putFloat(e.getKey(), v.getAsFloat());
            else if ("s".equals(t)) ed.putString(e.getKey(), v.getAsString());
        }
        ed.commit(); // одразу на диск: далі процес перезапускається
    }

    /** Знімок активного акаунта (або null, якщо ніхто не увійшов). */
    private static JsonObject snapshot(Context c) {
        Context app = c.getApplicationContext();
        SessionManager sm = new SessionManager(app);
        if (!sm.isLoggedIn()) return null;
        String id = sm.getUserId();
        if (id == null || id.isEmpty()) return null;
        com.linkup.linkupmobile.data.model.User u = sm.getCurrentUser();
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("name", u != null ? u.getName() : null);
        o.addProperty("email", u != null ? u.getEmail() : null);
        o.addProperty("avatar", u != null ? u.getAvatarUrl() : null);
        o.addProperty("lock", AppLock.enabled(app));
        o.add("sess", dump(app.getSharedPreferences(SESSION, Context.MODE_PRIVATE), null));
        o.add("tok", dump(app.getSharedPreferences(TOKENS, Context.MODE_PRIVATE), FCM_CACHE));
        o.add("drafts", dump(app.getSharedPreferences(DRAFTS, Context.MODE_PRIVATE), null));
        o.addProperty("at", System.currentTimeMillis());
        return o;
    }

    /** Розгорнути знімок як активний акаунт. */
    private static void apply(Context c, JsonObject o) {
        Context app = c.getApplicationContext();
        load(app.getSharedPreferences(SESSION, Context.MODE_PRIVATE), o.getAsJsonObject("sess"), null);
        load(app.getSharedPreferences(TOKENS, Context.MODE_PRIVATE), o.getAsJsonObject("tok"), FCM_CACHE);
        TokenManager.resetCache(); // розшифрований токен у пам'яті — від попереднього акаунта
        load(app.getSharedPreferences(DRAFTS, Context.MODE_PRIVATE), o.has("drafts") ? o.getAsJsonObject("drafts") : null, null);
        setLock(app, o.has("lock") && o.get("lock").getAsBoolean());
        com.linkup.linkupmobile.data.api.EdgeClient.setSessionToken(new TokenManager(app).getToken());
        com.linkup.linkupmobile.data.api.EdgeClient.setMyUserId(str(o, "id"));
    }

    private static void setLock(Context app, boolean on) {
        app.getSharedPreferences("lu_settings", Context.MODE_PRIVATE).edit().putBoolean(LOCK_KEY, on).commit();
        AppLock.setEnabled(app, on);
    }

    // ───────── публічне ─────────

    /** Оновити (або додати) запис активного акаунта — після входу, зміни профілю тощо. */
    public static void syncActive(Context c) {
        JsonObject s = snapshot(c);
        if (s == null) return;
        JsonArray a = raw(c);
        int i = indexOf(a, str(s, "id"));
        if (i >= 0) a.set(i, s); else a.add(s);
        save(c, a);
        if (p(c).contains(K_ADDING)) p(c).edit().remove(K_ADDING).commit(); // вхід у новий акаунт завершено
    }

    /** Усі акаунти на телефоні; активний — першим. */
    public static List<Account> list(Context c) {
        List<Account> out = new ArrayList<>();
        String active = activeId(c);
        JsonArray a = raw(c);
        for (JsonElement e : a) {
            Account acc = new Account(e.getAsJsonObject());
            if (acc.id == null) continue;
            if (acc.id.equals(active)) out.add(0, acc); else out.add(acc);
        }
        return out;
    }

    public static Account find(Context c, String id) {
        JsonArray a = raw(c);
        int i = indexOf(a, id);
        return i >= 0 ? new Account(a.get(i).getAsJsonObject()) : null;
    }

    public static String activeId(Context c) {
        SessionManager sm = new SessionManager(c.getApplicationContext());
        return sm.isLoggedIn() ? sm.getUserId() : null;
    }

    /** Інші акаунти цього телефона (сервер не прибирає їм пуші з цього пристрою). */
    public static JsonArray otherIds(Context c) {
        JsonArray out = new JsonArray();
        String active = activeId(c);
        for (Account a : list(c)) if (!a.id.equals(active)) out.add(a.id);
        return out;
    }

    /** Перемкнутися на інший акаунт (openChat — одразу відкрити чат, напр. з пуша). */
    public static void switchTo(Activity a, String id, String openChat) {
        if (id == null || id.equals(activeId(a))) return;
        JsonArray arr = raw(a);
        int i = indexOf(arr, id);
        if (i < 0) return;
        JsonObject target = arr.get(i).getAsJsonObject();
        JsonObject cur = snapshot(a);
        if (cur != null) {
            int j = indexOf(arr, str(cur, "id"));
            if (j >= 0) arr.set(j, cur); else arr.add(cur);
            save(a, arr);
        }
        apply(a, target);
        ChatShortcuts.clearAll(a);
        if (!(target.has("lock") && target.get("lock").getAsBoolean())) AppLock.skipNextColdStart(a);
        relaunch(a, openChat, 0);
    }

    /** Додати акаунт: поточний відкладаємо (без виходу на сервері) і відкриваємо вхід. */
    public static boolean startAdd(Activity a) {
        if (list(a).size() >= MAX) return false;
        JsonObject cur = snapshot(a);
        if (cur == null) return false;
        JsonArray arr = raw(a);
        int j = indexOf(arr, str(cur, "id"));
        if (j >= 0) arr.set(j, cur); else arr.add(cur);
        save(a, arr);
        p(a).edit().putString(K_ADDING, str(cur, "id")).commit();
        Context app = a.getApplicationContext();
        load(app.getSharedPreferences(SESSION, Context.MODE_PRIVATE), null, null);
        load(app.getSharedPreferences(TOKENS, Context.MODE_PRIVATE), null, FCM_CACHE);
        TokenManager.resetCache();
        load(app.getSharedPreferences(DRAFTS, Context.MODE_PRIVATE), null, null);
        setLock(app, false);
        com.linkup.linkupmobile.data.api.EdgeClient.setSessionToken(null);
        com.linkup.linkupmobile.data.api.EdgeClient.setMyUserId(null);
        ChatShortcuts.clearAll(a);
        AppLock.skipNextColdStart(a);
        relaunch(a, null, 0);
        return true;
    }

    /** На екрані входу під час додавання: з якого акаунта прийшли (щоб показати «Назад»). */
    public static Account addingFrom(Context c) {
        String id = p(c).getString(K_ADDING, null);
        return id != null ? find(c, id) : null;
    }

    /** Передумали додавати — повертаємось до попереднього акаунта. */
    public static void cancelAdd(Activity a) {
        Account back = addingFrom(a);
        p(a).edit().remove(K_ADDING).commit();
        if (back == null) return;
        JsonArray arr = raw(a);
        int i = indexOf(arr, back.id);
        if (i < 0) return;
        apply(a, arr.get(i).getAsJsonObject());
        if (!back.lock) AppLock.skipNextColdStart(a);
        relaunch(a, null, 0);
    }

    /**
     * Вихід з активного акаунта (виклик із SessionManager.clearLocalSession, після очищення):
     * прибираємо його зі списку; якщо на телефоні є інші — одразу розгортаємо найсвіжіший.
     * @return true — тепер активний інший акаунт.
     */
    static boolean onLoggedOut(Context c, String id) {
        JsonArray a = raw(c);
        int i = indexOf(a, id);
        if (i >= 0) { a.remove(i); save(c, a); }
        p(c).edit().remove(K_ADDING).commit();
        JsonObject next = null;
        long best = -1;
        for (JsonElement e : a) {
            JsonObject o = e.getAsJsonObject();
            long at = o.has("at") ? o.get("at").getAsLong() : 0;
            if (at > best) { best = at; next = o; }
        }
        if (next == null) return false;
        apply(c, next);
        if (!(next.has("lock") && next.get("lock").getAsBoolean())) AppLock.skipNextColdStart(c);
        return true;
    }

    /** Перезапуск процесу з екрана входу / чатів (delayMs — дати піти останнім запитам, напр. виходу). */
    public static void relaunch(Context c, String openChat, long delayMs) {
        Context app = c.getApplicationContext();
        Intent next = new Intent(app, com.linkup.linkupmobile.ui.auth.WelcomeActivity.class);
        if (openChat != null) next.putExtra("chat_id", openChat);
        Runnable go = () -> com.linkup.linkupmobile.ui.auth.RestartActivity.restart(app, next);
        if (delayMs > 0) new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(go, delayMs);
        else go.run();
    }
}
