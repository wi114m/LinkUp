package com.linkup.linkupmobile.utils;

import android.content.Context;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.annotation.OptIn;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.Presentation;
import androidx.media3.transformer.Composition;
import androidx.media3.transformer.DefaultEncoderFactory;
import androidx.media3.transformer.EditedMediaItem;
import androidx.media3.transformer.Effects;
import androidx.media3.transformer.ExportException;
import androidx.media3.transformer.ExportResult;
import androidx.media3.transformer.Transformer;
import androidx.media3.transformer.VideoEncoderSettings;

import java.io.File;
import java.util.Collections;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Стиснення відео перед надсиланням (сховище — 1 ГБ на всіх): H.264 720p за коротшою стороною,
 * ~1,2 Мбіт/с, звук AAC. Хвилина відео з камери — ≈ 9 МБ замість 50–150.
 * Блокує потік, що викликав (кличемо з фонового), саме перекодування йде на окремому Looper.
 */
@OptIn(markerClass = UnstableApi.class)
public final class VideoCompressor {

    private static final String TAG = "VideoCompressor";
    private static final int SHORT_SIDE = 720;
    private static final int VIDEO_BITRATE = 1_200_000;
    private static final long TIMEOUT_MIN = 6;

    private VideoCompressor() { }

    /** Стиснутий файл у кеші (видалити після надсилання) або null — тоді надсилаємо оригінал. */
    @Nullable
    public static File compress(Context context, Uri source) {
        final Context app = context.getApplicationContext();
        int[] size = targetSize(app, source);
        File dir = new File(app.getCacheDir(), "video_out");
        if (!dir.isDirectory() && !dir.mkdirs()) return null;
        final File out = new File(dir, "v_" + System.currentTimeMillis() + ".mp4");

        HandlerThread thread = new HandlerThread("video-compress");
        thread.start();
        final CountDownLatch done = new CountDownLatch(1);
        final AtomicBoolean ok = new AtomicBoolean(false);
        final Transformer[] holder = new Transformer[1];
        new Handler(thread.getLooper()).post(() -> {
            try {
                Transformer t = new Transformer.Builder(app)
                        .setLooper(thread.getLooper())
                        .setVideoMimeType(MimeTypes.VIDEO_H264)
                        .setAudioMimeType(MimeTypes.AUDIO_AAC)
                        .setEncoderFactory(new DefaultEncoderFactory.Builder(app)
                                .setRequestedVideoEncoderSettings(new VideoEncoderSettings.Builder()
                                        .setBitrate(VIDEO_BITRATE).build())
                                .setEnableFallback(true)
                                .build())
                        .addListener(new Transformer.Listener() {
                            @Override public void onCompleted(Composition composition, ExportResult result) {
                                ok.set(true);
                                done.countDown();
                            }

                            @Override public void onError(Composition composition, ExportResult result, ExportException e) {
                                Log.w(TAG, "export failed", e);
                                done.countDown();
                            }
                        })
                        .build();
                holder[0] = t;
                EditedMediaItem.Builder item = new EditedMediaItem.Builder(MediaItem.fromUri(source));
                if (size != null) {
                    item.setEffects(new Effects(Collections.emptyList(), Collections.singletonList(
                            Presentation.createForWidthAndHeight(size[0], size[1], Presentation.LAYOUT_SCALE_TO_FIT))));
                }
                t.start(item.build(), out.getAbsolutePath());
            } catch (Throwable e) {
                Log.w(TAG, "start failed", e);
                done.countDown();
            }
        });
        try {
            if (!done.await(TIMEOUT_MIN, TimeUnit.MINUTES)) {
                Log.w(TAG, "timeout");
                new Handler(thread.getLooper()).post(() -> { if (holder[0] != null) holder[0].cancel(); });
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            thread.quitSafely();
        }
        if (ok.get() && out.length() > 0) return out;
        //noinspection ResultOfMethodCallIgnored
        out.delete();
        return null;
    }

    /** Розмір кадру після стиснення (коротша сторона — 720) або null, якщо зменшувати не треба. */
    @Nullable
    private static int[] targetSize(Context c, Uri source) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(c, source);
            int w = parse(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int h = parse(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            int rot = parse(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION));
            if (w <= 0 || h <= 0) return null;
            if (rot == 90 || rot == 270) { int t = w; w = h; h = t; } // як буде видно на екрані
            int shortSide = Math.min(w, h);
            if (shortSide <= SHORT_SIDE) return null;
            float k = SHORT_SIDE / (float) shortSide;
            return new int[]{even(Math.round(w * k)), even(Math.round(h * k))};
        } catch (Throwable t) {
            return null;
        } finally {
            try { r.release(); } catch (Throwable ignored) { }
        }
    }

    private static int parse(@Nullable String s) {
        try { return s == null ? 0 : Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return 0; }
    }

    private static int even(int v) { return v % 2 == 0 ? v : v + 1; }
}
