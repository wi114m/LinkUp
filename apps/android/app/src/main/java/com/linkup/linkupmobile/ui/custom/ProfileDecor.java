package com.linkup.linkupmobile.ui.custom;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ImageSpan;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.ProfileStyle;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;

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
        final boolean soft = "glow".equals(frame) || "pulse".equals(frame) || "aurora".equals(frame)
                || "ember".equals(frame) || "frost".equals(frame) || "cosmos".equals(frame) || "halo".equals(frame);
        // нові рамки — власні кольори, щоб і в статичному вигляді було видно, яка це рамка
        final int[] sweep = "holo".equals(frame) ? new int[]{0xFFFFB3E6, 0xFFB3E5FF, 0xFFC8FFB3, 0xFFFFF0B3, 0xFFFFB3E6}
                : "cosmos".equals(frame) ? new int[]{0xFF7C3AED, 0xFF0EA5E9, 0xFFEC4899, 0xFF7C3AED}
                : "glitch".equals(frame) ? new int[]{0xFFFF2E63, 0xFF08D9D6, 0xFFFF2E63, 0xFF08D9D6, 0xFFFF2E63} : null;
        int[] own = "ember".equals(frame) ? new int[]{0xFFFF7A18, 0xFFFFD23F}
                : "frost".equals(frame) ? new int[]{0xFF9BE7FF, 0xFFE8FBFF}
                : "comet".equals(frame) ? new int[]{0xFF7DD3FC, 0xFFA78BFA}
                : "sakura".equals(frame) ? new int[]{0xFFFFB7C5, 0xFFFF7AA2}
                : "storm".equals(frame) ? new int[]{0xFF6366F1, 0xFFFDE047}
                : "halo".equals(frame) ? new int[]{0xFFFDE68A, 0xFFF59E0B} : null;
        if (own != null) { c1 = own[0]; c2 = own[1]; }
        final int fc1 = c1, fc2 = c2;
        return new Drawable() {
            private final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF r = new RectF();
            @Override public void draw(@NonNull Canvas c) {
                Rect b = getBounds();
                float w = width;
                r.set(b.left + w / 2f, b.top + w / 2f, b.right - w / 2f, b.bottom - w / 2f);
                pt.setStyle(Paint.Style.STROKE);
                pt.setStrokeWidth(w);
                if (rainbow) pt.setShader(new SweepGradient(r.centerX(), r.centerY(),
                        new int[]{0xFFFF5A5F, 0xFFFFB443, 0xFFFFE14D, 0xFF4CD964, 0xFF34AADC, 0xFF5856D6, 0xFFFF5A5F}, null));
                else if (sweep != null) pt.setShader(new SweepGradient(r.centerX(), r.centerY(), sweep, null));
                else pt.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom, fc1, fc2, Shader.TileMode.CLAMP));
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
            @Override public void setColorFilter(ColorFilter cf) { pt.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    private static final int[] RARITY_COLORS = {0xFF8E8E99, 0xFF3B82F6, 0xFFA855F7, 0xFFF5A524};

    public static int rarityColor(int r) { return RARITY_COLORS[Math.max(0, Math.min(3, r))]; }

    public static String rarityName(int r) {
        switch (r) {
            case 3: return L.t("Легендарна");
            case 2: return L.t("Епічна");
            case 1: return L.t("Рідкісна");
            default: return L.t("Звичайна");
        }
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
            case "rounded": return LuFont.bold();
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
            case "ember": return L.t("Жар");
            case "frost": return L.t("Іній");
            case "comet": return L.t("Комета");
            case "sakura": return L.t("Сакура");
            case "glitch": return L.t("Збій");
            case "holo": return L.t("Голограма");
            case "storm": return L.t("Гроза");
            case "cosmos": return L.t("Космос");
            case "halo": return L.t("Німб");
            default: return L.t("Без рамки");
        }
    }

    public static String effectLabel(String id) {
        switch (id) {
            case "stars": return L.t("Зорі");
            case "snow": return L.t("Сніг");
            case "bubbles": return L.t("Бульбашки");
            case "sparkles": return L.t("Іскри");
            case "rain": return L.t("Дощ");
            case "fireflies": return L.t("Світлячки");
            case "petals": return L.t("Пелюстки");
            case "meteors": return L.t("Метеори");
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
            int tint = s.hasGradient() ? parse(s.gradientFrom, LuTheme.accent(tv.getContext()))
                    : LuTheme.accent(tv.getContext());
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
    public static final class CenteredImageSpan extends ImageSpan {
        public CenteredImageSpan(Drawable d) { super(d); }

        @Override
        public void draw(Canvas canvas, CharSequence text, int start, int end, float x,
                         int top, int y, int bottom, Paint paint) {
            Drawable b = getDrawable();
            canvas.save();
            Paint.FontMetricsInt fm = paint.getFontMetricsInt();
            int transY = y + (fm.descent + fm.ascent) / 2 - b.getBounds().height() / 2;
            canvas.translate(x, transY);
            b.draw(canvas);
            canvas.restore();
        }
    }
}
