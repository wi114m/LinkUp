package edu.linkup.utils;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class MediaUrlsTest {

    private static final String OURS = EdgeFunctionClient.supabaseUrl() + "/storage/v1/object/public/media/linkup/chat-files/u1/v.mp4";
    private static final String CLD = "https://res.cloudinary.com/demo/video/upload/v1/linkup/chat-files/a.mp4";

    @Test
    void recognisesOurStorageAndDeadCloudinary() {
        assertTrue(MediaUrls.isOurs(OURS));
        assertFalse(MediaUrls.isOurs(CLD));
        assertTrue(MediaUrls.isLegacyCloudinary(CLD));
        assertFalse(MediaUrls.isLegacyCloudinary(OURS));
        assertFalse(MediaUrls.isOurs(EdgeFunctionClient.supabaseUrl() + "/storage/v1/object/public/avatars/x.png"));
    }

    @Test
    void videoPosterIsTheJpgNextToIt() {
        assertEquals(OURS.replace(".mp4", ".jpg"), MediaUrls.videoPoster(OURS));
        assertEquals(OURS.replace(".mp4", ".jpg"), MediaUrls.videoPoster(OURS + "#lk=secret"));
        assertNull(MediaUrls.videoPoster(CLD), "у Cloudinary кадру більше немає");
        assertNull(MediaUrls.videoPoster("file:/C:/v.mp4"));
        assertEquals(OURS.replace(".mp4", ".jpg"), MediaContent.videoThumbnail(OURS));
    }

    @BeforeAll
    static void fx() { Fx.start(); }

    /** Для чужих і мертвих адрес restore не питаємо: одразу «недоступний», без мережі. */
    @Test
    void restoreIsNotAskedForForeignUrls() throws Exception {
        for (String url : new String[]{CLD, "https://example.com/a.png", null}) {
            CountDownLatch done = new CountDownLatch(1);
            AtomicReference<MediaRestore.Outcome> got = new AtomicReference<>();
            AtomicReference<Boolean> back = new AtomicReference<>(false);
            Fx.run(() -> MediaRestore.recover(url, () -> back.set(true), o -> { got.set(o); done.countDown(); }));
            assertTrue(done.await(2, TimeUnit.SECONDS));
            assertEquals(MediaRestore.Outcome.GONE, got.get());
            assertFalse(back.get());
        }
    }
}
