package com.linkup.linkupmobile.utils;

import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.InputStream;

/**
 * Продуктивність на слабких телефонах: визначення "слабкого" пристрою і безпечне декодування фото
 * (зменшуємо ще під час читання, щоб 12–50 Мп знімок не з'їв пам'ять і не вбив процес).
 */
public final class Perf {

    private static Boolean lowEnd, veryLow;
    private static volatile boolean powerSave;

    private Perf() { }

    /**
     * Мало пам'яті або слабкий процесор (або увімкнено енергозбереження):
     * вимикаємо дорогі ефекти, менше кадрів в анімаціях.
     */
    public static boolean isLowEnd(Context c) {
        return hardwareLow(c) || powerSave;
    }

    /** Дуже старий/слабкий телефон (≤ 2,5 ГБ ОЗП, "low RAM" чи Android 8): ще простіші анімації, без тіней у русі. */
    public static boolean isVeryLow(Context c) {
        if (veryLow != null) return veryLow;
        boolean v = false;
        try {
            ActivityManager am = (ActivityManager) c.getApplicationContext().getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            v = am.isLowRamDevice()
                    || mi.totalMem < 2560L * 1024 * 1024
                    || am.getMemoryClass() < 128
                    || android.os.Build.VERSION.SDK_INT < 28;
        } catch (Exception ignored) { }
        veryLow = v;
        return v;
    }

    /** Стежимо за режимом енергозбереження: поки він увімкнений, застосунок поводиться як на слабкому телефоні. */
    public static void watchPowerSave(Context app) {
        try {
            android.os.PowerManager pm = (android.os.PowerManager) app.getSystemService(Context.POWER_SERVICE);
            if (pm == null) return;
            powerSave = pm.isPowerSaveMode();
            androidx.core.content.ContextCompat.registerReceiver(app, new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(Context c, android.content.Intent i) { powerSave = pm.isPowerSaveMode(); }
            }, new android.content.IntentFilter(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                    androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED);
        } catch (Exception ignored) { }
    }

    private static boolean hardwareLow(Context c) {
        if (lowEnd != null) return lowEnd;
        boolean low = false;
        try {
            ActivityManager am = (ActivityManager) c.getApplicationContext().getSystemService(Context.ACTIVITY_SERVICE);
            ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            low = am.isLowRamDevice()
                    || mi.totalMem < 3L * 1024 * 1024 * 1024      // < 3 ГБ ОЗП
                    || am.getMemoryClass() < 192                   // малий heap застосунку
                    || Runtime.getRuntime().availableProcessors() <= 4;
        } catch (Exception ignored) { }
        lowEnd = low;
        return low;
    }

    /** Інтервал кадру для "декоративних" анімацій (рамки, ефекти банера): 30 або 20 кадрів/с. */
    /** Затримка між кадрами покадрових ефектів: 0 — кожен кадр екрана (60 к/с), на слабких — ~30 к/с. */
    public static long frameMs(Context c) { return isVeryLow(c) ? 33 : isLowEnd(c) ? 16 : 0; }

    /** Декодування з Uri, зменшене так, щоб більша сторона була не більша за maxDim. */
    public static Bitmap decode(Context c, Uri uri, int maxDim) throws java.io.IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, o);
        }
        o.inSampleSize = sample(o.outWidth, o.outHeight, maxDim);
        o.inJustDecodeBounds = false;
        Bitmap b;
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            b = BitmapFactory.decodeStream(in, null, o);
        }
        return fit(b, maxDim);
    }

    /** Те саме для файлу. */
    public static Bitmap decode(String path, int maxDim) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, o);
        o.inSampleSize = sample(o.outWidth, o.outHeight, maxDim);
        o.inJustDecodeBounds = false;
        return fit(BitmapFactory.decodeFile(path, o), maxDim);
    }

    private static int sample(int w, int h, int maxDim) {
        int s = 1;
        if (w <= 0 || h <= 0) return 1;
        while (Math.max(w, h) / (s * 2) >= maxDim) s *= 2;
        return s;
    }

    private static Bitmap fit(Bitmap b, int maxDim) {
        if (b == null) return null;
        int w = b.getWidth(), h = b.getHeight();
        if (Math.max(w, h) <= maxDim) return b;
        float k = (float) maxDim / Math.max(w, h);
        Bitmap s = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)), true);
        if (s != b) b.recycle();
        return s;
    }
}
