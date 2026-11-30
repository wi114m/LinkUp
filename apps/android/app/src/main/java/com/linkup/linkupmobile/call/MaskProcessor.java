package com.linkup.linkupmobile.call;

import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.face.Face;
import com.google.mlkit.vision.face.FaceDetection;
import com.google.mlkit.vision.face.FaceDetector;
import com.google.mlkit.vision.face.FaceDetectorOptions;
import com.google.mlkit.vision.segmentation.Segmentation;
import com.google.mlkit.vision.segmentation.SegmentationMask;
import com.google.mlkit.vision.segmentation.Segmenter;
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions;

import org.webrtc.GlRectDrawer;
import org.webrtc.GlTextureFrameBuffer;
import org.webrtc.RendererCommon;
import org.webrtc.TextureBufferImpl;
import org.webrtc.VideoFrame;
import org.webrtc.VideoProcessor;
import org.webrtc.VideoSink;
import org.webrtc.YuvConverter;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Ефекти відеодзвінка: AR-маски й фон. Кожен кадр камери перемальовується на GPU, і саме цей кадр іде
 * співрозмовнику (та у своє віконце). Без ефектів кадри проходять без змін і без жодної обробки.
 *
 * <ul>
 *   <li><b>Фон.</b> ML Kit Selfie Segmentation на зменшеній копії кадру дає маску «людина / фон»; шейдер змішує
 *       чіткий кадр з розмитою копією (двопрохідне гаусове розмиття на ¼ розміру) або зі сценою ({@link Backdrops}).</li>
 *   <li><b>Маски.</b> ML Kit Face Detection (контури, ймовірність усмішки й заплющених очей) → {@link FaceState};
 *       частини маски ({@link MaskArt}) ставляться в точки обличчя, нахиляються з головою, реагують на вирази;
 *       вушка мають «пружину» (гойдаються від руху голови), частинки (вогонь, сніг, сердечка) живуть у кадрі.</li>
 *   <li>Усе GL — на потоці SurfaceTextureHelper камери (там поточний EGL-контекст, спільний з кодеком і рендерами);
 *       розпізнавання — у фонових потоках, кілька разів на секунду, між результатами все плавно згладжується.</li>
 * </ul>
 * Нічого не зберігається й не надсилається окремо: розпізнавання — лише на телефоні.
 */
final class MaskProcessor implements VideoProcessor {

    /** Розпізнавання ще не готове (модель облич завантажується через Google Play services) або недоступне. */
    interface Status { void onUnavailable(); }

    private static final int DETECT_WIDTH = 320;
    private static final long DETECT_MIN_GAP_MS = 50;
    private static final long FACE_LOST_MS = 700;
    private static final int SLOTS = 4;
    private static final int MAX_PARTICLES = 180;

    private final Handler gl;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Status status;
    private volatile VideoSink sink;

    // ── вибір (з головного потоку) → застосування на GL-потоці ──
    private volatile FaceMasks.Mask wantedMask;
    private volatile Backdrops.Backdrop wantedBg;
    private volatile boolean changed;
    private FaceMasks.Mask mask;
    private Backdrops.Backdrop bg;
    private final Map<Integer, Integer> sprites = new HashMap<>();
    private int sceneTex, sceneW, sceneH;

    // ── GL ──
    private GlRectDrawer drawer;
    private YuvConverter yuv;
    private Prog sticker, blur, compose;
    private final Slot[] slots = new Slot[SLOTS];
    private GlTextureFrameBuffer base, small1, small2;
    private int maskTex;
    private final FloatBuffer quad = ByteBuffer.allocateDirect(16 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    private final float[] identity = new float[16];
    private volatile boolean released;

    // ── обличчя ──
    private FaceDetector detector;
    private final ExecutorService faceThread = Executors.newSingleThreadExecutor();
    private volatile boolean faceBusy;
    private long lastFace;
    private final Object lock = new Object();
    private FaceState target;
    private long targetAt;
    private FaceState cur;
    private float faceAlpha;

    // ── фон ──
    private Segmenter segmenter;
    private final ExecutorService segThread = Executors.newSingleThreadExecutor();
    private volatile boolean segBusy;
    private long lastSeg;
    private byte[] segMask;            // під lock
    private int segW, segH;
    private boolean segUpright, segFresh, segReady;

    private boolean unavailableReported;

    // ── анімації й частинки ──
    private long lastNs, startNs;
    private float t;                    // секунди від вибору маски
    private float prevOx = Float.NaN, prevOy;
    private float[] swayAng = new float[0], swayVel = new float[0];
    private final float[] spawnAcc = new float[8];
    private final List<Particle> particles = new ArrayList<>();
    private final Random rnd = new Random();

    private static final class Slot {
        final GlTextureFrameBuffer fb = new GlTextureFrameBuffer(GLES20.GL_RGBA);
        final AtomicBoolean busy = new AtomicBoolean();
    }

    private static final class Particle {
        int sprite;
        float x, y, vx, vy, size, grow, age, life, rot, spin, gravity;
    }

    MaskProcessor(Handler glHandler, Status status) {
        this.gl = glHandler;
        this.status = status;
        android.opengl.Matrix.setIdentityM(identity, 0);
    }

    /** null — без маски. Можна з будь-якого потоку. */
    void setMask(FaceMasks.Mask m) {
        wantedMask = m;
        changed = true;
    }

    /** null — звичайний фон. Можна з будь-якого потоку. */
    void setBackdrop(Backdrops.Backdrop b) {
        wantedBg = b;
        changed = true;
    }

    // ═════════════ VideoProcessor ═════════════

    @Override public void setSink(VideoSink s) { sink = s; }
    @Override public void onCapturerStarted(boolean success) { }
    @Override public void onCapturerStopped() { }

    @Override
    public void onFrameCaptured(VideoFrame frame) {
        VideoSink s = sink;
        if (s == null) return;
        if (changed && !released) {
            try { apply(); } catch (Throwable t) { mask = null; bg = null; }
        }
        VideoFrame.Buffer buf = frame.getBuffer();
        if ((mask == null && bg == null) || released || !(buf instanceof VideoFrame.TextureBuffer)) {
            s.onFrame(frame);
            return;
        }
        VideoFrame.TextureBuffer tb = (VideoFrame.TextureBuffer) buf;
        VideoFrame out;
        try {
            analyze(frame, tb);
            out = composite(frame, tb);
        } catch (Throwable t) {
            out = null;
        }
        if (out == null) {
            s.onFrame(frame); // щось пішло не так — краще кадр без ефекту, ніж чорний екран
            return;
        }
        s.onFrame(out);
        out.release();
    }

    // ═════════════ Вибір ефектів ═════════════

    private void apply() {
        changed = false;
        ensureGl();
        FaceMasks.Mask m = wantedMask;
        if (m != mask) {
            for (int tex : sprites.values()) GLES20.glDeleteTextures(1, new int[]{tex}, 0);
            sprites.clear();
            particles.clear();
            mask = m;
            if (m != null) {
                for (int id : m.sprites()) sprites.put(id, upload(MaskArt.draw(id)));
                swayAng = new float[m.parts.size()];
                swayVel = new float[m.parts.size()];
                startNs = 0;
                FaceState.resetBaseline();
                if (detector == null) {
                    detector = FaceDetection.getClient(new FaceDetectorOptions.Builder()
                            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
                            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                            .setMinFaceSize(0.2f)
                            .build());
                }
            } else {
                synchronized (lock) { target = null; }
                cur = null;
                faceAlpha = 0f;
            }
        }
        Backdrops.Backdrop b = wantedBg;
        if (b != bg) {
            if (sceneTex != 0) { GLES20.glDeleteTextures(1, new int[]{sceneTex}, 0); sceneTex = 0; }
            bg = b;
            if (b != null && !b.isBlur()) {
                Bitmap scene = Backdrops.scene(b.id);
                if (scene != null) {
                    sceneW = scene.getWidth();
                    sceneH = scene.getHeight();
                    sceneTex = upload(scene);
                }
            }
            if (b == null) synchronized (lock) { segReady = false; segMask = null; }
            if (b != null && segmenter == null) {
                segmenter = Segmentation.getClient(new SelfieSegmenterOptions.Builder()
                        .setDetectorMode(SelfieSegmenterOptions.STREAM_MODE)
                        .build());
            }
        }
    }

    /** Картинка → текстура (картинка звільняється). */
    private static int upload(Bitmap b) {
        int[] t = new int[1];
        GLES20.glGenTextures(1, t, 0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t[0]);
        params();
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0);
        b.recycle();
        return t[0];
    }

    private static void params() {
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
    }

    // ═════════════ Шейдери ═════════════

    private static final String VERTEX =
            "attribute vec2 aPos;\nattribute vec2 aUv;\nvarying vec2 vUv;\n"
            + "void main() { gl_Position = vec4(aPos, 0.0, 1.0); vUv = aUv; }\n";

    private static final String FRAG_STICKER =
            "precision mediump float;\nvarying vec2 vUv;\nuniform sampler2D uTex;\nuniform float uAlpha;\n"
            + "void main() { gl_FragColor = texture2D(uTex, vUv) * uAlpha; }\n";

    /** 9 вибірок по гаусу вздовж uStep. */
    private static final String FRAG_BLUR =
            "precision mediump float;\nvarying vec2 vUv;\nuniform sampler2D uTex;\nuniform vec2 uStep;\n"
            + "void main() {\n"
            + "  vec4 c = texture2D(uTex, vUv) * 0.2270270;\n"
            + "  c += (texture2D(uTex, vUv + uStep * 1.3846154) + texture2D(uTex, vUv - uStep * 1.3846154)) * 0.3162162;\n"
            + "  c += (texture2D(uTex, vUv + uStep * 3.2307692) + texture2D(uTex, vUv - uStep * 3.2307692)) * 0.0702703;\n"
            + "  gl_FragColor = c;\n}\n";

    /**
     * Людина з кадру + фон (розмита копія в тих самих координатах або сцена у вертикальних координатах).
     * uMA/uMB — перехід від координат кадру до координат маски, uA/uB — до вертикальних координат сцени.
     */
    private static final String FRAG_COMPOSE =
            "precision mediump float;\nvarying vec2 vUv;\n"
            + "uniform sampler2D uBase;\nuniform sampler2D uBg;\nuniform sampler2D uMask;\n"
            + "uniform vec3 uMA;\nuniform vec3 uMB;\nuniform vec3 uA;\nuniform vec3 uB;\n"
            + "uniform float uScene;\nuniform vec2 uSceneScale;\n"
            + "void main() {\n"
            + "  vec3 st = vec3(vUv, 1.0);\n"
            + "  float m = smoothstep(0.35, 0.8, texture2D(uMask, vec2(dot(uMA, st), dot(uMB, st))).r);\n"
            + "  vec4 base = texture2D(uBase, vUv);\n"
            + "  vec4 back;\n"
            + "  if (uScene > 0.5) {\n"
            + "    vec2 up = vec2(dot(uA, st), dot(uB, st));\n"
            + "    back = texture2D(uBg, 0.5 + (up - 0.5) * uSceneScale);\n"
            + "  } else {\n"
            + "    back = texture2D(uBg, vUv);\n"
            + "  }\n"
            + "  gl_FragColor = mix(back, base, m);\n}\n";

    private static final class Prog {
        final int id, aPos, aUv;
        final Map<String, Integer> u = new HashMap<>();

        Prog(String frag) {
            int vs = shader(GLES20.GL_VERTEX_SHADER, VERTEX), fs = shader(GLES20.GL_FRAGMENT_SHADER, frag);
            id = GLES20.glCreateProgram();
            GLES20.glAttachShader(id, vs);
            GLES20.glAttachShader(id, fs);
            GLES20.glLinkProgram(id);
            int[] ok = new int[1];
            GLES20.glGetProgramiv(id, GLES20.GL_LINK_STATUS, ok, 0);
            GLES20.glDeleteShader(vs);
            GLES20.glDeleteShader(fs);
            if (ok[0] != GLES20.GL_TRUE) throw new IllegalStateException("fx program: " + GLES20.glGetProgramInfoLog(id));
            aPos = GLES20.glGetAttribLocation(id, "aPos");
            aUv = GLES20.glGetAttribLocation(id, "aUv");
        }

        int u(String name) {
            Integer v = u.get(name);
            if (v == null) { v = GLES20.glGetUniformLocation(id, name); u.put(name, v); }
            return v;
        }

        void release() { GLES20.glDeleteProgram(id); }
    }

    private static int shader(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] != GLES20.GL_TRUE) throw new IllegalStateException("fx shader: " + GLES20.glGetShaderInfoLog(s));
        return s;
    }

    private void ensureGl() {
        if (drawer != null) return;
        drawer = new GlRectDrawer();
        yuv = new YuvConverter();
        sticker = new Prog(FRAG_STICKER);
        blur = new Prog(FRAG_BLUR);
        compose = new Prog(FRAG_COMPOSE);
    }

    /** Прямокутник на весь viewport: позиції −1…1, uv 0…1 (uv (0,0) — низ-ліво, як у кадрах WebRTC). */
    private void fullQuad(Prog p) {
        quad.clear();
        quad.put(new float[]{-1, -1, 0, 0, 1, -1, 1, 0, -1, 1, 0, 1, 1, 1, 1, 1});
        drawQuad(p);
    }

    private void drawQuad(Prog p) {
        quad.position(0);
        GLES20.glVertexAttribPointer(p.aPos, 2, GLES20.GL_FLOAT, false, 16, quad);
        quad.position(2);
        GLES20.glVertexAttribPointer(p.aUv, 2, GLES20.GL_FLOAT, false, 16, quad);
        GLES20.glEnableVertexAttribArray(p.aPos);
        GLES20.glEnableVertexAttribArray(p.aUv);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(p.aPos);
        GLES20.glDisableVertexAttribArray(p.aUv);
    }

    private static void bindTex(int unit, int tex) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex);
    }

    private Slot freeSlot() {
        for (int i = 0; i < SLOTS; i++) {
            if (slots[i] == null) slots[i] = new Slot();
            if (!slots[i].busy.get()) return slots[i];
        }
        return null; // кодек ще тримає всі попередні кадри — цей підемо без ефекту
    }

    private static GlTextureFrameBuffer sized(GlTextureFrameBuffer fb, int w, int h) {
        if (fb == null) fb = new GlTextureFrameBuffer(GLES20.GL_RGBA);
        if (fb.getWidth() != w || fb.getHeight() != h) fb.setSize(w, h);
        return fb;
    }

    // ═════════════ Кадр ═════════════

    private VideoFrame composite(VideoFrame frame, VideoFrame.TextureBuffer tb) {
        ensureGl();
        int w = tb.getWidth(), h = tb.getHeight();
        if (w <= 0 || h <= 0) return null;
        Slot slot = freeSlot();
        if (slot == null) return null;
        if (slot.fb.getWidth() != w || slot.fb.getHeight() != h) slot.fb.setSize(w, h);
        float[] m = RendererCommon.convertMatrixFromAndroidGraphicsMatrix(tb.getTransformMatrix());
        boolean oes = tb.getType() == VideoFrame.TextureBuffer.Type.OES;

        uploadSegMask();
        boolean withBg = bg != null && segReady && (bg.isBlur() || sceneTex != 0);
        if (withBg) {
            // 1) чіткий кадр
            base = sized(base, w, h);
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, base.getFrameBufferId());
            if (oes) drawer.drawOes(tb.getTextureId(), m, w, h, 0, 0, w, h);
            else drawer.drawRgb(tb.getTextureId(), m, w, h, 0, 0, w, h);
            int bgTex = sceneTex;
            if (bg.isBlur()) {
                // 2) розмита копія: ¼ розміру, два проходи туди-назад
                int sw = Math.max(8, w / 4), sh = Math.max(8, h / 4);
                small1 = sized(small1, sw, sh);
                small2 = sized(small2, sw, sh);
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, small1.getFrameBufferId());
                drawer.drawRgb(base.getTextureId(), identity, w, h, 0, 0, sw, sh);
                GLES20.glUseProgram(blur.id);
                GLES20.glUniform1i(blur.u("uTex"), 0);
                for (int pass = 0; pass < 2; pass++) {
                    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, small2.getFrameBufferId());
                    GLES20.glViewport(0, 0, sw, sh);
                    bindTex(0, small1.getTextureId());
                    GLES20.glUniform2f(blur.u("uStep"), (pass + 1.2f) / sw, 0f);
                    fullQuad(blur);
                    GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, small1.getFrameBufferId());
                    bindTex(0, small2.getTextureId());
                    GLES20.glUniform2f(blur.u("uStep"), 0f, (pass + 1.2f) / sh);
                    fullQuad(blur);
                }
                bgTex = small1.getTextureId();
            }
            // 3) людина поверх фону
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, slot.fb.getFrameBufferId());
            GLES20.glViewport(0, 0, w, h);
            GLES20.glUseProgram(compose.id);
            bindTex(0, base.getTextureId());
            bindTex(1, bgTex);
            bindTex(2, maskTex);
            GLES20.glUniform1i(compose.u("uBase"), 0);
            GLES20.glUniform1i(compose.u("uBg"), 1);
            GLES20.glUniform1i(compose.u("uMask"), 2);
            int rot = frame.getRotation();
            float[] up = uprightMap(rot);
            GLES20.glUniform3f(compose.u("uA"), up[0], up[1], up[2]);
            GLES20.glUniform3f(compose.u("uB"), up[3], up[4], up[5]);
            float[] mm = segUpright ? up : new float[]{1, 0, 0, 0, -1, 1}; // маска без повороту: (s, 1−t)
            GLES20.glUniform3f(compose.u("uMA"), mm[0], mm[1], mm[2]);
            GLES20.glUniform3f(compose.u("uMB"), mm[3], mm[4], mm[5]);
            GLES20.glUniform1f(compose.u("uScene"), bg.isBlur() ? 0f : 1f);
            float fa = frame.getRotatedWidth() / (float) frame.getRotatedHeight(), sa = sceneW / (float) Math.max(1, sceneH);
            GLES20.glUniform2f(compose.u("uSceneScale"), sa > fa ? fa / sa : 1f, sa > fa ? 1f : sa / fa);
            fullQuad(compose);
            bindTex(2, 0);
            bindTex(1, 0);
            bindTex(0, 0);
        } else {
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, slot.fb.getFrameBufferId());
            if (oes) drawer.drawOes(tb.getTextureId(), m, w, h, 0, 0, w, h);
            else drawer.drawRgb(tb.getTextureId(), m, w, h, 0, 0, w, h);
        }

        if (mask != null) drawMask(frame, w, h);
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
        GLES20.glUseProgram(0);
        GLES20.glFinish(); // кадр має бути домальований, перш ніж його візьме кодек в іншому контексті

        slot.busy.set(true);
        TextureBufferImpl out = new TextureBufferImpl(w, h, VideoFrame.TextureBuffer.Type.RGB, slot.fb.getTextureId(),
                new Matrix(), gl, yuv, () -> slot.busy.set(false));
        return new VideoFrame(out, frame.getRotation(), frame.getTimestampNs());
    }

    /**
     * Координати кадру (s, t; t — угору) → вертикальні координати (a — праворуч, b — донизу), як дві трійки
     * {A0, A1, A2, B0, B1, B2}: a = A0·s + A1·t + A2, b = B0·s + B1·t + B2.
     */
    private static float[] uprightMap(int rot) {
        switch (rot) {
            case 90: return new float[]{0, 1, 0, 1, 0, 0};
            case 180: return new float[]{-1, 0, 1, 0, 1, 0};
            case 270: return new float[]{0, -1, 1, -1, 0, 1};
            default: return new float[]{1, 0, 0, 0, -1, 1};
        }
    }

    // ═════════════ Маска: частини, анімації, частинки ═════════════

    private void drawMask(VideoFrame frame, int w, int h) {
        long ns = frame.getTimestampNs();
        if (startNs == 0) startNs = ns;
        float dt = lastNs == 0 ? 0.033f : Math.max(0f, Math.min(0.1f, (ns - lastNs) / 1e9f));
        lastNs = ns;
        t = (ns - startNs) / 1e9f;

        float uw = frame.getRotatedWidth(), uh = frame.getRotatedHeight();
        int rot = frame.getRotation();
        FaceState f = smoothed();
        boolean face = f != null && faceAlpha > 0.02f;

        GLES20.glViewport(0, 0, w, h);
        GLES20.glUseProgram(sticker.id);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA); // картинки з premultiplied alpha
        GLES20.glUniform1i(sticker.u("uTex"), 0);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);

        Geo g = face ? geo(f, uw, uh) : null;
        if (g != null) {
            // рух голови (для «пружинних» вушок)
            float vSide = 0f;
            if (!Float.isNaN(prevOx) && dt > 0) vSide = ((g.ox - prevOx) * g.cos + (g.oy - prevOy) * g.sin) / g.u / dt;
            prevOx = g.ox;
            prevOy = g.oy;
            List<FaceMasks.Part> parts = mask.parts;
            for (int i = 0; i < parts.size(); i++) drawPart(parts.get(i), i, f, g, vSide, dt, rot, w, h);
        } else {
            prevOx = Float.NaN;
        }
        updateParticles(f, g, dt, uw, uh, rot, w, h);

        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0);
        GLES20.glDisable(GLES20.GL_BLEND);
    }

    /** Система координат обличчя у пікселях вертикального кадру. */
    private static final class Geo {
        float ox, oy;          // між очима
        float cos, sin;        // напрямок лінії очей
        float u;               // ширина обличчя
        float sx;              // стискання вздовж очей при повороті голови
        float[] ax = new float[11], ay = new float[11];
    }

    private static Geo geo(FaceState f, float uw, float uh) {
        Geo g = new Geo();
        float lx = f.eyeLx * uw, ly = f.eyeLy * uh, rx = f.eyeRx * uw, ry = f.eyeRy * uh;
        g.ox = (lx + rx) / 2f;
        g.oy = (ly + ry) / 2f;
        double a = Math.atan2(ry - ly, rx - lx);
        g.cos = (float) Math.cos(a);
        g.sin = (float) Math.sin(a);
        g.u = Math.max(8f, f.width * uw);
        g.sx = (float) Math.max(0.6, Math.cos(Math.toRadians(f.yaw * 0.85)));
        set(g, FaceMasks.Anchor.EYE_L, lx, ly);
        set(g, FaceMasks.Anchor.EYE_R, rx, ry);
        set(g, FaceMasks.Anchor.EYE_MID, g.ox, g.oy);
        set(g, FaceMasks.Anchor.NOSE, f.noseX * uw, f.noseY * uh);
        set(g, FaceMasks.Anchor.MOUTH_TOP, f.mouthTopX * uw, f.mouthTopY * uh);
        set(g, FaceMasks.Anchor.MOUTH_BOTTOM, f.mouthBotX * uw, f.mouthBotY * uh);
        set(g, FaceMasks.Anchor.MOUTH, (f.mouthTopX + f.mouthBotX) / 2f * uw, (f.mouthTopY + f.mouthBotY) / 2f * uh);
        set(g, FaceMasks.Anchor.FOREHEAD, f.foreheadX * uw, f.foreheadY * uh);
        set(g, FaceMasks.Anchor.CHEEK_L, f.cheekLx * uw, f.cheekLy * uh);
        set(g, FaceMasks.Anchor.CHEEK_R, f.cheekRx * uw, f.cheekRy * uh);
        set(g, FaceMasks.Anchor.SCREEN_TOP, uw / 2f, 0f);
        return g;
    }

    private static void set(Geo g, FaceMasks.Anchor a, float x, float y) {
        g.ax[a.ordinal()] = x;
        g.ay[a.ordinal()] = y;
    }

    private void drawPart(FaceMasks.Part p, int i, FaceState f, Geo g, float vSide, float dt, int rot, int w, int h) {
        Integer tex = sprites.get(p.sprite);
        if (tex == null) return;
        float sw = p.w, sh = p.h, dx = p.dx, dy = p.dy, extra = 0f, alpha = p.alpha;
        switch (p.anim) {
            case SWAY: {
                // пружина: голова рухається вбік — вушко відстає й гойдається; плюс легке «дихання»
                float acc = -70f * swayAng[i] - 7f * swayVel[i] - vSide * 1100f;
                swayVel[i] += acc * dt;
                swayAng[i] = Math.max(-40f, Math.min(40f, swayAng[i] + swayVel[i] * dt));
                extra = swayAng[i] + (float) Math.sin(t * 1.7 + i) * 2.2f;
                break;
            }
            case BOB:
                dy += (float) Math.sin(t * 2.2) * 0.025f;
                extra = (float) Math.sin(t * 1.3) * 3f;
                break;
            case PULSE: {
                float s = 1f + 0.08f * (float) Math.sin(t * 5.5);
                sw *= s; sh *= s;
                alpha *= 0.85f + 0.15f * (float) Math.sin(t * 5.5);
                break;
            }
            case TONGUE: {
                float o = f.mouthOpen;
                if (o < 0.06f) return;
                sh *= 0.25f + 0.75f * o;
                alpha *= Math.min(1f, o * 3f);
                break;
            }
            case SCAN:
                dy += (float) Math.sin(t * 2.4) * 0.11f;
                alpha *= 0.8f;
                break;
            case GLOW_BROWS: {
                float b = f.browRaise;
                float s = 0.8f + 0.55f * b;
                sw *= s; sh *= s;
                alpha *= Math.min(1f, 0.3f + 0.75f * b + 0.1f * (float) Math.sin(t * 7));
                break;
            }
            case POP_SMILE: {
                float s = f.smile;
                if (s < 0.06f) return;
                float k = s * (1f + 0.1f * (float) Math.sin(t * 8));
                sw *= k; sh *= k;
                break;
            }
            case BLUSH_SMILE:
                alpha *= 0.35f + 0.65f * f.smile;
                break;
            default:
                break;
        }
        int a = p.anchor.ordinal();
        float u = g.u;
        float x = g.ax[a] + (g.cos * dx * g.sx - g.sin * dy) * u;
        float y = g.ay[a] + (g.sin * dx * g.sx + g.cos * dy) * u;
        double ang = Math.atan2(g.sin, g.cos) + Math.toRadians(p.rot + extra);
        sprite(tex, x, y, sw * u * g.sx, sh * u, p.px, p.py, (float) ang, p.flip, alpha * Math.min(1f, faceAlpha), rot, w, h);
    }

    private void updateParticles(FaceState f, Geo g, float dt, float uw, float uh, int rot, int w, int h) {
        List<FaceMasks.Emitter> em = mask.emitters;
        for (int i = 0; i < em.size() && i < spawnAcc.length; i++) {
            FaceMasks.Emitter e = em.get(i);
            boolean screen = e.anchor == FaceMasks.Anchor.SCREEN_TOP;
            if (!screen && g == null) { spawnAcc[i] = 0; continue; }
            float level = 1f;
            if (f == null && e.trigger != FaceMasks.Trigger.ALWAYS) level = 0f;
            else switch (e.trigger) {
                case MOUTH_OPEN: level = f.mouthOpen < 0.3f ? 0f : f.mouthOpen; break;
                case SMILE: level = f.smile < 0.45f ? 0f : f.smile; break;
                case BROWS: level = f.browRaise < 0.45f ? 0f : f.browRaise; break;
                default: break;
            }
            spawnAcc[i] += e.rate * level * dt;
            float u = screen ? uw * 0.5f : g.u;
            float cos = screen ? 1f : g.cos, sin = screen ? 0f : g.sin;
            while (spawnAcc[i] >= 1f && particles.size() < MAX_PARTICLES) {
                spawnAcc[i] -= 1f;
                Particle p = new Particle();
                p.sprite = e.sprite;
                if (screen) {
                    p.x = rnd.nextFloat() * uw;
                    p.y = -e.size * u;
                } else {
                    int a = e.anchor.ordinal();
                    float ox = e.dx + (rnd.nextFloat() - 0.5f) * e.spreadX;
                    p.x = g.ax[a] + (cos * ox * g.sx - sin * e.dy) * u;
                    p.y = g.ay[a] + (sin * ox * g.sx + cos * e.dy) * u;
                }
                double th = Math.toRadians(e.dir + (rnd.nextFloat() * 2f - 1f) * e.spread);
                float sp = e.speed * u * (0.7f + 0.6f * rnd.nextFloat());
                // напрямок у системі обличчя: 0° — донизу (−sin, cos), 90° — праворуч (cos, sin)
                float dxn = (float) (Math.cos(th) * -sin + Math.sin(th) * cos);
                float dyn = (float) (Math.cos(th) * cos + Math.sin(th) * sin);
                p.vx = dxn * sp;
                p.vy = dyn * sp;
                p.size = e.size * u * (1f + (rnd.nextFloat() * 2f - 1f) * e.sizeVar);
                p.grow = e.grow;
                p.life = e.life * (0.8f + 0.4f * rnd.nextFloat());
                p.rot = rnd.nextFloat() * 360f;
                p.spin = (rnd.nextFloat() * 2f - 1f) * e.spin;
                p.gravity = e.gravity * u;
                particles.add(p);
            }
            if (spawnAcc[i] > 3f) spawnAcc[i] = 0f;
        }
        for (int i = particles.size() - 1; i >= 0; i--) {
            Particle p = particles.get(i);
            p.age += dt;
            if (p.age >= p.life || p.y > uh + p.size * 3 || p.x < -p.size * 4 || p.x > uw + p.size * 4) {
                particles.remove(i);
                continue;
            }
            p.vy += p.gravity * dt;
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            p.rot += p.spin * dt;
            Integer tex = sprites.get(p.sprite);
            if (tex == null) continue;
            float k = p.age / p.life;
            float s = p.size * (1f + (p.grow - 1f) * k);
            float a = Math.min(1f, p.age / 0.12f) * (k > 0.6f ? (1f - k) / 0.4f : 1f);
            sprite(tex, p.x, p.y, s, s, 0.5f, 0.5f, (float) Math.toRadians(p.rot), false, a, rot, w, h);
        }
    }

    /**
     * Спрайт у вертикальному кадрі: точка pivot (px, py картинки) у (x, y), розмір sw×sh, поворот ang.
     * Кути перераховуються в координати буфера камери (до повороту) і в координати framebuffer.
     */
    private void sprite(int tex, float x, float y, float sw, float sh, float px, float py, float ang,
                        boolean flip, float alpha, int rot, int w, int h) {
        if (alpha <= 0.01f || sw <= 0 || sh <= 0) return;
        float c = (float) Math.cos(ang), s = (float) Math.sin(ang);
        quad.clear();
        for (int k = 0; k < 4; k++) {
            float cx = (k & 1), cy = (k >> 1);                   // 0,0 · 1,0 · 0,1 · 1,1
            float lx = (cx - px) * sw, ly = (cy - py) * sh;
            float ux = x + lx * c - ly * s, uy = y + lx * s + ly * c;
            float bx, by;
            switch (rot) {
                case 90: bx = uy; by = h - ux; break;
                case 180: bx = w - ux; by = h - uy; break;
                case 270: bx = w - uy; by = ux; break;
                default: bx = ux; by = uy; break;
            }
            quad.put(bx / w * 2f - 1f).put(1f - by / h * 2f).put(flip ? 1f - cx : cx).put(cy);
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex);
        GLES20.glUniform1f(sticker.u("uAlpha"), Math.min(1f, alpha));
        drawQuad(sticker);
    }

    /** Плавне наближення до останнього результату; обличчя зникло — маска м'яко згасає. */
    private FaceState smoothed() {
        FaceState tg;
        long at;
        synchronized (lock) { tg = target; at = targetAt; }
        boolean fresh = tg != null && SystemClock.elapsedRealtime() - at < FACE_LOST_MS;
        if (!fresh) {
            faceAlpha = Math.max(0f, faceAlpha - 0.1f);
            return cur;
        }
        if (cur == null || Math.abs(cur.noseX - tg.noseX) > 0.25f || Math.abs(cur.noseY - tg.noseY) > 0.25f
                || Math.abs(cur.width - tg.width) > 0.2f) {
            cur = tg.copy(); // стрибок (інше обличчя, різкий рух) — одразу туди
        } else {
            cur.approach(tg, 0.5f);
        }
        faceAlpha = Math.min(1f, faceAlpha + 0.2f);
        return cur;
    }

    // ═════════════ Розпізнавання ═════════════

    private void analyze(VideoFrame frame, VideoFrame.TextureBuffer tb) {
        long now = SystemClock.elapsedRealtime();
        boolean wantFace = mask != null && detector != null && !faceBusy && now - lastFace >= DETECT_MIN_GAP_MS;
        boolean wantSeg = bg != null && segmenter != null && !segBusy && now - lastSeg >= DETECT_MIN_GAP_MS;
        if (!wantFace && !wantSeg) return;
        int w = tb.getWidth(), h = tb.getHeight();
        int dw = Math.min(DETECT_WIDTH, w) & ~1;
        int dh = Math.max(2, Math.round(h * dw / (float) w)) & ~1;
        VideoFrame.Buffer scaled = tb.cropAndScale(0, 0, w, h, dw, dh);
        VideoFrame.I420Buffer i420 = scaled.toI420(); // невелика копія з GPU — одна на обидва розпізнавання
        scaled.release();
        if (i420 == null) return;
        byte[] nv21;
        try {
            nv21 = toNv21(i420, dw, dh);
        } finally {
            i420.release();
        }
        int rot = frame.getRotation();
        boolean upright = rot % 180 == 0;
        int upW = upright ? dw : dh, upH = upright ? dh : dw;
        InputImage img = InputImage.fromByteArray(nv21, dw, dh, rot, InputImage.IMAGE_FORMAT_NV21);
        if (wantFace) {
            lastFace = now;
            faceBusy = true;
            try {
                detector.process(img)
                        .addOnSuccessListener(faceThread, faces -> onFaces(faces, upW, upH))
                        .addOnFailureListener(faceThread, this::onFailure)
                        .addOnCompleteListener(faceThread, x -> faceBusy = false);
            } catch (Throwable t) {
                faceBusy = false;
            }
        }
        if (wantSeg) {
            lastSeg = now;
            segBusy = true;
            try {
                segmenter.process(img)
                        .addOnSuccessListener(segThread, m -> onSegment(m, dw, dh, upW, upH))
                        .addOnFailureListener(segThread, this::onFailure)
                        .addOnCompleteListener(segThread, x -> segBusy = false);
            } catch (Throwable t) {
                segBusy = false;
            }
        }
    }

    private void onFaces(List<Face> faces, int upW, int upH) {
        Face best = null;
        int bestArea = 0;
        for (Face f : faces) {
            Rect r = f.getBoundingBox();
            int a = r.width() * r.height();
            if (a > bestArea) { bestArea = a; best = f; }
        }
        if (best == null) return; // нікого — маска згасне сама
        FaceState s = FaceState.from(best, upW, upH);
        synchronized (lock) {
            target = s;
            targetAt = SystemClock.elapsedRealtime();
        }
    }

    /** Маска впевненості «це людина» (0…1) → байти; згладжуємо з попередньою, щоб край не тремтів. */
    private void onSegment(SegmentationMask m, int dw, int dh, int upW, int upH) {
        int mw = m.getWidth(), mh = m.getHeight();
        FloatBuffer fb = m.getBuffer().order(ByteOrder.nativeOrder()).asFloatBuffer();
        byte[] out = new byte[mw * mh];
        byte[] prev;
        synchronized (lock) { prev = segMask != null && segW == mw && segH == mh ? segMask : null; }
        for (int i = 0; i < out.length && fb.hasRemaining(); i++) {
            int v = Math.round(Math.max(0f, Math.min(1f, fb.get())) * 255f);
            if (prev != null) v = (v * 2 + (prev[i] & 0xFF)) / 3;
            out[i] = (byte) v;
        }
        // маска або в координатах вертикального кадру, або (як вхід) без повороту — визначаємо за розміром
        boolean upright = mw == upW && mh == upH && !(upW == dw && upH == dh);
        synchronized (lock) {
            segMask = out;
            segW = mw;
            segH = mh;
            segUpright = upright;
            segFresh = true;
        }
    }

    private void uploadSegMask() {
        byte[] data;
        int mw, mh;
        synchronized (lock) {
            if (!segFresh || segMask == null) return;
            segFresh = false;
            data = segMask;
            mw = segW;
            mh = segH;
        }
        if (maskTex == 0) {
            int[] t = new int[1];
            GLES20.glGenTextures(1, t, 0);
            maskTex = t[0];
        }
        ByteBuffer bb = ByteBuffer.allocateDirect(data.length);
        bb.put(data).position(0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, maskTex);
        params();
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, mw, mh, 0, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, bb);
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 4);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0);
        segReady = true;
    }

    private void onFailure(Exception e) {
        if (unavailableReported) return;
        unavailableReported = true;
        if (status != null) main.post(status::onUnavailable);
    }

    private static byte[] toNv21(VideoFrame.I420Buffer b, int w, int h) {
        int cw = (w + 1) / 2, ch = (h + 1) / 2;
        byte[] out = new byte[w * h + 2 * cw * ch];
        ByteBuffer y = b.getDataY(), u = b.getDataU(), v = b.getDataV();
        int sy = b.getStrideY(), su = b.getStrideU(), sv = b.getStrideV();
        for (int row = 0; row < h; row++) {
            int base = row * sy;
            for (int col = 0; col < w; col++) out[row * w + col] = y.get(base + col);
        }
        int o = w * h;
        for (int row = 0; row < ch; row++) {
            for (int col = 0; col < cw; col++) {
                out[o++] = v.get(row * sv + col);
                out[o++] = u.get(row * su + col);
            }
        }
        return out;
    }

    // ═════════════ Звільнення ═════════════

    /** Лише на GL-потоці (SurfaceTextureHelper), до його dispose(). */
    void releaseGl() {
        if (released) return;
        released = true;
        mask = null;
        bg = null;
        for (int tex : sprites.values()) GLES20.glDeleteTextures(1, new int[]{tex}, 0);
        sprites.clear();
        if (sceneTex != 0) GLES20.glDeleteTextures(1, new int[]{sceneTex}, 0);
        if (maskTex != 0) GLES20.glDeleteTextures(1, new int[]{maskTex}, 0);
        sceneTex = maskTex = 0;
        for (int i = 0; i < SLOTS; i++) {
            if (slots[i] != null) { slots[i].fb.release(); slots[i] = null; }
        }
        for (GlTextureFrameBuffer fb : new GlTextureFrameBuffer[]{base, small1, small2}) if (fb != null) fb.release();
        base = small1 = small2 = null;
        for (Prog p : new Prog[]{sticker, blur, compose}) if (p != null) p.release();
        sticker = blur = compose = null;
        if (drawer != null) { drawer.release(); drawer = null; }
        if (yuv != null) { yuv.release(); yuv = null; }
        if (detector != null) { try { detector.close(); } catch (Throwable ignored) { } detector = null; }
        if (segmenter != null) { try { segmenter.close(); } catch (Throwable ignored) { } segmenter = null; }
        faceThread.shutdown();
        segThread.shutdown();
    }
}
