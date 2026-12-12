package edu.linkup.utils;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Flow;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Завантаження файлів у сховище LinkUp (Supabase Storage, бакет «media»).
 *
 * <ol>
 *   <li>Edge Function {@code upload}, дія {@code presign} ({@code folder, mime, size[, posterFor]}) видає
 *       одноразове посилання (2 години) — ключів сховища клієнт не знає.</li>
 *   <li>Файл іде туди PUT-запитом з {@code Content-Type} рівно як у відповіді; якщо посилання веде на сам
 *       Supabase — ще й з {@code apikey: <anon>} (цього вимагає шлюз; права дає токен у посиланні).</li>
 *   <li>У повідомлення/профіль записується {@code publicUrl}.</li>
 * </ol>
 * Ліміти сервера перевіряються до запиту, щоб не ганяти мережу даремно.
 */
public final class MediaUploader {

    private static final MediaUploader INSTANCE = new MediaUploader();
    private static final long MB = 1024L * 1024L;
    /** Папки, які приймає сервер. */
    private static final Set<String> FOLDERS = Set.of("chat-files", "avatars", "banners", "channels", "stickers", "linkup-chat-media");
    /** Заголовки, які HttpClient ставить сам (вручну — виняток). */
    private static final Set<String> RESTRICTED = Set.of("content-length", "host", "connection", "expect", "upgrade");

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final ObjectMapper json = new ObjectMapper();
    private static final ThreadLocal<String> LAST_ERROR = new ThreadLocal<>();

    private MediaUploader() {}

    public static MediaUploader getInstance() { return INSTANCE; }

    /** Помилка завантаження з поясненням для людини (його можна показувати як є). */
    public static final class UploadException extends Exception {
        public UploadException(String message) { super(message); }
    }

    /** Прогрес за відправленими байтами (викликається з фонового потоку). */
    @FunctionalInterface
    public interface Progress { void onProgress(long sentBytes, long totalBytes); }

    // ═══════════════════════════ API для викликачів ═══════════════════════════

    /**
     * Те саме API, що було в CloudinaryService: адреса файлу або null.
     * Пояснення помилки — у {@link #lastError()} (у тому ж потоці).
     */
    public String uploadFile(File file, String folder) {
        return uploadFile(file, folder, null);
    }

    public String uploadFile(File file, String folder, Progress progress) {
        LAST_ERROR.remove();
        try {
            return upload(file, folder, progress);
        } catch (UploadException e) {
            LAST_ERROR.set(e.getMessage());
            System.err.println("[upload] " + (file != null ? file.getName() : "null") + ": " + e.getMessage());
            return null;
        }
    }

    /** Пояснення останньої помилки {@link #uploadFile} у цьому потоці або null. */
    public static String lastError() { return LAST_ERROR.get(); }

    /** Завантажити файл; повертає publicUrl. */
    public String upload(File file, String folder, Progress progress) throws UploadException {
        if (file == null || !file.isFile()) throw new UploadException(tr("upload.err.no_file", "Файл не знайдено"));
        if (!FOLDERS.contains(folder)) throw new UploadException(tr("upload.err.bad_request", "Такий файл сервер не приймає"));
        String mime = mimeOf(file.getName());
        checkSize(file.length(), mime, false);
        return put(file, mime, presign("folder", folder, "mime", mime, "size", file.length()), progress);
    }

    /**
     * Обкладинка відео (JPEG до 3 МБ): сервер кладе її поруч із відео під тим самим ім'ям з .jpg.
     * @param videoPublicUrl publicUrl щойно завантаженого власного відео
     */
    public String uploadPoster(File jpeg, String videoPublicUrl) throws UploadException {
        if (jpeg == null || !jpeg.isFile()) throw new UploadException(tr("upload.err.no_file", "Файл не знайдено"));
        checkSize(jpeg.length(), "image/jpeg", true);
        return put(jpeg, "image/jpeg", presign("folder", "chat-files", "mime", "image/jpeg",
                "size", jpeg.length(), "posterFor", videoPublicUrl), null);
    }

    // ═══════════════════════════ ліміти й типи ═══════════════════════════

    /** MIME за розширенням; невідоме — application/octet-stream (ліміт 20 МБ). */
    public static String mimeOf(String fileName) {
        String n = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        String ext = n.lastIndexOf('.') >= 0 ? n.substring(n.lastIndexOf('.') + 1) : "";
        return switch (ext) {
            case "jpg", "jpeg", "jfif" -> "image/jpeg";
            case "png" -> "image/png";
            case "webp" -> "image/webp";
            case "heic" -> "image/heic";
            case "gif" -> "image/gif";
            case "mp4", "m4v" -> "video/mp4";
            case "mov" -> "video/quicktime";
            case "webm" -> "video/webm";
            case "3gp" -> "video/3gpp";
            case "m4a" -> "audio/mp4";
            case "aac" -> "audio/aac";
            case "mp3" -> "audio/mpeg";
            case "ogg" -> "audio/ogg";
            case "wav" -> "audio/wav";
            case "weba" -> "audio/webm";
            case "pdf" -> "application/pdf";
            case "zip" -> "application/zip";
            case "txt" -> "text/plain";
            default -> "application/octet-stream";
        };
    }

    /** Ліміт сервера в байтах для такого типу. */
    public static long limitFor(String mime, boolean poster) {
        if (poster) return 3 * MB;
        if (mime.equals("image/gif")) return 5 * MB;
        if (mime.startsWith("image/")) return 10 * MB;
        if (mime.startsWith("video/")) return 50 * MB;
        if (mime.startsWith("audio/")) return 10 * MB;
        if (mime.equals("text/plain")) return 5 * MB;
        return 20 * MB;   // pdf, zip і будь-що інше
    }

    /** Ліміт для файлу з такою назвою (для перевірок у вікнах вибору). */
    public static long limitForFile(String fileName) {
        return limitFor(mimeOf(fileName), false);
    }

    /** «Файл завеликий (максимум 10 МБ)». */
    public static String tooLargeText(long limitBytes) {
        return I18n.f("upload.err.too_large_max", "Файл завеликий (максимум {0} МБ)", limitBytes / MB);
    }

    private static void checkSize(long size, String mime, boolean poster) throws UploadException {
        if (size <= 0) throw new UploadException(tr("upload.err.empty", "Файл порожній"));
        long limit = limitFor(mime, poster);
        if (size > limit) throw new UploadException(tooLargeText(limit));
    }

    // ═══════════════════════════ presign + PUT ═══════════════════════════

    private Map<String, Object> presign(Object... params) throws UploadException {
        try {
            return EdgeFunctionClient.action("upload", "presign", params);
        } catch (EdgeFunctionClient.EdgeFunctionException e) {
            throw new UploadException(presignError(e.status, e.getMessage()));
        } catch (Exception e) {
            throw new UploadException(tr("upload.err.network", "Немає з'єднання з сервером. Спробуйте ще раз"));
        }
    }

    /** Помилка presign людською мовою. */
    static String presignError(int status, String message) {
        String m = message == null ? "" : message;
        if (m.contains("STORAGE_FULL") || status == 507)
            return tr("upload.err.storage_full", "Сховище заповнене — медіа тимчасово не надсилаються");
        if (m.toLowerCase(Locale.ROOT).contains("unknown action"))
            return tr("upload.err.old_server", "Сервер ще не оновлено для нового сховища — надсилання медіа недоступне");
        return switch (status) {
            case 400 -> tr("upload.err.bad_request", "Такий файл сервер не приймає (тип або розмір)");
            case 403 -> tr("upload.err.poster", "Обкладинку можна додати лише до власного відео");
            case 413 -> tr("upload.err.too_large", "Файл завеликий");
            case 429 -> tr("upload.err.rate", "Забагато файлів — спробуйте за кілька хвилин");
            case 401 -> tr("upload.err.session", "Сесія завершилась — увійдіть знову");
            default -> tr("upload.err.server", "Сервер не прийняв файл. Спробуйте пізніше");
        };
    }

    String put(File file, String mime, Map<String, Object> ticket, Progress progress) throws UploadException {
        Object uploadUrl = ticket.get("uploadUrl");
        Object publicUrl = ticket.get("publicUrl");
        if (!(uploadUrl instanceof String target) || target.isBlank() || !(publicUrl instanceof String pub) || pub.isBlank())
            throw new UploadException(tr("upload.err.server", "Сервер не прийняв файл. Спробуйте пізніше"));

        String method = ticket.get("method") instanceof String m && !m.isBlank() ? m.toUpperCase(Locale.ROOT) : "PUT";
        long total = file.length();
        HttpRequest.BodyPublisher body;
        try {
            body = HttpRequest.BodyPublishers.ofFile(file.toPath());
        } catch (Exception e) {
            throw new UploadException(tr("upload.err.read", "Не вдалося прочитати файл"));
        }
        if (progress != null) body = counting(body, total, progress);

        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(target))
                .timeout(Duration.ofMinutes(10))
                .method(method, body);
        boolean contentType = false;
        if (ticket.get("headers") instanceof Map<?, ?> headers) {
            for (Map.Entry<?, ?> h : headers.entrySet()) {
                if (h.getKey() == null || h.getValue() == null) continue;
                String name = h.getKey().toString();
                if (RESTRICTED.contains(name.toLowerCase(Locale.ROOT))) continue;
                b.header(name, h.getValue().toString());
                if (name.equalsIgnoreCase("Content-Type")) contentType = true;
            }
        }
        if (!contentType) b.header("Content-Type", mime);
        if (target.startsWith(EdgeFunctionClient.supabaseUrl())) b.header("apikey", EdgeFunctionClient.anonKey());

        HttpResponse<String> r;
        try {
            r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UploadException(tr("upload.err.network", "Немає з'єднання з сервером. Спробуйте ще раз"));
        } catch (Exception e) {
            throw new UploadException(tr("upload.err.network", "Немає з'єднання з сервером. Спробуйте ще раз"));
        }
        if (r.statusCode() / 100 == 2) {
            if (progress != null) progress.onProgress(total, total);
            return pub;
        }
        throw new UploadException(putError(r.statusCode(), r.body()));
    }

    /** Помилка PUT: Supabase пояснює в JSON {"message": "..."}; 413 → «Файл завеликий». */
    String putError(int status, String body) {
        String message = null, code = null;
        try {
            if (body != null && body.trim().startsWith("{")) {
                Map<?, ?> m = json.readValue(body, Map.class);
                if (m.get("message") != null) message = m.get("message").toString();
                else if (m.get("error") != null) message = m.get("error").toString();
                if (m.get("statusCode") != null) code = m.get("statusCode").toString();
            }
        } catch (Exception ignored) { }
        if (status == 413 || "413".equals(code)) return tr("upload.err.too_large", "Файл завеликий");
        if (status == 507 || (message != null && message.contains("STORAGE_FULL")))
            return tr("upload.err.storage_full", "Сховище заповнене — медіа тимчасово не надсилаються");
        if (message != null && !message.isBlank())
            return I18n.f("upload.err.storage", "Сховище відхилило файл: {0}", message);
        return I18n.f("upload.err.http", "Не вдалося завантажити файл (код {0})", status);
    }

    /** Обгортка, що рахує байти, віддані в мережу. */
    private static HttpRequest.BodyPublisher counting(HttpRequest.BodyPublisher src, long total, Progress progress) {
        return new HttpRequest.BodyPublisher() {
            @Override public long contentLength() { return src.contentLength(); }

            @Override public void subscribe(Flow.Subscriber<? super ByteBuffer> downstream) {
                AtomicLong sent = new AtomicLong();
                src.subscribe(new Flow.Subscriber<>() {
                    @Override public void onSubscribe(Flow.Subscription s) { downstream.onSubscribe(s); }
                    @Override public void onNext(ByteBuffer item) {
                        long n = sent.addAndGet(item.remaining());
                        downstream.onNext(item);
                        try { progress.onProgress(Math.min(n, total), total); } catch (RuntimeException ignored) { }
                    }
                    @Override public void onError(Throwable t) { downstream.onError(t); }
                    @Override public void onComplete() { downstream.onComplete(); }
                });
            }
        };
    }

    private static String tr(String key, String fallback) { return I18n.tr(key, fallback); }
}
