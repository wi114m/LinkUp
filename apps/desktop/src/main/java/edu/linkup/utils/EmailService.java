package edu.linkup.utils;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

public class EmailService {

    private static EmailService instance;

    // ── Ті самі константи що в EdgeFunctionClient — без .env ──
    private static final String SUPABASE_URL = "https://xaamrjtilqulkgnyearz.supabase.co";
    private static final String SUPABASE_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InhhYW1yanRpbHF1bGtnbnllYXJ6Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3Njg0MDM2OTUsImV4cCI6MjA4Mzk3OTY5NX0.pfcSp-qwGyAfo-KQL0NqgGFB25phsOdOacg-w4PH7eA";
    private static final String FUNCTIONS_BASE = SUPABASE_URL + "/functions/v1";

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    private EmailService() {}

    public static synchronized EmailService getInstance() {
        if (instance == null) instance = new EmailService();
        return instance;
    }

    public void sendVerificationEmail(String toEmail) throws Exception {
        if (toEmail == null || toEmail.trim().isEmpty())
            throw new IllegalArgumentException("Email is empty");

        String body = String.format("{\"email\":\"%s\"}", escapeJson(toEmail));

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(FUNCTIONS_BASE + "/send-verification-email"))
                .header("Authorization", "Bearer " + SUPABASE_KEY)
                .header("apikey", SUPABASE_KEY)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            String errorMsg = extractJsonValue(response.body(), "error");
            throw new Exception(errorMsg != null ? errorMsg : "Failed to send verification code");
        }
    }

    /** Квиток, виданий сервером після правильного коду (одноразовий, 15 хв). */
    public record Verification(String ticket, boolean registered) { }

    private final java.util.Map<String, Verification> verified = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Перевіряє код. Якщо код правильний — сервер видає квиток, який потрібен для
     * входу, реєстрації або зміни email. Квиток зберігається в пам'яті до використання.
     */
    public boolean verifyCode(String email, String code) {
        try {
            java.util.Map<String, Object> r = EdgeFunctionClient.verifyCode(email, code);
            Object ticket = r.get("ticket");
            if (!Boolean.TRUE.equals(r.get("verified")) || ticket == null) return false;
            verified.put(normalize(email), new Verification(ticket.toString(), Boolean.TRUE.equals(r.get("registered"))));
            return true;
        } catch (Exception e) {
            System.err.println("[EMAIL] Помилка перевірки коду: " + e.getMessage());
            return false;
        }
    }

    /** Квиток, отриманий іншим способом підтвердження пошти (вхід через Google). */
    public void putVerification(String email, Verification v) {
        verified.put(normalize(email), v);
    }

    /** Забирає квиток для email (після цього він більше не зберігається в клієнті). */
    public Verification takeVerification(String email) {
        return verified.remove(normalize(email));
    }

    /** Дивиться квиток без вилучення. */
    public Verification peekVerification(String email) {
        return verified.get(normalize(email));
    }

    private static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }

    public void sendMissedMessageNotification(String toEmail, String senderName, String messagePreview) {
        System.out.println("[EMAIL] TODO: sendMissedMessageNotification — Edge Function ще не написана");
    }

    public void sendSimpleNotification(String toEmail, String subject, String bodyText) {
        System.out.println("[EMAIL] TODO: sendSimpleNotification — Edge Function ще не написана");
    }

    private static String escapeJson(String input) {
        if (input == null) return "";
        return input
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    private static String extractJsonValue(String json, String key) {
        if (json == null) return null;
        String pattern = "\"" + key + "\":\"";
        int start = json.indexOf(pattern);
        if (start == -1) return null;
        start += pattern.length();
        int end = json.indexOf("\"", start);
        if (end == -1) return null;
        return json.substring(start, end);
    }
}