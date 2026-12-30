package com.linkup.linkupmobile.utils.theme;

import android.content.Context;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Тема LinkUp у файлі (як .attheme у Telegram): {@code *.lutheme} — звичайний JSON.
 *
 * <pre>
 * {
 *   "lutheme": 1,
 *   "name": "Кераміка", "author": "LinkUp",
 *   "base": "light",                       // light | dark — від чого відштовхуються невказані кольори
 *   "colors": {                            // дружні ключі (див. {@link ThemeRuntime#ALIASES}) або напряму lu_*
 *     "background": "#E9E4DD", "surface": "#F1EDE7", "text": "#2A2520", "accent": "#7D6B5B", ...
 *   },
 *   "depth": {                             // необов'язково: «м'який 3D» (нейроморфізм)
 *     "style": "soft", "elevation": 9, "shadow": "#AA8C7B6B", "highlight": "#FFFFFF", "highlightAlpha": 0.85,
 *     "inset": 0.12
 *   },
 *   "wallpaper": {                         // необов'язково: фонове зображення прямо у файлі
 *     "image": "data:image/jpeg;base64,...", // JPEG/PNG/WebP, до 3 МБ
 *     "mode": "cover",                     // cover — на весь екран; tile — плиткою (візерунок)
 *     "tile": 160,                         // для tile: ширина плитки, dp
 *     "blur": 0, "dim": 0.2,               // розмиття 0..25; притлумлення кольором тла 0..0.85
 *     "where": "chat",                     // chat — лише в чаті; all — і на інших екранах
 *     "screenDim": 0.7                     // для all: притлумлення поза чатом (текст прямо на тлі), типово = dim
 *   }
 * }
 * </pre>
 * Кольори — #RGB, #RRGGBB або #AARRGGBB.
 */
public final class ThemePack {

    public static final int FORMAT = 1;
    /** Файл теми з шпалерами (картинка всередині, base64) — до 4 МБ; сама картинка — до 3 МБ. */
    public static final long MAX_BYTES = 4L * 1024 * 1024;
    public static final int MAX_IMAGE_BYTES = 3 * 1024 * 1024;

    public String id, name, author;
    public boolean dark;
    /** Ключ (дружній або lu_*) → колір ARGB. */
    public final Map<String, Integer> colors = new LinkedHashMap<>();
    public Depth depth;
    public Wallpaper wallpaper;

    /** Фонове зображення теми: картинка прямо у файлі (JPEG/PNG/WebP, base64). */
    public static final class Wallpaper {
        /** Байти картинки (не base64). */
        public byte[] image;
        /** "cover" — на весь екран з обрізанням; "tile" — плиткою (візерунок). */
        public String mode = "cover";
        /** Для "tile": ширина однієї плитки на екрані, dp. */
        public float tileDp = 160f;
        /** Розмиття 0..25. */
        public int blur = 0;
        /** Наскільки притлумити картинку кольором тла теми, 0..0.85. */
        public float dim = 0f;
        /** Притлумлення на інших екранах (для "where": "all"), щоб текст прямо на тлі читався; типово = dim. */
        public float screenDim = -1f;
        /** "chat" — лише фон чату; "all" — також головний, налаштування тощо. */
        public String where = "chat";

        public boolean tile() { return "tile".equalsIgnoreCase(mode); }
        public boolean everywhere() { return "all".equalsIgnoreCase(where); }
    }

    /** Параметри ефекту глибини. */
    public static final class Depth {
        public String style = "soft";
        public float elevationDp = 8f;
        public int shadow = 0xAA8C7B6B;
        public int highlight = 0xFFFFFFFF;
        public float highlightAlpha = 0.85f;
        public float inset = 0.12f;
        /** Обвідка карток і кнопок, dp (0 — без неї). Для стилю «hard» типово 2. */
        public float outlineDp = 0f;
        public int outlineColor = 0xFF111111;

        /** «hard» — різка зміщена тінь без розмиття й чорна обвідка (стиль коміксу / скетчу). */
        public boolean hard() { return "hard".equalsIgnoreCase(style); }
    }

    // Розбір

    public static ThemePack parse(String json) throws Exception {
        JSONObject o = new JSONObject(json);
        int fmt = o.optInt("lutheme", 0);
        if (fmt < 1 || fmt > FORMAT) throw new IllegalArgumentException("not a LinkUp theme");
        ThemePack t = new ThemePack();
        t.name = clip(o.optString("name", "Тема"), 40);
        t.author = clip(o.optString("author", ""), 40);
        t.dark = "dark".equalsIgnoreCase(o.optString("base", "light"));
        t.id = slug(o.optString("id", t.name));
        JSONObject c = o.optJSONObject("colors");
        if (c != null) {
            Iterator<String> it = c.keys();
            while (it.hasNext()) {
                String k = it.next();
                if (!ThemeRuntime.knownKey(k)) continue; // невідомі ключі мовчки пропускаємо (сумісність із майбутніми версіями)
                Integer v = color(c.optString(k, null));
                if (v != null) t.colors.put(k, v);
            }
        }
        JSONObject d = o.optJSONObject("depth");
        if (d != null && !"flat".equalsIgnoreCase(d.optString("style", "soft"))) {
            Depth dp = new Depth();
            dp.style = d.optString("style", "soft");
            dp.elevationDp = (float) Math.max(0, Math.min(24, d.optDouble("elevation", dp.elevationDp)));
            Integer sh = color(d.optString("shadow", null));
            if (sh != null) dp.shadow = sh;
            Integer hl = color(d.optString("highlight", null));
            if (hl != null) dp.highlight = hl;
            dp.highlightAlpha = (float) Math.max(0, Math.min(1, d.optDouble("highlightAlpha", dp.highlightAlpha)));
            dp.inset = (float) Math.max(0, Math.min(0.5, d.optDouble("inset", dp.inset)));
            dp.outlineDp = (float) Math.max(0, Math.min(4, d.optDouble("outline", dp.hard() ? 2 : 0)));
            Integer oc = color(d.optString("outlineColor", null));
            if (oc != null) dp.outlineColor = oc;
            t.depth = dp;
        }
        JSONObject w = o.optJSONObject("wallpaper");
        if (w != null) t.wallpaper = parseWallpaper(w);
        if (t.colors.isEmpty() && t.depth == null && t.wallpaper == null) throw new IllegalArgumentException("empty theme");
        return t;
    }

    private static Wallpaper parseWallpaper(JSONObject w) {
        String img = w.optString("image", "").trim();
        int comma = img.indexOf(',');
        if (img.startsWith("data:") && comma > 0) img = img.substring(comma + 1); // data:image/jpeg;base64,....
        if (img.isEmpty()) return null;
        byte[] bytes;
        try {
            bytes = Base64.decode(img, Base64.DEFAULT);
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (bytes.length == 0 || bytes.length > MAX_IMAGE_BYTES) return null;
        // лише справжня картинка розумного розміру (декодуємо тільки заголовок)
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, o);
        if (o.outWidth <= 0 || o.outHeight <= 0 || o.outWidth > 8192 || o.outHeight > 8192) return null;
        Wallpaper wp = new Wallpaper();
        wp.image = bytes;
        wp.mode = "tile".equalsIgnoreCase(w.optString("mode", "cover")) ? "tile" : "cover";
        wp.tileDp = (float) Math.max(24, Math.min(600, w.optDouble("tile", wp.tileDp)));
        wp.blur = Math.max(0, Math.min(25, w.optInt("blur", 0)));
        wp.dim = (float) Math.max(0, Math.min(0.85, w.optDouble("dim", 0)));
        wp.where = "all".equalsIgnoreCase(w.optString("where", "chat")) ? "all" : "chat";
        if (w.has("screenDim")) wp.screenDim = (float) Math.max(0, Math.min(0.95, w.optDouble("screenDim", wp.dim)));
        return wp;
    }

    public String toJson() {
        try {
            JSONObject o = new JSONObject();
            o.put("lutheme", FORMAT);
            o.put("id", id);
            o.put("name", name);
            if (author != null && !author.isEmpty()) o.put("author", author);
            o.put("base", dark ? "dark" : "light");
            JSONObject c = new JSONObject();
            for (Map.Entry<String, Integer> e : colors.entrySet()) c.put(e.getKey(), hex(e.getValue()));
            o.put("colors", c);
            if (depth != null) {
                JSONObject d = new JSONObject();
                d.put("style", depth.style);
                d.put("elevation", depth.elevationDp);
                d.put("shadow", hex(depth.shadow));
                d.put("highlight", hex(depth.highlight));
                d.put("highlightAlpha", depth.highlightAlpha);
                d.put("inset", depth.inset);
                if (depth.outlineDp > 0) {
                    d.put("outline", depth.outlineDp);
                    d.put("outlineColor", hex(depth.outlineColor));
                }
                o.put("depth", d);
            }
            if (wallpaper != null) {
                JSONObject w = new JSONObject();
                w.put("image", Base64.encodeToString(wallpaper.image, Base64.NO_WRAP));
                w.put("mode", wallpaper.mode);
                if (wallpaper.tile()) w.put("tile", wallpaper.tileDp);
                w.put("blur", wallpaper.blur);
                w.put("dim", wallpaper.dim);
                w.put("where", wallpaper.where);
                if (wallpaper.screenDim >= 0) w.put("screenDim", wallpaper.screenDim);
                o.put("wallpaper", w);
            }
            return o.toString(2);
        } catch (Exception e) {
            return "{}";
        }
    }

    static Integer color(String s) {
        if (s == null) return null;
        s = s.trim();
        if (!s.matches("#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})")) return null;
        if (s.length() == 4) s = "#" + s.charAt(1) + s.charAt(1) + s.charAt(2) + s.charAt(2) + s.charAt(3) + s.charAt(3);
        try {
            return Color.parseColor(s);
        } catch (Exception e) {
            return null;
        }
    }

    static String hex(int c) { return String.format("#%08X", c); }

    private static String clip(String s, int n) {
        s = s == null ? "" : s.trim();
        return s.length() > n ? s.substring(0, n) : s;
    }

    private static String slug(String s) {
        String r = s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "-").replaceAll("^-+|-+$", "");
        return r.isEmpty() ? "theme" : (r.length() > 32 ? r.substring(0, 32) : r);
    }

    // Файли

    /** Вбудовані теми (assets/themes/*.lutheme). */
    public static List<ThemePack> builtIn(Context c) {
        List<ThemePack> out = new ArrayList<>();
        try {
            String[] files = c.getAssets().list("themes");
            if (files == null) return out;
            for (String f : files) {
                if (!f.endsWith(".lutheme")) continue;
                try (InputStream in = c.getAssets().open("themes/" + f)) {
                    out.add(parse(read(in)));
                } catch (Exception ignored) { }
            }
        } catch (Exception ignored) { }
        return out;
    }

    // Бібліотека «Мої теми» (files/themes/<id>.lutheme)

    private static File libraryDir(Context c) { return new File(c.getFilesDir(), "themes"); }

    /** Імпортовані теми, збережені на телефоні (за назвою). */
    public static List<ThemePack> library(Context c) {
        List<ThemePack> out = new ArrayList<>();
        File[] files = libraryDir(c).listFiles((d, n) -> n.endsWith(".lutheme"));
        if (files == null) return out;
        for (File f : files) {
            try (InputStream in = new FileInputStream(f)) {
                out.add(parse(read(in)));
            } catch (Exception ignored) { }
        }
        out.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        return out;
    }

    /** Зберегти в «Мої теми» (та сама id — перезапис). */
    public void saveToLibrary(Context c) throws Exception {
        File dir = libraryDir(c);
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IllegalStateException("no dir");
        try (FileOutputStream out = new FileOutputStream(new File(dir, id + ".lutheme"))) {
            out.write(toJson().getBytes(StandardCharsets.UTF_8));
        }
    }

    public static void deleteFromLibrary(Context c, String id) {
        //noinspection ResultOfMethodCallIgnored
        new File(libraryDir(c), id + ".lutheme").delete();
    }

    /** Імпорт з файлу (вибір у системі, з чату тощо). */
    public static ThemePack read(Context c, Uri uri) throws Exception {
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IllegalArgumentException("no file");
            return parse(read(in));
        }
    }

    /** Файл для «Поділитися» / експорту: cache/themes/&lt;id&gt;.lutheme. */
    public File writeShareFile(Context c) throws Exception {
        File dir = new File(c.getCacheDir(), "themes");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IllegalStateException("no dir");
        File f = new File(dir, id + ".lutheme");
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(toJson().getBytes(StandardCharsets.UTF_8));
        }
        return f;
    }

    static String read(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        long total = 0;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > MAX_BYTES) throw new IllegalArgumentException("theme file is too big");
            b.write(buf, 0, n);
        }
        return b.toString("UTF-8");
    }
}
