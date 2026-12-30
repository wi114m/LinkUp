package com.linkup.linkupmobile.ui.main;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.BackgroundColorSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.load.resource.bitmap.CenterCrop;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.data.model.User;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.utils.AvatarCrop;
import com.linkup.linkupmobile.utils.DesignConcept;
import com.linkup.linkupmobile.utils.Img;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.MessageSearchFormat;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.theme.ThemeRuntime;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Пошук "Spotlight": один рядок — результати секціями. Чати (мої, миттєво й без мережі),
 * люди (user-profile/search) і публічні канали (chat-actions/search-channels); збіг підсвічується,
 * чипи звужують до однієї категорії. Без запиту — нещодавно відкрите.
 */
public final class SpotlightSearch {

    public enum Scope { ALL, CHATS, PEOPLE, CHANNELS, MESSAGES }

    public interface Host {
        void openChat(Chat chat);
        void openPerson(Chat person);
        void openChannel(Chat channel, boolean joined);
        /** Знайдене повідомлення: відкрити чат і прокрутити до нього. */
        void openMessage(Chat chat, String messageId);
        List<Chat> chats();
        Map<String, Boolean> presence();
        String myEmail();
    }

    private static final int T_HEADER = 0, T_ROW = 1, T_HINT = 2;
    private static final PathInterpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);

    private final Context c;
    private final Host host;
    private final ChatRepository repo;
    private final RecyclerView list;
    private final View progress;
    private final LinearLayout chipRow;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final List<Object> items = new ArrayList<>();
    private final Adapter adapter = new Adapter();
    private final float d;

    private Scope scope = Scope.ALL;
    private String query = "";
    private List<Chat> people = new ArrayList<>(), channels = new ArrayList<>();
    private List<JsonObject> found = new ArrayList<>();
    /** Сервер ще не вміє шукати в повідомленнях (стара функція messages) — розділ не показуємо. */
    private boolean messagesUnsupported;
    private Runnable pending;
    private int animateFrom = 0;

    /** Рядок результату. kind: chat | person | channel. */
    static final class Row {
        String kind, id, title, sub, avatar, partner, type, messageId, when;
        boolean joined, online;
        int unread;
        Chat chat;
    }

    static final class Header {
        final String title;
        final boolean clear;
        Header(String t, boolean clear) { title = t; this.clear = clear; }
    }

    public SpotlightSearch(Context c, Host host, ChatRepository repo, RecyclerView list, View progress, LinearLayout chipRow) {
        this.c = c;
        this.host = host;
        this.repo = repo;
        this.list = list;
        this.progress = progress;
        this.chipRow = chipRow;
        this.d = c.getResources().getDisplayMetrics().density;
        list.setLayoutManager(new LinearLayoutManager(c));
        list.setItemAnimator(null);
        list.setAdapter(adapter);
        buildChips();
    }

    private int dp(float v) { return Math.round(v * d); }

    // Керування

    public void open(Scope initial) {
        scope = initial;
        query = "";
        people.clear();
        channels.clear();
        found.clear();
        markChips();
        rebuild(true);
    }

    public void onQuery(String q) {
        query = q == null ? "" : q.trim();
        if (pending != null) h.removeCallbacks(pending);
        rebuild(true); // чати — одразу
        if (query.length() >= 2 && scope != Scope.CHATS) {
            progress.setVisibility(View.VISIBLE);
            final String asked = query;
            pending = () -> remote(asked);
            h.postDelayed(pending, 300);
        } else {
            people.clear();
            channels.clear();
            found.clear();
            progress.setVisibility(View.GONE);
        }
    }

    private void remote(String asked) {
        final boolean msgs = !messagesUnsupported && (scope == Scope.ALL || scope == Scope.MESSAGES)
                && !asked.startsWith("~") && !asked.startsWith("@");
        final int[] left = {msgs ? 3 : 2};
        Runnable done = () -> {
            if (--left[0] > 0 || !asked.equals(query)) return;
            progress.setVisibility(View.GONE);
            rebuild(false);
        };
        String q = asked.startsWith("@") ? asked.substring(1) : asked;
        repo.searchUsersLocally(host.myEmail(), asked.startsWith("~") ? asked.substring(1) : q, new ChatRepository.UsersCallback() {
            @Override public void onSuccess(List<User> users) {
                if (!asked.equals(query)) return;
                people = new ArrayList<>();
                for (User u : users) {
                    String full = ((u.getFirstName() != null ? u.getFirstName() : "") + " " + (u.getLastName() != null ? u.getLastName() : "")).trim();
                    Chat ch = new Chat(u.getId(), full.isEmpty() ? L.t("Користувач") : full,
                            u.getLinkTag() != null ? "~" + u.getLinkTag() : u.getEmail(), "", u.getAvatarUrl(), false);
                    ch.setType("user");
                    people.add(ch);
                }
                done.run();
            }
            @Override public void onError(String m) { done.run(); }
        });
        repo.searchChannels(q, new ChatRepository.ChannelsCallback() {
            @Override public void onResult(JsonArray arr) {
                if (!asked.equals(query)) return;
                channels = new ArrayList<>();
                for (JsonElement e : arr) {
                    if (!e.isJsonObject()) continue;
                    JsonObject o = e.getAsJsonObject();
                    Chat ch = new Chat(EdgeClient.str(o, "id"), EdgeClient.str(o, "name"),
                            EdgeClient.str(o, "handle") != null ? "@" + EdgeClient.str(o, "handle") : "", "",
                            EdgeClient.str(o, "avatar_url"), true);
                    ch.setType("channel");
                    ch.setUnreadCount(EdgeClient.integer(o, "members_count"));
                    ch.setPinned(EdgeClient.bool(o, "joined")); // тимчасово: чи вже підписаний
                    channels.add(ch);
                }
                done.run();
            }
            @Override public void onError(String m) { done.run(); }
        });
        if (!msgs) { found = new ArrayList<>(); return; }
        repo.searchMessages(asked, null, new ChatRepository.JsonObjectCallback() {
            @Override public void onResult(JsonObject r) {
                if (!asked.equals(query)) return;
                found = new ArrayList<>();
                for (JsonElement e : EdgeClient.arr(r, "results")) if (e.isJsonObject()) found.add(e.getAsJsonObject());
                done.run();
            }
            @Override public void onError(String m) {
                // старий сервер: «Unknown action» — більше не питаємо в цьому сеансі
                if (m != null && m.toLowerCase(Locale.ROOT).contains("unknown")) messagesUnsupported = true;
                done.run();
            }
        });
    }

    // Збирання списку

    private void rebuild(boolean animate) {
        int before = items.size();
        items.clear();
        String q = query.toLowerCase(Locale.ROOT);
        String qn = q.startsWith("~") || q.startsWith("@") ? q.substring(1) : q;
        if (q.isEmpty() && scope == Scope.PEOPLE) {
            // «Кому написати?» / вкладка «Контакти»: одразу всі, з ким є особистий чат (спершу ті, хто в мережі, далі за абеткою)
            List<Row> contacts = new ArrayList<>();
            for (Chat ch : host.chats()) {
                if (ch.getPartnerId() == null || "notes".equals(ch.getType()) || ch.isArchived()) continue;
                Row r = new Row();
                r.kind = "chat";
                r.chat = ch;
                r.id = ch.getId();
                r.title = ch.getName() != null ? ch.getName() : "";
                r.avatar = ch.getAvatarUrl();
                r.type = ch.getType();
                r.online = Boolean.TRUE.equals(host.presence().get(ch.getPartnerId()));
                r.sub = r.online ? L.t("в мережі") : null;
                contacts.add(r);
            }
            Collections.sort(contacts, (x, y) -> x.online != y.online ? (x.online ? -1 : 1)
                    : x.title.compareToIgnoreCase(y.title));
            if (!contacts.isEmpty()) {
                items.add(new Header(L.t("Контакти"), false));
                items.addAll(contacts);
            } else {
                items.add(L.t("Шукайте чати, людей за іменем, поштою чи ~тегом і публічні канали"));
            }
        } else if (q.isEmpty()) {
            List<Row> recent = recent();
            if (!recent.isEmpty()) {
                items.add(new Header(L.t("Нещодавні"), true));
                items.addAll(recent);
            } else {
                items.add(L.t("Шукайте чати, людей за іменем, поштою чи ~тегом і публічні канали"));
            }
        } else {
            Set<String> partners = new HashSet<>();
            List<Row> chatRows = new ArrayList<>();
            if (scope == Scope.ALL || scope == Scope.CHATS) {
                for (Chat ch : host.chats()) {
                    String name = ch.getName() != null ? ch.getName() : "";
                    if (!name.toLowerCase(Locale.ROOT).contains(qn) || qn.isEmpty()) continue;
                    Row r = new Row();
                    r.kind = "chat";
                    r.chat = ch;
                    r.id = ch.getId();
                    r.title = "notes".equals(ch.getType()) ? L.t("Мої нотатки") : name;
                    r.sub = ch.getLastMessage() != null && !ch.getLastMessage().isEmpty() ? ch.getLastMessage() : typeLabel(ch.getType());
                    r.avatar = ch.getAvatarUrl();
                    r.type = ch.getType();
                    r.unread = ch.getUnreadCount();
                    r.online = ch.getPartnerId() != null && Boolean.TRUE.equals(host.presence().get(ch.getPartnerId()));
                    if (ch.getPartnerId() != null) partners.add(ch.getPartnerId());
                    chatRows.add(r);
                    if (chatRows.size() >= (scope == Scope.CHATS ? 50 : 6)) break;
                }
                if (!chatRows.isEmpty()) {
                    items.add(new Header(L.t("Чати"), false));
                    items.addAll(chatRows);
                }
            }
            if (scope == Scope.ALL || scope == Scope.PEOPLE) {
                List<Row> rows = new ArrayList<>();
                for (Chat p : people) {
                    if (scope == Scope.ALL && partners.contains(p.getId())) continue; // уже є серед чатів
                    Row r = new Row();
                    r.kind = "person";
                    r.chat = p;
                    r.id = p.getId();
                    r.title = p.getName();
                    r.sub = p.getLastMessage();
                    r.avatar = p.getAvatarUrl();
                    r.online = Boolean.TRUE.equals(host.presence().get(p.getId()));
                    rows.add(r);
                }
                if (!rows.isEmpty()) {
                    items.add(new Header(L.t("Люди"), false));
                    items.addAll(rows);
                }
            }
            if (scope == Scope.ALL || scope == Scope.CHANNELS) {
                List<Row> rows = new ArrayList<>();
                for (Chat ch : channels) {
                    Row r = new Row();
                    r.kind = "channel";
                    r.chat = ch;
                    r.id = ch.getId();
                    r.title = ch.getName();
                    int n = ch.getUnreadCount();
                    String handle = ch.getLastMessage();
                    r.sub = (handle != null && !handle.isEmpty() ? handle + " · " : "") + n + " " + L.t("підписників");
                    r.avatar = ch.getAvatarUrl();
                    r.type = "channel";
                    r.joined = ch.isPinned();
                    rows.add(r);
                }
                if (!rows.isEmpty()) {
                    items.add(new Header(L.t("Канали"), false));
                    items.addAll(rows);
                }
            }
            if (scope == Scope.ALL || scope == Scope.MESSAGES) {
                List<Row> rows = new ArrayList<>();
                for (JsonObject o : found) {
                    String chatId = EdgeClient.str(o, "chat_id");
                    Chat ch = null;
                    for (Chat x : host.chats()) if (x.getId() != null && x.getId().equals(chatId)) { ch = x; break; }
                    if (ch == null) continue; // чат прихований/вийшли — нема куди відкривати
                    Row r = new Row();
                    r.kind = "message";
                    r.chat = ch;
                    r.id = chatId;
                    r.messageId = EdgeClient.str(o, "id");
                    r.title = "notes".equals(ch.getType()) ? L.t("Мої нотатки") : ch.getName();
                    String who = EdgeClient.str(o, "sender_name");
                    String text = EdgeClient.str(o, "text");
                    r.sub = ("private".equals(ch.getType()) || who == null || who.isEmpty() ? "" : who + ": ") + (text != null ? text : "");
                    r.avatar = ch.getAvatarUrl();
                    r.type = ch.getType();
                    r.when = MessageSearchFormat.when(EdgeClient.str(o, "created_at"), System.currentTimeMillis());
                    rows.add(r);
                    if (scope == Scope.ALL && rows.size() >= 8) break;
                }
                if (!rows.isEmpty()) {
                    items.add(new Header(L.t("Повідомлення"), false));
                    items.addAll(rows);
                }
            }
            if (items.isEmpty() && progress.getVisibility() != View.VISIBLE) {
                items.add(query.length() < 2 && scope != Scope.CHATS ? L.t("Введіть щонайменше 2 символи")
                        : L.t("Нічого не знайдено. Спробуйте інше ім'я, ~тег або назву каналу"));
            }
        }
        animateFrom = animate ? 0 : Math.min(before, items.size());
        adapter.notifyDataSetChanged();
    }

    private static String typeLabel(String t) {
        if ("group".equals(t)) return L.t("Група");
        if ("channel".equals(t)) return L.t("Канал");
        if ("notes".equals(t)) return L.t("Збережені повідомлення");
        return "";
    }

    // Чипи

    private final List<TextView> chips = new ArrayList<>();

    private void buildChips() {
        chipRow.removeAllViews();
        String[] labels = {L.t("Усе"), L.t("Чати"), L.t("Люди"), L.t("Канали"), L.t("Повідомлення")};
        Scope[] scopes = Scope.values();
        for (int i = 0; i < labels.length; i++) {
            TextView t = new TextView(c);
            t.setText(labels[i]);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            t.setTypeface(LuFont.bold());
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(14), 0, dp(14), 0);
            if (ThemeRuntime.isConcept()) {
                t.setTypeface(LuFont.semibold());
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                t.setPadding(dp(12), 0, dp(12), 0);
            }
            final Scope s = scopes[i];
            t.setOnClickListener(v -> {
                if (scope == s) return;
                scope = s;
                markChips();
                v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(70).withEndAction(() ->
                        v.animate().scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL)
                                .setInterpolator(Motion.POP).start()).start();
                onQuery(query);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(34));
            lp.setMarginEnd(dp(8));
            chipRow.addView(t, lp);
            chips.add(t);
        }
    }

    private void markChips() {
        int accent = LuTheme.accent(c);
        Scope[] scopes = Scope.values();
        for (int i = 0; i < chips.size(); i++) {
            boolean on = scopes[i] == scope;
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(17));
            boolean v3 = ThemeRuntime.isConcept();
            if (v3) { // v3: як фільтри на головному — заокруглені прямокутники, вибраний фіолетовий
                g.setCornerRadius(dp(10));
                g.setColor(on ? accent : DesignConcept.pal(c).card);
                chips.get(i).setBackground(g);
                chips.get(i).setTextColor(on ? Color.WHITE : DesignConcept.pal(c).ink);
                continue;
            }
            if (on) g.setColor(accent);
            else {
                g.setColor(c.getColor(R.color.lu_g_e6));
                g.setStroke(Math.max(1, dp(0.8f)), c.getColor(R.color.lu_e_ff));
            }
            chips.get(i).setBackground(g);
            chips.get(i).setTextColor(on ? Color.WHITE : c.getColor(R.color.lu_text_secondary));
        }
    }

    // Нещодавні

    private SharedPreferences prefs() { return c.getSharedPreferences("lu_search", Context.MODE_PRIVATE); }

    /** Запам'ятати відкритий результат (до 8). */
    void remember(Row r) {
        JsonArray arr = new JsonArray();
        JsonObject o = new JsonObject();
        o.addProperty("kind", r.kind);
        o.addProperty("id", r.id);
        o.addProperty("title", r.title);
        o.addProperty("sub", r.sub);
        o.addProperty("avatar", r.avatar);
        o.addProperty("type", r.type);
        o.addProperty("partner", r.chat != null ? r.chat.getPartnerId() : null);
        arr.add(o);
        try {
            JsonArray old = JsonParser.parseString(prefs().getString("recent", "[]")).getAsJsonArray();
            for (JsonElement e : old) {
                if (arr.size() >= 8) break;
                JsonObject x = e.getAsJsonObject();
                if (!r.id.equals(EdgeClient.str(x, "id"))) arr.add(x);
            }
        } catch (Exception ignored) { }
        prefs().edit().putString("recent", arr.toString()).apply();
    }

    private List<Row> recent() {
        List<Row> out = new ArrayList<>();
        try {
            for (JsonElement e : JsonParser.parseString(prefs().getString("recent", "[]")).getAsJsonArray()) {
                JsonObject o = e.getAsJsonObject();
                Row r = new Row();
                r.kind = EdgeClient.str(o, "kind");
                r.id = EdgeClient.str(o, "id");
                r.title = EdgeClient.str(o, "title");
                r.sub = EdgeClient.str(o, "sub");
                r.avatar = EdgeClient.str(o, "avatar");
                r.type = EdgeClient.str(o, "type");
                r.partner = EdgeClient.str(o, "partner");
                // актуальний чат зі списку (свіже прев'ю, онлайн)
                for (Chat ch : host.chats()) if (ch.getId() != null && ch.getId().equals(r.id)) { r.chat = ch; r.unread = ch.getUnreadCount(); }
                String pid = r.chat != null ? r.chat.getPartnerId() : "person".equals(r.kind) ? r.id : r.partner;
                r.online = pid != null && Boolean.TRUE.equals(host.presence().get(pid));
                r.joined = true;
                if (r.id != null && r.title != null) out.add(r);
            }
        } catch (Exception ignored) { }
        return out;
    }

    private void clearRecent() {
        prefs().edit().remove("recent").apply();
        rebuild(true);
    }

    // Відкриття

    private void open(Row r) {
        if ("message".equals(r.kind)) { host.openMessage(r.chat, r.messageId); return; } // у «Нещодавні» не кладемо
        remember(r);
        switch (r.kind) {
            case "chat": {
                Chat ch = r.chat;
                if (ch == null) {
                    ch = new Chat(r.id, r.title, null, null, r.avatar, !"private".equals(r.type));
                    ch.setType(r.type != null ? r.type : "private");
                    ch.setPartnerId(r.partner);
                }
                host.openChat(ch);
                break;
            }
            case "person": {
                Chat p = r.chat != null ? r.chat : new Chat(r.id, r.title, r.sub, "", r.avatar, false);
                host.openPerson(p);
                break;
            }
            case "channel": {
                Chat ch = new Chat(r.id, r.title, null, null, r.avatar, true);
                ch.setType("channel");
                host.openChannel(ch, r.joined);
                break;
            }
        }
    }

    // Адаптер

    private final class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        @Override public int getItemCount() { return items.size(); }

        @Override public int getItemViewType(int p) {
            Object o = items.get(p);
            return o instanceof Header ? T_HEADER : o instanceof Row ? T_ROW : T_HINT;
        }

        @NonNull @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            View v = type == T_HEADER ? header() : type == T_ROW ? row() : hint();
            v.setLayoutParams(new RecyclerView.LayoutParams(-1, -2));
            return new RecyclerView.ViewHolder(v) { };
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder vh, int p) {
            Object o = items.get(p);
            View v = vh.itemView;
            if (o instanceof Header) bindHeader(v, (Header) o);
            else if (o instanceof Row) bindRow(v, (Row) o);
            else ((TextView) v).setText((String) o);
            if (p >= animateFrom && p < animateFrom + 10) {
                v.setAlpha(0f);
                v.setTranslationY(dp(10));
                // перервана поява (клавіатура перебудувала список, рядок перевикористали) не лишає рядок напівпрозорим
                v.animate().alpha(1f).translationY(0f).setStartDelay((p - animateFrom) * 22L).setDuration(Motion.NORMAL).setInterpolator(EASE)
                        .setListener(new AnimatorListenerAdapter() {
                            @Override public void onAnimationCancel(Animator an) { settle(v); }
                            @Override public void onAnimationEnd(Animator an) { v.animate().setListener(null); }
                        }).start();
            } else {
                settle(v);
            }
        }

        @Override
        public void onViewDetachedFromWindow(@NonNull RecyclerView.ViewHolder vh) { settle(vh.itemView); }

        @Override
        public void onViewRecycled(@NonNull RecyclerView.ViewHolder vh) { settle(vh.itemView); }

        private void settle(View v) {
            v.animate().setListener(null);
            v.animate().cancel();
            v.animate().setStartDelay(0);
            v.setAlpha(1f);
            v.setTranslationY(0f);
        }
    }

    private View header() {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(dp(16), dp(14), dp(16), dp(6));
        TextView t = new TextView(c, null, 0, R.style.LuText_Section);
        t.setId(android.R.id.title);
        if (ThemeRuntime.isConcept()) { // v3: звичайний сірий підпис, не капсом
            t.setAllCaps(false);
            t.setLetterSpacing(0f);
            t.setTextSize(13f);
            t.setTypeface(LuFont.semibold());
            t.setTextColor(DesignConcept.pal(c).ink2);
        }
        l.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView clear = new TextView(c);
        clear.setId(android.R.id.button1);
        clear.setText(L.t("Очистити"));
        clear.setTextSize(13);
        clear.setTextColor(LuTheme.accent(c));
        clear.setTypeface(LuFont.bold());
        clear.setOnClickListener(v -> clearRecent());
        l.addView(clear);
        return l;
    }

    private void bindHeader(View v, Header hd) {
        ((TextView) v.findViewById(android.R.id.title)).setText(hd.title);
        v.findViewById(android.R.id.button1).setVisibility(hd.clear ? View.VISIBLE : View.GONE);
    }

    private View hint() {
        TextView t = new TextView(c);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(14);
        t.setTextColor(c.getColor(R.color.lu_text_secondary));
        t.setPadding(dp(32), dp(48), dp(32), dp(24));
        t.setLineSpacing(dp(2), 1f);
        return t;
    }

    private View row() {
        LinearLayout l = new LinearLayout(c);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.setPadding(dp(12), dp(9), dp(14), dp(9));
        TypedValue tv = new TypedValue();
        c.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        l.setBackgroundResource(tv.resourceId);
        FrameLayout av = new FrameLayout(c);
        ImageView img = new ImageView(c);
        img.setId(android.R.id.icon);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        av.addView(img, new FrameLayout.LayoutParams(-1, -1));
        if (ThemeRuntime.isConcept()) { // v3: заокруглений квадрат, як скрізь
            GradientDrawable clip = new GradientDrawable();
            clip.setCornerRadius(dp(14));
            clip.setColor(0x00000000);
            av.setBackground(clip);
            av.setClipToOutline(true);
        }
        TextView letter = new TextView(c);
        letter.setId(android.R.id.text2);
        letter.setGravity(Gravity.CENTER);
        letter.setTextColor(Color.WHITE);
        letter.setTextSize(18);
        letter.setTypeface(LuFont.bold());
        av.addView(letter, new FrameLayout.LayoutParams(-1, -1));
        View dot = new View(c);
        dot.setId(android.R.id.empty);
        dot.setBackgroundResource(R.drawable.lu_dot_online);
        av.addView(dot, new FrameLayout.LayoutParams(dp(13), dp(13), Gravity.BOTTOM | Gravity.END));
        l.addView(av, new LinearLayout.LayoutParams(dp(46), dp(46)));
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(c);
        title.setId(android.R.id.text1);
        title.setTextSize(15.5f);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setTextColor(c.getColor(R.color.lu_text_primary));
        title.setTypeface(LuFont.bold());
        col.addView(title);
        TextView sub = new TextView(c);
        sub.setId(android.R.id.summary);
        sub.setTextSize(13);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        sub.setTextColor(c.getColor(R.color.lu_text_secondary));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
        sl.topMargin = dp(2);
        col.addView(sub, sl);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1f);
        cl.setMarginStart(dp(12));
        cl.setMarginEnd(dp(8));
        l.addView(col, cl);
        TextView badge = new TextView(c);
        badge.setId(android.R.id.button2);
        badge.setTextSize(12);
        badge.setTypeface(LuFont.bold());
        badge.setGravity(Gravity.CENTER);
        l.addView(badge, new LinearLayout.LayoutParams(-2, dp(26)));
        return l;
    }

    private void bindRow(View v, Row r) {
        ImageView img = v.findViewById(android.R.id.icon);
        TextView letter = v.findViewById(android.R.id.text2);
        boolean square = "channel".equals(r.type) || "group".equals(r.type);
        if ("notes".equals(r.type)) {
            Glide.with(img).clear(img);
            img.setImageResource(R.drawable.lu_avatar_notes);
            letter.setVisibility(View.GONE);
        } else if (r.avatar != null && !r.avatar.isEmpty() && ThemeRuntime.isConcept()) {
            // v3: фото по центру (форму дає рамка); не завантажилось — приглушена заглушка з літерою
            String n = r.title != null ? r.title.trim() : "";
            letter.setText(n.isEmpty() ? "?" : n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT));
            letter.setVisibility(View.VISIBLE);
            img.setBackground(null);
            Drawable fill = DesignConcept.avatarFill(r.title);
            Glide.with(img).load(Img.avatar(r.avatar)).transform(AvatarCrop.square()).placeholder(fill).error(fill)
                    .listener(new RequestListener<Drawable>() {
                        @Override public boolean onLoadFailed(GlideException e, Object m,
                                @NonNull Target<Drawable> t, boolean f) { return false; }
                        @Override public boolean onResourceReady(@NonNull Drawable res, @NonNull Object m,
                                Target<Drawable> t,
                                @NonNull DataSource s, boolean f) {
                            letter.setVisibility(View.GONE);
                            return false;
                        }
                    }).into(img);
        } else if (r.avatar != null && !r.avatar.isEmpty()) {
            letter.setVisibility(View.GONE);
            if (square) Glide.with(img).load(Img.avatar(r.avatar)).transform(new CenterCrop(),
                    new RoundedCorners(dp(13))).into(img);
            else Glide.with(img).load(Img.avatar(r.avatar)).transform(AvatarCrop.get()).into(img);
            img.setBackground(null);
        } else {
            Glide.with(img).clear(img);
            img.setImageDrawable(null);
            if (ThemeRuntime.isConcept()) img.setImageDrawable(DesignConcept.avatarFill(r.title));
            GradientDrawable g = new GradientDrawable();
            if (square) g.setCornerRadius(dp(13)); else g.setShape(GradientDrawable.OVAL);
            int col = colorFor(r.title);
            g.setColors(new int[]{col, darken(col)});
            img.setBackground(g);
            String n = r.title != null ? r.title.trim() : "";
            letter.setText(n.isEmpty() ? "?" : n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT));
            letter.setVisibility(View.VISIBLE);
        }
        v.findViewById(android.R.id.empty).setVisibility(r.online ? View.VISIBLE : View.GONE);
        ((TextView) v.findViewById(android.R.id.text1)).setText(highlight(r.title));
        TextView sub = v.findViewById(android.R.id.summary);
        sub.setText(highlight(r.sub));
        sub.setVisibility(r.sub == null || r.sub.isEmpty() ? View.GONE : View.VISIBLE);
        TextView badge = v.findViewById(android.R.id.button2);
        int accent = LuTheme.accent(c);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(13));
        badge.setPadding(dp(10), 0, dp(10), 0);
        if ("channel".equals(r.kind) && !r.joined) {
            badge.setText(L.t("Приєднатися"));
            bg.setColor((accent & 0x00FFFFFF) | 0x24000000);
            badge.setTextColor(accent);
            badge.setVisibility(View.VISIBLE);
        } else if ("message".equals(r.kind) && r.when != null) {
            badge.setText(r.when);
            badge.setTextColor(c.getColor(R.color.lu_text_muted));
            badge.setPadding(0, 0, 0, 0);
            badge.setVisibility(View.VISIBLE);
        } else if (r.unread > 0 && "chat".equals(r.kind)) {
            badge.setText(r.unread > 99 ? "99+" : String.valueOf(r.unread));
            bg.setColor(accent);
            badge.setTextColor(Color.WHITE);
            badge.setPadding(dp(7), 0, dp(7), 0);
            badge.setVisibility(View.VISIBLE);
        } else {
            badge.setVisibility(View.GONE);
        }
        badge.setBackground(bg);
        v.setOnClickListener(x -> open(r));
    }

    /** Підсвітка збігу з запитом (без урахування регістру; ~ і @ ігноруються). */
    private CharSequence highlight(String text) {
        if (text == null) return "";
        String q = query.toLowerCase(Locale.ROOT);
        if (q.startsWith("~") || q.startsWith("@")) q = q.substring(1);
        if (q.isEmpty()) return text;
        int i = text.toLowerCase(Locale.ROOT).indexOf(q);
        if (i < 0) return text;
        SpannableString s = new SpannableString(text);
        int accent = LuTheme.accent(c);
        s.setSpan(new BackgroundColorSpan((accent & 0x00FFFFFF) | 0x33000000), i, i + q.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        s.setSpan(new ForegroundColorSpan(accent), i, i + q.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        s.setSpan(new StyleSpan(Typeface.BOLD), i, i + q.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }

    private static int colorFor(String s) {
        int[] pal = {0xFF5966F2, 0xFFE11D48, 0xFF10B981, 0xFFF5A623, 0xFF8B5CF6, 0xFF06B6D4, 0xFFFF5E3A};
        return pal[Math.abs((s != null ? s : "").hashCode()) % pal.length];
    }

    private static int darken(int c) {
        return Color.rgb(Color.red(c) * 3 / 4, Color.green(c) * 3 / 4, Color.blue(c) * 3 / 4);
    }
}
