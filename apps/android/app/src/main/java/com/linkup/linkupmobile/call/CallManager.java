package com.linkup.linkupmobile.call;

import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;

import com.google.gson.JsonObject;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.utils.L;

import java.util.HashSet;
import java.util.Set;

/**
 * Стан дзвінка (як CallManager на десктопі): вихідний → дзвонить → з'єднання → розмова → кінець;
 * вхідний (з messages/sync → incomingCall) → прийняти / відхилити. Сигналізація — функція `calls`,
 * опитування poll (заодно «я ще тут»), медіа — {@link CallEngine}. Усе в головному потоці.
 */
public final class CallManager {

    public enum Phase { IDLE, OUTGOING, RINGING, INCOMING, CONNECTING, ACTIVE, ENDED }

    /** Співрозмовник. */
    public static final class Peer {
        public final String userId, chatId, name, avatar, aura;

        public Peer(String userId, String chatId, String name, String avatar, String aura) {
            this.userId = userId;
            this.chatId = chatId;
            this.name = name;
            this.avatar = avatar;
            this.aura = aura;
        }
    }

    public interface Ui {
        void onState();               // фаза, статус, мікрофон/камера змінились
        void onFinished(String reason); // дзвінок завершився (текст причини або null)
        void onRemoteVideo();         // з'явилась відеодоріжка співрозмовника
    }

    private static final long RING_TIMEOUT_MS = 45_000;
    private static final long CONNECT_TIMEOUT_MS = 25_000;
    private static final long RECONNECT_GRACE_MS = 12_000;

    private static CallManager instance;

    private final Context app;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Set<String> seenIncoming = new HashSet<>();

    private Ui ui;
    private CallEngine engine;
    private Peer peer;
    private String callId;
    private Phase phase = Phase.IDLE;
    private String status = "";
    private boolean outgoing, video, micOn = true, camOn, remoteMic = true, remoteCam, speaker, reconnecting;
    private long phaseSince, connectedAt;
    private int generation;
    private Runnable pollTask, reconnectTask;

    private CallManager(Context c) { app = c.getApplicationContext(); }

    public static synchronized CallManager get(Context c) {
        if (instance == null) instance = new CallManager(c);
        return instance;
    }

    // ── стан для UI ──
    public Phase phase() { return phase; }
    public String status() { return status; }
    public Peer peer() { return peer; }
    public boolean isVideo() { return video; }
    public boolean micOn() { return micOn; }
    public boolean camOn() { return camOn; }
    public boolean remoteMic() { return remoteMic; }
    public boolean remoteCam() { return remoteCam; }
    public boolean speakerOn() { return speaker; }
    public boolean reconnecting() { return reconnecting; }
    public long connectedAt() { return connectedAt; }
    public boolean outgoing() { return outgoing; }
    public CallEngine engine() { return engine; }
    public boolean busy() { return phase != Phase.IDLE && phase != Phase.ENDED; }

    public void setUi(Ui u) { ui = u; }

    // ═════════════ Вихідний ═════════════

    public void startCall(Peer p, boolean withVideo) {
        try {
            startCallUnsafe(p, withVideo);
        } catch (Throwable t) {
            reportFailure(t);
            finish(L.t("Не вдалося почати дзвінок"), false);
        }
    }

    /** Помилка дзвінка не валить застосунок: коротко показуємо причину й зберігаємо повний звіт. */
    static void reportFailure(Throwable t) {
        try {
            java.io.StringWriter sw = new java.io.StringWriter();
            t.printStackTrace(new java.io.PrintWriter(sw));
            android.content.Context c = com.linkup.linkupmobile.data.api.EdgeClient.context();
            if (c != null) {
                try (java.io.FileOutputStream out = new java.io.FileOutputStream(new java.io.File(c.getFilesDir(), "last_crash.txt"))) {
                    out.write(("Call failure\n" + sw).getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                android.widget.Toast.makeText(c, L.t("Помилка дзвінка") + ": " + t.getClass().getSimpleName()
                        + (t.getMessage() != null ? " — " + t.getMessage() : ""), android.widget.Toast.LENGTH_LONG).show();
            }
        } catch (Throwable ignored) { }
    }

    private void startCallUnsafe(Peer p, boolean withVideo) {
        if (busy()) return;
        reset();
        int gen = ++generation;
        peer = p;
        outgoing = true;
        video = withVideo;
        camOn = withVideo;
        speaker = withVideo;
        setPhase(Phase.OUTGOING, L.t("З'єднання…"));
        openScreen();
        audioMode(true);
        CallEngine e = newEngine(gen);
        CallApi.ice((ice, err) -> {
            if (gen != generation) return;
            e.createOffer(CallApi.iceList(ice), withVideo, (offer, oerr) -> {
                if (gen != generation) return;
                if (offer == null) { finish(L.t("Не вдалося почати дзвінок"), true); return; }
                camOn = e.isCamOn();
                CallApi.start(p.chatId, withVideo, offer, (res, serr) -> {
                    if (res == null) {
                        if (gen != generation) return;
                        finish(serr != null && serr.contains("PRIVACY_CALLS") ? L.t("Користувач не приймає дзвінки")
                                : serr != null && serr.contains("BLOCKED") ? L.t("Користувач недоступний") : L.t("Не вдалося почати дзвінок"), true);
                        return;
                    }
                    String id = EdgeClient.str(res, "callId");
                    if (gen != generation) { CallApi.end(id, "hangup"); return; }
                    callId = id;
                    if ("busy".equals(EdgeClient.str(res, "status"))) {
                        CallSounds.busy(app);
                        status = L.t("Лінія зайнята");
                        finish(L.t("Лінія зайнята"), false);
                    } else {
                        setPhase(Phase.RINGING, L.t("Дзвонимо…"));
                        CallSounds.ringback(app);
                        schedulePoll(gen, 900);
                    }
                });
            });
        });
    }

    // ═════════════ Вхідний ═════════════

    /** incomingCall з messages/sync (або null). */
    public void onIncomingPolled(JsonObject inc) {
        if (inc == null) return;
        String id = EdgeClient.str(inc, "callId");
        if (id == null || busy() || seenIncoming.contains(id)) return;
        seenIncoming.add(id);
        reset();
        int gen = ++generation;
        callId = id;
        outgoing = false;
        peer = new Peer(EdgeClient.str(inc, "callerId"), EdgeClient.str(inc, "chatId"), EdgeClient.str(inc, "callerName"),
                EdgeClient.str(inc, "callerAvatar"), EdgeClient.str(inc, "callerAura"));
        video = "video".equals(EdgeClient.str(inc, "kind"));
        camOn = false;
        speaker = video;
        setPhase(Phase.INCOMING, video ? L.t("Вхідний відеодзвінок") : L.t("Вхідний дзвінок"));
        CallSounds.ringIncoming(app);
        openScreen();
        // застосунок у фоні / закритий: Android не дає відкрити екран сам — повноекранне сповіщення дзвінка
        if (!foreground) IncomingNotif.show(app, this);
        schedulePoll(gen, 1500);
    }

    public void accept(boolean withVideo) {
        if (phase != Phase.INCOMING) return;
        int gen = generation;
        String id = callId;
        CallSounds.stop();
        camOn = withVideo;
        if (withVideo) speaker = true;
        setPhase(Phase.CONNECTING, L.t("З'єднання…"));
        audioMode(true);
        CallEngine e = newEngine(gen);
        CallApi.get(id, (info, err) -> {
            if (gen != generation) return;
            String offer = info != null ? EdgeClient.str(info, "offer") : null;
            if (info == null || !"ringing".equals(EdgeClient.str(info, "status")) || offer == null) {
                finish(L.t("Дзвінок пропущено"), false);
                return;
            }
            CallApi.ice((ice, ierr) -> {
                if (gen != generation) return;
                e.acceptOffer(CallApi.iceList(ice), offer, withVideo, (answer, aerr) -> {
                    if (gen != generation) return;
                    if (answer == null) { CallApi.end(id, "failed"); finish(L.t("Не вдалося з'єднатися"), true); return; }
                    camOn = e.isCamOn();
                    notifyUi();
                    CallApi.answer(id, answer, (res, rerr) -> {
                        if (gen != generation) return;
                        if (res == null || !"active".equals(EdgeClient.str(res, "status"))) finish(L.t("Дзвінок пропущено"), false);
                        else schedulePoll(gen, 1000);
                    });
                });
            });
        });
    }

    public void decline() {
        if (phase != Phase.INCOMING) return;
        CallApi.end(callId, "decline");
        finish(null, false);
    }

    public void hangup() {
        if (!busy()) return;
        if (phase == Phase.INCOMING) { decline(); return; }
        if (engine != null) engine.sendBye();
        CallApi.end(callId, "hangup");
        finish(phase == Phase.ACTIVE ? L.t("Дзвінок завершено") : L.t("Дзвінок скасовано"), true);
    }

    public void toggleMic() {
        micOn = !micOn;
        if (engine != null) engine.setMic(micOn);
        notifyUi();
    }

    public void toggleCam() {
        boolean want = !camOn;
        camOn = want;
        notifyUi();
        if (engine == null) return;
        int gen = generation;
        engine.setCam(want, (ok, err) -> {
            if (gen != generation) return;
            camOn = ok != null && ok;
            if (want && camOn && !speaker) setSpeaker(true);
            notifyUi();
        });
    }

    public void switchCamera() {
        if (engine != null) engine.switchCamera((ok, err) -> notifyUi());
    }

    // ── маски ──
    private String maskId = FaceMasks.NONE;
    private boolean maskUnavailable;

    public String maskId() { return maskId; }

    /** Розпізнавання облич ще не готове на цьому телефоні (модель завантажується через Google Play). */
    public boolean maskUnavailable() { return maskUnavailable; }

    public void setMask(String id) {
        maskId = id == null ? FaceMasks.NONE : id;
        if (engine != null) engine.setMask(FaceMasks.byId(maskId));
        notifyUi();
    }

    // ── фон ──
    private String backdropId = Backdrops.NONE;

    public String backdropId() { return backdropId; }

    public void setBackdrop(String id) {
        backdropId = id == null ? Backdrops.NONE : id;
        if (engine != null) engine.setBackdrop(Backdrops.byId(backdropId));
        notifyUi();
    }

    public void toggleSpeaker() { setSpeaker(!speaker); }

    private void setSpeaker(boolean on) {
        speaker = on;
        AudioManager am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
        if (am != null) am.setSpeakerphoneOn(on);
        notifyUi();
    }

    // ═════════════ Нутрощі ═════════════

    private void openScreen() {
        Intent i = new Intent(app, CallActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        app.startActivity(i);
    }

    private void audioMode(boolean call) {
        AudioManager am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        if (call) {
            am.setMode(AudioManager.MODE_IN_COMMUNICATION);
            am.setSpeakerphoneOn(speaker);
        } else {
            am.setSpeakerphoneOn(false);
            am.setMode(AudioManager.MODE_NORMAL);
        }
    }

    private CallEngine newEngine(int gen) {
        CallEngine e = new CallEngine(app, new CallEngine.Listener() {
            @Override public void onConnectionState(String state) { if (gen == generation) onConnection(state); }

            @Override public void onRemoteState(boolean mic, boolean cam) {
                if (gen != generation) return;
                remoteMic = mic;
                remoteCam = cam;
                notifyUi();
            }

            @Override public void onBye() { if (gen == generation) finish(L.t("Дзвінок завершено"), true); }

            @Override public void onRemoteVideoTrack() { if (gen == generation && ui != null) ui.onRemoteVideo(); }
        });
        e.setMaskUnavailableListener(() -> {
            if (gen != generation) return;
            maskUnavailable = true;
            notifyUi();
        });
        e.setMask(FaceMasks.byId(maskId));
        e.setBackdrop(Backdrops.byId(backdropId));
        engine = e;
        return e;
    }

    private void onConnection(String state) {
        if (phase == Phase.ENDED || phase == Phase.IDLE) return;
        switch (state) {
            case "connected":
                cancel(reconnectTask);
                reconnecting = false;
                if (phase != Phase.ACTIVE) {
                    CallSounds.stop();
                    CallSounds.connected(app);
                    if (connectedAt == 0) connectedAt = System.currentTimeMillis();
                    setPhase(Phase.ACTIVE, "");
                    schedulePoll(generation, 3000);
                } else notifyUi();
                break;
            case "disconnected":
                if (phase != Phase.ACTIVE) return;
                reconnecting = true;
                notifyUi();
                int gen = generation;
                cancel(reconnectTask);
                reconnectTask = () -> { if (gen == generation && reconnecting) lost(); };
                h.postDelayed(reconnectTask, RECONNECT_GRACE_MS);
                break;
            case "failed":
                lost();
                break;
        }
    }

    private void lost() {
        CallApi.end(callId, "failed");
        finish(L.t("З'єднання втрачено"), true);
    }

    private void schedulePoll(int gen, long period) {
        cancel(pollTask);
        pollTask = new Runnable() {
            @Override
            public void run() {
                if (gen != generation) return;
                pollOnce(gen);
                h.postDelayed(this, period);
            }
        };
        h.postDelayed(pollTask, period);
    }

    private void pollOnce(int gen) {
        String id = callId;
        if (id == null) return;
        CallApi.poll(id, (res, err) -> {
            if (gen != generation || res == null) return;
            String st = EdgeClient.str(res, "status");
            String answer = EdgeClient.str(res, "answer");
            if (phase == Phase.RINGING) {
                if ("active".equals(st) && answer != null) {
                    CallSounds.stop();
                    setPhase(Phase.CONNECTING, L.t("З'єднання…"));
                    schedulePoll(gen, 1000);
                    if (engine != null) engine.applyAnswer(answer, (ok, e) -> {
                        if (gen == generation && (ok == null || !ok)) lost();
                    });
                    return;
                }
                if ("ringing".equals(st)) {
                    if (System.currentTimeMillis() - phaseSince > RING_TIMEOUT_MS) {
                        CallApi.end(id, "timeout");
                        finish(L.t("Немає відповіді"), true);
                    }
                    return;
                }
                finish("declined".equals(st) ? L.t("Дзвінок відхилено") : "busy".equals(st) ? L.t("Лінія зайнята") : L.t("Немає відповіді"), true);
                return;
            }
            if (phase == Phase.INCOMING) {
                if (!"ringing".equals(st)) finish(null, false);
                return;
            }
            if (phase == Phase.CONNECTING || phase == Phase.ACTIVE) {
                if (st != null && !"active".equals(st) && !"ringing".equals(st)) {
                    finish(L.t("Дзвінок завершено"), true);
                    return;
                }
                if (phase == Phase.CONNECTING && System.currentTimeMillis() - phaseSince > CONNECT_TIMEOUT_MS) lost();
            }
        });
    }

    private void finish(String reason, boolean sound) {
        IncomingNotif.cancel(app);
        if (phase == Phase.IDLE || phase == Phase.ENDED) return;
        generation++;
        cancel(pollTask);
        cancel(reconnectTask);
        CallSounds.stop();
        if (sound) CallSounds.ended(app);
        CallEngine e = engine;
        engine = null;
        if (e != null) h.postDelayed(e::close, 250); // дати «bye» піти
        audioMode(false);
        phase = Phase.ENDED;
        status = reason != null ? reason : "";
        if (ui != null) ui.onFinished(reason);
        CallService.sync(app); // дзвінка вже немає — прибрати сповіщення й плашку
    }

    /** Повернення в спокій (екран дзвінка закрився). */
    public void reset() {
        IncomingNotif.cancel(app);
        cancel(pollTask);
        cancel(reconnectTask);
        CallEngine e = engine;
        engine = null;
        if (e != null) e.close();
        callId = null;
        phase = Phase.IDLE;
        status = "";
        micOn = true;
        camOn = false;
        remoteMic = true;
        remoteCam = false;
        reconnecting = false;
        connectedAt = 0;
        maskId = FaceMasks.NONE; // кожен дзвінок — без маски й без фону, поки сам не обереш
        backdropId = Backdrops.NONE;
        maskUnavailable = false;
        CallService.sync(app);
    }

    private void setPhase(Phase p, String st) {
        if (p != Phase.INCOMING) IncomingNotif.cancel(app);
        phase = p;
        status = st;
        phaseSince = System.currentTimeMillis();
        notifyUi();
    }

    private void notifyUi() {
        if (ui != null) ui.onState();
        CallService.sync(app); // сповіщення й плашка «Повернутися до дзвінка»
    }

    private void cancel(Runnable r) { if (r != null) h.removeCallbacks(r); }

    // ═════════════ Сторож вхідних (поки застосунок відкритий) ═════════════

    private boolean watching;
    private final Runnable watch = new Runnable() {
        @Override
        public void run() {
            if (!watching) return;
            boolean legacy = com.linkup.linkupmobile.data.repository.LiveSync.legacyMode();
            if (!busy() && EdgeClient.hasSession() && System.currentTimeMillis() - lastSync > (legacy ? 4000 : 25_000)) {
                if (!legacy) com.linkup.linkupmobile.data.repository.LiveSync.kick(); // пульс несе incomingCall
                else EdgeClient.action(EdgeClient.FN_MESSAGES, "sync", new EdgeClient.ResultCallback() {
                    @Override public void onSuccess(@androidx.annotation.NonNull JsonObject r) { onSync(r); }
                    @Override public void onError(int s, @androidx.annotation.NonNull String e) { }
                });
            }
            h.postDelayed(this, 5000);
        }
    };
    private long lastSync;

    /** Будь-яка відповідь messages/sync (і від головного, і від чату): перевіряємо вхідний дзвінок. */
    public void onSync(JsonObject r) {
        lastSync = System.currentTimeMillis();
        JsonObject inc = r != null ? EdgeClient.obj(r, "incomingCall") : null;
        if (inc != null) onIncomingPolled(inc);
    }

    public void startWatching() {
        if (watching) return;
        watching = true;
        h.postDelayed(watch, 1500);
    }

    public void stopWatching() {
        watching = false;
        h.removeCallbacks(watch);
    }

    /** Відповідь messages/sync з будь-якого місця застосунку (якщо менеджер уже створений). */
    public static void handleSync(JsonObject r) {
        CallManager m = instance;
        if (m != null) m.onSync(r);
    }

    /** Чи є на екрані хоч одне вікно застосунку. */
    static volatile boolean foreground;

    /** Сторож вхідних працює, поки на екрані є хоч одне вікно застосунку. */
    public static void install(android.app.Application app) {
        CallManager m = get(app);
        app.registerActivityLifecycleCallbacks(new android.app.Application.ActivityLifecycleCallbacks() {
            private int started;
            @Override public void onActivityStarted(@androidx.annotation.NonNull android.app.Activity a) {
                foreground = true;
                if (started++ == 0) m.startWatching();
            }
            @Override public void onActivityStopped(@androidx.annotation.NonNull android.app.Activity a) {
                if (--started <= 0) { started = 0; foreground = false; m.stopWatching(); }
            }
            @Override public void onActivityCreated(@androidx.annotation.NonNull android.app.Activity a, android.os.Bundle b) { }
            @Override public void onActivityResumed(@androidx.annotation.NonNull android.app.Activity a) { CallService.CallPill.onResumed(a); }
            @Override public void onActivityPaused(@androidx.annotation.NonNull android.app.Activity a) { CallService.CallPill.onPaused(a); }
            @Override public void onActivitySaveInstanceState(@androidx.annotation.NonNull android.app.Activity a, @androidx.annotation.NonNull android.os.Bundle b) { }
            @Override public void onActivityDestroyed(@androidx.annotation.NonNull android.app.Activity a) { }
        });
    }
}
