package edu.linkup.utils;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.SequentialTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.scene.Group;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.transform.Rotate;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;

/**
 * Живий логотип LinkUp: бульбашка-повідомлення з орбітою і супутником (як іконка застосунку),
 * але анімований:
 *  • орбіта "малюється" при появі, бульбашка вискакує;
 *  • супутник летить по нахиленій орбіті зі шлейфом і правильно ховається за бульбашкою;
 *  • у бульбашці — три крапки "друкує…";
 *  • від бульбашки розходяться хвилі "сигналу", позаду дихає м'яке світіння.
 *
 * Реакції: {@link #setTyping(boolean)} — пришвидшує крапки й супутник (поки користувач друкує),
 * {@link #burst()} — "відправка": ривок супутника і хвиля (натиснули "Продовжити").
 *
 * Координати малюнка — 140×140 (як у linkup-logo.svg), масштаб задається властивістю size.
 * Кольори — з CSS (styles_auth.css: .emblem-*), тобто підхоплюють акцентний колір теми.
 */
public class LinkUpEmblem extends Pane {

    private static final double CX = 70, CY = 70;
    private static final double ORBIT_RX = 54, ORBIT_RY = 18;
    private static final double ORBIT_ANGLE = Math.toRadians(-25);
    private static final double ORBIT_LEN = 2 * Math.PI * Math.sqrt((ORBIT_RX * ORBIT_RX + ORBIT_RY * ORBIT_RY) / 2);

    /** easeOutBack: трохи перелітає 1.0 і повертається. */
    private static final Interpolator BACK_OUT = edu.linkup.utils.Motion.SPRING;

    private static final int TRAIL = 4;
    private static final double TRAIL_STEP = 0.22; // радіан між сегментами шлейфу

    private final DoubleProperty size = new SimpleDoubleProperty(this, "size", 120);
    private final DoubleProperty orbitT = new SimpleDoubleProperty(0);

    private final Pane canvas = new Pane();
    private final Circle halo = new Circle(CX, CY - 2, 64);
    private final List<Circle> rings = new ArrayList<>();
    private final SVGPath orbitBack = new SVGPath();
    private final SVGPath orbitFront = new SVGPath();
    private final Polygon tail = new Polygon(48, 88, 42, 108, 66, 92);
    private final SVGPath bubble = new SVGPath();
    private final Circle[] dots = new Circle[3];
    private final Group bubbleGroup = new Group();

    // Супутник і шлейф: по два вузли (за бульбашкою / перед нею)
    private final Circle[] satBack = new Circle[TRAIL + 1];
    private final Circle[] satFront = new Circle[TRAIL + 1];

    private final List<Animation> loops = new ArrayList<>();
    private Timeline orbitAnim;
    private final List<Animation> dotAnims = new ArrayList<>();
    private final PauseTransition typingCooldown = new PauseTransition(Duration.millis(900));
    private boolean typing;

    public LinkUpEmblem() {
        getStyleClass().add("linkup-emblem");
        setPickOnBounds(true);

        canvas.setManaged(false);
        canvas.resize(140, 140);
        canvas.setPickOnBounds(false);
        getChildren().add(canvas);

        build();

        size.addListener((o, a, b) -> applySize());
        applySize();

        orbitT.addListener((o, a, b) -> placeSatellite(b.doubleValue()));
        placeSatellite(0);

        typingCooldown.setOnFinished(e -> applyTyping(false));

        // Анімації живуть лише поки вузол у сцені (без витоків після закриття вікна)
        sceneProperty().addListener((o, oldScene, newScene) -> {
            if (newScene == null) stopLoops(); else startLoops();
        });

        setOnMouseEntered(e -> { if (!typing && orbitAnim != null) orbitAnim.setRate(1.8); });
        setOnMouseExited(e -> { if (!typing && orbitAnim != null) orbitAnim.setRate(1.0); });
    }

    // ───────────────────────────── побудова ─────────────────────────────

    private void build() {
        halo.getStyleClass().add("emblem-halo");
        halo.setMouseTransparent(true);

        for (int i = 0; i < 2; i++) {
            Circle r = new Circle(CX, CY - 2, 30);
            r.getStyleClass().add("emblem-ring");
            r.setOpacity(0);
            r.setMouseTransparent(true);
            rings.add(r);
        }

        String fullEllipse = "M 16 70 A 54 18 0 1 0 124 70 A 54 18 0 1 0 16 70";
        String frontArc = "M 16 70 A 54 18 0 0 0 124 70";
        orbitBack.setContent(fullEllipse);
        orbitFront.setContent(frontArc);
        for (SVGPath p : new SVGPath[]{orbitBack, orbitFront}) {
            p.getStyleClass().add("emblem-orbit");
            p.setStrokeWidth(4.5);
            p.setStrokeLineCap(StrokeLineCap.ROUND);
            p.getTransforms().add(new Rotate(-25, CX, CY));
        }

        tail.getStyleClass().add("emblem-bubble");
        bubble.setContent("M 56 44 L 84 44 A 18 18 0 0 1 102 62 L 102 74 A 18 18 0 0 1 84 92 L 56 92 "
                + "A 18 18 0 0 1 38 74 L 38 62 A 18 18 0 0 1 56 44 Z");
        bubble.getStyleClass().add("emblem-bubble");

        for (int i = 0; i < 3; i++) {
            dots[i] = new Circle(58 + i * 12, 68, 4.2);
            dots[i].getStyleClass().add("emblem-dot");
        }

        for (int i = 0; i <= TRAIL; i++) {
            double r = i == 0 ? 7 : 5.2 - i * 0.9;
            double opacity = i == 0 ? 1.0 : 0.55 - i * 0.11;
            satBack[i] = satellitePart(r, opacity, i == 0);
            satFront[i] = satellitePart(r, opacity, i == 0);
        }

        canvas.getChildren().add(halo);
        canvas.getChildren().addAll(rings);
        canvas.getChildren().add(orbitBack);
        canvas.getChildren().addAll(satBack);
        bubbleGroup.getChildren().addAll(tail, bubble);
        bubbleGroup.getChildren().addAll(dots);
        canvas.getChildren().add(bubbleGroup);
        canvas.getChildren().add(orbitFront);
        canvas.getChildren().addAll(satFront);
    }

    private Circle satellitePart(double radius, double opacity, boolean head) {
        Circle c = new Circle(radius);
        c.getStyleClass().add(head ? "emblem-satellite" : "emblem-trail");
        c.setOpacity(opacity);
        c.setMouseTransparent(true);
        return c;
    }

    private void applySize() {
        double s = Math.max(24, size.get());
        setMinSize(s, s);
        setPrefSize(s, s);
        setMaxSize(s, s);
        double k = s / 140.0;
        canvas.setScaleX(k);
        canvas.setScaleY(k);
        // Масштаб відбувається від центру canvas, тому зсуваємо так, щоб він збігся з центром вузла
        canvas.relocate((s - 140) / 2.0, (s - 140) / 2.0);
    }

    // ───────────────────────────── орбіта ─────────────────────────────

    private void placeSatellite(double t) {
        for (int i = 0; i <= TRAIL; i++) {
            double a = t - i * TRAIL_STEP;
            double rawX = ORBIT_RX * Math.cos(a);
            double rawY = ORBIT_RY * Math.sin(a);
            double x = CX + rawX * Math.cos(ORBIT_ANGLE) - rawY * Math.sin(ORBIT_ANGLE);
            double y = CY + rawX * Math.sin(ORBIT_ANGLE) + rawY * Math.cos(ORBIT_ANGLE);

            double depth = Math.sin(a);           // -1 далеко … +1 близько
            boolean front = depth > -0.4;          // на верхній дузі ховається за бульбашкою
            double scale = 1.0 + 0.14 * depth;     // легка перспектива

            place(satBack[i], x, y, scale, !front);
            place(satFront[i], x, y, scale, front);
        }
    }

    private static void place(Circle c, double x, double y, double scale, boolean visible) {
        c.setVisible(visible);
        c.setCenterX(x);
        c.setCenterY(y);
        c.setScaleX(scale);
        c.setScaleY(scale);
    }

    // ───────────────────────────── анімації ─────────────────────────────

    private void startLoops() {
        if (!loops.isEmpty()) return;

        orbitAnim = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(orbitT, 0.0, Interpolator.LINEAR)),
                new KeyFrame(Duration.seconds(4.2), new KeyValue(orbitT, 2 * Math.PI, Interpolator.LINEAR)));
        orbitAnim.setCycleCount(Animation.INDEFINITE);
        loops.add(orbitAnim);

        // Світіння "дихає"
        ScaleTransition haloBreath = new ScaleTransition(Duration.seconds(2.8), halo);
        haloBreath.setFromX(0.88); haloBreath.setFromY(0.88);
        haloBreath.setToX(1.06); haloBreath.setToY(1.06);
        haloBreath.setAutoReverse(true);
        haloBreath.setCycleCount(Animation.INDEFINITE);
        haloBreath.setInterpolator(edu.linkup.utils.Motion.EASE_IN_OUT);
        loops.add(haloBreath);

        // Хвилі сигналу від бульбашки
        for (int i = 0; i < rings.size(); i++) {
            Animation wave = ringWave(rings.get(i), Duration.seconds(3.2));
            wave.setCycleCount(Animation.INDEFINITE);
            wave.setDelay(Duration.seconds(i * 1.6));
            loops.add(wave);
        }

        // Крапки "друкує…"
        for (int i = 0; i < dots.length; i++) {
            TranslateTransition bounce = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, dots[i]);
            bounce.setFromY(0);
            bounce.setToY(-5);
            bounce.setAutoReverse(true);
            bounce.setInterpolator(edu.linkup.utils.Motion.EASE_IN_OUT);
            bounce.setCycleCount(2);

            SequentialTransition seq = new SequentialTransition(new PauseTransition(Duration.millis(i * 150)), bounce,
                    new PauseTransition(Duration.millis(700 - i * 150)));
            seq.setCycleCount(Animation.INDEFINITE);
            dotAnims.add(seq);
            loops.add(seq);
        }

        loops.forEach(Animation::play);
    }

    private void stopLoops() {
        loops.forEach(Animation::stop);
        loops.clear();
        dotAnims.clear();
        orbitAnim = null;
    }

    private Animation ringWave(Circle ring, Duration d) {
        ScaleTransition grow = new ScaleTransition(d, ring);
        grow.setFromX(1.0); grow.setFromY(1.0);
        grow.setToX(2.3); grow.setToY(2.3);
        grow.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);

        FadeTransition fade = new FadeTransition(d, ring);
        fade.setFromValue(0.55);
        fade.setToValue(0);
        fade.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);
        return new ParallelTransition(grow, fade);
    }

    // ───────────────────────────── публічне API ─────────────────────────────

    /** Поява: бульбашка вискакує, орбіта "малюється". */
    public void playIntro() {
        bubbleGroup.setScaleX(0.3);
        bubbleGroup.setScaleY(0.3);
        ScaleTransition pop = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, bubbleGroup);
        pop.setToX(1);
        pop.setToY(1);
        pop.setInterpolator(BACK_OUT); // легкий "відскок"
        pop.play();

        orbitBack.getStrokeDashArray().setAll(ORBIT_LEN, ORBIT_LEN);
        orbitFront.getStrokeDashArray().setAll(ORBIT_LEN / 2, ORBIT_LEN / 2);
        orbitBack.setStrokeDashOffset(ORBIT_LEN);
        orbitFront.setStrokeDashOffset(ORBIT_LEN / 2);
        Timeline draw = new Timeline(new KeyFrame(Duration.millis(1100),
                new KeyValue(orbitBack.strokeDashOffsetProperty(), 0, edu.linkup.utils.Motion.EASE_OUT),
                new KeyValue(orbitFront.strokeDashOffsetProperty(), 0, edu.linkup.utils.Motion.EASE_OUT)));
        draw.setOnFinished(e -> {
            orbitBack.getStrokeDashArray().clear();
            orbitFront.getStrokeDashArray().clear();
        });
        draw.play();
    }

    /** Користувач друкує: крапки й супутник пришвидшуються, після паузи — повертаються до спокою. */
    public void setTyping(boolean active) {
        if (active) {
            applyTyping(true);
            typingCooldown.playFromStart();
        } else {
            typingCooldown.stop();
            applyTyping(false);
        }
    }

    private void applyTyping(boolean active) {
        typing = active;
        double rate = active ? 2.2 : 1.0;
        dotAnims.forEach(a -> a.setRate(rate));
        if (orbitAnim != null) orbitAnim.setRate(active ? 2.0 : (isHover() ? 1.8 : 1.0));
    }

    /** "Відправка": супутник робить ривок, від бульбашки йде швидка хвиля. */
    public void burst() {
        if (orbitAnim != null) {
            orbitAnim.setRate(5.0);
            PauseTransition back = new PauseTransition(Duration.millis(900));
            back.setOnFinished(e -> applyTyping(false));
            back.play();
        }
        Circle r = new Circle(CX, CY - 2, 30);
        r.getStyleClass().add("emblem-ring");
        r.setMouseTransparent(true);
        canvas.getChildren().add(1, r);
        Animation wave = ringWave(r, Duration.millis(800));
        wave.setOnFinished(e -> canvas.getChildren().remove(r));
        wave.play();

        ScaleTransition squash = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, bubbleGroup);
        squash.setToX(1.08); squash.setToY(0.92);
        squash.setAutoReverse(true);
        squash.setCycleCount(2);
        squash.play();
    }

    // ───────────────────────────── властивості (доступні з FXML) ─────────────────────────────

    public double getSize() { return size.get(); }
    public void setSize(double v) { size.set(v); }
    public DoubleProperty sizeProperty() { return size; }
}
