package com.linkup.linkupmobile.utils;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.View;
import android.widget.ImageView;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.theme.ThemePack;
import com.linkup.linkupmobile.utils.theme.ThemeRuntime;

import java.io.File;
import java.util.WeakHashMap;

/**
 * Оформлення (як ThemeManager на десктопі): світла / темна / системна тема, акцентний колір,
 * фон чату (аврора, однотонний колір або власні шпалери) і розмиття фону.
 * Акцент застосовується накладкою теми LuAccent.* до кожного вікна ще до розмітки.
 */
public final class LuTheme {

    public static final String MODE_LIGHT = "light", MODE_DARK = "dark", MODE_SYSTEM = "system";
    public static final String BG_AURORA = "aurora", BG_CUSTOM = "custom";

    /** Палітра — як PALETTE у ThemesController (перший — фірмовий LinkUp). */
    public static final String[] ACCENT_NAMES = {"LinkUp", "Blurple", "Lilac", "Cyan", "Emerald", "Green", "Amber",
            "Orange", "Rose", "Magenta", "Purple", "Violet", "Slate"};
    public static final int[] ACCENT_COLORS = {0xFF007AFF, 0xFF5865F2, 0xFF7A5CFF, 0xFF06B6D4, 0xFF10B981, 0xFF2ECC71,
            0xFFF5A623, 0xFFFF5E3A, 0xFFE11D48, 0xFFC13584, 0xFF9C27B0, 0xFF8B5CF6, 0xFF475569};

    /** Однотонні фони чату (PREDEFINED_BGS на десктопі). */
    public static final String[] SOLID_BGS = {"#18191C", "#000000", "#F1F2F6", "#2C3E50", "#1E272E"};

    private static final String FILE = "lu_theme";

    private LuTheme() { }

    private static SharedPreferences p(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    // ── Режим ──

    public static String mode(Context c) { return p(c).getString("mode", MODE_SYSTEM); } // нічого не вибрано — як у системі (і вхід теж)

    public static void setMode(Context c, String mode) {
        p(c).edit().putString("mode", mode).apply();
        applyNightMode(c);
    }

    public static void applyNightMode(Context c) {
        Boolean forced = ThemeRuntime.forcedDark();
        if (forced != null) { // тема з файлу має свою основу — світлу або темну
            AppCompatDelegate.setDefaultNightMode(forced ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO);
            return;
        }
        String m = mode(c);
        AppCompatDelegate.setDefaultNightMode(MODE_DARK.equals(m) ? AppCompatDelegate.MODE_NIGHT_YES
                : MODE_SYSTEM.equals(m) ? AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM : AppCompatDelegate.MODE_NIGHT_NO);
    }

    public static boolean isDark(Context c) {
        int ui = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return ui == Configuration.UI_MODE_NIGHT_YES;
    }

    // ── Акцент ──

    public static int accentIndex(Context c) {
        // тема з файлу зі своїм акцентом: нейтральна накладка (Slate), а самі кольори підміняє ThemeRuntime
        // тестовий редизайн: справжній системний синій (накладка LinkUp = #007AFF) — діалоги, перемикачі, курсор
        if (ThemeRuntime.isConcept() && ThemeRuntime.picked() == null) return 2; // v3: фіолетова накладка #6C5CE7
        if (ThemeRuntime.accent() != null) return ACCENT_COLORS.length - 1;
        int i = p(c).getInt("accent", 0);
        return i >= 0 && i < ACCENT_COLORS.length ? i : 0;
    }

    public static void setAccent(Context c, int index) { p(c).edit().putInt("accent", index).apply(); }

    public static int accent(Context c) {
        Integer t = ThemeRuntime.accent();
        return t != null ? t : ACCENT_COLORS[accentIndex(c)];
    }

    /** Той самий колір з прозорістю (0..255). */
    public static int accent(Context c, int alpha) { return (accent(c) & 0x00FFFFFF) | (alpha << 24); }

    public static int accentEnd(Context c) {
        // тестовий редизайн: без двоколірних градієнтів — суцільний синій
        if (ThemeRuntime.isConcept()) return accent(c);
        float[] hsv = new float[3];
        Color.colorToHSV(accent(c), hsv);
        hsv[1] = Math.max(0f, hsv[1] * 0.85f);
        hsv[2] = Math.min(1f, hsv[2] * 1.08f + 0.04f);
        return Color.HSVToColor(hsv);
    }

    private static final int[] ACCENT_STYLES = {
            R.style.LuAccent_LinkUp, R.style.LuAccent_Blurple,
            R.style.LuAccent_Blue, R.style.LuAccent_Cyan,
            R.style.LuAccent_Emerald, R.style.LuAccent_Green,
            R.style.LuAccent_Amber, R.style.LuAccent_Orange,
            R.style.LuAccent_Rose, R.style.LuAccent_Magenta,
            R.style.LuAccent_Purple, R.style.LuAccent_Violet,
            R.style.LuAccent_Slate};

    private static int accentStyle(Context c) { return ACCENT_STYLES[accentIndex(c)]; }

    /** Вікна, створені зі старим акцентом, перестворюються, щойно на них повернутись. */
    private static final WeakHashMap<Activity, Integer> CREATED_WITH = new WeakHashMap<>();

    // ── Фон чату ──

    public static String chatBg(Context c) { return p(c).getString("chat_bg", BG_AURORA); }

    public static void setChatBg(Context c, String v) { p(c).edit().putString("chat_bg", v).apply(); }

    public static int blur(Context c) { return p(c).getInt("blur", 0); }

    public static void setBlur(Context c, int v) { p(c).edit().putInt("blur", v).apply(); }

    public static File wallpaperFile(Context c) { return new File(c.getFilesDir(), "chat_wallpaper.jpg"); }

    /**
     * Фон чату у view_lu_background: градієнт із дудлами, однотонний колір або власні шпалери з розмиттям.
     * root — будь-який батьківський view, що містить luBackground.
     */
    public static void applyChatBackground(View root) {
        if (root == null) return;
        Context c = root.getContext();
        View bg = root.findViewById(R.id.luBackground);
        ImageView wp = root.findViewById(R.id.luWallpaper);
        if (bg == null) return;
        String v = chatBg(c);
        if (BG_CUSTOM.equals(v) && wallpaperFile(c).exists()) { // власне фото — понад усе, і понад шпалери теми
            if (wp != null) {
                wp.setVisibility(View.VISIBLE);
                wp.setBackground(null);
                wp.setForeground(null);
                wp.setImageBitmap(wallpaperBitmap(c));
            }
            AppPrefs.applyDoodles(root);
            View d = root.findViewById(R.id.luDoodles);
            if (d != null) d.setVisibility(View.INVISIBLE);
            return;
        }
        if (applyThemeWallpaper(root, true)) return; // шпалери з файлу теми
        if (wp != null) wp.setVisibility(View.GONE);
        if (v.startsWith("#")) {
            try { bg.setBackground(new ColorDrawable(Color.parseColor(v))); } catch (Exception ignored) { }
        } else {
            bg.setBackgroundResource(R.drawable.lu_bg_app);
        }
        AppPrefs.applyDoodles(root);
    }

    // ── Шпалери з файлу теми (ThemePack.wallpaper) ──

    /** Шпалери активної теми або null. */
    public static ThemePack.Wallpaper themeWallpaper() {
        ThemePack t = ThemeRuntime.active();
        return t != null ? t.wallpaper : null;
    }

    /**
     * Шпалери теми у view_lu_background (root містить luWallpaper): на весь екран або плиткою,
     * з розмиттям і притлумленням кольором тла теми. false — у теми шпалер немає (або не вдалось декодувати).
     */
    public static boolean applyThemeWallpaper(View root, boolean chat) {
        if (root == null) return false;
        ThemePack.Wallpaper w = themeWallpaper();
        ImageView wp = root.findViewById(R.id.luWallpaper);
        if (w == null || wp == null) return false;
        Context c = root.getContext();
        Bitmap b = themeWallpaperBitmap(c, w);
        if (b == null) return false;
        if (w.tile()) {
            BitmapDrawable d = new BitmapDrawable(c.getResources(), b);
            d.setTileModeXY(Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            wp.setImageDrawable(null);
            wp.setBackground(d);
        } else {
            wp.setBackground(null);
            wp.setImageBitmap(b);
        }
        int bgc = c.getColor(R.color.lu_bg_solid) & 0x00FFFFFF;
        float dim = chat || w.screenDim < 0 ? w.dim : w.screenDim;
        wp.setForeground(dim > 0 ? new ColorDrawable(Math.round(dim * 255) << 24 | bgc) : null);
        wp.setVisibility(View.VISIBLE);
        View d = root.findViewById(R.id.luDoodles);
        if (d != null) d.setVisibility(View.INVISIBLE);
        return true;
    }

    private static Bitmap cachedThemeWp;
    private static Object cachedThemeWpKey;

    /** Декодована картинка шпалер теми (під екран або під розмір плитки), з кешем. */
    public static synchronized Bitmap themeWallpaperBitmap(Context c, ThemePack.Wallpaper w) {
        if (w == cachedThemeWpKey && cachedThemeWp != null && !cachedThemeWp.isRecycled()) return cachedThemeWp;
        try {
            DisplayMetrics dm = c.getResources().getDisplayMetrics();
            int target = w.tile() ? Math.round(w.tileDp * dm.density) : Math.max(dm.widthPixels, dm.heightPixels);
            if (!w.tile() && Perf.isLowEnd(c)) target = target * 2 / 3;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(w.image, 0, w.image.length, o);
            int big = w.tile() ? o.outWidth : Math.max(o.outWidth, o.outHeight);
            int sample = 1;
            while (big / (sample * 2) >= Math.max(1, target)) sample *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            Bitmap b = BitmapFactory.decodeByteArray(w.image, 0, w.image.length, o);
            if (b == null) return null;
            if (w.tile() && b.getWidth() != target && target > 0) { // плитка рівно потрібної ширини: шейдер малює в пікселях як є
                int th = Math.max(1, Math.round(b.getHeight() * (target / (float) b.getWidth())));
                Bitmap s = Bitmap.createScaledBitmap(b, target, th, true);
                if (s != b) b.recycle();
                b = s;
            }
            if (w.blur > 0) {
                Bitmap bl = blurred(b, w.blur);
                if (w.tile()) { // плитку повертаємо до її розміру, інакше візерунок стане вчетверо дрібнішим
                    Bitmap s = Bitmap.createScaledBitmap(bl, b.getWidth(), b.getHeight(), true);
                    if (s != bl) bl.recycle();
                    bl = s;
                }
                b.recycle();
                b = bl;
            }
            cachedThemeWp = b;
            cachedThemeWpKey = w;
            return b;
        } catch (Throwable t) { // OOM / битий файл — просто без шпалер
            return null;
        }
    }

    private static Bitmap cachedWp;
    private static String cachedKey;

    /**
     * Шпалери під розмір екрана (на слабких — ще менше) з розмиттям; результат кешується,
     * тож відкриття чату не декодує файл щоразу.
     */
    public static synchronized Bitmap wallpaperBitmap(Context c) {
        File f = wallpaperFile(c);
        int r = blur(c);
        String key = f.lastModified() + ":" + f.length() + ":" + r;
        if (key.equals(cachedKey) && cachedWp != null && !cachedWp.isRecycled()) return cachedWp;
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        int max = Math.max(dm.widthPixels, dm.heightPixels);
        if (Perf.isLowEnd(c)) max = max * 2 / 3;
        Bitmap b = Perf.decode(f.getAbsolutePath(), Math.max(480, max));
        if (b != null && r > 0) b = blurred(b, r);
        cachedWp = b;
        cachedKey = key;
        return b;
    }

    /** Швидке розмиття: зменшуємо в 4 рази й розмиваємо коробковим фільтром (ImageView сам розтягне). */
    public static Bitmap blurred(Bitmap src, int radius) {
        int w = Math.max(1, src.getWidth() / 4), h = Math.max(1, src.getHeight() / 4);
        Bitmap small = Bitmap.createScaledBitmap(src, w, h, true);
        int r = Math.max(1, radius / 4 + 1);
        int[] px = new int[w * h];
        small.getPixels(px, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < 3; pass++) {
            px = boxH(px, w, h, r);
            px = boxV(px, w, h, r);
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(px, 0, w, 0, 0, w, h);
        if (small != src) small.recycle();
        return out;
    }

    private static int[] boxH(int[] in, int w, int h, int r) {
        int[] out = new int[in.length];
        for (int y = 0; y < h; y++) {
            int rs = 0, gs = 0, bs = 0, n = 0;
            for (int x = -r; x <= r; x++) {
                int c = in[y * w + Math.max(0, Math.min(w - 1, x))];
                rs += (c >> 16) & 255; gs += (c >> 8) & 255; bs += c & 255; n++;
            }
            for (int x = 0; x < w; x++) {
                out[y * w + x] = 0xFF000000 | ((rs / n) << 16) | ((gs / n) << 8) | (bs / n);
                int a = in[y * w + Math.max(0, x - r)], b = in[y * w + Math.min(w - 1, x + r + 1)];
                rs += ((b >> 16) & 255) - ((a >> 16) & 255);
                gs += ((b >> 8) & 255) - ((a >> 8) & 255);
                bs += (b & 255) - (a & 255);
            }
        }
        return out;
    }

    private static int[] boxV(int[] in, int w, int h, int r) {
        int[] out = new int[in.length];
        for (int x = 0; x < w; x++) {
            int rs = 0, gs = 0, bs = 0, n = 0;
            for (int y = -r; y <= r; y++) {
                int c = in[Math.max(0, Math.min(h - 1, y)) * w + x];
                rs += (c >> 16) & 255; gs += (c >> 8) & 255; bs += c & 255; n++;
            }
            for (int y = 0; y < h; y++) {
                out[y * w + x] = 0xFF000000 | ((rs / n) << 16) | ((gs / n) << 8) | (bs / n);
                int a = in[Math.max(0, y - r) * w + x], b = in[Math.min(h - 1, y + r + 1) * w + x];
                rs += ((b >> 16) & 255) - ((a >> 16) & 255);
                gs += ((b >> 8) & 255) - ((a >> 8) & 255);
                bs += (b & 255) - (a & 255);
            }
        }
        return out;
    }

    // ── Підключення до застосунку ──

    /** Викликається з Application.onCreate: режим теми + накладка акценту для кожного вікна. */
    public static void install(Application app) {
        applyNightMode(app);
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityPreCreated(@NonNull Activity a, Bundle b) {
                applyAccent(a);
            }

            @Override
            public void onActivityCreated(@NonNull Activity a, Bundle b) {
                if (Build.VERSION.SDK_INT < 29) applyAccent(a);
            }

            @Override public void onActivityStarted(@NonNull Activity a) { }
            @Override
            public void onActivityResumed(@NonNull Activity a) {
                Integer was = CREATED_WITH.get(a);
                if (was != null && was != accentIndex(a)) a.recreate();
            }
            @Override public void onActivityPaused(@NonNull Activity a) { }
            @Override public void onActivityStopped(@NonNull Activity a) { }
            @Override public void onActivitySaveInstanceState(@NonNull Activity a, @NonNull Bundle b) { }
            @Override public void onActivityDestroyed(@NonNull Activity a) { }
        });
    }

    private static void applyAccent(Activity a) {
        CREATED_WITH.put(a, accentIndex(a));
        int style = accentStyle(a);
        if (style != 0) a.getTheme().applyStyle(style, true);
    }
}
