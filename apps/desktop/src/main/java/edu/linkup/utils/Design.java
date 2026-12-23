package edu.linkup.utils;

import javafx.scene.paint.Color;
import javafx.scene.text.Font;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Єдине джерело дизайну: кольори обох тем, радіуси, розміри, шрифти.
 * Значення ті самі, що в Android (DesignConcept).
 *
 * <p>Кольори потрапляють у CSS як змінні через {@link ThemeManager}. Числа JavaFX CSS змінними
 * не вміє, тож радіуси й розміри в styles/design.css повторюють константи звідси.
 */
public final class Design {

    private Design() { }

    /** Палітра однієї теми. */
    public record Palette(String bg, String card, String panel, String field, String fieldHover, String ink,
                          String secondary, String hint, String line, String bubbleIn, String online, String danger,
                          String page, String cell, String pinned, String switchOff) { }

    public static final String ACCENT = "#7A5CFF";

    public static final Palette LIGHT = new Palette(
            "#FFFFFF", "#F2F2F7", "#FFFFFF", "#F2F2F7", "#E5E5EA", "#000000",
            "#6C6C70", "#8E8E93", "#E5E5EA", "#E9E9EB", "#34C759", "#FF3B30",
            "#F2F2F7", "#FFFFFF", "#F7F7FA", "#E9E9EA");

    public static final Palette DARK = new Palette(
            "#0E0E13", "#1C1C24", "#1C1C24", "#2A2A34", "#34343F", "#FFFFFF",
            "#9C9CAB", "#6E6E7C", "#2A2A34", "#25252E", "#30D158", "#FF453A",
            "#0E0E13", "#1C1C24", "#16161D", "#39393D");

    /** Тема з файлу .lutheme; null — звичайні кольори. Діє лише для своєї, світлої чи темної, основи. */
    private static volatile ThemePack pack;
    private static volatile Palette packPalette;

    static void use(ThemePack p) {
        packPalette = p == null ? null : p.palette();
        pack = p;
    }

    private static boolean custom(boolean dark) { return pack != null && pack.dark == dark; }

    public static Palette of(boolean dark) { return custom(dark) ? packPalette : dark ? DARK : LIGHT; }

    // ── радіуси ──
    public static final double R_BUBBLE = 16, R_BUBBLE_STACK = 4;
    public static final double R_CARD = 12, R_BUTTON = 12, R_ICON = 10, R_PANEL = 22;
    /** Кут аватара — частка сторони. */
    public static final double AVATAR_CORNER = 0.30;

    // ── розміри ──
    public static final double H_BUTTON = 48;
    public static final double RAIL_W = 64;
    public static final double SIDEBAR_W = 300, SIDEBAR_W_WIDE = 340;
    public static final double PROFILE_W = 340;
    /** Вужче — одна колонка: або список, або чат. */
    public static final double ONE_COLUMN = 760;
    /** Ширше — профіль стоїть праворуч поруч із чатом, а не поверх нього. */
    public static final double THREE_COLUMNS = 1180;

    // ── шрифти ──
    public static final String FONT = "Onest";
    public static final String FONT_LOGO = "Orbitron";
    /** Manrope ExtraBold: саме так сімейство названо всередині файлу. */
    public static final String FONT_TITLE = "Manrope ExtraLight";

    public static void loadFonts() {
        for (String f : new String[]{"onest_regular", "onest_semibold", "onest_bold", "onest_extrabold",
                "manrope_extrabold", "Orbitron-Bold"}) {
            var in = Design.class.getResourceAsStream("/edu/linkup/fonts/" + f + ".ttf");
            if (in == null || Font.loadFont(in, 12) == null) System.err.println("[font] не завантажився " + f);
        }
    }

    /** Спокійний колір аватара без фото: той самий для однієї людини чи чату на всіх пристроях. */
    public static Color avatarColor(String key) {
        int h = key == null ? 0 : key.hashCode();
        return Color.hsb(Math.floorMod(h, 360), 0.42, 0.52);
    }

    /** Змінні CSS для кореня вікна. */
    public static String rootStyle(boolean dark, String accent) {
        Palette p = of(dark);
        Map<String, String> v = new LinkedHashMap<>();
        v.put("-fx-accent", accent);
        v.put("-fx-accent-light", accent);
        v.put("-fx-accent-glow", accent + "66");
        v.put("-fx-accent-soft", accent + "24");

        v.put("-fx-bg-primary", p.bg());
        v.put("-fx-bg-secondary", p.card());
        v.put("-fx-bg-elevated", p.panel());
        v.put("-fx-bg-glass", p.panel());
        v.put("-fx-bg-glass-heavy", p.panel());
        v.put("-fx-text-primary", p.ink());
        v.put("-fx-text-secondary", p.secondary());
        v.put("-fx-text-muted", p.secondary());
        v.put("-fx-text-inverted", p.bg());
        v.put("-fx-divider-color", p.line());
        v.put("-fx-separator-color", p.line());
        v.put("-fx-shadow-color", dark ? "rgba(0,0,0,0.5)" : "rgba(0,0,0,0.10)");
        v.put("-fx-ios-fill", p.card());
        v.put("-fx-ios-fill-hover", p.fieldHover());
        v.put("-fx-bubble-in", p.bubbleIn());
        v.put("-lu-bubble-in-text", custom(dark) ? pack.bubbleInText() : p.ink());
        v.put("-lu-bubble-in-hint", custom(dark) ? pack.bubbleInHint() : p.secondary());
        v.put("-lu-bubble-in-card", custom(dark) ? pack.bubbleInCard() : p.bg());
        v.put("-lu-bubble-out", custom(dark) ? pack.bubbleOut() : accent);
        v.put("-fx-ios-green", p.online());
        v.put("-fx-danger", p.danger());
        v.put("-fx-glass-item", p.cell());
        v.put("-fx-glass-item-hover", dark ? p.field() : p.card());

        v.put("-lu-danger-soft", p.danger() + "24");
        v.put("-lu-online-soft", p.online() + "24");
        v.put("-lu-hint", p.hint());
        v.put("-lu-field", p.field());
        v.put("-lu-field-hover", p.fieldHover());
        v.put("-lu-page", p.page());
        v.put("-lu-cell", p.cell());
        v.put("-lu-pinned", p.pinned());
        v.put("-lu-switch-off", p.switchOff());

        StringBuilder s = new StringBuilder();
        v.forEach((k, c) -> s.append(k).append(": ").append(c).append("; "));
        return s.toString();
    }
}
