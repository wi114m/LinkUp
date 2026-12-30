package com.linkup.linkupmobile.utils;

import android.app.ActivityManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import androidx.core.content.ContextCompat;

import java.io.IOException;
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
                    || Build.VERSION.SDK_INT < 28;
        } catch (Exception ignored) { }
        veryLow = v;
        return v;
    }

    /** Стежимо за режимом енергозбереження: поки він увімкнений, застосунок поводиться як на слабкому телефоні. */
    public static void watchPowerSave(Context app) {
        try {
            PowerManager pm = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
            if (pm == null) return;
            powerSave = pm.isPowerSaveMode();
            ContextCompat.registerReceiver(app, new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent i) { powerSave = pm.isPowerSaveMode(); }
            }, new IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                    ContextCompat.RECEIVER_NOT_EXPORTED);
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
    public static Bitmap decode(Context c, Uri uri, int maxDim) throws IOException {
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
        return upright(c, uri, fit(b, maxDim));
    }

    /** Камера часто пише кадр боком і лишає позначку повороту в EXIF; перетиснуте фото її губить — повертаємо самі пікселі. */
    private static Bitmap upright(Context c, Uri uri, Bitmap b) {
        if (b == null) return null;
        Matrix m = new Matrix();
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            if (in == null) return b;
            switch (new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                case 2: m.setScale(-1, 1); break;
                case 3: m.setRotate(180); break;
                case 4: m.setScale(1, -1); break;
                case 5: m.setRotate(90); m.postScale(-1, 1); break;
                case 6: m.setRotate(90); break;
                case 7: m.setRotate(-90); m.postScale(-1, 1); break;
                case 8: m.setRotate(-90); break;
                default: return b;
            }
            return Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
        } catch (Exception | OutOfMemoryError e) {
            return b; // не JPEG чи без EXIF — як є
        }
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
