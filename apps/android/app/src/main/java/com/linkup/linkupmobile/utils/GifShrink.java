package com.linkup.linkupmobile.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;

import com.bumptech.glide.Glide;
import com.bumptech.glide.gifdecoder.GifDecoder;
import com.bumptech.glide.gifdecoder.GifHeader;
import com.bumptech.glide.gifdecoder.GifHeaderParser;
import com.bumptech.glide.gifdecoder.StandardGifDecoder;
import com.bumptech.glide.load.resource.gif.GifBitmapProvider;

import java.nio.ByteBuffer;

/**
 * Великий GIF → менший, щоб пройшов у сховище (GIF до 5 МБ).
 * Кадри розпаковує декодер Glide, далі — зменшення до потрібного розміру (аватар ~480 px, банер ~960 px)
 * і новий GIF зі спільною палітрою (GifEncoder). Якщо не влазить — менший розмір, потім кожен другий кадр.
 * Викликати лише у фоновому потоці.
 */
public final class GifShrink {

    private GifShrink() { }

    /** Готовий до завантаження GIF: оригінал, якщо вже вміщається, стиснений — або null, якщо не вдалося. */
    public static byte[] fit(Context c, byte[] src, int maxDim, int limit) {
        if (src.length <= limit) return src;
        try {
            GifHeaderParser parser = new GifHeaderParser();
            parser.setData(src);
            GifHeader header = parser.parseHeader();
            if (header.getStatus() != GifDecoder.STATUS_OK || header.getNumFrames() <= 0) return null;
            Glide g = Glide.get(c);
            GifDecoder.BitmapProvider bp = new GifBitmapProvider(g.getBitmapPool(), g.getArrayPool());
            int[] dims = {maxDim, maxDim * 3 / 4, maxDim / 2};
            for (int d : dims) {
                for (int skip = 1; skip <= 2; skip++) {
                    byte[] out = encode(bp, header, src, d, skip, limit);
                    if (out != null && out.length <= limit) return out;
                }
            }
        } catch (Throwable t) {
            Log.w("GifShrink", "failed", t);
        }
        return null;
    }

    private static byte[] encode(GifDecoder.BitmapProvider bp, GifHeader header, byte[] src, int maxDim, int skip, int limit) {
        int W = header.getWidth(), H = header.getHeight();
        float s = Math.min(1f, (float) maxDim / Math.max(W, H));
        int w = Math.max(1, Math.round(W * s)), h = Math.max(1, Math.round(H * s));
        int sample = Integer.highestOneBit(Math.max(1, (int) (1f / s)));
        StandardGifDecoder dec = new StandardGifDecoder(bp, header, ByteBuffer.wrap(src), sample);
        dec.setDefaultBitmapConfig(Bitmap.Config.ARGB_8888);
        try {
            int n = dec.getFrameCount();
            int[] px = new int[w * h];
            // 1) зразки пікселів з ~12 кадрів — для спільної палітри
            int every = Math.max(1, n / 12);
            int picked = (n + every - 1) / every;
            int[] samples = new int[200_000];
            int stride = Math.max(1, (w * h * picked) / samples.length);
            int ns = 0;
            boolean alpha = false;
            for (int i = 0; i < n; i++) {
                dec.advance();
                Bitmap f = dec.getNextFrame(); // кожен кадр — бо наступний складається з попереднього
                if (f == null || i % every != 0) continue;
                pixels(f, w, h, px);
                for (int k = 0; k < px.length && ns < samples.length; k += stride) {
                    samples[ns++] = px[k];
                    if ((px[k] >>> 24) < 0x80) alpha = true;
                }
            }
            GifEncoder enc = new GifEncoder();
            enc.train(samples, ns, alpha);
            enc.start(w, h);
            // 2) кадри; пропущені віддають свій час наступному, тож швидкість анімації та сама
            dec.resetFrameIndex();
            int carry = 0;
            for (int i = 0; i < n; i++) {
                dec.advance();
                Bitmap f = dec.getNextFrame();
                int delay = dec.getDelay(i);
                carry += delay > 0 ? delay : 100;
                if (f == null || (i % skip != skip - 1 && i != n - 1)) continue;
                pixels(f, w, h, px);
                enc.addFrame(px, carry);
                carry = 0;
                if (enc.size() > limit) return null; // уже завелике — далі не кодуємо
            }
            return enc.finish();
        } finally {
            dec.clear();
        }
    }

    private static void pixels(Bitmap f, int w, int h, int[] out) {
        Bitmap sc = f.getWidth() == w && f.getHeight() == h ? f : Bitmap.createScaledBitmap(f, w, h, true);
        sc.getPixels(out, 0, w, 0, 0, w, h);
        if (sc != f) sc.recycle();
    }
}
