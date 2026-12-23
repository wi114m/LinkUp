package edu.linkup.utils;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

import static org.junit.jupiter.api.Assertions.*;

/** Секрети на Linux: ключ у сховищі паролів або у файлі, і жоден збій не затирає старий ключ. */
class LinuxKeystoreTest {

    private static final byte[] SECRET = "token".getBytes();

    private static final class Ring implements LinuxKeystore.Keyring {
        String value;
        boolean locked;
        int saves;
        @Override public String load() { return locked ? null : value; }
        @Override public boolean save(String v) { if (locked) return false; saves++; value = v; return true; }
    }

    @Test
    void keyringKeepsKeyBetweenRuns(@TempDir Path dir) {
        Ring ring = new Ring();
        byte[] blob = new LinuxKeystore(dir, ring).protect(SECRET);
        assertEquals(LinuxKeystore.KEYRING, blob[0]);
        assertArrayEquals(SECRET, new LinuxKeystore(dir, ring).unprotect(blob));
        assertFalse(Files.exists(dir.resolve("device.key")));
    }

    @Test
    void withoutKeyringUsesPrivateFile(@TempDir Path dir) throws Exception {
        Ring none = new Ring();
        none.locked = true;
        byte[] blob = new LinuxKeystore(dir, none).protect(SECRET);
        assertEquals(LinuxKeystore.FILE, blob[0]);
        assertArrayEquals(SECRET, new LinuxKeystore(dir, none).unprotect(blob));
        if (!Os.WINDOWS) assertEquals("rw-------",
                PosixFilePermissions.toString(Files.getPosixFilePermissions(dir.resolve("device.key"))));
    }

    @Test
    void lockedKeyringNeverLosesOldKey(@TempDir Path dir) {
        Ring ring = new Ring();
        byte[] old = new LinuxKeystore(dir, ring).protect(SECRET);
        ring.locked = true;
        assertThrows(IllegalStateException.class, () -> new LinuxKeystore(dir, ring).unprotect(old));
        // сховище відповідає «немає», хоча ключ там був
        Ring empty = new Ring();
        assertEquals(LinuxKeystore.FILE, new LinuxKeystore(dir, empty).protect(SECRET)[0]);
        assertEquals(0, empty.saves);
        ring.locked = false;
        assertArrayEquals(SECRET, new LinuxKeystore(dir, ring).unprotect(old));
    }

    @Test
    void changedBlobIsRejected(@TempDir Path dir) {
        LinuxKeystore k = new LinuxKeystore(dir, new Ring());
        byte[] blob = k.protect(SECRET);
        blob[blob.length - 1] ^= 1;
        assertThrows(IllegalStateException.class, () -> k.unprotect(blob));
    }
}
