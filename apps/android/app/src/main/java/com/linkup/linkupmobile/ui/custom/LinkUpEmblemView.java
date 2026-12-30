package com.linkup.linkupmobile.ui.custom;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.theme.ThemeRuntime;

/**
 * Жива емблема LinkUp (мобільний аналог десктопного LinkUpEmblem):
 * бульбашка на нахиленій орбіті, по якій безперервно летить супутник зі шлейфом.
 * На верхній дузі супутник ховається за бульбашкою, на нижній — пролітає перед нею.
 *
 * Геометрія та сама, що на десктопі: полотно 140×140, центр (70,70), орбіта 54×18, нахил −25°.
 * Шари: орбіта → супутник (позаду) → бульбашка → передня дуга → супутник (попереду).
 */
public class LinkUpEmblemView extends FrameLayout {

    private static final float CX = 70f, CY = 70f;
    private static final float ORBIT_RX = 54f, ORBIT_RY = 18f;
    private static final double ORBIT_ANGLE = Math.toRadians(-25);
    private static final int TRAIL = 5;
    private static final double TRAIL_STEP = 0.16;

    private static final long SPEED_NORMAL = 5200;
    private static final long SPEED_FAST = 2200;

    private final ImageView bubble;
    private final SatelliteLayer backLayer;
    private final SatelliteLayer frontLayer;

    private float t = 2.4f; // поточний кут супутника на орбіті
    private ValueAnimator orbitAnim;
    private ObjectAnimator floatAnim;
    private long orbitDuration = SPEED_NORMAL;

    public LinkUpEmblemView(@NonNull Context context) { this(context, null); }

    public LinkUpEmblemView(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        setClipChildren(false);
        setClipToPadding(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

        addView(layer(R.drawable.lu_emblem_back));
        backLayer = new SatelliteLayer(context, false);
        addView(backLayer, full());
        bubble = layer(R.drawable.lu_emblem_bubble);
        addView(bubble);
        addView(layer(R.drawable.lu_emblem_front));
        frontLayer = new SatelliteLayer(context, true);
        addView(frontLayer, full());
    }

    private LayoutParams full() {
        return new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
    }

    private ImageView layer(int res) {
        ImageView iv = new ImageView(getContext());
        iv.setImageResource(res);
        // тема з файлу: вектори з ?attr/luAccent* → кольори теми
        ColorFilter f = ThemeRuntime.accentVectorFilter();
        if (f != null) iv.setColorFilter(f);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setLayoutParams(full());
        return iv;
    }

    /** Пришвидшити орбіту (поки людина друкує) або повернути звичайну швидкість. */
    public void setExcited(boolean excited) {
        long d = excited ? SPEED_FAST : SPEED_NORMAL;
        if (d == orbitDuration) return;
        orbitDuration = d;
        if (orbitAnim != null) {
            float frac = orbitAnim.getAnimatedFraction();
            orbitAnim.setDuration(orbitDuration);
            orbitAnim.setCurrentFraction(frac);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        startAnimations();
    }

    @Override
    protected void onDetachedFromWindow() {
        stopAnimations();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(@NonNull View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (!isAttachedToWindow()) return;
        if (visibility == VISIBLE) startAnimations(); else stopAnimations();
    }

    private void startAnimations() {
        if (orbitAnim != null) return;
        float start = t;
        orbitAnim = ValueAnimator.ofFloat(0f, (float) (2 * Math.PI));
        orbitAnim.setDuration(orbitDuration);
        orbitAnim.setRepeatCount(ValueAnimator.INFINITE);
        orbitAnim.setInterpolator(new LinearInterpolator());
        orbitAnim.addUpdateListener(a -> {
            t = start + (float) a.getAnimatedValue();
            backLayer.invalidate();
            frontLayer.invalidate();
        });
        orbitAnim.start();

        float d = 3f * getResources().getDisplayMetrics().density;
        floatAnim = ObjectAnimator.ofFloat(bubble, View.TRANSLATION_Y, -d, d);
        floatAnim.setDuration(2400);
        floatAnim.setRepeatMode(ValueAnimator.REVERSE);
        floatAnim.setRepeatCount(ValueAnimator.INFINITE);
        floatAnim.setInterpolator(new AccelerateDecelerateInterpolator());
        floatAnim.start();
    }

    private void stopAnimations() {
        if (orbitAnim != null) orbitAnim.cancel();
        if (floatAnim != null) floatAnim.cancel();
        orbitAnim = null;
        floatAnim = null;
    }

    /** Малює супутник і шлейф на тій частині орбіти, що належить шару (позаду чи попереду бульбашки). */
    private final class SatelliteLayer extends View {
        private final boolean front;
        private final Paint head = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint headStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint trail = new Paint(Paint.ANTI_ALIAS_FLAG);
        private RadialGradient glowShader;
        private final Matrix glowM = new Matrix();

        SatelliteLayer(Context c, boolean front) {
            super(c);
            this.front = front;
            head.setColor(LuTheme.accent(c));
            headStroke.setStyle(Paint.Style.STROKE);
            headStroke.setColor(LuTheme.isDark(c) ? 0xFF2A2F45 : 0xFFE3E6FD);
            int ga = LuTheme.accent(c, 0x99);
            glow.setColor(0xFFFFFFFF);
            glowShader = new RadialGradient(0, 0, 1f, new int[]{ga, ga, ga & 0x00FFFFFF},
                    new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP);
            trail.setColor(LuTheme.accentEnd(c));
        }

        @Override
        protected void onDraw(@NonNull Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w == 0) return;
            float k = Math.min(w, h) / 140f;
            float ox = (w - 140f * k) / 2f, oy = (h - 140f * k) / 2f;
            headStroke.setStrokeWidth(1.8f * k);

            // Від кінця шлейфу до голови, щоб голова була зверху
            for (int i = TRAIL; i >= 0; i--) {
                double a = t - i * TRAIL_STEP;
                double depth = Math.sin(a);            // −1 далеко … +1 близько
                boolean isFront = depth > -0.4;        // на верхній дузі — за бульбашкою
                if (isFront != front) continue;

                double rawX = ORBIT_RX * Math.cos(a);
                double rawY = ORBIT_RY * Math.sin(a);
                float x = ox + (float) (CX + rawX * Math.cos(ORBIT_ANGLE) - rawY * Math.sin(ORBIT_ANGLE)) * k;
                float y = oy + (float) (CY + rawX * Math.sin(ORBIT_ANGLE) + rawY * Math.cos(ORBIT_ANGLE)) * k;
                float persp = (float) (1.0 + 0.16 * depth);

                if (i == 0) {
                    float r = 7.5f * k * persp;
                    float gr = r * 1.9f + 6f * k;
                    glowM.setScale(gr, gr);
                    glowM.postTranslate(x, y);
                    glowShader.setLocalMatrix(glowM);
                    glow.setShader(glowShader);
                    canvas.drawCircle(x, y, gr, glow);
                    canvas.drawCircle(x, y, r, head);
                    canvas.drawCircle(x, y, r, headStroke);
                } else {
                    float r = (5.6f - i * 0.75f) * k * persp;
                    trail.setAlpha((int) (255 * (0.55f - i * 0.085f)));
                    canvas.drawCircle(x, y, r, trail);
                }
            }
        }
    }
}
