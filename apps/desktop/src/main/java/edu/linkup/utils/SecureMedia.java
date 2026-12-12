package edu.linkup.utils;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Наскрізне шифрування фото й відео в секретних чатах (як вкладення в Signal / iMessage).
 *
 * <ul>
 *   <li>Кожен файл шифрується на пристрої відправника власним випадковим ключем AES-256-GCM.
 *       У сховище потрапляє лише шифротекст ({@code .bin}, application/octet-stream) — ні сервер LinkUp, ні сховище
 *       не можуть переглянути вміст.</li>
 *   <li>Ключ файлу передається в самому повідомленні: {@code IMAGE:<url>#lk=<ключ>|…}. Повідомлення
 *       секретного чату й так зашифроване наскрізно ({@link SecretVault}), тож ключ бачать лише учасники.</li>
 *   <li>Одержувач завантажує шифротекст, перевіряє цілісність (тег GCM) і розшифровує в пам'яті;
 *       відео — у тимчасовий файл, що видаляється при виході.</li>
 * </ul>
 *
 * <p>Формат файлу: {@code "LUE1"} ‖ IV (12 байт) ‖ AES-256-GCM(вміст), AAD = {@code "LUE1"}.
 * Використовувати ЛИШЕ в секретних чатах: у звичайних повідомлення шифрує сервер, і ключ потрапив би до нього.
 */
public final class SecureMedia {

    private static final byte[] MAGIC = "LUE1".getBytes(StandardCharsets.US_ASCII);
    private static final String KEY_PARAM = "#lk=";
    private static final long MAX_BYTES = 100L * 1024 * 1024;
    private static final SecureRandom RNG = new SecureRandom();
    /** HTTP-клієнт створюється лише при першому завантаженні (шифрування його не потребує). */
    private static final class Http {
        static final HttpClient CLIENT = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    /** URL із ключем → вже розшифрований локальний файл (відправник і переглянуті відео). */
    private static final Map<String, File> PLAIN_FILES = new ConcurrentHashMap<>();

    private SecureMedia() {}

    /** Зашифрований файл, готовий до завантаження, і ключ для повідомлення. */
    public record Sealed(File file, String key) {}

    // ───────────── відправник ─────────────

    /** Зашифрувати файл у тимчасовий {@code .bin} (видаляється при виході). */
    public static Sealed seal(File plain) throws Exception {
        byte[] key = new byte[32];
        RNG.nextBytes(key);
        byte[] iv = new byte[12];
        RNG.nextBytes(iv);
        byte[] data = Files.readAllBytes(plain.toPath());
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
            c.updateAAD(MAGIC);
            byte[] ct = c.doFinal(data);
            File out = File.createTempFile("linkup_e2e_", ".bin");
            out.deleteOnExit();
            byte[] all = new byte[MAGIC.length + iv.length + ct.length];
            System.arraycopy(MAGIC, 0, all, 0, MAGIC.length);
            System.arraycopy(iv, 0, all, MAGIC.length, iv.length);
            System.arraycopy(ct, 0, all, MAGIC.length + iv.length, ct.length);
            Files.write(out.toPath(), all);
            return new Sealed(out, Base64.getUrlEncoder().withoutPadding().encodeToString(key));
        } finally {
            Arrays.fill(data, (byte) 0);
            Arrays.fill(key, (byte) 0);
        }
    }

    /** Адреса для повідомлення: URL шифротексту + ключ у фрагменті (фрагмент не надсилається в HTTP-запитах). */
    public static String withKey(String uploadedUrl, String key) {
        return uploadedUrl + KEY_PARAM + key;
    }

    /** Відправник уже має оригінал — показувати його, а не завантажувати й розшифровувати власний файл. */
    public static void rememberPlain(String urlWithKey, File plain) {
        if (urlWithKey != null && plain != null) PLAIN_FILES.put(urlWithKey, plain);
    }

    // ───────────── одержувач ─────────────

    /** Чи це зашифроване вкладення (є ключ у фрагменті). */
    public static boolean isSealed(String url) {
        return url != null && url.contains(KEY_PARAM);
    }

    /** Розшифрований вміст (у пам'яті). Блокує — викликати не з потоку JavaFX. */
    public static byte[] open(String urlWithKey) throws Exception {
        File local = PLAIN_FILES.get(urlWithKey);
        if (local != null && local.isFile()) return Files.readAllBytes(local.toPath());
        int i = urlWithKey.indexOf(KEY_PARAM);
        String url = urlWithKey.substring(0, i);
        byte[] key = Base64.getUrlDecoder().decode(urlWithKey.substring(i + KEY_PARAM.length()));
        if (key.length != 32) throw new IllegalArgumentException("bad media key");
        // Лише наше сховище (Supabase Storage, бакет media) — ключ не має шанс піти на чужий хост
        if (!MediaUrls.isOurs(url)) throw new SecurityException("unexpected media host");

        HttpResponse<byte[]> r = Http.CLIENT.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(5)).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
        if (r.statusCode() / 100 != 2) throw new IllegalStateException("HTTP " + r.statusCode());
        byte[] blob = r.body();
        if (blob.length > MAX_BYTES + 64 || blob.length < MAGIC.length + 12 + 16
                || !Arrays.equals(Arrays.copyOf(blob, MAGIC.length), MAGIC)) {
            throw new IllegalStateException("not a LinkUp encrypted file");
        }
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, blob, MAGIC.length, 12));
            c.updateAAD(MAGIC);
            return c.doFinal(blob, MAGIC.length + 12, blob.length - MAGIC.length - 12);   // тег GCM: підміна → виняток
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    /** Розшифрувати у тимчасовий файл (для відео-плеєра). Повторні виклики — той самий файл. */
    public static File openToFile(String urlWithKey, String suffix) throws Exception {
        File cached = PLAIN_FILES.get(urlWithKey);
        if (cached != null && cached.isFile()) return cached;
        byte[] plain = open(urlWithKey);
        try {
            File f = File.createTempFile("linkup_e2e_", suffix);
            f.deleteOnExit();
            Files.write(f.toPath(), plain);
            PLAIN_FILES.put(urlWithKey, f);
            return f;
        } finally {
            Arrays.fill(plain, (byte) 0);
        }
    }
}
