package com.linkup.linkupmobile.ui.custom;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.PathInterpolator;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.UiSounds;

/** Перемикач-«пігулка» як на десктопі (.gs-switch): сірий → акцентний, білий повзунок з тінню. */
public class LuSwitch extends View {

    public interface OnChange { void onChange(boolean on); }

    private static final int OFF = 0x52808080;
    private static final int ON = 0xFF7A5CFF;

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumb = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float d;
    private boolean checked;
    private float pos; // 0..1
    private ValueAnimator anim;
    private OnChange listener;

    public LuSwitch(Context c) { this(c, null); }

    public LuSwitch(Context c, AttributeSet a) {
        super(c, a);
        d = c.getResources().getDisplayMetrics().density;
        thumb.setColor(0xFFFFFFFF);
        shadow.setColor(0x2A000000);
        setClickable(true);
        setOnClickListener(v -> {
            // як перемикач в iOS: легкий дотик і ледь чутне «тік»
            UiSounds.feedback(v, HapticFeedbackConstants.CLOCK_TICK);
            setChecked(!checked, true);
            if (listener != null) listener.onChange(checked);
        });
    }

    public void setOnChange(OnChange l) { listener = l; }

    public boolean isChecked() { return checked; }

    public void setChecked(boolean on, boolean animate) {
        checked = on;
        if (anim != null) anim.cancel();
        float target = on ? 1f : 0f;
        if (!animate) {
            pos = target;
            invalidate();
            return;
        }
        anim = ValueAnimator.ofFloat(pos, target);
        anim.setDuration(Motion.NORMAL);
        anim.setInterpolator(Motion.POP); // легкий "пружинний" дотяг
        anim.addUpdateListener(a -> {
            pos = (float) a.getAnimatedValue();
            invalidate();
        });
        anim.start();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(Math.round(48 * d), Math.round(30 * d));
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float th = 26 * d, tw = 44 * d;
        float left = (w - tw) / 2f, top = (h - th) / 2f;
        float p = Math.max(0f, Math.min(1f, pos));
        track.setColor(blend(OFF, getContext().getColor(R.color.lu_switch_on), p)); // зелений, як в iOS
        r.set(left, top, left + tw, top + th);
        c.drawRoundRect(r, th / 2, th / 2, track);
        float rad = 10 * d;
        float cx = left + 3 * d + rad + (tw - 6 * d - 2 * rad) * pos;
        c.drawCircle(cx, top + th / 2 + d, rad + 0.6f * d, shadow);
        c.drawCircle(cx, top + th / 2, rad, thumb);
    }

    private static int blend(int a, int b, float t) {
        int aa = a >>> 24, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int ba = b >>> 24, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return ((int) (aa + (ba - aa) * t) << 24) | ((int) (ar + (br - ar) * t) << 16)
                | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }
}
