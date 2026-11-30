package com.linkup.linkupmobile.call;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.os.Handler;
import android.os.Looper;
import android.view.TextureView;

import androidx.annotation.NonNull;

import org.webrtc.EglBase;
import org.webrtc.EglRenderer;
import org.webrtc.GlRectDrawer;
import org.webrtc.VideoFrame;
import org.webrtc.VideoSink;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Відео WebRTC у {@link TextureView}. На відміну від SurfaceViewRenderer, це звичайний view:
 * обрізається заокругленою рамкою (clipToOutline), рухається, масштабується й анімується разом
 * з батьком — потрібно для свого відео у віконці, яке можна перетягувати.
 * Заповнює view без смуг (як SCALE_ASPECT_FILL): зайве по краях обрізається.
 */
public final class TextureViewRenderer extends TextureView implements VideoSink, TextureView.SurfaceTextureListener {

    /** Розмір кадру (з урахуванням повороту) — щоб віконце мало ті ж пропорції, що й камера. */
    public interface FrameSize { void onFrameSize(int width, int height); }

    private final EglRenderer egl = new EglRenderer("lu-local");
    private final Handler main = new Handler(Looper.getMainLooper());
    private FrameSize frameSize;
    private boolean initialized;
    private int lastW, lastH;

    public TextureViewRenderer(Context c) {
        super(c);
        setSurfaceTextureListener(this);
        // Непрозорий: на частині телефонів (Xiaomi / HyperOS) прозорий TextureView з кадрами WebRTC
        // виходив повністю невидимим — співрозмовник бачив камеру, а своє віконце лишалось порожнім.
        // Заокруглені кути однаково дає рамка-батько (clipToOutline).
        setOpaque(true);
    }

    public void init(EglBase.Context shared, FrameSize listener) {
        if (initialized) return;
        frameSize = listener;
        egl.init(shared, EglBase.CONFIG_PLAIN, new GlRectDrawer());
        initialized = true;
        SurfaceTexture st = getSurfaceTexture();
        if (st != null) egl.createEglSurface(st);
    }

    public void setMirror(boolean mirror) { egl.setMirror(mirror); }

    public void release() {
        if (!initialized) return;
        initialized = false;
        egl.release();
    }

    @Override
    public void onFrame(VideoFrame frame) {
        int w = frame.getRotatedWidth(), h = frame.getRotatedHeight();
        if (w != lastW || h != lastH) {
            lastW = w;
            lastH = h;
            FrameSize l = frameSize;
            if (l != null) main.post(() -> l.onFrameSize(w, h));
        }
        egl.onFrame(frame);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        int w = right - left, h = bottom - top;
        if (w > 0 && h > 0) egl.setLayoutAspectRatio(w / (float) h); // заповнити без смуг
    }

    @Override
    public void onSurfaceTextureAvailable(@NonNull SurfaceTexture st, int w, int h) {
        if (initialized) egl.createEglSurface(st);
    }

    @Override
    public void onSurfaceTextureSizeChanged(@NonNull SurfaceTexture st, int w, int h) { }

    @Override
    public boolean onSurfaceTextureDestroyed(@NonNull SurfaceTexture st) {
        // поверхню треба звільнити на потоці рендера, перш ніж система її знищить
        CountDownLatch done = new CountDownLatch(1);
        egl.releaseEglSurface(done::countDown);
        try { done.await(500, TimeUnit.MILLISECONDS); } catch (InterruptedException ignored) { }
        return true;
    }

    @Override
    public void onSurfaceTextureUpdated(@NonNull SurfaceTexture st) { }
}
