package edu.linkup.utils;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/** Ліміти, типи, тексти помилок і крок PUT (на локальному сервері замість сховища). */
class MediaUploaderTest {

    private static final long MB = 1024L * 1024L;
    private HttpServer server;
    private final AtomicReference<String> gotType = new AtomicReference<>();
    private final AtomicReference<String> gotApikey = new AtomicReference<>();
    private final AtomicReference<String> gotMethod = new AtomicReference<>();
    private final AtomicLong gotBytes = new AtomicLong();
    private volatile int replyStatus = 200;
    private volatile String replyBody = "{\"Key\":\"media/linkup/x\"}";

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            gotMethod.set(ex.getRequestMethod());
            gotType.set(ex.getRequestHeaders().getFirst("Content-Type"));
            gotApikey.set(ex.getRequestHeaders().getFirst("apikey"));
            gotBytes.set(ex.getRequestBody().readAllBytes().length);
            byte[] out = replyBody.getBytes();
            ex.sendResponseHeaders(replyStatus, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void stop() { server.stop(0); }

    private String base() { return "http://127.0.0.1:" + server.getAddress().getPort(); }

    private static File file(String suffix, int bytes) throws Exception {
        File f = File.createTempFile("lu_test_", suffix);
        f.deleteOnExit();
        Files.write(f.toPath(), new byte[bytes]);
        return f;
    }

    @Test
    void typesAndLimitsMatchTheServer() {
        assertEquals("image/jpeg", MediaUploader.mimeOf("a.JPG"));
        assertEquals("video/quicktime", MediaUploader.mimeOf("clip.mov"));
        assertEquals("audio/mp4", MediaUploader.mimeOf("voice.m4a"));
        assertEquals("audio/wav", MediaUploader.mimeOf("voice.wav"));
        assertEquals("application/octet-stream", MediaUploader.mimeOf("secret.bin"));
        assertEquals(10 * MB, MediaUploader.limitFor("image/png", false));
        assertEquals(5 * MB, MediaUploader.limitFor("image/gif", false));
        assertEquals(50 * MB, MediaUploader.limitFor("video/mp4", false));
        assertEquals(10 * MB, MediaUploader.limitFor("audio/wav", false));
        assertEquals(20 * MB, MediaUploader.limitFor("application/pdf", false));
        assertEquals(5 * MB, MediaUploader.limitFor("text/plain", false));
        assertEquals(20 * MB, MediaUploader.limitFor("application/octet-stream", false));
        assertEquals(3 * MB, MediaUploader.limitFor("image/jpeg", true));
    }

    @Test
    void tooLargeIsRefusedBeforeAnyRequest() throws Exception {
        File big = file(".gif", (int) (5 * MB) + 1);
        MediaUploader.UploadException e = assertThrows(MediaUploader.UploadException.class,
                () -> MediaUploader.getInstance().upload(big, "chat-files", null));
        assertTrue(e.getMessage().contains("5"), e.getMessage());
        assertNull(gotMethod.get(), "мережу не чіпали");
        assertNull(MediaUploader.getInstance().uploadFile(big, "chat-files"));
        assertNotNull(MediaUploader.lastError());
    }

    private static String t(String key) { return I18n.tr(key, key); }

    @Test
    void presignErrorsAreHuman() {
        assertEquals(t("upload.err.rate"), MediaUploader.presignError(429, "RATE_LIMIT"));
        assertEquals(t("upload.err.storage_full"), MediaUploader.presignError(507, ""));
        assertEquals(t("upload.err.storage_full"), MediaUploader.presignError(500, "STORAGE_FULL"));
        assertEquals(t("upload.err.too_large"), MediaUploader.presignError(413, ""));
        assertEquals(t("upload.err.poster"), MediaUploader.presignError(403, ""));
        assertEquals(t("upload.err.old_server"), MediaUploader.presignError(400, "Unknown action: presign"));
        assertEquals(t("upload.err.bad_request"), MediaUploader.presignError(400, "Folder not allowed"));
        // ключі справді є в перекладах (не впали на ключ)
        assertNotEquals("upload.err.rate", t("upload.err.rate"));
    }

    @Test
    void putSendsExactContentTypeAndReportsProgress() throws Exception {
        File f = file(".png", 300_000);
        AtomicLong last = new AtomicLong();
        Map<String, Object> ticket = Map.of(
                "uploadUrl", base() + "/upload/one-time",
                "method", "PUT",
                "headers", Map.of("Content-Type", "image/png; charset=binary"),
                "publicUrl", MediaUrls.STORAGE_PREFIX + "chat-files/u1/abc.png");
        String url = MediaUploader.getInstance().put(f, "image/png", ticket, (sent, total) -> last.set(sent));
        assertEquals(MediaUrls.STORAGE_PREFIX + "chat-files/u1/abc.png", url);
        assertEquals("PUT", gotMethod.get());
        assertEquals("image/png; charset=binary", gotType.get(), "Content-Type рівно як у відповіді presign");
        assertNull(gotApikey.get(), "apikey — лише для посилань на сам Supabase");
        assertEquals(300_000, gotBytes.get());
        assertEquals(300_000, last.get(), "прогрес дійшов до кінця");
    }

    @Test
    void putErrorsUseStorageMessage() throws Exception {
        File f = file(".jpg", 1000);
        Map<String, Object> ticket = Map.of("uploadUrl", base() + "/u", "method", "PUT",
                "headers", Map.of("Content-Type", "image/jpeg"), "publicUrl", MediaUrls.STORAGE_PREFIX + "x.jpg");

        replyStatus = 400;
        replyBody = "{\"statusCode\":\"413\",\"error\":\"Payload too large\",\"message\":\"The object exceeded the maximum allowed size\"}";
        assertEquals(t("upload.err.too_large"), assertThrows(MediaUploader.UploadException.class,
                () -> MediaUploader.getInstance().put(f, "image/jpeg", ticket, null)).getMessage());

        replyStatus = 400;
        replyBody = "{\"statusCode\":\"400\",\"error\":\"InvalidJWT\",\"message\":\"exp claim timestamp check failed\"}";
        assertTrue(assertThrows(MediaUploader.UploadException.class,
                () -> MediaUploader.getInstance().put(f, "image/jpeg", ticket, null)).getMessage().contains("exp claim"));
    }
}
