package edu.linkup.utils;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** Кадр обкладинки з локального відео (файл задає -Dlinkup.test.video, інакше тест пропускається). */
class VideoPosterTest {

    @Test
    void grabsJpegUpTo720px() throws Exception {
        String path = System.getProperty("linkup.test.video");
        Assumptions.assumeTrue(path != null && new File(path).isFile(), "немає тестового відео");
        Fx.start();
        File jpg = VideoPoster.grab(new File(path)).get(20, TimeUnit.SECONDS);
        Assumptions.assumeTrue(jpg != null, "JavaFX Media не відтворює відео в цьому середовищі");
        BufferedImage img = ImageIO.read(jpg);
        assertNotNull(img);
        assertEquals(720, Math.max(img.getWidth(), img.getHeight()));
        assertTrue(jpg.length() <= MediaUploader.limitFor("image/jpeg", true));
        jpg.delete();
    }
}
