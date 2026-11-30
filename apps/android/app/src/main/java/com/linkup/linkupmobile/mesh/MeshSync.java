package com.linkup.linkupmobile.mesh;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.data.api.EdgeClient;

import java.util.ArrayList;
import java.util.List;

/**
 * Доставка особистих повідомлень «Поруч» на сервер: щойно в телефона (будь-якого в ланцюжку) з'являється інтернет,
 * він відносить на сервер конверти, яких там ще немає, — і вони приходять адресату звичайним шляхом,
 * у його чат зі відправником. Сервер сам перевіряє підпис відправника й прибирає дублікати.
 */
public final class MeshSync {

    private MeshSync() { }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static boolean busy;
    private static Runnable onDone;

    /** Колбек, коли щось доставили (екран «Поруч» оновить позначки). */
    public static void setOnDelivered(Runnable r) { onDone = r; }

    public static boolean online(Context c) {
        try {
            ConnectivityManager cm = c.getSystemService(ConnectivityManager.class);
            NetworkCapabilities nc = cm != null ? cm.getNetworkCapabilities(cm.getActiveNetwork()) : null;
            return nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Exception e) {
            return false;
        }
    }

    public static void flushSoon(Context c) {
        MAIN.removeCallbacksAndMessages(null);
        MAIN.postDelayed(() -> flush(c), 1500);
    }

    public static void flush(Context c) {
        Context app = c.getApplicationContext();
        if (busy || !EdgeClient.hasSession() || EdgeClient.getMyUserId() == null || !online(app)) return;
        MeshStore store = MeshNet.get(app).store();
        List<MeshStore.Item> items = store.pendingUpload(40);
        if (items.isEmpty()) return;
        busy = true;
        JsonArray list = new JsonArray();
        List<String> ids = new ArrayList<>();
        for (MeshStore.Item it : items) { list.add(it.env.raw()); ids.add(it.env.id()); }
        EdgeClient.action(EdgeClient.FN_MESSAGES, "mesh-deliver", new EdgeClient.ResultCallback() {
            @Override public void onSuccess(@NonNull JsonObject r) {
                busy = false;
                List<String> done = new ArrayList<>();
                for (String k : new String[]{"accepted", "rejected"}) {
                    JsonElement a = r.get(k);
                    if (a != null && a.isJsonArray()) for (JsonElement e : a.getAsJsonArray()) done.add(e.getAsString());
                }
                if (done.isEmpty()) return;
                store.markUploaded(done);
                store.save();
                if (onDone != null) onDone.run();
                if (done.size() >= ids.size()) flushSoon(app); // могли лишитися ще
            }
            @Override public void onError(int status, @NonNull String error) { busy = false; }
        }, "envelopes", list);
    }
}
