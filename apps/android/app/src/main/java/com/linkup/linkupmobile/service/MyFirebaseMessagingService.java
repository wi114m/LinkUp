package com.linkup.linkupmobile.service;

import android.content.Context;

import androidx.annotation.NonNull;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;
import com.linkup.linkupmobile.ui.chat.ChatActivity;

import java.util.Map;

/**
 * Пуші LinkUp. Сервер шле дані (title/body/chat_id/sender/chat_name/kind):
 *  • kind = "read" — чат прочитали на іншому пристрої: прибрати картку;
 *  • інакше — нове повідомлення: картка чату з історією (NotifCenter).
 * На телефонах, де система сама показує сповіщення (режим "notify"), сюди приходимо лише
 * коли застосунок відкритий — тоді теж малюємо самі, а системне не дублюється.
 */
public class MyFirebaseMessagingService extends FirebaseMessagingService {

    @Override
    public void onMessageReceived(@NonNull RemoteMessage rm) {
        super.onMessageReceived(rm);
        Map<String, String> d = rm.getData();
        if (d.isEmpty()) {
            // звичайне сповіщення з консолі Firebase
            if (rm.getNotification() != null)
                NotifCenter.show(this, null, null, rm.getNotification().getTitle(), rm.getNotification().getBody());
            return;
        }
        String chatId = d.get("chat_id");
        if ("read".equals(d.get("kind"))) {
            if (d.get("to_user") != null) NotifCenter.clearForAccount(this, chatId, d.get("to_user"));
            NotifCenter.clear(this, chatId);
            return;
        }

        // пуш для іншого акаунта цього телефона: показуємо з підписом акаунта, тап — перемикає на нього
        String toUser = d.get("to_user");
        String active = com.linkup.linkupmobile.utils.Accounts.activeId(this);
        if (toUser != null && active != null && !toUser.equals(active)) {
            com.linkup.linkupmobile.utils.Accounts.Account acc = com.linkup.linkupmobile.utils.Accounts.find(this, toUser);
            if (acc == null) return; // акаунт уже не на цьому телефоні — сервер прибере зайве при наступній реєстрації
            String who = d.get("sender") != null ? d.get("sender") : d.get("caller_name");
            String text;
            if ("call".equals(d.get("kind"))) text = com.linkup.linkupmobile.utils.L.t("📞 Вхідний дзвінок");
            else if ("capsule".equals(d.get("kind"))) text = com.linkup.linkupmobile.utils.L.t("💌 Капсула часу відкрилась — подивіться, що всередині");
            else {
                text = d.get("body");
                if (text != null && text.startsWith("CALL:")) text = com.linkup.linkupmobile.utils.L.t("📞 Пропущений дзвінок");
                else if (text != null) text = com.linkup.linkupmobile.data.api.ContentFormat.previewText(text);
            }
            NotifCenter.showForAccount(this, acc, chatId, d.get("chat_name"), who, text);
            return;
        }

        // вхідний дзвінок: будимо застосунок — дзвонить і показує екран / повноекранне сповіщення
        if ("call".equals(d.get("kind"))) {
            if (!com.linkup.linkupmobile.data.api.EdgeClient.hasSession() || d.get("call_id") == null) return;
            com.google.gson.JsonObject inc = new com.google.gson.JsonObject();
            inc.addProperty("callId", d.get("call_id"));
            inc.addProperty("chatId", chatId);
            inc.addProperty("callerId", d.get("caller_id"));
            inc.addProperty("callerName", d.get("caller_name"));
            String av = d.get("caller_avatar"), au = d.get("caller_aura");
            if (av != null && !av.isEmpty()) inc.addProperty("callerAvatar", av);
            if (au != null && !au.isEmpty()) inc.addProperty("callerAura", au);
            inc.addProperty("kind", d.get("call_kind"));
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                    com.linkup.linkupmobile.call.CallManager.get(getApplicationContext()).onIncomingPolled(inc));
            return;
        }

        // застосунок відкритий — одразу оновлюємо список і відкритий чат, не чекаючи опитування
        com.linkup.linkupmobile.data.repository.LiveSync.kick();
        com.linkup.linkupmobile.data.repository.RealtimeManager.kick(chatId);
        // людина зараз у цьому чаті — сповіщення зайве
        if (chatId != null && chatId.equals(ChatActivity.visibleChatId)) return;

        String sender = d.get("sender");
        String chatName = d.get("chat_name");
        if (sender == null) { // старий сервер: лише title ("Група · Імʼя" або "Імʼя")
            String t = d.get("title");
            int i = t != null ? t.indexOf(" · ") : -1;
            if (i > 0) { chatName = t.substring(0, i); sender = t.substring(i + 3); } else sender = t;
        }
        String body = d.get("body");
        if (body != null && body.startsWith("CALL:")) {
            // дзвінок завершився — сповіщення «Вхідний дзвінок» більше не потрібне
            com.linkup.linkupmobile.call.IncomingNotif.cancelAll(this);
            String[] cp = body.substring(5).split("\\|");
            String st = cp.length > 1 ? cp[1] : "";
            if ("missed".equals(st) || "canceled".equals(st)) body = com.linkup.linkupmobile.utils.L.t("📞 Пропущений дзвінок");
        }
        if (body != null) body = com.linkup.linkupmobile.data.api.ContentFormat.previewText(body);
        // настав день капсули — без вмісту, щоб не зіпсувати сюрприз
        if ("capsule".equals(d.get("kind"))) body = com.linkup.linkupmobile.utils.L.t("💌 Капсула часу відкрилась — подивіться, що всередині");
        NotifCenter.show(this, chatId, chatName, sender, body);
    }

    /** Тестове сповіщення з Налаштувань. */
    public static void showTest(Context c) { NotifCenter.test(c.getApplicationContext()); }

    @Override
    public void onNewToken(@NonNull String token) {
        super.onNewToken(token);
        getSharedPreferences("LinkUpPrefs", MODE_PRIVATE).edit().putString("FCM_TOKEN_CACHE", token).apply();
        new com.linkup.linkupmobile.data.repository.AuthRepository().updateUserToken(null, token);
    }
}
