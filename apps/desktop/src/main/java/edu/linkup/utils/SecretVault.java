package edu.linkup.utils;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.prefs.Preferences;

/**
 * Наскрізне шифрування секретних чатів.
 *
 *  • Кожен учасник на своєму пристрої генерує пару ключів X25519; на сервер іде лише публічний.
 *  • Спільний ключ = HKDF-SHA256(X25519(мій приватний, публічний співрозмовника), сіль = id чату).
 *  • Повідомлення: AES-256-GCM (IV 12 байт, AAD = id чату) → «E2E:» + base64(IV ‖ шифротекст).
 *  • Ключі зберігаються лише локально (~/.linkup/secret/), зашифровані ключем сховища цього пристрою.
 *    Тому секретний чат доступний тільки на пристрої, де його відкрили (як у Telegram).
 */
public final class SecretVault {

    public static final String PREFIX = "E2E:";
    /** Вміст, який не вдалося розшифрувати на цьому пристрої. */
    public static final String LOCKED = "SECRET_LOCKED";

    private static final SecureRandom RNG = new SecureRandom();
    private static final Preferences PREFS = Preferences.userNodeForPackage(SecretVault.class);
    private static final Path DIR = Paths.get(System.getProperty("user.home"), ".linkup", "secret");

    /** chatId → спільний AES-ключ (у пам'яті, щоб не читати диск на кожне повідомлення). */
    private static final Map<String, SecretKey> KEYS = new ConcurrentHashMap<>();
    /** Усі відомі секретні чати (з останнього списку чатів) — для сповіщень і кешу. */
    private static final Set<String> SECRET_CHATS = ConcurrentHashMap.newKeySet();

    private SecretVault() {}

    // ───────────── пристрій ─────────────

    /** Стабільний ідентифікатор цього встановлення (не пов'язаний з обладнанням). */
    public static String deviceId() {
        String id = PREFS.get("deviceId", null);
        if (id == null) {
            id = UUID.randomUUID().toString();
            PREFS.put("deviceId", id);
        }
        return id;
    }

    public static void markSecret(String chatId) { if (chatId != null) SECRET_CHATS.add(chatId); }
    public static boolean isSecret(String chatId) { return chatId != null && SECRET_CHATS.contains(chatId); }

    // ───────────── ключі ─────────────

    /** Нова пара ключів для чату: приватний зберігається на диск, повертається публічний (base64). */
    public static String createKeyPair(String chatId) throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("X25519");
        KeyPair kp = g.generateKeyPair();
        String pub = Base64.getEncoder().encodeToString(kp.getPublic().getEncoded());
        store(chatId, Base64.getEncoder().encodeToString(kp.getPrivate().getEncoded()), null);
        return pub;
    }

    /** Тимчасова пара для чату, якого ще немає (id з'явиться після створення на сервері). */
    public static KeyPair newKeyPair() throws Exception {
        return KeyPairGenerator.getInstance("X25519").generateKeyPair();
    }

    public static String publicKey(KeyPair kp) {
        return Base64.getEncoder().encodeToString(kp.getPublic().getEncoded());
    }

    /** Зберегти приватний ключ для щойно створеного чату. */
    public static void savePrivate(String chatId, KeyPair kp) throws IOException {
        store(chatId, Base64.getEncoder().encodeToString(kp.getPrivate().getEncoded()), null);
    }

    public static boolean hasPrivate(String chatId) {
        String[] s = load(chatId);
        return s != null && s[0] != null;
    }

    /** Чи готовий спільний ключ (можна шифрувати/розшифровувати). */
    public static boolean ready(String chatId) {
        return key(chatId) != null;
    }

    /** Обчислити й зберегти спільний ключ, коли відомий публічний ключ співрозмовника. */
    public static boolean establish(String chatId, String partnerPubB64) {
        if (ready(chatId)) return true;
        try {
            String[] s = load(chatId);
            if (s == null || s[0] == null || partnerPubB64 == null) return false;
            PrivateKey priv = KeyFactory.getInstance("X25519").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(s[0])));
            PublicKey pub = KeyFactory.getInstance("X25519").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(partnerPubB64)));
            KeyAgreement ka = KeyAgreement.getInstance("X25519");
            ka.init(priv);
            ka.doPhase(pub, true);
            byte[] secret = ka.generateSecret();
            byte[] aes = hkdf(secret, chatId.getBytes(StandardCharsets.UTF_8), "linkup-secret-v1".getBytes(StandardCharsets.UTF_8), 32);
            store(chatId, s[0], Base64.getEncoder().encodeToString(aes));
            KEYS.put(chatId, new SecretKeySpec(aes, "AES"));
            return true;
        } catch (Exception e) {
            System.err.println("[secret] establish: " + e.getMessage());
            return false;
        }
    }

    /** Забути чат (видалено): ключі з диска й пам'яті. */
    public static void forget(String chatId) {
        KEYS.remove(chatId);
        SECRET_CHATS.remove(chatId);
        try { Files.deleteIfExists(file(chatId)); } catch (IOException ignored) {}
    }

    // ───────────── шифрування повідомлень ─────────────

    public static String encrypt(String chatId, String plain) throws Exception {
        SecretKey k = key(chatId);
        if (k == null) throw new IllegalStateException("No key for secret chat");
        byte[] iv = new byte[12];
        RNG.nextBytes(iv);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, k, new GCMParameterSpec(128, iv));
        c.updateAAD(chatId.getBytes(StandardCharsets.UTF_8));
        byte[] ct = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
        byte[] out = new byte[iv.length + ct.length];
        System.arraycopy(iv, 0, out, 0, iv.length);
        System.arraycopy(ct, 0, out, iv.length, ct.length);
        return PREFIX + Base64.getEncoder().encodeToString(out);
    }

    /** Розшифрувати «E2E:…»; null — ключа немає або вміст пошкоджено. */
    public static String decrypt(String chatId, String content) {
        if (content == null || !content.startsWith(PREFIX)) return content;
        SecretKey k = key(chatId);
        if (k == null) return null;
        try {
            byte[] raw = Base64.getDecoder().decode(content.substring(PREFIX.length()));
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, k, new GCMParameterSpec(128, raw, 0, 12));
            c.updateAAD(chatId.getBytes(StandardCharsets.UTF_8));
            return new String(c.doFinal(raw, 12, raw.length - 12), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * «Відбиток» спільного ключа — 8 емодзі. Однаковий у обох співрозмовників, якщо ніхто не підмінив ключі:
     * його можна звірити при зустрічі чи по телефону.
     */
    /**
     * Відбиток як 8 кодів 0..63 (ті самі біти, що й у текстовому варіанті).
     * Інтерфейс малює кожен код векторною іконкою LinkUp: гліф (16) × колір (4) — див. LuIcons.fingerprint*.
     */
    public static int[] fingerprintCodes(String chatId) {
        SecretKey k = key(chatId);
        if (k == null) return null;
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(k.getEncoded());
            int[] codes = new int[8];
            for (int i = 0; i < 8; i++) codes[i] = (h[i] & 0xff) % 64;
            return codes;
        } catch (Exception ex) {
            return null;
        }
    }

    public static String fingerprint(String chatId) {
        SecretKey k = key(chatId);
        if (k == null) return null;
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(k.getEncoded());
            String[] e = EMOJI;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                if (i == 4) sb.append('\n');
                else if (i > 0) sb.append(' ');
                sb.append(e[(h[i] & 0xff) % e.length]);
            }
            return sb.toString();
        } catch (Exception ex) {
            return null;
        }
    }

    private static final String[] EMOJI = {
            "🐶", "🐱", "🦊", "🐻", "🐼", "🐨", "🐯", "🦁", "🐮", "🐷", "🐸", "🐵", "🐔", "🐧", "🐦", "🦉",
            "🐝", "🦋", "🐢", "🐙", "🐬", "🐳", "🦄", "🌵", "🌲", "🌻", "🍀", "🍁", "🍄", "🌙", "⭐", "🔥",
            "🌈", "❄️", "☂️", "🍎", "🍋", "🍉", "🍇", "🍓", "🥑", "🍕", "🍩", "🎂", "☕", "⚽", "🏀", "🎸",
            "🎧", "🎲", "🚀", "✈️", "🚲", "⛵", "🏠", "🔑", "💡", "📚", "✏️", "🎁", "💎", "⏰", "🧭", "🎈"
    };

    // ───────────── сховище ─────────────

    private static SecretKey key(String chatId) {
        if (chatId == null) return null;
        SecretKey k = KEYS.get(chatId);
        if (k != null) return k;
        String[] s = load(chatId);
        if (s == null || s[1] == null) return null;
        k = new SecretKeySpec(Base64.getDecoder().decode(s[1]), "AES");
        KEYS.put(chatId, k);
        return k;
    }

    private static Path file(String chatId) {
        return DIR.resolve(chatId.replaceAll("[^A-Za-z0-9-]", "") + ".key");
    }

    private static volatile SecretKey vaultKey;

    /**
     * Ключ сховища цього пристрою (256 біт, випадковий). Зберігається в налаштуваннях користувача ОС,
     * але зашифрований сховищем ОС ({@link OsKeystore}, DPAPI) — значення в реєстрі без облікового
     * запису Windows нічого не дає. Раніше ключ лежав у реєстрі відкритим текстом («vaultKey»):
     * при першому запуску нової версії він переноситься в захищений вигляд («vaultKeyDp»), а відкрита
     * копія видаляється. Сам ключ не змінюється, тож файли ключів чатів перешифровувати не треба.
     */
    private static synchronized SecretKey vaultKey() {
        if (vaultKey != null) return vaultKey;
        byte[] k = null;
        String protectedB64 = PREFS.get("vaultKeyDp", null);
        if (protectedB64 != null && OsKeystore.available()) {
            k = OsKeystore.unprotect(Base64.getDecoder().decode(protectedB64));
        }
        if (k == null) {
            String legacy = PREFS.get("vaultKey", null);
            if (legacy != null) {
                k = Base64.getDecoder().decode(legacy);
            } else {
                k = new byte[32];
                RNG.nextBytes(k);
            }
            if (OsKeystore.available()) {
                PREFS.put("vaultKeyDp", Base64.getEncoder().encodeToString(OsKeystore.protect(k)));
                PREFS.remove("vaultKey");
            } else if (legacy == null) {
                PREFS.put("vaultKey", Base64.getEncoder().encodeToString(k));   // без сховища ОС (не Windows)
            }
        }
        vaultKey = new SecretKeySpec(k, "AES");
        return vaultKey;
    }

    /** Формат файлу (до шифрування): приватний\nспільний (порожній рядок — ще немає). */
    private static void store(String chatId, String privB64, String sharedB64) throws IOException {
        try {
            Files.createDirectories(DIR);
            String plain = privB64 + "\n" + (sharedB64 != null ? sharedB64 : "");
            byte[] iv = new byte[12];
            RNG.nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, vaultKey(), new GCMParameterSpec(128, iv));
            byte[] ct = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[12 + ct.length];
            System.arraycopy(iv, 0, out, 0, 12);
            System.arraycopy(ct, 0, out, 12, ct.length);
            Files.write(file(chatId), out);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

    private static String[] load(String chatId) {
        try {
            Path f = file(chatId);
            if (!Files.exists(f)) return null;
            byte[] raw = Files.readAllBytes(f);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, vaultKey(), new GCMParameterSpec(128, raw, 0, 12));
            String plain = new String(c.doFinal(raw, 12, raw.length - 12), StandardCharsets.UTF_8);
            String[] parts = plain.split("\n", -1);
            return new String[]{parts[0].isEmpty() ? null : parts[0], parts.length > 1 && !parts[1].isEmpty() ? parts[1] : null};
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] hkdf(byte[] ikm, byte[] salt, byte[] info, int len) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(salt, "HmacSHA256"));
        byte[] prk = mac.doFinal(ikm);
        mac.init(new SecretKeySpec(prk, "HmacSHA256"));
        byte[] out = new byte[len];
        byte[] t = new byte[0];
        int pos = 0;
        for (byte i = 1; pos < len; i++) {
            mac.update(t);
            mac.update(info);
            mac.update(i);
            t = mac.doFinal();
            int n = Math.min(t.length, len - pos);
            System.arraycopy(t, 0, out, pos, n);
            pos += n;
        }
        return out;
    }
}
