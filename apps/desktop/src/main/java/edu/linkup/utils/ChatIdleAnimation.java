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
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;

/**
 * Заглушка "чат не обрано": жива мініатюра розмови.
 * Повідомлення з'являються по черзі (вхідні зліва з аватаркою, вихідні справа акцентним кольором),
 * перед вхідними — бульбашка "друкує…", на вихідних з'являються галочки прочитання,
 * інколи на повідомленні спалахує реакція ♥. Старі повідомлення плавно їдуть угору і зникають,
 * сценарій повторюється по колу.
 *
 * Тексту в бульбашках немає — лише "рядки" різної довжини, тому анімація не залежить від мови.
 * Кольори задаються CSS-класами .idle-* (styles_main.css), тож підхоплюють тему і акцент.
 * Анімація працює лише коли {@link #setActive(boolean)} = true (щоб не їсти CPU у фоні).
 */
public class ChatIdleAnimation extends Pane {

    private static final double W = 340, H = 236;
    private static final double MAX_LINE = 168;
    private static final double GAP = 10;
    private static final double AVATAR = 26;

    private final List<Region> messages = new ArrayList<>();
    private Timeline script;
    private boolean active;

    /** Крок сценарію: через delay мс після попереднього виконати дію. */
    private record Step(double delay, Runnable action) { }

    public ChatIdleAnimation() {
        getStyleClass().add("chat-idle-animation");
        setMinSize(W, H);
        setPrefSize(W, H);
        setMaxSize(W, H);
        setMouseTransparent(true);

        // М'яке зникання повідомлень біля верхнього краю
        Rectangle clip = new Rectangle(W, H);
        setClip(clip);

        sceneProperty().addListener((o, a, scene) -> { if (scene == null) stop(); else if (active) start(); });
    }

    /** Вмикає/вимикає анімацію (наприклад, коли заглушку сховано під відкритим чатом). */
    public void setActive(boolean value) {
        if (active == value) return;
        active = value;
        if (value && getScene() != null) start(); else stop();
    }

    private void start() {
        if (script != null) return;
        resetBoard();
        runScript();
    }

    private void stop() {
        if (script != null) {
            script.stop();
            script = null;
        }
    }

    private void resetBoard() {
        getChildren().clear();
        messages.clear();
    }

    // ───────────────────────────── сценарій ─────────────────────────────

    private void runScript() {
        List<Step> steps = new ArrayList<>();
        steps.add(new Step(500, () -> typingThen(new double[]{0.78, 0.46})));
        steps.add(new Step(2000, () -> outgoing(new double[]{0.58}, false)));
        steps.add(new Step(1500, () -> typingThen(new double[]{0.92, 0.70, 0.34})));
        steps.add(new Step(2300, () -> reactToLast()));
        steps.add(new Step(900, () -> outgoing(new double[]{0.40}, false)));
        steps.add(new Step(1300, () -> outgoing(new double[]{0.74, 0.30}, true)));
        steps.add(new Step(1700, () -> typingThen(new double[]{0.52})));
        steps.add(new Step(2600, this::fadeOutAll));

        Timeline t = new Timeline();
        double time = 0;
        for (Step s : steps) {
            time += s.delay();
            t.getKeyFrames().add(new KeyFrame(Duration.millis(time), e -> s.action().run()));
        }
        t.getKeyFrames().add(new KeyFrame(Duration.millis(time + 900)));
        t.setOnFinished(e -> {
            script = null;
            if (active && getScene() != null) {
                resetBoard();
                start();
            }
        });
        script = t;
        t.play();
    }

    // ───────────────────────────── повідомлення ─────────────────────────────

    private void typingThen(double[] lines) {
        Region typing = incomingRow(typingBubble());
        addMessage(typing);
        PauseTransition wait = new PauseTransition(Duration.millis(1150));
        wait.setOnFinished(e -> {
            removeMessage(typing);
            addMessage(incomingRow(textBubble(lines, false)));
        });
        wait.play();
    }

    private void outgoing(double[] lines, boolean withReadTicks) {
        StackPane bubble = textBubble(lines, true);
        HBox row = new HBox(bubble);
        row.setAlignment(Pos.BOTTOM_RIGHT);
        addMessage(row);

        // Галочки прочитання — трохи пізніше
        SVGPath ticks = new SVGPath();
        ticks.setContent("M0 4.5 L2.5 7 L7.5 1.5 M4 7 L9.5 1.5");
        ticks.getStyleClass().add("idle-ticks");
        ticks.setOpacity(0);
        StackPane.setAlignment(ticks, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(ticks, new Insets(0, -2, -1, 0));
        bubble.getChildren().add(ticks);
        FadeTransition show = new FadeTransition(edu.linkup.utils.Motion.T_BASE, ticks);
        show.setDelay(Duration.millis(withReadTicks ? 700 : 450));
        show.setToValue(1);
        show.play();
    }

    private void reactToLast() {
        if (messages.isEmpty()) return;
        Region last = messages.get(messages.size() - 1);
        StackPane bubble = findBubble(last);
        if (bubble == null) return;

        StackPane badge = new StackPane();
        badge.getStyleClass().add("idle-reaction");
        badge.setMinSize(22, 22);
        badge.setMaxSize(22, 22);
        SVGPath heart = new SVGPath();
        heart.setContent("M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09"
                + "C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z");
        heart.getStyleClass().add("idle-reaction-heart");
        heart.setScaleX(0.55);
        heart.setScaleY(0.55);
        badge.getChildren().add(heart);
        StackPane.setAlignment(badge, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(badge, new Insets(0, -12, -12, 0));
        bubble.getChildren().add(badge);

        badge.setScaleX(0);
        badge.setScaleY(0);
        ScaleTransition pop = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, badge);
        pop.setToX(1);
        pop.setToY(1);
        pop.setInterpolator(BACK_OUT);
        pop.play();
    }

    private static StackPane findBubble(Node row) {
        if (row instanceof HBox h) {
            for (Node n : h.getChildren()) if (n instanceof StackPane sp && sp.getStyleClass().stream().anyMatch(c -> c.startsWith("idle-bubble"))) return sp;
        }
        return null;
    }

    // ───────────────────────────── побудова бульбашок ─────────────────────────────

    private Region incomingRow(StackPane bubble) {
        Squircle avatar = new Squircle(AVATAR / 2);
        avatar.getStyleClass().add("idle-avatar");
        HBox row = new HBox(8, avatar, bubble);
        row.setAlignment(Pos.BOTTOM_LEFT);
        return row;
    }

    private StackPane textBubble(double[] lines, boolean outgoing) {
        VBox box = new VBox(6);
        for (double f : lines) {
            Rectangle line = new Rectangle(Math.max(28, MAX_LINE * f), 7);
            line.setArcWidth(7);
            line.setArcHeight(7);
            line.getStyleClass().add(outgoing ? "idle-line-out" : "idle-line");
            box.getChildren().add(line);
        }
        StackPane bubble = new StackPane(box);
        bubble.setPadding(new Insets(11, 14, 11, 14));
        bubble.getStyleClass().add(outgoing ? "idle-bubble-out" : "idle-bubble-in");
        return bubble;
    }

    private StackPane typingBubble() {
        HBox dots = new HBox(5);
        dots.setAlignment(Pos.CENTER);
        List<Animation> anims = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            Circle d = new Circle(3.6);
            d.getStyleClass().add("idle-typing-dot");
            dots.getChildren().add(d);
            TranslateTransition b = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, d);
            b.setFromY(0);
            b.setToY(-4);
            b.setAutoReverse(true);
            b.setCycleCount(2);
            b.setInterpolator(edu.linkup.utils.Motion.EASE_IN_OUT);
            SequentialTransition seq = new SequentialTransition(new PauseTransition(Duration.millis(i * 120)), b,
                    new PauseTransition(Duration.millis(360 - i * 120)));
            seq.setCycleCount(Animation.INDEFINITE);
            anims.add(seq);
        }
        StackPane bubble = new StackPane(dots);
        bubble.setPadding(new Insets(12, 14, 12, 14));
        bubble.getStyleClass().add("idle-bubble-in");
        anims.forEach(Animation::play);
        bubble.sceneProperty().addListener((o, a, s) -> { if (s == null) anims.forEach(Animation::stop); });
        return bubble;
    }

    // ───────────────────────────── розкладка і рух ─────────────────────────────

    private void addMessage(Region row) {
        getChildren().add(row);
        row.applyCss();
        row.autosize();
        double h = row.prefHeight(-1);
        double w = row.prefWidth(-1);
        row.resize(w, h);
        boolean right = row instanceof HBox hb && hb.getAlignment() == Pos.BOTTOM_RIGHT;
        row.setLayoutX(right ? W - w : 0);

        messages.add(row);
        relayout(row);

        // Поява: виростає від свого кута
        row.setOpacity(0);
        row.setScaleX(0.7);
        row.setScaleY(0.7);
        row.setTranslateX(right ? w * 0.15 : -w * 0.15);
        FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_BASE, row);
        fade.setToValue(1);
        ScaleTransition grow = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, row);
        grow.setToX(1);
        grow.setToY(1);
        grow.setInterpolator(BACK_OUT);
        TranslateTransition slide = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, row);
        slide.setToX(0);
        slide.setInterpolator(BACK_OUT);
        new ParallelTransition(fade, grow, slide).play();
    }

    private void removeMessage(Region row) {
        messages.remove(row);
        FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_FAST, row);
        fade.setToValue(0);
        fade.setOnFinished(e -> getChildren().remove(row));
        fade.play();
        relayout(null);
    }

    /** Розставляє повідомлення знизу вгору; ті, що вийшли за верх, зникають. */
    private void relayout(Region fresh) {
        double y = H - 8;
        Timeline move = new Timeline();
        List<Region> gone = new ArrayList<>();
        for (int i = messages.size() - 1; i >= 0; i--) {
            Region m = messages.get(i);
            double h = m.getHeight() > 0 ? m.getHeight() : m.prefHeight(-1);
            y -= h;
            if (m == fresh) {
                m.setLayoutY(y);
            } else {
                move.getKeyFrames().add(new KeyFrame(Duration.millis(380),
                        new KeyValue(m.layoutYProperty(), y, edu.linkup.utils.Motion.EASE_OUT)));
            }
            // Чим ближче до верху — тим прозоріше
            double targetOpacity = y < 4 ? 0 : Math.min(1, y / 46.0);
            if (m != fresh) {
                move.getKeyFrames().add(new KeyFrame(Duration.millis(380), new KeyValue(m.opacityProperty(), targetOpacity)));
            }
            if (y + h < 0) gone.add(m);
            y -= GAP;
        }
        move.setOnFinished(e -> gone.forEach(g -> {
            messages.remove(g);
            getChildren().remove(g);
        }));
        move.play();
    }

    private void fadeOutAll() {
        for (Node n : new ArrayList<>(getChildren())) {
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_SLOW, n);
            f.setToValue(0);
            TranslateTransition up = new TranslateTransition(edu.linkup.utils.Motion.T_SLOW, n);
            up.setByY(-16);
            new ParallelTransition(f, up).play();
        }
    }

    /** easeOutBack: легкий перельот і повернення. */
    private static final Interpolator BACK_OUT = edu.linkup.utils.Motion.SPRING;
}
