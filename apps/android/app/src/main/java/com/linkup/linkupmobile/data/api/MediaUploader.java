package com.linkup.linkupmobile.data.api;

import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import androidx.annotation.NonNull;

import com.google.gson.JsonObject;
import com.linkup.linkupmobile.utils.L;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okio.Buffer;
import okio.BufferedSink;
import okio.ForwardingSink;
import okio.Okio;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Завантаження файлів у сховище LinkUp (Supabase Storage, бакет «media») напряму з телефона.
 * Edge Function "upload" (дія presign, потрібна сесія) перевіряє тип, розмір і вільне місце та видає
 * одноразове підписане посилання; ключі сховища ніколи не потрапляють у додаток.
 */
public final class MediaUploader {

    /** Логічні папки, дозволені сервером. */
    public static final String FOLDER_CHAT = "chat-files";
    public static final String FOLDER_AVATARS = "avatars";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService POSTERS = Executors.newSingleThreadExecutor();

    private MediaUploader() { }

    public interface UploadCallback {
        void onSuccess(@NonNull String secureUrl);
        void onError(@NonNull String message);
    }

    /** Скільки байтів уже пішло (будь-який потік). */
    public interface Progress { void on(long sent, long total); }

    public static void upload(byte[] data, String fileName, String mimeType, String folder, UploadCallback cb) {
        upload(data, fileName, mimeType, folder, false, null, cb);
    }

    /** Рухомий GIF (аватар, банер): як картинка; до 5 МБ його вже стискає GifShrink. */
    public static void uploadAnimated(byte[] data, String fileName, String folder, UploadCallback cb) {
        upload(data, fileName, "image/gif", folder, false, null, cb);
    }

    public static void upload(byte[] data, String fileName, String mimeType, String folder, boolean video, UploadCallback cb) {
        upload(data, fileName, mimeType, folder, video, null, cb);
    }

    /** video лишено для сумісності викликів: файл іде як є (обкладинку додає {@link #uploadVideoPoster}). */
    public static void upload(byte[] data, String fileName, String mimeType, String folder, boolean video, Progress progress, UploadCallback cb) {
        EdgeClient.action(EdgeClient.FN_UPLOAD, "presign", new EdgeClient.ResultCallback() {
            @Override
            public void onSuccess(@NonNull JsonObject p) {
                put(data, p, progress, cb);
            }

            @Override
            public void onError(int status, @NonNull String error) {
                cb.onError(explain(status, error));
            }
        }, "folder", folder, "mime", mimeType, "size", data.length);
    }

    /**
     * Кадр-обкладинка для щойно завантаженого відео: лягає поруч, під тим самим ім'ям з .jpg
     * (так її знаходить {@link MediaInfo#videoThumb}). Без обкладинки відео все одно грає — помилки мовчки.
     */
    public static void uploadVideoPoster(Context c, Uri localVideo, String videoUrl, String folder) {
        if (localVideo == null || videoUrl == null) return;
        final Context app = c.getApplicationContext();
        POSTERS.execute(() -> {
            byte[] jpg = posterJpeg(app, localVideo);
            if (jpg == null) return;
            MAIN.post(() -> EdgeClient.action(EdgeClient.FN_UPLOAD, "presign", new EdgeClient.ResultCallback() {
                @Override public void onSuccess(@NonNull JsonObject p) {
                    put(jpg, p, null, new UploadCallback() {
                        @Override public void onSuccess(@NonNull String url) { }
                        @Override public void onError(@NonNull String message) { Log.w("MediaUploader", "poster: " + message); }
                    });
                }
                @Override public void onError(int status, @NonNull String error) { Log.w("MediaUploader", "poster sign: " + error); }
            }, "folder", folder, "mime", "image/jpeg", "size", jpg.length, "posterFor", videoUrl));
        });
    }

    /** Перший виразний кадр відео → JPEG до 720px. */
    private static byte[] posterJpeg(Context c, Uri video) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(c, video);
            Bitmap b = r.getFrameAtTime(500_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if (b == null) b = r.getFrameAtTime();
            if (b == null) return null;
            int max = Math.max(b.getWidth(), b.getHeight());
            if (max > 720) {
                float k = 720f / max;
                Bitmap s = Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * k), Math.round(b.getHeight() * k), true);
                if (s != b) b.recycle();
                b = s;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG, 82, out);
            b.recycle();
            return out.toByteArray();
        } catch (Throwable t) {
            return null;
        } finally {
            try { r.release(); } catch (Throwable ignored) { }
        }
    }

    /** PUT файлу за підписаним посиланням (Content-Type — саме такий, як дав сервер). */
    private static void put(byte[] data, JsonObject p, Progress progress, UploadCallback cb) {
        String uploadUrl = EdgeClient.str(p, "uploadUrl");
        String publicUrl = EdgeClient.str(p, "publicUrl");
        JsonObject headers = EdgeClient.obj(p, "headers");
        String type = headers != null ? EdgeClient.str(headers, "Content-Type") : null;
        if (uploadUrl == null || publicUrl == null || type == null) {
            cb.onError(L.t("Сховище не налаштоване на сервері"));
            return;
        }
        RequestBody body = RequestBody.create(data, MediaType.get(type));
        if (progress != null) body = new Counting(body, progress);
        Request.Builder rb = new Request.Builder().url(uploadUrl).put(body);
        // Supabase Storage за шлюзом вимагає публічний anon-ключ (він і так у додатку); права дає токен у посиланні
        if (uploadUrl.startsWith(EdgeClient.SUPABASE_URL)) rb.header("apikey", EdgeClient.SUPABASE_ANON_KEY);
        Request request = rb.build();

        EdgeClient.files().newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                MAIN.post(() -> cb.onError(L.t("Мережа: ") + e.getMessage()));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try {
                    if (response.isSuccessful()) {
                        MAIN.post(() -> cb.onSuccess(publicUrl));
                        return;
                    }
                    // Supabase Storage пояснює причину в JSON: {"error":"Payload too large","message":"…"};
                    // S3-сумісні сховища — у XML: <Code>…</Code>
                    String raw = response.body() != null ? response.body().string() : "";
                    String why = null;
                    Matcher m = Pattern.compile("\"message\"\\s*:\\s*\"([^\"]+)\"").matcher(raw);
                    if (m.find()) why = m.group(1);
                    else {
                        Matcher x = Pattern.compile("<Code>([^<]+)</Code>").matcher(raw);
                        if (x.find()) why = x.group(1);
                    }
                    final String msg = response.code() == 413 ? L.t("Файл завеликий")
                            : L.t("Не вдалося завантажити файл (") + response.code() + (why != null ? ", " + why : "") + ")";
                    Log.w("MediaUploader", msg);
                    MAIN.post(() -> cb.onError(msg));
                } catch (Exception e) {
                    MAIN.post(() -> cb.onError(L.t("Не вдалося завантажити файл")));
                } finally {
                    response.close();
                }
            }
        });
    }

    /** Помилка дії presign — людською мовою. */
    private static String explain(int status, String error) {
        String e = error == null ? "" : error;
        if (e.contains("Unknown action")) return L.t("Сервер ще не оновлено для нового сховища");
        if (e.contains("R2 not configured")) return L.t("Сховище не налаштоване на сервері");
        if (status == 507 || e.contains("STORAGE_FULL")) return L.t("Сховище заповнене — медіа тимчасово не надсилаються");
        if (status == 413) return L.t("Файл завеликий");
        if (status == 429) return L.t("Забагато файлів поспіль — спробуйте за кілька хвилин");
        return L.t("Не вдалося отримати підпис: ") + e;
    }

    /** Тіло запиту, що рахує надіслані байти (прогрес великих файлів). */
    private static final class Counting extends RequestBody {
        private final RequestBody d;
        private final Progress p;

        Counting(RequestBody d, Progress p) { this.d = d; this.p = p; }

        @Override public MediaType contentType() { return d.contentType(); }

        @Override public long contentLength() throws IOException { return d.contentLength(); }

        @Override public void writeTo(@NonNull BufferedSink sink) throws IOException {
            final long total = contentLength();
            BufferedSink counted = Okio.buffer(new ForwardingSink(sink) {
                long sent;
                @Override public void write(@NonNull Buffer src, long n) throws IOException {
                    super.write(src, n);
                    sent += n;
                    p.on(sent, total);
                }
            });
            d.writeTo(counted);
            counted.flush();
        }
    }
}
