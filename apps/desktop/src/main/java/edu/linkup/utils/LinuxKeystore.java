package edu.linkup.utils;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Set;

/**
 * Захист секретів на Linux: AES-256-GCM випадковим ключем. Ключ лежить у сховищі паролів системи
 * (GNOME Keyring або KWallet, через secret-tool), а де його немає — у файлі, який читає лише власник.
 *
 * <p>Перший байт блоба каже, яким ключем його зашифровано. Тож якщо сховище тимчасово недоступне,
 * виникає помилка, а не новий ключ, який зробив би старі дані нечитними.
 */
final class LinuxKeystore {

    static final byte KEYRING = 1, FILE = 2;
    private static final int IV = 12;
    private static final SecureRandom RNG = new SecureRandom();

    /** Сховище паролів системи; окремий інтерфейс — для тестів. */
    interface Keyring {
        String load();
        boolean save(String value);
    }

    private final Path file, keyringUsed;
    private final Keyring keyring;
    private byte[] keyringKey, fileKey;

    LinuxKeystore(Path dir, Keyring keyring) {
        this.file = dir.resolve("device.key");
        this.keyringUsed = dir.resolve("device.keyring");
        this.keyring = keyring;
    }

    synchronized byte[] protect(byte[] plain) {
        try {
            byte kind = Files.exists(file) ? FILE : KEYRING;
            byte[] key = kind == KEYRING ? keyring(true) : null;
            if (key == null) { kind = FILE; key = file(true); }
            byte[] iv = new byte[IV];
            RNG.nextBytes(iv);
            Cipher c = cipher(Cipher.ENCRYPT_MODE, key, iv, kind);
            byte[] body = c.doFinal(plain);
            byte[] out = new byte[1 + IV + body.length];
            out[0] = kind;
            System.arraycopy(iv, 0, out, 1, IV);
            System.arraycopy(body, 0, out, 1 + IV, body.length);
            return out;
        } catch (GeneralSecurityException | IOException e) {
            throw new IllegalStateException("keystore protect: " + e.getMessage(), e);
        }
    }

    synchronized byte[] unprotect(byte[] blob) {
        try {
            if (blob.length <= 1 + IV) throw new IllegalStateException("keystore: short blob");
            byte[] key = blob[0] == KEYRING ? keyring(false) : blob[0] == FILE ? file(false) : null;
            if (key == null) throw new IllegalStateException("keystore: key unavailable");
            return cipher(Cipher.DECRYPT_MODE, key, Arrays.copyOfRange(blob, 1, 1 + IV), blob[0])
                    .doFinal(blob, 1 + IV, blob.length - 1 - IV);
        } catch (GeneralSecurityException | IOException e) {
            throw new IllegalStateException("keystore unprotect: " + e.getMessage(), e);
        }
    }

    private static Cipher cipher(int mode, byte[] key, byte[] iv, byte kind) throws GeneralSecurityException {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        c.updateAAD(new byte[]{kind});
        return c;
    }

    private byte[] keyring(boolean create) throws IOException {
        if (keyringKey != null) return keyringKey;
        byte[] k = decode(keyring.load());
        // Ключ уже зберігали, а прочитати не вийшло: сховище заблоковане. Новий ключ затер би старий
        if (k == null && create && !Files.exists(keyringUsed)) {
            byte[] fresh = newKey();
            if (keyring.save(Base64.getEncoder().encodeToString(fresh)) && Arrays.equals(fresh, decode(keyring.load()))) {
                k = fresh;
                Files.createDirectories(keyringUsed.getParent());
                Files.writeString(keyringUsed, "");
            }
        }
        return keyringKey = k;
    }

    private byte[] file(boolean create) throws IOException {
        if (fileKey != null) return fileKey;
        if (create && !Files.exists(file)) {
            Files.createDirectories(file.getParent());
            try {
                if (Os.WINDOWS) Files.createFile(file);
                else Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
                Files.writeString(file, Base64.getEncoder().encodeToString(newKey()), StandardOpenOption.WRITE);
            } catch (FileAlreadyExistsException ignored) { }   // встиг інший процес
        }
        return fileKey = Files.exists(file) ? decode(Files.readString(file)) : null;
    }

    private static byte[] newKey() {
        byte[] k = new byte[32];
        RNG.nextBytes(k);
        return k;
    }

    private static byte[] decode(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            byte[] k = Base64.getDecoder().decode(s.trim());
            return k.length == 32 ? k : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** secret-tool із пакета libsecret-tools. Ключ передається через stdin, у списку процесів його не видно. */
    static final class SecretTool implements Keyring {
        private static final int TIMEOUT = 30;   // система може попросити розблокувати сховище

        @Override public String load() {
            return Os.run(TIMEOUT, null, "secret-tool", "lookup", "application", "linkup", "key", "device");
        }

        @Override public boolean save(String value) {
            return Os.run(TIMEOUT, value, "secret-tool", "store", "--label=LinkUp", "application", "linkup", "key", "device") != null;
        }
    }
}
