package edu.linkup.utils;

import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;

/**
 * Скелети-заглушки з «відблиском», що пробігає зліва направо.
 * Усі блоки синхронізовані одним спільним годинником, тож відблиск іде по екрану однією хвилею.
 */
public final class Skeleton {

    private Skeleton() {}

    /** Спільна фаза 0..1 для всіх відблисків. */
    private static final DoubleProperty PHASE = new SimpleDoubleProperty(0);
    private static Timeline clock;

    /** Скільки скелетів зараз на екрані: годинник крутиться лише коли є що анімувати. */
    private static int onScreen = 0;
    private static boolean paused = false;

    private static void ensureClock() {
        if (clock != null) return;
        clock = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(PHASE, 0)),
                new KeyFrame(Duration.millis(1400), new KeyValue(PHASE, 1, edu.linkup.utils.Motion.EASE_IN_OUT)),
                new KeyFrame(Duration.millis(1900), new KeyValue(PHASE, 1)));
        clock.setCycleCount(Animation.INDEFINITE);
    }

    private static void syncClock() {
        if (clock == null) return;
        boolean run = onScreen > 0 && !paused;
        if (run && clock.getStatus() != Animation.Status.RUNNING) clock.play();
        else if (!run && clock.getStatus() == Animation.Status.RUNNING) clock.pause();
    }

    /** Вікно згорнуте — відблиски не потрібні. */
    static void setPaused(boolean p) {
        paused = p;
        syncClock();
    }

    private static void track(Region box) {
        box.sceneProperty().addListener((o, old, sc) -> {
            if (old == null && sc != null) onScreen++;
            else if (old != null && sc == null) onScreen = Math.max(0, onScreen - 1);
            syncClock();
        });
    }

    private static boolean dark() {
        try { return ThemeManager.getInstance().isDarkMode(); } catch (Exception e) { return true; }
    }

    private static Color base() {
        return dark() ? Color.rgb(255, 255, 255, 0.08) : Color.rgb(0, 0, 0, 0.07);
    }

    private static LinearGradient shine() {
        double a = dark() ? 0.10 : 0.55;
        return new LinearGradient(0, 0, 1, 0, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.rgb(255, 255, 255, 0)),
                new Stop(0.5, Color.rgb(255, 255, 255, a)),
                new Stop(1, Color.rgb(255, 255, 255, 0)));
    }

    /** Прямокутний блок із заокругленням. width <= 0 — тягнеться на всю ширину. */
    public static Region bar(double width, double height, double radius) {
        ensureClock();
        StackPane box = new StackPane();
        box.getStyleClass().add("skeleton");
        box.setMouseTransparent(true);
        box.setBackground(new javafx.scene.layout.Background(new javafx.scene.layout.BackgroundFill(
                base(), new javafx.scene.layout.CornerRadii(radius), Insets.EMPTY)));
        if (width > 0) { box.setMinWidth(width); box.setPrefWidth(width); box.setMaxWidth(width); }
        else box.setMaxWidth(Double.MAX_VALUE);
        box.setMinHeight(height);
        box.setPrefHeight(height);
        box.setMaxHeight(height);

        Region band = new Region();
        band.setManaged(false);
        band.setBackground(new javafx.scene.layout.Background(new javafx.scene.layout.BackgroundFill(
                shine(), javafx.scene.layout.CornerRadii.EMPTY, Insets.EMPTY)));
        band.resize(120, height);
        // Положення відблиску рахуємо в координатах сцени — тоді хвиля єдина для всіх блоків
        band.translateXProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(() -> {
            double sceneW = box.getScene() != null ? box.getScene().getWidth() : 1200;
            double offset = box.getScene() != null ? box.localToScene(0, 0).getX() : 0;
            return -240 + PHASE.get() * (sceneW + 360) - offset;
        }, PHASE));
        box.getChildren().add(band);

        Rectangle clip = new Rectangle();
        clip.setArcWidth(radius * 2);
        clip.setArcHeight(radius * 2);
        clip.widthProperty().bind(box.widthProperty());
        clip.heightProperty().bind(box.heightProperty());
        box.setClip(clip);
        track(box);
        return box;
    }

    public static Region bar(double width, double height) {
        return bar(width, height, Math.min(8, height / 2));
    }

    /** Коло (аватар). */
    public static Region circle(double radius) {
        return bar(radius * 2, radius * 2, radius);
    }

    /** Рядок списку: аватар + дві лінії тексту. */
    public static HBox listRow(double avatarRadius, double line1, double line2) {
        VBox lines = new VBox(7, bar(line1, 11), bar(line2, 9));
        lines.setAlignment(Pos.CENTER_LEFT);
        HBox row = new HBox(12, circle(avatarRadius), lines);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(7, 10, 7, 10));
        row.getStyleClass().add("skeleton-row");
        return row;
    }

    /** Кілька рядків списку з різною довжиною ліній — щоб виглядало «живо». */
    public static VBox list(int count, double avatarRadius) {
        double[][] w = {{150, 90}, {110, 140}, {170, 70}, {125, 110}, {95, 130}, {160, 85}};
        VBox box = new VBox(2);
        for (int i = 0; i < count; i++) {
            double[] p = w[i % w.length];
            box.getChildren().add(listRow(avatarRadius, p[0], p[1]));
        }
        box.getStyleClass().add("skeleton-list");
        return box;
    }

    /** Картка (наприклад, новина): заголовок + кілька рядків тексту. */
    public static VBox card(int lines) {
        VBox box = new VBox(8);
        box.setPadding(new Insets(12, 14, 12, 14));
        box.getChildren().add(bar(160, 13));
        double[] w = {-1, -1, 180};
        for (int i = 0; i < lines; i++) box.getChildren().add(bar(i == lines - 1 ? w[2] : -1, 9));
        return box;
    }

    /** Ряд «кнопок»-таблеток. */
    public static HBox buttons(int count, double height) {
        HBox box = new HBox(8);
        for (int i = 0; i < count; i++) {
            Region b = bar(-1, height, 14);
            HBox.setHgrow(b, Priority.ALWAYS);
            box.getChildren().add(b);
        }
        return box;
    }

    /**
     * Плавна заміна скелета справжнім вмістом у контейнері:
     * старі вузли тануть, висота контейнера плавно підлаштовується, нові з'являються каскадом.
     *
     * @param keep скільки перших дітей не чіпати (наприклад, шапку, що вже показана)
     */
    public static void swap(Pane container, List<Node> fresh, int keep) {
        swap(container, fresh, keep, null);
    }

    public static void swap(Pane container, List<Node> fresh, int keep, Runnable after) {
        List<Node> old = new ArrayList<>(container.getChildren().subList(Math.min(keep, container.getChildren().size()), container.getChildren().size()));
        double h0 = container.getHeight();

        ParallelTransition out = new ParallelTransition();
        for (Node n : old) {
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, n);
            f.setToValue(0);
            out.getChildren().add(f);
        }
        out.setOnFinished(e -> {
            container.getChildren().removeAll(old);
            for (Node n : fresh) { n.setOpacity(0); n.setTranslateY(6); }
            container.getChildren().addAll(fresh);

            // Плавно від старої висоти до нової (а не стрибком)
            if (h0 > 0 && container.getParent() != null) {
                container.applyCss();
                double w = container.getWidth();
                double h1 = container.prefHeight(w);
                if (Math.abs(h1 - h0) > 2) {
                    container.setMinHeight(h0);
                    container.setMaxHeight(h0);
                    Rectangle clip = new Rectangle(w, h0);
                    container.setClip(clip);
                    Interpolator spring = edu.linkup.utils.Motion.EMPHASIZED;
                    Timeline grow = new Timeline(new KeyFrame(Duration.millis(320),
                            new KeyValue(container.minHeightProperty(), h1, spring),
                            new KeyValue(container.maxHeightProperty(), h1, spring),
                            new KeyValue(clip.heightProperty(), h1, spring)));
                    grow.setOnFinished(ev -> {
                        container.setMinHeight(Region.USE_COMPUTED_SIZE);
                        container.setMaxHeight(Region.USE_COMPUTED_SIZE);
                        container.setClip(null);
                    });
                    grow.play();
                }
            }

            int i = 0;
            for (Node n : fresh) {
                FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, n);
                f.setToValue(1);
                TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, n);
                t.setToY(0);
                t.setInterpolator(edu.linkup.utils.Motion.EMPHASIZED);
                ParallelTransition p = new ParallelTransition(f, t);
                p.setDelay(Duration.millis(30 * Math.min(i++, 10)));
                p.play();
            }
            if (after != null) after.run();
        });
        if (old.isEmpty()) out.getOnFinished().handle(null);
        else out.play();
    }
}
