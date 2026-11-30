package edu.linkup.utils;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Завантаження файлів у Cloudinary через підписаний запит.
 * Підпис видає Edge Function "upload" (потрібна сесія), api_secret ніколи не потрапляє в клієнт.
 */
public class CloudinaryService {

    private static CloudinaryService instance;
    private static final long MAX_FILE_BYTES = 100L * 1024 * 1024;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();
    private final ObjectMapper json = new ObjectMapper();

    private CloudinaryService() { }

    public static synchronized CloudinaryService getInstance() {
        if (instance == null) instance = new CloudinaryService();
        return instance;
    }

    /**
     * Завантажує файл у Cloudinary.
     * @param folder логічна папка: "chat-files", "stickers", "avatars", "banners", "channels"
     * @return HTTPS-посилання на файл або null у разі помилки
     */
    public String uploadFile(File file, String folder) {
        if (file == null || !file.exists()) {
            System.err.println("[CLOUDINARY] Файл порожній або не існує.");
            return null;
        }
        if (file.length() > MAX_FILE_BYTES) {
            System.err.println("[CLOUDINARY] Файл завеликий (макс. 100 МБ).");
            return null;
        }

        try {
            String name = file.getName().toLowerCase();
            boolean isVideo = name.endsWith(".mp4") || name.endsWith(".m4v") || name.endsWith(".mov") || name.endsWith(".avi");

            Map<String, Object> sig = EdgeFunctionClient.action("upload", "sign", "folder", folder, "video", isVideo);
            String cloudName = String.valueOf(sig.get("cloudName"));

            List<String[]> fields = new ArrayList<>();
            fields.add(new String[]{"api_key", String.valueOf(sig.get("apiKey"))});
            fields.add(new String[]{"timestamp", String.valueOf(sig.get("timestamp"))});
            fields.add(new String[]{"signature", String.valueOf(sig.get("signature"))});
            fields.add(new String[]{"folder", String.valueOf(sig.get("folder"))});
            if (isVideo) {
                // Перетворення в MP4 (H.264), який відтворює JavaFX
                fields.add(new String[]{"eager", String.valueOf(sig.get("eager"))});
                fields.add(new String[]{"eager_async", String.valueOf(sig.get("eagerAsync"))});
            }

            String boundary = "----LinkUp" + UUID.randomUUID();
            List<HttpRequest.BodyPublisher> parts = new ArrayList<>();
            for (String[] f : fields) {
                parts.add(HttpRequest.BodyPublishers.ofString(
                        "--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + f[0] + "\"\r\n\r\n" + f[1] + "\r\n",
                        StandardCharsets.UTF_8));
            }
            String safeName = file.getName().replace("\"", "_").replace("\r", "_").replace("\n", "_");
            parts.add(HttpRequest.BodyPublishers.ofString(
                    "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + safeName
                            + "\"\r\nContent-Type: application/octet-stream\r\n\r\n", StandardCharsets.UTF_8));
            parts.add(HttpRequest.BodyPublishers.ofFile(file.toPath()));
            parts.add(HttpRequest.BodyPublishers.ofString("\r\n--" + boundary + "--\r\n", StandardCharsets.UTF_8));

            String resourceType = isVideo ? "video" : "auto";
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.cloudinary.com/v1_1/" + cloudName + "/" + resourceType + "/upload"))
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .timeout(Duration.ofMinutes(10))
                    .POST(HttpRequest.BodyPublishers.concat(parts.toArray(new HttpRequest.BodyPublisher[0])))
                    .build();

            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                System.err.println("[CLOUDINARY] Помилка " + response.statusCode() + ": " + response.body());
                return null;
            }

            @SuppressWarnings("unchecked")
            Map<String, Object> result = json.readValue(response.body(), Map.class);

            String secureUrl = null;
            if (isVideo && result.get("eager") instanceof List<?> eager && !eager.isEmpty()
                    && eager.get(0) instanceof Map<?, ?> first) {
                Object u = first.get("secure_url");
                if (u != null) secureUrl = u.toString();
            }
            if (secureUrl == null && result.get("secure_url") != null) secureUrl = result.get("secure_url").toString();
            return secureUrl;
        } catch (Exception e) {
            System.err.println("[CLOUDINARY] Помилка завантаження " + file.getName() + ": " + e.getMessage());
            return null;
        }
    }
}
