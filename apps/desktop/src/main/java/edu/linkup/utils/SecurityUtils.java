package edu.linkup.utils;

import io.github.cdimascio.dotenv.Dotenv;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import javax.crypto.Mac;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.spec.KeySpec;
import java.util.Base64;

public class SecurityUtils {
    private static final Dotenv dotenv = Dotenv.configure().ignoreIfMissing().load();

    private static final String MASTER_PASSWORD = loadEnv("ENCRYPTION_MASTER_PASSWORD");
    private static final String HMAC_SECRET = loadEnv("HMAC_EMAIL_SECRET");
    private static final byte[] SALT = loadSalt();

    private static String loadEnv(String key) {
        String value = dotenv.get(key);
        if (value == null || value.isBlank()) {
            System.err.println("[SecurityUtils] Змінна " + key + " відсутня — шифрування на клієнті вимкнено (використовуються Edge Functions)");
            return null;
        }
        return value;
    }

    private static byte[] loadSalt() {
        String saltHex = loadEnv("ENCRYPTION_SALT");
        if (saltHex == null) return null;
        return hexToBytes(saltHex);
    }

    private static final int AES_KEY_SIZE    = 256;
    private static final int GCM_IV_LENGTH   = 12;
    private static final int GCM_TAG_LENGTH  = 128;
    private static final int ITERATION_COUNT = 310_000; // OWASP 2023

    // ── Thread-safe кеш ключа ─────────────────────────────────────
    private static volatile SecretKey cachedSecretKey;
    private static final Object KEY_LOCK = new Object();

    // ─────────────────────────────────────────────────────────────
    // Шифрування (AES-256-GCM) — без змін, логіка була правильна
    // ─────────────────────────────────────────────────────────────
    public static String encrypt(String plainText) {
        if (plainText == null || plainText.isEmpty()) return null;
        if (MASTER_PASSWORD == null) return plainText;
        try {
            byte[] iv = new byte[GCM_IV_LENGTH];
            new SecureRandom().nextBytes(iv);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, getSecretKey(), new GCMParameterSpec(GCM_TAG_LENGTH, iv));
            byte[] cipherText = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));

            byte[] output = new byte[GCM_IV_LENGTH + cipherText.length];
            System.arraycopy(iv,         0, output, 0,             GCM_IV_LENGTH);
            System.arraycopy(cipherText, 0, output, GCM_IV_LENGTH, cipherText.length);

            return Base64.getEncoder().encodeToString(output);
        } catch (Exception e) {
            System.err.println("[SecurityUtils] Помилка шифрування: " + e.getMessage());
            return null;
        }
    }

    // Розшифрування — без змін
    public static String decrypt(String encryptedText) {
        if (encryptedText == null || encryptedText.isEmpty()) return null;
        if (MASTER_PASSWORD == null) return encryptedText;
        try {
            byte[] decoded = Base64.getDecoder().decode(encryptedText);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, getSecretKey(),
                    new GCMParameterSpec(GCM_TAG_LENGTH, decoded, 0, GCM_IV_LENGTH));
            byte[] plain = cipher.doFinal(decoded, GCM_IV_LENGTH, decoded.length - GCM_IV_LENGTH);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (Exception e) {
            System.err.println("[SecurityUtils] Помилка розшифрування: " + e.getMessage());
            return null;
        }
    }

    // ─────────────────────────────────────────────────────────────
    // hash() — тепер HMAC-SHA256 замість чистого SHA-256
    // Детермінований (однаковий вхід = однаковий вихід) але
    // захищений від rainbow tables завдяки секретному ключу
    // ─────────────────────────────────────────────────────────────
    public static String hash(String input) {
        if (input == null) return null;
        if (HMAC_SECRET == null) return input.toLowerCase().trim();
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec keySpec = new SecretKeySpec(
                    HMAC_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            mac.init(keySpec);
            byte[] result = mac.doFinal(input.toLowerCase().trim() // нормалізація email
                    .getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(result);
        } catch (Exception e) {
            System.err.println("[SecurityUtils] Помилка HMAC: " + e.getMessage());
            return null;
        }
    }

    // ─────────────────────────────────────────────────────────────
    // hashPassword() — збільшили ітерації до 310_000
    // Логіка зберігання salt:hash залишається
    // ─────────────────────────────────────────────────────────────
    public static String hashPassword(String password) {
        if (password == null || password.isEmpty()) return null;
        try {
            byte[] salt = new byte[16];
            new SecureRandom().nextBytes(salt);

            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            KeySpec spec = new PBEKeySpec(password.toCharArray(), salt, ITERATION_COUNT, 256);
            byte[] hash = factory.generateSecret(spec).getEncoded();

            ((PBEKeySpec) spec).clearPassword(); // очищаємо пароль з пам'яті

            return Base64.getEncoder().encodeToString(salt) + ":" +
                    Base64.getEncoder().encodeToString(hash);
        } catch (Exception e) {
            System.err.println("[SecurityUtils] Помилка хешування пароля: " + e.getMessage());
            return null;
        }
    }

    // validatePassword() — без змін, логіка constant-time порівняння правильна
    public static boolean validatePassword(String originalPassword, String storedPasswordHash) {
        if (originalPassword == null || storedPasswordHash == null) return false;
        try {
            String[] parts = storedPasswordHash.split(":");
            if (parts.length != 2) return false;

            byte[] salt       = Base64.getDecoder().decode(parts[0]);
            byte[] storedHash = Base64.getDecoder().decode(parts[1]);

            SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            KeySpec spec = new PBEKeySpec(originalPassword.toCharArray(), salt, ITERATION_COUNT, 256);
            byte[] computedHash = factory.generateSecret(spec).getEncoded();
            ((PBEKeySpec) spec).clearPassword();

            // Constant-time порівняння — правильно, залишаємо
            int diff = storedHash.length ^ computedHash.length;
            for (int i = 0; i < storedHash.length && i < computedHash.length; i++) {
                diff |= storedHash[i] ^ computedHash[i];
            }
            return diff == 0;
        } catch (Exception e) {
            return false;
        }
    }

    // ─────────────────────────────────────────────────────────────
    // Приватні утиліти
    // ─────────────────────────────────────────────────────────────

    // Thread-safe отримання ключа (double-checked locking)
    private static SecretKey getSecretKey() {
        if (MASTER_PASSWORD == null || SALT == null) return null; // ← додай це
        if (cachedSecretKey != null) return cachedSecretKey;
        synchronized (KEY_LOCK) {
            if (cachedSecretKey != null) return cachedSecretKey;
            try {
                SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
                KeySpec spec = new PBEKeySpec(MASTER_PASSWORD.toCharArray(), SALT, ITERATION_COUNT, AES_KEY_SIZE);
                SecretKey tmp = factory.generateSecret(spec);
                cachedSecretKey = new SecretKeySpec(tmp.getEncoded(), "AES");
                ((PBEKeySpec) spec).clearPassword();
                return cachedSecretKey;
            } catch (Exception e) {
                throw new RuntimeException("[SecurityUtils] Критична помилка криптографії", e);
            }
        }
    }

    private static byte[] hexToBytes(String hex) {
        int len = hex.length();
        byte[] data = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            data[i / 2] = (byte) ((Character.digit(hex.charAt(i), 16) << 4)
                    + Character.digit(hex.charAt(i + 1), 16));
        }
        return data;
    }
}