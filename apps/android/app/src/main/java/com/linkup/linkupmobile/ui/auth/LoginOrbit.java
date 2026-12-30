package com.linkup.linkupmobile.ui.auth;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.DesignConcept;
import com.linkup.linkupmobile.utils.LuFont;

/**
 * Герой екрана входу: знак LinkUp посередині і дві тонкі еліптичні орбіти з тим самим нахилом, що й у знаку
 * (бульбашка на орбіті). На орбітах — шість однакових круглих аватарок у відтінках акценту; вони повільно
 * обертаються (зовнішня орбіта — один оберт за 40 с, внутрішня — назустріч). Задня половина орбіти й аватарки
 * за знаком — під ним і трохи менші, передні — над ним: виходить об'єм без зайвих ефектів.
 *
 * <p>Власної анімації появи немає: герой з'являється разом з усім екраном (одна анімація на старті).
 * Поки людина друкує email — обертання пришвидшується ({@link #setExcited}). Без системних анімацій — нерухомо.
 */
public final class LoginOrbit extends View {

    /** Нахил орбіт, градуси — як орбіта у знаку LinkUp. */
    private static final float TILT = -18f;
    /** Секунд на оберт: зовнішня і внутрішня (знак — напрямок). */
    private static final float OUTER_PERIOD = 40f, INNER_PERIOD = -56f;

    private static final class Sat {
        final boolean outer; final float phase; final String letter; final boolean online; final int color;
        Sat(boolean outer, float phase, String letter, boolean online, int color) {
            this.outer = outer; this.phase = phase; this.letter = letter; this.online = online; this.color = color;
        }
    }

    private final Sat[] sats;
    private final DesignConcept.Pal p;
    private final int page;
    private final float density;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint orbit = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mark = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** Передній план іконки застосунку (бульбашка, орбіта, супутник). */
    private final Drawable logo;
    private final RectF r = new RectF();
    private final boolean motion;

    private float speed = 1f, speedTarget = 1f;
    private float clock; // секунди «обертання» з урахуванням швидкості
    private long lastFrame;
    private float markShaderFor = -1;

    public LoginOrbit(Context c) {
        super(c);
        p = DesignConcept.pal(c);
        page = DesignConcept.loginPage(c);
        density = c.getResources().getDisplayMetrics().density;
        motion = DesignConcept.motion();
        // відтінки акценту: трохи різний тон і яскравість, щоб люди розрізнялись, але трималися однієї гами
        float[] hsv = new float[3];
        Color.colorToHSV(p.accent, hsv);
        float h = hsv[0];
        // лише фіолетова гама: тон від акценту до +24° (у бік бузкового, без синіх і сірих),
        // різняться насиченістю й яскравістю. Усі шість — на зовнішній орбіті, рівно через 60°:
        // вона проходить далеко від знака, тож між аватарками й знаком завжди лишається просвіт.
        sats = new Sat[]{
                new Sat(true, 0f, "О", true, shade(h + 2, 0.50f, p.dark ? 0.78f : 0.80f)),
                new Sat(true, 60f, "К", false, shade(h + 10, 0.66f, p.dark ? 0.60f : 0.58f)),
                new Sat(true, 120f, "M", false, shade(h + 22, 0.48f, p.dark ? 0.70f : 0.72f)),
                new Sat(true, 180f, "Д", false, shade(h + 4, 0.34f, p.dark ? 0.84f : 0.84f)),
                new Sat(true, 240f, "S", true, shade(h + 14, 0.58f, p.dark ? 0.66f : 0.66f)),
                new Sat(true, 300f, "A", false, shade(h + 24, 0.40f, p.dark ? 0.76f : 0.78f)),
        };
        orbit.setStyle(Paint.Style.STROKE);
        orbit.setStrokeWidth(dp(1.3f));
        orbit.setColor((p.accent & 0x00FFFFFF) | (p.dark ? 0x5C000000 : 0x47000000));
        text.setColor(Color.WHITE);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(LuFont.semibold());
        logo = ContextCompat.getDrawable(c, R.drawable.lu_launcher_foreground);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setLayerType(LAYER_TYPE_SOFTWARE, null); // м'яка тінь кольору акценту під знаком (setShadowLayer)
    }

    /** Людина друкує — орбіта крутиться жвавіше; потім плавно сповільнюється. */
    public void setExcited(boolean on) {
        speedTarget = on ? 4f : 1f;
        postInvalidateOnAnimation();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        lastFrame = 0;
    }

    private float dp(float v) { return v * density; }

    @Override protected void onDraw(@NonNull Canvas c) {
        long now = SystemClock.uptimeMillis();
        float dt = lastFrame == 0 ? 0 : Math.min(0.05f, (now - lastFrame) / 1000f);
        lastFrame = now;
        if (motion) {
            speed += (speedTarget - speed) * Math.min(1f, dt * 2.5f);
            clock += dt * speed;
        }

        float cx = getWidth() / 2f, cy = getHeight() / 2f;
        float rx = Math.min(getWidth() / 2f - dp(24), dp(172));
        float ry = Math.min(rx * 0.48f, getHeight() / 2f - dp(32));
        float irx = rx * 0.62f, iry = ry * 0.70f; // внутрішня — лише тонка лінія навколо знака, як у самому лого
        float size = dp(34), ms = dp(72);

        // задні половини орбіт — під знаком
        orbitPath(cx, cy, rx, ry, false); c.drawPath(path, orbit);
        orbitPath(cx, cy, irx, iry, false); c.drawPath(path, orbit);

        float[] xy = new float[2];
        for (Sat s : sats) if (depth(s) < 0) { place(s, cx, cy, rx, ry, irx, iry, xy); drawSat(c, s, xy[0], xy[1], size, depth(s)); }

        drawMark(c, cx, cy, ms);

        // передні половини — над знаком
        orbitPath(cx, cy, rx, ry, true); c.drawPath(path, orbit);
        orbitPath(cx, cy, irx, iry, true); c.drawPath(path, orbit);

        for (Sat s : sats) if (depth(s) >= 0) { place(s, cx, cy, rx, ry, irx, iry, xy); drawSat(c, s, xy[0], xy[1], size, depth(s)); }

        if (motion && isShown()) postInvalidateOnAnimation();
    }

    /** Кут супутника зараз, градуси. */
    private float angle(Sat s) {
        float period = s.outer ? OUTER_PERIOD : INNER_PERIOD;
        return s.phase + clock / period * 360f;
    }

    /** −1 (за знаком, далеко) … 1 (перед знаком, близько). */
    private float depth(Sat s) { return (float) Math.sin(Math.toRadians(angle(s))); }

    private void place(Sat s, float cx, float cy, float rx, float ry, float irx, float iry, float[] out) {
        onEllipse(angle(s), cx, cy, s.outer ? rx : irx, s.outer ? ry : iry, out);
    }

    private final Path path = new Path();
    private final float[] pt = new float[2];

    /** Точка орбіти під кутом deg (з нахилом). */
    private void onEllipse(float deg, float cx, float cy, float ax, float ay, float[] out) {
        double a = Math.toRadians(deg);
        float ex = (float) Math.cos(a) * ax, ey = (float) Math.sin(a) * ay;
        double t = Math.toRadians(TILT);
        float x = ex * (float) Math.cos(t) - ey * (float) Math.sin(t);
        float y = ex * (float) Math.sin(t) + ey * (float) Math.cos(t);
        out[0] = cx + x; out[1] = cy + y;
    }

    /** Передня (front) або задня половина орбіти — тією самою кривою, що й шлях аватарок. */
    private void orbitPath(float cx, float cy, float ax, float ay, boolean front) {
        path.reset();
        int n = 72;
        for (int i = 0; i <= n; i++) {
            float deg = (front ? 0f : 180f) + 180f * i / n;
            onEllipse(deg, cx, cy, ax, ay, pt);
            if (i == 0) path.moveTo(pt[0], pt[1]); else path.lineTo(pt[0], pt[1]);
        }
    }

    private void drawSat(Canvas c, Sat s, float x, float y, float size, float depth) {
        float k = 0.84f + 0.16f * (depth + 1f) / 2f; // далекі — трохи менші
        float rad = size * k / 2f;
        int al = Math.round(255 * (0.72f + 0.28f * (depth + 1f) / 2f));
        fill.setShader(null);
        fill.setColor(page); // «виріз» кольору тла — орбіта не перетинає аватарку
        fill.setAlpha(255);
        c.drawCircle(x, y, rad + dp(2.5f), fill);
        fill.setColor(s.color);
        fill.setAlpha(al);
        c.drawCircle(x, y, rad, fill);
        text.setTextSize(rad * 0.86f);
        text.setAlpha(al);
        c.drawText(s.letter, x, y - (text.descent() + text.ascent()) / 2, text);
        if (s.online) {
            float d = rad * 0.5f, ox = x + rad * 0.72f, oy = y + rad * 0.72f;
            fill.setColor(page);
            fill.setAlpha(255);
            c.drawCircle(ox, oy, d / 2 + dp(2), fill);
            fill.setColor(p.online);
            fill.setAlpha(al);
            c.drawCircle(ox, oy, d / 2, fill);
        }
    }

    /** Знак: іконка застосунку на градієнті акценту (заокруглений квадрат, як у редизайні). */
    private void drawMark(Canvas c, float cx, float cy, float ms) {
        float rad = ms * 0.3f;
        r.set(cx - ms / 2, cy - ms / 2, cx + ms / 2, cy + ms / 2);
        if (markShaderFor != ms + cx * 7 + cy * 13) {
            markShaderFor = ms + cx * 7 + cy * 13;
            mark.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                    mix(p.accent, 0xFFFFFFFF, 0.22f), mix(p.accent, 0xFF000000, 0.2f), Shader.TileMode.CLAMP));
            mark.setShadowLayer(dp(18), 0, dp(8), (p.accent & 0x00FFFFFF) | (p.dark ? 0x80000000 : 0x60000000));
        }
        c.drawRoundRect(r, rad, rad, mark);
        if (logo != null) {
            int ls = Math.round(ms * 108f / 72f); // видима частина адаптивної іконки — 72 з 108
            int ll = Math.round(cx - ls / 2f), lt = Math.round(cy - ls / 2f);
            logo.setBounds(ll, lt, ll + ls, lt + ls);
            c.save();
            c.clipRect(r);
            logo.draw(c);
            c.restore();
        }
    }

    private static int shade(float hue, float s, float v) {
        return Color.HSVToColor(new float[]{((hue % 360) + 360) % 360, s, v});
    }

    private static int mix(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return 0xFF000000 | (Math.round(ar + (br - ar) * t) << 16) | (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
    }
}
