package com.linkup.linkupmobile.ui.custom;

import com.linkup.linkupmobile.utils.L;

import android.content.Context;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.ProfileStyle;

/**
 * Premium-оформлення (як ProfileDecor на десктопі): палітра, градієнт і шрифт імені,
 * емодзі-статус і значок Premium поруч з іменем.
 */
public final class ProfileDecor {

    public static final int DEFAULT = 0xFF6C5CE7;

    private ProfileDecor() { }

    /** Два кольори оформлення: градієнт імені → акцент → аура. */
    public static int[] palette(ProfileStyle s, String aura) {
        int a = parse(aura, DEFAULT);
        if (s == null) return new int[]{a, shift(a)};
        if (s.hasGradient()) return new int[]{parse(s.gradientFrom, a), parse(s.gradientTo, a)};
        int acc = parse(s.accent, a);
        return new int[]{acc, shift(acc)};
    }

    /**
     * Рамка профілю для прямокутних плиток (картка «Я», фото в профілі людини): градієнтний контур
     * у кольорах оформлення. null — рамки немає. «rainbow» — веселка по колу.
     */
    public static Drawable frameBorder(String frame, int c1, int c2, float radius, float width) {
        if (frame == null || "none".equals(frame)) return null;
        final boolean rainbow = "rainbow".equals(frame);
        final boolean soft = "glow".equals(frame) || "pulse".equals(frame) || "aurora".equals(frame);
        return new Drawable() {
            private final android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.RectF r = new android.graphics.RectF();
            @Override public void draw(@androidx.annotation.NonNull android.graphics.Canvas c) {
                android.graphics.Rect b = getBounds();
                float w = width;
                r.set(b.left + w / 2f, b.top + w / 2f, b.right - w / 2f, b.bottom - w / 2f);
                pt.setStyle(android.graphics.Paint.Style.STROKE);
                pt.setStrokeWidth(w);
                if (rainbow) pt.setShader(new android.graphics.SweepGradient(r.centerX(), r.centerY(),
                        new int[]{0xFFFF5A5F, 0xFFFFB443, 0xFFFFE14D, 0xFF4CD964, 0xFF34AADC, 0xFF5856D6, 0xFFFF5A5F}, null));
                else pt.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom, c1, c2, Shader.TileMode.CLAMP));
                if (soft) { // м'яке сяйво під контуром
                    pt.setAlpha(70);
                    pt.setStrokeWidth(w * 2.4f);
                    c.drawRoundRect(r, radius, radius, pt);
                    pt.setAlpha(255);
                    pt.setStrokeWidth(w);
                }
                c.drawRoundRect(r, Math.max(0, radius - w / 2f), Math.max(0, radius - w / 2f), pt);
            }
            @Override public void setAlpha(int alpha) { pt.setAlpha(alpha); }
            @Override public void setColorFilter(android.graphics.ColorFilter cf) { pt.setColorFilter(cf); }
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        };
    }

    public static int parse(String hex, int fallback) {
        if (hex == null || hex.trim().isEmpty()) return fallback;
        try {
            return Color.parseColor(hex.trim());
        } catch (Exception e) {
            return fallback;
        }
    }

    /** Трохи зсунутий відтінок для другого кольору. */
    public static int shift(int c) {
        float[] hsv = new float[3];
        Color.colorToHSV(c, hsv);
        hsv[0] = (hsv[0] + 32) % 360;
        hsv[2] = Math.min(1f, hsv[2] * 1.12f);
        return Color.HSVToColor(hsv);
    }

    public static Typeface font(Context c, String id) {
        if (id == null) return null;
        switch (id) {
            case "rounded": return com.linkup.linkupmobile.utils.LuFont.bold();
            case "serif": return Typeface.create(Typeface.SERIF, Typeface.BOLD);
            case "mono": return Typeface.create(Typeface.MONOSPACE, Typeface.BOLD);
            case "display": return ResourcesCompat.getFont(c, R.font.orbitron_bold);
            default: return null;
        }
    }

    public static String fontLabel(String id) {
        switch (id) {
            case "rounded": return L.t("Округлий");
            case "serif": return L.t("Класичний");
            case "mono": return L.t("Моно");
            case "display": return "Orbitron";
            default: return L.t("Звичайний");
        }
    }

    public static String frameLabel(String id) {
        switch (id) {
            case "glow": return L.t("Сяйво");
            case "neon": return L.t("Неон");
            case "rainbow": return L.t("Веселка");
            case "aurora": return L.t("Аврора");
            case "orbit": return L.t("Орбіта");
            case "pulse": return L.t("Пульс");
            default: return L.t("Без рамки");
        }
    }

    public static String effectLabel(String id) {
        switch (id) {
            case "stars": return L.t("Зорі");
            case "snow": return L.t("Сніг");
            case "bubbles": return L.t("Бульбашки");
            case "sparkles": return L.t("Іскри");
            case "aurora": return L.t("Аврора");
            default: return L.t("Без ефекту");
        }
    }

    /**
     * Ім'я з оформленням: градієнт, шрифт, емодзі-статус і значок Premium.
     * baseTypeface — шрифт за замовчуванням (коли стиль його не змінює).
     */
    /** Значок Premium біля імені. Вимкнено, поки Premium безкоштовний для всіх. */
    private static final boolean SHOW_PREMIUM_BADGE = false;

    public static void decorateName(TextView tv, String name, ProfileStyle s, boolean premium, Typeface baseTypeface, int baseColor) {
        SpannableStringBuilder sb = new SpannableStringBuilder(name != null ? name : "");
        int nameEnd = sb.length();
        if (s != null && s.emojiStatus != null) {
            sb.append("  ");
            int es = sb.length();
            sb.append(s.emojiStatus);
            int tint = s.hasGradient() ? parse(s.gradientFrom, com.linkup.linkupmobile.utils.LuTheme.accent(tv.getContext()))
                    : com.linkup.linkupmobile.utils.LuTheme.accent(tv.getContext());
            Drawable vd = LuVector.status(tv.getContext(), s.emojiStatus, tint);
            if (vd != null) {
                // як на десктопі: власна векторна емодзі LinkUp замість системної
                int size = Math.round(tv.getTextSize() * 1.05f);
                vd.setBounds(0, 0, size, size);
                sb.setSpan(new CenteredImageSpan(vd), es, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        if (SHOW_PREMIUM_BADGE && premium) { // Premium зараз у всіх — значок нічого не означає, тож не малюємо
            sb.append("  ");
            int st = sb.length();
            sb.append(" ");
            Drawable d = ContextCompat.getDrawable(tv.getContext(), R.drawable.lu_premium_badge);
            if (d != null) {
                int size = Math.round(tv.getTextSize() * 0.95f);
                d.setBounds(0, 0, size, size);
                sb.setSpan(new CenteredImageSpan(d), st, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
        }
        Typeface tf = s != null ? font(tv.getContext(), s.nameFont) : null;
        tv.setTypeface(tf != null ? tf : baseTypeface);
        tv.setText(sb);
        tv.getPaint().setShader(null);
        tv.setTextColor(baseColor);
        final Object token = new Object(); // рядки списку перевикористовуються — старий градієнт не має лягти на нове ім'я
        tv.setTag(R.id.lu_decor_token, token);
        if (s != null && s.hasGradient()) {
            int c1 = parse(s.gradientFrom, baseColor), c2 = parse(s.gradientTo, baseColor);
            final int end = nameEnd;
            tv.post(() -> {
                if (tv.getTag(R.id.lu_decor_token) != token) return;
                float w = tv.getPaint().measureText(tv.getText(), 0, Math.min(end, tv.getText().length()));
                if (w <= 0) w = tv.getWidth();
                tv.getPaint().setShader(new LinearGradient(0, 0, Math.max(1, w), 0, c1, c2, Shader.TileMode.CLAMP));
                tv.invalidate();
            });
        }
    }

    /** ImageSpan, вирівняний по центру рядка (ALIGN_CENTER є лише з API 29). */
    public static final class CenteredImageSpan extends android.text.style.ImageSpan {
        public CenteredImageSpan(Drawable d) { super(d); }

        @Override
        public void draw(android.graphics.Canvas canvas, CharSequence text, int start, int end, float x,
                         int top, int y, int bottom, android.graphics.Paint paint) {
            Drawable b = getDrawable();
            canvas.save();
            android.graphics.Paint.FontMetricsInt fm = paint.getFontMetricsInt();
            int transY = y + (fm.descent + fm.ascent) / 2 - b.getBounds().height() / 2;
            canvas.translate(x, transY);
            b.draw(canvas);
            canvas.restore();
        }
    }
}
