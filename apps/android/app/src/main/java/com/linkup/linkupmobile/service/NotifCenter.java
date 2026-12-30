package com.linkup.linkupmobile.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;
import android.service.notification.StatusBarNotification;
import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.Person;
import androidx.core.app.RemoteInput;
import androidx.core.content.LocusIdCompat;
import androidx.core.graphics.drawable.IconCompat;

import com.google.firebase.messaging.FirebaseMessaging;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.data.model.User;
import com.linkup.linkupmobile.data.repository.AuthRepository;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.data.repository.LiveSync;
import com.linkup.linkupmobile.ui.auth.WelcomeActivity;
import com.linkup.linkupmobile.ui.chat.BubbleChatActivity;
import com.linkup.linkupmobile.ui.main.MainActivity;
import com.linkup.linkupmobile.utils.Accounts;
import com.linkup.linkupmobile.utils.AppLock;
import com.linkup.linkupmobile.utils.AppPrefs;
import com.linkup.linkupmobile.utils.ChatShortcuts;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.PushHealth;
import com.linkup.linkupmobile.utils.SessionManager;
import com.linkup.linkupmobile.utils.Spoiler;

/**
 * Сповіщення як у нормальному месенджері: одна картка на чат з останніми повідомленнями
 * (MessagingStyle), «Відповісти» й «Прочитано» прямо зі шторки, картка зникає, щойно чат
 * прочитали — тут або на іншому пристрої. Плюс налаштування сповіщень для сервера: він
 * будує сповіщення сам для телефонів, що не будять застосунок у фоні.
 */
public final class NotifCenter {

    private static final String GROUP = "lu_messages";
    private static final int SUMMARY_ID = 0x4C55;
    private static final String HIST = "lu_notif_hist";
    private static final String KEY_REPLY = "lu_reply";
    static final String ACT_REPLY = "com.linkup.linkupmobile.notif.REPLY";
    static final String ACT_READ = "com.linkup.linkupmobile.notif.READ";
    private static final int MAX_LINES = 6;

    private NotifCenter() { }

    private static int idFor(String chatId) { return ("chat_" + chatId).hashCode(); }

    // Канал

    /** Канал під поточні налаштування (звук/мелодія/вібрація); створюється за потреби. */
    public static String channel(Context c) {
        boolean sound = AppPrefs.notifySound(c), vibrate = AppPrefs.notifyVibrate(c);
        int melody = AppPrefs.melody(c);
        String id = "lu_msg_m" + (sound ? melody : 0) + "_v" + (vibrate ? 1 : 0);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm != null && nm.getNotificationChannel(id) == null) {
                NotificationChannel ch = new NotificationChannel(id,
                        L.t("Повідомлення") + (sound ? "" : L.t(" (без звуку)")) + (vibrate ? "" : L.t(" (без вібрації)")),
                        NotificationManager.IMPORTANCE_HIGH);
                if (!sound) ch.setSound(null, null);
                else ch.setSound(Uri.parse("android.resource://" + c.getPackageName() + "/" + AppPrefs.melodyRes(c, melody)),
                        new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
                ch.enableVibration(vibrate);
                if (vibrate) ch.setVibrationPattern(new long[]{0, 180, 90, 180});
                nm.createNotificationChannel(ch);
            }
        }
        return id;
    }

    // Налаштування для сервера

    /**
     * Що сервер має знати про цей телефон: чи показувати текст, чи стоїть код-пароль, канал,
     * і як доставляти — "notify" (сповіщення будує система, для Xiaomi/Huawei/Oppo/Vivo)
     * чи "data" (будуємо самі — з групуванням і відповіддю).
     */
    public static JsonObject prefs(Context c) {
        JsonObject o = new JsonObject();
        o.addProperty("mode", PushHealth.aggressiveVendor() ? "notify" : "data");
        o.addProperty("enabled", AppPrefs.notifyEnabled(c));
        o.addProperty("preview", AppPrefs.notifyPreview(c));
        o.addProperty("locked", AppLock.enabled(c));
        o.addProperty("channel", channel(c));
        o.addProperty("lang", L.lang());
        return o;
    }

    /** Надіслати токен + налаштування, якщо вони змінились з минулого разу (дешево викликати на кожному onResume). */
    public static void syncIfChanged(Context c) {
        if (!EdgeClient.hasSession()) return;
        Context app = c.getApplicationContext();
        String now = prefs(app).toString();
        SharedPreferences sp = app.getSharedPreferences(HIST, Context.MODE_PRIVATE);
        if (now.equals(sp.getString("sent_prefs", null))) return;
        FirebaseMessaging.getInstance().getToken().addOnCompleteListener(t -> {
            if (!t.isSuccessful() || t.getResult() == null) return;
            new AuthRepository().updateUserToken(null, t.getResult());
            sp.edit().putString("sent_prefs", now).apply();
        });
    }

    // Показ

    /** Нове повідомлення в чаті. chatName — назва групи/каналу (null для особистого). */
    public static void show(Context c, String chatId, String chatName, String sender, String text) {
        if (!AppPrefs.notifyEnabled(c)) return;
        text = Spoiler.mask(text); // спойлер у сповіщенні не розкриваємо
        if (chatId == null || chatId.isEmpty()) { simple(c, sender != null ? sender : "LinkUp", text, null); return; }
        boolean locked = AppLock.enabled(c);
        if (locked) { // з код-паролем ні відправника, ні тексту
            clearHistory(c, chatId);
            simple(c, "LinkUp", L.t("Нове повідомлення"), chatId);
            return;
        }
        if (!AppPrefs.notifyPreview(c)) text = L.t("Нове повідомлення");
        String who = sender != null && !sender.isEmpty() ? sender : "LinkUp";
        JsonArray hist = history(c, chatId);
        JsonObject line = new JsonObject();
        line.addProperty("s", who);
        line.addProperty("t", text != null ? text : "");
        line.addProperty("at", System.currentTimeMillis());
        hist.add(line);
        while (hist.size() > MAX_LINES) hist.remove(0);
        saveHistory(c, chatId, hist);
        post(c, chatId, chatName, hist, false);
    }

    /**
     * Повідомлення для НЕактивного акаунта цього телефона: без історії, відповіді й бульбашки
     * (вони йшли б від імені активного), з підписом акаунта; тап — перемкнутися на нього й відкрити чат.
     */
    public static void showForAccount(Context c, Accounts.Account acc,
                                      String chatId, String chatName, String sender, String text) {
        if (!AppPrefs.notifyEnabled(c) || acc == null) return;
        text = Spoiler.mask(text);
        String accName = acc.name != null && !acc.name.trim().isEmpty() ? acc.name.trim() : acc.email;
        boolean group = chatName != null && !chatName.isEmpty();
        String who = sender != null && !sender.isEmpty() ? sender : "LinkUp";
        String title = acc.lock ? "LinkUp" : group ? chatName + " · " + who : who;
        String body = acc.lock || !AppPrefs.notifyPreview(c) || text == null ? L.t("Нове повідомлення") : text;
        String channel = channel(c);
        Intent open = new Intent(c, MainActivity.class)
                .putExtra(MainActivity.EXTRA_ACCOUNT, acc.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (chatId != null) open.putExtra(MainActivity.EXTRA_OPEN_CHAT, chatId);
        int id = idFor((chatId != null ? chatId : "") + "@" + acc.id);
        PendingIntent pi = PendingIntent.getActivity(c, id, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = base(c, channel, null)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setSubText(accName) // «для якого акаунта» — видно в шапці сповіщення
                .setContentIntent(pi)
                .setGroup(GROUP);
        notify(c, id, b.build());
        postSummary(c, channel);
    }

    /** Прибрати сповіщення неактивного акаунта (чат прочитали на іншому пристрої). */
    public static void clearForAccount(Context c, String chatId, String accountId) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm != null && chatId != null && accountId != null) nm.cancel(idFor(chatId + "@" + accountId));
    }

    private static void post(Context c, String chatId, String chatName, JsonArray hist, boolean silent) {
        // аватар чату й ярлик-розмова: аватар у шторці, «пріоритетні розмови», бульбашка
        boolean groupChat = chatName != null && !chatName.isEmpty();
        Chat cached = Looper.myLooper() != Looper.getMainLooper()
                ? ChatRepository.cachedChatSync(chatId) : null;
        String convTitle = groupChat ? chatName : lastSender(hist);
        Bitmap av = ChatShortcuts.avatar(c, chatId,
                cached != null ? cached.getAvatarUrl() : null, convTitle);
        IconCompat avIcon = av != null ? IconCompat.createWithBitmap(av) : null;
        String shortcut = ChatShortcuts.ensure(c, chatId, convTitle, av, groupChat);
        Person me = new Person.Builder().setName(L.t("Ви")).setKey("me").build();
        NotificationCompat.MessagingStyle st = new NotificationCompat.MessagingStyle(me);
        boolean group = chatName != null && !chatName.isEmpty();
        if (group) {
            st.setConversationTitle(chatName);
            st.setGroupConversation(true);
        }
        String last = "", lastWho = "LinkUp";
        for (int i = 0; i < hist.size(); i++) {
            JsonObject o = hist.get(i).getAsJsonObject();
            String s = o.get("s").getAsString(), t = o.get("t").getAsString();
            long at = o.has("at") ? o.get("at").getAsLong() : System.currentTimeMillis();
            boolean mine = o.has("me") && o.get("me").getAsBoolean();
            st.addMessage(t, at, mine ? null : new Person.Builder().setName(s).setKey(s).setIcon(groupChat ? null : avIcon).build());
            if (!mine) { last = t; lastWho = s; }
        }
        String channel = channel(c);
        NotificationCompat.Builder b = base(c, channel, chatId)
                .setStyle(st)
                .setContentTitle(group ? chatName : lastWho)
                .setContentText(last)
                .setGroup(GROUP)
                .setOnlyAlertOnce(silent)
                .setNumber(hist.size());
        if (silent) b.setSilent(true);
        b.setShortcutId(shortcut).setLocusId(new LocusIdCompat(shortcut));
        if (groupChat && av != null) b.setLargeIcon(av);
        String uid = EdgeClient.getMyUserId();
        if (uid == null) {
            User u = new SessionManager(c).getCurrentUser();
            uid = u != null ? u.getId() : null;
        }
        if (Build.VERSION.SDK_INT >= 30 && avIcon != null && uid != null) {
            // бульбашка: чат відкривається маленьким вікном поверх інших застосунків (якщо людина дозволила)
            Intent bubble = new Intent(c, BubbleChatActivity.class)
                    .setAction("lu_bubble_" + chatId)
                    .putExtra("CHAT_ID", chatId)
                    .putExtra("CURRENT_USER_ID", uid)
                    .putExtra("CHAT_NAME", convTitle);
            if (cached != null) {
                bubble.putExtra("CHAT_AVATAR", cached.getAvatarUrl());
                bubble.putExtra("CHAT_TYPE", cached.getType() != null ? cached.getType() : "private");
                if (cached.getPartnerId() != null) bubble.putExtra("OTHER_USER_ID", cached.getPartnerId());
            }
            PendingIntent bpi = PendingIntent.getActivity(c, idFor(chatId) + 3, bubble,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
            b.setBubbleMetadata(new NotificationCompat.BubbleMetadata.Builder(bpi, avIcon).setDesiredHeight(640).build());
        }

        // «Відповісти» прямо зі шторки (у каналі писати можуть не всі — там лише «Прочитано»)
        boolean canReply = cached == null || !"channel".equals(cached.getType());
        if (canReply) {
            RemoteInput ri = new RemoteInput.Builder(KEY_REPLY).setLabel(L.message()).build();
            PendingIntent reply = PendingIntent.getBroadcast(c, idFor(chatId) + 1,
                    new Intent(c, Action.class).setAction(ACT_REPLY).putExtra("chat_id", chatId).putExtra("chat_name", chatName),
                    PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
            b.addAction(new NotificationCompat.Action.Builder(R.drawable.lu_ic_notification, L.t("Відповісти"), reply)
                    .addRemoteInput(ri).setAllowGeneratedReplies(true)
                    .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY).setShowsUserInterface(false).build());
        }
        // «Прочитано»
        PendingIntent read = PendingIntent.getBroadcast(c, idFor(chatId) + 2,
                new Intent(c, Action.class).setAction(ACT_READ).putExtra("chat_id", chatId),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        b.addAction(new NotificationCompat.Action.Builder(R.drawable.lu_ic_notification, L.t("Прочитано"), read)
                .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ).setShowsUserInterface(false).build());

        notify(c, idFor(chatId), b.build());
        postSummary(c, channel);
    }

    private static String lastSender(JsonArray hist) {
        for (int i = hist.size() - 1; i >= 0; i--) {
            JsonObject o = hist.get(i).getAsJsonObject();
            if (!(o.has("me") && o.get("me").getAsBoolean())) return o.get("s").getAsString();
        }
        return "LinkUp";
    }

    /** Без історії: код-пароль, тест, сповіщення без чату. */
    private static void simple(Context c, String title, String text, String chatId) {
        String channel = channel(c);
        NotificationCompat.Builder b = base(c, channel, chatId).setContentTitle(title).setContentText(text);
        if (chatId != null) b.setGroup(GROUP);
        notify(c, chatId != null ? idFor(chatId) : (int) System.currentTimeMillis(), b.build());
        if (chatId != null) postSummary(c, channel);
    }

    public static void test(Context c) {
        simple(c, "LinkUp", L.t("Тестове сповіщення — так виглядатимуть нові повідомлення"), null);
    }

    private static NotificationCompat.Builder base(Context c, String channel, String chatId) {
        boolean loggedIn = EdgeClient.getMyUserId() != null;
        Intent open = new Intent(c, loggedIn ? MainActivity.class
                : WelcomeActivity.class);
        if (loggedIn && chatId != null) open.putExtra(MainActivity.EXTRA_OPEN_CHAT, chatId);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, chatId != null ? idFor(chatId) : 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        boolean vibrate = AppPrefs.notifyVibrate(c);
        NotificationCompat.Builder pub = new NotificationCompat.Builder(c, channel)
                .setSmallIcon(R.drawable.lu_ic_notification).setColor(0xFF4E6FB8)
                .setContentTitle("LinkUp").setContentText(L.t("Нове повідомлення"));
        return new NotificationCompat.Builder(c, channel)
                .setSmallIcon(R.drawable.lu_ic_notification)
                .setColor(0xFF4E6FB8)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(pub.build())
                .setAutoCancel(true)
                .setContentIntent(pi)
                .setVibrate(vibrate ? new long[]{0, 180, 90, 180} : new long[]{0})
                .setPriority(NotificationCompat.PRIORITY_HIGH);
    }

    /** Згорток "LinkUp · N чатів", щоб кілька чатів складались в одну пачку. */
    private static void postSummary(Context c, String channel) {
        if (Build.VERSION.SDK_INT < 23) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        int chats = 0;
        for (StatusBarNotification sbn : nm.getActiveNotifications()) {
            if (sbn.getId() != SUMMARY_ID && GROUP.equals(sbn.getNotification().getGroup())) chats++;
        }
        if (chats < 2) return;
        Notification s = new NotificationCompat.Builder(c, channel)
                .setSmallIcon(R.drawable.lu_ic_notification).setColor(0xFF4E6FB8)
                .setContentTitle("LinkUp")
                .setContentText(L.t("Нові повідомлення"))
                .setGroup(GROUP).setGroupSummary(true)
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                .setAutoCancel(true).setSilent(true)
                .build();
        notify(c, SUMMARY_ID, s);
    }

    private static void notify(Context c, int id, Notification n) {
        try { NotificationManagerCompat.from(c).notify(id, n); }
        catch (SecurityException ignored) { } // немає дозволу на сповіщення
    }

    // Прибирання

    /** Чат прочитали (тут чи на іншому пристрої) — картка зникає. */
    public static void clear(Context c, String chatId) {
        if (c == null || chatId == null) return;
        clearHistory(c, chatId);
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        nm.cancel(idFor(chatId));
        nm.cancel("chat_" + chatId, 0); // сповіщення, яке намалювала система (режим "notify")
        if (Build.VERSION.SDK_INT >= 23) {
            int left = 0;
            for (StatusBarNotification sbn : nm.getActiveNotifications())
                if (sbn.getId() != SUMMARY_ID && GROUP.equals(sbn.getNotification().getGroup())) left++;
            if (left == 0) nm.cancel(SUMMARY_ID);
        }
    }

    private static JsonArray history(Context c, String chatId) {
        String raw = c.getSharedPreferences(HIST, Context.MODE_PRIVATE).getString("h_" + chatId, null);
        if (raw == null) return new JsonArray();
        try { return JsonParser.parseString(raw).getAsJsonArray(); } catch (Exception e) { return new JsonArray(); }
    }

    private static void saveHistory(Context c, String chatId, JsonArray a) {
        c.getSharedPreferences(HIST, Context.MODE_PRIVATE).edit().putString("h_" + chatId, a.toString()).apply();
    }

    private static void clearHistory(Context c, String chatId) {
        c.getSharedPreferences(HIST, Context.MODE_PRIVATE).edit().remove("h_" + chatId).apply();
    }

    // Дії зі шторки

    public static class Action extends BroadcastReceiver {
        @Override
        public void onReceive(Context ctx, Intent intent) {
            Context c = ctx.getApplicationContext();
            String chatId = intent.getStringExtra("chat_id");
            if (chatId == null || !EdgeClient.hasSession()) return;
            PendingResult pr = goAsync();
            if (ACT_READ.equals(intent.getAction())) {
                clear(c, chatId);
                EdgeClient.action(EdgeClient.FN_MESSAGES, "mark-read", done(pr), "chatId", chatId);
                return;
            }
            Bundle in = RemoteInput.getResultsFromIntent(intent);
            CharSequence text = in != null ? in.getCharSequence(KEY_REPLY) : null;
            if (text == null || text.toString().trim().isEmpty()) { pr.finish(); return; }
            String msg = text.toString().trim();
            String chatName = intent.getStringExtra("chat_name");
            EdgeClient.action(EdgeClient.FN_MESSAGES, "send", new EdgeClient.ResultCallback() {
                @Override public void onSuccess(@NonNull JsonObject r) {
                    // відповіли — отже прочитали: картка зникає, на сервері чат прочитано
                    clear(c, chatId);
                    EdgeClient.action(EdgeClient.FN_MESSAGES, "mark-read", done(pr), "chatId", chatId);
                    LiveSync.kick();
                }
                @Override public void onError(int s, @NonNull String e) {
                    // лишаємо картку, дописуємо, що не вийшло (тихо)
                    JsonArray h = history(c, chatId);
                    JsonObject o = new JsonObject();
                    o.addProperty("s", L.t("Ви"));
                    o.addProperty("t", "⚠ " + L.t("Не надіслано") + ": " + msg);
                    o.addProperty("at", System.currentTimeMillis());
                    o.addProperty("me", true);
                    h.add(o);
                    saveHistory(c, chatId, h);
                    post(c, chatId, chatName, h, true);
                    pr.finish();
                }
            }, "chatId", chatId, "content", msg);
        }

        private static EdgeClient.ResultCallback done(PendingResult pr) {
            return new EdgeClient.ResultCallback() {
                @Override public void onSuccess(@NonNull JsonObject r) { pr.finish(); }
                @Override public void onError(int s, @NonNull String e) { pr.finish(); }
            };
        }
    }
}
