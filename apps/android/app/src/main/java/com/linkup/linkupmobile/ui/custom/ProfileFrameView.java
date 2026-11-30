package com.linkup.linkupmobile.ui.custom;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.util.AttributeSet;
import android.view.View;

import com.linkup.linkupmobile.utils.Perf;

/**
 * Анімована Premium-рамка навколо аватара (glow, neon, rainbow, aurora, orbit, pulse) — як ProfileDecor.frame
 * на десктопі. Кладеться поверх аватара в FrameLayout; кільце малюється на відстані ringInset від країв.
 * Шейдери створюються лише при зміні розміру/кольорів (у кадрі тільки обертаються матрицею),
 * анімація — 30 кадрів/с (20 на слабких телефонах): рамка декоративна, 60 кадрів їй не потрібні.
 */
public class ProfileFrameView extends View {

    private String frame = "none";
    private int c1 = 0xFF6C5CE7, c2 = 0xFF00CEC9;
    private float ringInset; // відступ кільця від краю view
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint p2 = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix m = new Matrix();
    private final float d;
    private float u; // "одиниця" штриха: dp, масштабований під розмір рамки (еталон — 46dp кільце профілю)
    private boolean listMode;
    private final android.graphics.Rect vis = new android.graphics.Rect();
    private final long frameMs;
    private final long start = System.currentTimeMillis();
    private boolean running;

    // Кеш, перебудовується в prepare()
    private boolean dirty = true;
    private float pcx, pcy, pr;
    private SweepGradient sweep1;
    private LinearGradient lin1, lin2;
    private RadialGradient halo, dotGlow1, dotGlow2;
    private DashPathEffect dash;

    private final Runnable tick = this::invalidate;

    public ProfileFrameView(Context c) { this(c, null); }

    public ProfileFrameView(Context c, AttributeSet a) {
        super(c, a);
        d = c.getResources().getDisplayMetrics().density;
        frameMs = Perf.frameMs(c);
        ringInset = 4 * d;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p2.setStyle(Paint.Style.FILL);
    }

    /** id рамки (ProfileStyle.FRAMES) і два кольори палітри. */
    public void setFrame(String id, int color1, int color2) {
        String f = id == null ? "none" : id;
        if (!f.equals(frame) || c1 != color1 || c2 != color2) dirty = true;
        frame = f;
        c1 = color1;
        c2 = color2;
        setVisibility("none".equals(frame) ? GONE : VISIBLE);
        invalidate();
    }

    /** Режим списку: невидимі (прокручені за екран) рамки не перемальовуються щокадру. */
    public void setListMode(boolean on) { listMode = on; }

    public void setRingInset(float px) {
        ringInset = px;
        dirty = true;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        dirty = true;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        running = true;
        invalidate();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        removeCallbacks(tick);
        if (visibility == VISIBLE && running) invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        running = false;
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    private void prepare(float cx, float cy, float r) {
        dirty = false;
        u = d * Math.max(0.45f, Math.min(1f, r / (46 * d)));
        pcx = cx;
        pcy = cy;
        pr = r;
        sweep1 = null;
        lin1 = lin2 = null;
        halo = dotGlow1 = dotGlow2 = null;
        dash = null;
        switch (frame) {
            case "glow": halo = haloShader(cx, cy, r, 12 * u, glowColor(c1)); break;
            case "neon":
                sweep1 = new SweepGradient(cx, cy, new int[]{c1, c2, lighten(c1), c1}, null);
                halo = haloShader(cx, cy, r, 8 * u, glowColor(c1));
                break;
            case "rainbow": {
                int[] hues = new int[13];
                for (int i = 0; i < 13; i++) hues[i] = Color.HSVToColor(new float[]{i * 30f % 360, 0.75f, 1f});
                sweep1 = new SweepGradient(cx, cy, hues, null);
                break;
            }
            case "aurora": {
                // Як на десктопі: два кільця з лінійними градієнтами "колір → прозоро → колір",
                // що обертаються назустріч. Прозорість — того ж кольору (не чорна), інакше з'являються
                // брудні сірі ділянки, які разом виглядають як квадрат.
                float R = r + 4 * u;
                lin1 = new LinearGradient(cx - R, cy, cx + R, cy, new int[]{c1, c1 & 0x00FFFFFF, c2 & 0x00FFFFFF, c2},
                        new float[]{0f, 0.5f, 0.5f, 1f}, Shader.TileMode.CLAMP);
                lin2 = new LinearGradient(cx, cy - R, cx, cy + R, new int[]{c2, c2 & 0x00FFFFFF, c1 & 0x00FFFFFF, c1},
                        new float[]{0f, 0.5f, 0.5f, 1f}, Shader.TileMode.CLAMP);
                break;
            }
            case "orbit":
                dash = new DashPathEffect(new float[]{2 * u, 5 * u}, 0);
                dotGlow1 = new RadialGradient(0, 0, 1f, new int[]{(glowColor(c1) & 0x00FFFFFF) | 0x99000000, 0}, null, Shader.TileMode.CLAMP);
                dotGlow2 = new RadialGradient(0, 0, 1f, new int[]{(glowColor(c2) & 0x00FFFFFF) | 0x99000000, 0}, null, Shader.TileMode.CLAMP);
                break;
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        if ("none".equals(frame)) return;
        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float r = Math.min(cx, cy) - ringInset;
        if (r <= 0) return;
        if (dirty || cx != pcx || cy != pcy || r != pr) prepare(cx, cy, r);
        long t = System.currentTimeMillis() - start;
        p.setShader(null);
        p.setPathEffect(null);
        p.setAlpha(255);

        switch (frame) {
            case "glow": {
                float k = (float) (0.5 + 0.5 * Math.sin(t / 2400.0 * Math.PI * 2));
                drawHalo(c, cx, cy, r, 12 * u, 0.45f + 0.45f * k);
                p.setColor(c1);
                p.setStrokeWidth(3 * u);
                c.drawCircle(cx, cy, r, p);
                break;
            }
            case "neon": {
                drawHalo(c, cx, cy, r, 8 * u, 0.7f);
                m.setRotate(t / 3600f * 360f, cx, cy);
                sweep1.setLocalMatrix(m);
                p.setShader(sweep1);
                p.setStrokeWidth(3.2f * u);
                c.drawCircle(cx, cy, r, p);
                break;
            }
            case "rainbow": {
                m.setRotate(t / 6000f * 360f, cx, cy);
                sweep1.setLocalMatrix(m);
                p.setShader(sweep1);
                // м'яке світіння тими ж кольорами (як Glow на десктопі), без сірого ореолу
                p.setAlpha(70);
                p.setStrokeWidth(3.6f * u + 4 * u);
                c.drawCircle(cx, cy, r, p);
                p.setAlpha(255);
                p.setStrokeWidth(3.6f * u);
                c.drawCircle(cx, cy, r, p);
                break;
            }
            case "aurora": {
                float rr = r + u;
                // "розмиття" — кілька проходів ширшим і прозорішим штрихом (апаратно, без BlurMaskFilter)
                m.setRotate(t / 7000f * 360f, cx, cy);
                lin1.setLocalMatrix(m);
                softRing(c, lin1, cx, cy, rr, 6 * u);
                m.setRotate(-t / 5200f * 360f, cx, cy);
                lin2.setLocalMatrix(m);
                softRing(c, lin2, cx, cy, rr, 5 * u);
                p.setShader(null);
                p.setColor(blend(c1, c2));
                p.setAlpha(217);
                p.setStrokeWidth(1.6f * u);
                c.drawCircle(cx, cy, r, p);
                break;
            }
            case "orbit": {
                float rr = r - u;
                p.setColor(c1);
                p.setAlpha(140);
                p.setStrokeWidth(1.4f * u);
                p.setPathEffect(dash);
                c.drawCircle(cx, cy, rr, p);
                p.setPathEffect(null);
                double base = t / 8000.0 * Math.PI * 2;
                float[][] dots = {{0, 3.6f}, {130, 2.6f}, {235, 2.0f}};
                for (int i = 0; i < dots.length; i++) {
                    double a = base + Math.toRadians(dots[i][0]);
                    int col = i % 2 == 0 ? c1 : c2;
                    float sx = cx + (float) Math.cos(a) * rr, sy = cy + (float) Math.sin(a) * rr;
                    float gr = dots[i][1] * u * 2.6f;
                    RadialGradient g = i % 2 == 0 ? dotGlow1 : dotGlow2;
                    m.setScale(gr, gr);
                    m.postTranslate(sx, sy);
                    g.setLocalMatrix(m);
                    p2.setShader(g);
                    p2.setAlpha(255);
                    c.drawCircle(sx, sy, gr, p2);
                    p2.setShader(null);
                    p2.setColor(col);
                    c.drawCircle(sx, sy, dots[i][1] * u, p2);
                }
                break;
            }
            case "pulse": {
                float waveR = r * 0.86f;
                for (int i = 0; i < 2; i++) {
                    float ph = ((t + i * 1100) % 2200) / 2200f;
                    p.setColor(c2);
                    p.setAlpha((int) (204 * (1 - ph)));
                    p.setStrokeWidth(2 * u);
                    c.drawCircle(cx, cy, waveR * (1 + 0.16f * easeOut(ph)), p);
                }
                p.setColor(c1);
                p.setAlpha(255);
                p.setStrokeWidth(2.6f * u);
                c.drawCircle(cx, cy, waveR, p);
                break;
            }
        }
        if (running && isShown()) {
            removeCallbacks(tick);
            // у списку анімуємо лише видимі на екрані рамки, решта перевіряється рідко
            // синхронно з оновленням екрана (без "рваних" інтервалів postDelayed)
            if (listMode && !getGlobalVisibleRect(vis)) postDelayed(tick, 500);
            else postOnAnimationDelayed(tick, frameMs);
        }
    }

    private void softRing(Canvas c, Shader sh, float cx, float cy, float rr, float w) {
        p.setShader(sh);
        p.setAlpha(60);
        p.setStrokeWidth(w + 5 * u);
        c.drawCircle(cx, cy, rr, p);
        p.setAlpha(110);
        p.setStrokeWidth(w + 2.5f * u);
        c.drawCircle(cx, cy, rr, p);
        p.setAlpha(200);
        p.setStrokeWidth(w);
        c.drawCircle(cx, cy, rr, p);
        p.setShader(null);
        p.setAlpha(255);
    }

    /**
     * М'яке сяйво навколо кільця: радіальний градієнт прозорий → колір на кільці → прозорий.
     * Радіус обмежено половиною view, тож сяйво завжди кругле і ніколи не впирається в краї.
     */
    private RadialGradient haloShader(float cx, float cy, float r, float width, int color) {
        float outer = Math.min(Math.min(cx, cy) - u, r + width);
        if (outer <= r) return null;
        float inner = Math.max(0f, r - width * 0.6f);
        int col = color | 0xFF000000;
        int clear = color & 0x00FFFFFF;
        return new RadialGradient(cx, cy, outer, new int[]{clear, clear, col, clear},
                new float[]{0f, inner / outer, r / outer, 1f}, Shader.TileMode.CLAMP);
    }

    private void drawHalo(Canvas c, float cx, float cy, float r, float width, float strength) {
        if (halo == null) return;
        float outer = Math.min(Math.min(cx, cy) - u, r + width);
        p2.setShader(halo);
        p2.setAlpha(Math.max(0, Math.min(255, (int) (strength * 255))));
        c.drawCircle(cx, cy, outer, p2);
        p2.setShader(null);
        p2.setAlpha(255);
    }

    /** Темний колір дає брудне "сіре" сяйво — висвітлюємо його, щоб сяйво лишалось сяйвом. */
    private static int glowColor(int c) {
        double lum = (0.299 * ((c >> 16) & 255) + 0.587 * ((c >> 8) & 255) + 0.114 * (c & 255)) / 255.0;
        if (lum >= 0.35) return c;
        float t = (float) (0.55 - lum);
        int r = (int) (((c >> 16) & 255) + (255 - ((c >> 16) & 255)) * t);
        int g = (int) (((c >> 8) & 255) + (255 - ((c >> 8) & 255)) * t);
        int b = (int) ((c & 255) + (255 - (c & 255)) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static float easeOut(float x) { return 1 - (1 - x) * (1 - x); }

    private static int lighten(int c) {
        int r = Math.min(255, ((c >> 16) & 255) + 60), g = Math.min(255, ((c >> 8) & 255) + 60), b = Math.min(255, (c & 255) + 60);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    private static int blend(int a, int b) {
        return 0xFF000000 | ((((a >> 16) & 255) + ((b >> 16) & 255)) / 2 << 16)
                | ((((a >> 8) & 255) + ((b >> 8) & 255)) / 2 << 8) | (((a & 255) + (b & 255)) / 2);
    }
}
