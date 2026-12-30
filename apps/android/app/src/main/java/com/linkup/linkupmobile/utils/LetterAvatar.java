package com.linkup.linkupmobile.utils;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.linkup.linkupmobile.utils.theme.ThemeRuntime;

/**
 * Аватар без фото: приглушений колір від імені й перша літера — такий самий, як у списку чатів.
 * Ставиться і заглушкою, і на помилку: якщо фото зникло із сервера, місце не лишається порожнім.
 */
public final class LetterAvatar extends Drawable {

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String letter;

    private LetterAvatar(String name) {
        String n = name == null ? "" : name.trim();
        letter = n.isEmpty() ? "" : n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase();
        int h = name == null ? 0 : name.hashCode();
        fill.setColor(Color.HSVToColor(new float[]{(h & 0x7FFFFFFF) % 360, 0.42f, 0.52f}));
        ink.setColor(Color.WHITE);
        ink.setTextAlign(Paint.Align.CENTER);
        ink.setTypeface(LuFont.semibold());
    }

    public static Drawable of(@Nullable String name) { return new LetterAvatar(name); }

    @Override
    public void draw(@NonNull Canvas c) {
        Rect b = getBounds();
        float size = Math.min(b.width(), b.height());
        if (size <= 0) return;
        float x = b.exactCenterX(), y = b.exactCenterY(), r = size * (ThemeRuntime.isConcept() ? 0.3f : 0.5f);
        c.drawRoundRect(x - size / 2, y - size / 2, x + size / 2, y + size / 2, r, r, fill);
        ink.setTextSize(size * 0.42f);
        c.drawText(letter, x, y - (ink.ascent() + ink.descent()) / 2, ink);
    }

    @Override public void setAlpha(int alpha) { fill.setAlpha(alpha); ink.setAlpha(alpha); invalidateSelf(); }

    @Override public void setColorFilter(@Nullable ColorFilter f) { fill.setColorFilter(f); invalidateSelf(); }

    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
