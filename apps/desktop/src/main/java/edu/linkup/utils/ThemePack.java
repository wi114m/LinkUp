package edu.linkup.utils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Файл теми .lutheme (JSON, той самий, що в Android). Кольори — #RGB, #RRGGBB або #AARRGGBB.
 * Ключі, яких ПК не використовує (glow, глибина, плитки головного екрана), мовчки пропускаємо.
 */
public final class ThemePack {

    public static final int FORMAT = 1;
    /** Файл із картинкою всередині — до 4 МБ, сама картинка — до 3 МБ. */
    public static final long MAX_BYTES = 4L * 1024 * 1024;
    static final int MAX_IMAGE_BYTES = 3 * 1024 * 1024;
    static final List<String> BUILT_IN = List.of("ceramic", "contour", "graphite", "orbit", "retro");

    private static final Path DIR = Path.of(System.getProperty("user.home"), ".linkup", "themes");
    private static final ObjectMapper JSON = new ObjectMapper();

    /** @param tile ширина плитки або 0 — картинка на весь чат */
    public record Wallpaper(byte[] image, double tile, double blur, double dim) { }

    public final String id, name;
    public final boolean dark, builtIn;
    public final Wallpaper wallpaper;
    /** Ключ → {@code 0xAARRGGBB}. */
    final Map<String, Integer> colors;

    private ThemePack(String id, String name, boolean dark, boolean builtIn, Map<String, Integer> colors, Wallpaper wallpaper) {
        this.id = id;
        this.name = name;
        this.dark = dark;
        this.builtIn = builtIn;
        this.colors = colors;
        this.wallpaper = wallpaper;
    }

    // ───────────── розбір ─────────────

    public static ThemePack parse(String json) throws IOException { return parse(json, false); }

    private static ThemePack parse(String json, boolean builtIn) throws IOException {
        JsonNode o = JSON.readTree(json);
        int format = o == null ? 0 : o.path("lutheme").asInt(0);
        if (format < 1 || format > FORMAT) throw new IOException("not a LinkUp theme");
        String name = clip(o.path("name").asText(""), 40);
        if (name.isEmpty()) name = "LinkUp";
        Map<String, Integer> colors = new LinkedHashMap<>();
        o.path("colors").fields().forEachRemaining(e -> {
            Integer c = color(e.getValue().asText(null));
            if (c != null) colors.put(e.getKey(), c);
        });
        Wallpaper w = wallpaper(o.path("wallpaper"));
        if (colors.isEmpty() && w == null) throw new IOException("empty theme");
        return new ThemePack(slug(o.path("id").asText(name)), name, "dark".equalsIgnoreCase(o.path("base").asText("light")),
                builtIn, colors, w);
    }

    private static Wallpaper wallpaper(JsonNode w) {
        String img = w.path("image").asText("").trim();
        int comma = img.indexOf(',');
        if (img.startsWith("data:") && comma > 0) img = img.substring(comma + 1);
        if (img.isEmpty()) return null;
        byte[] bytes;
        try { bytes = Base64.getMimeDecoder().decode(img); } catch (IllegalArgumentException e) { return null; }
        if (bytes.length > MAX_IMAGE_BYTES || extension(bytes) == null) return null;
        boolean tile = "tile".equalsIgnoreCase(w.path("mode").asText("cover"));
        return new Wallpaper(bytes, tile ? clamp(w.path("tile").asDouble(160), 24, 600) : 0,
                clamp(w.path("blur").asDouble(0), 0, 25), clamp(w.path("dim").asDouble(0), 0, 0.85));
    }

    /** JPEG або PNG; WebP стандартний JavaFX не читає. */
    static String extension(byte[] b) {
        if (b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8) return "jpg";
        if (b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return "png";
        return null;
    }

    private static double clamp(double v, double min, double max) { return Math.max(min, Math.min(max, v)); }

    static Integer color(String s) {
        if (s == null) return null;
        s = s.trim();
        if (!s.matches("#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})")) return null;
        if (s.length() == 4) s = "#" + s.charAt(1) + s.charAt(1) + s.charAt(2) + s.charAt(2) + s.charAt(3) + s.charAt(3);
        long v = Long.parseLong(s.substring(1), 16);
        return (int) (s.length() == 7 ? v | 0xFF000000L : v);
    }

    private static String clip(String s, int n) {
        s = s.trim();
        return s.length() > n ? s.substring(0, n) : s;
    }

    /** Лише літери, цифри й дефіси: з цього складається ім'я файлу. */
    static String slug(String s) {
        String r = s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "-").replaceAll("^-+|-+$", "");
        return r.isEmpty() ? "theme" : r.length() > 32 ? r.substring(0, 32) : r;
    }

    // ───────────── кольори для інтерфейсу ─────────────

    private int get(String key, int fallback) {
        Integer c = colors.get(key);
        return c == null || (c >>> 24) < 128 ? fallback : c | 0xFF000000;
    }

    private int base(String hex) { return color(hex); }

    /** Колір чату під повідомленнями. */
    public String chatBackground() { return css(get("background", base((dark ? Design.DARK : Design.LIGHT).bg()))); }

    public String accent() { return css(get("accent", base(Design.ACCENT))); }

    public String bubbleOut() { return css(get("bubbleOut", get("accent", base(Design.ACCENT)))); }

    public String bubbleInText() { return css(get("bubbleInText", get("text", base((dark ? Design.DARK : Design.LIGHT).ink())))); }

    /** Приглушений текст у чужій бульбашці: темніший або світліший варіант основного. */
    public String bubbleInHint() {
        return css(mix(color(bubbleInText()), get("bubbleIn", base((dark ? Design.DARK : Design.LIGHT).bubbleIn())), 0.35));
    }

    /** Вкладена картка (файл) у чужій бульбашці. */
    public String bubbleInCard() {
        return css(mix(get("bubbleIn", base((dark ? Design.DARK : Design.LIGHT).bubbleIn())), color(bubbleInText()), 0.08));
    }

    public Design.Palette palette() {
        Design.Palette d = dark ? Design.DARK : Design.LIGHT;
        int back = get("background", base(d.bg())), surface = get("surface", base(d.card()));
        int field = get("field", base(d.field())), ink = get("text", base(d.ink())), second = get("textSecondary", base(d.secondary()));
        // На телефоні текст лежить на картках. На ПК список чатів — без карток, тож коли
        // на тлі теми текст не читається, список бере колір картки, а тло лишається чату.
        boolean onCard = contrast(ink, back) < 4.5 || contrast(second, back) < 3;
        int list = onCard ? surface : back, card = onCard ? field : surface;
        return new Design.Palette(css(list), css(card), css(surface), css(field), css(mix(field, ink, 0.07)), css(ink),
                css(second), css(get("hint", base(d.hint()))), css(get("divider", base(d.line()))),
                css(get("bubbleIn", base(d.bubbleIn()))), css(get("success", base(d.online()))), css(get("error", base(d.danger()))),
                css(list), css(card), css(mix(list, card, 0.55)), css(mix(field, ink, 0.18)));
    }

    static String css(int argb) { return String.format("#%06X", argb & 0xFFFFFF); }

    static int mix(int a, int b, double t) {
        int out = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int x = a >> shift & 0xFF, y = b >> shift & 0xFF;
            out = out << 8 | (int) Math.round(x + (y - x) * t);
        }
        return out;
    }

    /** Контраст за WCAG: 1…21. */
    static double contrast(int a, int b) {
        double x = luminance(a), y = luminance(b);
        return (Math.max(x, y) + 0.05) / (Math.min(x, y) + 0.05);
    }

    private static double luminance(int c) {
        double[] k = {0.2126, 0.7152, 0.0722};
        double sum = 0;
        for (int i = 0; i < 3; i++) {
            double v = (c >> (16 - 8 * i) & 0xFF) / 255.0;
            sum += k[i] * (v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4));
        }
        return sum;
    }

    // ───────────── файли ─────────────

    public static List<ThemePack> builtIn() {
        List<ThemePack> out = new ArrayList<>();
        for (String id : BUILT_IN) {
            try (InputStream in = ThemePack.class.getResourceAsStream("/edu/linkup/themes/" + id + ".lutheme")) {
                if (in != null) out.add(parse(new String(in.readAllBytes(), StandardCharsets.UTF_8), true));
            } catch (IOException e) {
                System.err.println("[theme] " + id + ": " + e.getMessage());
            }
        }
        return out;
    }

    /** Імпортовані теми, за назвою. */
    public static List<ThemePack> library() {
        List<ThemePack> out = new ArrayList<>();
        if (!Files.isDirectory(DIR)) return out;
        try (Stream<Path> files = Files.list(DIR)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".lutheme")).toList()) {
                try { out.add(read(f)); } catch (Exception e) { System.err.println("[theme] " + f.getFileName() + ": " + e.getMessage()); }
            }
        } catch (IOException e) {
            System.err.println("[theme] " + e.getMessage());
        }
        out.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        return out;
    }

    private static ThemePack read(Path f) throws IOException {
        if (Files.size(f) > MAX_BYTES) throw new IOException("theme file is too big");
        return parse(Files.readString(f, StandardCharsets.UTF_8));
    }

    /** Перевірити файл і зберегти в «Мої теми» (та сама id — перезапис). */
    public static ThemePack importFile(Path f) throws IOException {
        ThemePack t = read(f);
        if (BUILT_IN.contains(t.id)) {   // не плутати з темою, що вже є в застосунку
            t = new ThemePack(t.id + "-2", t.name, t.dark, false, t.colors, t.wallpaper);
        }
        Files.createDirectories(DIR);
        Files.writeString(DIR.resolve(t.id + ".lutheme"),
                ((com.fasterxml.jackson.databind.node.ObjectNode) JSON.readTree(Files.readString(f, StandardCharsets.UTF_8))).put("id", t.id).toString(),
                StandardCharsets.UTF_8);
        return t;
    }

    /** Прибрати імпортовану тему. */
    public void delete() throws IOException {
        if (builtIn) return;
        Files.deleteIfExists(DIR.resolve(id + ".lutheme"));
        for (String ext : new String[]{"jpg", "png"}) Files.deleteIfExists(DIR.resolve(id + "." + ext));
    }

    public static ThemePack find(String id) {
        for (ThemePack t : builtIn()) if (t.id.equals(id)) return t;
        for (ThemePack t : library()) if (t.id.equals(id)) return t;
        return null;
    }

    /** Картинка теми на диску (JavaFX читає її звідти) або null. */
    String wallpaperFile() {
        if (wallpaper == null) return null;
        Path f = DIR.resolve(id + "." + extension(wallpaper.image()));
        try {
            Files.createDirectories(DIR);
            if (!Files.isRegularFile(f) || Files.size(f) != wallpaper.image().length) Files.write(f, wallpaper.image());
            return f.toString();
        } catch (IOException e) {
            System.err.println("[theme] " + e.getMessage());
            return null;
        }
    }
}
