package com.linkup.linkupmobile.ui.chat;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.MediaMetadataRetriever;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import com.linkup.linkupmobile.data.api.MediaRestore;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Обкладинка, назва й виконавець треку — з самого файлу (теги ID3 / MP4). Немає обкладинки — малюємо свою
 * з кольорів, що виводяться з назви (однакова назва — однакова обкладинка). Кольори фону плеєра беремо з обкладинки.
 */
public final class MusicMeta {

    public static final class Info {
        public final Bitmap art;
        /** null — у файлі немає (тоді показуємо назву файлу). */
        public final String title, artist;
        /** Темний фон плеєра й два яскраві кольори для плям. */
        public final int base, c1, c2;
        public final boolean drawn;

        Info(Bitmap art, String title, String artist, int base, int c1, int c2, boolean drawn) {
            this.art = art;
            this.title = title;
            this.artist = artist;
            this.base = base;
            this.c1 = c1;
            this.c2 = c2;
            this.drawn = drawn;
        }
    }

    public interface Callback { void on(Info i); }

    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Info> CACHE = new LruCache<String, Info>(24 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Info v) { return v.art != null ? v.art.getByteCount() : 1024; }
    };
    private static final Map<String, List<Callback>> WAITING = new HashMap<>();
    private static final Map<String, Long> FAILED = new HashMap<>();

    private MusicMeta() { }

    /** Уже відоме (без чекання) або null. */
    public static Info peek(String url) { return url != null ? CACHE.get(url) : null; }

    /** Дістати інфо; колбек — у головному потоці (одразу, якщо вже є). fallbackName — для намальованої обкладинки. */
    public static void load(String url, String fallbackName, Callback cb) {
        if (url == null) { cb.on(drawn(fallbackName)); return; }
        Info have = CACHE.get(url);
        if (have != null && !have.drawn) { cb.on(have); return; }
        if (have == null) cb.on(drawn(fallbackName != null ? fallbackName : url)); // поки читаємо файл — своя обкладинка
        if (!mayRead(url)) return;
        Long failed = FAILED.get(url);
        if (failed != null && System.currentTimeMillis() - failed < 60_000) return; // щойно не вийшло — не смикаємо мережу щоразу
        synchronized (WAITING) {
            List<Callback> w = WAITING.get(url);
            if (w != null) { w.add(cb); return; }
            w = new ArrayList<>();
            w.add(cb);
            WAITING.put(url, w);
        }
        IO.execute(() -> {
            Info i = read(url, fallbackName);
            MAIN.post(() -> {
                if (i != null) { CACHE.put(url, i); FAILED.remove(url); } else FAILED.put(url, System.currentTimeMillis());
                List<Callback> w;
                synchronized (WAITING) { w = WAITING.remove(url); }
                if (w == null || i == null) return;
                for (Callback c : w) c.on(i);
            });
        });
    }

    /**
     * Читати теги без дії людини можна лише з нашого сховища (або вже завантажений трек): інакше саме відкриття чату
     * зверталося б до будь-якого сервера з повідомлення, і відправник бачив би IP-адресу.
     */
    private static boolean mayRead(String url) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return true; // свій файл, що саме надсилається
        if (MediaRestore.isOurs(url)) return true;
        File f = VoicePlayer.cached(url);
        return f != null && f.exists();
    }

    private static Info read(String url, String fallbackName) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            File cached = VoicePlayer.cached(url);
            if (cached != null && cached.exists()) r.setDataSource(cached.getAbsolutePath());
            else if (url.startsWith("http")) r.setDataSource(url, new HashMap<>());
            else r.setDataSource(url);
            String title = clean(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE));
            String artist = clean(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST));
            if (artist == null) artist = clean(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST));
            byte[] pic = r.getEmbeddedPicture();
            Bitmap art = null;
            if (pic != null) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(pic, 0, pic.length, o);
                int s = 1;
                while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= 640) s *= 2;
                o = new BitmapFactory.Options();
                o.inSampleSize = s;
                art = BitmapFactory.decodeByteArray(pic, 0, pic.length, o);
            }
            if (art == null) {
                Info d = drawn(title != null ? title + artist : fallbackName);
                return new Info(d.art, title, artist, d.base, d.c1, d.c2, false);
            }
            int[] pal = palette(art);
            return new Info(art, title, artist, pal[0], pal[1], pal[2], false);
        } catch (Throwable t) {
            return null; // файл ще не доступний — спробуємо наступного разу, лишається намальована
        } finally {
            try { r.release(); } catch (Throwable ignored) { }
        }
    }

    private static String clean(String s) {
        if (s == null) return null;
        s = s.trim();
        return s.isEmpty() || "<unknown>".equalsIgnoreCase(s) ? null : s;
    }

    // Кольори з обкладинки

    /** [темний фон, яскравий 1, яскравий 2]. */
    static int[] palette(Bitmap b) {
        Bitmap s = Bitmap.createScaledBitmap(b, 12, 12, true);
        float[] best = null, second = null;
        float bestScore = -1f, secondScore = -1f;
        float sr = 0, sg = 0, sb = 0;
        float[] hsv = new float[3];
        for (int y = 0; y < 12; y++) {
            for (int x = 0; x < 12; x++) {
                int c = s.getPixel(x, y);
                sr += Color.red(c); sg += Color.green(c); sb += Color.blue(c);
                Color.colorToHSV(c, hsv);
                float score = hsv[1] * (0.35f + hsv[2]);
                if (score > bestScore) {
                    if (best != null && Math.abs(hue(best) - hsv[0]) > 40) { second = best; secondScore = bestScore; }
                    best = hsv.clone(); bestScore = score;
                } else if (score > secondScore && (best == null || Math.abs(hue(best) - hsv[0]) > 40)) {
                    second = hsv.clone(); secondScore = score;
                }
            }
        }
        if (s != b) s.recycle();
        int avg = Color.rgb(Math.round(sr / 144), Math.round(sg / 144), Math.round(sb / 144));
        float[] a = new float[3];
        Color.colorToHSV(avg, a);
        a[1] = Math.min(1f, a[1] * 1.1f + 0.08f);
        a[2] = Math.min(a[2], 0.24f); // фон темний, щоб білий текст читався
        int base = Color.HSVToColor(a);
        int c1 = best != null ? lift(best) : Color.HSVToColor(new float[]{a[0], 0.6f, 0.8f});
        int c2 = second != null ? lift(second) : Color.HSVToColor(new float[]{(a[0] + 40) % 360, 0.5f, 0.75f});
        return new int[]{base, c1, c2};
    }

    private static float hue(float[] h) { return h[0]; }

    private static int lift(float[] h) {
        float[] c = h.clone();
        c[1] = Math.max(0.45f, c[1]);
        c[2] = Math.max(0.6f, c[2]);
        return Color.HSVToColor(c);
    }

    // Своя обкладинка

    private static final int[][] SETS = {
            {0xFF2B2550, 0xFFFF8A5C, 0xFFB9A8FF}, {0xFF0F5257, 0xFFF2C14E, 0xFF9BE3DE}, {0xFF5A1544, 0xFFFF6B95, 0xFFFFD6E0},
            {0xFF1D3557, 0xFFA8DADC, 0xFFF1FAEE}, {0xFF3B2414, 0xFFF4A259, 0xFFF7E1C3}, {0xFF14301E, 0xFF7BD389, 0xFFE9F5DB},
            {0xFF26164A, 0xFF7A5CFF, 0xFFFFC857}, {0xFF401818, 0xFFFF5C5C, 0xFFFFE3D8}};

    /** Обкладинка з кольорів, що залежать від назви: коло й смуги, як на постері. */
    public static Info drawn(String seed) {
        String key = "drawn:" + (seed != null ? seed : "");
        Info have = CACHE.get(key);
        if (have != null) return have;
        int h = seed != null ? seed.hashCode() : 0;
        int[] set = SETS[Math.floorMod(h, SETS.length)];
        int n = 480;
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.drawColor(set[0]);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(set[1]);
        float cx = n * (0.3f + 0.4f * (Math.floorMod(h >> 4, 100) / 100f));
        float cy = n * (0.28f + 0.16f * (Math.floorMod(h >> 9, 100) / 100f));
        c.drawCircle(cx, cy, n * 0.28f, p);
        p.setColor(set[2]);
        c.drawRect(0, n * 0.66f, n, n * 0.75f, p);
        p.setAlpha(150);
        c.drawRect(0, n * 0.81f, n, n * 0.86f, p);
        int base = blendDark(set[0]);
        Info i = new Info(b, null, null, base, set[1], set[2], true);
        CACHE.put(key, i);
        return i;
    }

    private static int blendDark(int c) {
        float[] h = new float[3];
        Color.colorToHSV(c, h);
        h[2] = Math.min(h[2], 0.22f);
        return Color.HSVToColor(h);
    }
}
