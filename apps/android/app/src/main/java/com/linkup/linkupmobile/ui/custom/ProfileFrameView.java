package com.linkup.linkupmobile.ui.custom;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.util.AttributeSet;
import android.view.View;

import com.linkup.linkupmobile.utils.DesignConcept;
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
    private final Rect vis = new Rect();
    private final long frameMs;
    private final long start = System.currentTimeMillis();
    private boolean running;

    // Кеш, перебудовується в prepare()
    private boolean dirty = true;
    private float pcx, pcy, pr;
    private SweepGradient sweep1, sweep2;
    private final Path bolt = new Path();
    private LinearGradient lin1, lin2;
    private RadialGradient halo, dotGlow1, dotGlow2;
    private DashPathEffect dash;

    private final Runnable tick = this::invalidate;

    /**
     * Редизайн v3: аватари — заокруглені квадрати (кут 30% сторони), тож і рамка — така сама форма,
     * концентрична з фото (кут кільця трохи більший за кут фото). Поза редизайном — коло, як було.
     */
    private final boolean squircle;
    private static final float CORNER = 0.63f; // кут кільця / піврозмір кільця
    private final RectF rf = new RectF();
    private final Path orbitPath = new Path();
    private final PathMeasure orbitMeasure = new PathMeasure();
    private final float[] orbitPos = new float[2];
    private int haloColor;

    public ProfileFrameView(Context c) { this(c, null); }

    public ProfileFrameView(Context c, AttributeSet a) {
        super(c, a);
        d = c.getResources().getDisplayMetrics().density;
        frameMs = Perf.frameMs(c);
        ringInset = 4 * d;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p2.setStyle(Paint.Style.FILL);
        squircle = !isInEditMode() && DesignConcept.enabled(c);
    }

    /** Кільце рамки: коло або заокруглений квадрат того ж «радіуса». */
    private void ring(Canvas c, float cx, float cy, float r, Paint paint) {
        if (!squircle) { c.drawCircle(cx, cy, r, paint); return; }
        rf.set(cx - r, cy - r, cx + r, cy + r);
        float k = r * CORNER;
        c.drawRoundRect(rf, k, k, paint);
    }

    /** Точка на кільці під кутом a (для «Орбіти»): на колі — тригонометрія, на квадраті — по периметру. */
    private void pointOn(float cx, float cy, float r, double a, float[] out) {
        if (!squircle) {
            out[0] = cx + (float) Math.cos(a) * r;
            out[1] = cy + (float) Math.sin(a) * r;
            return;
        }
        orbitPath.reset();
        rf.set(cx - r, cy - r, cx + r, cy + r);
        orbitPath.addRoundRect(rf, r * CORNER, r * CORNER, Path.Direction.CW);
        orbitMeasure.setPath(orbitPath, true);
        float len = orbitMeasure.getLength();
        double f = (a / (Math.PI * 2)) % 1.0;
        if (f < 0) f += 1;
        orbitMeasure.getPosTan((float) (f * len), out, null);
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
        sweep1 = sweep2 = null;
        lin1 = lin2 = null;
        halo = dotGlow1 = dotGlow2 = null;
        dash = null;
        switch (frame) {
            case "glow": halo = haloShader(cx, cy, r, 12 * u, glowColor(c1)); haloColor = glowColor(c1); break;
            case "neon":
                sweep1 = new SweepGradient(cx, cy, new int[]{c1, c2, lighten(c1), c1}, null);
                halo = haloShader(cx, cy, r, 8 * u, glowColor(c1));
                haloColor = glowColor(c1);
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
            case "ember":
                sweep1 = new SweepGradient(cx, cy, new int[]{0xFFFF4D2E, 0xFFFF9A3C, 0xFFFFD36B, 0xFFFF7A2E, 0xFFFF4D2E}, null);
                haloColor = 0xFFFF7A3D;
                break;
            case "frost":
                sweep1 = new SweepGradient(cx, cy, new int[]{0xFFE8F8FF, 0xFF8FD3FF, 0xFFFFFFFF, 0xFFA9C8FF, 0xFFE8F8FF}, null);
                haloColor = 0xFF9FDBFF;
                break;
            case "holo":
                sweep1 = new SweepGradient(cx, cy, new int[]{0xFFFF9AD5, 0xFF9AE6FF, 0xFFC8A6FF, 0xFFA6FFD8, 0xFFFFF1A6, 0xFFFF9AD5}, null);
                sweep2 = new SweepGradient(cx, cy, new int[]{0x00FFFFFF, 0x00FFFFFF, 0xE6FFFFFF, 0x00FFFFFF, 0x00FFFFFF},
                        new float[]{0f, 0.42f, 0.5f, 0.58f, 1f});
                haloColor = 0xFFC8A6FF;
                break;
            case "storm":
                haloColor = glowColor(c1);
                break;
            case "cosmos":
                sweep1 = new SweepGradient(cx, cy, new int[]{0xFF2B1B6B, 0xFF5B3BEA, c2 | 0xFF000000, 0xFFE05BFF, 0xFF2B1B6B}, null);
                haloColor = 0xFF7B5BFF;
                break;
            case "halo":
                sweep1 = new SweepGradient(cx, cy, new int[]{0xFFFFF1B8, 0xFFE3A93B, 0xFFFFE08A, 0xFFB9802A, 0xFFFFF1B8}, null);
                haloColor = 0xFFFFD36B;
                break;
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
                ring(c, cx, cy, r, p);
                break;
            }
            case "neon": {
                drawHalo(c, cx, cy, r, 8 * u, 0.7f);
                m.setRotate(t / 3600f * 360f, cx, cy);
                sweep1.setLocalMatrix(m);
                p.setShader(sweep1);
                p.setStrokeWidth(3.2f * u);
                ring(c, cx, cy, r, p);
                break;
            }
            case "rainbow": {
                m.setRotate(t / 6000f * 360f, cx, cy);
                sweep1.setLocalMatrix(m);
                p.setShader(sweep1);
                // м'яке світіння тими ж кольорами (як Glow на десктопі), без сірого ореолу
                p.setAlpha(70);
                p.setStrokeWidth(3.6f * u + 4 * u);
                ring(c, cx, cy, r, p);
                p.setAlpha(255);
                p.setStrokeWidth(3.6f * u);
                ring(c, cx, cy, r, p);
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
                ring(c, cx, cy, r, p);
                break;
            }
            case "orbit": {
                float rr = r - u;
                p.setColor(c1);
                p.setAlpha(140);
                p.setStrokeWidth(1.4f * u);
                p.setPathEffect(dash);
                ring(c, cx, cy, rr, p);
                p.setPathEffect(null);
                double base = t / 8000.0 * Math.PI * 2;
                float[][] dots = {{0, 3.6f}, {130, 2.6f}, {235, 2.0f}};
                for (int i = 0; i < dots.length; i++) {
                    double a = base + Math.toRadians(dots[i][0]);
                    int col = i % 2 == 0 ? c1 : c2;
                    pointOn(cx, cy, rr, a, orbitPos);
                    float sx = orbitPos[0], sy = orbitPos[1];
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
            case "ember": { // жар: тепле кільце дихає, з нього злітають іскри
                float k = (float) (0.5 + 0.5 * Math.sin(t / 700.0) * Math.sin(t / 1130.0 + 1));
                drawHalo(c, cx, cy, r, 9 * u, 0.5f + 0.4f * k);
                m.setRotate(t / 5000f * 360f, cx, cy);
                sweep1.setLocalMatrix(m);
                p.setShader(sweep1);
                p.setStrokeWidth((2.8f + 0.8f * k) * u);
                ring(c, cx, cy, r, p);
                p.setShader(null);
                for (int i = 0; i < 6; i++) {
                    float ph = ((t + i * 517) % 1600) / 1600f;
                    pointOn(cx, cy, r, i * 1.9 + Math.floor((t + i * 517) / 1600.0) * 2.3, orbitPos);
                    float ox = orbitPos[0] - cx, oy = orbitPos[1] - cy, ol = (float) Math.hypot(ox, oy);
                    float out = ph * 9 * u;
                    p2.setColor(ph < 0.4f ? 0xFFFFE08A : 0xFFFF8A3D);
                    p2.setAlpha((int) (230 * (1 - ph)));
                    c.drawCircle(orbitPos[0] + ox / ol * out, orbitPos[1] + oy / ol * out - ph * 4 * u, (1.6f - ph) * u, p2);
                }
                break;
            }
            case "frost": { // іній: холодне подвійне кільце й кристалики, що мерехтять
                drawHalo(c, cx, cy, r, 7 * u, 0.55f);
                m.setRotate(-t / 9000f * 360f, cx, cy);
                sweep1.setLocalMatrix(m);
                p.setShader(sweep1);
                p.setStrokeWidth(2.4f * u);
                ring(c, cx, cy, r, p);
                p.setShader(null);
                p.setColor(0xFFDDF4FF);
                p.setAlpha(120);
                p.setStrokeWidth(1f * u);
                ring(c, cx, cy, r + 3.2f * u, p);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4 + Math.PI / 8;
                    pointOn(cx, cy, r + 1.6f * u, a, orbitPos);
                    float tw = (float) (0.5 + 0.5 * Math.sin(t / 420.0 + i * 1.7));
                    p2.setColor(0xFFFFFFFF);
                    p2.setAlpha((int) (255 * tw));
                    sparkle(c, orbitPos[0], orbitPos[1], (1.4f + 1.6f * tw) * u, (float) (i * 22.5));
                }
                break;
            }
            case "comet": { // комета біжить по кільцю, лишаючи хвіст
                p.setColor(c1);
                p.setAlpha(55);
                p.setStrokeWidth(1.6f * u);
                ring(c, cx, cy, r, p);
                double head = t / 2600.0 * Math.PI * 2;
                for (int i = 22; i >= 0; i--) {
                    pointOn(cx, cy, r, head - i * 0.045, orbitPos);
                    float f = 1 - i / 23f;
                    p2.setColor(i < 3 ? 0xFFFFFFFF : (i % 2 == 0 ? c1 : c2));
                    p2.setAlpha((int) (255 * f * f));
                    c.drawCircle(orbitPos[0], orbitPos[1], (0.8f + 2.4f * f) * u, p2);
                }
                break;
            }
            case "sakura": { // ніжне рожеве кільце, по ньому пливуть пелюстки
                p.setColor(0xFFFFB7CC);
                p.setAlpha(150);
                p.setStrokeWidth(4.2f * u);
                ring(c, cx, cy, r, p);
                p.setAlpha(255);
                p.setColor(0xFFFF8FB1);
                p.setStrokeWidth(1.4f * u);
                ring(c, cx, cy, r, p);
                for (int i = 0; i < 5; i++) {
                    double a = t / 9000.0 * Math.PI * 2 + i * Math.PI * 2 / 5;
                    pointOn(cx, cy, r + (float) Math.sin(t / 600.0 + i) * 2 * u, a, orbitPos);
                    c.save();
                    c.translate(orbitPos[0], orbitPos[1]);
                    c.rotate((float) ((t / 8.0 + i * 70) % 360));
                    p2.setColor(i % 2 == 0 ? 0xFFFFD1DE : 0xFFFF9EBB);
                    p2.setAlpha(235);
                    c.drawOval(-3.4f * u, -1.8f * u, 3.4f * u, 1.8f * u, p2);
                    c.restore();
                }
                break;
            }
            case "glitch": { // цифровий збій: червоний і бірюзовий канали роз'їжджаються ривками
                long slot = t / 110;
                float jx = (hash(slot) - 0.5f) * 3 * u, jy = (hash(slot + 7) - 0.5f) * 2 * u;
                boolean big = hash(slot / 6 + 99) > 0.78f;
                if (big) { jx *= 2.6f; jy *= 2.6f; }
                p.setStrokeWidth(2.4f * u);
                p.setColor(0xFFFF2E63);
                p.setAlpha(200);
                ring(c, cx + jx, cy + jy, r, p);
                p.setColor(0xFF08F7FE);
                p.setAlpha(200);
                ring(c, cx - jx, cy - jy, r, p);
                p.setColor(0xFFFFFFFF);
                p.setAlpha(235);
                p.setStrokeWidth(1.6f * u);
                ring(c, cx, cy, r, p);
                if (big) { // зсунута «смужка»
                    c.save();
                    float sy = cy - r + hash(slot + 3) * 2 * r;
                    c.clipRect(cx - r - 6 * u, sy, cx + r + 6 * u, sy + 4 * u);
                    p.setColor(c2);
                    p.setStrokeWidth(2.6f * u);
                    ring(c, cx + 5 * u, cy, r, p);
                    c.restore();
                }
                break;
            }
            case "holo": { // голограма: перламутр, по якому пробігає відблиск
                drawHalo(c, cx, cy, r, 8 * u, 0.5f);
                m.setRotate(t / 4000f * 360f, cx, cy);
                sweep1.setLocalMatrix(m);
                p.setShader(sweep1);
                p.setStrokeWidth(3.6f * u);
                ring(c, cx, cy, r, p);
                m.setRotate(-t / 1800f * 360f, cx, cy);
                sweep2.setLocalMatrix(m);
                p.setShader(sweep2);
                p.setStrokeWidth(2.2f * u);
                ring(c, cx, cy, r, p);
                p.setShader(null);
                break;
            }
            case "storm": { // гроза: темне кільце, по якому б'ють блискавки
                p.setColor(c1);
                p.setAlpha(170);
                p.setStrokeWidth(2.2f * u);
                ring(c, cx, cy, r, p);
                long slot = t / 650;
                float life = (t % 650) / 650f;
                if (life < 0.45f) {
                    float fl = 1 - life / 0.45f;
                    drawHalo(c, cx, cy, r, 9 * u, 0.9f * fl);
                    double a0 = hash(slot) * Math.PI * 2;
                    bolt.reset();
                    for (int i = 0; i <= 9; i++) {
                        pointOn(cx, cy, r + (hash(slot * 31 + i) - 0.5f) * 7 * u, a0 + i * 0.11, orbitPos);
                        if (i == 0) bolt.moveTo(orbitPos[0], orbitPos[1]); else bolt.lineTo(orbitPos[0], orbitPos[1]);
                    }
                    p.setColor(lighten(c2));
                    p.setAlpha((int) (110 * fl));
                    p.setStrokeWidth(4.5f * u);
                    c.drawPath(bolt, p);
                    p.setColor(0xFFFFFFFF);
                    p.setAlpha((int) (255 * fl));
                    p.setStrokeWidth(1.4f * u);
                    c.drawPath(bolt, p);
                }
                break;
            }
            case "cosmos": { // космос: туманність по кільцю і зорі, що спалахують довкола
                drawHalo(c, cx, cy, r, 10 * u, 0.65f);
                m.setRotate(t / 11000f * 360f, cx, cy);
                sweep1.setLocalMatrix(m);
                p.setShader(sweep1);
                p.setAlpha(90);
                p.setStrokeWidth(8 * u);
                ring(c, cx, cy, r, p);
                p.setAlpha(255);
                p.setStrokeWidth(2.6f * u);
                ring(c, cx, cy, r, p);
                p.setShader(null);
                for (int i = 0; i < 12; i++) {
                    double a = hash(i * 13) * Math.PI * 2 + t / 30000.0 * Math.PI * 2;
                    pointOn(cx, cy, r + (hash(i * 5 + 1) - 0.5f) * 9 * u, a, orbitPos);
                    float tw = (float) Math.max(0, Math.sin(t / (500.0 + i * 40) + i * 2.1));
                    p2.setColor(0xFFFFFFFF);
                    p2.setAlpha((int) (255 * tw));
                    if (i % 4 == 0) sparkle(c, orbitPos[0], orbitPos[1], 2.6f * u * tw, 0);
                    else c.drawCircle(orbitPos[0], orbitPos[1], 0.9f * u, p2);
                }
                break;
            }
            case "halo": { // німб: золото, подвійне кільце й іскри по колу
                float k = (float) (0.5 + 0.5 * Math.sin(t / 900.0));
                drawHalo(c, cx, cy, r, 11 * u, 0.55f + 0.3f * k);
                m.setRotate(t / 6000f * 360f, cx, cy);
                sweep1.setLocalMatrix(m);
                p.setShader(sweep1);
                p.setStrokeWidth(3f * u);
                ring(c, cx, cy, r, p);
                p.setStrokeWidth(1.1f * u);
                p.setAlpha(170);
                ring(c, cx, cy, r + 3.4f * u, p);
                p.setShader(null);
                p.setAlpha(255);
                for (int i = 0; i < 4; i++) {
                    double a = -t / 7000.0 * Math.PI * 2 + i * Math.PI / 2;
                    pointOn(cx, cy, r + 3.4f * u, a, orbitPos);
                    float tw = (float) (0.5 + 0.5 * Math.sin(t / 350.0 + i * 1.6));
                    p2.setColor(0xFFFFF4CC);
                    p2.setAlpha((int) (140 + 115 * tw));
                    sparkle(c, orbitPos[0], orbitPos[1], (2.2f + 2f * tw) * u, 45 * tw);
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
                    ring(c, cx, cy, waveR * (1 + 0.16f * easeOut(ph)), p);
                }
                p.setColor(c1);
                p.setAlpha(255);
                p.setStrokeWidth(2.6f * u);
                ring(c, cx, cy, waveR, p);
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
        ring(c, cx, cy, rr, p);
        p.setAlpha(110);
        p.setStrokeWidth(w + 2.5f * u);
        ring(c, cx, cy, rr, p);
        p.setAlpha(200);
        p.setStrokeWidth(w);
        ring(c, cx, cy, rr, p);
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
        if (squircle) { // сяйво тієї ж форми, що й кільце: кілька широких прозорих штрихів
            Paint.Style st = p.getStyle();
            p.setShader(null);
            p.setColor(haloColor);
            float[] ws = {width * 1.6f, width, width * 0.5f};
            int[] as = {38, 64, 100};
            for (int i = 0; i < 3; i++) {
                p.setAlpha(Math.max(0, Math.min(255, (int) (as[i] * strength))));
                p.setStrokeWidth(ws[i]);
                ring(c, cx, cy, r, p);
            }
            p.setStyle(st);
            p.setAlpha(255);
            return;
        }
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

    /** Псевдовипадкове 0..1 від цілого (стабільне між кадрами). */
    private static float hash(long n) {
        long x = n * 0x9E3779B97F4A7C15L;
        x ^= (x >>> 31);
        x *= 0xBF58476D1CE4E5B9L;
        x ^= (x >>> 29);
        return (x >>> 40) / (float) (1L << 24);
    }

    /** Чотирипроменева іскра кольором p2. */
    private void sparkle(Canvas c, float x, float y, float s, float rot) {
        if (s <= 0) return;
        c.save();
        c.translate(x, y);
        c.rotate(rot);
        bolt.reset();
        bolt.moveTo(0, -s);
        bolt.quadTo(0, 0, s, 0);
        bolt.quadTo(0, 0, 0, s);
        bolt.quadTo(0, 0, -s, 0);
        bolt.quadTo(0, 0, 0, -s);
        c.drawPath(bolt, p2);
        c.restore();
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
