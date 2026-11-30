package com.linkup.linkupmobile.data.api;

import com.linkup.linkupmobile.utils.L;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;

import okhttp3.Call;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Завантаження файлів у Cloudinary через підписаний запит (як CloudinaryService на десктопі).
 * Підпис видає Edge Function "upload" (потрібна сесія); api_secret ніколи не потрапляє в додаток.
 */
public final class CloudinaryUploader {

    /** Логічні папки, дозволені сервером. */
    public static final String FOLDER_CHAT = "chat-files";
    public static final String FOLDER_AVATARS = "avatars";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private CloudinaryUploader() { }

    public interface UploadCallback {
        void onSuccess(@NonNull String secureUrl);
        void onError(@NonNull String message);
    }

    public static void upload(byte[] data, String fileName, String mimeType, String folder, UploadCallback cb) {
        upload(data, fileName, mimeType, folder, false, cb);
    }

    /** Рухомий GIF (аватар, банер): як картинка; до 10 МБ його вже стискає GifShrink. */
    public static void uploadAnimated(byte[] data, String fileName, String folder, UploadCallback cb) {
        upload(data, fileName, "image/gif", folder, false, cb);
    }

    /** Скільки байтів уже пішло (будь-який потік). */
    public interface Progress { void on(long sent, long total); }

    /** video — як на десктопі: перекодування в MP4 (H.264), щоб відео грало всюди. */
    public static void upload(byte[] data, String fileName, String mimeType, String folder, boolean video, UploadCallback cb) {
        upload(data, fileName, mimeType, folder, video, null, cb);
    }

    public static void upload(byte[] data, String fileName, String mimeType, String folder, boolean video, Progress progress, UploadCallback cb) {
        EdgeClient.action(EdgeClient.FN_UPLOAD, "sign", new EdgeClient.ResultCallback() {
            @Override
            public void onSuccess(@NonNull JsonObject sig) {
                sendToCloudinary(data, fileName, mimeType, sig, video, video ? "video" : "auto", progress, cb);
            }

            @Override
            public void onError(int status, @NonNull String error) {
                cb.onError(L.t("Не вдалося отримати підпис: ") + error);
            }
        }, "folder", folder, "video", video);
    }

    /** Тіло запиту, що рахує надіслані байти (прогрес великих файлів). */
    private static final class Counting extends RequestBody {
        private final RequestBody d;
        private final Progress p;

        Counting(RequestBody d, Progress p) { this.d = d; this.p = p; }

        @Override public MediaType contentType() { return d.contentType(); }

        @Override public long contentLength() throws IOException { return d.contentLength(); }

        @Override public void writeTo(@NonNull okio.BufferedSink sink) throws IOException {
            final long total = contentLength();
            okio.BufferedSink counted = okio.Okio.buffer(new okio.ForwardingSink(sink) {
                long sent;
                @Override public void write(@NonNull okio.Buffer src, long n) throws IOException {
                    super.write(src, n);
                    sent += n;
                    p.on(sent, total);
                }
            });
            d.writeTo(counted);
            counted.flush();
        }
    }

    private static void sendToCloudinary(byte[] data, String fileName, String mimeType, JsonObject sig, boolean video, String resource, Progress progress, UploadCallback cb) {
        String cloudName = EdgeClient.str(sig, "cloudName");
        if (cloudName == null) {
            cb.onError(L.t("Cloudinary не налаштовано на сервері"));
            return;
        }

        MultipartBody.Builder mb = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("api_key", String.valueOf(EdgeClient.str(sig, "apiKey")))
                .addFormDataPart("timestamp", String.valueOf(EdgeClient.str(sig, "timestamp")))
                .addFormDataPart("signature", String.valueOf(EdgeClient.str(sig, "signature")))
                .addFormDataPart("folder", String.valueOf(EdgeClient.str(sig, "folder")));
        if (video) {
            mb.addFormDataPart("eager", String.valueOf(EdgeClient.str(sig, "eager")));
            mb.addFormDataPart("eager_async", String.valueOf(EdgeClient.str(sig, "eagerAsync")));
        }
        RequestBody body = mb.addFormDataPart("file", fileName, RequestBody.create(data, MediaType.parse(mimeType))).build();
        if (progress != null) body = new Counting(body, progress);

        Request request = new Request.Builder()
                .url("https://api.cloudinary.com/v1_1/" + cloudName + "/" + resource + "/upload")
                .post(body)
                .build();

        EdgeClient.http().newCall(request).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException e) {
                MAIN.post(() -> cb.onError(L.t("Мережа: ") + e.getMessage()));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                try {
                    String raw = response.body() != null ? response.body().string() : "";
                    if (!response.isSuccessful()) {
                        // Cloudinary пояснює причину: { "error": { "message": "File size too large…" } }
                        String why = null;
                        try {
                            JsonObject e = JsonParser.parseString(raw).getAsJsonObject().getAsJsonObject("error");
                            if (e != null) why = EdgeClient.str(e, "message");
                        } catch (Exception ignored) { }
                        final String msg = "Cloudinary " + response.code() + (why != null ? ": " + why : "");
                        android.util.Log.w("Cloudinary", msg);
                        MAIN.post(() -> cb.onError(msg));
                        return;
                    }
                    JsonObject json = JsonParser.parseString(raw).getAsJsonObject();
                    String url = null;
                    if (video && json.has("eager") && json.get("eager").isJsonArray() && json.getAsJsonArray("eager").size() > 0
                            && json.getAsJsonArray("eager").get(0).isJsonObject())
                        url = EdgeClient.str(json.getAsJsonArray("eager").get(0).getAsJsonObject(), "secure_url");
                    if (url == null) url = EdgeClient.str(json, "secure_url");
                    final String fu = url;
                    if (fu == null) {
                        MAIN.post(() -> cb.onError(L.t("Cloudinary не повернув посилання")));
                    } else {
                        MAIN.post(() -> cb.onSuccess(fu));
                    }
                } catch (Exception e) {
                    MAIN.post(() -> cb.onError(L.t("Помилка відповіді Cloudinary")));
                } finally {
                    response.close();
                }
            }
        });
    }
}
