package edu.linkup.utils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import javafx.application.Platform;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.Stop;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.transform.Rotate;
import javafx.scene.transform.Scale;
import javafx.scene.transform.Translate;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Власні емодзі LinkUp (реакції) — векторні, в стилі додатка: м'які градієнти, фіолетові акценти,
 * темно-фіолетові риси замість чорних. Дані — /edu/linkup/icons/lu-emoji.json (поле 64×64).
 * Однаково виглядають на будь-якій системі (на відміну від системних емодзі чи PNG Twemoji).
 */
public final class LuEmoji {

    private record Layer(String d, Paint fill, Color stroke, double strokeWidth, double opacity,
                         boolean noRotate, Double mirror, double dx, double dy) {}

    private record Art(List<Layer> layers, double rotate) {}

    private static final Map<String, Art> ART = new HashMap<>();
    private static final List<String> ORDER = new ArrayList<>();
    private static final Map<String, Image> IMAGES = new HashMap<>();

    static {
        try (InputStream in = LuEmoji.class.getResourceAsStream("/edu/linkup/icons/lu-emoji.json")) {
            if (in != null) {
                JsonNode root = new ObjectMapper().readTree(in);
                root.get("order").forEach(n -> ORDER.add(n.asText()));
                root.get("emoji").fields().forEachRemaining(e -> {
                    List<Layer> layers = new ArrayList<>();
                    for (JsonNode l : e.getValue().get("layers")) layers.add(parse(l));
                    double rot = e.getValue().has("rotate") ? e.getValue().get("rotate").asDouble() : 0;
                    ART.put(key(e.getKey()), new Art(layers, rot));
                });
            }
        } catch (Exception e) {
            System.err.println("[LuEmoji] " + e.getMessage());
        }
    }

    private LuEmoji() {}

    private static String key(String emoji) { return emoji == null ? "" : emoji.replace("️", ""); }

    private static Layer parse(JsonNode l) {
        Paint fill = null;
        JsonNode f = l.get("fill");
        if (f != null && f.isArray()) {
            fill = new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.web(f.get(0).asText())), new Stop(1, Color.web(f.get(1).asText())));
        } else if (f != null && !f.isNull()) {
            fill = Color.web(f.asText());
        }
        Color stroke = l.has("stroke") ? Color.web(l.get("stroke").asText()) : null;
        return new Layer(l.get("d").asText(), fill, stroke,
                l.has("sw") ? l.get("sw").asDouble() : 3,
                l.has("opacity") ? l.get("opacity").asDouble() : 1,
                l.has("norot") && l.get("norot").asBoolean(),
                l.has("mirror") ? l.get("mirror").asDouble() : null,
                l.has("dx") ? l.get("dx").asDouble() : 0,
                l.has("dy") ? l.get("dy").asDouble() : 0);
    }

    public static boolean supported(String emoji) { return ART.containsKey(key(emoji)); }

    public static List<String> order() { return List.copyOf(ORDER); }

    /** Живий векторний вузол розміром size×size. */
    public static Node node(String emoji, double size) {
        Art art = ART.get(key(emoji));
        Group g = new Group();
        if (art != null) {
            for (Layer ly : art.layers()) {
                SVGPath p = new SVGPath();
                p.setContent(ly.d());
                p.setFill(ly.fill() != null ? ly.fill() : Color.TRANSPARENT);
                if (ly.stroke() != null) {
                    p.setStroke(ly.stroke());
                    p.setStrokeWidth(ly.strokeWidth());
                    p.setStrokeLineCap(StrokeLineCap.ROUND);
                    p.setStrokeLineJoin(StrokeLineJoin.ROUND);
                }
                p.setOpacity(ly.opacity());
                if (ly.dx() != 0 || ly.dy() != 0) p.getTransforms().add(new Translate(ly.dx(), ly.dy()));
                if (ly.mirror() != null) p.getTransforms().addAll(new Translate(2 * ly.mirror(), 0), new Scale(-1, 1));
                if (art.rotate() != 0 && !ly.noRotate()) p.getTransforms().add(0, new Rotate(art.rotate(), 32, 32));
                g.getChildren().add(p);
            }
        }
        // фіксоване поле 64×64, щоб усі емодзі мали однаковий розмір і центр
        javafx.scene.shape.Rectangle frame = new javafx.scene.shape.Rectangle(0, 0, 64, 64);
        frame.setFill(Color.TRANSPARENT);
        g.getChildren().add(0, frame);
        double k = size / 64.0;
        g.setScaleX(k);
        g.setScaleY(k);
        StackPane box = new StackPane(new Group(g));
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        box.setPickOnBounds(false);
        return box;
    }

    /**
     * Растрова копія (для місць, де потрібен Image/ImageView). Кешується.
     * Малюється лише в потоці JavaFX; поза ним повертає null.
     */
    public static Image image(String emoji, int px) {
        String k = key(emoji) + "@" + px;
        Image cached = IMAGES.get(k);
        if (cached != null) return cached;
        if (!supported(emoji) || !Platform.isFxApplicationThread()) return null;
        Node n = node(emoji, px);
        new javafx.scene.Scene(new Group(n), Color.TRANSPARENT);
        SnapshotParameters sp = new SnapshotParameters();
        sp.setFill(Color.TRANSPARENT);
        WritableImage img = n.snapshot(sp, null);
        IMAGES.put(k, img);
        return img;
    }
}
