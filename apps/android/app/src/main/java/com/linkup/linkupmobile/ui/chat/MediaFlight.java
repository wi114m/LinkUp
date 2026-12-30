package com.linkup.linkupmobile.ui.chat;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewGroupOverlay;
import androidx.recyclerview.widget.RecyclerView;

import com.linkup.linkupmobile.utils.DesignConcept;
import com.linkup.linkupmobile.utils.LuTheme;

import java.io.InputStream;

/**
 * Політ мініатюри зі шторки вкладень у бульбашку чату: картинка відривається від клітинки галереї,
 * летить невеликою дугою, по дорозі набуває розміру й заокруглення своєї плитки і "сідає" на місце.
 * Малюється в оверлеї вікна — над шторкою, що саме від'їжджає вниз.
 */
public final class MediaFlight {

    /** Стільки ж, скільки летить бульбашка з текстом: пружина на цей час уже стоїть. */
    static final int TOTAL = 600;

    private MediaFlight() { }

    /**
     * @param from   звідки (координати вікна); null — виринає трохи нижче цілі
     * @param target куди сісти (плитка альбому чи картка фото); null — одразу landed
     * @param landed коли сіла — показати справжню плитку
     */
    public static void fly(Activity a, Bitmap thumb, RectF from, View target, long delay, Runnable landed) {
        if (a == null || target == null || target.getWidth() == 0 || a.isFinishing()) {
            if (landed != null) landed.run();
            return;
        }
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        ViewGroupOverlay overlay = decor.getOverlay();
        float d = a.getResources().getDisplayMetrics().density;
        RectF end0 = rectOf(target);
        RectF start = from != null ? new RectF(from) : new RectF(end0.left + end0.width() * 0.2f, end0.top + end0.height() * 0.6f,
                end0.right - end0.width() * 0.2f, end0.bottom + end0.height() * 0.4f);
        Thumb v = new Thumb(a, thumb, LuTheme.accent(a, 0x40));
        v.radius = 10 * d;
        v.layout(Math.round(start.left), Math.round(start.top), Math.round(start.right), Math.round(start.bottom));
        if (from == null) v.setAlpha(0f);
        overlay.add(v);
        final float r1 = 16 * d;
        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setStartDelay(delay);
        va.setDuration(TOTAL);
        va.setInterpolator(null);
        va.addUpdateListener(an -> {
            float t = (float) an.getAnimatedValue(), sec = t * TOTAL / 1000f;
            // та сама пружина, що й у тексту: угору — з легким перельотом, убік і в розмірі — без нього (виходить дуга)
            float e = SendMorph.spring(sec, 17f, 1f), ey = SendMorph.spring(sec, 14f, 0.68f);
            RectF end = target.isAttachedToWindow() ? rectOf(target) : end0; // список може ще доїжджати
            float w = lerp(start.width(), end.width(), e), h = lerp(start.height(), end.height(), e);
            float x = lerp(start.centerX(), end.centerX(), e), y = lerp(start.centerY(), end.centerY(), ey);
            v.layout(Math.round(x - w / 2), Math.round(y - h / 2), Math.round(x + w / 2), Math.round(y + h / 2));
            v.lift = (float) Math.sin(Math.PI * Math.min(1f, t * 1.5f)); // відірвалась — тінь, сіла — без неї
            v.radius = lerp(10 * d, r1, e);
            v.setRotation(-5f * (1f - e));
            if (from == null) v.setAlpha(Math.min(1f, t * 6f));
            v.invalidate();
        });
        va.addListener(new AnimatorListenerAdapter() {
            boolean done;

            @Override public void onAnimationEnd(Animator an) {
                if (done) return;
                done = true;
                if (landed != null) landed.run();
                v.animate().alpha(0f).setDuration(90).withEndAction(() -> overlay.remove(v)).start();
            }

            @Override public void onAnimationCancel(Animator an) { onAnimationEnd(an); }
        });
        va.start();
    }

    /** Повідомлення розступаються перед рядком з медіа; підпис (якщо є) проявляється, коли мініатюра вже близько. */
    static void part(RecyclerView list, View row, View caption) {
        if (!DesignConcept.motion()) return;
        final SendMorph.Wave wave = new SendMorph.Wave(list, row);
        final View cap = caption != null && caption.getVisibility() == View.VISIBLE ? caption : null;
        wave.frame(0f);
        if (cap != null) cap.setAlpha(0f);
        ValueAnimator va = ValueAnimator.ofFloat(0f, TOTAL);
        va.setInterpolator(null);
        va.setDuration(TOTAL);
        va.addUpdateListener(an -> {
            float ms = (float) an.getAnimatedValue();
            wave.frame(ms);
            if (cap != null) cap.setAlpha(Math.max(0f, Math.min(1f, (ms - 220f) / 160f)));
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator an) {
                wave.end();
                if (cap != null) cap.setAlpha(1f);
            }
        });
        va.start();
    }

    /** Невелика мініатюра файлу для польоту; null — не вдалося (полетить кольорова плитка). Не з головного потоку. */
    static Bitmap thumb(Context c, Uri uri, boolean video) {
        try {
            if (video) {
                MediaMetadataRetriever r = new MediaMetadataRetriever();
                try {
                    r.setDataSource(c, uri);
                    Bitmap f = r.getFrameAtTime(0);
                    if (f == null) return null;
                    float k = Math.min(1f, 480f / Math.max(f.getWidth(), f.getHeight()));
                    return Bitmap.createScaledBitmap(f, Math.max(1, Math.round(f.getWidth() * k)), Math.max(1, Math.round(f.getHeight() * k)), true);
                } finally { r.release(); }
            }
            if (Build.VERSION.SDK_INT >= 28) // сам повертає фото за EXIF
                return ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(), uri), (dec, info, src) -> {
                    dec.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    dec.setTargetSampleSize(Math.max(1, Math.max(info.getSize().getWidth(), info.getSize().getHeight()) / 480));
                });
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) { BitmapFactory.decodeStream(in, null, o); }
            o.inSampleSize = Math.max(1, Math.max(o.outWidth, o.outHeight) / 480);
            o.inJustDecodeBounds = false;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) { return BitmapFactory.decodeStream(in, null, o); }
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    private static RectF rectOf(View v) {
        int[] l = new int[2];
        v.getLocationInWindow(l);
        return new RectF(l[0], l[1], l[0] + v.getWidth() * v.getScaleX(), l[1] + v.getHeight() * v.getScaleY());
    }

    /** Мініатюра: картинка "по центру з обрізанням" у заокругленому прямокутнику. */
    private static final class Thumb extends View {
        private final Bitmap bm;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Matrix m = new Matrix();
        private final RectF box = new RectF();
        float radius, lift;

        Thumb(Activity a, Bitmap bm, int fill) {
            super(a);
            this.bm = bm != null && !bm.isRecycled() ? bm : null;
            if (this.bm != null) paint.setShader(new BitmapShader(this.bm, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
            else paint.setColor(fill);
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            if (bm != null) {
                float s = Math.max(w / (float) bm.getWidth(), h / (float) bm.getHeight());
                m.setScale(s, s);
                m.postTranslate((w - bm.getWidth() * s) / 2f, (h - bm.getHeight() * s) / 2f);
                paint.getShader().setLocalMatrix(m);
            }
            float d = getResources().getDisplayMetrics().density;
            if (lift > 0.01f) paint.setShadowLayer(16 * d * lift, 0, 7 * d * lift, Math.round(0x4D * lift) << 24);
            else paint.clearShadowLayer();
            box.set(0, 0, w, h);
            c.drawRoundRect(box, radius, radius, paint);
        }
    }
}
