package edu.linkup.utils;

import com.sun.net.httpserver.HttpServer;

import java.awt.Desktop;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

/**
 * Вхід через Google для настільного застосунку — як радить Google для «installed apps» (RFC 8252):
 *
 * <ol>
 *   <li>відкриваємо сторінку входу Google у <b>системному браузері</b> (не у вбудованому вікні —
 *       так пароль Google не проходить через LinkUp, і працюють збережені входи та passkey);</li>
 *   <li>Google повертає одноразовий {@code code} на тимчасовий сервер {@code http://127.0.0.1:<порт>}
 *       (порт випадковий, сервер живе лише до відповіді);</li>
 *   <li>PKCE ({@code code_verifier}) і {@code state} гарантують, що code не перехопить і не підсуне інша програма;</li>
 *   <li>code обмінює на дані акаунта сервер (auth → google), бо секрет клієнта Google є лише там.
 *       Сервер видає той самий квиток, що й після коду з пошти, — далі звичайний вхід або реєстрація.</li>
 * </ol>
 */
public final class GoogleSignIn {

    private static final String AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final long TIMEOUT_MINUTES = 5;
    private static final SecureRandom RNG = new SecureRandom();

    private static volatile String clientId;
    /** Поточне очікування відповіді браузера (для кнопки «скасувати»). */
    private static volatile CompletableFuture<String> pending;

    private GoogleSignIn() {}

    /** Дані акаунта Google після перевірки сервером. */
    public record Result(String email, String ticket, boolean registered,
                         String firstName, String lastName, String picture) {}

    /** Користувач закрив вкладку, натиснув «Скасувати» або не встиг за 5 хвилин. */
    public static final class CancelledException extends Exception {
        public CancelledException(String m) { super(m); }
    }

    /** Чи налаштовано вхід через Google на сервері (кешується). Блокує — не з потоку JavaFX. */
    public static boolean isEnabled() {
        if (clientId != null) return true;
        try {
            Map<String, Object> r = EdgeFunctionClient.action("auth", "google-config");
            if (Boolean.TRUE.equals(r.get("enabled")) && r.get("clientId") != null) {
                clientId = String.valueOf(r.get("clientId"));
                return true;
            }
        } catch (Exception ignored) {
            // немає мережі — кнопка просто покаже помилку при натисканні
        }
        return false;
    }

    /**
     * Повний вхід: браузер → відповідь Google → перевірка на сервері.
     * Блокує до 5 хвилин — викликати у фоновому потоці.
     */
    public static Result signIn() throws Exception {
        if (!isEnabled()) throw new IllegalStateException("GOOGLE_DISABLED");

        String verifier = randomUrlSafe(48);                     // 64 символи
        String challenge = base64Url(MessageDigest.getInstance("SHA-256")
                .digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        String state = randomUrlSafe(24);

        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        String redirectUri = "http://127.0.0.1:" + server.getAddress().getPort();
        CompletableFuture<String> codeFuture = new CompletableFuture<>();
        pending = codeFuture;

        server.createContext("/", ex -> {
            Map<String, String> q = parseQuery(ex.getRequestURI().getRawQuery());
            boolean ok;
            if (!state.equals(q.get("state"))) {
                ok = false;                                       // чужий або застарілий запит — ігноруємо
            } else if (q.get("code") != null) {
                ok = true;
                codeFuture.complete(q.get("code"));
            } else {
                ok = false;
                codeFuture.completeExceptionally(new CancelledException(q.getOrDefault("error", "cancelled")));
            }
            byte[] page = resultPage(ok).getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "text/html; charset=utf-8");
            ex.getResponseHeaders().add("Cache-Control", "no-store");
            ex.sendResponseHeaders(200, page.length);
            ex.getResponseBody().write(page);
            ex.close();
        });
        server.start();

        try {
            String url = AUTH_ENDPOINT
                    + "?client_id=" + enc(clientId)
                    + "&redirect_uri=" + enc(redirectUri)
                    + "&response_type=code"
                    + "&scope=" + enc("openid email profile")
                    + "&code_challenge=" + challenge
                    + "&code_challenge_method=S256"
                    + "&state=" + state
                    + "&prompt=select_account";
            Desktop.getDesktop().browse(URI.create(url));

            String code;
            try {
                code = codeFuture.get(TIMEOUT_MINUTES, TimeUnit.MINUTES);
            } catch (java.util.concurrent.TimeoutException e) {
                throw new CancelledException("timeout");
            } catch (java.util.concurrent.ExecutionException e) {
                throw e.getCause() instanceof Exception c ? c : new CompletionException(e.getCause());
            }

            Map<String, Object> r = EdgeFunctionClient.action("auth", "google",
                    "code", code, "codeVerifier", verifier, "redirectUri", redirectUri);
            Object ticket = r.get("ticket");
            Object email = r.get("email");
            if (!Boolean.TRUE.equals(r.get("verified")) || ticket == null || email == null) {
                throw new IllegalStateException("GOOGLE_INVALID");
            }
            return new Result(String.valueOf(email), String.valueOf(ticket), Boolean.TRUE.equals(r.get("registered")),
                    str(r.get("firstName")), str(r.get("lastName")), str(r.get("picture")));
        } finally {
            pending = null;
            server.stop(0);
        }
    }

    /** Припинити очікування браузера: signIn() завершиться з {@link CancelledException}. */
    public static void cancel() {
        CompletableFuture<String> f = pending;
        if (f != null) f.completeExceptionally(new CancelledException("cancelled"));
    }

    // ───────────── допоміжне ─────────────

    private static String resultPage(boolean ok) {
        String title = ok ? "Вхід виконано" : "Вхід скасовано";
        String text = ok ? "Можна закрити цю вкладку й повернутися в LinkUp."
                         : "Поверніться в LinkUp, щоб спробувати ще раз.";
        String icon = ok ? "✓" : "✕";
        String color = ok ? "#34C759" : "#8E8E93";
        return "<!doctype html><html lang=\"uk\"><head><meta charset=\"utf-8\"><title>LinkUp</title>"
                + "<meta name=\"color-scheme\" content=\"light dark\"><style>"
                + "body{margin:0;height:100vh;display:flex;align-items:center;justify-content:center;background:#F2F2F7;"
                + "font-family:-apple-system,'Segoe UI',Roboto,Arial,sans-serif;color:#1C1C1E}"
                + ".c{background:#fff;border-radius:20px;padding:36px 40px;text-align:center;max-width:340px}"
                + ".i{width:56px;height:56px;border-radius:50%;margin:0 auto 16px;display:flex;align-items:center;"
                + "justify-content:center;color:#fff;font-size:28px;background:" + color + "}"
                + "h1{font-size:20px;margin:0 0 8px}p{margin:0;color:#6C6C70;font-size:15px;line-height:1.4}"
                + "@media(prefers-color-scheme:dark){body{background:#000;color:#fff}.c{background:#1C1C1E}p{color:#AEAEB2}}"
                + "</style></head><body><div class=\"c\"><div class=\"i\">" + icon + "</div><h1>" + title + "</h1><p>"
                + text + "</p></div></body></html>";
    }

    private static Map<String, String> parseQuery(String raw) {
        Map<String, String> m = new HashMap<>();
        if (raw == null) return m;
        for (String part : raw.split("&")) {
            int i = part.indexOf('=');
            if (i <= 0) continue;
            m.put(URLDecoder.decode(part.substring(0, i), StandardCharsets.UTF_8),
                  URLDecoder.decode(part.substring(i + 1), StandardCharsets.UTF_8));
        }
        return m;
    }

    private static String randomUrlSafe(int bytes) {
        byte[] b = new byte[bytes];
        RNG.nextBytes(b);
        return base64Url(b);
    }

    private static String base64Url(byte[] b) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }
}
