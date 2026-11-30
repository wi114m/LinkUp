package com.linkup.linkupmobile.data.repository;

import androidx.annotation.NonNull;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.utils.L;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Боти (функція bots): хто з людей у чатах — бот (кеш bots.info у пам'яті),
 * кнопки під повідомленнями ботів (bots.markup / bots.press) і виклики керування ботами.
 * Сервер не змінюється — лише його наявне API.
 */
public final class Bots {

    public static final String FN = "bots";
    /** Адреса Bot API для коду бота (метод — у кінці). */
    public static final String API_BASE = EdgeClient.SUPABASE_URL + "/functions/v1/bot-api/";

    private Bots() { }

    // ═════════════ Моделі ═════════════

    public static final class Command {
        public final String command, description;
        Command(String c, String d) { command = c; description = d != null ? d : ""; }
    }

    public static final class Info {
        public final String id, about, description;
        public final List<Command> commands;
        public final boolean enabled, mine, deleted;

        Info(String id, String about, String description, List<Command> commands, boolean enabled, boolean mine, boolean deleted) {
            this.id = id;
            this.about = about;
            this.description = description;
            this.commands = commands;
            this.enabled = enabled;
            this.mine = mine;
            this.deleted = deleted;
        }

        /** Текст для порожнього чату: опис, а якщо його нема — «про бота». */
        public String blurb() {
            if (description != null && !description.trim().isEmpty()) return description.trim();
            return about != null ? about.trim() : "";
        }
    }

    /** Кнопка під повідомленням: data — дія для бота, url — посилання (лише https). */
    public static final class Btn {
        public final String text, data, url;
        Btn(String text, String data, String url) { this.text = text; this.data = data; this.url = url; }
        public boolean isUrl() { return url != null; }
        String sig() { return text + "\u0001" + data + "\u0001" + url; }
    }

    // ═════════════ Хто бот ═════════════

    private static final Map<String, Info> BOTS = new ConcurrentHashMap<>();
    private static final Set<String> HUMANS = ConcurrentHashMap.newKeySet();

    public static Info cached(String userId) { return userId != null ? BOTS.get(userId) : null; }

    public static boolean isBot(String userId) { return userId != null && BOTS.containsKey(userId); }

    public static boolean isKnown(String userId) { return userId != null && (BOTS.containsKey(userId) || HUMANS.contains(userId)); }

    /** Забути бота (після змін у «Мої боти» — наступне відкриття підтягне свіже). */
    public static void forget(String userId) { if (userId != null) BOTS.remove(userId); }

    public interface Done { void run(); }

    /**
     * Дізнатися, хто з цих людей — бот. Невідомих питаємо одним запитом (до 200 за раз);
     * refreshBots — ще й заново про вже відомих ботів (команди й опис могли змінитися).
     * done — на головному потоці; викликається завжди (і коли питати нікого).
     * @return true, якщо пішов запит на сервер
     */
    public static boolean lookup(Collection<String> ids, boolean refreshBots, Done done) {
        LinkedHashSet<String> ask = new LinkedHashSet<>();
        if (ids != null) for (String id : ids) {
            if (id == null || id.isEmpty() || HUMANS.contains(id)) continue;
            if (!BOTS.containsKey(id) || refreshBots) ask.add(id);
        }
        if (ask.isEmpty()) {
            if (done != null) EdgeClient.main(done::run);
            return false;
        }
        List<String> all = new ArrayList<>(ask);
        int chunks = (all.size() + 199) / 200;
        final int[] left = {chunks};
        for (int i = 0; i < all.size(); i += 200) {
            List<String> part = all.subList(i, Math.min(all.size(), i + 200));
            JsonArray arr = new JsonArray();
            for (String id : part) arr.add(id);
            final List<String> asked = new ArrayList<>(part);
            EdgeClient.action(FN, "info", new EdgeClient.ResultCallback() {
                @Override public void onSuccess(@NonNull JsonObject r) {
                    Set<String> seen = new java.util.HashSet<>();
                    for (JsonElement e : EdgeClient.arr(r, "bots")) {
                        if (!e.isJsonObject()) continue;
                        JsonObject b = e.getAsJsonObject();
                        String id = EdgeClient.str(b, "id");
                        if (id == null) continue;
                        List<Command> cmds = new ArrayList<>();
                        for (JsonElement c : EdgeClient.arr(b, "commands")) {
                            if (!c.isJsonObject()) continue;
                            String cmd = EdgeClient.str(c.getAsJsonObject(), "command");
                            if (cmd != null && !cmd.isEmpty()) cmds.add(new Command(cmd, EdgeClient.str(c.getAsJsonObject(), "description")));
                        }
                        BOTS.put(id, new Info(id, EdgeClient.str(b, "about"), EdgeClient.str(b, "description"),
                                Collections.unmodifiableList(cmds), EdgeClient.bool(b, "enabled"), EdgeClient.bool(b, "mine"), false));
                        HUMANS.remove(id);
                        seen.add(id);
                    }
                    for (JsonElement e : EdgeClient.arr(r, "deleted")) {
                        if (e.isJsonNull()) continue;
                        String id = e.getAsString();
                        BOTS.put(id, new Info(id, null, null, Collections.emptyList(), false, false, true));
                        seen.add(id);
                    }
                    // кого немає ні серед ботів, ні серед видалених — звичайна людина
                    for (String id : asked) if (!seen.contains(id)) { BOTS.remove(id); HUMANS.add(id); }
                    finish();
                }

                @Override public void onError(int status, @NonNull String error) {
                    // старий сервер без функції bots — ботів немає, більше не питаємо
                    if (status == 404 && !error.contains("Bot")) HUMANS.addAll(asked);
                    finish();
                }

                private void finish() {
                    if (--left[0] == 0 && done != null) done.run();
                }
            }, "ids", arr);
        }
        return true;
    }

    // ═════════════ Кнопки під повідомленнями ═════════════

    /** messageId → ряди кнопок (порожній список — кнопок немає). */
    private static final Map<String, List<List<Btn>>> KB = new ConcurrentHashMap<>();
    /** chatId → серверний час останнього markup (для since). */
    private static final Map<String, String> SINCE = new ConcurrentHashMap<>();
    private static final Set<String> PRESSING = ConcurrentHashMap.newKeySet();

    /** Ряди кнопок повідомлення або null (кнопок немає / ще невідомо). */
    public static List<List<Btn>> keyboard(String messageId) {
        List<List<Btn>> k = messageId != null ? KB.get(messageId) : null;
        return k == null || k.isEmpty() ? null : k;
    }

    public static boolean keyboardKnown(String messageId) { return messageId != null && KB.containsKey(messageId); }

    /** Після повної вибірки: у цих повідомлень, про які сервер не сказав, кнопок немає. */
    public static void assumeNone(Collection<String> ids) {
        if (ids != null) for (String id : ids) if (id != null) KB.putIfAbsent(id, Collections.emptyList());
    }

    /** Чи вже бачили кнопки цього чату (повна вибірка була). */
    public static boolean markupLoaded(String chatId) { return chatId != null && SINCE.containsKey(chatId); }

    public static boolean isPressing(String messageId, String data) { return PRESSING.contains(messageId + "\u0001" + data); }

    public static void setPressing(String messageId, String data, boolean on) {
        String k = messageId + "\u0001" + data;
        if (on) PRESSING.add(k); else PRESSING.remove(k);
    }

    private static List<List<Btn>> parseRows(JsonElement raw) {
        List<List<Btn>> rows = new ArrayList<>();
        if (raw == null || !raw.isJsonArray()) return rows;
        for (JsonElement r : raw.getAsJsonArray()) {
            if (!r.isJsonArray()) continue;
            List<Btn> row = new ArrayList<>();
            for (JsonElement b : r.getAsJsonArray()) {
                if (!b.isJsonObject()) continue;
                JsonObject o = b.getAsJsonObject();
                String text = EdgeClient.str(o, "text");
                if (text == null) continue;
                String url = EdgeClient.str(o, "url");
                if (url != null && !url.startsWith("https://")) url = null; // лише https
                String data = EdgeClient.str(o, "data");
                if (url == null && data == null) continue;
                row.add(new Btn(text, url == null ? data : null, url));
            }
            if (!row.isEmpty()) rows.add(row);
        }
        return rows;
    }

    private static String sig(List<List<Btn>> rows) {
        if (rows == null) return "";
        StringBuilder sb = new StringBuilder();
        for (List<Btn> row : rows) {
            for (Btn b : row) sb.append(b.sig()).append('\u0002');
            sb.append('\u0003');
        }
        return sb.toString();
    }

    public interface MarkupDone { void run(List<String> changed); }

    /**
     * Завантажити кнопки: ids — конкретні повідомлення; since — усе змінене після попереднього разу;
     * інакше (і коли since ще немає) — повна вибірка чату. done.run(id, у яких кнопки змінились) — на головному потоці.
     */
    public static void markup(String chatId, Collection<String> ids, boolean since, MarkupDone done) {
        if (chatId == null) { if (done != null) done.run(Collections.emptyList()); return; }
        JsonArray idArr = null;
        if (ids != null && !ids.isEmpty()) {
            idArr = new JsonArray();
            List<String> list = new ArrayList<>(new LinkedHashSet<>(ids));
            for (int i = Math.max(0, list.size() - 200); i < list.size(); i++) idArr.add(list.get(i));
        }
        final String sinceVal = idArr == null && since ? SINCE.get(chatId) : null;
        final boolean full = idArr == null && sinceVal == null;
        final List<String> asked = new ArrayList<>();
        if (idArr != null) for (JsonElement e : idArr) asked.add(e.getAsString());
        EdgeClient.action(FN, "markup", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) {
                List<String> changed = new ArrayList<>();
                JsonObject mk = EdgeClient.obj(r, "markups");
                Set<String> got = new java.util.HashSet<>();
                if (mk != null) for (Map.Entry<String, JsonElement> e : mk.entrySet()) {
                    List<List<Btn>> rows = parseRows(e.getValue());
                    List<List<Btn>> old = KB.put(e.getKey(), rows);
                    got.add(e.getKey());
                    if (old == null ? !rows.isEmpty() : !sig(old).equals(sig(rows))) changed.add(e.getKey());
                }
                for (JsonElement e : EdgeClient.arr(r, "removed")) {
                    if (e.isJsonNull()) continue;
                    String id = e.getAsString();
                    got.add(id);
                    List<List<Btn>> old = KB.put(id, Collections.emptyList());
                    if (old != null && !old.isEmpty()) changed.add(id);
                }
                // запитані, про які сервер нічого не сказав, — без кнопок
                for (String id : asked) if (!got.contains(id)) KB.putIfAbsent(id, Collections.emptyList());
                String now = EdgeClient.str(r, "now");
                if (now != null && (full || sinceVal != null)) SINCE.put(chatId, now);
                if (done != null) done.run(changed);
            }

            @Override public void onError(int status, @NonNull String error) {
                for (String id : asked) KB.putIfAbsent(id, Collections.emptyList());
                if (done != null) done.run(Collections.emptyList());
            }
        }, "chatId", chatId, "ids", idArr, "since", sinceVal);
    }

    public interface PressDone {
        void ok(boolean answered, String text, boolean alert);
        void error(String code);
    }

    /** Натиснути кнопку-дію: сервер чекає відповідь бота до 8 с. */
    public static void press(String messageId, String data, PressDone d) {
        EdgeClient.action(FN, "press", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) {
                String t = EdgeClient.str(r, "text");
                d.ok(EdgeClient.bool(r, "answered"), t == null || t.trim().isEmpty() ? null : t, EdgeClient.bool(r, "alert"));
            }
            @Override public void onError(int status, @NonNull String error) {
                d.error(status == EdgeClient.STATUS_NETWORK ? L.t("Немає з'єднання з сервером") : error);
            }
        }, "messageId", messageId, "data", data);
    }

    public interface ChatOk { void run(String chatId); }
    public interface Fail { void run(String message); }

    /** Особистий чат із ботом (сервер створює, якщо його нема). */
    public static void start(String botId, ChatOk ok, Fail fail) {
        EdgeClient.action(FN, "start", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) { ok.run(EdgeClient.str(r, "chatId")); }
            @Override public void onError(int status, @NonNull String error) { fail.run(human(error)); }
        }, "botId", botId);
    }

    /** Коди помилок функції bots → зрозумілий текст. */
    public static String human(String e) {
        if (e == null || e.trim().isEmpty()) return L.t("Щось пішло не так");
        if (e.contains("TAG_TAKEN")) return L.t("Цей тег уже зайнятий");
        if (e.contains("TAG_MUST_END_WITH_BOT")) return L.t("Тег бота має закінчуватися на «bot», наприклад weather_bot");
        if (e.contains("BAD_TAG")) return L.t("Тег: 2–32 символи — літери, цифри, «_», «.», «-»");
        if (e.contains("TOO_MANY_BOTS")) return L.t("Можна мати до 20 ботів");
        if (e.contains("BUTTON_GONE")) return L.t("Ця кнопка вже неактивна");
        if (e.contains("TOO_FAST")) return L.t("Забагато натискань — зачекайте трохи");
        if (e.contains("BOT_DISABLED")) return L.t("бот · вимкнений");
        if (e.contains("Webhook must use https")) return L.t("Webhook має бути https://");
        if (e.contains("Webhook host")) return L.t("Webhook має вести на публічну адресу в інтернеті");
        if (e.contains("Webhook secret")) return L.t("Секрет: 8–128 символів — латинські літери, цифри, «_», «-»");
        if (e.contains("Name must be")) return L.t("Назва: від 1 до 64 символів");
        return e;
    }
}
