package com.linkup.linkupmobile.ui.main;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.utils.Waiting;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Дані панелі «Чекають на тебе» (етап 1, без ШІ — правила в {@link Waiting}).
 *
 * <p>Звідки беремо: зі списку чатів відбираємо ті, де останнім писав не я і не давніше тижня
 * (якщо останнім писав я — там уже нічого не чекає), і для них — до {@link #MAX_CHATS} — тягнемо
 * хвіст повідомлень тим самим messages/list, що й екран чату. Нічого нового на сервері не потрібно.
 * Оновлюємо не частіше, ніж раз на {@link #MIN_INTERVAL_MS} (хіба що примусово).
 *
 * <p>«Готово» (людина прибрала рядок, не відповідаючи) зберігається на телефоні.
 */
final class WaitingForYou {

    interface Listener { void onChanged(List<Waiting.Item> items); }

    static final int MAX_CHATS = 14;
    private static final int TAIL = 40;
    private static final long MIN_INTERVAL_MS = 60_000;
    private static final String PREFS = "lu_waiting";
    private static final String DONE = "done";

    private final Context ctx;
    private final ChatRepository repo;
    private final Map<String, Chat> chats = new HashMap<>();
    private List<Waiting.Item> items = new ArrayList<>();
    private long lastRun;
    private int generation;

    WaitingForYou(Context c, ChatRepository repo) {
        this.ctx = c.getApplicationContext();
        this.repo = repo;
    }

    List<Waiting.Item> items() { return items; }

    Chat chat(String id) { return chats.get(id); }

    /**
     * Перерахувати. handles — як до мене звертаються в групах (ім'я, @тег). Результат — у listener
     * на головному потоці (лише якщо щось перевіряли; при частих викликах — тихо пропускаємо).
     */
    void refresh(List<Chat> all, String myId, Collection<String> handles, boolean force, Listener listener) {
        if (myId == null || all == null) return;
        long now = SystemClock.elapsedRealtime();
        if (!force && lastRun != 0 && now - lastRun < MIN_INTERVAL_MS) {
            // Без мережі: чати, де я вже відписав (останнім пишу я), прибираємо одразу
            Map<String, String> lastSender = new HashMap<>();
            for (Chat ch : all) if (ch != null && ch.getId() != null) lastSender.put(ch.getId(), ch.getLastSenderId());
            List<Waiting.Item> kept = new ArrayList<>();
            for (Waiting.Item it : items) if (!myId.equals(lastSender.get(it.chatId))) kept.add(it);
            if (kept.size() != items.size()) {
                items = kept;
                listener.onChanged(items);
            }
            return;
        }
        lastRun = now;
        final int gen = ++generation;

        Instant cutoff = Instant.now().minus(Waiting.WINDOW);
        List<Chat> picked = new ArrayList<>();
        for (Chat ch : all) {
            if (ch == null || ch.getId() == null || ch.isSystem() || ch.isArchived()) continue;
            String type = ch.getType();
            if ("channel".equals(type) || "secret".equals(type)) continue;   // канал читають; секретний — E2E
            String last = ch.getLastSenderId();
            if (last == null || last.equals(myId)) continue;
            Instant at = parse(ch.getTimestamp());
            if (at != null && at.isBefore(cutoff)) continue;
            picked.add(ch);
            if (picked.size() >= MAX_CHATS) break;
        }
        synchronized (chats) {
            chats.clear();
            for (Chat ch : picked) chats.put(ch.getId(), ch);
        }
        if (picked.isEmpty()) {
            items = new ArrayList<>();
            listener.onChanged(items);
            return;
        }

        Set<String> done = done();
        List<String> myHandles = new ArrayList<>(new LinkedHashSet<>(handles));
        List<Waiting.Item> found = new ArrayList<>();
        int[] left = {picked.size()};
        for (Chat ch : picked) {
            boolean group = ch.isGroup() || "group".equals(ch.getType());
            repo.getChatMessages(ch.getId(), TAIL, new ChatRepository.LoadMessagesCallback() {
                @Override public void onSuccess(List<Message> messages) {
                    Waiting.Item it = Waiting.forChat(ch.getId(), group, toMsgs(messages), myId, myHandles, Instant.now(), done);
                    if (it != null) found.add(it);
                    finish();
                }
                @Override public void onError(String message) { finish(); }
                private void finish() {
                    if (--left[0] > 0 || gen != generation) return;
                    items = Waiting.sort(found);
                    listener.onChanged(items);
                }
            });
        }
    }

    /** Людина натиснула «Готово»: цей рядок (і все раніше в чаті) більше не показуємо. */
    void dismiss(Waiting.Item it) {
        Set<String> d = new LinkedHashSet<>(done());
        d.add(it.msg.id);
        // Кілька сотень останніх вистачить: старші за тиждень і так не показуються
        while (d.size() > 400) d.remove(d.iterator().next());
        prefs().edit().putStringSet(DONE, d).apply();
        List<Waiting.Item> rest = new ArrayList<>(items);
        rest.remove(it);
        items = rest;
    }

    private SharedPreferences prefs() { return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    private Set<String> done() { return new HashSet<>(prefs().getStringSet(DONE, new HashSet<>())); }

    private static List<Waiting.Msg> toMsgs(List<Message> messages) {
        List<Waiting.Msg> out = new ArrayList<>();
        if (messages == null) return out;
        for (Message m : messages) {
            if (m == null || m.getId() == null) continue;
            Instant at = parse(m.getCreatedAt() != null ? m.getCreatedAt() : m.getTimestamp());
            if (at == null) continue;
            out.add(new Waiting.Msg(m.getId(), m.getSenderId(), m.getSenderName(), m.getContent(), at, m.getReplyToId()));
        }
        return out;
    }

    static Instant parse(String iso) {
        if (iso == null || iso.isEmpty()) return null;
        try { return OffsetDateTime.parse(iso).toInstant(); }
        catch (Exception e) {
            try { return Instant.parse(iso); } catch (Exception e2) { return null; }
        }
    }
}
