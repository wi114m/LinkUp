package edu.linkup.utils;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class SingleInstanceTest {

    @Test void secondLaunchAsksFirstToShow(@TempDir Path dir) throws Exception {
        CountDownLatch shown = new CountDownLatch(1);
        assertTrue(SingleInstance.acquire(dir));
        try {
            SingleInstance.setOnShow(shown::countDown);
            assertTrue(SingleInstance.signal(dir.resolve("instance.port")));
            assertTrue(shown.await(2, TimeUnit.SECONDS));
        } finally {
            SingleInstance.release();
        }
    }

    @Test void deadFirstInstanceDoesNotAnswer(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("instance.port"), "1");
        assertFalse(SingleInstance.signal(dir.resolve("instance.port")));
    }
}
