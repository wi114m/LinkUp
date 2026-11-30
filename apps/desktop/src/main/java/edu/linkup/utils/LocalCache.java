package edu.linkup.utils;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Локальний кеш LinkUp: профіль, список чатів і останні повідомлення кожного чату.
 * Завдяки йому застосунок одразу показує чати після запуску, а сервер лише довантажує зміни.
 *
 * Файли лежать у %USERPROFILE%\.linkup\cache і зашифровані AES-256-GCM.
 * Ключ виводиться з токена сесії: після виходу або нового входу старий кеш прочитати неможливо
 * (і він видаляється). Читаються лише класи моделей LinkUp і стандартні колекції/дати.
 * Секретні чати в кеш не потрапляють (це перевіряє код, що викликає запис).
 */
public final class LocalCache {

    private static final Path DIR = Path.of(System.getProperty("user.home"), ".linkup", "cache");
    private static final SecureRandom RNG = new SecureRandom();
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "linkup-cache-writer");
        t.setDaemon(true);
        return t;
    });

    private static volatile byte[] key;
    private static volatile String keyFor;

    private LocalCache() {}

    /** Ключ із токена поточної сесії. Повертає false, якщо сесії немає. */
    private static synchronized boolean ensureKey() {
        if (key != null) return true;
        SessionManager.SessionData s;
        try { s = SessionManager.loadSession(); } catch (Throwable t) { s = null; }
        if (s == null || s.token == null || s.token.isBlank()) { key = null; keyFor = null; return false; }
        if (s.token.equals(keyFor) && key != null) return true;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            key = md.digest(("linkup-local-cache-v1|" + s.token).getBytes(StandardCharsets.UTF_8));
            keyFor = s.token;
            purgeLegacyTmpFiles();
            return true;
        } catch (Exception e) {
            key = null;
            return false;
        }
    }

    private static Path file(String name) {
        // Ім'я файлу — хеш (щоб id чатів не світилися в назвах і не було проблем із символами)
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(name.getBytes(StandardCharsets.UTF_8));
            return DIR.resolve(HexFormat.of().formatHex(h, 0, 16) + ".bin");
        } catch (Exception e) {
            return DIR.resolve(name.replaceAll("[^A-Za-z0-9_-]", "_") + ".bin");
        }
    }

    /** Прочитати збережений об'єкт; null — немає, пошкоджено або кеш іншої сесії. */
    @SuppressWarnings("unchecked")
    public static <T> T read(String name) {
        if (!ensureKey()) return null;
        Path f = file(name);
        try {
            if (!Files.isRegularFile(f)) return null;
            byte[] all = Files.readAllBytes(f);
            if (all.length < 13) return null;
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, all, 0, 12));
            c.updateAAD(name.getBytes(StandardCharsets.UTF_8));
            byte[] plain = c.doFinal(all, 12, all.length - 12);
            try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(plain))) {
                in.setObjectInputFilter(LocalCache::allowed);
                return (T) in.readObject();
            }
        } catch (Exception e) {
            // Чужий ключ (стара сесія) або пошкоджений файл — просто прибираємо
            try { Files.deleteIfExists(f); } catch (Exception ignored) { }
            return null;
        }
    }

    /** Зберегти об'єкт у фоні (атомарно: спершу тимчасовий файл, потім заміна). */
    public static void write(String name, java.io.Serializable data) {
        if (data == null || !ensureKey()) return;
        final byte[] k = key;
        final byte[] plain;
        try {
            // Серіалізуємо одразу (у потоці виклику), щоб фон не бачив подальших змін об'єктів
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            try (ObjectOutputStream out = new ObjectOutputStream(bo)) { out.writeObject(data); }
            plain = bo.toByteArray();
        } catch (Exception e) {
            System.err.println("[cache] serialize " + name + ": " + e.getMessage());
            return;
        }
        WRITER.execute(() -> {
            try {
                byte[] iv = new byte[12];
                RNG.nextBytes(iv);
                Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(k, "AES"), new GCMParameterSpec(128, iv));
                c.updateAAD(name.getBytes(StandardCharsets.UTF_8));
                byte[] enc = c.doFinal(plain);
                Files.createDirectories(DIR);
                Path f = file(name);
                Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
                byte[] out = new byte[12 + enc.length];
                System.arraycopy(iv, 0, out, 0, 12);
                System.arraycopy(enc, 0, out, 12, enc.length);
                Files.write(tmp, out);
                Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (Exception e) {
                System.err.println("[cache] write " + name + ": " + e.getMessage());
            }
        });
    }

    public static void remove(String name) {
        WRITER.execute(() -> { try { Files.deleteIfExists(file(name)); } catch (Exception ignored) { } });
    }

    /** Дочекатися запису черги (перед виходом із застосунку), не довше за timeoutMs. */
    public static void flush(long timeoutMs) {
        try { WRITER.submit(() -> { }).get(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS); }
        catch (Exception ignored) { }
    }

    /** Видалити весь кеш (вихід з акаунта). */
    public static void clear() {
        key = null;
        keyFor = null;
        WRITER.execute(() -> {
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(DIR)) {
                for (Path p : ds) { try { Files.deleteIfExists(p); } catch (Exception ignored) { } }
            } catch (Exception ignored) { }
        });
    }

    /** Старі незахищені файли кешу в системній TEMP (Base64 / XOR) — видаляємо один раз. */
    private static void purgeLegacyTmpFiles() {
        WRITER.execute(() -> {
            Path tmp = Path.of(System.getProperty("java.io.tmpdir"));
            try (DirectoryStream<Path> ds = Files.newDirectoryStream(tmp, "linkup_{chat,sidebar}_*.dat")) {
                for (Path p : ds) { try { Files.deleteIfExists(p); } catch (Exception ignored) { } }
            } catch (Exception ignored) { }
        });
    }

    /** Лише класи LinkUp-моделей, колекції, рядки, числа й дати. */
    private static ObjectInputFilter.Status allowed(ObjectInputFilter.FilterInfo info) {
        Class<?> c = info.serialClass();
        if (info.depth() > 20 || info.references() > 200_000) return ObjectInputFilter.Status.REJECTED;
        if (c == null) return ObjectInputFilter.Status.UNDECIDED;
        while (c.isArray()) c = c.getComponentType();
        if (c.isPrimitive()) return ObjectInputFilter.Status.ALLOWED;
        String n = c.getName();
        if (n.startsWith("edu.linkup.model.")
                || n.equals("java.lang.Object") // Object[] усередині ArrayList
                || n.equals("java.lang.String") || n.equals("java.lang.Number") || n.equals("java.lang.Enum")
                || n.equals("java.lang.Integer") || n.equals("java.lang.Long") || n.equals("java.lang.Double")
                || n.equals("java.lang.Boolean") || n.equals("java.lang.Float") || n.equals("java.lang.Short")
                || n.equals("java.lang.Byte") || n.equals("java.lang.Character") || n.equals("java.lang.Record")
                || n.startsWith("java.time.")
                || n.equals("java.util.ArrayList") || n.equals("java.util.LinkedList")
                || n.equals("java.util.HashMap") || n.equals("java.util.LinkedHashMap")
                || n.equals("java.util.HashSet") || n.equals("java.util.LinkedHashSet")
                || n.equals("java.util.Collections$UnmodifiableList")
                || n.equals("java.util.Collections$UnmodifiableRandomAccessList")
                || n.equals("java.util.Collections$EmptyList")
                || n.startsWith("java.util.ImmutableCollections$")
                || n.equals("java.util.CollSer")) {
            return ObjectInputFilter.Status.ALLOWED;
        }
        return ObjectInputFilter.Status.REJECTED;
    }
}
