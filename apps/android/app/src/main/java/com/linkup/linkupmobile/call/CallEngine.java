package com.linkup.linkupmobile.call;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.webrtc.AudioSource;
import org.webrtc.AudioTrack;
import org.webrtc.Camera1Enumerator;
import org.webrtc.Camera2Enumerator;
import org.webrtc.CameraEnumerator;
import org.webrtc.CameraVideoCapturer;
import org.webrtc.DataChannel;
import org.webrtc.DefaultVideoDecoderFactory;
import org.webrtc.DefaultVideoEncoderFactory;
import org.webrtc.EglBase;
import org.webrtc.IceCandidate;
import org.webrtc.MediaConstraints;
import org.webrtc.MediaStream;
import org.webrtc.MediaStreamTrack;
import org.webrtc.PeerConnection;
import org.webrtc.PeerConnectionFactory;
import org.webrtc.RtpReceiver;
import org.webrtc.RtpTransceiver;
import org.webrtc.SdpObserver;
import org.webrtc.SessionDescription;
import org.webrtc.SurfaceTextureHelper;
import org.webrtc.VideoSink;
import org.webrtc.VideoSource;
import org.webrtc.VideoTrack;
import org.webrtc.audio.JavaAudioDeviceModule;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * WebRTC-з'єднання одного дзвінка — сумісне з десктопним CallEngine:
 * повний SDP без trickle ICE (чекаємо збір кандидатів), аудіо-трек "mic", відео-трек "cam" (вимкнений,
 * поки камера не ввімкнена; без камери — лише прийом), службовий канал "ctl" (negotiated, id 0)
 * з повідомленнями {"mic":bool,"cam":bool} і {"bye":true}.
 * Усі операції — в одному фоновому потоці; слухач викликається в головному.
 */
public final class CallEngine {

    public interface Listener {
        void onConnectionState(String state);      // connected | disconnected | failed
        void onRemoteState(boolean mic, boolean cam);
        void onBye();
        void onRemoteVideoTrack();
    }

    public interface Result<T> { void done(T value, String error); }

    private static final long GATHER_TIMEOUT_MS = 3500;
    private static EglBase egl;
    private static boolean initialized;

    private final Context app;
    private final Listener listener;
    private final ExecutorService rtc = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private PeerConnectionFactory factory;
    private JavaAudioDeviceModule adm;
    private PeerConnection pc;
    private AudioSource audioSource;
    private AudioTrack audioTrack;
    private VideoSource videoSource;
    private VideoTrack videoTrack, remoteVideo;
    private CameraVideoCapturer capturer;
    private SurfaceTextureHelper textureHelper;
    private DataChannel ctl;
    private boolean frontCamera = true;
    private volatile boolean micOn = true, camOn = false, capturing = false, closed = false;
    private volatile CountDownLatch gathered = new CountDownLatch(1);
    private VideoSink localSink, remoteSink;
    private MaskProcessor masks;
    private volatile FaceMasks.Mask pendingMask;
    private volatile Backdrops.Backdrop pendingBg;
    private volatile Runnable maskListener;

    public CallEngine(Context c, Listener l) {
        app = c.getApplicationContext();
        listener = l;
    }

    /** Спільний EGL-контекст для рендерерів відео. */
    public static synchronized EglBase egl() {
        if (egl == null) egl = EglBase.create();
        return egl;
    }

    private static synchronized void init(Context c) {
        if (initialized) return;
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(c)
                .createInitializationOptions());
        initialized = true;
    }

    public boolean isMicOn() { return micOn; }
    public boolean isCamOn() { return camOn; }
    public boolean isFrontCamera() { return frontCamera; }

    public void setLocalSink(VideoSink s) {
        rtc.execute(() -> {
            if (videoTrack != null && localSink != null) videoTrack.removeSink(localSink);
            localSink = s;
            if (videoTrack != null && s != null) videoTrack.addSink(s);
        });
    }

    public void setRemoteSink(VideoSink s) {
        rtc.execute(() -> {
            if (remoteVideo != null && remoteSink != null) remoteVideo.removeSink(remoteSink);
            remoteSink = s;
            if (remoteVideo != null && s != null) remoteVideo.addSink(s);
        });
    }

    // ═════════════ Переговори ═════════════

    /** Той, хто дзвонить: повний SDP-offer. */
    public void createOffer(JsonArray ice, boolean withVideo, Result<String> r) {
        rtc.execute(() -> {
            try {
                setup(ice, withVideo);
                SessionDescription offer = createSdp(true);
                setSdp(true, offer);
                post(r, gatheredSdp(), null);
            } catch (Throwable t) {
                post(r, null, String.valueOf(t.getMessage()));
            }
        });
    }

    /** Той, кому дзвонять: приймає offer, повертає повний SDP-answer. */
    public void acceptOffer(JsonArray ice, String offerSdp, boolean withVideo, Result<String> r) {
        rtc.execute(() -> {
            try {
                setup(ice, withVideo);
                setSdp(false, new SessionDescription(SessionDescription.Type.OFFER, offerSdp));
                SessionDescription answer = createSdp(false);
                setSdp(true, answer);
                post(r, gatheredSdp(), null);
            } catch (Throwable t) {
                post(r, null, String.valueOf(t.getMessage()));
            }
        });
    }

    /** Той, хто дзвонить: застосувати відповідь. */
    public void applyAnswer(String answerSdp, Result<Boolean> r) {
        rtc.execute(() -> {
            try {
                if (pc == null) throw new IllegalStateException("closed");
                setSdp(false, new SessionDescription(SessionDescription.Type.ANSWER, answerSdp));
                post(r, true, null);
            } catch (Throwable t) {
                post(r, false, String.valueOf(t.getMessage()));
            }
        });
    }

    // ═════════════ Керування ═════════════

    public void setMic(boolean on) {
        micOn = on;
        rtc.execute(() -> {
            if (audioTrack != null) audioTrack.setEnabled(on);
            sendState();
        });
    }

    /** Увімкнути/вимкнути камеру; результат — чи камера справді працює. */
    public void setCam(boolean on, Result<Boolean> r) {
        rtc.execute(() -> {
            boolean ok = false;
            if (!closed && videoTrack != null && capturer != null) {
                try {
                    if (on && !capturing) {
                        capturer.startCapture(1280, 720, 30);
                        capturing = true;
                    } else if (!on && capturing) {
                        capturer.stopCapture();
                        capturing = false;
                    }
                    videoTrack.setEnabled(on);
                    ok = on;
                } catch (Throwable t) {
                    ok = false;
                }
            }
            camOn = ok;
            sendState();
            if (r != null) post(r, ok, null);
        });
    }

    /** Фронтальна ↔ основна камера без розриву з'єднання. */
    public void switchCamera(Result<Boolean> r) {
        rtc.execute(() -> {
            if (capturer == null) { post(r, false, null); return; }
            capturer.switchCamera(new CameraVideoCapturer.CameraSwitchHandler() {
                public void onCameraSwitchDone(boolean isFront) { frontCamera = isFront; post(r, true, null); }
                public void onCameraSwitchError(String e) { post(r, false, e); }
            });
        });
    }

    /** Маска на своєму відео (null — без маски). Діє і для співрозмовника, і для свого віконця. */
    public void setMask(FaceMasks.Mask m) {
        pendingMask = m;
        rtc.execute(() -> { if (masks != null) masks.setMask(m); });
    }

    /** Фон позаду людини (null — звичайний). */
    public void setBackdrop(Backdrops.Backdrop b) {
        pendingBg = b;
        rtc.execute(() -> { if (masks != null) masks.setBackdrop(b); });
    }

    /** Викликається (у головному потоці), якщо розпізнавання облич ще недоступне — модель завантажується. */
    public void setMaskUnavailableListener(Runnable r) { maskListener = r; }

    public void setSpeakerMute(boolean muted) {
        rtc.execute(() -> { if (adm != null) adm.setSpeakerMute(muted); });
    }

    /** Повідомити співрозмовника, що кладемо слухавку. */
    public void sendBye() {
        rtc.execute(() -> send("{\"bye\":true}"));
    }

    public void close() {
        if (closed) return;
        closed = true;
        rtc.execute(this::teardown);
        rtc.shutdown();
    }

    // ═════════════ Нутрощі ═════════════

    private void setup(JsonArray ice, boolean withVideo) {
        if (pc != null) throw new IllegalStateException("already set up");
        init(app);
        EglBase.Context ctx = egl().getEglBaseContext();
        adm = JavaAudioDeviceModule.builder(app)
                .setUseHardwareAcousticEchoCanceler(true)
                .setUseHardwareNoiseSuppressor(true)
                .createAudioDeviceModule();
        factory = PeerConnectionFactory.builder()
                .setAudioDeviceModule(adm)
                .setVideoEncoderFactory(new DefaultVideoEncoderFactory(ctx, true, true))
                .setVideoDecoderFactory(new DefaultVideoDecoderFactory(ctx))
                .createPeerConnectionFactory();

        List<PeerConnection.IceServer> servers = new ArrayList<>();
        if (ice != null) for (JsonElement e : ice) {
            if (!e.isJsonObject()) continue;
            JsonObject s = e.getAsJsonObject();
            List<String> urls = new ArrayList<>();
            JsonElement u = s.get("urls");
            if (u != null && u.isJsonArray()) for (JsonElement x : u.getAsJsonArray()) urls.add(x.getAsString());
            else if (u != null && u.isJsonPrimitive()) urls.add(u.getAsString());
            if (urls.isEmpty()) continue;
            PeerConnection.IceServer.Builder b = PeerConnection.IceServer.builder(urls);
            if (s.has("username") && !s.get("username").isJsonNull()) b.setUsername(s.get("username").getAsString());
            if (s.has("credential") && !s.get("credential").isJsonNull()) b.setPassword(s.get("credential").getAsString());
            servers.add(b.createIceServer());
        }
        if (servers.isEmpty()) {
            servers.add(PeerConnection.IceServer.builder(java.util.Arrays.asList(
                    "stun:stun.cloudflare.com:3478", "stun:stun.l.google.com:19302")).createIceServer());
        }
        PeerConnection.RTCConfiguration cfg = new PeerConnection.RTCConfiguration(servers);
        cfg.sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN;
        cfg.bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE;
        cfg.rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE;
        cfg.continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_ONCE;
        gathered = new CountDownLatch(1);
        pc = factory.createPeerConnection(cfg, new Observer());
        if (pc == null) throw new IllegalStateException("peer connection");

        // Мікрофон: відлуння, шум і автопідсилення
        MediaConstraints ac = new MediaConstraints();
        ac.mandatory.add(new MediaConstraints.KeyValuePair("googEchoCancellation", "true"));
        ac.mandatory.add(new MediaConstraints.KeyValuePair("googNoiseSuppression", "true"));
        ac.mandatory.add(new MediaConstraints.KeyValuePair("googAutoGainControl", "true"));
        ac.mandatory.add(new MediaConstraints.KeyValuePair("googHighpassFilter", "true"));
        audioSource = factory.createAudioSource(ac);
        audioTrack = factory.createAudioTrack("mic", audioSource);
        audioTrack.setEnabled(micOn);
        pc.addTrack(audioTrack, Collections.singletonList("linkup"));

        // Відео: трек камери (увімкнеться за потреби), без камери — лише прийом
        String cam = pickCamera(true);
        if (cam != null) {
            CameraEnumerator en = enumerator();
            capturer = en.createCapturer(cam, null);
            frontCamera = en.isFrontFacing(cam);
        }
        if (capturer != null) {
            textureHelper = SurfaceTextureHelper.create("lu-capture", egl().getEglBaseContext());
            videoSource = factory.createVideoSource(false);
            // Маски: кадри камери проходять через обробник (без маски — без змін) і вже з наліпками йдуть далі
            masks = new MaskProcessor(textureHelper.getHandler(), () -> {
                if (!closed && maskListener != null) maskListener.run();
            });
            if (pendingMask != null) masks.setMask(pendingMask);
            if (pendingBg != null) masks.setBackdrop(pendingBg);
            videoSource.setVideoProcessor(masks);
            capturer.initialize(textureHelper, app, videoSource.getCapturerObserver());
            videoTrack = factory.createVideoTrack("cam", videoSource);
            videoTrack.setEnabled(false);
            if (localSink != null) videoTrack.addSink(localSink);
            pc.addTrack(videoTrack, Collections.singletonList("linkup"));
            if (withVideo) {
                try {
                    capturer.startCapture(1280, 720, 30);
                    capturing = true;
                    videoTrack.setEnabled(true);
                    camOn = true;
                } catch (Throwable t) {
                    camOn = false;
                }
            }
        } else {
            pc.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
                    new RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY));
        }

        // Службовий канал: заздалегідь узгоджений id — обидві сторони створюють його самі
        DataChannel.Init init = new DataChannel.Init();
        init.negotiated = true;
        init.id = 0;
        init.ordered = true;
        ctl = pc.createDataChannel("ctl", init);
        if (ctl != null) ctl.registerObserver(new DataChannel.Observer() {
            public void onBufferedAmountChange(long previousAmount) { }
            public void onStateChange() {
                if (ctl != null && ctl.state() == DataChannel.State.OPEN && !closed) rtc.execute(CallEngine.this::sendState);
            }
            public void onMessage(DataChannel.Buffer buffer) {
                ByteBuffer b = buffer.data;
                byte[] bytes = new byte[b.remaining()];
                b.get(bytes);
                handleControl(new String(bytes, StandardCharsets.UTF_8));
            }
        });
    }

    private CameraEnumerator enumerator() {
        return Camera2Enumerator.isSupported(app) ? new Camera2Enumerator(app) : new Camera1Enumerator(true);
    }

    private String pickCamera(boolean front) {
        try {
            CameraEnumerator en = enumerator();
            String[] names = en.getDeviceNames();
            for (String n : names) if (front == en.isFrontFacing(n)) return n;
            return names.length > 0 ? names[0] : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private SessionDescription createSdp(boolean offer) throws Exception {
        AtomicReference<SessionDescription> out = new AtomicReference<>();
        AtomicReference<String> err = new AtomicReference<>();
        CountDownLatch l = new CountDownLatch(1);
        SdpObserver o = new SdpObserver() {
            public void onCreateSuccess(SessionDescription d) { out.set(d); l.countDown(); }
            public void onSetSuccess() { }
            public void onCreateFailure(String e) { err.set(e); l.countDown(); }
            public void onSetFailure(String e) { }
        };
        MediaConstraints mc = new MediaConstraints();
        if (offer) pc.createOffer(o, mc);
        else pc.createAnswer(o, mc);
        if (!l.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("sdp timeout");
        if (out.get() == null) throw new IllegalStateException(err.get());
        return out.get();
    }

    private void setSdp(boolean local, SessionDescription d) throws Exception {
        AtomicReference<String> err = new AtomicReference<>();
        CountDownLatch l = new CountDownLatch(1);
        SdpObserver o = new SdpObserver() {
            public void onCreateSuccess(SessionDescription x) { }
            public void onSetSuccess() { l.countDown(); }
            public void onCreateFailure(String e) { }
            public void onSetFailure(String e) { err.set(e); l.countDown(); }
        };
        if (local) pc.setLocalDescription(o, d);
        else pc.setRemoteDescription(o, d);
        if (!l.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("set sdp timeout");
        if (err.get() != null) throw new IllegalStateException(err.get());
    }

    private String gatheredSdp() throws InterruptedException {
        gathered.await(GATHER_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        SessionDescription d = pc.getLocalDescription();
        if (d == null) throw new IllegalStateException("no local description");
        return d.description;
    }

    private void handleControl(String json) {
        try {
            JsonObject m = JsonParser.parseString(json).getAsJsonObject();
            if (m.has("bye") && m.get("bye").getAsBoolean()) {
                main.post(listener::onBye);
                return;
            }
            boolean mic = !m.has("mic") || m.get("mic").getAsBoolean();
            boolean cam = m.has("cam") && m.get("cam").getAsBoolean();
            main.post(() -> listener.onRemoteState(mic, cam));
        } catch (Exception ignored) { }
    }

    private void sendState() {
        send("{\"mic\":" + micOn + ",\"cam\":" + camOn + "}");
    }

    private void send(String json) {
        try {
            if (ctl != null && ctl.state() == DataChannel.State.OPEN) {
                ctl.send(new DataChannel.Buffer(ByteBuffer.wrap(json.getBytes(StandardCharsets.UTF_8)), false));
            }
        } catch (Throwable ignored) { }
    }

    private <T> void post(Result<T> r, T v, String e) {
        if (r != null) main.post(() -> r.done(v, e));
    }

    private void teardown() {
        try { if (capturer != null) { if (capturing) capturer.stopCapture(); capturer.dispose(); } } catch (Throwable ignored) { }
        try { if (ctl != null) { ctl.unregisterObserver(); ctl.close(); ctl.dispose(); } } catch (Throwable ignored) { }
        try { if (pc != null) { pc.close(); pc.dispose(); } } catch (Throwable ignored) { }
        try { if (videoSource != null) videoSource.dispose(); } catch (Throwable ignored) { }
        try { if (audioSource != null) audioSource.dispose(); } catch (Throwable ignored) { }
        // GL-ресурси масок — на потоці камери, поки він живий (до dispose помічника текстур)
        try {
            if (masks != null && textureHelper != null) {
                MaskProcessor mp = masks;
                org.webrtc.ThreadUtils.invokeAtFrontUninterruptibly(textureHelper.getHandler(), mp::releaseGl);
            }
        } catch (Throwable ignored) { }
        masks = null;
        try { if (textureHelper != null) textureHelper.dispose(); } catch (Throwable ignored) { }
        try { if (factory != null) factory.dispose(); } catch (Throwable ignored) { }
        try { if (adm != null) adm.release(); } catch (Throwable ignored) { }
        capturer = null;
        ctl = null;
        pc = null;
        factory = null;
    }

    private final class Observer implements PeerConnection.Observer {
        public void onSignalingChange(PeerConnection.SignalingState s) { }
        public void onIceConnectionChange(PeerConnection.IceConnectionState s) { }
        public void onIceConnectionReceivingChange(boolean b) { }
        public void onIceGatheringChange(PeerConnection.IceGatheringState s) {
            if (s == PeerConnection.IceGatheringState.COMPLETE) gathered.countDown();
        }
        public void onIceCandidate(IceCandidate c) { }
        public void onIceCandidatesRemoved(IceCandidate[] c) { }
        public void onAddStream(MediaStream s) { }
        public void onRemoveStream(MediaStream s) { }
        public void onDataChannel(DataChannel d) { }
        public void onRenegotiationNeeded() { }
        public void onAddTrack(RtpReceiver r, MediaStream[] s) { }

        public void onConnectionChange(PeerConnection.PeerConnectionState s) {
            String st;
            switch (s) {
                case CONNECTED: st = "connected"; break;
                case DISCONNECTED: st = "disconnected"; break;
                case FAILED: st = "failed"; break;
                default: return;
            }
            main.post(() -> listener.onConnectionState(st));
        }

        public void onTrack(RtpTransceiver t) {
            MediaStreamTrack track = t.getReceiver().track();
            if (track instanceof VideoTrack) {
                rtc.execute(() -> {
                    remoteVideo = (VideoTrack) track;
                    if (remoteSink != null) remoteVideo.addSink(remoteSink);
                });
                main.post(listener::onRemoteVideoTrack);
            }
        }
    }
}
