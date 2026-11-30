package com.linkup.linkupmobile.mesh;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.google.android.gms.nearby.Nearby;
import com.google.android.gms.nearby.connection.AdvertisingOptions;
import com.google.android.gms.nearby.connection.ConnectionInfo;
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback;
import com.google.android.gms.nearby.connection.ConnectionResolution;
import com.google.android.gms.nearby.connection.ConnectionsClient;
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes;
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo;
import com.google.android.gms.nearby.connection.DiscoveryOptions;
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback;
import com.google.android.gms.nearby.connection.Payload;
import com.google.android.gms.nearby.connection.PayloadCallback;
import com.google.android.gms.nearby.connection.PayloadTransferUpdate;
import com.google.android.gms.nearby.connection.Strategy;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.linkup.linkupmobile.data.api.EdgeClient;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Мережа «Поруч»: телефони з відкритим екраном «Поруч» знаходять один одного через Google Nearby Connections
 * (Bluetooth / BLE / Wi-Fi без інтернету, стратегія P2P_CLUSTER) і передають конверти по ланцюжку.
 *
 * Протокол (JSON у BYTES-пакетах):
 *  • {op:"hi", ids:[...]} — одразу після з'єднання: які конверти в мене вже є;
 *  • {op:"env", e:"<конверт>", h:<скільки ще стрибків>} — сам конверт.
 * На «hi» відповідаємо конвертами, яких у співрозмовника немає. Новий конверт іде всім з'єднаним, крім того, від кого прийшов.
 */
public final class MeshNet {

    public interface Listener {
        /** Змінилась кількість телефонів поруч або стан мережі. */
        void onPeers(int connected, boolean running);
        /** Новий конверт (свій чи отриманий) — оновити екран. */
        void onEnvelope(Envelope.Checked c);
    }

    private static final String SERVICE = "com.linkup.linkupmobile.mesh.v1";
    private static final int HOPS = 8;
    private static final int HI_IDS = 300;

    private static MeshNet instance;

    public static synchronized MeshNet get(Context c) {
        String uid = EdgeClient.getMyUserId();
        if (instance == null || !instance.uid.equals(uid)) {
            if (instance != null) instance.stop();
            instance = new MeshNet(c.getApplicationContext(), uid);
        }
        return instance;
    }

    private final Context app;
    final String uid;
    final MeshStore store;
    private final ConnectionsClient client;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final String myName;
    private final Set<String> connected = new LinkedHashSet<>();
    private final Set<String> pending = new HashSet<>();
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private Map<String, MeshKeys.Peer> peers;
    private boolean running;
    private final java.util.ArrayDeque<String> log = new java.util.ArrayDeque<>();
    /** Остання помилка запуску (показуємо в шапці «Поруч»). */
    private volatile String startError;

    private void log(String s) {
        String line = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ROOT).format(new java.util.Date()) + "  " + s;
        synchronized (log) { log.addLast(line); while (log.size() > 60) log.removeFirst(); }
        android.util.Log.i("Mesh", s);
    }

    /** Журнал подій мережі — для діагностики (тап по статусу на екрані «Поруч»). */
    public List<String> events() { synchronized (log) { return new ArrayList<>(log); } }

    public String startError() { return startError; }

    private static String code(Exception e) {
        if (e instanceof com.google.android.gms.common.api.ApiException)
            return "код " + ((com.google.android.gms.common.api.ApiException) e).getStatusCode();
        return String.valueOf(e.getMessage());
    }

    private MeshNet(Context app, String uid) {
        this.app = app;
        this.uid = uid == null ? "" : uid;
        this.store = new MeshStore(app, this.uid);
        this.client = Nearby.getConnectionsClient(app);
        byte[] r = new byte[6];
        new SecureRandom().nextBytes(r);
        StringBuilder sb = new StringBuilder("LU");
        for (byte b : r) sb.append(Integer.toHexString((b & 0xff) | 0x100).substring(1));
        this.myName = sb.toString(); // анонімне ім'я в ефірі: ні імені, ні id акаунта
        this.peers = MeshKeys.peers(app, this.uid);
    }

    public Map<String, MeshKeys.Peer> peers() { return peers; }
    public void reloadPeers() { peers = MeshKeys.peers(app, uid); }

    public void addListener(Listener l) { listeners.add(l); }
    public void removeListener(Listener l) { listeners.remove(l); }

    public boolean running() { return running; }
    public int connectedCount() { synchronized (connected) { return connected.size(); } }

    private void notifyPeers() {
        int n = connectedCount();
        main.post(() -> { for (Listener l : listeners) l.onPeers(n, running); });
    }

    private void notifyEnvelope(Envelope.Checked c) {
        main.post(() -> { for (Listener l : listeners) l.onEnvelope(c); });
    }

    // ───────── старт / стоп ─────────

    public void start() {
        if (running) return;
        running = true;
        reloadPeers();
        AdvertisingOptions ao = new AdvertisingOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build();
        startError = null;
        log("старт: я " + myName);
        client.startAdvertising(myName, SERVICE, lifecycle, ao)
                .addOnSuccessListener(v -> log("оголошення: ок"))
                .addOnFailureListener(e -> { startError = code(e); log("оголошення: помилка " + code(e)); notifyPeers(); });
        DiscoveryOptions dopt = new DiscoveryOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build();
        client.startDiscovery(SERVICE, discovery, dopt)
                .addOnSuccessListener(v -> log("пошук: ок"))
                .addOnFailureListener(e -> { startError = code(e); log("пошук: помилка " + code(e)); notifyPeers(); });
        notifyPeers();
    }

    public void stop() {
        if (!running) return;
        running = false;
        try {
            client.stopAdvertising();
            client.stopDiscovery();
            client.stopAllEndpoints();
        } catch (Exception ignored) { }
        synchronized (connected) { connected.clear(); }
        pending.clear();
        store.save();
        notifyPeers();
    }

    // ───────── виявлення й з'єднання ─────────

    private final EndpointDiscoveryCallback discovery = new EndpointDiscoveryCallback() {
        @Override public void onEndpointFound(@NonNull String endpointId, @NonNull DiscoveredEndpointInfo info) {
            log("знайдено " + info.getEndpointName() + " (" + endpointId + ")");
            if (!SERVICE.equals(info.getServiceId())) return;
            synchronized (connected) { if (connected.contains(endpointId)) return; }
            // з'єднання ініціює лише один бік (той, у кого «менше» ім'я) — щоб не було зустрічних запитів
            // зазвичай з'єднання починає той, у кого «менше» ім'я (щоб не було зустрічних запитів); якщо він нас
            // не бачить — через 5 с починаємо самі
            long delay = myName.compareTo(info.getEndpointName()) > 0 ? 5000 : 0;
            if (delay > 0) log("чекаю 5 с, чи " + info.getEndpointName() + " підключиться сам");
            main.postDelayed(() -> request(endpointId), delay);
        }
        @Override public void onEndpointLost(@NonNull String endpointId) { log("зник " + endpointId); }
    };

    private void request(String endpointId) {
        if (!running) return;
        synchronized (connected) { if (connected.contains(endpointId)) return; }
        if (pending.contains(endpointId)) return;
        pending.add(endpointId);
        log("запит з'єднання → " + endpointId);
        client.requestConnection(myName, endpointId, lifecycle)
                .addOnFailureListener(e -> {
                    pending.remove(endpointId);
                    log("запит з'єднання: помилка " + code(e));
                    // 8003 — вже з'єднані (зустрічний запит встиг першим); решта — спробуємо ще раз
                    if (!(e instanceof com.google.android.gms.common.api.ApiException
                            && ((com.google.android.gms.common.api.ApiException) e).getStatusCode() == 8003))
                        main.postDelayed(() -> request(endpointId), 3000);
                });
    }

    private final ConnectionLifecycleCallback lifecycle = new ConnectionLifecycleCallback() {
        @Override public void onConnectionInitiated(@NonNull String endpointId, @NonNull ConnectionInfo info) {
            log("з'єднання ініційовано " + endpointId + (info.isIncomingConnection() ? " (вхідне)" : " (вихідне)"));
            client.acceptConnection(endpointId, payloads) // справжність перевіряємо підписом кожного конверта
                    .addOnFailureListener(e -> log("прийняти: помилка " + code(e)));
        }
        @Override public void onConnectionResult(@NonNull String endpointId, @NonNull ConnectionResolution r) {
            pending.remove(endpointId);
            log("результат з'єднання " + endpointId + ": " + r.getStatus().getStatusCode());
            if (r.getStatus().getStatusCode() == ConnectionsStatusCodes.STATUS_OK) {
                synchronized (connected) { connected.add(endpointId); }
                sendHi(endpointId);
                notifyPeers();
            }
        }
        @Override public void onDisconnected(@NonNull String endpointId) {
            synchronized (connected) { connected.remove(endpointId); }
            log("від'єднано " + endpointId);
            notifyPeers();
        }
    };

    private final PayloadCallback payloads = new PayloadCallback() {
        @Override public void onPayloadReceived(@NonNull String endpointId, @NonNull Payload payload) {
            if (payload.getType() != Payload.Type.BYTES || payload.asBytes() == null) return;
            try {
                JsonObject o = JsonParser.parseString(new String(payload.asBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
                String op = EdgeClient.str(o, "op");
                log("отримано «" + op + "» від " + endpointId);
                if ("hi".equals(op)) onHi(endpointId, o);
                else if ("env".equals(op)) onEnv(endpointId, o);
            } catch (Exception ignored) { }
        }
        @Override public void onPayloadTransferUpdate(@NonNull String endpointId, @NonNull PayloadTransferUpdate update) { }
    };

    // ───────── протокол ─────────

    private void send(String endpointId, JsonObject o) {
        byte[] b = o.toString().getBytes(StandardCharsets.UTF_8);
        if (b.length > ConnectionsClient.MAX_BYTES_DATA_SIZE) { log("завеликий пакет, пропущено"); return; }
        client.sendPayload(endpointId, Payload.fromBytes(b))
                .addOnFailureListener(e -> log("надіслати → " + endpointId + ": помилка " + code(e)));
    }

    private void sendHi(String endpointId) {
        JsonObject o = new JsonObject();
        o.addProperty("op", "hi");
        JsonArray ids = new JsonArray();
        for (String id : store.ids(HI_IDS)) ids.add(id);
        o.add("ids", ids);
        send(endpointId, o);
    }

    private void onHi(String endpointId, JsonObject o) {
        Set<String> theirs = new HashSet<>();
        JsonArray a = o.has("ids") && o.get("ids").isJsonArray() ? o.getAsJsonArray("ids") : new JsonArray();
        for (JsonElement e : a) theirs.add(e.getAsString());
        int sent = 0;
        List<MeshStore.Item> all = store.all();
        for (int i = all.size() - 1; i >= 0 && sent < 150; i--) { // найсвіжіші першими
            MeshStore.Item it = all.get(i);
            if (it.hops <= 0 || theirs.contains(it.env.id())) continue;
            sendEnv(endpointId, it.env, it.hops);
            sent++;
        }
    }

    private void sendEnv(String endpointId, Envelope e, int hops) {
        JsonObject o = new JsonObject();
        o.addProperty("op", "env");
        o.addProperty("e", e.raw());
        o.addProperty("h", hops);
        send(endpointId, o);
    }

    private void onEnv(String from, JsonObject o) {
        String raw = EdgeClient.str(o, "e");
        int h = o.has("h") ? Math.min(HOPS, o.get("h").getAsInt()) : 0;
        if (raw == null) return;
        Envelope.Checked c = Envelope.check(raw, peers);
        if (c == null) { log("відкинуто: підпис/формат не пройшли перевірку"); return; }
        if (store.has(c.env.id())) return;
        store.add(c.env, h - 1, false);
        store.save();
        notifyEnvelope(c);
        if (h - 1 > 0) relay(c.env, h - 1, from);
        MeshSync.flushSoon(app); // з'явився інтернет — віднесемо на сервер
    }

    private void relay(Envelope e, int hops, String except) {
        List<String> to;
        synchronized (connected) { to = new ArrayList<>(connected); }
        for (String ep : to) if (!ep.equals(except)) sendEnv(ep, e, hops);
    }

    /** Своє нове повідомлення: зберегти, показати й розіслати всім поруч. */
    public Envelope.Checked publish(Envelope e) {
        store.add(e, HOPS, false);
        store.save();
        Envelope.Checked c = new Envelope.Checked(e, true, e.fromName());
        notifyEnvelope(c);
        relay(e, HOPS, null);
        MeshSync.flushSoon(app);
        return c;
    }

    /** Усе, що бачив телефон (перевірене наново, з поточними ключами контактів). */
    public List<Envelope.Checked> history() {
        List<Envelope.Checked> out = new ArrayList<>();
        for (MeshStore.Item it : store.all()) {
            Envelope.Checked c = uid.equals(it.env.from()) ? new Envelope.Checked(it.env, true, it.env.fromName())
                    : Envelope.check(it.env.json, peers);
            if (c != null) out.add(c);
        }
        return out;
    }

    MeshStore store() { return store; }

    public boolean isUploaded(String id) {
        MeshStore.Item it = store.get(id);
        return it != null && it.uploaded;
    }
}
