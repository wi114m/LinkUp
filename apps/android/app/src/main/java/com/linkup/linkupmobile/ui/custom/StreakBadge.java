package com.linkup.linkupmobile.ui.custom;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.PathParser;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.Streak;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;

/**
 * "Хвіст" після імені чату: ланцюжок (іконка ланки + кількість днів, як на десктопі) і/або значок "без звуку".
 * Ставиться як compound drawable — тож ім'я обрізається "…", а значок лишається видимим одразу після тексту.
 */
public final class StreakBadge extends Drawable {

    private static final String IC_LINK_LEFT = "M3.9 12c0-1.71 1.39-3.1 3.1-3.1h4V7H7c-2.76 0-5 2.24-5 5s2.24 5 5 5h4v-1.9H7c-1.71 0-3.1-1.39-3.1-3.1z";
    private static final String IC_LINK_BAR = "M8 13h8v-2H8v2z";
    private static final String IC_LINK_RIGHT = "M17 7h-4v1.9h4c1.71 0 3.1 1.39 3.1 3.1s-1.39 3.1-3.1 3.1h-4V17h4c2.76 0 5-2.24 5-5s-2.24-5-5-5z";
    public static final int GRAD_A = 0xFF8E7BFF, GRAD_B = 0xFF00CEC9, RISK = 0xFFA8ADB8;

    /** Іконка ланцюжка в полі 24×24 (повернута на −45°, як на десктопі); broken — розірвані ланки без перемички. */
    public static Path linkPath(boolean broken) {
        Path left = PathParser.createPathFromPathData(IC_LINK_LEFT);
        Path right = PathParser.createPathFromPathData(IC_LINK_RIGHT);
        Path p = new Path();
        if (broken) {
            Matrix m = new Matrix();
            m.setTranslate(-2.6f, 0);
            left.transform(m);
            m.setTranslate(2.6f, 0);
            right.transform(m);
        } else {
            p.addPath(PathParser.createPathFromPathData(IC_LINK_BAR));
        }
        p.addPath(left);
        p.addPath(right);
        Matrix rot = new Matrix();
        rot.setRotate(-45, 12, 12);
        p.transform(rot);
        return p;
    }

    private final float d;
    private final Paint icon = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path link;
    private final String count;
    private final boolean risk;
    @Nullable private final Drawable mute;
    private final int iconPx, gapPx, textW, muteGap;

    /** s — ланцюжок (показується, якщо видимий), mute — значок без звуку (або null). */
    public StreakBadge(Context c, @Nullable Streak s, @Nullable Drawable mute, float textSp) {
        d = c.getResources().getDisplayMetrics().density;
        boolean show = s != null && s.visible();
        risk = show && s.atRisk();
        link = show ? linkPath(risk) : null;
        count = show ? String.valueOf(s.streak) : null;
        this.mute = mute;
        iconPx = Math.round(15 * d);
        gapPx = Math.round(2 * d);
        muteGap = Math.round(5 * d);
        text.setTypeface(LuFont.bold());
        text.setTextSize(textSp * c.getResources().getDisplayMetrics().scaledDensity);
        text.setColor(risk ? c.getColor(R.color.lu_text_muted) : LuTheme.accent(c));
        textW = count != null ? Math.round(text.measureText(count)) : 0;
        if (risk) icon.setColor(RISK);
        else icon.setShader(new LinearGradient(2, 2, 22, 22, GRAD_A, GRAD_B, Shader.TileMode.CLAMP));
    }

    private int streakW() { return link != null ? iconPx + gapPx + textW : 0; }

    @Override public int getIntrinsicWidth() {
        int w = streakW();
        if (mute != null) w += (w > 0 ? muteGap : 0) + mute.getBounds().width();
        return Math.max(1, w);
    }

    @Override public int getIntrinsicHeight() { return Math.round(18 * d); }

    @Override
    public void draw(@NonNull Canvas c) {
        int h = getBounds().height();
        float x = getBounds().left, cy = getBounds().top + h / 2f;
        if (link != null) {
            c.save();
            c.translate(x, cy - iconPx / 2f);
            float k = iconPx / 24f;
            c.scale(k, k);
            c.drawPath(link, icon);
            c.restore();
            x += iconPx + gapPx;
            Paint.FontMetrics fm = text.getFontMetrics();
            c.drawText(count, x, cy - (fm.ascent + fm.descent) / 2f, text);
            x += textW + muteGap;
        }
        if (mute != null) {
            int mw = mute.getBounds().width(), mh = mute.getBounds().height();
            c.save();
            c.translate(x - mute.getBounds().left, cy - mh / 2f - mute.getBounds().top);
            mute.draw(c);
            c.restore();
        }
    }

    @Override public void setAlpha(int alpha) { icon.setAlpha(alpha); text.setAlpha(alpha); }
    @Override public void setColorFilter(@Nullable ColorFilter cf) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
