package com.linkup.linkupmobile.data.repository;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.linkup.linkupmobile.data.api.EdgeClient;

import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

/**
 * Supabase Realtime (протокол Phoenix поверх WebSocket) — одне з'єднання на застосунок, поки він на екрані.
 *
 * Слухаємо лише свою «поштову скриньку»: публічний broadcast-канал, назву якого видає сервер
 * (messages/pulse → inbox; це HMAC від id на серверному ключі — вгадати чи підставити чужу неможливо).
 * Сервер шле туди тільки підказки без вмісту:
 *   chat   { chatId, kind }  — у чаті нове / правка / видалення / реакція / прочитано
 *   typing { from }          — співрозмовник друкує мені
 *   call   { callId }        — мені дзвонять
 * Дані застосунок дотягує звичайними запитами. Обірвалось з'єднання — LiveSync сам повертається до опитування.
 */
public final class LiveSocket {

    public interface Listener {
        void onEvent(@NonNull String event, @NonNull JsonObject payload);
        void onState(boolean ready);
    }

    private static final String TAG = "LiveSocket";
    private static final String URL = EdgeClient.SUPABASE_URL.replace("https://", "wss://")
            + "/realtime/v1/websocket?apikey=" + EdgeClient.SUPABASE_ANON_KEY + "&vsn=1.0.0";
    private static final long HEARTBEAT_MS = 25_000;
    private static final long MAX_BACKOFF_MS = 60_000;

    private static final Handler H = new Handler(Looper.getMainLooper());
    private static Listener listener;
    private static WebSocket ws;
    private static String topic;
    private static boolean wanted, ready;
    private static int ref, joinRef;
    private static long backoff = 2_000;
    private static int generation;

    private LiveSocket() { }

    public static void setListener(@Nullable Listener l) { listener = l; }

    /** Чи з'єднання живе й канал приєднано (тоді опитування можна рідшати). */
    public static boolean ready() { return ready; }

    /** Підключитись до скриньки (повторний виклик з тією ж назвою нічого не робить). Лише з головного потоку. */
    public static void start(@Nullable String inbox) {
        if (inbox == null || inbox.isEmpty()) return;
        wanted = true;
        if (inbox.equals(topic) && ws != null) return;
        topic = inbox;
        close();
        open();
    }

    /** Застосунок пішов у фон — рвемо з'єднання (батарея), повернеться — LiveSync підключить знову. */
    public static void stop() {
        wanted = false;
        H.removeCallbacks(reconnect);
        close();
    }

    private static void open() {
        if (!wanted || topic == null) return;
        final int gen = ++generation;
        Request r = new Request.Builder().url(URL).build();
        ws = EdgeClient.http().newWebSocket(r, new WebSocketListener() {
            @Override public void onOpen(@NonNull WebSocket s, @NonNull Response response) {
                H.post(() -> { if (gen == generation) join(); });
            }

            @Override public void onMessage(@NonNull WebSocket s, @NonNull String text) {
                H.post(() -> { if (gen == generation) handle(text); });
            }

            @Override public void onClosed(@NonNull WebSocket s, int code, @NonNull String reason) {
                H.post(() -> { if (gen == generation) lost("closed " + code); });
            }

            @Override public void onFailure(@NonNull WebSocket s, @NonNull Throwable t, @Nullable Response response) {
                H.post(() -> { if (gen == generation) lost(t.getMessage()); });
            }
        });
    }

    private static void close() {
        generation++;
        H.removeCallbacks(heartbeat);
        WebSocket s = ws;
        ws = null;
        if (s != null) s.close(1000, "bye");
        setReady(false);
    }

    private static void join() {
        JsonObject cfg = new JsonObject();
        JsonObject bc = new JsonObject();
        bc.addProperty("self", false);
        bc.addProperty("ack", false);
        cfg.add("broadcast", bc);
        JsonObject pr = new JsonObject();
        pr.addProperty("key", "");
        cfg.add("presence", pr);
        cfg.addProperty("private", false);
        JsonObject payload = new JsonObject();
        payload.add("config", cfg);
        payload.addProperty("access_token", EdgeClient.SUPABASE_ANON_KEY);
        joinRef = ++ref;
        send("realtime:" + topic, "phx_join", payload, joinRef);
        H.removeCallbacks(heartbeat);
        H.postDelayed(heartbeat, HEARTBEAT_MS);
    }

    private static final Runnable heartbeat = new Runnable() {
        @Override public void run() {
            if (ws == null) return;
            send("phoenix", "heartbeat", new JsonObject(), ++ref);
            H.postDelayed(this, HEARTBEAT_MS);
        }
    };

    private static final Runnable reconnect = LiveSocket::open;

    private static void send(String t, String event, JsonObject payload, int r) {
        WebSocket s = ws;
        if (s == null) return;
        JsonObject m = new JsonObject();
        m.addProperty("topic", t);
        m.addProperty("event", event);
        m.add("payload", payload);
        m.addProperty("ref", String.valueOf(r));
        if (!"phoenix".equals(t)) m.addProperty("join_ref", String.valueOf(joinRef));
        s.send(m.toString());
    }

    private static void handle(String text) {
        JsonObject m;
        try {
            JsonElement e = JsonParser.parseString(text);
            if (!e.isJsonObject()) return;
            m = e.getAsJsonObject();
        } catch (Exception e) {
            return;
        }
        String event = EdgeClient.str(m, "event");
        JsonObject payload = EdgeClient.obj(m, "payload");
        if (event == null) return;
        switch (event) {
            case "phx_reply": {
                String r = EdgeClient.str(m, "ref");
                if (r != null && r.equals(String.valueOf(joinRef)) && payload != null) {
                    if ("ok".equals(EdgeClient.str(payload, "status"))) {
                        backoff = 2_000;
                        setReady(true);
                    } else {
                        Log.w(TAG, "join refused: " + payload);
                        lost("join refused");
                    }
                }
                break;
            }
            case "broadcast": {
                if (payload == null || listener == null) return;
                String ev = EdgeClient.str(payload, "event");
                JsonObject p = EdgeClient.obj(payload, "payload");
                if (ev != null) listener.onEvent(ev, p != null ? p : new JsonObject());
                break;
            }
            case "phx_error":
            case "phx_close":
                lost(event);
                break;
            default:
                break;
        }
    }

    private static void lost(String why) {
        Log.i(TAG, "lost: " + why);
        close();
        if (!wanted) return;
        H.removeCallbacks(reconnect);
        H.postDelayed(reconnect, backoff);
        backoff = Math.min(MAX_BACKOFF_MS, backoff * 2);
    }

    private static void setReady(boolean r) {
        if (ready == r) return;
        ready = r;
        if (listener != null) listener.onState(r);
    }
}
