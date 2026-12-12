package edu.linkup.controller.chat;

import edu.linkup.utils.Motion;
import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

/**
 * Розшифровка голосового в бульбашці з анімацією:
 * <ul>
 *   <li>{@link #loading()} — бульбашка відкриває місце під два «скелетні» рядки, що мерехтять;</li>
 *   <li>{@link #show(String)} — висота плавно доростає до тексту, текст проявляється й підіймається;</li>
 *   <li>{@link #collapse()} — висота плавно спадає до нуля, текст гасне.</li>
 * </ul>
 * Сам рядок розшифровки — переданий {@link Label} (клас {@code voice-transcript}): його видимість
 * означає «розшифровку показано», як і раніше (на це спирається {@link SearchJump}).
 */
public final class TranscriptReveal {

    /** Скільки росте/спадає бульбашка. */
    public static final Duration DURATION = Motion.T_MEDIUM;

    private final Label text;
    private final VBox skeleton;
    private final Region[] bars;
    private final Pane wrap;
    private Timeline height;
    private ParallelTransition shimmer;
    private ParallelTransition textIn;
    private FadeTransition fade;

    public TranscriptReveal(Label text) {
        this.text = text;
        Region a = bar(190), b = bar(120);
        bars = new Region[]{a, b};
        skeleton = new VBox(6, a, b);
        skeleton.getStyleClass().add("voice-skeleton");
        skeleton.setPadding(new Insets(10, 8, 4, 4));
        skeleton.setVisible(false);
        skeleton.setManaged(false);

        // Pane дає дітям їхній бажаний розмір, тож поки обгортка нижча за текст, текст не
        // стискається в «…», а просто обрізається кліпом — бульбашка наче розкривається
        wrap = new Pane(skeleton, text);
        wrap.getStyleClass().add("voice-transcript-wrap");
        wrap.setMinHeight(0);
        wrap.setMaxHeight(Region.USE_PREF_SIZE);
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(wrap.widthProperty());
        clip.heightProperty().bind(wrap.heightProperty());
        wrap.setClip(clip);
        hideAll();
    }

    /** Вузол, який кладемо в бульбашку під плеєром. */
    public Pane node() { return wrap; }

    /** Сервер розпізнає: відкрити місце і показати мерехтливий скелет. */
    public void loading() {
        stopTextIn();
        text.setVisible(false);
        text.setManaged(false);
        skeleton.setVisible(true);
        skeleton.setManaged(true);
        open();
        startShimmer();
        animateTo(target(skeleton), null);
    }

    /** Показати текст розшифровки (з будь-якого стану: прихованого чи скелета). */
    public void show(String value) {
        text.setText(value);
        stopShimmer();
        skeleton.setVisible(false);
        skeleton.setManaged(false);
        text.setVisible(true);
        text.setManaged(true);
        open();
        if (Motion.reduced()) {
            text.setOpacity(1);
            text.setTranslateY(0);
            animateTo(target(text), null);
            return;
        }
        stopTextIn();
        text.setOpacity(0);
        text.setTranslateY(4);
        FadeTransition f = new FadeTransition(Motion.T_BASE, text);
        f.setToValue(1);
        TranslateTransition t = new TranslateTransition(DURATION, text);
        t.setToY(0);
        t.setInterpolator(Motion.EASE_OUT);
        textIn = new ParallelTransition(f, t);
        textIn.setDelay(Duration.millis(60));
        textIn.play();
        animateTo(target(text), null);
    }

    /** Сховати розшифровку (або скелет, якщо розпізнати не вдалося). */
    public void collapse() {
        if (!wrap.isManaged()) return;
        stopTextIn();
        stopShimmer();
        if (!Motion.reduced()) {
            fade = new FadeTransition(Motion.T_FAST, wrap);
            fade.setToValue(0);
            fade.play();
        }
        // Текст «прихований» одразу: повторний клік знову його розгорне, а не згорне вдруге
        text.setVisible(false);
        animateTo(0, this::hideAll);
    }

    // ───────────────────────── усередині ─────────────────────────

    private static Region bar(double w) {
        Region r = new Region();
        r.getStyleClass().add("voice-skeleton-bar");
        r.setMinSize(w, 9);
        r.setPrefSize(w, 9);
        r.setMaxSize(w, 9);
        return r;
    }

    /** Обгортка стає частиною бульбашки з поточною висотою (0, якщо щойно була схована). */
    private void open() {
        if (fade != null) { fade.stop(); fade = null; }
        wrap.setOpacity(1);
        if (wrap.isManaged()) return;
        wrap.setPrefHeight(0);
        wrap.setVisible(true);
        wrap.setManaged(true);
    }

    private void hideAll() {
        stopShimmer();
        wrap.setOpacity(1);
        wrap.setVisible(false);
        wrap.setManaged(false);
        wrap.setPrefHeight(0);
        // Поза розкладкою батько її вже не змінює — скидаємо самі, щоб наступне розкриття почалося з нуля
        wrap.resize(wrap.getWidth(), 0);
        skeleton.setVisible(false);
        skeleton.setManaged(false);
        text.setVisible(false);
        text.setManaged(false);
        text.setOpacity(1);
        text.setTranslateY(0);
    }

    /** Висота, яку займе вузол у Pane (там він отримує свій бажаний розмір). */
    private static double target(Region n) {
        n.applyCss();
        double w = Math.max(n.minWidth(-1), Math.min(n.prefWidth(-1), n.maxWidth(-1)));
        return n.prefHeight(w);
    }

    private void animateTo(double h, Runnable done) {
        if (height != null) height.stop();
        double from = wrap.getHeight() > 0 ? wrap.getHeight() : wrap.getPrefHeight();
        if (Motion.reduced() || Math.abs(from - h) < 0.5) {
            finish(h, done);
            return;
        }
        wrap.setPrefHeight(Math.max(0, from));
        height = new Timeline(new KeyFrame(DURATION, new KeyValue(wrap.prefHeightProperty(), h, Motion.EMPHASIZED)));
        height.setOnFinished(e -> finish(h, done));
        height.play();
    }

    private void finish(double h, Runnable done) {
        // Висоту лишаємо явною: Pane рахує свою бажану висоту з тексту в один рядок, а показує
        // його перенесеним по maxWidth — «за вмістом» він обрізав би низ розшифровки
        wrap.setPrefHeight(h);
        if (done != null) done.run();
    }

    private void startShimmer() {
        stopShimmer();
        if (Motion.reduced()) return;
        shimmer = new ParallelTransition();
        for (int i = 0; i < bars.length; i++) {
            Region r = bars[i];
            Timeline t = new Timeline(
                    new KeyFrame(Duration.ZERO, new KeyValue(r.opacityProperty(), 1.0)),
                    new KeyFrame(Duration.millis(560), new KeyValue(r.opacityProperty(), 0.35, Interpolator.EASE_BOTH)));
            t.setAutoReverse(true);
            t.setCycleCount(Animation.INDEFINITE);
            t.setDelay(Duration.millis(i * 180));   // рядки «дихають» по черзі — як хвиля
            shimmer.getChildren().add(t);
        }
        shimmer.play();
    }

    private void stopShimmer() {
        if (shimmer != null) { shimmer.stop(); shimmer = null; }
        for (Region r : bars) r.setOpacity(1);
    }

    private void stopTextIn() {
        if (textIn != null) { textIn.stop(); textIn = null; }
    }
}
