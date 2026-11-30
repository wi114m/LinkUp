package com.linkup.linkupmobile.ui.chat;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;

/**
 * Бульбашка «як в iMessage»: заокруглена, з вигнутим хвостиком у нижньому куті останнього повідомлення пачки.
 * Тіло зсунуте від краю на ширину хвостика (TAIL) — тому всі бульбашки пачки стоять рівно, а хвостик
 * вміщується в межах View. Під фото (joined) — без хвостика, верх прямий.
 */
public final class IMessageBubble extends Drawable {

    public static final float TAIL_DP = 6f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final boolean mine, tail, joined;
    private final float d, top, bottom;

    public IMessageBubble(float density, int color, boolean mine, boolean first, boolean last, boolean joined) {
        this.d = density;
        this.mine = mine;
        this.joined = joined;
        this.tail = last && !joined;
        this.top = (first ? 18 : 16) * density;
        this.bottom = (last ? 18 : 16) * density;
        paint.setColor(color);
    }

    @Override protected void onBoundsChange(@NonNull Rect b) { build(b); }

    private void build(Rect b) {
        path.reset();
        float w = b.width(), h = b.height(), r = 18 * d;
        if (joined) {
            path.addRoundRect(new RectF(0, 0, w, h), new float[]{0, 0, 0, 0, r, r, r, r}, Path.Direction.CW);
            path.offset(b.left, b.top);
            return;
        }
        float t = TAIL_DP * d;
        float l = mine ? 0 : t, rr = mine ? w - t : w;
        float rad = Math.min(r, h / 2f);
        float tp = Math.min(top, h / 2f), bt = Math.min(bottom, h / 2f);
        float[] radii = mine
                ? new float[]{rad, rad, tp, tp, bt, bt, rad, rad}
                : new float[]{tp, tp, rad, rad, rad, rad, bt, bt};
        path.addRoundRect(new RectF(l, 0, rr, h), radii, Path.Direction.CW);
        if (tail) {
            Path p = new Path();
            float c = Math.min(18 * d, h - 2 * d);
            float e = w - t; // край тіла з боку хвостика — у координатах «моєї» бульбашки, далі x() віддзеркалює
            // для «мого» — правий нижній кут; для співрозмовника — дзеркально
            p.moveTo(x(e, w), h - c);
            p.cubicTo(x(e, w), h - 7 * d, x(e + 2 * d, w), h - 2 * d, x(w, w), h);
            p.quadTo(x(e - 4 * d, w), h - 0.5f * d, x(e - c, w), h);
            p.lineTo(x(e - c, w), h - c);
            p.close();
            path.op(p, Path.Op.UNION);
        }
        path.offset(b.left, b.top);
    }

    /** Для бульбашки співрозмовника координати віддзеркалюються. */
    private float x(float v, float w) { return mine ? v : w - v; }

    @Override public void draw(@NonNull Canvas canvas) { canvas.drawPath(path, paint); }

    @Override public void getOutline(@NonNull Outline outline) {
        Rect b = getBounds();
        float t = joined ? 0 : TAIL_DP * d;
        int l = b.left + (mine ? 0 : Math.round(t)), r = b.right - (mine ? Math.round(t) : 0);
        outline.setRoundRect(l, b.top, r, b.bottom, 18 * d);
        outline.setAlpha(0f);
    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
