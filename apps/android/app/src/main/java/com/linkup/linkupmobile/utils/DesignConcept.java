package com.linkup.linkupmobile.utils;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.shape.CornerSize;
import com.google.android.material.shape.RelativeCornerSize;
import com.google.android.material.shape.ShapeAppearanceModel;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.theme.ThemePack;
import com.linkup.linkupmobile.utils.theme.ThemeRuntime;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Редизайн усього застосунку — основний інтерфейс (і в релізі). Світла чи темна основа — за вибором
 * в «Оформленні» («Світла» / «Темна» / «Як у системі»). У налагоджувальній збірці його можна вимкнути
 * прихованим перемикачем (7 дотиків до рядка з версією в Налаштуваннях), щоб порівняти зі старим виглядом.
 *
 * <p><b>Кольори</b> — як в iMessage, світла й темна тема: системний синій для своїх бульбашок, кнопок,
 * посилань і лічильників; сірі вхідні бульбашки; біле / чорне тло; зелений — у мережі; червоний — видалення.
 * Кольори всіх екранів і діалогів підміняє той самий механізм, що й теми з файлу ({@link #pack}),
 * але нічого не записується — вимкнув перемикач, і все як було.
 *
 * <p><b>Токени</b> (однакові всюди): радіуси за ієрархією — бульбашка {@link #R_BUBBLE}, картка {@link #R_CARD},
 * нижня панель {@link #R_BAR}, центральна кнопка {@link #R_FAB}, кнопки й поля — капсули; відступи 4/8/12/16/24.
 * <b>Рух</b> — лише як відповідь на дію (вибір у панелі, натиск, відкриття), криві з {@link Motion};
 * єдиний «самостійний» момент — поява рядка «Зараз онлайн». Якщо анімації в системі вимкнені — без них.
 */
public final class DesignConcept {
    private DesignConcept() { }

    /** Новий ключ: збережене «вимкнено» від попередніх концептів на цей не впливає. */
    public static final String PREF = "ui_concept_full";
    /** У debug редизайн увімкнений, доки його не вимкнути перемикачем. */
    private static final boolean DEFAULT_ON = true;

    // ── Радіуси, dp ──
    // v3: усе — заокруглені прямокутники з невеликими радіусами (як на макеті), без кіл і капсул
    public static final float R_BUBBLE = 16, R_BUBBLE_STACK = 4, R_CARD = 12, R_BAR = 22, R_FAB = 14, R_FIELD = 12, R_ICON = 10;

    /** Палітра для світлої чи темної теми. */
    public static final class Pal {
        public final boolean dark;
        public final int accent, bg, card, ink, ink2, hint, line, online, red, bubbleIn, bubbleOut, bar, barLine, barIcon;
        /** Кольори з вибраної теми: тоді сторінка — її тло, а картки — її поверхня. */
        public final boolean themed;

        Pal(boolean dark) {
            this.dark = dark;
            themed = false;
            // v3: темний фіолетовий — графітове тло, фіолетовий акцент (накладка LuAccent №2 = #6C5CE7)
            accent = 0xFF7A5CFF;
            bg = dark ? 0xFF0E0E13 : 0xFFFFFFFF;
            card = dark ? 0xFF1C1C24 : 0xFFF2F2F7;
            ink = dark ? 0xFFFFFFFF : 0xFF000000;
            ink2 = dark ? 0xFF9C9CAB : 0xFF6C6C70;
            hint = dark ? 0xFF6E6E7C : 0xFF8E8E93;
            line = dark ? 0xFF2A2A34 : 0xFFE5E5EA;
            online = dark ? 0xFF30D158 : 0xFF34C759;
            red = dark ? 0xFFFF453A : 0xFFFF3B30;
            bubbleIn = dark ? 0xFF25252E : 0xFFE9E9EB;
            bubbleOut = accent;
            bar = dark ? 0xF21C1C24 : 0xF2FFFFFF;     // плаваюча панель, трохи прозора
            barLine = dark ? 0xFF2A2A34 : 0xFFE5E5EA;
            barIcon = dark ? 0xFF8C8C9A : 0xFF8E8E93;
        }

        /** Чого в темі немає — береться зі стандартної палітри тієї ж основи. */
        public Pal(ThemePack t) {
            Pal d = t.dark ? DARK : LIGHT;
            dark = t.dark;
            themed = true;
            card = solid(t, "surface", d.card);
            ink = solid(t, "text", d.ink);
            // у редизайні список лежить просто на тлі, тож дрібний сірий текст мусить на ньому читатись
            ink2 = readable(solid(t, "textSecondary", d.ink2), card, ink, 3.6f);
            bg = readable(solid(t, "background", d.bg), ink2, dark ? 0xFF000000 : 0xFFFFFFFF, 3.6f);
            hint = readable(solid(t, "hint", d.hint), bg, ink, 2.4f);
            line = solid(t, "divider", d.line);
            online = solid(t, "success", d.online);
            red = solid(t, "error", d.red);
            accent = readable(solid(t, "accent", d.accent), 0xFFFFFFFF, 0xFF000000, 2.6f); // на ньому завжди білий текст
            // текст, цитати, файли й опитування в чужій бульбашці — кольором звичайного тексту, тож вона мусить бути йому тлом
            bubbleIn = readable(solid(t, "bubbleIn", d.bubbleIn), ink, card,
                    (float) Math.min(9, ColorUtils.calculateContrast(card, ink) * 0.85));
            bubbleOut = readable(solid(t, "bubbleOut", accent), 0xFFFFFFFF, 0xFF000000, 2.6f);
            bar = (card & 0x00FFFFFF) | 0xF2000000;
            barLine = line;
            barIcon = ink2;
        }

        private static int solid(ThemePack t, String key, int def) {
            Integer v = t.colors.get(key);
            return v == null || (v >>> 24) == 0 ? def : v | 0xFF000000;
        }

        /** Зсуває колір c до to, доки контраст з on не стане щонайменше min. */
        private static int readable(int c, int on, int to, float min) {
            for (int i = 0; i < 40 && ColorUtils.calculateContrast(c, on) < min; i++)
                c = ColorUtils.blendARGB(c, to, 0.08f);
            return c;
        }
    }

    private static final Pal LIGHT = new Pal(false), DARK = new Pal(true);

    /** Палітра вибраної теми (null — стандартна). */
    private static volatile Pal themed;

    /** Лише для ThemeRuntime: тему вибрали, змінили чи скинули. */
    public static void use(ThemePack t) { themed = t != null ? new Pal(t) : null; }

    public static Pal pal(Context c) { return pal(LuTheme.isDark(c)); }

    /** Стандартна палітра, навіть коли вибрано тему. */
    public static Pal standard(boolean dark) { return dark ? DARK : LIGHT; }

    private static Pal pal(boolean dark) {
        Pal t = themed;
        return t != null ? t : dark ? DARK : LIGHT;
    }

    /** Сгрупований список (налаштування, як в iOS): тло сторінки — сіре / чорне. */
    public static int groupedBg(Context c) { Pal p = pal(c); return p.dark || p.themed ? p.bg : p.card; }

    /** Тло екрана входу: у світлій темі трохи темніше за сіре, щоб біла шторка не зливалася з ним. */
    public static int loginPage(Context c) { Pal p = pal(c); return p.dark || p.themed ? p.bg : 0xFFEAEAF0; }

    /** Сгрупований список: комірки — білі / темно-сірі. */
    public static int groupedCell(Context c) { Pal p = pal(c); return p.dark || p.themed ? p.card : 0xFFFFFFFF; }

    /** Перемикач існує лише в налагоджувальній збірці (яку ставиш собі з Android Studio). */
    public static boolean available(Context c) {
        return c != null && (c.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
    }

    /** Редизайн — основний інтерфейс. У debug його можна вимкнути прихованим перемикачем (для порівняння зі старим). */
    public static boolean enabled(Context c) {
        if (c == null) return false;
        return !available(c) || AppPrefs.bool(c, PREF, DEFAULT_ON);
    }

    /** Перемкнути й одразу перефарбувати застосунок (відкриті екрани перебудуються при поверненні). @return новий стан */
    public static boolean toggle(Context c) {
        boolean on = !AppPrefs.bool(c, PREF, DEFAULT_ON);
        AppPrefs.put(c, PREF, on);
        ThemeRuntime.reload(c);
        LuTheme.applyNightMode(c);
        return on;
    }

    /** Яку основу брати на старті (ще без вікна): за вибором в «Оформленні», для «як у системі» — за системою. */
    public static boolean wantDark(Context app) {
        String m = LuTheme.mode(app);
        if (LuTheme.MODE_DARK.equals(m)) return true;
        if (LuTheme.MODE_LIGHT.equals(m)) return false;
        // саме системні ресурси: у ресурси застосунку AppCompat вписує вибрану раніше «Світлу», і після
        // «Світла» → «Як у системі» на темному телефоні палітра лишалась світлою (чорний текст на чорному)
        return (Resources.getSystem().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    /** Кольори редизайну у форматі теми з файлу — лише в пам'яті; from — вибрана тема, що їх замінює (null — без теми). */
    public static ThemePack pack(boolean dark, ThemePack from) {
        Pal p = pal(dark);
        ThemePack t = new ThemePack();
        t.id = dark ? "concept-violet-dark" : "concept-violet-light";
        t.name = "Концепт";
        t.author = "LinkUp";
        t.dark = dark;
        t.colors.put("background", p.bg);
        t.colors.put("surface", p.card);
        t.colors.put("glass", p.bar);
        t.colors.put("field", p.card);
        t.colors.put("text", p.ink);
        t.colors.put("textSecondary", p.ink2);
        t.colors.put("hint", p.hint);
        t.colors.put("divider", p.line);
        t.colors.put("edge", dark ? 0x1FFFFFFF : 0x14000000);
        t.colors.put("bubbleIn", p.bubbleIn);
        t.colors.put("bubbleInText", p.ink);
        t.colors.put("bubbleOut", p.bubbleOut);
        t.colors.put("accent", p.accent);
        t.colors.put("success", p.online);
        t.colors.put("error", p.red);
        t.colors.put("tileIcon", dark ? 0xFF2A2A34 : 0xFFFFFFFF);
        t.colors.put("ink", p.ink);
        t.colors.put("glow", p.bg);
        t.colors.put("glow2", p.bg);
        t.colors.put("lu_section", p.accent);
        t.colors.put("lu_brand_icon", p.accent);
        if (from != null) {
            t.id = from.id;
            t.name = from.name;
            t.author = from.author;
            t.depth = from.depth;
            t.wallpaper = from.wallpaper;
            // решта ключів теми (плитки, поля, текст бульбашок…); уже підібрані під читабельність не перебиваємо
            for (Map.Entry<String, Integer> e : from.colors.entrySet())
                if (!FIXED.contains(e.getKey())) t.colors.put(e.getKey(), e.getValue());
        }
        return t;
    }

    private static final Set<String> FIXED = new HashSet<>(Arrays.asList(
            "background", "surface", "glass", "text", "textSecondary", "hint", "divider", "accent", "bubbleIn", "bubbleInText", "bubbleOut"));

    public static float dp(Context c, float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    /** Системні анімації не вимкнені (Спеціальні можливості → «Вимкнути анімацію»). */
    public static boolean motion() {
        return Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled();
    }

    // Чат

    /** Бульбашка без хвостика (у «стосі» з боку автора — малі кути). Свої — сині, чужі — сірі, як в iMessage. */
    public static Drawable bubble(Context c, boolean mine, boolean first, boolean last, int mineColor) {
        Pal p = pal(c);
        float big = dp(c, R_BUBBLE), small = dp(c, R_BUBBLE_STACK);
        float tl = big, tr = big, br = big, bl = big;
        if (mine) { if (!first) tr = small; if (!last) br = small; }
        else { if (!first) tl = small; if (!last) bl = small; }
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadii(new float[]{tl, tl, tr, tr, br, br, bl, bl});
        g.setColor(mine ? ChatLook.mine(p.bubbleOut) : p.bubbleIn);
        return g;
    }

    /** Смуга кольору тла з тонкою лінією зверху (top = true) або знизу. */
    private static Drawable bar(Context c, boolean top) {
        Pal p = pal(c);
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(p.bg);
        GradientDrawable line = new GradientDrawable();
        line.setColor(p.line);
        LayerDrawable l = new LayerDrawable(new Drawable[]{fill, line});
        l.setLayerHeight(1, Math.max(1, Math.round(dp(c, 0.7f))));
        l.setLayerGravity(1, (top ? Gravity.TOP : Gravity.BOTTOM) | Gravity.FILL_HORIZONTAL);
        return l;
    }

    /** Шапка, тло, поле вводу й кнопка надсилання чату. Викликати після setContentView і фону чату. */
    public static void applyScreen(Activity a) {
        Pal p = pal(a);
        // спокійне тло без градієнтів, дудлів і шпалер
        View bg = a.findViewById(R.id.luBackground);
        if (bg != null) bg.setBackgroundColor(p.bg);
        View wall = a.findViewById(R.id.luWallpaper);
        if (wall != null && !LuTheme.applyThemeWallpaper(a.findViewById(android.R.id.content), true)) // шпалери є лише в теми з файлу
            wall.setVisibility(View.GONE); // v3: тло — графіт із ледь помітним візерунком (дудли лишаються)
        View doodles = a.findViewById(R.id.luDoodles);
        if (doodles != null) doodles.setAlpha(0.35f);
        View hav = a.findViewById(R.id.chatHeaderAvatar);
        if (hav instanceof ShapeableImageView)
            squircle((ShapeableImageView) hav);
        View header = a.findViewById(R.id.chatHeaderLayout);
        if (header != null) {
            header.setBackgroundColor(p.bg);
            header.setElevation(0f);
            TextView name = a.findViewById(R.id.chatHeaderName);
            if (name != null) {
                name.setTextSize(14.5f); // v3: як на макеті — дрібніша шапка
                name.setMaxLines(1);
                name.setEllipsize(TextUtils.TruncateAt.END);
                name.setTypeface(LuFont.bold());
                name.setTextColor(p.ink);
            }
        }
        // v3: кнопки шапки — однакові темні заокруглені квадрати з білими іконками
        for (int id : new int[]{R.id.btnBack, R.id.btnVoiceCall, R.id.btnVideoCall}) {
            View b = a.findViewById(id);
            if (!(b instanceof ImageView)) continue;
            b.setBackground(iconButton(a.getResources()));
            ((ImageView) b).setImageTintList(ColorStateList.valueOf(p.ink));
            ViewGroup.LayoutParams lp = b.getLayoutParams();
            int s = Math.round(dp(a, 34));
            lp.width = s;
            lp.height = s;
            if (lp instanceof ViewGroup.MarginLayoutParams && id != R.id.btnBack)
                ((ViewGroup.MarginLayoutParams) lp).setMarginStart(Math.round(dp(a, 6)));
            b.setLayoutParams(lp);
            int pad = Math.round(dp(a, 8));
            b.setPadding(pad, pad, pad, pad);
        }
        View avw = a.findViewById(R.id.avatarWrapper);
        if (avw != null) { // аватар у шапці менший: 38dp
            ViewGroup.LayoutParams lp = avw.getLayoutParams();
            lp.width = Math.round(dp(a, 36));
            lp.height = Math.round(dp(a, 36));
            avw.setLayoutParams(lp);
        }
        TextView subt = a.findViewById(R.id.chatHeaderSubtitle);
        if (subt != null) subt.setTextSize(12f);
        View input = a.findViewById(R.id.chatInputContainer);
        if (input != null) input.setBackgroundColor(p.bg);
        View cap = a.findViewById(R.id.inputCapsule);
        if (cap != null) {
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(a, R_FIELD));
            g.setColor(p.card); // v3: темне поле без рамки
            int pl = cap.getPaddingLeft(), pt = cap.getPaddingTop(), pr = cap.getPaddingRight(), pb = cap.getPaddingBottom();
            cap.setBackground(g);
            cap.setPadding(pl, pt, pr, pb);
            cap.setElevation(0f);
        }
        ImageView attach = a.findViewById(R.id.btnAttach);
        if (attach != null) attach.setImageTintList(ColorStateList.valueOf(p.ink2));
        ImageView send = a.findViewById(R.id.btnSend);
        if (send != null) {
            send.setBackground(null); // v3: як на макеті — проста іконка (мікрофон / надіслати) без підкладки
            send.setElevation(0f);
            send.setImageTintList(ColorStateList.valueOf(p.accent));
            ViewGroup.LayoutParams lp = send.getLayoutParams();
            int s = Math.round(dp(a, 42));
            lp.width = s;
            lp.height = s;
            send.setLayoutParams(lp);
            int pad = Math.round(dp(a, 9)); // іконка ~24dp — як решта іконок вводу
            send.setPadding(pad, pad, pad, pad);
            send.setScaleType(ImageView.ScaleType.FIT_CENTER);
            // ряд вирівняний по низу (поле росте вгору): опускаємо кнопку так, щоб її центр
            // збігався з центром однорядкового поля, а не з його нижнім краєм
            if (cap != null) cap.post(() -> {
                int h = cap.getHeight();
                if (h <= 0 || !(send.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) return;
                ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) send.getLayoutParams();
                m.bottomMargin = Math.max(0, (h - s) / 2);
                send.setLayoutParams(m);
            });
        }
    }

    // Вхід і реєстрація

    /**
     * Вхід у стилі редизайну, як згрупований список: сторінка — сіра / графітова, знизу — біла / темна картка
     * з полем і кнопками (заокруглені прямокутники, як на головному). Емблему замінює герой з квадратів-аватарок —
     * його додає {@link com.linkup.linkupmobile.ui.auth.LoginActivity}. Стосується й кроку коду (він у тій самій картці).
     * Викликати після setContentView.
     */
    public static void applyLogin(Activity a) {
        Pal p = pal(a);
        Resources res = a.getResources();
        int page = loginPage(a), sheet = groupedCell(a);
        int field = p.themed ? p.bg : p.dark ? 0xFF2A2A34 : p.card;
        View root = a.findViewById(R.id.rootLayout);
        if (root != null) root.setBackgroundColor(page);
        View luBg = a.findViewById(R.id.luBackground);
        if (luBg != null) luBg.setBackgroundColor(page);
        for (int id : new int[]{R.id.glowTop, R.id.glowBottom, R.id.luDoodles, R.id.luWallpaper}) {
            View v = a.findViewById(id);
            if (v != null) v.setVisibility(View.GONE);
        }
        // ── Шрифти: назва — щільний Manrope ExtraBold (голос бренду), решта — Onest із чіткою ієрархією ваг ──
        TextView title = a.findViewById(R.id.textTitleLinkUp);
        if (title != null) {
            Typeface brand = null;
            try { brand = ResourcesCompat.getFont(a, R.font.manrope_extrabold); } catch (Exception ignored) { }
            title.setTypeface(brand != null ? brand : LuFont.extrabold());
            title.setTextColor(p.ink);
            title.setTextSize(40f);
            title.setLetterSpacing(-0.045f);
            title.setIncludeFontPadding(false);
        }
        TextView tag = a.findViewById(R.id.textTagline);
        if (tag != null) {
            tag.setTypeface(LuFont.regular());
            tag.setTextColor(p.ink2);
            tag.setTextSize(15.5f);
            tag.setLineSpacing(dp(res, 3), 1f);
        }

        View sh = a.findViewById(R.id.loginSheet);
        if (sh != null) {
            float rr = dp(res, 28);
            GradientDrawable g = new GradientDrawable();
            g.setColor(sheet);
            g.setCornerRadii(new float[]{rr, rr, rr, rr, 0, 0, 0, 0});
            sh.setBackground(g);
            // м'яка нейтральна тінь угорі шторки — відділяє її від тла (у темній темі шторка й так світліша)
            sh.setElevation(p.dark ? 0 : dp(res, 18));
            if (Build.VERSION.SDK_INT >= 28) {
                sh.setOutlineAmbientShadowColor(0x2A000000);
                sh.setOutlineSpotShadowColor(0x38000000);
            }
            // ручку прибираємо: шторку не можна тягнути, тож ручка лише обіцяла б жест, якого немає
            if (sh instanceof ViewGroup && ((ViewGroup) sh).getChildCount() > 0) {
                ((ViewGroup) sh).getChildAt(0).setVisibility(View.GONE);
                sh.setPadding(sh.getPaddingLeft(), Math.round(dp(res, 26)), sh.getPaddingRight(), sh.getPaddingBottom());
            }
        }
        for (int id : new int[]{R.id.textSheetTitle, R.id.textTitleOtp}) {
            TextView t = a.findViewById(id);
            if (t == null) continue;
            t.setTextColor(p.ink);
            t.setTypeface(LuFont.extrabold());
            t.setTextSize(id == R.id.textTitleOtp ? 27f : 25f);
            t.setLetterSpacing(-0.025f);
        }
        for (int id : new int[]{R.id.textSubtitle, R.id.textOtpSubtitle}) {
            TextView t = a.findViewById(id);
            if (t == null) continue;
            t.setTextColor(p.ink2);
            t.setTypeface(LuFont.regular());
            t.setTextSize(14.5f);
            t.setLineSpacing(dp(res, 2), 1f);
        }
        TextView terms = a.findViewById(R.id.textTerms);
        if (terms != null) { terms.setTextColor(p.hint); terms.setTypeface(LuFont.regular()); terms.setTextSize(12f); }
        for (int id : new int[]{R.id.btnContinue, R.id.btnVerify, R.id.btnGoogle}) {
            TextView b = a.findViewById(id);
            if (b != null) { b.setTypeface(LuFont.bold()); b.setTextSize(16f); b.setLetterSpacing(0f); }
        }
        for (int id : new int[]{R.id.textResendTimer, R.id.btnResend}) {
            TextView t = a.findViewById(id);
            if (t != null) t.setTypeface(id == R.id.btnResend ? LuFont.semibold() : LuFont.regular());
        }

        // поле email: тиха заливка; у фокусі — акцентна рамка, з помилкою — червона
        View ef = a.findViewById(R.id.emailField);
        if (ef != null) {
            float fr = dp(res, R_FIELD);
            StateListDrawable s = new StateListDrawable();
            GradientDrawable err = shape(field, fr); err.setStroke(Math.round(dp(res, 1.5f)), p.red);
            GradientDrawable on = shape(field, fr); on.setStroke(Math.round(dp(res, 1.5f)), p.accent);
            s.addState(new int[]{android.R.attr.state_selected}, err);
            s.addState(new int[]{android.R.attr.state_activated}, on);
            s.addState(new int[]{}, shape(field, fr));
            ef.setBackground(s);
            // іконка листа — проста, без підкладки: сіра, у фокусі — акцентна, з помилкою — червона
            if (ef instanceof ViewGroup && ((ViewGroup) ef).getChildAt(0) instanceof ImageView) {
                ImageView icon = (ImageView) ((ViewGroup) ef).getChildAt(0);
                icon.setBackground(null);
                icon.setDuplicateParentStateEnabled(true);
                icon.setImageTintList(new ColorStateList(
                        new int[][]{{android.R.attr.state_selected}, {android.R.attr.state_activated}, {}},
                        new int[]{p.red, p.accent, p.hint}));
                icon.refreshDrawableState();
            }
        }
        EditText email = a.findViewById(R.id.loginEmail);
        if (email != null) { email.setTextColor(p.ink); email.setHintTextColor(p.hint); email.setTypeface(LuFont.regular()); email.setTextSize(16f); }

        for (int id : new int[]{R.id.btnContinue, R.id.btnVerify}) {
            View b = a.findViewById(id);
            if (b == null) continue;
            // неактивна — той самий акцент на ~48% (у темній ~40%, щоб відрізнялась від активної) без загальної
            // прозорості кнопки: текст і стрілка читаються
            float br = dp(res, R_BUTTON);
            StateListDrawable bs = new StateListDrawable();
            bs.addState(new int[]{-android.R.attr.state_enabled}, shape((p.accent & 0x00FFFFFF) | (p.dark ? 0x66000000 : 0x7A000000), br));
            bs.addState(new int[]{android.R.attr.state_pressed}, shape(press(p.accent, p.dark), br));
            bs.addState(new int[]{}, shape(p.accent, br));
            b.setBackground(bs);
            b.setElevation(0f);
        }
        // Google — за його гайдлайнами: біла (темна) кнопка з тонкою сірою обводкою, щоб не плутати з полем
        TextView google = a.findViewById(R.id.btnGoogle);
        if (google != null) {
            int gFill = p.dark ? 0xFF131314 : 0xFFFFFFFF, gLine = p.dark ? 0xFF3A3A44 : 0xFFDCDCE2; // тонка обводка в тон поля
            float gr = dp(res, R_BUTTON);
            StateListDrawable s = new StateListDrawable();
            int gw = Math.max(1, Math.round(dp(res, 0.8f)));
            GradientDrawable down = shape(p.dark ? 0xFF22222A : 0xFFF4F4F7, gr); down.setStroke(gw, gLine);
            GradientDrawable up = shape(gFill, gr); up.setStroke(gw, gLine);
            s.addState(new int[]{android.R.attr.state_pressed}, down);
            s.addState(new int[]{}, up);
            google.setBackground(s);
            google.setTextColor(p.dark ? 0xFFE3E3E3 : 0xFF1F1F1F);
        }
        View gb = a.findViewById(R.id.googleBlock);
        if (gb instanceof ViewGroup && ((ViewGroup) gb).getChildAt(0) instanceof ViewGroup) { // «або» між лініями
            ViewGroup row = (ViewGroup) ((ViewGroup) gb).getChildAt(0);
            for (int i = 0; i < row.getChildCount(); i++) {
                View v = row.getChildAt(i);
                if (v instanceof TextView) ((TextView) v).setTextColor(p.hint);
                else v.setBackgroundColor(p.line);
            }
        }

        // крок коду: квадрати цифр, кнопка «назад», значок
        float cr = dp(res, R_FIELD);
        for (int id : new int[]{R.id.otp1, R.id.otp2, R.id.otp3, R.id.otp4, R.id.otp5, R.id.otp6}) {
            TextView cell = a.findViewById(id);
            if (cell == null) continue;
            StateListDrawable s = new StateListDrawable();
            GradientDrawable on = shape(field, cr); on.setStroke(Math.round(dp(res, 1.5f)), p.accent);
            s.addState(new int[]{android.R.attr.state_activated}, on);
            s.addState(new int[]{android.R.attr.state_focused}, on);
            s.addState(new int[]{}, shape(field, cr));
            cell.setBackground(s);
            cell.setTextColor(p.ink);
        }
        View back = a.findViewById(R.id.btnBack);
        if (back != null) back.setBackground(states(field, dp(res, R_ICON + 2), p.dark));
        View oi = a.findViewById(R.id.otpIcon);
        if (oi != null) {
            oi.setBackground(shape(ColorUtils.setAlphaComponent(p.accent, p.dark ? 0x38 : 0x22), dp(res, 18)));
            oi.setElevation(0f);
            if (oi instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) oi).getChildCount(); i++) { // у світлій — білий значок на блідому тлі зникав
                View ch = ((ViewGroup) oi).getChildAt(i);
                if (ch instanceof ImageView) ((ImageView) ch).setImageTintList(ColorStateList.valueOf(p.dark ? 0xFFFFFFFF : p.accent));
            }
        }
    }

    /** Кнопка-капсула на всю ширину. */
    public static Drawable pill(Context c, int fill) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(c, R_BUTTON));
        g.setColor(fill);
        return g;
    }

    // Одна система кнопок і полів (для всього застосунку)

    /** Ролі кнопок: однакова висота, радіус і натиск; різняться лише заливкою й кольором тексту. */
    public enum Role { PRIMARY, SECONDARY, TERTIARY, DESTRUCTIVE }

    /** Кнопки-капсули на всю ширину: радіус і мінімальна висота, dp. */
    public static final float R_BUTTON = 12, H_BUTTON = 48;

    public static Pal pal(Resources r) {
        return pal((r.getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES);
    }

    private static float dp(Resources r, float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, r.getDisplayMetrics());
    }

    private static GradientDrawable shape(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    /** Колір, притемнений на частку t (натиск). */
    private static int press(int c, boolean dark) {
        float t = 0.14f;
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        if (dark) { r += (255 - r) * t; g += (255 - g) * t; b += (255 - b) * t; }
        else { r *= 1 - t; g *= 1 - t; b *= 1 - t; }
        return (c & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    /** Звичайний / натиснутий / вимкнений стан однієї заливки. */
    private static Drawable states(int fill, float radiusPx, boolean dark) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{-android.R.attr.state_enabled}, shape((fill & 0x00FFFFFF) | 0x66000000, radiusPx));
        s.addState(new int[]{android.R.attr.state_pressed}, shape(press(fill, dark), radiusPx));
        s.addState(new int[]{}, shape(fill, radiusPx));
        return s;
    }

    /** Тло кнопки за роллю. */
    public static Drawable button(Resources r, Role role) {
        Pal p = pal(r);
        float rad = dp(r, R_BUTTON);
        switch (role) {
            case PRIMARY: return states(p.accent, rad, p.dark);
            case TERTIARY: return states(0x00000000, rad, p.dark);
            default: return states(p.card, rad, p.dark); // SECONDARY, DESTRUCTIVE — сіра заливка
        }
    }

    /** Колір тексту кнопки за роллю. */
    public static int buttonText(Resources r, Role role) {
        Pal p = pal(r);
        switch (role) {
            case PRIMARY: return 0xFFFFFFFF;
            case DESTRUCTIVE: return p.red;
            default: return p.accent;
        }
    }

    /** Кнопка-іконка: темний заокруглений квадрат (v3). */
    public static Drawable iconButton(Resources r) {
        Pal p = pal(r);
        float rad = dp(r, R_ICON);
        StateListDrawable s = new StateListDrawable();
        GradientDrawable on = shape(press(p.card, p.dark), rad);
        GradientDrawable off = shape(p.card, rad);
        s.addState(new int[]{android.R.attr.state_pressed}, on);
        s.addState(new int[]{}, off);
        return s;
    }

    /** Фільтр-капсула: вибрана — синя, решта — сірі. */
    public static Drawable chip(Resources r) {
        Pal p = pal(r);
        float rad = dp(r, 10); // v3: заокруглені прямокутники, не капсули
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_activated}, shape(p.accent, rad));
        s.addState(new int[]{android.R.attr.state_selected}, shape(p.accent, rad));
        s.addState(new int[]{android.R.attr.state_pressed}, shape(press(p.card, p.dark), rad));
        s.addState(new int[]{}, shape(p.card, rad));
        return s;
    }

    /** Поле вводу: сіра заливка, у фокусі — синя рамка. */
    public static Drawable field(Resources r, float radiusDp) {
        Pal p = pal(r);
        float rad = dp(r, radiusDp);
        GradientDrawable focus = shape(p.card, rad);
        focus.setStroke(Math.max(1, Math.round(dp(r, 1.5f))), p.accent);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, focus);
        s.addState(new int[]{}, shape(p.card, rad));
        return s;
    }

    /** Картка / меню: суцільна сіра поверхня, без скляної кромки й тіні. */
    public static Drawable card(Resources r, float radiusDp) {
        return shape(pal(r).card, dp(r, radiusDp));
    }

    /** Рядок списку: прозорий, при натиску — сіра підкладка. */
    public static Drawable row(Resources r, float radiusDp) {
        Pal p = pal(r);
        float rad = dp(r, radiusDp);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, shape(p.card, rad));
        s.addState(new int[]{android.R.attr.state_activated}, shape(p.card, rad));
        s.addState(new int[]{}, shape(0x00000000, rad));
        return s;
    }

    /** Рядок списку чатів (v3): закріплений — на ледь світлішій підкладці, при натиску — темніша картка. */
    public static Drawable listRow(Resources r, boolean pinned, boolean roundTop, boolean roundBottom) {
        Pal p = pal(r);
        float t = roundTop ? dp(r, 12) : 0, b = roundBottom ? dp(r, 12) : 0;
        float[] radii = {t, t, t, t, b, b, b, b};
        int base = pinned ? ColorUtils.blendARGB(p.bg, p.card, 0.6f) : 0x00000000;
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed}, radiiShape(p.card, radii));
        s.addState(new int[]{android.R.attr.state_activated}, radiiShape(p.card, radii));
        s.addState(new int[]{}, radiiShape(base, radii));
        return s;
    }

    private static GradientDrawable radiiShape(int color, float[] radii) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadii(radii);
        return g;
    }

    /** Синє коло (надіслати, головні круглі дії). */
    private static Drawable accentOval(Resources r) {
        Pal p = pal(r);
        StateListDrawable s = new StateListDrawable();
        float rad = dp(r, R_ICON + 2);
        GradientDrawable on = shape(press(p.accent, p.dark), rad);
        GradientDrawable off = shape(p.accent, rad);
        s.addState(new int[]{android.R.attr.state_pressed}, on);
        s.addState(new int[]{}, off);
        return s;
    }

    /** Шторка: заокруглена зверху. */
    public static Drawable sheet(Resources r) {
        Pal p = pal(r);
        float rad = dp(r, 20);
        GradientDrawable g = new GradientDrawable();
        g.setColor(p.dark ? p.card : p.bg);
        g.setCornerRadii(new float[]{rad, rad, rad, rad, 0, 0, 0, 0});
        return g;
    }

    /** Бульбашка без хвостика (для фонів зі старими хвостиками, напр. «друкує…»). */
    public static Drawable bubble(Resources r, boolean mine) {
        Pal p = pal(r);
        return shape(mine ? ChatLook.mine(p.bubbleOut) : p.bubbleIn, dp(r, R_BUBBLE));
    }

    /**
     * Заміна фонів старого дизайну (скло, градієнти, кольорові кромки, хвостики) — і з XML, і з коду.
     * null — фон не зі старого набору, лишаємо як є.
     */
    public static Drawable replaceDrawable(Resources r, int id) {
        if (id == R.drawable.lu_btn_primary || id == R.drawable.lu_btn_cta || id == R.drawable.lu_btn_square_primary)
            return button(r, Role.PRIMARY);
        if (id == R.drawable.lu_btn_google) return button(r, Role.SECONDARY);
        if (id == R.drawable.lu_btn_danger_glass) return button(r, Role.DESTRUCTIVE);
        if (id == R.drawable.lu_btn_round_icon || id == R.drawable.lu_btn_glass_square || id == R.drawable.lu_btn_round_glass)
            return iconButton(r);
        if (id == R.drawable.lu_chip) return chip(r);
        if (id == R.drawable.lu_capsule || id == R.drawable.lu_input_field) return field(r, R_ICON);
        if (id == R.drawable.lu_input_capsule) return field(r, R_FIELD);
        if (id == R.drawable.lu_glass_card || id == R.drawable.lu_glass_menu || id == R.drawable.lu_glass_panel)
            return card(r, R_CARD);
        if (id == R.drawable.lu_sheet_top || id == R.drawable.lu_sheet || id == R.drawable.lu_sheet_list) return sheet(r);
        if (id == R.drawable.lu_bubble_other || id == R.drawable.lu_bubble_other_group) return bubble(r, false);
        if (id == R.drawable.lu_bubble_me || id == R.drawable.lu_bubble_me_group) return bubble(r, true);
        if (id == R.drawable.lu_settings_card || id == R.drawable.lu_tile_glass || id == R.drawable.lu_edit_preview)
            return card(r, R_CARD);
        if (id == R.drawable.lu_list_card) return new ColorDrawable(0x00000000); // список прямо на тлі
        if (id == R.drawable.lu_search_field || id == R.drawable.lu_otp_cell) return field(r, R_ICON);
        if (id == R.drawable.lu_send_btn) return accentOval(r);
        if (id == R.drawable.lu_scroll_down_btn) return iconButton(r);
        if (id == R.drawable.lu_fab) return states(pal(r).accent, dp(r, R_FAB), pal(r).dark);
        if (id == R.drawable.lu_chat_row_bg || id == R.drawable.lu_chat_item_bg) return row(r, 12);
        if (id == R.drawable.lu_date_chip) return shape((pal(r).card & 0x00FFFFFF) | 0xE6000000, dp(r, R_ICON));
        if (id == R.drawable.lu_pill_soft) return chip(r);
        if (id == R.drawable.lu_avatar_placeholder || id == R.drawable.lu_avatar_placeholder_sq) // приглушений фіолетовий, не яскравий бузок
            return squircleFill(ColorUtils.blendARGB(pal(r).accent, pal(r).bg, pal(r).dark ? 0.45f : 0.0f));
        return null;
    }

    private static final String NS = "http://schemas.android.com/apk/res/android";

    /**
     * Елемент із розмітки (викликає фабрика view теми): старі фони → нові, кнопки — за роллю,
     * перемикачі / прапорці / повзунки — синім, кольорові «світіння» тіней → нейтральні.
     */
    public static void styleInflated(Context c, View v, AttributeSet attrs) {
        Resources r = c.getResources();
        Pal p = pal(r);
        int bgRes = attrs.getAttributeResourceValue(NS, "background", 0);
        int style = attrs.getStyleAttribute();
        if (bgRes == 0 && style == R.style.LuPrimaryButton) bgRes = R.drawable.lu_btn_primary;
        if (bgRes == 0 && style == R.style.LuGlassIconButton) bgRes = R.drawable.lu_btn_glass_square;
        if (bgRes == 0 && style == R.style.LuChip) bgRes = R.drawable.lu_chip;
        Drawable rep = bgRes != 0 ? replaceDrawable(r, bgRes) : null;
        // v3: круглі аватари (ShapeableImageView з кутом 50%) — заокруглені квадрати по всьому застосунку
        if (v instanceof ShapeableImageView) squircle((ShapeableImageView) v);
        if (rep != null) {
            int pl = v.getPaddingLeft(), pt = v.getPaddingTop(), pr = v.getPaddingRight(), pb = v.getPaddingBottom();
            v.setBackground(rep);
            v.setPadding(pl, pt, pr, pb);
            v.setStateListAnimator(null);
            v.setElevation(0f);
        }
        if (Build.VERSION.SDK_INT >= 28) { // без кольорових «світінь» старого дизайну
            v.setOutlineSpotShadowColor(0x40000000);
            v.setOutlineAmbientShadowColor(0x26000000);
        }
        if (v instanceof CompoundButton) {
            styleToggle(r, (CompoundButton) v);
            return;
        }
        // сірі підписи, задані в розмітці числом (не кольором теми), — другорядним текстом палітри
        if (v instanceof TextView) {
            String tc = attrs.getAttributeValue(NS, "textColor");
            if (tc != null && tc.startsWith("#")) {
                try {
                    int col = Color.parseColor(tc);
                    if (greyish(col)) ((TextView) v).setTextColor(p.ink2);
                } catch (IllegalArgumentException ignored) { }
            }
        }
        if (v instanceof SeekBar) {
            SeekBar sb = (SeekBar) v;
            sb.setProgressTintList(ColorStateList.valueOf(p.accent));
            sb.setThumbTintList(ColorStateList.valueOf(0xFFFFFFFF));
            sb.setProgressBackgroundTintList(ColorStateList.valueOf(p.line));
            return;
        }
        if (v instanceof ProgressBar) {
            ProgressBar pb = (ProgressBar) v;
            pb.setIndeterminateTintList(ColorStateList.valueOf(pb.getIndeterminateTintList() != null
                    && pb.getIndeterminateTintList().getDefaultColor() == 0xFFFFFFFF ? 0xFFFFFFFF : p.accent));
            pb.setProgressTintList(ColorStateList.valueOf(p.accent));
            return;
        }
        if (v instanceof Button && rep != null) {
            Role role = bgRes == R.drawable.lu_btn_danger_glass ? Role.DESTRUCTIVE
                    : bgRes == R.drawable.lu_btn_google ? Role.SECONDARY : Role.PRIMARY;
            styleButton((TextView) v, role);
        }
    }

    /** Заливка у формі заокругленого квадрата (кут 30% від меншої сторони) — замість кола-заглушки аватара. */
    public static Drawable squircleFill(int color) {
        return new Drawable() {
            final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            { paint.setColor(color); }
            @Override public void draw(@NonNull Canvas c) {
                Rect b = getBounds();
                float rad = Math.min(b.width(), b.height()) * 0.3f;
                c.drawRoundRect(new RectF(b), rad, rad, paint);
            }
            @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
            @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    /** Заглушка аватара без фото (v3): темний приглушений колір за іменем — різні люди різного відтінку, без яскравого бузку. */
    public static Drawable avatarFill(String name) {
        int h = name == null ? 0 : name.hashCode();
        float[] hsv = {((h & 0x7FFFFFFF) % 360), 0.42f, 0.52f};
        return squircleFill(Color.HSVToColor(hsv));
    }

    /** Коло → заокруглений квадрат (кут 30%); інші форми не чіпаємо. */
    public static void squircle(ShapeableImageView s) {
        ShapeAppearanceModel m = s.getShapeAppearanceModel();
        CornerSize cs = m.getTopLeftCornerSize();
        if (cs instanceof RelativeCornerSize
                && ((RelativeCornerSize) cs).getRelativePercent() >= 0.45f) {
            s.setShapeAppearanceModel(m.toBuilder().setAllCornerSizes(new RelativeCornerSize(0.3f)).build());
        }
    }

    /** Непрозорий сірий / сіро-синій (не білий і не чорний) — «старий» другорядний текст. */
    private static boolean greyish(int c) {
        if (Color.alpha(c) < 0x80) return false;
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        return max - min < 40 && max > 60 && max < 200;
    }

    /** Текст і розмір кнопки за роллю (тло — {@link #button}). Google-кнопка лишає свій темний текст. */
    public static void styleButton(TextView b, Role role) {
        Resources r = b.getResources();
        if (role != Role.SECONDARY) b.setTextColor(buttonText(r, role));
        else b.setTextColor(pal(r).ink);
        b.setTypeface(LuFont.semibold());
        b.setAllCaps(false);
        b.setMinHeight(Math.round(dp(r, H_BUTTON)));
    }

    /** Перемикач — синій увімкнений трек і біла кулька; прапорці й радіо — сині. */
    public static void styleToggle(Resources r, CompoundButton b) {
        Pal p = pal(r);
        int[][] st = {{android.R.attr.state_checked}, {}};
        if (b instanceof SwitchCompat) {
            SwitchCompat s = (SwitchCompat) b;
            s.setThumbTintList(ColorStateList.valueOf(0xFFFFFFFF));
            s.setTrackTintList(new ColorStateList(st, new int[]{p.online, p.dark ? 0xFF39393D : 0xFFE9E9EA}));
        } else if (b instanceof Switch) {
            Switch s = (Switch) b;
            s.setThumbTintList(ColorStateList.valueOf(0xFFFFFFFF));
            s.setTrackTintList(new ColorStateList(st, new int[]{p.online, p.dark ? 0xFF39393D : 0xFFE9E9EA}));
        } else {
            b.setButtonTintList(new ColorStateList(st, new int[]{p.accent, p.hint}));
        }
    }
}
