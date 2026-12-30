package com.linkup.linkupmobile.utils;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import androidx.annotation.NonNull;

import com.bumptech.glide.load.Transformation;
import com.bumptech.glide.load.engine.bitmap_recycle.BitmapPool;
import com.bumptech.glide.load.resource.bitmap.BitmapTransformation;
import com.bumptech.glide.load.resource.bitmap.CircleCrop;
import com.bumptech.glide.load.resource.bitmap.TransformationUtils;
import com.linkup.linkupmobile.utils.theme.ThemeRuntime;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Обрізання аватарів: звичайно — коло (як було), у тестовому редизайні — заокруглений квадрат (кут 30%).
 * Замість {@code .circleCrop()}: {@code .transform(AvatarCrop.get())}.
 */
public final class AvatarCrop extends BitmapTransformation {

    private static final String ID = "com.linkup.linkupmobile.utils.AvatarCrop.v2";
    private static final byte[] ID_BYTES = ID.getBytes(StandardCharsets.UTF_8);
    private static final AvatarCrop SQUIRCLE = new AvatarCrop();
    private static final CircleCrop CIRCLE = new CircleCrop();

    public static Transformation<Bitmap> get() {
        return ThemeRuntime.isConcept() ? SQUIRCLE : CIRCLE;
    }

    private static final AvatarSquare SQUARE = new AvatarSquare();

    /** Для місць, де кути зрізає сам віджет: лише обрізка по центру (замість {@code .centerCrop()}) + {@link #uncircle}. */
    public static Transformation<Bitmap> square() { return SQUARE; }

    /**
     * Частина людей має фото, збережене вже круглим (прозорі кути): у стилі з квадратами воно лишалося кружальцем.
     * Збільшуємо його рівно настільки (1,17), щоб коло накрило заокруглений квадрат. Звичайні фото не змінюються.
     */
    static Bitmap uncircle(@NonNull BitmapPool pool, @NonNull Bitmap sq) {
        int n = sq.getWidth(), e = Math.max(1, n / 50);
        if (n < 8 || sq.getHeight() != n || !sq.hasAlpha()) return sq;
        int[][] corners = {{e, e}, {n - 1 - e, e}, {e, n - 1 - e}, {n - 1 - e, n - 1 - e}};
        for (int[] c : corners) if (Color.alpha(sq.getPixel(c[0], c[1])) > 8) return sq;
        // край кола посередині сторін — непрозорий; інакше це наліпка чи логотип на прозорому, його не чіпаємо
        int m = n / 2;
        int[][] sides = {{m, e}, {m, n - 1 - e}, {e, m}, {n - 1 - e, m}};
        for (int[] c : sides) if (Color.alpha(sq.getPixel(c[0], c[1])) < 200) return sq;
        Bitmap out = pool.get(n, n, Bitmap.Config.ARGB_8888);
        out.setHasAlpha(true);
        Canvas cv = new Canvas(out);
        cv.scale(1.18f, 1.18f, n / 2f, n / 2f);
        cv.drawBitmap(sq, 0, 0, new Paint(Paint.FILTER_BITMAP_FLAG));
        return out;
    }

    private static final class AvatarSquare extends BitmapTransformation {
        private static final String SID = "com.linkup.linkupmobile.utils.AvatarCrop.square.v1";

        @Override
        protected Bitmap transform(@NonNull BitmapPool pool, @NonNull Bitmap src, int w, int h) {
            Bitmap c = TransformationUtils.centerCrop(pool, src, w, h);
            if (w != h || !ThemeRuntime.isConcept()) return c;
            Bitmap out = uncircle(pool, c);
            if (out != c && c != src) pool.put(c);
            return out;
        }

        @Override public boolean equals(Object o) { return o instanceof AvatarSquare; }

        @Override public int hashCode() { return SID.hashCode(); }

        @Override public void updateDiskCacheKey(@NonNull MessageDigest md) { md.update(SID.getBytes(StandardCharsets.UTF_8)); }
    }

    @Override
    protected Bitmap transform(@NonNull BitmapPool pool, @NonNull Bitmap src, int outWidth, int outHeight) {
        int size = Math.min(outWidth, outHeight);
        Bitmap crop = TransformationUtils.centerCrop(pool, src, size, size);
        Bitmap square = uncircle(pool, crop);
        if (square != crop && crop != src) pool.put(crop);
        Bitmap out = pool.get(size, size, Bitmap.Config.ARGB_8888);
        out.setHasAlpha(true);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setShader(new BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        float r = size * 0.3f;
        new Canvas(out).drawRoundRect(new RectF(0, 0, size, size), r, r, p);
        if (square != src) pool.put(square);
        return out;
    }

    @Override public boolean equals(Object o) { return o instanceof AvatarCrop; }

    @Override public int hashCode() { return ID.hashCode(); }

    @Override public void updateDiskCacheKey(@NonNull MessageDigest md) { md.update(ID_BYTES); }
}
