package com.linkup.linkupmobile.utils.theme;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.content.res.XmlResourceParser;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableContainer;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.util.AttributeSet;
import android.util.DisplayMetrics;
import android.util.SparseArray;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.view.LayoutInflaterCompat;

import com.linkup.linkupmobile.utils.DesignConcept;
import com.linkup.linkupmobile.utils.LuTheme;
import org.xmlpull.v1.XmlPullParser;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Застосування теми з файлу ({@link ThemePack}) до всього застосунку.
 *
 * Ресурси Android скомпільовані, тож тема діє двома шляхами:
 * <ol>
 *   <li><b>Кольори з коду</b> ({@code getColor(R.color.lu_*)}, {@code setBackgroundResource(...)}) — через
 *       {@link ThemedResources}: потрібні lu_* кольори підміняються, у drawable перефарбовуються заливки;</li>
 *   <li><b>Розмітка XML</b> — через фабрику view: одразу після створення елемента перефарбовуємо його текст,
 *       підказку, тло й тонування, якщо вони посилаються на lu_* кольори або мають їхнє значення.</li>
 * </ol>
 * Без активної теми нічого не відбувається — звичайні ресурси як були.
 */
public final class ThemeRuntime {

    private ThemeRuntime() { }

    /** Дружні ключі файлу → кольори застосунку. Будь-який lu_* колір можна задати й напряму. */
    public static final Map<String, String[]> ALIASES = new HashMap<>();

    static {
        ALIASES.put("background", new String[]{"lu_bg_solid", "lu_bg_top"});
        ALIASES.put("surface", new String[]{"lu_card", "lu_glass_item"});
        ALIASES.put("glass", new String[]{"lu_glass", "lu_glass_bar", "lu_header_glass"});
        ALIASES.put("field", new String[]{"lu_glass_field"});
        ALIASES.put("text", new String[]{"lu_text_primary"});
        ALIASES.put("textSecondary", new String[]{"lu_text_secondary", "lu_text_muted"});
        ALIASES.put("hint", new String[]{"lu_text_hint"});
        ALIASES.put("divider", new String[]{"lu_divider"});
        ALIASES.put("edge", new String[]{"lu_card_edge", "lu_glass_edge"});
        ALIASES.put("bubbleIn", new String[]{"lu_bubble_in"});
        ALIASES.put("bubbleInText", new String[]{"lu_bubble_in_text"});
        ALIASES.put("bubbleOut", new String[]{});
        // фонові плями-відблиски (lu_blob_blue / lu_blob_lilac): лише за значенням кольору
        ALIASES.put("glow", new String[]{});
        ALIASES.put("glow2", new String[]{});
        ALIASES.put("accent", new String[]{"lu_accent", "lu_accent_end", "lu_section", "lu_brand_icon"});
        ALIASES.put("success", new String[]{"lu_online", "lu_success", "lu_switch_on"});
        ALIASES.put("error", new String[]{"lu_error"});
        ALIASES.put("tileIcon", new String[]{"lu_tile_icon_bg"});
        ALIASES.put("ink", new String[]{"lu_ink", "lu_tile_ink"});
    }

    static boolean knownKey(String k) {
        return ALIASES.containsKey(k) || k.startsWith("lu_");
    }

    private static final String ACTIVE_FILE = "theme/active.lutheme";
    private static volatile ThemePack active;
    /** Вибрана тема з файлу (null — стандартна). У редизайні active — вона ж, доповнена кольорами редизайну. */
    private static volatile ThemePack picked;
    private static Context app;

    // Стан

    /** З Application.onCreate: підхопити збережену тему. */
    public static void init(Context c) {
        app = c.getApplicationContext();
        picked = null;
        File f = new File(app.getFilesDir(), ACTIVE_FILE);
        if (f.isFile()) {
            try (FileInputStream in = new FileInputStream(f)) {
                picked = ThemePack.parse(ThemePack.read(in));
            } catch (Exception ignored) { }
        }
        active = picked;
        concept(); // і без теми з файлу — інакше концепт на старті не вмикався (світла основа, без своїх кольорів)
    }

    /** Діє тестовий редизайн (лише debug + прихований перемикач): світлу / темну основу не нав'язує. */
    private static volatile boolean concept;

    /** Редизайн: кольори вибраної теми в його палітрі, а без теми — власні (основа за вибором в «Оформленні»). */
    private static void concept() {
        concept = app != null && DesignConcept.enabled(app);
        DesignConcept.use(concept ? picked : null);
        if (concept) active = DesignConcept.pack(
                picked != null ? picked.dark : DesignConcept.wantDark(app), picked);
    }

    /** Діє тестовий редизайн. */
    public static boolean isConcept() { return concept; }

    /** Редизайн увімкнений, а його основа (світла / темна) не та, що у вікна, — треба перечитати. */
    public static boolean conceptStale(Context c) {
        ThemePack t = active;
        return concept && picked == null && t != null && t.dark != LuTheme.isDark(c);
    }

    /** Перечитати тему (файл + концепт) і скинути кеші — відкриті вікна перебудуються при поверненні. */
    public static void reload(Context c) {
        active = null;
        init(c);
        resetCaches();
    }

    @Nullable
    public static ThemePack active() { return active; }

    /** Тема, яку вибрала людина (null — стандартне оформлення). */
    @Nullable
    public static ThemePack picked() { return picked; }

    public static boolean isActive() { return active != null; }

    /** Зберегти тему як активну (null — повернутися до стандартної). Після цього застосунок перезапускається. */
    /** Версія теми: зростає з кожною зміною — вікна, створені зі старою, перестворюються (див. LuActivity). */
    private static int generation;

    public static int generation() { return generation; }

    /** Скинути все, що пам'ятає попередню тему (обгортки ресурсів — ще й ключі кешів AppCompat). */
    private static void resetCaches() {
        synchronized (FILL) { mapsFor = -1; FILL.clear(); TEXT.clear(); }
        synchronized (WRAPPED) { WRAPPED.clear(); }
        generation++;
    }

    public static void setActive(Context c, @Nullable ThemePack t) throws Exception {
        File f = new File(c.getApplicationContext().getFilesDir(), ACTIVE_FILE);
        if (t == null) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
            picked = active = null;
            concept();
            resetCaches();
            return;
        }
        File dir = f.getParentFile();
        if (dir != null && !dir.isDirectory() && !dir.mkdirs()) throw new IllegalStateException("no dir");
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(t.toJson().getBytes(StandardCharsets.UTF_8));
        }
        picked = active = t;
        concept();
        resetCaches();
    }

    /** Колір теми для ключа (дружнього чи lu_*) або null. */
    @Nullable
    public static Integer value(String key) {
        ThemePack t = active;
        return t == null ? null : t.colors.get(key);
    }

    /** Акцент теми або null. */
    @Nullable
    public static Integer accent() { return value("accent"); }

    /** Тема задає світлу / темну основу (null — без теми). */
    @Nullable
    public static Boolean forcedDark() {
        ThemePack t = picked; // без теми світла / темна — за вибором в «Оформленні»
        return t == null ? null : t.dark;
    }

    // Кольори за іменем ресурсу

    private static final SparseArray<String> NAMES = new SparseArray<>();

    @Nullable
    private static String luName(Resources r, int id) {
        synchronized (NAMES) {
            String n = NAMES.get(id);
            if (n != null) return n.isEmpty() ? null : n;
            String name = "";
            try {
                if ("color".equals(r.getResourceTypeName(id)) && r.getResourcePackageName(id).equals(app != null ? app.getPackageName() : "")) {
                    String e = r.getResourceEntryName(id);
                    if (e.startsWith("lu_")) name = e;
                }
            } catch (Exception ignored) { }
            NAMES.put(id, name);
            return name.isEmpty() ? null : name;
        }
    }

    /** Колір теми для lu_* ресурсу; original — його звичайне значення (для похідних кольорів із прозорістю). */
    @Nullable
    static Integer themed(String name, int original) {
        ThemePack t = active;
        if (t == null) return null;
        Integer v = t.colors.get(name);
        if (v != null) return v;
        for (Map.Entry<String, String[]> e : ALIASES.entrySet()) {
            for (String n : e.getValue()) {
                if (n.equals(name)) {
                    Integer a = t.colors.get(e.getKey());
                    if (a != null) return name.startsWith("lu_glass") && Color.alpha(a) == 255 ? withAlpha(a, Color.alpha(original)) : a;
                }
            }
        }
        // похідні: напівпрозорі «скляні» білі (lu_g_*, lu_e_*) — колір поверхні з тією ж прозорістю,
        // підкладки lu_ov_* — колір фону з тією ж прозорістю
        Integer surface = t.colors.get("surface"), bg = t.colors.get("background");
        if ((name.startsWith("lu_g_") || name.startsWith("lu_e_")) && surface != null && isWhitish(original)) {
            return withAlpha(surface, Color.alpha(original));
        }
        if (name.startsWith("lu_ov_") && bg != null) return withAlpha(bg, Color.alpha(original));
        return null;
    }

    private static boolean isWhitish(int c) {
        return Color.red(c) > 200 && Color.green(c) > 200 && Color.blue(c) > 200;
    }

    static int withAlpha(int c, int a) { return (c & 0x00FFFFFF) | (a << 24); }

    /**
     * Фільтр для векторів, пофарбованих ?attr/luAccent* (накладка Slate): кожен канал лінійно,
     * так що Slate → акцент теми, а білий лишається білим — тож і всі світлі відтінки акценту
     * (змішані з білим) стають точними відтінками нового. null — тема без власного акценту.
     */
    @Nullable
    public static ColorFilter accentVectorFilter() {
        Integer acc = accent();
        if (acc == null || concept && picked == null) return null; // у редизайні без теми накладка вже своя, не Slate
        int[] s = {0x47, 0x55, 0x69};
        int[] t = {Color.red(acc), Color.green(acc), Color.blue(acc)};
        float[] m = new float[20];
        for (int i = 0; i < 3; i++) {
            float a = (255f - t[i]) / (255f - s[i]);
            m[i * 5 + i] = a;
            m[i * 5 + 4] = 255f * (1f - a);
        }
        m[18] = 1f;
        return new ColorMatrixColorFilter(m);
    }

    private static final Map<Integer, Boolean> ACCENT_VECTORS = new HashMap<>();

    /** Чи вектор (XML) фарбується лише атрибутами luAccent* — і, можливо, білим або прозорим. */
    static boolean accentOnlyVector(Resources r, int id) {
        synchronized (ACCENT_VECTORS) {
            Boolean cached = ACCENT_VECTORS.get(id);
            if (cached != null) return cached;
        }
        boolean accentSeen = false, other = false;
        try {
            if (!"drawable".equals(r.getResourceTypeName(id))) return false;
            XmlResourceParser x = r.getXml(id);
            try {
                int ev;
                boolean root = true;
                while ((ev = x.next()) != XmlPullParser.END_DOCUMENT && !other) {
                    if (ev != XmlPullParser.START_TAG) continue;
                    if (root) { root = false; if (!"vector".equals(x.getName())) { other = true; break; } }
                    for (int i = 0; i < x.getAttributeCount(); i++) {
                        String n = x.getAttributeName(i);
                        if (!"fillColor".equals(n) && !"strokeColor".equals(n)) continue;
                        String val = x.getAttributeValue(i);
                        if (val == null) continue;
                        if (val.startsWith("?")) {
                            String an = r.getResourceEntryName(Integer.parseInt(val.substring(1)));
                            if (an.startsWith("luAccent")) accentSeen = true; else other = true;
                        } else if (val.startsWith("#")) {
                            int c = Color.parseColor(val);
                            if (Color.alpha(c) != 0 && (c & 0x00FFFFFF) != 0x00FFFFFF) other = true;
                        } else {
                            other = true; // @color/… та інше — не чіпаємо
                        }
                    }
                }
            } finally { x.close(); }
        } catch (Throwable e) {
            other = true;
        }
        boolean res = accentSeen && !other;
        synchronized (ACCENT_VECTORS) { ACCENT_VECTORS.put(id, res); }
        return res;
    }

    /** Колір, змішаний з білим на частку t (0 — без змін, 1 — білий). */
    static int toWhite(int c, float t) {
        int r = Math.round(Color.red(c) + (255 - Color.red(c)) * t);
        int g = Math.round(Color.green(c) + (255 - Color.green(c)) * t);
        int b = Math.round(Color.blue(c) + (255 - Color.blue(c)) * t);
        return Color.rgb(r, g, b);
    }

    // Перефарбування за значенням

    /** Звичайний RGB токена → колір теми (окремо для заливок і для тексту). */
    private static final Map<Integer, Integer> FILL = new HashMap<>(), TEXT = new HashMap<>();
    private static int mapsFor = -1;

    private static final String[] TEXT_TOKENS = {"lu_text_primary", "lu_text_secondary", "lu_text_muted", "lu_text_hint", "lu_bubble_in_text"};
    private static final String[] FILL_ORDER = {
            // порядок важливий: при однаковому значенні (білий) перемагає останній — поверхня, а не фон
            "lu_bg_top", "lu_bg_solid", "lu_glass_field", "lu_divider", "lu_bubble_in", "lu_tile_icon_bg",
            "lu_tile_sky", "lu_tile_mint", "lu_tile_peach", "lu_tile_lilac", "lu_accent", "lu_section", "lu_brand_icon",
            "lu_online", "lu_success", "lu_switch_on", "lu_error", "lu_glass", "lu_glass_bar", "lu_header_glass",
            "lu_g_ff", "lu_glass_item", "lu_card",
    };

    private static void ensureMaps(Context c) {
        Resources base = c.getResources(); // конфігурація вікна (день / ніч), але значення — звичайні (original)
        int ui = base.getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        synchronized (FILL) {
            if (mapsFor == ui) return;
            FILL.clear();
            TEXT.clear();
            for (String n : FILL_ORDER) put(c, base, n, FILL);
            for (String n : TEXT_TOKENS) put(c, base, n, TEXT);
            // акцент із накладки теми (?attr/luAccent) → акцент файлу
            Integer acc = accent();
            if (acc != null) {
                // з темою активна накладка LuAccent.Slate: її літерали (і відтінки) → відтінки акценту файлу
                int end = LuTheme.accentEnd(c);
                int[][] slate = {
                        {0x475569, acc}, {0x55647E, end},
                        {0x596678, toWhite(acc, 0.10f)}, {0x6C7787, toWhite(acc, 0.20f)},
                        {0x87909E, toWhite(acc, 0.35f)}, {0xACB2BC, toWhite(acc, 0.55f)},
                        {0xCBCFD5, toWhite(acc, 0.72f)},
                };
                for (int[] s : slate) { FILL.put(s[0], s[1]); TEXT.put(s[0], s[1]); }
            }
            Integer g1 = value("glow"), g2 = value("glow2");
            if (g1 != null) FILL.put(0x9AA8F6, g1);
            if (g2 != null) FILL.put(0xC3B6F2, g2);
            mapsFor = ui;
        }
    }

    private static void put(Context c, Resources base, String name, Map<Integer, Integer> into) {
        int id = base.getIdentifier(name, "color", c.getPackageName());
        if (id == 0) return;
        int orig;
        try {
            orig = base instanceof ThemedResources ? ((ThemedResources) base).original(id) : base.getColor(id, null);
        } catch (Exception e) { return; }
        // у темній основі «текст чужої бульбашки» — чисто білий, а білим пишуть і на акценті та на фото: його не чіпаємо
        if (into == TEXT && (orig & 0x00FFFFFF) == 0x00FFFFFF) return;
        Integer th = themed(name, orig);
        if (th != null) into.put(orig & 0x00FFFFFF, th);
    }

    /** Колір після теми (null — не наш колір). Прозорість зберігається пропорційно. */
    @Nullable
    private static Integer remap(Map<Integer, Integer> map, int color) {
        Integer th = map.get(color & 0x00FFFFFF);
        if (th == null) return null;
        int a = Math.round(Color.alpha(color) * (Color.alpha(th) / 255f));
        return withAlpha(th, a);
    }

    /** Перефарбувати заливки drawable (форми, кольори, шари). Drawable має бути вже mutate(). */
    static void remapDrawable(Context c, @Nullable Drawable d, int depth) {
        if (d == null || depth > 6 || active == null) return;
        ensureMaps(c);
        if (d instanceof GradientDrawable) {
            GradientDrawable g = (GradientDrawable) d;
            int[] cols = g.getColors();
            if (cols != null && cols.length > 1) {
                boolean ch = false;
                for (int i = 0; i < cols.length; i++) {
                    Integer r = remap(FILL, cols[i]);
                    if (r != null) { cols[i] = r; ch = true; }
                }
                if (ch) g.setColors(cols);
            } else {
                ColorStateList csl = g.getColor();
                if (csl != null) {
                    Integer r = remap(FILL, csl.getDefaultColor());
                    if (r != null) g.setColor(r);
                }
            }
        } else if (d instanceof ColorDrawable) {
            Integer r = remap(FILL, ((ColorDrawable) d).getColor());
            if (r != null) ((ColorDrawable) d).setColor(r);
        } else if (d instanceof LayerDrawable) {
            LayerDrawable l = (LayerDrawable) d;
            for (int i = 0; i < l.getNumberOfLayers(); i++) remapDrawable(c, l.getDrawable(i), depth + 1);
        } else if (d instanceof InsetDrawable) {
            remapDrawable(c, ((InsetDrawable) d).getDrawable(), depth + 1);
        } else if (d instanceof DrawableContainer) {
            Drawable.ConstantState cs = d.getConstantState();
            if (cs instanceof DrawableContainer.DrawableContainerState) {
                Drawable[] ch = ((DrawableContainer.DrawableContainerState) cs).getChildren();
                if (ch != null) for (Drawable x : ch) remapDrawable(c, x, depth + 1);
            }
            remapDrawable(c, d.getCurrent() != d ? d.getCurrent() : null, depth + 1);
        }
    }

    // Ресурси з підміною

    private static final Map<Resources, ThemedResources> WRAPPED = new WeakHashMap<>();

    /** Для Activity.getResources(): без теми — ті самі ресурси. */
    public static Resources resources(Resources base) {
        if (active == null || base instanceof ThemedResources) return base;
        synchronized (WRAPPED) {
            ThemedResources w = WRAPPED.get(base);
            if (w == null || !w.getConfiguration().equals(base.getConfiguration())) {
                w = new ThemedResources(base);
                WRAPPED.put(base, w);
            }
            return w;
        }
    }

    /** Ресурси, що віддають кольори теми й перефарбовані drawable. */
    @SuppressWarnings("deprecation")
    public static final class ThemedResources extends Resources {

        @Nullable private Resources base; // null лише всередині конструктора super

        ThemedResources(Resources base) {
            super(base.getAssets(), base.getDisplayMetrics(), base.getConfiguration());
            this.base = base;
        }

        /**
         * AppCompat (день / ніч у вікні, що саме обробляє uiMode) оновлює конфігурацію ресурсів вікна —
         * тобто цієї обгортки. Передаємо й базовим, інакше наступний getResources() побачить розбіжність,
         * створить нову обгортку зі старою конфігурацією, і AppCompat піде по колу.
         */
        @SuppressWarnings("deprecation")
        @Override
        public void updateConfiguration(Configuration config, DisplayMetrics metrics) {
            super.updateConfiguration(config, metrics);
            Resources b = base;
            if (b != null && config != null && !config.equals(b.getConfiguration())) b.updateConfiguration(config, metrics);
        }

        @Override
        public int getColor(int id, @Nullable Theme theme) throws NotFoundException {
            int orig = super.getColor(id, theme);
            String n = luName(this, id);
            if (n == null) return orig;
            Integer th = themed(n, orig);
            return th != null ? th : orig;
        }

        @Override
        public int getColor(int id) throws NotFoundException { return getColor(id, null); }

        /** Звичайне (без теми) значення кольору. */
        int original(int id) { return super.getColor(id, null); }

        @NonNull
        @Override
        public ColorStateList getColorStateList(int id, @Nullable Theme theme) throws NotFoundException {
            String n = luName(this, id);
            if (n != null) {
                ColorStateList orig = super.getColorStateList(id, theme);
                Integer th = themed(n, orig.getDefaultColor());
                if (th != null) return ColorStateList.valueOf(th);
                return orig;
            }
            return super.getColorStateList(id, theme);
        }

        @NonNull
        @Override
        public ColorStateList getColorStateList(int id) throws NotFoundException { return getColorStateList(id, null); }

        @Override
        public Drawable getDrawable(int id, @Nullable Theme theme) throws NotFoundException {
            if (concept) { // тестовий редизайн: фони старого дизайну (скло, градієнти, хвостики) → нові
                Drawable c = DesignConcept.replaceDrawable(this, id);
                if (c != null) return c;
            }
            Drawable d = super.getDrawable(id, theme);
            if (d != null && app != null) {
                d = d.mutate();
                remapDrawable(app, d, 0);
            }
            return d;
        }
    }

    // Вікна й розмітка

    private static final String ANDROID = "http://schemas.android.com/apk/res/android";
    private static final String APP = "http://schemas.android.com/apk/res-auto";

    /** До super.onCreate(): фабрика view, що перефарбовує елементи з XML. */
    public static void installFactory(AppCompatActivity a) {
        if (active == null) return;
        LayoutInflater inf = a.getLayoutInflater();
        if (inf.getFactory2() != null) return;
        LayoutInflaterCompat.setFactory2(inf, new LayoutInflater.Factory2() {
            @Override
            public View onCreateView(@Nullable View parent, @NonNull String name, @NonNull Context context, @NonNull AttributeSet attrs) {
                View v = a.getDelegate().createView(parent, name, context, attrs);
                if (v == null) v = createPlain(context, name, attrs); // не AppCompat-віджет: створюємо самі, щоб перефарбувати
                if (v != null) {
                    try { styleInflated(context, v, attrs); } catch (Throwable ignored) { }
                    if (concept) {
                        try { DesignConcept.styleInflated(context, v, attrs); } catch (Throwable ignored) { }
                    }
                }
                return v;
            }

            @Override
            public View onCreateView(@NonNull String name, @NonNull Context context, @NonNull AttributeSet attrs) {
                return onCreateView(null, name, context, attrs);
            }
        });
    }

    private static final String[] PREFIXES = {"android.widget.", "android.view.", "android.webkit."};

    /** Як LayoutInflater: «LinearLayout» → android.widget.LinearLayout тощо; null — нехай створить сам інфлейтер. */
    @Nullable
    private static View createPlain(Context context, String name, AttributeSet attrs) {
        if ("fragment".equals(name) || "include".equals(name) || "merge".equals(name) || "blink".equals(name)) return null;
        LayoutInflater inf = LayoutInflater.from(context);
        if (name.indexOf('.') >= 0) {
            try { return inf.createView(name, null, attrs); } catch (Throwable t) { return null; }
        }
        for (String p : PREFIXES) {
            try {
                View v = inf.createView(name, p, attrs);
                if (v != null) return v;
            } catch (Throwable ignored) { }
        }
        return null;
    }

    /** Після super.onCreate(): фон вікна кольору теми. */
    public static void onCreated(Activity a) {
        Integer bg = value("background");
        if (bg != null) a.getWindow().setBackgroundDrawable(new ColorDrawable(bg));
    }

    private static void styleInflated(Context c, View v, AttributeSet attrs) {
        Resources r = c.getResources();
        // текст і підказка: за посиланням на lu_* або за значенням токена
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            Integer tc = attrColor(c, r, attrs, ANDROID, "textColor");
            if (tc != null) t.setTextColor(tc);
            else {
                ensureMaps(c);
                Integer m = remap(TEXT, t.getCurrentTextColor());
                if (m != null) t.setTextColor(m);
            }
            Integer hc = attrColor(c, r, attrs, ANDROID, "textColorHint");
            if (hc != null) t.setHintTextColor(hc);
            else if (t.getHintTextColors() != null) {
                Integer m = remap(TEXT, t.getHintTextColors().getDefaultColor());
                if (m != null) t.setHintTextColor(m);
            }
        }
        // тло: перефарбовуємо заливки
        Drawable bg = v.getBackground();
        if (bg != null) {
            Drawable m = bg.mutate();
            remapDrawable(c, m, 0);
            if (m != bg) v.setBackground(m);
        }
        Integer bt = attrColor(c, r, attrs, ANDROID, "backgroundTint");
        if (bt == null) bt = attrColor(c, r, attrs, APP, "backgroundTint");
        if (bt != null) v.setBackgroundTintList(ColorStateList.valueOf(bt));
        // тонування іконок
        if (v instanceof ImageView) {
            // android:src з XML іде через TypedArray повз getDrawable — перефарбовуємо форми тут
            Drawable src = ((ImageView) v).getDrawable();
            if (src instanceof GradientDrawable || src instanceof LayerDrawable || src instanceof ColorDrawable) {
                Drawable m = src.mutate();
                remapDrawable(c, m, 0);
                if (m != src) ((ImageView) v).setImageDrawable(m);
            }
            // вектор, пофарбований лише ?attr/luAccent* (плюс білий / прозорий) — фільтр під акцент теми
            int srcId = attrs.getAttributeResourceValue(ANDROID, "src", 0);
            if (srcId == 0) srcId = attrs.getAttributeResourceValue(APP, "srcCompat", 0);
            if (srcId != 0 && accent() != null && accentOnlyVector(r, srcId)) {
                ColorFilter f = accentVectorFilter();
                if (f != null) ((ImageView) v).setColorFilter(f);
            }
            Integer tint = attrColor(c, r, attrs, APP, "tint");
            if (tint == null) tint = attrColor(c, r, attrs, ANDROID, "tint");
            if (tint != null) ((ImageView) v).setImageTintList(ColorStateList.valueOf(tint));
        }
        if (v instanceof CardView) {
            Integer cb = attrColor(c, r, attrs, APP, "cardBackgroundColor");
            if (cb != null) ((CardView) v).setCardBackgroundColor(cb);
        }
    }

    /** Колір атрибута, якщо він посилається на lu_* колір (тоді вже з темою), інакше null. */
    @Nullable
    private static Integer attrColor(Context c, Resources r, AttributeSet attrs, String ns, String attr) {
        String raw = attrs.getAttributeValue(ns, attr);
        if (raw != null && raw.startsWith("?") && accent() != null) {
            // ?attr/luAccent* — колір накладки (Slate) → відповідний відтінок акценту теми
            try {
                int attrId = Integer.parseInt(raw.substring(1));
                if (!r.getResourceEntryName(attrId).startsWith("luAccent")) return null;
                TypedValue tv = new TypedValue();
                if (!c.getTheme().resolveAttribute(attrId, tv, true)) return null;
                if (tv.type < TypedValue.TYPE_FIRST_COLOR_INT || tv.type > TypedValue.TYPE_LAST_COLOR_INT) return null;
                ensureMaps(c);
                return remap(FILL, tv.data);
            } catch (Throwable e) {
                return null;
            }
        }
        int id = attrs.getAttributeResourceValue(ns, attr, 0);
        if (id == 0) return null;
        String n = luName(r, id);
        if (n == null) return null;
        try {
            int orig = r.getColor(id, null);
            Integer th = themed(n, orig);
            return th != null ? th : null;
        } catch (Exception e) {
            return null;
        }
    }
}
