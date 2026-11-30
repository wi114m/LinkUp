package com.linkup.linkupmobile.call;

import androidx.annotation.NonNull;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.data.api.EdgeClient;

/** Edge Function `calls` — сигналізація дзвінків (та сама, що й на десктопі). Відповіді — в головному потоці. */
final class CallApi {

    interface Res { void done(JsonObject r, String error); }

    private static final String FN = "calls";

    private CallApi() { }

    private static void call(String action, Res res, Object... kv) {
        EdgeClient.action(FN, action, new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) { if (res != null) res.done(r, null); }
            @Override public void onError(int status, @NonNull String error) { if (res != null) res.done(null, error); }
        }, kv);
    }

    static void ice(Res r) { call("ice", r); }

    static JsonArray iceList(JsonObject r) { return r != null ? EdgeClient.arr(r, "iceServers") : new JsonArray(); }

    static void start(String chatId, boolean video, String offer, Res r) {
        call("start", r, "chatId", chatId, "kind", video ? "video" : "audio", "offer", offer);
    }

    static void get(String callId, Res r) { call("get", r, "callId", callId); }

    static void answer(String callId, String sdp, Res r) { call("answer", r, "callId", callId, "answer", sdp); }

    static void poll(String callId, Res r) { call("poll", r, "callId", callId); }

    static void end(String callId, String reason) { if (callId != null) call("end", null, "callId", callId, "reason", reason); }
}
