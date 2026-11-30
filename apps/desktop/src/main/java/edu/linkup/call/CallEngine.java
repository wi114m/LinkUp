package edu.linkup.call;

import dev.onvoid.webrtc.CreateSessionDescriptionObserver;
import dev.onvoid.webrtc.PeerConnectionFactory;
import dev.onvoid.webrtc.PeerConnectionObserver;
import dev.onvoid.webrtc.RTCAnswerOptions;
import dev.onvoid.webrtc.RTCBundlePolicy;
import dev.onvoid.webrtc.RTCConfiguration;
import dev.onvoid.webrtc.RTCDataChannel;
import dev.onvoid.webrtc.RTCDataChannelBuffer;
import dev.onvoid.webrtc.RTCDataChannelInit;
import dev.onvoid.webrtc.RTCDataChannelObserver;
import dev.onvoid.webrtc.RTCDataChannelState;
import dev.onvoid.webrtc.RTCIceCandidate;
import dev.onvoid.webrtc.RTCIceGatheringState;
import dev.onvoid.webrtc.RTCIceServer;
import dev.onvoid.webrtc.RTCOfferOptions;
import dev.onvoid.webrtc.RTCPeerConnection;
import dev.onvoid.webrtc.RTCPeerConnectionState;
import dev.onvoid.webrtc.RTCRtcpMuxPolicy;
import dev.onvoid.webrtc.RTCRtpSender;
import dev.onvoid.webrtc.RTCRtpTransceiver;
import dev.onvoid.webrtc.RTCRtpTransceiverDirection;
import dev.onvoid.webrtc.RTCRtpTransceiverInit;
import dev.onvoid.webrtc.RTCSdpType;
import dev.onvoid.webrtc.RTCSessionDescription;
import dev.onvoid.webrtc.SetSessionDescriptionObserver;
import dev.onvoid.webrtc.media.MediaDevices;
import dev.onvoid.webrtc.media.MediaStreamTrack;
import dev.onvoid.webrtc.media.MediaType;
import dev.onvoid.webrtc.media.audio.AudioDevice;
import dev.onvoid.webrtc.media.audio.AudioDeviceModule;
import dev.onvoid.webrtc.media.audio.AudioOptions;
import dev.onvoid.webrtc.media.audio.AudioTrack;
import dev.onvoid.webrtc.media.audio.AudioTrackSink;
import dev.onvoid.webrtc.media.audio.AudioTrackSource;
import dev.onvoid.webrtc.media.video.VideoCaptureCapability;
import dev.onvoid.webrtc.media.video.VideoDevice;
import dev.onvoid.webrtc.media.video.VideoDeviceSource;
import dev.onvoid.webrtc.media.video.VideoFrame;
import dev.onvoid.webrtc.media.video.VideoTrack;
import dev.onvoid.webrtc.media.video.VideoTrackSink;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Одне WebRTC-з'єднання для дзвінка 1:1.
 *
 * Усі звернення до нативної бібліотеки йдуть через один потік (rtc), тож стан не змагається.
 * Завжди домовляємося про аудіо + відео + службовий канал «ctl», тому камеру можна вмикати
 * й вимикати посеред розмови без повторних переговорів (SDP), а стан мікрофона/камери
 * співрозмовник отримує миттєво через канал даних.
 */
public final class CallEngine {

    /** Події з'єднання. Викликаються НЕ з потоку JavaFX. */
    public interface Listener {
        /** connecting | connected | disconnected | failed | closed */
        void onConnectionState(String state);
        void onRemoteState(boolean micOn, boolean camOn);
        void onBye();
    }

    /** Скільки максимум чекаємо на збір ICE-кандидатів, перш ніж відправити опис. */
    private static final long GATHER_TIMEOUT_MS = 3500;

    private final ExecutorService rtc = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "linkup-rtc");
        t.setDaemon(true);
        return t;
    });

    private final Listener listener;

    private AudioDeviceModule adm;
    private PeerConnectionFactory factory;
    private RTCPeerConnection pc;
    private AudioTrackSource audioSource;
    private AudioTrack audioTrack;
    private VideoDeviceSource videoSource;
    private VideoTrack videoTrack;
    private RTCRtpSender videoSender;
    private volatile String cameraId;
    private int cameraGen = 0;
    private final List<RTCRtpSender> senders = new ArrayList<>();
    private RTCDataChannel ctl;
    private VideoTrack remoteVideoTrack;
    private AudioTrack remoteAudioTrack;

    private volatile VideoView localView, remoteView;
    private volatile boolean micOn = true, camOn = false, cameraRunning = false;
    private volatile boolean closed = false;
    private volatile CountDownLatch gathered = new CountDownLatch(1);

    /** Рівні гучності 0..1 — для анімації «говорить». */
    private volatile double localLevel, remoteLevel;

    private final VideoTrackSink localSink = frame -> render(localView, frame);
    private final VideoTrackSink remoteSink = frame -> render(remoteView, frame);
    private final AudioTrackSink localLevelSink = (data, bits, rate, ch, frames) -> localLevel = smooth(localLevel, rms(data, bits));
    private final AudioTrackSink remoteLevelSink = (data, bits, rate, ch, frames) -> remoteLevel = smooth(remoteLevel, rms(data, bits));

    public CallEngine(Listener listener) {
        this.listener = listener;
    }

    // ───────────────────────── пристрої ─────────────────────────

    /** Чи є в системі камера (і чи взагалі завантажилася нативна бібліотека). */
    public static boolean hasCamera() {
        try {
            return !MediaDevices.getVideoCaptureDevices().isEmpty();
        } catch (Throwable t) {
            return false;
        }
    }

    /** Перевірка, що WebRTC доступний на цій системі (нативна бібліотека завантажується). */
    private static volatile String probeResult;
    private static volatile boolean probed;

    /** null — усе гаразд, інакше — опис проблеми. Перший виклик розпаковує нативну бібліотеку (довго), далі — з кешу. */
    public static synchronized String probe() {
        if (probed) return probeResult;
        try {
            MediaDevices.getAudioCaptureDevices();
            probeResult = null;
        } catch (Throwable t) {
            probeResult = t.getClass().getSimpleName() + ": " + t.getMessage();
        }
        probed = true;
        return probeResult;
    }

    public void setLocalView(VideoView v) { localView = v; }
    public void setRemoteView(VideoView v) { remoteView = v; }
    public double localLevel() { return micOn ? localLevel : 0; }
    public double remoteLevel() { return remoteLevel; }
    public boolean isMicOn() { return micOn; }
    public boolean isCamOn() { return camOn; }

    // ───────────────────────── переговори ─────────────────────────

    /** Той, хто дзвонить: готує з'єднання і повертає повний SDP-offer (з кандидатами). */
    public CompletableFuture<String> createOffer(List<Map<String, Object>> ice, boolean withVideo) {
        return supply(() -> {
            setup(ice, withVideo);
            RTCSessionDescription offer = await(cb -> pc.createOffer(new RTCOfferOptions(), cb));
            awaitSet(cb -> pc.setLocalDescription(offer, cb));
            return gatheredSdp();
        });
    }

    /** Той, кому дзвонять: приймає offer і повертає повний SDP-answer. */
    public CompletableFuture<String> acceptOffer(List<Map<String, Object>> ice, String offerSdp, boolean withVideo) {
        return supply(() -> {
            setup(ice, withVideo);
            awaitSet(cb -> pc.setRemoteDescription(new RTCSessionDescription(RTCSdpType.OFFER, offerSdp), cb));
            RTCSessionDescription answer = await(cb -> pc.createAnswer(new RTCAnswerOptions(), cb));
            awaitSet(cb -> pc.setLocalDescription(answer, cb));
            return gatheredSdp();
        });
    }

    /** Той, хто дзвонить: застосовує відповідь співрозмовника. */
    public CompletableFuture<Void> applyAnswer(String answerSdp) {
        return supply(() -> {
            if (pc == null) throw new IllegalStateException("closed");
            awaitSet(cb -> pc.setRemoteDescription(new RTCSessionDescription(RTCSdpType.ANSWER, answerSdp), cb));
            return null;
        });
    }

    // ───────────────────────── керування ─────────────────────────

    public void setMic(boolean on) {
        micOn = on;
        rtc.execute(() -> {
            if (audioTrack != null) try { audioTrack.setEnabled(on); } catch (Throwable ignored) {}
            sendState();
        });
    }

    /** Вмикає/вимикає камеру. Результат — чи камера справді працює. */
    public CompletableFuture<Boolean> setCam(boolean on) {
        return supply(() -> {
            if (closed) return false;
            if (on) {
                boolean ok = startCamera();
                camOn = ok;
            } else {
                camOn = false;
                stopCamera();
            }
            sendState();
            return camOn;
        });
    }

    /** Повідомити співрозмовника, що ми кладемо слухавку (миттєво, без очікування сервера). */
    public void sendBye() {
        rtc.execute(() -> send("{\"bye\":true}"));
    }

    public void close() {
        if (closed) return;
        closed = true;
        rtc.execute(this::teardown);
        rtc.shutdown();
    }

    // ───────────────────────── нутрощі ─────────────────────────

    private void setup(List<Map<String, Object>> ice, boolean withVideo) {
        if (pc != null) throw new IllegalStateException("already set up");

        adm = new AudioDeviceModule();
        try {
            AudioDevice mic = MediaDevices.getDefaultAudioCaptureDevice();
            AudioDevice spk = MediaDevices.getDefaultAudioRenderDevice();
            if (mic != null) adm.setRecordingDevice(mic);
            if (spk != null) adm.setPlayoutDevice(spk);
            adm.initRecording();
            adm.initPlayout();
        } catch (Throwable t) {
            System.err.println("[call] audio devices: " + t.getMessage());
        }
        factory = new PeerConnectionFactory(adm);

        RTCConfiguration config = new RTCConfiguration();
        config.bundlePolicy = RTCBundlePolicy.MAX_BUNDLE;
        config.rtcpMuxPolicy = RTCRtcpMuxPolicy.REQUIRE;
        for (Map<String, Object> s : ice) {
            RTCIceServer server = new RTCIceServer();
            Object urls = s.get("urls");
            if (urls instanceof List<?> l) for (Object u : l) server.urls.add(String.valueOf(u));
            else if (urls != null) server.urls.add(String.valueOf(urls));
            if (s.get("username") != null) server.username = String.valueOf(s.get("username"));
            if (s.get("credential") != null) server.password = String.valueOf(s.get("credential"));
            if (!server.urls.isEmpty()) config.iceServers.add(server);
        }

        pc = factory.createPeerConnection(config, new Observer());

        // Мікрофон: з відлунням, шумоподавленням і автопідсиленням
        AudioOptions ao = new AudioOptions();
        ao.echoCancellation = true;
        ao.noiseSuppression = true;
        ao.autoGainControl = true;
        ao.highpassFilter = true;
        audioSource = factory.createAudioSource(ao);
        audioTrack = factory.createAudioTrack("mic", audioSource);
        audioTrack.setEnabled(micOn);
        try { audioTrack.addSink(localLevelSink); } catch (Throwable ignored) {}
        senders.add(pc.addTrack(audioTrack, List.of("linkup")));

        // Відео: якщо є камера — трек з камери (вмикається за потреби), інакше лише прийом
        if (hasCamera()) {
            VideoDevice cam = preferredCamera();
            videoSource = cameraSource(cam);
            cameraId = cam.getDescriptor();
            videoTrack = factory.createVideoTrack("cam", videoSource);
            videoTrack.setEnabled(false);
            videoTrack.addSink(localSink);
            videoSender = pc.addTrack(videoTrack, List.of("linkup"));
            senders.add(videoSender);
        } else {
            RTCRtpTransceiverInit init = new RTCRtpTransceiverInit();
            init.direction = RTCRtpTransceiverDirection.RECV_ONLY;
            pc.addTransceiver(MediaType.VIDEO, init);
        }

        // Службовий канал: заздалегідь узгоджений id, тож обидві сторони створюють його самі
        RTCDataChannelInit dci = new RTCDataChannelInit();
        dci.negotiated = true;
        dci.id = 0;
        dci.ordered = true;
        ctl = pc.createDataChannel("ctl", dci);
        ctl.registerObserver(new RTCDataChannelObserver() {
            @Override public void onBufferedAmountChange(long previousAmount) {}
            @Override public void onStateChange() {
                try { if (ctl.getState() == RTCDataChannelState.OPEN) sendStateAsync(); } catch (Throwable ignored) {}
            }
            @Override public void onMessage(RTCDataChannelBuffer buffer) {
                ByteBuffer b = buffer.data;
                byte[] bytes = new byte[b.remaining()];
                b.get(bytes);
                handleControl(new String(bytes, StandardCharsets.UTF_8));
            }
        });

        if (withVideo) {
            camOn = startCamera();
        }
    }

    private boolean startCamera() {
        if (videoSource == null || videoTrack == null) return false;
        try {
            if (!cameraRunning) {
                videoSource.start();
                cameraRunning = true;
            }
            videoTrack.setEnabled(true);
            return true;
        } catch (Throwable t) {
            System.err.println("[call] camera: " + t.getMessage());
            return false;
        }
    }

    private void stopCamera() {
        try { if (videoTrack != null) videoTrack.setEnabled(false); } catch (Throwable ignored) {}
        try {
            if (videoSource != null && cameraRunning) videoSource.stop();
        } catch (Throwable ignored) {}
        cameraRunning = false;
        VideoView v = localView;
        if (v != null) javafx.application.Platform.runLater(v::clear);
    }

    // ───────────────────────── вибір камери ─────────────────────────

    private static final java.util.prefs.Preferences PREFS = java.util.prefs.Preferences.userNodeForPackage(CallEngine.class);
    private static final String PREF_CAMERA = "camera";

    /** Усі камери в системі (порожньо, якщо WebRTC недоступний). */
    public static List<VideoDevice> cameras() {
        try {
            return MediaDevices.getVideoCaptureDevices();
        } catch (Throwable t) {
            return List.of();
        }
    }

    /** Ідентифікатор камери, обраної користувачем раніше (або null). */
    public static String preferredCameraId() {
        return PREFS.get(PREF_CAMERA, null);
    }

    public static void setPreferredCameraId(String id) {
        if (id == null) PREFS.remove(PREF_CAMERA);
        else PREFS.put(PREF_CAMERA, id);
    }

    /** Збережена камера, якщо вона ще підключена, інакше — перша. */
    private static VideoDevice preferredCamera() {
        List<VideoDevice> all = MediaDevices.getVideoCaptureDevices();
        String want = preferredCameraId();
        if (want != null) for (VideoDevice d : all) if (want.equals(d.getDescriptor())) return d;
        return all.get(0);
    }

    private static VideoDeviceSource cameraSource(VideoDevice cam) {
        VideoDeviceSource src = new VideoDeviceSource();
        src.setVideoCaptureDevice(cam);
        VideoCaptureCapability cap = bestCapability(cam);
        if (cap != null) src.setVideoCaptureCapability(cap);
        return src;
    }

    /** Камера, з якої зараз іде відео (descriptor). */
    public String currentCameraId() { return cameraId; }

    /**
     * Перемкнути камеру посеред дзвінка: новий трек підміняє старий у тому ж відправнику,
     * тож повторні переговори (SDP) не потрібні. Результат — чи вдалося.
     */
    public CompletableFuture<Boolean> switchCamera(VideoDevice device) {
        return supply(() -> {
            setPreferredCameraId(device.getDescriptor());
            if (closed || videoSender == null || factory == null) return false;
            if (device.getDescriptor().equals(cameraId)) return true;

            VideoDeviceSource oldSource = videoSource;
            VideoTrack oldTrack = videoTrack;
            boolean wasRunning = cameraRunning;

            VideoDeviceSource ns = cameraSource(device);
            VideoTrack nt = factory.createVideoTrack("cam" + (++cameraGen), ns);
            nt.setEnabled(camOn);
            try {
                if (camOn) ns.start();
            } catch (Throwable t) {
                System.err.println("[call] camera switch: " + t.getMessage());
                try { nt.dispose(); } catch (Throwable ignored) {}
                try { ns.dispose(); } catch (Throwable ignored) {}
                return false;
            }
            nt.addSink(localSink);
            videoSender.replaceTrack(nt);
            videoSource = ns;
            videoTrack = nt;
            cameraRunning = camOn;
            cameraId = device.getDescriptor();

            try { oldTrack.removeSink(localSink); } catch (Throwable ignored) {}
            try { if (wasRunning) oldSource.stop(); } catch (Throwable ignored) {}
            try { oldTrack.dispose(); } catch (Throwable ignored) {}
            try { oldSource.dispose(); } catch (Throwable ignored) {}
            return true;
        });
    }

    /** Найближче до 1280×720 при 24–30 к/с (вища роздільність — зайве навантаження). */
    private static VideoCaptureCapability bestCapability(VideoDevice cam) {
        try {
            List<VideoCaptureCapability> caps = MediaDevices.getVideoCaptureCapabilities(cam);
            VideoCaptureCapability best = null;
            double bestScore = Double.MAX_VALUE;
            for (VideoCaptureCapability c : caps) {
                if (c.width <= 0 || c.height <= 0) continue;
                int fps = Math.min(c.frameRate, 30);
                double score = Math.abs(c.width * c.height - 1280 * 720) / 10000.0
                        + (fps < 24 ? 400 : 0) + (30 - fps) * 2
                        + (c.width * c.height > 1280 * 720 ? 50 : 0);
                if (score < bestScore) { bestScore = score; best = c; }
            }
            if (best == null) return null;
            return new VideoCaptureCapability(best.width, best.height, Math.min(best.frameRate, 30));
        } catch (Throwable t) {
            return null;
        }
    }

    private String gatheredSdp() throws InterruptedException {
        gathered.await(GATHER_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        RTCSessionDescription d = pc.getLocalDescription();
        if (d == null) throw new IllegalStateException("no local description");
        return d.sdp;
    }

    private void handleControl(String json) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> m = new com.fasterxml.jackson.databind.ObjectMapper().readValue(json, Map.class);
            if (Boolean.TRUE.equals(m.get("bye"))) {
                listener.onBye();
                return;
            }
            boolean mic = !Boolean.FALSE.equals(m.get("mic"));
            boolean cam = Boolean.TRUE.equals(m.get("cam"));
            listener.onRemoteState(mic, cam);
        } catch (Exception ignored) {}
    }

    private void sendStateAsync() {
        if (!closed) rtc.execute(this::sendState);
    }

    private void sendState() {
        send("{\"mic\":" + micOn + ",\"cam\":" + camOn + "}");
    }

    private void send(String json) {
        try {
            if (ctl != null && ctl.getState() == RTCDataChannelState.OPEN) {
                ctl.send(new RTCDataChannelBuffer(ByteBuffer.wrap(json.getBytes(StandardCharsets.UTF_8)), false));
            }
        } catch (Throwable ignored) {}
    }

    private void teardown() {
        VideoView lv = localView, rv = remoteView;
        localView = null;
        remoteView = null;
        try { if (remoteVideoTrack != null) remoteVideoTrack.removeSink(remoteSink); } catch (Throwable ignored) {}
        try { if (remoteAudioTrack != null) remoteAudioTrack.removeSink(remoteLevelSink); } catch (Throwable ignored) {}
        try { if (videoTrack != null) videoTrack.removeSink(localSink); } catch (Throwable ignored) {}
        try { if (audioTrack != null) audioTrack.removeSink(localLevelSink); } catch (Throwable ignored) {}
        try {
            if (ctl != null) {
                ctl.unregisterObserver();
                ctl.close();
                ctl.dispose();
            }
        } catch (Throwable ignored) {}
        try { if (videoSource != null && cameraRunning) videoSource.stop(); } catch (Throwable ignored) {}
        cameraRunning = false;
        try { if (pc != null) pc.close(); } catch (Throwable ignored) {}
        for (RTCRtpSender s : senders) try { s.dispose(); } catch (Throwable ignored) {}
        senders.clear();
        try { if (videoTrack != null) videoTrack.dispose(); } catch (Throwable ignored) {}
        try { if (audioTrack != null) audioTrack.dispose(); } catch (Throwable ignored) {}
        try { if (videoSource != null) videoSource.dispose(); } catch (Throwable ignored) {}
        try { if (factory != null) factory.dispose(); } catch (Throwable ignored) {}
        try {
            if (adm != null) {
                adm.stopRecording();
                adm.stopPlayout();
                adm.dispose();
            }
        } catch (Throwable ignored) {}
        pc = null;
        factory = null;
        adm = null;
        if (lv != null) javafx.application.Platform.runLater(lv::clear);
        if (rv != null) javafx.application.Platform.runLater(rv::clear);
    }

    private final class Observer implements PeerConnectionObserver {
        @Override
        public void onIceCandidate(RTCIceCandidate candidate) {}

        @Override
        public void onIceGatheringChange(RTCIceGatheringState state) {
            if (state == RTCIceGatheringState.COMPLETE) gathered.countDown();
        }

        @Override
        public void onConnectionChange(RTCPeerConnectionState state) {
            if (closed) return;
            switch (state) {
                case CONNECTING -> listener.onConnectionState("connecting");
                case CONNECTED -> listener.onConnectionState("connected");
                case DISCONNECTED -> listener.onConnectionState("disconnected");
                case FAILED -> listener.onConnectionState("failed");
                case CLOSED -> listener.onConnectionState("closed");
                default -> {}
            }
        }

        @Override
        public void onTrack(RTCRtpTransceiver transceiver) {
            MediaStreamTrack track = transceiver.getReceiver().getTrack();
            if (track instanceof VideoTrack v) {
                remoteVideoTrack = v;
                v.addSink(remoteSink);
            } else if (track instanceof AudioTrack a) {
                remoteAudioTrack = a;
                try { a.addSink(remoteLevelSink); } catch (Throwable ignored) {}
            }
        }
    }

    // ───────────────────────── допоміжне ─────────────────────────

    private static void render(VideoView view, VideoFrame frame) {
        try {
            if (view != null) view.accept(frame);
        } finally {
            frame.release();
        }
    }

    private static double rms(byte[] data, int bits) {
        if (bits != 16 || data == null || data.length < 2) return 0;
        long sum = 0;
        int n = data.length / 2;
        for (int i = 0; i + 1 < data.length; i += 2) {
            int s = (short) ((data[i] & 0xff) | (data[i + 1] << 8));
            sum += (long) s * s;
        }
        double r = Math.sqrt(sum / (double) n) / 32768.0;
        // приблизно в шкалу сприйняття: тиша ≈ 0, звичайна мова ≈ 0.5–1
        return Math.min(1, Math.max(0, (20 * Math.log10(r + 1e-9) + 55) / 40));
    }

    private static double smooth(double prev, double now) {
        return now > prev ? prev * 0.4 + now * 0.6 : prev * 0.85 + now * 0.15;
    }

    @FunctionalInterface
    private interface Step<T> { T run() throws Exception; }

    private <T> CompletableFuture<T> supply(Step<T> step) {
        CompletableFuture<T> f = new CompletableFuture<>();
        try {
            rtc.execute(() -> {
                try {
                    if (closed) throw new IllegalStateException("closed");
                    f.complete(step.run());
                } catch (Throwable t) {
                    f.completeExceptionally(t);
                }
            });
        } catch (Exception e) {
            f.completeExceptionally(e);
        }
        return f;
    }

    private static RTCSessionDescription await(java.util.function.Consumer<CreateSessionDescriptionObserver> call) throws Exception {
        CompletableFuture<RTCSessionDescription> f = new CompletableFuture<>();
        call.accept(new CreateSessionDescriptionObserver() {
            @Override public void onSuccess(RTCSessionDescription d) { f.complete(d); }
            @Override public void onFailure(String error) { f.completeExceptionally(new IllegalStateException(error)); }
        });
        return f.get(10, TimeUnit.SECONDS);
    }

    private static void awaitSet(java.util.function.Consumer<SetSessionDescriptionObserver> call) throws Exception {
        CompletableFuture<Void> f = new CompletableFuture<>();
        call.accept(new SetSessionDescriptionObserver() {
            @Override public void onSuccess() { f.complete(null); }
            @Override public void onFailure(String error) { f.completeExceptionally(new IllegalStateException(error)); }
        });
        f.get(10, TimeUnit.SECONDS);
    }
}
