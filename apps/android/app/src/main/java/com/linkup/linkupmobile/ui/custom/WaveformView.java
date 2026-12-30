package com.linkup.linkupmobile.ui.custom;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.ViewParent;
import android.view.ViewConfiguration;
import android.view.MotionEvent;
import android.view.View;

/** Хвиля голосового: заокруглені стовпчики, прослухана частина — яскравіша. Тап/свайп — перемотка. */
public class WaveformView extends View {

    public interface OnSeekListener { void onSeek(float fraction); }

    private float[] bars = new float[0];
    private float progress = 0f;
    private final Paint played = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rest = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float density;
    private OnSeekListener seekListener;

    public WaveformView(Context c) { this(c, null); }

    public WaveformView(Context c, AttributeSet a) {
        super(c, a);
        density = c.getResources().getDisplayMetrics().density;
        setColors(0xFFFFFFFF, 0x66FFFFFF);
    }

    public void setBars(float[] b) {
        bars = b != null ? b : new float[0];
        invalidate();
    }

    public void setColors(int playedColor, int restColor) {
        played.setColor(playedColor);
        rest.setColor(restColor);
        invalidate();
    }

    public void setProgress(float p) {
        float np = Math.max(0f, Math.min(1f, p));
        if (Math.abs(np - progress) < 0.002f) return;
        progress = np;
        invalidate();
    }

    public void setOnSeekListener(OnSeekListener l) { seekListener = l; }

    @Override
    protected void onDraw(Canvas canvas) {
        int n = bars.length;
        if (n == 0) return;
        float w = getWidth() - getPaddingLeft() - getPaddingRight();
        float h = getHeight() - getPaddingTop() - getPaddingBottom();
        float slot = w / n;
        float bw = Math.max(2f * density, slot * 0.58f);
        float rad = bw / 2f;
        float cy = getPaddingTop() + h / 2f;
        for (int i = 0; i < n; i++) {
            float bh = Math.max(bw, bars[i] * h);
            float x = getPaddingLeft() + i * slot + (slot - bw) / 2f;
            r.set(x, cy - bh / 2f, x + bw, cy + bh / 2f);
            canvas.drawRoundRect(r, rad, rad, (i + 0.5f) / n <= progress ? played : rest);
        }
    }

    private boolean held;
    private float downX, startProgress;

    /** Утримання без руху — меню повідомлення, як і на решті бульбашки (інакше хвиля його «з'їдала»). */
    private final Runnable hold = () -> {
        held = true;
        getParent().requestDisallowInterceptTouchEvent(false);
        setProgress(startProgress);
        for (ViewParent p = getParent(); p instanceof View; p = p.getParent())
            if (((View) p).isLongClickable()) { ((View) p).performLongClick(); return; }
    };

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(hold);
        super.onDetachedFromWindow();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (seekListener == null) return super.onTouchEvent(e);
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            held = false;
            downX = e.getX();
            startProgress = progress;
            postDelayed(hold, ViewConfiguration.getLongPressTimeout());
        } else if (a != MotionEvent.ACTION_MOVE || Math.abs(e.getX() - downX) > ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
            removeCallbacks(hold);
        }
        if (held) return true;
        if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_MOVE || a == MotionEvent.ACTION_UP) {
            getParent().requestDisallowInterceptTouchEvent(a != MotionEvent.ACTION_UP);
            float f = (e.getX() - getPaddingLeft()) / Math.max(1f, getWidth() - getPaddingLeft() - getPaddingRight());
            setProgress(f);
            if (a == MotionEvent.ACTION_UP) seekListener.onSeek(Math.max(0f, Math.min(1f, f)));
            return true;
        }
        return super.onTouchEvent(e);
    }
}
