package com.linkup.linkupmobile;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.linkup.linkupmobile.utils.VideoCompressor;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/** Стиснення відео перед надсиланням: 1080×1920 12 с (~18 МБ) → 720 за коротшою стороною, у рази менше. */
@RunWith(AndroidJUnit4.class)
public class VideoCompressorTest {

    @Test
    public void compressesPortrait1080pTo720() throws Exception {
        Context test = InstrumentationRegistry.getInstrumentation().getContext();
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File src = new File(app.getCacheDir(), "test_src.mp4");
        try (InputStream in = test.getAssets().open("test_1080x1920.mp4"); OutputStream out = new FileOutputStream(src)) {
            byte[] b = new byte[64 * 1024];
            int r;
            while ((r = in.read(b)) > 0) out.write(b, 0, r);
        }
        long t0 = System.currentTimeMillis();
        File out = VideoCompressor.compress(app, Uri.fromFile(src));
        long ms = System.currentTimeMillis() - t0;
        assertNotNull("compress returned null", out);

        MediaMetadataRetriever r = new MediaMetadataRetriever();
        r.setDataSource(out.getAbsolutePath());
        int w = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
        int h = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
        long dur = Long.parseLong(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
        int rot = Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION));
        // як буде видно на екрані: вертикальне має лишитися вертикальним
        int shownW = rot == 90 || rot == 270 ? h : w, shownH = rot == 90 || rot == 270 ? w : h;
        r.release();
        Log.i("VideoCompressorTest", "in=" + src.length() + " out=" + out.length() + " " + w + "x" + h + " rot=" + rot + " shown=" + shownW + "x" + shownH + " dur=" + dur + "ms took=" + ms + "ms");

        assertTrue("short side should be 720, got " + w + "x" + h, Math.min(w, h) == 720);
        assertTrue("must stay portrait, shown " + shownW + "x" + shownH, shownH > shownW);
        assertTrue("should be much smaller: " + out.length(), out.length() < src.length() / 3);
        assertTrue("duration kept: " + dur, dur > 11_000);
        //noinspection ResultOfMethodCallIgnored
        out.delete();
        //noinspection ResultOfMethodCallIgnored
        src.delete();
    }
}
