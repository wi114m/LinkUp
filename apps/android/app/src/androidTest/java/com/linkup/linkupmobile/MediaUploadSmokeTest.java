package com.linkup.linkupmobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.api.MediaUploader;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayOutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import okhttp3.Request;
import okhttp3.Response;

/**
 * Живий ланцюжок завантаження (потрібен вхід в акаунт на пристрої): presign → PUT у Supabase Storage →
 * файл відкривається за публічною адресою. Вантажить одне крихітне тестове фото (~2 КБ).
 */
@RunWith(AndroidJUnit4.class)
public class MediaUploadSmokeTest {

    @Test
    public void uploadsTinyPhotoAndItIsPublic() throws Exception {
        Bitmap b = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
        new Canvas(b).drawColor(Color.rgb(125, 107, 91));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 80, out);
        byte[] jpg = out.toByteArray();

        final String[] url = new String[1];
        final String[] err = new String[1];
        CountDownLatch done = new CountDownLatch(1);
        new Handler(Looper.getMainLooper()).post(() -> MediaUploader.upload(jpg, "smoke.jpg", "image/jpeg",
                MediaUploader.FOLDER_CHAT, new MediaUploader.UploadCallback() {
                    @Override public void onSuccess(@NonNull String u) { url[0] = u; done.countDown(); }
                    @Override public void onError(@NonNull String m) { err[0] = m; done.countDown(); }
                }));
        assertTrue("timeout", done.await(60, TimeUnit.SECONDS));
        Log.i("MediaUploadSmoke", "url=" + url[0] + " err=" + err[0]);
        assertNull("upload error: " + err[0], err[0]);
        assertNotNull(url[0]);
        assertTrue(url[0], url[0].startsWith(EdgeClient.SUPABASE_URL + "/storage/v1/object/public/media/linkup/chat-files/"));

        try (Response r = EdgeClient.http().newCall(new Request.Builder().url(url[0]).build()).execute()) {
            byte[] body = r.body() != null ? r.body().bytes() : new byte[0];
            Log.i("MediaUploadSmoke", "GET " + r.code() + " " + r.header("Content-Type") + " " + body.length + "B");
            assertEquals(200, r.code());
            assertEquals(jpg.length, body.length);
            assertTrue(String.valueOf(r.header("Content-Type")), String.valueOf(r.header("Content-Type")).startsWith("image/jpeg"));
        }
    }
}
