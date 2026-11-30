package edu.linkup.utils;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.util.Duration;

import java.util.Random;

/**
 * Святкові ефекти поверх інтерфейсу: розліт іскор/конфеті, хвиля-кільце, сердечка, що спливають.
 * Малюються на прозорому шарі, який сам додається у StackPane-корінь і прибирається, коли ефекти скінчились.
 * Шар не перехоплює мишу.
 */
public final class Celebrate {

    private static final Random RND = new Random();

    private Celebrate() {}

    /** Прозорий шар на весь корінь (один на root, створюється за потреби). */
    public static Pane layer(StackPane root) {
        for (Node n : root.getChildren()) if ("celebrate-layer".equals(n.getId()) && n instanceof Pane p) {
            p.toFront();
            return p;
        }
        Pane p = new Pane();
        p.setId("celebrate-layer");
        p.setMouseTransparent(true);
        p.setPickOnBounds(false);
        p.prefWidthProperty().bind(root.widthProperty());
        p.prefHeightProperty().bind(root.heightProperty());
        root.getChildren().add(p);
        return p;
    }

    /** Центр вузла в координатах шару. */
    public static Point2D center(Pane layer, Node n) {
        var b = n.localToScene(n.getLayoutBounds());
        Point2D p = layer.sceneToLocal(b.getCenterX(), b.getCenterY());
        return p != null ? p : new Point2D(layer.getWidth() / 2, layer.getHeight() / 2);
    }

    private static void cleanup(Pane layer, Node n) {
        layer.getChildren().remove(n);
        if (layer.getChildren().isEmpty() && layer.getParent() instanceof Pane parent) parent.getChildren().remove(layer);
    }

    /** Розліт конфеті/іскор з точки (з гравітацією й обертанням). */
    public static void burst(Pane layer, double x, double y, Color[] colors, int count, double power) {
        if (Motion.reduced()) return;
        for (int i = 0; i < count; i++) {
            Node piece;
            Color c = colors[RND.nextInt(colors.length)];
            switch (RND.nextInt(3)) {
                case 0 -> piece = new Circle(2 + RND.nextDouble() * 2.5, c);
                case 1 -> {
                    Rectangle r = new Rectangle(4 + RND.nextDouble() * 4, 2.5 + RND.nextDouble() * 2, c);
                    r.setArcWidth(2);
                    r.setArcHeight(2);
                    piece = r;
                }
                default -> {
                    Polygon star = new Polygon();
                    double s = 3 + RND.nextDouble() * 2.5;
                    for (int k = 0; k < 8; k++) {
                        double a = Math.toRadians(-90 + k * 45), rr = k % 2 == 0 ? s : s * 0.4;
                        star.getPoints().addAll(Math.cos(a) * rr, Math.sin(a) * rr);
                    }
                    star.setFill(c);
                    piece = star;
                }
            }
            piece.setLayoutX(x);
            piece.setLayoutY(y);
            piece.setManaged(false);
            layer.getChildren().add(piece);

            double ang = RND.nextDouble() * Math.PI * 2;
            double dist = power * (0.45 + RND.nextDouble() * 0.75);
            double dx = Math.cos(ang) * dist, dy = Math.sin(ang) * dist - power * 0.25;
            double ms = 700 + RND.nextDouble() * 600;
            Timeline t = new Timeline(
                    new KeyFrame(Duration.ZERO,
                            new KeyValue(piece.translateXProperty(), 0),
                            new KeyValue(piece.translateYProperty(), 0),
                            new KeyValue(piece.rotateProperty(), 0),
                            new KeyValue(piece.opacityProperty(), 1)),
                    new KeyFrame(Duration.millis(ms * 0.45),
                            new KeyValue(piece.translateXProperty(), dx * 0.8, edu.linkup.utils.Motion.EASE_OUT),
                            new KeyValue(piece.translateYProperty(), dy * 0.8, edu.linkup.utils.Motion.EASE_OUT)),
                    new KeyFrame(Duration.millis(ms),
                            new KeyValue(piece.translateXProperty(), dx, edu.linkup.utils.Motion.EASE_IN),
                            new KeyValue(piece.translateYProperty(), dy + power * 0.55, edu.linkup.utils.Motion.EASE_IN),   // падає
                            new KeyValue(piece.rotateProperty(), (RND.nextBoolean() ? 1 : -1) * (180 + RND.nextDouble() * 360)),
                            new KeyValue(piece.opacityProperty(), 0, edu.linkup.utils.Motion.EASE_IN)));
            t.setOnFinished(e -> cleanup(layer, piece));
            t.play();
        }
    }

    /** Кільце, що розходиться від точки. */
    public static void ring(Pane layer, double x, double y, Color color, double maxRadius, double ms) {
        if (Motion.reduced()) return;
        Circle ring = new Circle(maxRadius);
        ring.setFill(Color.TRANSPARENT);
        ring.setStroke(color);
        ring.setStrokeWidth(3);
        ring.setLayoutX(x);
        ring.setLayoutY(y);
        ring.setManaged(false);
        ring.setScaleX(0.1);
        ring.setScaleY(0.1);
        layer.getChildren().add(ring);
        ScaleTransition s = new ScaleTransition(Duration.millis(ms), ring);
        s.setToX(1);
        s.setToY(1);
        s.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);
        FadeTransition f = new FadeTransition(Duration.millis(ms), ring);
        f.setFromValue(0.9);
        f.setToValue(0);
        Timeline w = new Timeline(new KeyFrame(Duration.millis(ms), new KeyValue(ring.strokeWidthProperty(), 0.5)));
        ParallelTransition p = new ParallelTransition(s, f, w);
        p.setOnFinished(e -> cleanup(layer, ring));
        p.play();
    }

    /** Символ (♥, ✦, z…) спливає вгору з легким погойдуванням і зникає. */
    public static void floatUp(Pane layer, double x, double y, String glyph, Color color, double size) {
        if (Motion.reduced()) return;
        // Символи-«емодзі» (♥, ✦) малюємо векторними іконками LinkUp, звичайний текст (+1) — текстом
        String icon = LuIcons.forEmoji(glyph);
        Node t;
        if (icon != null) {
            Node n = LuIcons.icon(icon, size * 1.2, color);
            n.setLayoutX(x - size * 0.6);
            n.setLayoutY(y - size);
            t = n;
        } else {
            Text tx = new Text(glyph);
            tx.setFont(Font.font("System", FontWeight.BOLD, size));
            tx.setFill(color);
            tx.setLayoutX(x - size / 3);
            tx.setLayoutY(y);
            t = tx;
        }
        t.setManaged(false);
        t.setOpacity(0);
        layer.getChildren().add(t);
        double drift = (RND.nextDouble() - 0.5) * 40;
        double ms = 900 + RND.nextDouble() * 400;
        TranslateTransition up = new TranslateTransition(Duration.millis(ms), t);
        up.setByY(-50 - RND.nextDouble() * 30);
        up.setByX(drift);
        up.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);
        Timeline fade = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(t.opacityProperty(), 0)),
                new KeyFrame(Duration.millis(ms * 0.2), new KeyValue(t.opacityProperty(), 1)),
                new KeyFrame(Duration.millis(ms), new KeyValue(t.opacityProperty(), 0)));
        ScaleTransition sc = new ScaleTransition(Duration.millis(ms), t);
        sc.setFromX(0.6);
        sc.setFromY(0.6);
        sc.setToX(1.15);
        sc.setToY(1.15);
        ParallelTransition p = new ParallelTransition(up, fade, sc);
        p.setOnFinished(e -> cleanup(layer, t));
        p.play();
    }

    public static final Color[] FIRE = {Color.web("#ffcf5c"), Color.web("#ff9f43"), Color.web("#ff6a2b"), Color.web("#ff4757"), Color.web("#fff3b0")};
    public static final Color[] LINKS = {Color.web("#a29bfe"), Color.web("#6c5ce7"), Color.web("#00cec9"), Color.web("#81ecec"), Color.web("#dfe6ff")};
    public static final Color[] PARTY = {Color.web("#6c5ce7"), Color.web("#00b894"), Color.web("#fdcb6e"), Color.web("#e17055"), Color.web("#74b9ff"), Color.web("#fd79a8")};
}
