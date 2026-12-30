package com.linkup.linkupmobile.ui.custom;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import com.linkup.linkupmobile.utils.Perf;

import java.util.Random;

/**
 * Premium-ефект банера (stars, snow, bubbles, sparkles, aurora) — як ProfileDecor.bannerEffect.
 * Малюється апаратно: м'якість дають готові радіальні градієнти (без BlurMaskFilter і софтверного шару),
 * шейдери створюються один раз і лише зсуваються матрицею; 30 кадрів/с (20 на слабких телефонах).
 */
public class BannerEffectView extends View {

    private static final class P { float x, y, r, phase, speed, drift; }

    private String effect = "none";
    private int c1 = 0xFF6C5CE7, c2 = 0xFF00CEC9;
    private P[] ps = new P[0];
    private final Random rnd = new Random(7);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path star = new Path();
    private final Matrix m = new Matrix();
    private final float d;
    private final long frameMs;
    private final long start = System.currentTimeMillis();
    private boolean running;
    private RadialGradient bubbleShader, auroraA, auroraB;

    private final Runnable tick = this::invalidate;

    public BannerEffectView(Context c) { this(c, null); }

    public BannerEffectView(Context c, AttributeSet a) {
        super(c, a);
        d = c.getResources().getDisplayMetrics().density;
        frameMs = Perf.frameMs(c);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(0.8f * d);
        stroke.setColor(0x73FFFFFF);
    }

    public void setEffect(String id, int color1, int color2) {
        effect = id == null ? "none" : id;
        c1 = color1;
        c2 = color2;
        ps = new P[0];
        bubbleShader = auroraA = auroraB = null;
        setVisibility("none".equals(effect) ? GONE : VISIBLE);
        invalidate();
    }

    private void seed(int w, int h) {
        boolean low = Perf.isLowEnd(getContext());
        int n;
        switch (effect) {
            case "stars": n = low ? 18 : 30; break;
            case "snow": n = low ? 20 : 36; break;
            case "bubbles": n = low ? 9 : 14; break;
            case "sparkles": n = low ? 10 : 16; break;
            case "aurora": n = 4; break;
            case "rain": n = low ? 22 : 40; break;
            case "fireflies": n = low ? 9 : 14; break;
            case "petals": n = low ? 9 : 15; break;
            case "meteors": n = 3; break;
            default: n = 0;
        }
        ps = new P[n];
        for (int i = 0; i < n; i++) {
            P p = new P();
            p.x = rnd.nextFloat() * w;
            p.y = rnd.nextFloat() * h;
            p.phase = rnd.nextFloat() * 6.28f;
            p.speed = 0.5f + rnd.nextFloat();
            p.drift = (rnd.nextFloat() - 0.5f) * 40 * d;
            switch (effect) {
                case "stars": p.r = (0.6f + rnd.nextFloat() * 1.2f) * d; break;
                case "snow": p.r = (0.8f + rnd.nextFloat() * 1.8f) * d; break;
                case "bubbles": p.r = (3 + rnd.nextFloat() * 7) * d; break;
                case "sparkles": p.r = (3 + rnd.nextFloat() * 4) * d; break;
                case "rain": p.r = (7 + rnd.nextFloat() * 9) * d; break;      // довжина краплі
                case "fireflies": p.r = (1.4f + rnd.nextFloat() * 1.4f) * d; break;
                case "petals": p.r = (3.5f + rnd.nextFloat() * 3f) * d; break;
                case "meteors": p.r = (40 + rnd.nextFloat() * 40) * d; break; // довжина хвоста
                default: p.r = (h * (0.5f + rnd.nextFloat() * 0.4f));
            }
            ps[i] = p;
        }
        // Одиничні градієнти (радіус 1 у точці 0,0) — під кожну частинку масштабуються матрицею
        bubbleShader = new RadialGradient(-0.3f, -0.3f, 1.2f, 0x59FFFFFF, 0x0AFFFFFF, Shader.TileMode.CLAMP);
        auroraA = new RadialGradient(0, 0, 1f, new int[]{(c1 & 0x00FFFFFF) | 0x80000000, (c1 & 0x00FFFFFF) | 0x30000000, c1 & 0x00FFFFFF},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
        auroraB = new RadialGradient(0, 0, 1f, new int[]{(c2 & 0x00FFFFFF) | 0x80000000, (c2 & 0x00FFFFFF) | 0x30000000, c2 & 0x00FFFFFF},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        ps = new P[0];
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        running = true;
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        running = false;
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        removeCallbacks(tick);
        if (visibility == VISIBLE && running) invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        if ("none".equals(effect) || w == 0 || h == 0) return;
        if (ps.length == 0) seed(w, h);
        float t = (System.currentTimeMillis() - start) / 1000f;
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        switch (effect) {
            case "stars":
                paint.setColor(0xFFFFFFFF);
                for (P p : ps) {
                    float a = 0.2f + 0.8f * (0.5f + 0.5f * (float) Math.sin(p.phase + t * 2.4f * p.speed));
                    paint.setAlpha((int) (255 * a));
                    c.drawCircle(p.x, p.y, p.r, paint);
                }
                break;
            case "snow":
                for (P p : ps) {
                    float period = 5f + 5f * (p.speed - 0.5f);
                    float k = ((t + p.phase) % period) / period;
                    float y = -6 * d + k * (h + 12 * d);
                    float x = p.x + (float) Math.sin(k * Math.PI) * p.drift;
                    paint.setColor(0xFFFFFFFF);
                    paint.setAlpha(150 + (int) (p.speed * 60));
                    c.drawCircle(x, y, p.r, paint);
                }
                break;
            case "bubbles":
                for (P p : ps) {
                    float period = 6f + 5f * (p.speed - 0.5f);
                    float k = ((t + p.phase * 2) % period) / period;
                    float y = h + p.r - k * (h + 2 * p.r);
                    float x = p.x + (float) Math.sin(k * Math.PI * 2) * p.drift * 0.4f;
                    m.setScale(p.r, p.r);
                    m.postTranslate(x, y);
                    bubbleShader.setLocalMatrix(m);
                    paint.setShader(bubbleShader);
                    c.drawCircle(x, y, p.r, paint);
                    c.drawCircle(x, y, p.r, stroke);
                }
                paint.setShader(null);
                break;
            case "sparkles":
                for (int i = 0; i < ps.length; i++) {
                    P p = ps[i];
                    float s = (float) Math.max(0, Math.sin(p.phase + t * 1.8f * p.speed));
                    if (s <= 0.02f) {
                        p.x = rnd.nextFloat() * w;
                        p.y = rnd.nextFloat() * h;
                        continue;
                    }
                    paint.setColor(i % 3 == 0 ? c2 : 0xFFFFFFFF);
                    paint.setAlpha((int) (255 * s));
                    drawSparkle(c, p.x, p.y + (1 - s) * 6 * d, p.r * (0.6f + 0.6f * s), t * 40 * p.speed);
                }
                break;
            case "aurora":
                for (int i = 0; i < ps.length; i++) {
                    P p = ps[i];
                    float x = w * (0.5f + 0.45f * (float) Math.sin(p.phase + t * 0.25f * p.speed));
                    float y = h * (0.5f + 0.35f * (float) Math.cos(p.phase * 1.3f + t * 0.2f * p.speed));
                    float rr = p.r * 0.6f + 28 * d; // радіус плями разом із "розмиттям"
                    RadialGradient g = i % 2 == 0 ? auroraA : auroraB;
                    m.setScale(rr, rr);
                    m.postTranslate(x, y);
                    g.setLocalMatrix(m);
                    paint.setShader(g);
                    paint.setAlpha(255);
                    c.drawCircle(x, y, rr, paint);
                }
                paint.setShader(null);
                break;
            case "rain": // косі тонкі краплі, ближчі — довші й яскравіші
                stroke.setStrokeCap(Paint.Cap.ROUND);
                for (P p : ps) {
                    float period = 0.9f + 0.7f * (1.5f - p.speed);
                    float k = ((t + p.phase) % period) / period;
                    float y = -p.r + k * (h + 2 * p.r);
                    float x = p.x + k * 18 * d;
                    stroke.setColor(0xFFFFFFFF);
                    stroke.setAlpha(60 + (int) (p.speed * 70));
                    stroke.setStrokeWidth((0.6f + p.speed * 0.6f) * d);
                    c.drawLine(x, y, x - p.r * 0.22f, y - p.r, stroke);
                }
                stroke.setStrokeWidth(0.8f * d);
                stroke.setColor(0x73FFFFFF);
                break;
            case "fireflies": // теплі вогники блукають і повільно дихають, з ореолом
                for (int i = 0; i < ps.length; i++) {
                    P p = ps[i];
                    float x = p.x + (float) Math.sin(p.phase + t * 0.5f * p.speed) * 22 * d;
                    float y = p.y + (float) Math.cos(p.phase * 1.7f + t * 0.4f * p.speed) * 12 * d;
                    float a = 0.25f + 0.75f * (0.5f + 0.5f * (float) Math.sin(p.phase * 3 + t * 1.6f * p.speed));
                    int col = i % 3 == 0 ? c2 : 0xFFFFE08A;
                    paint.setColor(col);
                    paint.setAlpha((int) (60 * a));
                    c.drawCircle(x, y, p.r * 3.2f, paint);
                    paint.setAlpha((int) (255 * a));
                    c.drawCircle(x, y, p.r, paint);
                }
                break;
            case "petals": // пелюстки падають, гойдаються й обертаються
                for (int i = 0; i < ps.length; i++) {
                    P p = ps[i];
                    float period = 7f + 4f * (1.5f - p.speed);
                    float k = ((t + p.phase * 1.5f) % period) / period;
                    float y = -8 * d + k * (h + 16 * d);
                    float x = p.x + (float) Math.sin(k * Math.PI * 3 + p.phase) * p.drift * 0.6f;
                    c.save();
                    c.translate(x, y);
                    c.rotate((t * 70 * p.speed + p.phase * 57) % 360);
                    paint.setColor(i % 2 == 0 ? 0xFFFFC4D6 : 0xFFFFA3BE);
                    paint.setAlpha(220);
                    c.drawOval(-p.r, -p.r * 0.55f, p.r, p.r * 0.55f, paint);
                    c.restore();
                }
                break;
            case "meteors": // рідкісні яскраві метеори навскіс з довгим хвостом
                for (int i = 0; i < ps.length; i++) {
                    P p = ps[i];
                    float period = 3.2f + i * 1.3f;
                    float k = ((t + p.phase) % period) / period;
                    if (k > 0.35f) continue; // більшу частину часу небо чисте
                    float f = k / 0.35f;
                    float sx = w * (0.2f + 0.7f * ((p.phase / 6.28f + i * 0.37f) % 1f));
                    float x = sx - f * w * 0.55f, y = -10 * d + f * h * 1.1f;
                    float dx = w * 0.55f, dy = -h * 1.1f; // хвіст — проти руху
                    float len = (float) Math.hypot(dx, dy);
                    dx = dx / len * p.r; dy = dy / len * p.r;
                    float fade = f < 0.8f ? 1f : (1 - f) / 0.2f;
                    paint.setShader(new LinearGradient(x, y, x + dx, y + dy,
                            (0xFFFFFFFF & 0x00FFFFFF) | ((int) (255 * fade) << 24), c2 & 0x00FFFFFF, Shader.TileMode.CLAMP));
                    stroke.setStrokeWidth(2f * d);
                    stroke.setShader(paint.getShader());
                    stroke.setStrokeCap(Paint.Cap.ROUND);
                    c.drawLine(x, y, x + dx, y + dy, stroke);
                    stroke.setShader(null);
                    paint.setShader(null);
                    paint.setColor(0xFFFFFFFF);
                    paint.setAlpha((int) (255 * fade));
                    c.drawCircle(x, y, 1.8f * d, paint);
                }
                stroke.setStrokeWidth(0.8f * d);
                stroke.setColor(0x73FFFFFF);
                break;
        }
        if (running && isShown()) {
            removeCallbacks(tick);
            postOnAnimationDelayed(tick, frameMs);
        }
    }

    /** Чотирипроменева іскра. */
    private void drawSparkle(Canvas c, float x, float y, float r, float rot) {
        star.reset();
        float in = r * 0.28f;
        for (int k = 0; k < 8; k++) {
            double a = Math.toRadians(rot + k * 45);
            float rr = k % 2 == 0 ? r : in;
            float px = x + (float) Math.cos(a) * rr, py = y + (float) Math.sin(a) * rr;
            if (k == 0) star.moveTo(px, py); else star.lineTo(px, py);
        }
        star.close();
        c.drawPath(star, paint);
    }
}
