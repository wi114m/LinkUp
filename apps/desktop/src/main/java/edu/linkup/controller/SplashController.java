package edu.linkup.controller;

import edu.linkup.App;
import edu.linkup.utils.LinkUpEmblem;
import edu.linkup.utils.ThemeManager;
import edu.linkup.utils.WallpaperBuilder;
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
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;

/**
 * Інтро першого запуску у стилі вікна входу:
 *  1. вікно м'яко «відкривається» (той самий фон, що й у входу: градієнт з дудлами + кольорові плями);
 *  2. з'являється живий логотип — бульбашка вискакує, орбіта малюється, супутник летить;
 *  3. літери «LinkUp» піднімаються одна за одною, під ними — короткий слоган;
 *  4. тонка смужка завантаження заповнюється, логотип робить «відправку» (burst);
 *  5. вміст розчиняється, а фон лишається — і вікно входу проявляється поверх нього
 *     в тому самому місці й того самого розміру, тож перехід виглядає як одна сцена.
 *
 * Клік у будь-якому місці — пропустити інтро.
 */
public class SplashController implements Initializable {

    @FXML private StackPane rootPane;
    @FXML private StackPane window;
    @FXML private Pane bgImage;
    @FXML private Pane blobPane;
    @FXML private StackPane content;

    private static final Interpolator SMOOTH = edu.linkup.utils.Motion.EASE_OUT;
    private static final Interpolator SPRING = edu.linkup.utils.Motion.EMPHASIZED;

    private LinkUpEmblem emblem;
    private final List<Label> letters = new ArrayList<>();
    private Label tagline;
    private Region progressFill;
    private StackPane progressTrack;
    private SequentialTransition show;
    private boolean finishing;
    private final List<Animation> loops = new ArrayList<>();

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        // Округлені кути — як у вікна входу (arc 30)
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(window.widthProperty());
        clip.heightProperty().bind(window.heightProperty());
        clip.setArcWidth(30);
        clip.setArcHeight(30);
        window.setClip(clip);

        buildContent();

        // Поки сцени ще немає — все сховане; стартуємо, щойно вікно з'явилося
        window.setOpacity(0);
        rootPane.sceneProperty().addListener((o, a, scene) -> {
            if (scene == null) return;
            Platform.runLater(() -> {
                ThemeManager.getInstance().setScene(scene);
                bgImage.prefWidthProperty().bind(window.widthProperty());
                bgImage.prefHeightProperty().bind(window.heightProperty());
                WallpaperBuilder.applyAuroraBackground(bgImage);
                buildBlobs();
                start();
            });
        });
        rootPane.setOnMouseClicked(e -> finish());
    }

    // ───────────────────────── побудова ─────────────────────────

    private void buildContent() {
        emblem = new LinkUpEmblem();
        emblem.setSize(150);
        emblem.setOpacity(0);
        emblem.setMouseTransparent(true);

        HBox word = new HBox(1);
        word.setAlignment(Pos.CENTER);
        for (char c : "LinkUp".toCharArray()) {
            Label l = new Label(String.valueOf(c));
            l.getStyleClass().add("auth-logo");
            l.setStyle("-fx-font-size: 44px;");
            l.setOpacity(0);
            l.setTranslateY(18);
            l.setEffect(new GaussianBlur(8));
            letters.add(l);
            word.getChildren().add(l);
        }

        tagline = new Label(tr("splash.tagline", "Спілкування, що належить лише вам"));
        tagline.getStyleClass().add("auth-subtitle");
        tagline.setStyle("-fx-font-size: 14px;");
        tagline.setOpacity(0);
        tagline.setTranslateY(8);

        progressTrack = new StackPane();
        progressTrack.setMinSize(180, 4);
        progressTrack.setPrefSize(180, 4);
        progressTrack.setMaxSize(180, 4);
        progressTrack.setStyle("-fx-background-color: -fx-glass-item-hover; -fx-background-radius: 2;");
        progressFill = new Region();
        progressFill.setStyle("-fx-background-color: linear-gradient(to right, -fx-accent-light, -fx-accent); -fx-background-radius: 2;");
        progressFill.setMinWidth(0);
        progressFill.setPrefWidth(0);
        progressFill.setMaxWidth(0);
        progressFill.setMaxHeight(4);
        StackPane.setAlignment(progressFill, Pos.CENTER_LEFT);
        progressTrack.getChildren().add(progressFill);
        progressTrack.setOpacity(0);

        VBox column = new VBox(0, emblem, word, tagline, progressTrack);
        column.setAlignment(Pos.CENTER);
        VBox.setMargin(word, new javafx.geometry.Insets(6, 0, 0, 0));
        VBox.setMargin(tagline, new javafx.geometry.Insets(8, 0, 0, 0));
        VBox.setMargin(progressTrack, new javafx.geometry.Insets(34, 0, 0, 0));
        column.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        content.getChildren().add(column);
    }

    /** Ті самі кольорові плями, що й у вікні входу (акцентний колір теми). */
    private void buildBlobs() {
        blobPane.getChildren().clear();
        Color accent;
        try { accent = Color.web(ThemeManager.getInstance().getCurrentAccent()); } catch (Exception e) { accent = Color.web(edu.linkup.utils.Design.ACCENT); }
        Color secondary = accent.deriveColor(20, 1.0, 1.0, 1.0);
        double w = window.getWidth() > 0 ? window.getWidth() : 800;
        double h = window.getHeight() > 0 ? window.getHeight() : 600;
        blob(w * 0.2, h * 0.3, 300, accent, 0.4, 15);
        blob(w * 0.8, h * 0.8, 350, secondary, 0.3, 20);
        blob(w * 0.5, h * 0.5, 200, accent.brighter(), 0.5, 12);
    }

    private void blob(double x, double y, double r, Color color, double opacity, double seconds) {
        Circle c = new Circle(r);
        c.setFill(new RadialGradient(0, 0, 0.5, 0.5, 0.5, true, CycleMethod.NO_CYCLE,
                new Stop(0, color.deriveColor(0, 1, 1, opacity)), new Stop(1, Color.TRANSPARENT)));
        c.setTranslateX(x);
        c.setTranslateY(y);
        blobPane.getChildren().add(c);
        TranslateTransition drift = new TranslateTransition(Duration.seconds(seconds), c);
        drift.setToX(x + (Math.random() * 100 - 50));
        drift.setToY(y + (Math.random() * 100 - 50));
        drift.setAutoReverse(true);
        drift.setCycleCount(Animation.INDEFINITE);
        drift.setInterpolator(edu.linkup.utils.Motion.EASE_IN_OUT);
        drift.play();
        loops.add(drift);
    }

    // ───────────────────────── сценарій ─────────────────────────

    private void start() {
        // 1. Вікно відкривається
        window.setScaleX(0.94);
        window.setScaleY(0.94);
        FadeTransition winFade = new FadeTransition(edu.linkup.utils.Motion.T_SLOW, window);
        winFade.setToValue(1);
        winFade.setInterpolator(SMOOTH);
        ScaleTransition winScale = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, window);
        winScale.setToX(1);
        winScale.setToY(1);
        winScale.setInterpolator(SPRING);
        ParallelTransition open = new ParallelTransition(winFade, winScale);

        // 2. Логотип
        FadeTransition emblemFade = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, emblem);
        emblemFade.setToValue(1);
        PauseTransition emblemIntro = new PauseTransition(Duration.ZERO);
        emblemIntro.setOnFinished(e -> emblem.playIntro());
        ParallelTransition logo = new ParallelTransition(emblemFade, emblemIntro);
        logo.setDelay(Duration.millis(250));

        // 3. Літери — каскадом
        ParallelTransition word = new ParallelTransition();
        for (int i = 0; i < letters.size(); i++) {
            Label l = letters.get(i);
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, l);
            f.setToValue(1);
            TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_SLOW, l);
            t.setToY(0);
            t.setInterpolator(SPRING);
            Timeline unblur = new Timeline(new KeyFrame(Duration.millis(450),
                    new KeyValue(((GaussianBlur) l.getEffect()).radiusProperty(), 0, SMOOTH)));
            ParallelTransition p = new ParallelTransition(f, t, unblur);
            p.setDelay(Duration.millis(65 * i));
            word.getChildren().add(p);
        }

        FadeTransition tagFade = new FadeTransition(edu.linkup.utils.Motion.T_SLOW, tagline);
        tagFade.setToValue(1);
        TranslateTransition tagMove = new TranslateTransition(edu.linkup.utils.Motion.T_SLOW, tagline);
        tagMove.setToY(0);
        tagMove.setInterpolator(SPRING);
        ParallelTransition tag = new ParallelTransition(tagFade, tagMove);

        // 4. Смужка завантаження
        FadeTransition trackIn = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, progressTrack);
        trackIn.setToValue(1);
        Timeline fill = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(progressFill.maxWidthProperty(), 0), new KeyValue(progressFill.prefWidthProperty(), 0)),
                new KeyFrame(Duration.millis(1300),
                        new KeyValue(progressFill.maxWidthProperty(), 180, SMOOTH),
                        new KeyValue(progressFill.prefWidthProperty(), 180, SMOOTH)));
        SequentialTransition progress = new SequentialTransition(trackIn, fill);

        ParallelTransition reveal = new ParallelTransition(word, withDelay(tag, 420), withDelay(progress, 520));

        show = new SequentialTransition(open, logo, withDelay(reveal, 250), new PauseTransition(Duration.millis(250)));
        show.setOnFinished(e -> finish());
        show.play();
    }

    /** 5. «Відправка» і перехід до вікна входу. */
    private void finish() {
        if (finishing) return;
        finishing = true;
        if (show != null) show.stop();
        // Якщо пропустили на початку — доводимо все до кінцевого вигляду
        window.setOpacity(1);
        window.setScaleX(1);
        window.setScaleY(1);

        emblem.setOpacity(1);
        emblem.burst();

        Node column = content.getChildren().isEmpty() ? content : content.getChildren().get(0);
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, column);
        f.setToValue(0);
        f.setInterpolator(SMOOTH);
        ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, column);
        s.setToX(1.06);
        s.setToY(1.06);
        s.setInterpolator(SMOOTH);
        ParallelTransition out = new ParallelTransition(f, s);
        out.setDelay(Duration.millis(260));
        // Фон лишається: вікно входу з'явиться поверх нього на тому самому місці
        out.setOnFinished(e -> App.openMainWindow());
        out.play();

        // Плями зупиняємо, коли інтро-вікно закриється
        rootPane.sceneProperty().addListener((o, a, b) -> { if (b == null) loops.forEach(Animation::stop); });
        if (rootPane.getScene() != null && rootPane.getScene().getWindow() != null) {
            rootPane.getScene().getWindow().addEventHandler(javafx.stage.WindowEvent.WINDOW_HIDDEN, ev -> loops.forEach(Animation::stop));
        }
    }

    private static Animation withDelay(Animation a, double ms) {
        a.setDelay(Duration.millis(ms));
        return a;
    }

    private static String tr(String key, String fallback) {
        try {
            String v = edu.linkup.utils.LanguageManager.getInstance().getString(key);
            return (v == null || v.isBlank() || v.equals(key)) ? fallback : v;
        } catch (Exception e) {
            return fallback;
        }
    }
}
