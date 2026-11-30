package edu.linkup.call;

import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.LongProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleLongProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Стан дзвінка і його життєвий цикл (лише 1:1, один дзвінок одночасно).
 *
 * Сигналізація — Edge Function `calls`: SDP передається цілим, тож вистачає простого опитування
 * лише під час дзвінка. Про вхідні дзвінки клієнт дізнається з уже наявного опитування непрочитаних
 * (messages/unread → incomingCall), без додаткових запитів у спокої.
 *
 * Усі властивості змінюються лише в потоці JavaFX — UI просто підписується на них.
 */
public final class CallManager {

    public enum Phase { IDLE, OUTGOING, RINGING, INCOMING, CONNECTING, ACTIVE, ENDED }

    /** Співрозмовник. */
    public record Peer(String userId, String chatId, String name, String email, String avatarUrl, String aura) {}

    /** Те, що показує дзвінок на екрані (реалізує CallOverlay). */
    public interface Ui {
        void showCall();
        void showIncoming();
        void hideIncoming();
        /** Дзвінок завершився; reasonKey — ключ перекладу з причиною (або null). */
        void closeCall(String reasonKey);
        void toast(String text);
    }

    private static final CallManager INSTANCE = new CallManager();
    public static CallManager get() { return INSTANCE; }

    private static final long RING_TIMEOUT_MS = 45_000;
    private static final long CONNECT_TIMEOUT_MS = 25_000;
    private static final long RECONNECT_GRACE_MS = 12_000;

    // ── стан для UI ──
    public final ObjectProperty<Phase> phase = new SimpleObjectProperty<>(Phase.IDLE);
    /** Ключ перекладу для рядка стану (дзвінок / з'єднання / …). */
    public final StringProperty statusKey = new SimpleStringProperty("");
    public final BooleanProperty video = new SimpleBooleanProperty(false);
    public final BooleanProperty micOn = new SimpleBooleanProperty(true);
    public final BooleanProperty camOn = new SimpleBooleanProperty(false);
    public final BooleanProperty remoteMic = new SimpleBooleanProperty(true);
    public final BooleanProperty remoteCam = new SimpleBooleanProperty(false);
    public final BooleanProperty reconnecting = new SimpleBooleanProperty(false);
    /** Коли з'єдналися (System.currentTimeMillis) — для таймера; 0, поки не з'єдналися. */
    public final LongProperty connectedAt = new SimpleLongProperty(0);

    private final VideoView localView = new VideoView();
    private final VideoView remoteView = new VideoView();

    private Ui ui;
    private Peer peer;
    private volatile String callId;
    private boolean outgoing;
    private volatile CallEngine engine;
    /** Покоління дзвінка: відповіді, що запізнилися від попереднього дзвінка, ігноруються. */
    private volatile int generation = 0;
    private long phaseSince;
    private final Set<String> seenIncoming = new HashSet<>();

    private final ScheduledExecutorService sched = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "linkup-call-signal");
        t.setDaemon(true);
        return t;
    });
    private ScheduledFuture<?> pollTask, reconnectTask;

    private CallManager() {
        localView.setMirrored(true);
    }

    public void setUi(Ui ui) { this.ui = ui; }
    public Peer peer() { return peer; }
    public boolean isOutgoing() { return outgoing; }
    public VideoView localView() { return localView; }
    public VideoView remoteView() { return remoteView; }
    public boolean busy() { return phase.get() != Phase.IDLE; }

    public double localLevel() { CallEngine e = engine; return e != null ? e.localLevel() : 0; }
    public double remoteLevel() { CallEngine e = engine; return e != null ? e.remoteLevel() : 0; }

    // ───────────────────────── вихідний ─────────────────────────

    /** Почати дзвінок (з потоку JavaFX). */
    public void startCall(Peer p, boolean withVideo) {
        if (busy()) {
            if (ui != null) ui.toast(tr("call.err.already", "Ви вже в дзвінку"));
            return;
        }
        String problem = CallEngine.probe();
        if (problem != null) {
            System.err.println("[call] WebRTC unavailable: " + problem);
            if (ui != null) ui.toast(tr("call.err.unavailable", "Дзвінки недоступні на цьому пристрої"));
            return;
        }
        reset();
        int gen = ++generation;
        peer = p;
        outgoing = true;
        video.set(withVideo);
        camOn.set(withVideo);
        setPhase(Phase.OUTGOING, "call.status.connecting");
        if (ui != null) ui.showCall();

        CallEngine e = newEngine(gen);
        sched.execute(() -> {
            String id = null;
            try {
                List<Map<String, Object>> ice = CallApi.iceServers();
                if (gen != generation) return;
                String offer = e.createOffer(ice, withVideo).get(20, TimeUnit.SECONDS);
                boolean cam = e.isCamOn();
                if (gen != generation) return;
                Map<String, Object> res = CallApi.start(p.chatId(), withVideo, offer);
                id = CallApi.str(res, "callId");
                String status = CallApi.str(res, "status");
                if (gen != generation) {
                    if (id != null) CallApi.end(id, "hangup");
                    return;
                }
                callId = id;
                final String st = status;
                Platform.runLater(() -> {
                    if (gen != generation) return;
                    camOn.set(cam);
                    if ("busy".equals(st)) {
                        CallSounds.busy();
                        statusKey.set("call.status.busy");
                        finish("call.end.busy", false);
                    } else {
                        setPhase(Phase.RINGING, "call.status.ringing");
                        CallSounds.ringback();
                        schedulePoll(gen, 900);
                    }
                });
            } catch (Exception ex) {
                String msg = String.valueOf(ex.getMessage());
                System.err.println("[call:start] " + msg);
                String key = msg.contains("BLOCKED") ? "call.err.blocked" : "call.err.failed";
                if (id != null) CallApi.end(id, "failed");
                Platform.runLater(() -> { if (gen == generation) finish(key, true); });
            }
        });
    }

    // ───────────────────────── вхідний ─────────────────────────

    /** Дані з messages/unread (будь-який потік). null — нікому не дзвонять. */
    public void onIncomingPolled(Map<String, Object> inc) {
        if (inc == null) return;
        String id = CallApi.str(inc, "callId");
        if (id == null) return;
        if (CallEngine.probe() != null) return;   // без WebRTC прийняти все одно не зможемо (перевірка — не в потоці UI)
        Platform.runLater(() -> {
            if (busy() || seenIncoming.contains(id)) return;
            seenIncoming.add(id);
            reset();
            int gen = ++generation;
            callId = id;
            outgoing = false;
            peer = new Peer(CallApi.str(inc, "callerId"), CallApi.str(inc, "chatId"), CallApi.str(inc, "callerName"),
                    CallApi.str(inc, "callerEmail"), CallApi.str(inc, "callerAvatar"), CallApi.str(inc, "callerAura"));
            boolean v = "video".equals(CallApi.str(inc, "kind"));
            video.set(v);
            camOn.set(false);
            setPhase(Phase.INCOMING, v ? "call.status.incoming_video" : "call.status.incoming");
            // Режим фокусу: дзвінок від чату не з винятків — беззвучно (вікно дзвінка все одно з'являється)
            if (!edu.linkup.utils.FocusMode.blocks(peer.chatId())) CallSounds.ringIncoming();
            if (ui != null) ui.showIncoming();
            schedulePoll(gen, 1500);
        });
    }

    /** Відповісти (з потоку JavaFX). withVideo — одразу з камерою. */
    public void accept(boolean withVideo) {
        if (phase.get() != Phase.INCOMING) return;
        int gen = generation;
        String id = callId;
        CallSounds.stop();
        camOn.set(withVideo);
        setPhase(Phase.CONNECTING, "call.status.connecting");
        if (ui != null) {
            ui.hideIncoming();
            ui.showCall();
        }
        CallEngine e = newEngine(gen);
        sched.execute(() -> {
            try {
                Map<String, Object> info = CallApi.get(id);
                String offer = CallApi.str(info, "offer");
                if (!"ringing".equals(CallApi.str(info, "status")) || offer == null) {
                    Platform.runLater(() -> { if (gen == generation) finish("call.end.missed", false); });
                    return;
                }
                List<Map<String, Object>> ice = CallApi.iceServers();
                String answer = e.acceptOffer(ice, offer, withVideo).get(20, TimeUnit.SECONDS);
                boolean cam = e.isCamOn();
                if (gen != generation) return;
                String st = CallApi.str(CallApi.answer(id, answer), "status");
                Platform.runLater(() -> {
                    if (gen != generation) return;
                    camOn.set(cam);
                    if (!"active".equals(st)) finish("call.end.missed", false);
                });
            } catch (Exception ex) {
                System.err.println("[call:accept] " + ex.getMessage());
                CallApi.end(id, "failed");
                Platform.runLater(() -> { if (gen == generation) finish("call.err.failed", true); });
            }
        });
    }

    /** Відхилити вхідний. */
    public void decline() {
        if (phase.get() != Phase.INCOMING) return;
        String id = callId;
        sched.execute(() -> CallApi.end(id, "decline"));
        finish(null, false);
    }

    /** Покласти слухавку (будь-яка фаза). */
    public void hangup() {
        if (!busy() || phase.get() == Phase.ENDED) return;
        if (phase.get() == Phase.INCOMING) { decline(); return; }
        String id = callId;
        CallEngine e = engine;
        if (e != null) e.sendBye();
        if (id != null) sched.execute(() -> CallApi.end(id, "hangup"));
        finish(phase.get() == Phase.ACTIVE ? "call.end.ended" : "call.end.canceled", true);
    }

    public void toggleMic() {
        boolean on = !micOn.get();
        micOn.set(on);
        CallEngine e = engine;
        if (e != null) e.setMic(on);
    }

    public void toggleCam() {
        boolean want = !camOn.get();
        CallEngine e = engine;
        camOn.set(want);
        if (e == null) return;
        int gen = generation;
        e.setCam(want).whenComplete((ok, err) -> Platform.runLater(() -> {
            if (gen != generation) return;
            boolean real = ok != null && ok;
            camOn.set(real);
            if (want && !real && ui != null) ui.toast(tr("call.err.camera", "Камера недоступна"));
        }));
    }

    /** Обрати камеру (і запам'ятати вибір). Посеред дзвінка — перемикає без перерви з'єднання. */
    public void switchCamera(dev.onvoid.webrtc.media.video.VideoDevice device) {
        CallEngine e = engine;
        if (e == null) {
            CallEngine.setPreferredCameraId(device.getDescriptor());
            return;
        }
        int gen = generation;
        e.switchCamera(device).whenComplete((ok, err) -> Platform.runLater(() -> {
            if (gen != generation) return;
            if ((ok == null || !ok) && ui != null) ui.toast(tr("call.err.camera", "Камера недоступна"));
        }));
    }

    /** Камера, що використовується зараз (або буде використана). */
    public String currentCameraId() {
        CallEngine e = engine;
        String id = e != null ? e.currentCameraId() : null;
        return id != null ? id : CallEngine.preferredCameraId();
    }

    /** Закриття програми: коректно завершити дзвінок (блокує до 3 с). */
    public void shutdown() {
        String id = callId;
        Phase p = phase.get();
        CallEngine e = engine;
        if (e != null) { e.sendBye(); e.close(); }
        if (id != null && p != Phase.IDLE && p != Phase.ENDED) {
            Thread t = new Thread(() -> CallApi.end(id, p == Phase.INCOMING ? "decline" : "hangup"));
            t.start();
            try { t.join(3000); } catch (InterruptedException ignored) {}
        }
        CallSounds.stop();
    }

    /** Викликає UI, коли анімація завершення відіграла. */
    public void reset() {
        cancel(pollTask);
        cancel(reconnectTask);
        CallEngine e = engine;
        engine = null;
        if (e != null) e.close();
        callId = null;
        phase.set(Phase.IDLE);
        statusKey.set("");
        micOn.set(true);
        camOn.set(false);
        remoteMic.set(true);
        remoteCam.set(false);
        reconnecting.set(false);
        connectedAt.set(0);
        localView.clear();
        remoteView.clear();
    }

    // ───────────────────────── нутрощі ─────────────────────────

    private CallEngine newEngine(int gen) {
        CallEngine e = new CallEngine(new CallEngine.Listener() {
            @Override
            public void onConnectionState(String state) {
                Platform.runLater(() -> { if (gen == generation) onConnection(state); });
            }

            @Override
            public void onRemoteState(boolean mic, boolean cam) {
                Platform.runLater(() -> {
                    if (gen != generation) return;
                    remoteMic.set(mic);
                    remoteCam.set(cam);
                    if (!cam) remoteView.clear();
                });
            }

            @Override
            public void onBye() {
                Platform.runLater(() -> {
                    if (gen != generation) return;
                    finish("call.end.ended", true);
                });
            }
        });
        e.setLocalView(localView);
        e.setRemoteView(remoteView);
        engine = e;
        return e;
    }

    private void onConnection(String state) {
        Phase p = phase.get();
        if (p == Phase.ENDED || p == Phase.IDLE) return;
        switch (state) {
            case "connected" -> {
                cancel(reconnectTask);
                reconnecting.set(false);
                if (p != Phase.ACTIVE) {
                    CallSounds.stop();
                    CallSounds.connected();
                    if (connectedAt.get() == 0) connectedAt.set(System.currentTimeMillis());
                    setPhase(Phase.ACTIVE, "");
                    schedulePoll(generation, 3000);
                }
            }
            case "disconnected" -> {
                if (p != Phase.ACTIVE) return;
                reconnecting.set(true);
                int gen = generation;
                cancel(reconnectTask);
                reconnectTask = sched.schedule(() -> Platform.runLater(() -> {
                    if (gen == generation && reconnecting.get()) lost();
                }), RECONNECT_GRACE_MS, TimeUnit.MILLISECONDS);
            }
            case "failed" -> lost();
            default -> {}
        }
    }

    private void lost() {
        String id = callId;
        if (id != null) sched.execute(() -> CallApi.end(id, "failed"));
        finish("call.end.lost", true);
    }

    private void schedulePoll(int gen, long periodMs) {
        cancel(pollTask);
        pollTask = sched.scheduleWithFixedDelay(() -> pollOnce(gen), periodMs, periodMs, TimeUnit.MILLISECONDS);
    }

    private void pollOnce(int gen) {
        String id = callId;
        if (gen != generation || id == null) return;
        Map<String, Object> res;
        try {
            res = CallApi.poll(id);
        } catch (Exception e) {
            return; // мережа — спробуємо на наступному колі
        }
        String status = CallApi.str(res, "status");
        String answer = CallApi.str(res, "answer");
        Phase p = phase.get();

        if (p == Phase.RINGING) {
            if ("active".equals(status) && answer != null) {
                CallEngine e = engine;
                Platform.runLater(() -> {
                    if (gen != generation || phase.get() != Phase.RINGING) return;
                    CallSounds.stop();
                    setPhase(Phase.CONNECTING, "call.status.connecting");
                    schedulePoll(gen, 1000);
                });
                if (e != null) {
                    try {
                        e.applyAnswer(answer).get(10, TimeUnit.SECONDS);
                    } catch (Exception ex) {
                        System.err.println("[call:answer] " + ex.getMessage());
                        Platform.runLater(() -> { if (gen == generation) lost(); });
                    }
                }
                return;
            }
            if ("ringing".equals(status)) {
                if (System.currentTimeMillis() - phaseSince > RING_TIMEOUT_MS) {
                    CallApi.end(id, "timeout");
                    Platform.runLater(() -> { if (gen == generation) finish("call.end.no_answer", true); });
                }
                return;
            }
            String key = "declined".equals(status) ? "call.end.declined" : "busy".equals(status) ? "call.end.busy" : "call.end.no_answer";
            Platform.runLater(() -> { if (gen == generation) finish(key, true); });
            return;
        }

        if (p == Phase.INCOMING) {
            if (!"ringing".equals(status)) Platform.runLater(() -> { if (gen == generation) finish(null, false); });
            return;
        }

        if (p == Phase.CONNECTING || p == Phase.ACTIVE) {
            if (status != null && !"active".equals(status) && !"ringing".equals(status)) {
                Platform.runLater(() -> { if (gen == generation) finish("call.end.ended", true); });
                return;
            }
            if (p == Phase.CONNECTING && System.currentTimeMillis() - phaseSince > CONNECT_TIMEOUT_MS) {
                Platform.runLater(() -> { if (gen == generation && phase.get() == Phase.CONNECTING) lost(); });
            }
        }
    }

    /** Завершити локально: прибрати звуки/опитування, закрити з'єднання, сказати UI. */
    private void finish(String reasonKey, boolean sound) {
        Phase p = phase.get();
        if (p == Phase.IDLE || p == Phase.ENDED) return;
        boolean wasIncoming = p == Phase.INCOMING;
        generation++;
        cancel(pollTask);
        cancel(reconnectTask);
        CallSounds.stop();
        if (sound) CallSounds.ended();
        CallEngine e = engine;
        engine = null;
        if (e != null) sched.schedule(e::close, 250, TimeUnit.MILLISECONDS); // дати «bye» піти
        phase.set(Phase.ENDED);
        if (reasonKey != null) statusKey.set(reasonKey);
        if (ui != null) {
            if (wasIncoming) {
                ui.hideIncoming();
                reset();
            } else {
                ui.closeCall(reasonKey);
            }
        } else {
            reset();
        }
    }

    private void setPhase(Phase p, String key) {
        phaseSince = System.currentTimeMillis();
        phase.set(p);
        statusKey.set(key);
    }

    private static void cancel(ScheduledFuture<?> f) {
        if (f != null) f.cancel(false);
    }

    static String tr(String key, String fallback) {
        try {
            String v = edu.linkup.utils.LanguageManager.getInstance().getString(key);
            return (v == null || v.isBlank() || v.equals(key)) ? fallback : v;
        } catch (Exception e) {
            return fallback;
        }
    }
}
