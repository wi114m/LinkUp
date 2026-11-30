package edu.linkup.utils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import javafx.beans.value.ChangeListener;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Labeled;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.SVGPath;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Набір іконок LinkUp (сітка 24, заокруглені заливні гліфи, одноколірні).
 * Дані — /edu/linkup/icons/lu-icons.json (той самий файл, з якого збирається прев'ю набору).
 *
 * Головне призначення — замінити емодзі-іконки в тексті: JavaFX на Windows малює системні емодзі
 * чорно-білими й різного розміру. {@link #decorate(Labeled)} перетворює «🔒 Секретне повідомлення»
 * на мітку з векторною іконкою того ж кольору, що й текст.
 */
public final class LuIcons {

    private static final Map<String, String> PATHS = new LinkedHashMap<>();
    /** емодзі (без варіаційного селектора) → назва іконки */
    private static final Map<String, String> BY_EMOJI = new HashMap<>();
    /** емодзі, відсортовані від довших до коротших (щоб «❤️» перевірялось раніше за «❤») */
    private static final List<String> EMOJI_KEYS = new ArrayList<>();
    private static List<String> fpGlyphs = List.of();
    private static List<String> fpTints = List.of();

    static {
        try (InputStream in = LuIcons.class.getResourceAsStream("/edu/linkup/icons/lu-icons.json")) {
            if (in != null) {
                JsonNode root = new ObjectMapper().readTree(in);
                root.get("icons").fields().forEachRemaining(e -> {
                    PATHS.put(e.getKey(), e.getValue().get("d").asText());
                    JsonNode emo = e.getValue().get("emoji");
                    if (emo != null && !emo.asText().isEmpty()) BY_EMOJI.put(stripVs(emo.asText()), e.getKey());
                });
                JsonNode fp = root.get("fingerprint");
                if (fp != null) {
                    List<String> g = new ArrayList<>(), t = new ArrayList<>();
                    fp.get("glyphs").forEach(n -> g.add(n.asText()));
                    fp.get("tints").forEach(n -> t.add(n.asText()));
                    fpGlyphs = Collections.unmodifiableList(g);
                    fpTints = Collections.unmodifiableList(t);
                }
            }
        } catch (Exception e) {
            System.err.println("[LuIcons] " + e.getMessage());
        }
        // Варіанти тих самих символів, що трапляються в тексті
        alias("❤", "heart"); alias("💜", "heart"); alias("🔐", "lock"); alias("📸", "camera");
        alias("🎬", "video"); alias("🎶", "music"); alias("🖼️", "image"); alias("✔", "check"); alias("✅", "check");
        alias("⚠️", "warning"); alias("🛡️", "shield"); alias("⏱️", "timer"); alias("🗣", "mic"); alias("✨", "sparkle");
        EMOJI_KEYS.addAll(BY_EMOJI.keySet());
        EMOJI_KEYS.sort(Comparator.comparingInt(String::length).reversed());
    }

    private LuIcons() {}

    private static void alias(String emoji, String name) {
        if (PATHS.containsKey(name)) BY_EMOJI.putIfAbsent(stripVs(emoji), name);
    }

    private static String stripVs(String s) { return s.replace("️", ""); }

    public static boolean has(String name) { return PATHS.containsKey(name); }

    public static String pathData(String name) { return PATHS.get(name); }

    /** Векторний гліф (SVGPath) у сітці 24. */
    public static SVGPath path(String name) {
        SVGPath p = new SVGPath();
        String d = PATHS.get(name);
        p.setContent(d != null ? d : "");
        p.getStyleClass().add("lu-icon");
        return p;
    }

    /** Іконка заданого розміру (квадратна рамка size×size, гліф по центру). */
    public static StackPane icon(String name, double size) {
        SVGPath p = path(name);
        double k = size / 24.0;
        p.setScaleX(k);
        p.setScaleY(k);
        StackPane box = new StackPane(new Group(p));
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        box.setPickOnBounds(false);
        box.getStyleClass().add("lu-icon-box");
        return box;
    }

    public static StackPane icon(String name, double size, Paint fill) {
        StackPane box = icon(name, size);
        ((SVGPath) ((Group) box.getChildren().get(0)).getChildren().get(0)).setFill(fill);
        return box;
    }

    /** Назва іконки для емодзі на початку тексту (або null). */
    public static String leadingIcon(String text) {
        if (text == null) return null;
        String t = stripVs(text);
        for (String e : EMOJI_KEYS) if (t.startsWith(e)) return BY_EMOJI.get(e);
        return null;
    }

    /** Назва іконки для окремого емодзі-символу (або null). */
    public static String forEmoji(String emoji) {
        return emoji == null ? null : BY_EMOJI.get(stripVs(emoji).trim());
    }

    /** Текст без емодзі на початку (і без пробілу після нього). */
    public static String stripLeading(String text) {
        if (text == null) return null;
        String t = stripVs(text);
        for (String e : EMOJI_KEYS) {
            if (t.startsWith(e)) return t.substring(e.length()).replaceFirst("^\\s+", "");
        }
        return text;
    }

    private static final String DECORATED = "lu-icons-decorated";

    /**
     * Мітка показує емодзі на початку тексту як векторну іконку кольору тексту.
     * Слухає зміни тексту, тож працює і для міток, які оновлюються пізніше.
     */
    public static void decorate(Labeled label) {
        if (label == null || label.getProperties().containsKey(DECORATED)) return;
        label.getProperties().put(DECORATED, Boolean.TRUE);
        final boolean[] busy = {false};
        ChangeListener<String> apply = (o, a, b) -> {
            if (busy[0]) return;
            String name = leadingIcon(b);
            if (name == null) {
                if (label.getGraphic() != null && label.getGraphic().getStyleClass().contains("lu-inline-icon")) label.setGraphic(null);
                return;
            }
            busy[0] = true;
            try {
                label.setText(stripLeading(b));
                label.setGraphic(inlineIcon(name, label));
                label.setGraphicTextGap(5);
            } finally {
                busy[0] = false;
            }
        };
        label.textProperty().addListener(apply);
        apply.changed(null, null, label.getText());
    }

    private static Node inlineIcon(String name, Labeled label) {
        double fs = label.getFont() != null ? label.getFont().getSize() : 13;
        StackPane box = icon(name, Math.round(fs * 1.15));
        box.getStyleClass().add("lu-inline-icon");
        SVGPath p = (SVGPath) ((Group) box.getChildren().get(0)).getChildren().get(0);
        // Колір іконки = колір тексту мітки (і світла, і темна теми)
        p.fillProperty().bind(javafx.beans.binding.Bindings.createObjectBinding(() -> {
            Paint f = label.getTextFill();
            return f != null ? f : Color.GRAY;
        }, label.textFillProperty()));
        return box;
    }

    // ───────────── відбиток ключа секретного чату ─────────────

    /** Символ відбитка 0..63 → назва гліфа (16 варіантів). */
    public static String fingerprintGlyph(int code) {
        if (fpGlyphs.isEmpty()) return "star";
        return fpGlyphs.get((code >> 2) % fpGlyphs.size());
    }

    /** Символ відбитка 0..63 → колір (4 варіанти). */
    public static Color fingerprintTint(int code) {
        if (fpTints.isEmpty()) return Color.web("#6c5ce7");
        return Color.web(fpTints.get((code & 3) % fpTints.size()));
    }
}
