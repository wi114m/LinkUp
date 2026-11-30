package edu.linkup.utils;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.RotateTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.effect.DropShadow;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;

/**
 * Тотем пари — маленька істота LinkUp, що росте від спільних днів стріку.
 * Малюється векторно (без картинок) у полі 100×100 і масштабується до потрібного розміру.
 *
 * species 0..4 — вид (Іскра, Крапля, Паросток, Зірочка, Кристал), stage 0..6 — яйце → легенда,
 * mood — настрій: HAPPY (сьогодні обидва написали), WAITING (вогник під загрозою), SLEEP (стріку немає).
 */
public class TotemView extends StackPane {

    public enum Mood { HAPPY, WAITING, SLEEP }

    public static final int SPECIES_COUNT = 5;

    private static final String[][] PALETTE = {
            {"#ffd27a", "#ff7a3d", "#ff4f2b"},   // Іскра
            {"#8ef0e0", "#4aa8f0", "#2f6fd6"},   // Крапля
            {"#c6f27a", "#6cc24a", "#3d8f2f"},   // Паросток
            {"#ffe39a", "#ffb35c", "#f7797d"},   // Зірочка
            {"#e3b8ff", "#a974f5", "#6f45c9"},   // Кристал
    };

    private final List<Animation> anims = new ArrayList<>();
    private final Group art = new Group();
    private final boolean animated;

    public TotemView(double size, int species, int stage, Mood mood, boolean animated) {
        this.animated = animated && !Motion.reduced();
        setMinSize(size, size);
        setPrefSize(size, size);
        setMaxSize(size, size);
        setPickOnBounds(false);
        int sp = Math.floorMod(species, SPECIES_COUNT);
        if (stage <= 0) drawEgg(sp);
        else drawCreature(sp, Math.min(6, stage), mood);
        Group holder = new Group(art);
        double k = size / 100.0;
        art.setScaleX(k);
        art.setScaleY(k);
        getChildren().add(holder);
        // Прибрали з екрана (закрили картку, перемалювали список) — зупиняємо анімації
        sceneProperty().addListener((o, was, now) -> { if (was != null && now == null) stop(); });
    }

    private static Color c(String hex) { return Color.web(hex); }

    private static LinearGradient bodyFill(int sp, boolean sleepy) {
        String[] p = PALETTE[sp];
        Color top = c(p[0]), mid = c(p[1]), bot = c(p[2]);
        if (sleepy) { top = top.desaturate(); mid = mid.desaturate(); bot = bot.desaturate(); }
        return new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, top), new Stop(0.55, mid), new Stop(1, bot));
    }

    // ───────────────────────── яйце ─────────────────────────

    private void drawEgg(int sp) {
        Ellipse shadow = new Ellipse(50, 90, 22, 5);
        shadow.setFill(Color.rgb(0, 0, 0, 0.18));
        shadow.setEffect(new GaussianBlur(3));

        Ellipse egg = new Ellipse(50, 56, 26, 32);
        egg.setFill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#fffdf6")), new Stop(1, Color.web("#efe6d2"))));
        egg.setStroke(Color.rgb(0, 0, 0, 0.08));

        Group spots = new Group();
        double[][] pos = {{40, 44, 5}, {60, 52, 6.5}, {46, 68, 4.5}, {62, 72, 3.5}, {52, 36, 3}};
        for (double[] p : pos) {
            Circle s = new Circle(p[0], p[1], p[2]);
            s.setFill(c(PALETTE[sp][1]).deriveColor(0, 1, 1, 0.75));
            spots.getChildren().add(s);
        }
        SVGPath crack = new SVGPath();
        crack.setContent("M36 50 L42 46 L46 52 L52 45 L57 51 L63 47");
        crack.setFill(Color.TRANSPARENT);
        crack.setStroke(Color.rgb(90, 70, 50, 0.55));
        crack.setStrokeWidth(1.4);
        crack.setStrokeLineCap(StrokeLineCap.ROUND);

        Ellipse shine = new Ellipse(40, 40, 6, 10);
        shine.setFill(Color.rgb(255, 255, 255, 0.7));
        shine.setRotate(-20);

        Group eggGroup = new Group(egg, spots, crack, shine);
        art.getChildren().addAll(shadow, eggGroup);

        if (animated) {
            RotateTransition wobble = new RotateTransition(edu.linkup.utils.Motion.T_BASE, eggGroup);
            wobble.setFromAngle(-6);
            wobble.setToAngle(6);
            wobble.setAutoReverse(true);
            wobble.setCycleCount(6);
            Timeline loop = new Timeline(new KeyFrame(Duration.seconds(3.2), e -> {
                eggGroup.setRotate(0);
                wobble.playFromStart();
            }));
            loop.setCycleCount(Animation.INDEFINITE);
            start(loop);
            anims.add(wobble);
        }
    }

    // ───────────────────────── істота ─────────────────────────

    private void drawCreature(int sp, int stage, Mood mood) {
        boolean sleepy = mood == Mood.SLEEP;
        double r = 20 + stage * 2.6;                 // росте з етапом
        double cx = 50, cy = 60 - stage * 0.8;
        double ry = r * 0.93;

        // Аура для старших етапів
        if (stage >= 5) {
            Circle aura = new Circle(cx, cy, r + 14);
            aura.setFill(new RadialGradient(0, 0, cx, cy, r + 14, false, CycleMethod.NO_CYCLE,
                    new Stop(0.55, c(PALETTE[sp][1]).deriveColor(0, 1, 1, sleepy ? 0.08 : 0.35)),
                    new Stop(1, Color.TRANSPARENT)));
            art.getChildren().add(aura);
            if (animated && !sleepy) pulse(aura, 1.0, 1.08, 1400);
        }

        Ellipse shadow = new Ellipse(cx, cy + ry + 6, r * 0.8, 4.5);
        shadow.setFill(Color.rgb(0, 0, 0, 0.18));
        shadow.setEffect(new GaussianBlur(3));
        art.getChildren().add(shadow);

        Group creature = new Group();

        // Хвостик / крильця (етап 4+)
        if (stage >= 4) {
            for (int side : new int[]{-1, 1}) {
                SVGPath wing = new SVGPath();
                wing.setContent("M0 0 C 10 -14, 24 -10, 22 4 C 16 2, 8 6, 0 8 Z");
                wing.setFill(bodyFill(sp, sleepy));
                wing.setOpacity(0.9);
                wing.setScaleX(side);
                wing.setLayoutX(cx + side * (r - 4));
                wing.setLayoutY(cy - 2);
                creature.getChildren().add(wing);
                if (animated && !sleepy) {
                    RotateTransition flap = new RotateTransition(edu.linkup.utils.Motion.T_SLOW, wing);
                    flap.setFromAngle(-side * 6);
                    flap.setToAngle(side * 10);
                    flap.setAutoReverse(true);
                    flap.setCycleCount(Animation.INDEFINITE);
                    start(flap);
                }
            }
        }

        // Ручки (етап 3+)
        if (stage >= 3) {
            for (int side : new int[]{-1, 1}) {
                Ellipse arm = new Ellipse(cx + side * (r - 1), cy + ry * 0.3, 5, 7.5);
                arm.setFill(c(PALETTE[sp][2]).deriveColor(0, sleepy ? 0.4 : 1, 1, 1));
                arm.setRotate(side * 25);
                creature.getChildren().add(arm);
                if (animated && side == 1 && mood == Mood.HAPPY) {
                    RotateTransition wave = new RotateTransition(edu.linkup.utils.Motion.T_MEDIUM, arm);
                    wave.setFromAngle(25);
                    wave.setToAngle(-15);
                    wave.setAutoReverse(true);
                    wave.setCycleCount(4);
                    Timeline loop = new Timeline(new KeyFrame(Duration.seconds(4.5), e -> wave.playFromStart()));
                    loop.setCycleCount(Animation.INDEFINITE);
                    start(loop);
                    anims.add(wave);
                }
            }
        }

        // Тіло
        Ellipse body = new Ellipse(cx, cy, r, ry);
        body.setFill(bodyFill(sp, sleepy));
        body.setEffect(new DropShadow(6, Color.rgb(0, 0, 0, 0.15)));
        Ellipse belly = new Ellipse(cx, cy + ry * 0.35, r * 0.55, ry * 0.42);
        belly.setFill(Color.rgb(255, 255, 255, 0.28));
        Ellipse shine = new Ellipse(cx - r * 0.45, cy - ry * 0.45, r * 0.22, ry * 0.14);
        shine.setFill(Color.rgb(255, 255, 255, 0.55));
        shine.setRotate(-30);

        Node feature = feature(sp, stage, cx, cy - ry, sleepy);
        creature.getChildren().addAll(feature, body, belly, shine);

        // Обличчя
        double eyeDx = r * 0.36, eyeY = cy - ry * 0.12, eyeR = 2.6 + stage * 0.35;
        Group eyes = new Group();
        if (sleepy) {
            for (int side : new int[]{-1, 1}) {
                Arc closed = new Arc(cx + side * eyeDx, eyeY, eyeR + 0.8, eyeR * 0.7, 200, 140);
                closed.setType(ArcType.OPEN);
                closed.setFill(Color.TRANSPARENT);
                closed.setStroke(Color.web("#2d3436"));
                closed.setStrokeWidth(1.6);
                closed.setStrokeLineCap(StrokeLineCap.ROUND);
                eyes.getChildren().add(closed);
            }
        } else {
            for (int side : new int[]{-1, 1}) {
                Ellipse eye = new Ellipse(cx + side * eyeDx, eyeY, eyeR, eyeR * 1.2);
                eye.setFill(Color.web("#2d3436"));
                Circle glint = new Circle(cx + side * eyeDx + eyeR * 0.35, eyeY - eyeR * 0.45, eyeR * 0.38);
                glint.setFill(Color.WHITE);
                eyes.getChildren().addAll(eye, glint);
            }
        }
        creature.getChildren().add(eyes);

        // Рум'янець (етап 2+)
        if (stage >= 2 && !sleepy) {
            for (int side : new int[]{-1, 1}) {
                Ellipse blush = new Ellipse(cx + side * (eyeDx + 4.5), eyeY + 6, 3.6, 2.2);
                blush.setFill(Color.web("#ff7b9c", 0.55));
                creature.getChildren().add(blush);
            }
        }

        Node mouth;
        if (mood == Mood.HAPPY) {
            Arc smile = new Arc(cx, eyeY + 6, 4.2, 3.6, 200, 140);
            smile.setType(ArcType.OPEN);
            smile.setFill(Color.TRANSPARENT);
            smile.setStroke(Color.web("#2d3436"));
            smile.setStrokeWidth(1.6);
            smile.setStrokeLineCap(StrokeLineCap.ROUND);
            mouth = smile;
        } else if (mood == Mood.WAITING) {
            Ellipse o = new Ellipse(cx, eyeY + 8, 2, 2.4);
            o.setFill(Color.web("#2d3436"));
            mouth = o;
            // крапелька хвилювання
            SVGPath drop = new SVGPath();
            drop.setContent("M0 -5 C2 -2 3 0 3 1.5 C3 3.3 1.6 4.5 0 4.5 C-1.6 4.5 -3 3.3 -3 1.5 C-3 0 -2 -2 0 -5 Z");
            drop.setFill(Color.web("#7ec8ff"));
            drop.setLayoutX(cx + r * 0.72);
            drop.setLayoutY(cy - ry * 0.55);
            creature.getChildren().add(drop);
        } else {
            Line flat = new Line(cx - 2.5, eyeY + 8, cx + 2.5, eyeY + 8);
            flat.setStroke(Color.web("#2d3436"));
            flat.setStrokeWidth(1.4);
            flat.setStrokeLineCap(StrokeLineCap.ROUND);
            mouth = flat;
        }
        creature.getChildren().add(mouth);

        // Корона-німб (етап 5+)
        if (stage >= 5) {
            Ellipse halo = new Ellipse(cx, cy - ry - 13, r * 0.42, 3.4);
            halo.setFill(Color.TRANSPARENT);
            halo.setStroke(Color.web(stage >= 6 ? "#ffe066" : "#ffffff", sleepy ? 0.4 : 0.95));
            halo.setStrokeWidth(2.2);
            halo.setEffect(new DropShadow(6, Color.web("#ffe066", 0.8)));
            creature.getChildren().add(halo);
        }

        art.getChildren().add(creature);

        // Іскорки навколо легенди
        if (stage >= 6 && !sleepy) {
            Group orbit = new Group();
            for (int i = 0; i < 4; i++) {
                double a = Math.toRadians(i * 90);
                // іскорка — векторний гліф LinkUp (не системний символ)
                SVGPath star = new SVGPath();
                star.setContent(LuIcons.pathData("sparkle") != null ? LuIcons.pathData("sparkle") : "M12 2l2.4 7.6L22 12l-7.6 2.4L12 22l-2.4-7.6L2 12l7.6-2.4z");
                star.setFill(Color.web("#ffe066"));
                star.setScaleX(0.42);
                star.setScaleY(0.42);
                star.setLayoutX(cx + Math.cos(a) * (r + 13) - 12);
                star.setLayoutY(cy + Math.sin(a) * (r + 13) - 12);
                orbit.getChildren().add(star);
            }
            art.getChildren().add(orbit);
            if (animated) {
                RotateTransition spin = new RotateTransition(Duration.seconds(9), orbit);
                spin.setByAngle(360);
                spin.setInterpolator(Interpolator.LINEAR);
                spin.setCycleCount(Animation.INDEFINITE);
                start(spin);
            }
        }

        // Zz для сплячого
        if (sleepy) {
            Text z = new Text("z z");
            z.setFont(Font.font("System", FontWeight.BOLD, 10));
            z.setFill(Color.web("#a0a8b8"));
            z.setX(cx + r * 0.55);
            z.setY(cy - ry - 2);
            art.getChildren().add(z);
            if (animated) {
                TranslateTransition up = new TranslateTransition(Duration.millis(1800), z);
                up.setFromY(4);
                up.setToY(-4);
                up.setAutoReverse(true);
                up.setCycleCount(Animation.INDEFINITE);
                start(up);
            }
        }

        if (animated) {
            if (sleepy) {
                pulse(creature, 1.0, 1.04, 1800);
            } else {
                TranslateTransition bob = new TranslateTransition(Duration.millis(mood == Mood.HAPPY ? 900 : 1300), creature);
                bob.setFromY(1.5);
                bob.setToY(-2.5);
                bob.setAutoReverse(true);
                bob.setCycleCount(Animation.INDEFINITE);
                bob.setInterpolator(edu.linkup.utils.Motion.EASE_IN_OUT);
                start(bob);
                // кліпання
                Timeline blink = new Timeline(
                        new KeyFrame(Duration.ZERO, new KeyValue(eyes.scaleYProperty(), 1)),
                        new KeyFrame(Duration.millis(3300), new KeyValue(eyes.scaleYProperty(), 1)),
                        new KeyFrame(Duration.millis(3380), new KeyValue(eyes.scaleYProperty(), 0.1)),
                        new KeyFrame(Duration.millis(3460), new KeyValue(eyes.scaleYProperty(), 1)));
                blink.setCycleCount(Animation.INDEFINITE);
                start(blink);
            }
        }
    }

    /** Відмітна риса виду над головою; більшає з етапом. */
    private Node feature(int sp, int stage, double x, double topY, boolean sleepy) {
        double k = 0.75 + stage * 0.12;
        Group g = new Group();
        Color main = c(PALETTE[sp][2]).deriveColor(0, sleepy ? 0.4 : 1, 1, 1);
        Color light = c(PALETTE[sp][0]).deriveColor(0, sleepy ? 0.4 : 1, 1, 1);
        switch (sp) {
            case 0 -> {                      // Іскра — вогняний чубчик
                SVGPath outer = new SVGPath();
                outer.setContent("M0 6 C-10 -2 -6 -14 -2 -22 C0 -14 4 -16 3 -26 C12 -16 12 -2 0 6 Z");
                outer.setFill(new LinearGradient(0, 1, 0, 0, true, CycleMethod.NO_CYCLE, new Stop(0, main), new Stop(1, light)));
                SVGPath inner = new SVGPath();
                inner.setContent("M0 5 C-4 0 -2 -6 0 -10 C3 -6 4 0 0 5 Z");
                inner.setFill(Color.web("#fff3b0", sleepy ? 0.5 : 0.95));
                g.getChildren().addAll(outer, inner);
                if (animated && !sleepy) {
                    ScaleTransition flick = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, outer);
                    flick.setFromY(1);
                    flick.setToY(1.12);
                    flick.setAutoReverse(true);
                    flick.setCycleCount(Animation.INDEFINITE);
                    start(flick);
                }
            }
            case 1 -> {                      // Крапля — краплинка-чубчик
                SVGPath drop = new SVGPath();
                drop.setContent("M0 -24 C6 -14 9 -8 6 -2 C3 3 -3 3 -6 -2 C-9 -8 -6 -14 0 -24 Z");
                drop.setFill(new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE, new Stop(0, light), new Stop(1, main)));
                g.getChildren().add(drop);
            }
            case 2 -> {                      // Паросток — стеблинка з листочками
                Line stem = new Line(0, 4, 0, -14);
                stem.setStroke(main.darker());
                stem.setStrokeWidth(2);
                Ellipse l1 = new Ellipse(-6, -15, 7, 3.6);
                l1.setRotate(-30);
                l1.setFill(light);
                Ellipse l2 = new Ellipse(6, -18, 7, 3.6);
                l2.setRotate(30);
                l2.setFill(main);
                g.getChildren().addAll(stem, l1, l2);
            }
            case 3 -> {                      // Зірочка — антенка з зіркою
                Line ant = new Line(0, 4, 0, -14);
                ant.setStroke(main);
                ant.setStrokeWidth(1.8);
                Polygon star = new Polygon();
                for (int i = 0; i < 10; i++) {
                    double a = Math.toRadians(-90 + i * 36), rr = i % 2 == 0 ? 7 : 3;
                    star.getPoints().addAll(Math.cos(a) * rr, -18 + Math.sin(a) * rr);
                }
                star.setFill(Color.web(sleepy ? "#d9cf9a" : "#ffe066"));
                star.setEffect(new DropShadow(4, Color.web("#ffe066", sleepy ? 0.2 : 0.8)));
                g.getChildren().addAll(ant, star);
            }
            default -> {                     // Кристал — кристалічні ріжки
                for (int side : new int[]{-1, 1}) {
                    Polygon horn = new Polygon(side * 4.0, 6.0, side * 14.0, 4.0, side * 11.0, -16.0);
                    horn.setFill(new LinearGradient(0, 1, 0, 0, true, CycleMethod.NO_CYCLE, new Stop(0, main), new Stop(1, light)));
                    horn.setStroke(Color.rgb(255, 255, 255, 0.5));
                    horn.setStrokeWidth(0.8);
                    g.getChildren().add(horn);
                }
            }
        }
        g.setScaleX(k);
        g.setScaleY(k);
        g.setLayoutX(x);
        g.setLayoutY(topY + 3);
        return g;
    }

    private void pulse(Node n, double from, double to, double ms) {
        ScaleTransition s = new ScaleTransition(Duration.millis(ms), n);
        s.setFromX(from); s.setFromY(from);
        s.setToX(to); s.setToY(to);
        s.setAutoReverse(true);
        s.setCycleCount(Animation.INDEFINITE);
        s.setInterpolator(edu.linkup.utils.Motion.EASE_IN_OUT);
        start(s);
    }

    private void start(Animation a) {
        anims.add(a);
        a.play();
    }

    /** Зупинити всі анімації (коли картку закрито). */
    public void stop() {
        for (Animation a : anims) {
            try { a.stop(); } catch (Exception ignored) {}
        }
        anims.clear();
    }

    public static Mood moodOf(edu.linkup.model.Streak s) {
        if (s == null || !s.visible()) return Mood.SLEEP;
        return s.todayDone() ? Mood.HAPPY : Mood.WAITING;
    }
}
