package edu.linkup.utils;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * HTTP-клієнт до Supabase Edge Functions.
 *
 * Авторизація: після входу сервер видає токен сесії, який передається в заголовку
 * x-session-token з кожним запитом. Сервер сам визначає користувача за токеном —
 * ID користувача з клієнта більше не довіряється.
 */
public class EdgeFunctionClient {

    // ── Публічні константи (anon key публічний за задумом; доступ до даних — лише через функції) ──
    private static final String SUPABASE_URL = "https://xaamrjtilqulkgnyearz.supabase.co";
    private static final String SUPABASE_ANON_KEY = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InhhYW1yanRpbHF1bGtnbnllYXJ6Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3Njg0MDM2OTUsImV4cCI6MjA4Mzk3OTY5NX0.pfcSp-qwGyAfo-KQL0NqgGFB25phsOdOacg-w4PH7eA";
    private static final String FUNCTIONS_BASE = SUPABASE_URL + "/functions/v1/";

    /** Адреса проєкту Supabase (без «/» у кінці). */
    public static String supabaseUrl() { return SUPABASE_URL; }

    /** Публічний anon-ключ (для шлюзу Supabase: Storage вимагає заголовок apikey). */
    static String anonKey() { return SUPABASE_ANON_KEY; }

    /**
     * База LinkUp — у West EU. Без цього заголовка функція запускається в найближчому до клієнта регіоні,
     * і кожен її запит до бази летить в Ірландію й назад.
     */
    private static final String FUNCTIONS_REGION = "eu-west-1";

    private static final Duration TIMEOUT = Duration.ofSeconds(20);
    /** Немає відповіді стільки — паралельно друга спроба новим з'єднанням (лише для повторюваних дій). */
    private static final long SECOND_TRY_MS = 3000;
    private static final long HEDGED_LIMIT_MS = 15_000;

    /** Одне з'єднання на всі запити. Файли йдуть окремим клієнтом (MediaUploader) і повідомлень не затримують. */
    private static volatile HttpClient http = newClient();

    private static HttpClient newClient() {
        return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    // ── Зв'язок ──
    private static volatile boolean reachable = true;
    private static volatile Runnable onReachable;

    /** Викликається у фоні, коли сервер знову відповів після обриву. */
    public static void setOnReachable(Runnable handler) { onReachable = handler; }

    private static void answered() {
        if (reachable) return;
        reachable = true;
        Runnable handler = onReachable;
        if (handler != null) handler.run();
    }

    /** Обрив: старе з'єднання могло «померти» мовчки, тож наступні запити підуть новим. */
    private static synchronized void broken(HttpClient used) {
        reachable = false;
        if (http == used) http = newClient();
    }

    private static final ObjectMapper JSON = new ObjectMapper();

    // ── Сесія ──
    private static volatile String sessionToken;
    private static volatile Runnable onSessionInvalid;

    public static void setSessionToken(String token) {
        sessionToken = token;
    }

    public static String getSessionToken() {
        return sessionToken;
    }

    /** Викликається (один раз), коли сервер відхилив сесію: прострочена, відкликана або акаунт забанено. */
    public static void setOnSessionInvalid(Runnable handler) {
        onSessionInvalid = handler;
    }

    /** Помилка від Edge Function з HTTP-статусом. */
    public static class EdgeFunctionException extends RuntimeException {
        public final int status;

        public EdgeFunctionException(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    // ── Базовий POST ──
    public static Map<String, Object> post(String functionName, Map<String, Object> body) throws Exception {
        String token = sessionToken;
        HttpRequest request = request(functionName, body, token);
        HttpClient client = http;
        HttpResponse<String> response;
        try {
            response = client.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            broken(client);
            throw e;
        }
        answered();
        return parse(functionName, token, response);
    }

    private static HttpRequest request(String functionName, Map<String, Object> body, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(FUNCTIONS_BASE + functionName))
                .header("Content-Type", "application/json")
                .header("apikey", SUPABASE_ANON_KEY)
                .header("Authorization", "Bearer " + SUPABASE_ANON_KEY)
                .header("x-region", FUNCTIONS_REGION)
                .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)))
                .timeout(TIMEOUT);
        if (token != null && !token.isBlank()) builder.header("x-session-token", token);
        return builder.build();
    }

    private static Map<String, Object> parse(String functionName, String token, HttpResponse<String> response) {
        int status = response.statusCode();
        Map<String, Object> result = null;
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> json = JSON.readValue(response.body(), Map.class);
            result = json;
        } catch (Exception ignored) { }   // порожня відповідь або сторінка помилки замість JSON
        if (result == null) {
            throw new EdgeFunctionException(status / 100 == 2 ? 502 : status,
                    "Edge Function " + functionName + ": некоректна відповідь (" + status + ")");
        }

        if (result.get("error") != null) {
            String error = String.valueOf(result.get("error"));
            if (token != null && ("SESSION_INVALID".equals(error) || "ACCOUNT_BANNED".equals(error))) {
                Runnable handler = onSessionInvalid;
                if (handler != null && token.equals(sessionToken)) {
                    sessionToken = null;
                    handler.run();
                }
            }
            throw new EdgeFunctionException(status, error);
        }
        if (status / 100 != 2) throw new EdgeFunctionException(status, "Edge Function " + functionName + ": " + status);
        return result;
    }

    /** Виклик action-функції: { "action": ..., ...params }. null-значення пропускаються. */
    public static Map<String, Object> action(String functionName, String action, Object... keyValues) throws Exception {
        return post(functionName, body(action, keyValues));
    }

    /**
     * Те саме, але «мертве» з'єднання виявляється за секунди: без відповіді 3 с — друга спроба новим з'єднанням,
     * береться перша вдала. Лише для дій, які можна повторити: читання і messages/send із clientId.
     */
    public static Map<String, Object> actionHedged(String functionName, String action, Object... keyValues) throws Exception {
        String token = sessionToken;
        HttpRequest request = request(functionName, body(action, keyValues), token);
        HttpClient first = http;
        HttpResponse<String> response;
        try {
            response = Hedge.run(
                    () -> first.sendAsync(request, HttpResponse.BodyHandlers.ofString()),
                    () -> newClient().sendAsync(request, HttpResponse.BodyHandlers.ofString()),
                    SECOND_TRY_MS, HEDGED_LIMIT_MS, () -> broken(first));
        } catch (IOException e) {
            broken(first);
            throw e;
        }
        answered();
        return parse(functionName, token, response);
    }

    private static Map<String, Object> body(String action, Object... keyValues) {
        if (keyValues.length % 2 != 0) throw new IllegalArgumentException("keyValues must be key/value pairs");
        Map<String, Object> body = new HashMap<>();
        body.put("action", action);
        for (int i = 0; i < keyValues.length; i += 2) {
            Object value = keyValues[i + 1];
            if (value != null) body.put((String) keyValues[i], value);
        }
        return body;
    }

    /** Те саме, що action(), але без винятку: true, якщо функція відповіла без error. */
    public static boolean actionOk(String functionName, String action, Object... keyValues) {
        try {
            action(functionName, action, keyValues);
            return true;
        } catch (Exception e) {
            System.err.println("[" + functionName + ":" + action + "] " + e.getMessage());
            return false;
        }
    }

    // ══════════════════════════════════════════════
    // Авторизація (функція auth)
    // ══════════════════════════════════════════════

    /**
     * Зрозуміла людині назва пристрою: "LinkUp Desktop · Windows 11 · DESKTOP-ABC".
     * Її бачать у списку активних сеансів і на телефоні перед підтвердженням входу за QR.
     */
    public static String deviceInfo() {
        String host = System.getenv("COMPUTERNAME");
        if (host == null || host.isBlank()) host = System.getenv("HOSTNAME");
        if (host == null || host.isBlank()) {
            try { host = java.net.InetAddress.getLocalHost().getHostName(); } catch (Exception ignored) { host = null; }
        }
        String os = System.getProperty("os.name", "").trim();
        if (os.toLowerCase().startsWith("mac")) os = "macOS";
        StringBuilder sb = new StringBuilder("LinkUp Desktop");
        if (!os.isEmpty()) sb.append(" · ").append(os);
        if (host != null && !host.isBlank()) sb.append(" · ").append(host.trim());
        return sb.toString();
    }

    public static boolean sendVerificationEmail(String email) {
        try {
            post("send-verification-email", Map.of("email", email));
            return true;
        } catch (Exception e) {
            System.err.println("[send-verification-email] " + e.getMessage());
            return false;
        }
    }

    /** Перевіряє код з пошти. Повертає { verified, ticket, registered }. */
    public static Map<String, Object> verifyCode(String email, String code) throws Exception {
        return action("auth", "verify-code", "email", email, "code", code);
    }

    /** Вхід за квитком (після коду з пошти). Повертає { user, sessionToken }. */
    public static Map<String, Object> login(String email, String ticket, boolean remember) throws Exception {
        return login(email, ticket, remember, null);
    }

    /** Вхід із хмарним паролем (другий крок, якщо сервер відповів twoFactorRequired). */
    public static Map<String, Object> login(String email, String ticket, boolean remember, String password) throws Exception {
        return action("auth", "login", "email", email, "ticket", ticket, "remember", remember,
                "password", password, "deviceInfo", deviceInfo());
    }

    /** Реєстрація за квитком. Повертає { user, sessionToken }. */
    public static Map<String, Object> register(String firstName, String lastName, String email, String ticket,
                                               String avatarUrl, boolean remember) throws Exception {
        return action("auth", "register",
                "firstName", firstName, "lastName", lastName, "email", email, "ticket", ticket,
                "avatarUrl", avatarUrl, "remember", remember, "deviceInfo", deviceInfo());
    }

    /** Відновлення сесії за збереженим токеном. Повертає { user }. */
    public static Map<String, Object> resume(String token) throws Exception {
        return action("auth", "resume", "sessionToken", token);
    }

    public static void logout() {
        if (sessionToken != null) actionOk("auth", "logout");
        sessionToken = null;
    }

    public static Map<String, Object> qrCreate() throws Exception {
        return action("auth", "qr-create", "deviceInfo", deviceInfo());
    }

    public static Map<String, Object> qrPoll(String token, String pollSecret, boolean remember) throws Exception {
        return action("auth", "qr-poll", "token", token, "pollSecret", pollSecret, "remember", remember);
    }
}
