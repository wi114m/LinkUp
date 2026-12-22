package edu.linkup.utils;

import edu.linkup.model.ProfileStyle;
import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.control.Tooltip;
import javafx.scene.effect.BlendMode;
import javafx.scene.effect.DropShadow;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.effect.Glow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Оформлення профілю: градієнт і шрифт імені, рамки аватара, ефекти банера, емодзі-статус,
 * рухомі аватари. Усе малюється векторно; анімації грають лише поки вузол у сцені
 * і вимикаються при «зменшенні руху» ({@link Motion#reduced()}).
 */
public final class ProfileDecor {

    public static final Color DEFAULT = Color.web(edu.linkup.utils.Design.ACCENT);
    private static final Random RND = new Random();

    private ProfileDecor() {}

    // ───────────────────────── медіа ─────────────────────────

    /** GIF / WebP — рухома картинка. */
    public static boolean isAnimated(String url) {
        return url != null && url.toLowerCase().matches(".*\\.(gif|webp)(\\?.*)?$");
    }

    /**
     * Адреса для маленьких аватарів у списках. Раніше тут був перший кадр, який вирізав Cloudinary;
     * сховище LinkUp трансформацій не вміє, тож беремо файл як є (ImagePattern і так показує один кадр),
     * а зменшує його сам клієнт під час декодування.
     */
    public static String staticUrl(String url) {
        return url;
    }

    /** Рухомий аватар: ImageView у заокругленому квадраті (ImagePattern GIF не анімує). */
    public static ImageView animatedAvatar(Image img, double radius) {
        ImageView v = new ImageView(img);
        v.setFitWidth(radius * 2);
        v.setFitHeight(radius * 2);
        v.setPreserveRatio(false);
        v.setSmooth(true);
        v.setClip(new Squircle(radius, radius, radius));
        v.setMouseTransparent(true);
        return v;
    }

    // ───────────────────────── кольори ─────────────────────────

    /** Два кольори оформлення: градієнт імені → акцент → аура → стандартний. */
    public static Color[] palette(ProfileStyle s, String aura) {
        Color a = parse(aura, DEFAULT);
        if (s == null) return new Color[]{a, a.deriveColor(30, 1, 1.1, 1)};
        if (s.hasGradient()) return new Color[]{parse(s.getGradientFrom(), a), parse(s.getGradientTo(), a)};
        Color acc = parse(s.getAccent(), a);
        return new Color[]{acc, acc.deriveColor(35, 1, 1.15, 1)};
    }

    public static Color parse(String hex, Color fallback) {
        if (hex == null || hex.isBlank()) return fallback;
        try { return Color.web(hex); } catch (Exception e) { return fallback; }
    }

    public static String hex(Color c) {
        return String.format("#%02x%02x%02x", (int) Math.round(c.getRed() * 255),
                (int) Math.round(c.getGreen() * 255), (int) Math.round(c.getBlue() * 255));
    }

    // ───────────────────────── ім'я ─────────────────────────

    /** CSS-родина шрифту для id (null — стандартний). */
    public static String fontFamily(String id) {
        if (id == null) return null;
        return switch (id) {
            case "rounded" -> "Bahnschrift";
            case "serif" -> "Georgia";
            case "mono" -> "Consolas";
            case "display" -> "Orbitron";
            default -> null;
        };
    }

    /**
     * Градієнт і шрифт імені. Inline-стиль (перекриває -fx-text-fill зі стилів класу).
     * baseStyle — інлайн-стиль, який мітка мала до оформлення (може бути null).
     */
    public static void styleName(Labeled label, ProfileStyle s, String baseStyle) {
        StringBuilder css = new StringBuilder(baseStyle == null ? "" : baseStyle);
        if (s != null) {
            if (s.hasGradient()) {
                css.append("-fx-text-fill: linear-gradient(to right, ").append(s.getGradientFrom())
                        .append(", ").append(s.getGradientTo()).append(");");
            }
            String fam = fontFamily(s.getNameFont());
            if (fam != null) css.append("-fx-font-family: '").append(fam).append("';");
        }
        label.setStyle(css.toString());
    }

    // ───────────────────────── емодзі-статус і значок ─────────────────────────

    /** Варіанти емодзі-статусу: реакції LinkUp + іконки, що мають емодзі-відповідник. */
    public static List<String> statusChoices() {
        List<String> out = new ArrayList<>(LuEmoji.order());
        for (String e : List.of("⭐", "🌙", "☀️", "🚀", "🎵", "☕", "🌿", "⚡", "💎", "🌸", "🐾", "❄️", "✈️", "📚", "🎁", "🎧")) {
            if (LuIcons.forEmoji(e) != null && !out.contains(e)) out.add(e);
        }
        return out;
    }

    /** Емодзі-статус біля імені. */
    public static Node emojiStatus(String emoji, double size, Paint tint) {
        if (emoji == null || emoji.isBlank()) return null;
        if (LuEmoji.supported(emoji)) return LuEmoji.node(emoji, size);
        String icon = LuIcons.forEmoji(emoji);
        if (icon != null) return LuIcons.icon(icon, size, tint != null ? tint : DEFAULT);
        Label l = new Label(emoji);
        l.setStyle("-fx-font-size: " + Math.round(size * 0.85) + "px;");
        return l;
    }

    // ───────────────────────── рамки аватара ─────────────────────────

    /** Назва рамки для інтерфейсу. */
    public static String frameIcon(String id) {
        return switch (id) {
            case "glow" -> "sun";
            case "neon" -> "bolt";
            case "rainbow" -> "palette";
            case "aurora" -> "sparkle";
            case "orbit" -> "rocket";
            case "pulse" -> "heart";
            default -> "close";
        };
    }

    /**
     * Анімована рамка навколо аватара радіуса r (поверх стандартного кільця).
     * Повертає вузол фіксованого розміру (r+12)*2, центр — центр аватара; null для "none".
     */
    public static Node frame(String id, double r, Color c1, Color c2) {
        if (id == null || id.equals("none")) return null;
        double ring = r + 3;
        Group g = new Group();
        List<Animation> anims = new ArrayList<>();
        switch (id) {
            case "glow" -> {
                Squircle c = ring(ring, c1, 3);
                DropShadow ds = new DropShadow(14, c1);
                ds.setSpread(0.25);
                c.setEffect(ds);
                g.getChildren().add(c);
                anims.add(loop(2400, true,
                        new KeyValue(ds.radiusProperty(), 8, edu.linkup.utils.Motion.EASE_IN_OUT),
                        new KeyValue(ds.radiusProperty(), 24, edu.linkup.utils.Motion.EASE_IN_OUT)));
            }
            case "neon" -> {
                Squircle c = ring(ring, null, 3.2);
                c.setEffect(new DropShadow(12, c1));
                g.getChildren().add(c);
                anims.add(spinStroke(c, 3600, 1, c1, c2, c1.deriveColor(0, 1, 1.3, 1)));
            }
            case "rainbow" -> {
                Squircle c = ring(ring, null, 3.6);
                c.setEffect(new Glow(0.35));
                g.getChildren().add(c);
                Color[] hues = new Color[7];
                for (int i = 0; i < hues.length; i++) hues[i] = Color.hsb(i * 60, 0.75, 1);
                anims.add(spinStroke(c, 6000, 1, hues));
            }
            case "aurora" -> {
                Squircle soft1 = ring(ring + 1, null, 6);
                soft1.setEffect(new GaussianBlur(7));
                Squircle soft2 = ring(ring + 1, null, 5);
                soft2.setEffect(new GaussianBlur(6));
                soft2.setBlendMode(BlendMode.SCREEN);
                Squircle crisp = ring(ring, c1.interpolate(c2, 0.5), 1.6);
                crisp.setOpacity(0.85);
                g.getChildren().addAll(soft1, soft2, crisp);
                anims.add(spinStroke(soft1, 7000, 1, c1, Color.TRANSPARENT, c2));
                anims.add(spinStroke(soft2, 5200, -1, c2, Color.TRANSPARENT, c1));
            }
            case "orbit" -> {
                Squircle track = ring(ring + 3, c1, 1.4);
                track.setOpacity(0.55);
                track.getStrokeDashArray().addAll(2.0, 5.0);
                Group sats = new Group();
                double[][] dots = {{0, 3.6}, {130, 2.6}, {235, 2.0}};
                for (int i = 0; i < dots.length; i++) {
                    Circle d = new Circle(dots[i][1], i % 2 == 0 ? c1 : c2);
                    anims.add(aroundSquare(d, ring + 3, dots[i][0], 8000));
                    d.setEffect(new DropShadow(6, i % 2 == 0 ? c1 : c2));
                    sats.getChildren().add(d);
                }
                g.getChildren().addAll(track, sats);
            }
            case "pulse" -> {
                Squircle base = ring(ring, c1, 2.6);
                g.getChildren().add(base);
                for (int i = 0; i < 2; i++) {
                    Squircle wave = ring(ring, c2, 2);
                    wave.setOpacity(0);
                    g.getChildren().add(0, wave);
                    Timeline t = new Timeline(
                            new KeyFrame(Duration.ZERO,
                                    new KeyValue(wave.scaleXProperty(), 1), new KeyValue(wave.scaleYProperty(), 1),
                                    new KeyValue(wave.opacityProperty(), 0.8)),
                            new KeyFrame(Duration.millis(2200),
                                    new KeyValue(wave.scaleXProperty(), 1.32, edu.linkup.utils.Motion.EASE_OUT),
                                    new KeyValue(wave.scaleYProperty(), 1.32, edu.linkup.utils.Motion.EASE_OUT),
                                    new KeyValue(wave.opacityProperty(), 0, edu.linkup.utils.Motion.EASE_OUT)));
                    t.setCycleCount(Animation.INDEFINITE);
                    t.setDelay(Duration.millis(i * 1100));
                    anims.add(t);
                }
            }
            default -> { return null; }
        }
        double side = (r + 12) * 2;
        StackPane box = new StackPane(g);
        box.setMinSize(side, side);
        box.setPrefSize(side, side);
        box.setMaxSize(side, side);
        box.setMouseTransparent(true);
        box.getStyleClass().add("profile-frame");
        playWhileShowing(box, anims.toArray(new Animation[0]));
        return box;
    }

    private static Squircle ring(double radius, Color stroke, double width) {
        Squircle c = new Squircle(radius);
        c.setFill(null);
        c.setStroke(stroke);
        c.setStrokeWidth(width);
        c.setStrokeLineCap(StrokeLineCap.ROUND);
        return c;
    }

    /** Перелив біжить по рамці: крутиться градієнт, а сама рамка стоїть (квадрат крутити не можна). */
    private static Timeline spinStroke(Squircle c, double ms, int dir, Color... colors) {
        List<Stop> stops = new ArrayList<>();
        for (int i = 0; i < colors.length; i++) stops.add(new Stop(i / (double) (colors.length - 1), colors[i]));
        return turn(ms, dir, deg -> {
            double x = Math.cos(Math.toRadians(deg)) / 2, y = Math.sin(Math.toRadians(deg)) / 2;
            c.setStroke(new LinearGradient(0.5 - x, 0.5 - y, 0.5 + x, 0.5 + y, true, CycleMethod.NO_CYCLE, stops));
        });
    }

    /** Крапка летить уздовж заокругленого квадрата зі стороною 2r. */
    private static Timeline aroundSquare(Circle dot, double r, double startDeg, double ms) {
        return turn(ms, 1, deg -> {
            double a = Math.toRadians(startDeg + deg), cos = Math.cos(a), sin = Math.sin(a);
            double k = r / Math.pow(Math.pow(Math.abs(cos), 5) + Math.pow(Math.abs(sin), 5), 0.2);
            dot.setCenterX(cos * k);
            dot.setCenterY(sin * k);
        });
    }

    private static Timeline turn(double ms, int dir, java.util.function.DoubleConsumer onAngle) {
        javafx.beans.property.DoubleProperty angle = new javafx.beans.property.SimpleDoubleProperty();
        angle.addListener((o, a, b) -> onAngle.accept(b.doubleValue()));
        onAngle.accept(0);
        Timeline t = new Timeline(new KeyFrame(Duration.millis(ms), new KeyValue(angle, 360 * dir, Interpolator.LINEAR)));
        t.setCycleCount(Animation.INDEFINITE);
        return t;
    }

    private static Timeline loop(double ms, boolean reverse, KeyValue from, KeyValue to) {
        Timeline t = new Timeline(new KeyFrame(Duration.ZERO, from), new KeyFrame(Duration.millis(ms), to));
        t.setCycleCount(Animation.INDEFINITE);
        t.setAutoReverse(reverse);
        return t;
    }

    // ───────────────────────── ефекти банера ─────────────────────────

    public static String effectIcon(String id) {
        return switch (id) {
            case "stars" -> "star";
            case "snow" -> "snow";
            case "bubbles" -> "cloud";
            case "sparkles" -> "sparkle";
            case "aurora" -> "moon";
            default -> "close";
        };
    }

    /** Шар ефекту поверх банера w×h (не перехоплює мишу). null для "none". */
    public static Pane bannerEffect(String id, double w, double h, Color c1, Color c2) {
        if (id == null || id.equals("none")) return null;
        Pane p = new Pane();
        p.setMouseTransparent(true);
        p.setPrefSize(w, h);
        p.setMinSize(w, h);
        p.setMaxSize(w, h);
        p.setClip(new Rectangle(w, h));
        p.getStyleClass().add("banner-effect");
        List<Animation> anims = new ArrayList<>();
        switch (id) {
            case "stars" -> {
                for (int i = 0; i < 28; i++) {
                    Circle s = new Circle(0.6 + RND.nextDouble() * 1.2, Color.WHITE);
                    s.setCenterX(RND.nextDouble() * w);
                    s.setCenterY(RND.nextDouble() * h);
                    s.setOpacity(0.3 + RND.nextDouble() * 0.6);
                    if (RND.nextInt(5) == 0) s.setEffect(new DropShadow(4, Color.WHITE));
                    p.getChildren().add(s);
                    Timeline t = loop(1200 + RND.nextDouble() * 1800, true,
                            new KeyValue(s.opacityProperty(), 0.15, edu.linkup.utils.Motion.EASE_IN_OUT),
                            new KeyValue(s.opacityProperty(), 1, edu.linkup.utils.Motion.EASE_IN_OUT));
                    t.setDelay(Duration.millis(RND.nextDouble() * 2000));
                    anims.add(t);
                }
            }
            case "snow" -> {
                for (int i = 0; i < 34; i++) {
                    Circle f = new Circle(0.8 + RND.nextDouble() * 1.8, Color.web("#ffffff", 0.55 + RND.nextDouble() * 0.4));
                    double x = RND.nextDouble() * w;
                    f.setCenterX(x);
                    f.setCenterY(-6);
                    p.getChildren().add(f);
                    double ms = 5000 + RND.nextDouble() * 5000, drift = (RND.nextDouble() - 0.5) * 40;
                    Timeline t = new Timeline(
                            new KeyFrame(Duration.ZERO, new KeyValue(f.translateYProperty(), 0), new KeyValue(f.translateXProperty(), 0)),
                            new KeyFrame(Duration.millis(ms * 0.5), new KeyValue(f.translateXProperty(), drift, edu.linkup.utils.Motion.EASE_IN_OUT)),
                            new KeyFrame(Duration.millis(ms), new KeyValue(f.translateYProperty(), h + 12, Interpolator.LINEAR),
                                    new KeyValue(f.translateXProperty(), 0, edu.linkup.utils.Motion.EASE_IN_OUT)));
                    t.setCycleCount(Animation.INDEFINITE);
                    t.jumpTo(Duration.millis(RND.nextDouble() * ms));   // одразу «посередині» падіння
                    anims.add(t);
                    if (Motion.reduced()) f.setTranslateY(RND.nextDouble() * h);
                }
            }
            case "bubbles" -> {
                for (int i = 0; i < 14; i++) {
                    double r = 3 + RND.nextDouble() * 7;
                    Circle b = new Circle(r);
                    b.setFill(new RadialGradient(0, 0, 0.35, 0.35, 0.7, true, CycleMethod.NO_CYCLE,
                            new Stop(0, Color.web("#ffffff", 0.35)), new Stop(1, Color.web("#ffffff", 0.04))));
                    b.setStroke(Color.web("#ffffff", 0.45));
                    b.setStrokeWidth(0.8);
                    b.setCenterX(RND.nextDouble() * w);
                    b.setCenterY(h + r);
                    p.getChildren().add(b);
                    double ms = 6000 + RND.nextDouble() * 5000;
                    Timeline t = new Timeline(
                            new KeyFrame(Duration.ZERO, new KeyValue(b.translateYProperty(), 0), new KeyValue(b.translateXProperty(), 0)),
                            new KeyFrame(Duration.millis(ms * 0.5), new KeyValue(b.translateXProperty(), (RND.nextDouble() - 0.5) * 30, edu.linkup.utils.Motion.EASE_IN_OUT)),
                            new KeyFrame(Duration.millis(ms), new KeyValue(b.translateYProperty(), -(h + 2 * r), edu.linkup.utils.Motion.EASE_IN),
                                    new KeyValue(b.translateXProperty(), 0, edu.linkup.utils.Motion.EASE_IN_OUT)));
                    t.setCycleCount(Animation.INDEFINITE);
                    t.jumpTo(Duration.millis(RND.nextDouble() * ms));
                    anims.add(t);
                    if (Motion.reduced()) b.setTranslateY(-RND.nextDouble() * h);
                }
            }
            case "sparkles" -> {
                for (int i = 0; i < 11; i++) {
                    Polygon s = sparkle(3 + RND.nextDouble() * 4);
                    s.setFill(i % 3 == 0 ? c2.deriveColor(0, 0.6, 1.4, 1) : Color.WHITE);
                    s.setEffect(new DropShadow(5, Color.web("#ffffff", 0.8)));
                    s.setLayoutX(RND.nextDouble() * w);
                    s.setLayoutY(RND.nextDouble() * h);
                    s.setScaleX(0);
                    s.setScaleY(0);
                    p.getChildren().add(s);
                    double ms = 1500 + RND.nextDouble() * 1300;
                    Timeline t = new Timeline(
                            new KeyFrame(Duration.ZERO, new KeyValue(s.scaleXProperty(), 0), new KeyValue(s.scaleYProperty(), 0),
                                    new KeyValue(s.rotateProperty(), 0)),
                            new KeyFrame(Duration.millis(ms * 0.5), new KeyValue(s.scaleXProperty(), 1, edu.linkup.utils.Motion.EASE_OUT),
                                    new KeyValue(s.scaleYProperty(), 1, edu.linkup.utils.Motion.EASE_OUT)),
                            new KeyFrame(Duration.millis(ms), new KeyValue(s.scaleXProperty(), 0, edu.linkup.utils.Motion.EASE_IN),
                                    new KeyValue(s.scaleYProperty(), 0, edu.linkup.utils.Motion.EASE_IN), new KeyValue(s.rotateProperty(), 90)),
                            new KeyFrame(Duration.millis(ms + 400 + RND.nextDouble() * 1200)));   // пауза
                    t.setCycleCount(Animation.INDEFINITE);
                    t.setDelay(Duration.millis(RND.nextDouble() * 2500));
                    // нова позиція на кожному циклі
                    t.currentTimeProperty().addListener((o, a, v) -> {
                        if (a != null && v.lessThan(a)) {
                            s.setLayoutX(RND.nextDouble() * w);
                            s.setLayoutY(RND.nextDouble() * h);
                        }
                    });
                    anims.add(t);
                    if (Motion.reduced()) { s.setScaleX(0.8); s.setScaleY(0.8); }
                }
            }
            case "aurora" -> {
                Color[] cs = {c1, c2, c1.interpolate(c2, 0.5).deriveColor(40, 1, 1.2, 1)};
                for (int i = 0; i < 3; i++) {
                    Ellipse e = new Ellipse(w * 0.45, h * 0.32);
                    e.setCenterX(w * (0.2 + 0.3 * i));
                    e.setCenterY(h * (0.35 + 0.15 * (i % 2)));
                    e.setFill(cs[i]);
                    e.setOpacity(0.5);
                    e.setEffect(new GaussianBlur(34));
                    e.setBlendMode(BlendMode.SCREEN);
                    p.getChildren().add(e);
                    Timeline t = loop(6000 + i * 1700, true,
                            new KeyValue(e.translateXProperty(), -w * 0.18, edu.linkup.utils.Motion.EASE_IN_OUT),
                            new KeyValue(e.translateXProperty(), w * 0.18, edu.linkup.utils.Motion.EASE_IN_OUT));
                    Timeline t2 = loop(4200 + i * 900, true,
                            new KeyValue(e.opacityProperty(), 0.25, edu.linkup.utils.Motion.EASE_IN_OUT),
                            new KeyValue(e.opacityProperty(), 0.6, edu.linkup.utils.Motion.EASE_IN_OUT));
                    anims.add(t);
                    anims.add(t2);
                }
            }
            default -> { return null; }
        }
        playWhileShowing(p, anims.toArray(new Animation[0]));
        return p;
    }

    private static Polygon sparkle(double s) {
        Polygon p = new Polygon();
        for (int k = 0; k < 8; k++) {
            double a = Math.toRadians(-90 + k * 45), rr = k % 2 == 0 ? s : s * 0.28;
            p.getPoints().addAll(Math.cos(a) * rr, Math.sin(a) * rr);
        }
        return p;
    }

    // ───────────────────────── життєвий цикл ─────────────────────────

    /** Анімації грають, лише поки вузол у сцені (і якщо не просили менше руху). */
    public static void playWhileShowing(Node n, Animation... anims) {
        if (anims.length == 0) return;
        Runnable sync = () -> {
            boolean on = n.getScene() != null && !Motion.reduced();
            for (Animation a : anims) {
                if (on && a.getStatus() != Animation.Status.RUNNING) a.play();
                else if (!on && a.getStatus() == Animation.Status.RUNNING) a.pause();
            }
        };
        n.sceneProperty().addListener((o, a, b) -> sync.run());
        sync.run();
    }

    /** Емодзі-статус поруч з іменем (null — немає). */
    public static Node nameExtras(ProfileStyle s, double size, Paint tint) {
        if (s == null) return null;
        return emojiStatus(s.getEmojiStatus(), size, tint);
    }
}
