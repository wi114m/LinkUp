package edu.linkup.utils;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.*;
import java.net.NetworkInterface;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Properties;

public class SessionManager {

    private static final String FOLDER_PATH = System.getProperty("user.home") + File.separator + ".linkup";
    private static final String FILE_PATH   = FOLDER_PATH + File.separator + "session.enc";
    private static final String SALT_PATH   = FOLDER_PATH + File.separator + "session.salt";
    /** Сесія, зашифрована сховищем ОС (на Windows це DPAPI, на Linux — LinuxKeystore). session.enc + session.salt — старий формат, лише для міграції. */
    private static final String DPAPI_PATH  = FOLDER_PATH + File.separator + "session.dpapi";

    private static final int GCM_IV_LEN  = 12;
    private static final int GCM_TAG_LEN = 128;
    private static final int PBKDF2_ITER = 310_000;

    // ─── SessionData (без Serializable!) ──────────────────────────────
    public static class SessionData {
        public String email;
        public String token; // було "password" — тепер тільки токен

        public boolean notificationsEnabled      = true;
        public boolean soundEnabled              = true;
        public boolean emailNotificationsEnabled = false;
        public String  selectedSound             = "LinkUp Sound 1";

        public SessionData(String email, String token) {
            this.email = email;
            this.token = token;
        }
    }

    // ─── Зберегти (при логіні) ────────────────────────────────────────
    public static void saveSession(String email, String token) {
        saveSessionObject(new SessionData(email, token));
    }

    // ─── Зберегти об'єкт (при оновленні налаштувань) ─────────────────
    // Формат: Properties (key=value), зашифровані сховищем ОС (див. OsKeystore) у session.dpapi.
    // Без сховища ОС — старий формат session.enc: AES-256-GCM із ключем PBKDF2(користувач+MAC, сіль).
    private static void saveSessionObject(SessionData data) {
        try {
            Files.createDirectories(Paths.get(FOLDER_PATH));
            byte[] plaintext = serialize(data);
            try {
                if (OsKeystore.available()) {
                    writeAtomically(Paths.get(DPAPI_PATH), OsKeystore.protect(plaintext));
                    deleteLegacyFiles();   // слабко захищена копія більше не потрібна
                    return;
                }
                writeLegacy(plaintext);
            } finally {
                java.util.Arrays.fill(plaintext, (byte) 0);
            }
        } catch (Exception e) {
            System.err.println("[SessionManager] Помилка збереження: " + e.getMessage());
        }
    }

    // ─── Зчитати сесію ────────────────────────────────────────────────
    public static SessionData loadSession() {
        Path dpapi = Paths.get(DPAPI_PATH);
        Path legacy = Paths.get(FILE_PATH);
        if (!Files.exists(dpapi) && !Files.exists(legacy)) return null;

        try {
            if (Files.exists(dpapi) && OsKeystore.available()) {
                return deserialize(OsKeystore.unprotect(Files.readAllBytes(dpapi)));
            }
            // Сесія збережена старою версією: читаємо востаннє й одразу переносимо в сховище ОС
            SessionData data = deserialize(readLegacy());
            if (OsKeystore.available()) saveSessionObject(data);
            return data;
        } catch (Exception e) {
            // Файл підмінений, пошкоджений або з іншого облікового запису Windows — очищаємо
            System.err.println("[SessionManager] Сесія недійсна, очищення.");
            clearSession();
            return null;
        }
    }

    // ─── Налаштування (API без змін, щоб не чіпати інший код) ────────

    public static boolean isNotificationsEnabled() {
        SessionData d = loadSession();
        return d == null || d.notificationsEnabled;
    }

    public static boolean isSoundEnabled() {
        SessionData d = loadSession();
        return d == null || d.soundEnabled;
    }

    public static boolean isEmailEnabled() {
        SessionData d = loadSession();
        return d != null && d.emailNotificationsEnabled;
    }

    public static String getSelectedSound() {
        SessionData d = loadSession();
        return (d != null && d.selectedSound != null) ? d.selectedSound : "LinkUp Sound 1";
    }

    public static void updateSettings(boolean notifications, boolean sound,
                                      boolean email, String selectedSound) {
        SessionData data = loadSession();
        if (data == null) return;

        data.notificationsEnabled      = notifications;
        data.soundEnabled              = sound;
        data.emailNotificationsEnabled = email;
        data.selectedSound             = (selectedSound != null) ? selectedSound : "LinkUp Sound 1";

        saveSessionObject(data);
        // System.out.println видалено — не логуємо стан налаштувань
    }

    public static void clearSession() {
        LocalCache.clear();   // кеш чатів прив'язаний до сесії — разом із нею й зникає
        try {
            Files.deleteIfExists(Paths.get(DPAPI_PATH));
            deleteLegacyFiles();
        } catch (IOException e) {
            System.err.println("[SessionManager] Помилка видалення сесії: " + e.getMessage());
        }
    }

    // ─── Формат і файли ───────────────────────────────────────────────

    private static byte[] serialize(SessionData data) throws IOException {
        Properties props = new Properties();
        props.setProperty("email",                data.email  != null ? data.email  : "");
        props.setProperty("token",                data.token  != null ? data.token  : "");
        props.setProperty("notificationsEnabled", String.valueOf(data.notificationsEnabled));
        props.setProperty("soundEnabled",         String.valueOf(data.soundEnabled));
        props.setProperty("emailNotifications",   String.valueOf(data.emailNotificationsEnabled));
        props.setProperty("selectedSound",        data.selectedSound != null ? data.selectedSound : "LinkUp Sound 1");
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        props.store(baos, null);
        return baos.toByteArray();
    }

    private static SessionData deserialize(byte[] plaintext) throws IOException {
        Properties props = new Properties();
        props.load(new ByteArrayInputStream(plaintext));
        java.util.Arrays.fill(plaintext, (byte) 0);
        SessionData data = new SessionData(props.getProperty("email", ""), props.getProperty("token", ""));
        data.notificationsEnabled      = Boolean.parseBoolean(props.getProperty("notificationsEnabled", "true"));
        data.soundEnabled              = Boolean.parseBoolean(props.getProperty("soundEnabled", "true"));
        data.emailNotificationsEnabled = Boolean.parseBoolean(props.getProperty("emailNotifications", "false"));
        data.selectedSound             = props.getProperty("selectedSound", "LinkUp Sound 1");
        return data;
    }

    /** Запис через тимчасовий файл: обірваний запис не залишить пошкоджену сесію. */
    private static void writeAtomically(Path target, byte[] bytes) throws IOException {
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.write(tmp, bytes);
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /** Старий формат (без сховища ОС): Base64( IV[12] + AES-256-GCM ). */
    private static void writeLegacy(byte[] plaintext) throws Exception {
        SecretKey key = deriveKey(getMachineId(), loadOrCreateSalt());
        byte[] iv = new byte[GCM_IV_LEN];
        new SecureRandom().nextBytes(iv);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_LEN, iv));
        byte[] ciphertext = cipher.doFinal(plaintext);
        byte[] output = new byte[iv.length + ciphertext.length];
        System.arraycopy(iv, 0, output, 0, iv.length);
        System.arraycopy(ciphertext, 0, output, iv.length, ciphertext.length);
        writeAtomically(Paths.get(FILE_PATH), Base64.getEncoder().encode(output));
    }

    private static byte[] readLegacy() throws Exception {
        SecretKey key = deriveKey(getMachineId(), loadOrCreateSalt());
        byte[] raw = Base64.getDecoder().decode(Files.readAllBytes(Paths.get(FILE_PATH)));
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_LEN, raw, 0, GCM_IV_LEN));
        return cipher.doFinal(raw, GCM_IV_LEN, raw.length - GCM_IV_LEN);
    }

    private static void deleteLegacyFiles() throws IOException {
        Files.deleteIfExists(Paths.get(FILE_PATH));
        Files.deleteIfExists(Paths.get(SALT_PATH));
    }

    // ─── Приватні утиліти ─────────────────────────────────────────────

    private static SecretKey deriveKey(String machineId, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(machineId.toCharArray(), salt, PBKDF2_ITER, 256);
        SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        byte[] keyBytes = factory.generateSecret(spec).getEncoded();
        spec.clearPassword();
        return new SecretKeySpec(keyBytes, "AES");
    }

    private static String getMachineId() {
        try {
            NetworkInterface ni = NetworkInterface.getByIndex(1);
            byte[] mac = (ni != null) ? ni.getHardwareAddress() : null;
            String macStr = Base64.getEncoder().encodeToString(
                    mac != null ? mac : new byte[]{1, 2, 3, 4, 5, 6}
            );
            return System.getProperty("user.name", "linkup") + ":" + macStr;
        } catch (Exception e) {
            return System.getProperty("user.name", "linkup") + ":fallback";
        }
    }

    private static byte[] loadOrCreateSalt() throws IOException {
        Path saltPath = Paths.get(SALT_PATH);
        if (Files.exists(saltPath)) {
            return Base64.getDecoder().decode(Files.readAllBytes(saltPath));
        }
        byte[] salt = new byte[32];
        new SecureRandom().nextBytes(salt);
        Files.write(saltPath, Base64.getEncoder().encode(salt));
        return salt;
    }
}