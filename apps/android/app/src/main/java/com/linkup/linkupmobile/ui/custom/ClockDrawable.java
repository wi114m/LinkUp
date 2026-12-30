package com.linkup.linkupmobile.ui.custom;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

import androidx.annotation.NonNull;

/** Годинник «надсилається»: циферблат стоїть, біжать лише стрілки (а не крутиться весь значок). */
public final class ClockDrawable extends Drawable {

    /** Довше не крутимо: без мережі повідомлення може чекати й годину, а кадри коштують заряду. */
    private static final long SPIN_MS = 15_000;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int size;
    private final boolean spin;
    private final long born = SystemClock.uptimeMillis();

    public ClockDrawable(float density, boolean spin) {
        size = Math.round(24 * density);
        this.spin = spin;
        p.setColor(0xFFFFFFFF);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override public void draw(@NonNull Canvas c) {
        float u = getBounds().width() / 24f, x = getBounds().exactCenterX(), y = getBounds().exactCenterY();
        long t = SystemClock.uptimeMillis() - born;
        boolean run = spin && t < SPIN_MS;
        float minute = run ? (t % 1400) / 1400f * 360f : 0f;
        float hour = run ? (t % 8400) / 8400f * 360f + 90f : 90f;
        p.setStrokeWidth(2f * u);
        c.drawCircle(x, y, 8.8f * u, p);
        hand(c, x, y, minute, 5.2f * u);
        hand(c, x, y, hour, 3.8f * u);
        if (run) invalidateSelf();
    }

    private void hand(Canvas c, float x, float y, float deg, float len) {
        double a = Math.toRadians(deg - 90);
        c.drawLine(x, y, x + (float) Math.cos(a) * len, y + (float) Math.sin(a) * len, p);
    }

    @Override public int getIntrinsicWidth() { return size; }
    @Override public int getIntrinsicHeight() { return size; }
    @Override public void setAlpha(int a) { p.setAlpha(a); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
