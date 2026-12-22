package edu.linkup.controller.chat;

import edu.linkup.utils.Motion;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaView;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.stage.Modality;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import javafx.util.Duration;

import java.util.List;

/**
 * Повноекранний перегляд фото й відео з «героєм», як у Фото на iOS: саме зображення летить
 * з бульбашки на весь екран і назад, а темне тло окремо проявляється й гасне.
 *
 * <h2>Геометрія</h2>
 * Один параметр {@code progress} (0 — у бульбашці, 1 — на весь екран) задає три речі одночасно:
 * прямокутник картинки (від «покриває бульбашку» до «вписана в екран»), кліп (від видимої в бульбашці
 * частини до всієї картинки) і заокруглення (від кутів бульбашки до 0). Тому пропорції зображення
 * ніколи не спотворюються, а обрізана по центру плитка альбому плавно «розкривається» до повного кадру.
 * Раніше масштабувалось усе вікно з різними коефіцієнтами по X і Y — картинка сплющувалась.
 *
 * <h2>Закриття</h2>
 * ✕, Esc, клік по тлу або змах униз (як на iPhone): тягнеш — картинка йде за пальцем, тло світлішає;
 * відпустив далі ніж 110 px — закривається з поточного місця, інакше повертається.
 */
public final class MediaViewer {

    private static final double MARGIN = 36;           // відступ картинки від країв екрана
    private static final double VIDEO_BAR = 92;         // місце під панель керування відео
    private static final double DISMISS_DISTANCE = 110;
    private static final Duration OPEN = Duration.millis(340), CLOSE = Duration.millis(300);
    private static final Interpolator EASE = Motion.EMPHASIZED;

    private final Stage stage = new Stage();
    private final Pane layer = new Pane();
    private final Region backdrop = new Region();
    private final ImageView flyer = new ImageView();
    private final Rectangle clip = new Rectangle();
    private final DoubleProperty progress = new SimpleDoubleProperty(0);
    private final StackPane chrome = new StackPane();   // кнопка закриття (+ панель відео)

    private final Node source;
    private final Rectangle2D screen;
    private Rectangle2D from;        // прямокутник джерела (бульбашка) в координатах вікна
    private Rectangle2D fromImage;   // картинка, що покриває джерело (з урахуванням обрізки)
    private Rectangle2D to;          // картинка, вписана в екран
    private final double sourceArc;
    private double dragY;            // зсув від змаху вниз
    private boolean closing;
    private Timeline anim;

    // ── відео ──
    private MediaPlayer player;
    private MediaView mediaView;

    private MediaViewer(Node source, Image image, boolean video) {
        this.source = source;
        Bounds sb = source.localToScreen(source.getBoundsInLocal());
        List<Screen> screens = Screen.getScreensForRectangle(sb.getMinX(), sb.getMinY(), Math.max(1, sb.getWidth()), Math.max(1, sb.getHeight()));
        this.screen = (screens.isEmpty() ? Screen.getPrimary() : screens.get(0)).getBounds();
        this.from = new Rectangle2D(sb.getMinX() - screen.getMinX(), sb.getMinY() - screen.getMinY(), sb.getWidth(), sb.getHeight());
        this.sourceArc = 10;   // радіус кутів медіа в бульбашці (MessageRenderer)

        double iw = image.getWidth() > 0 ? image.getWidth() : sb.getWidth();
        double ih = image.getHeight() > 0 ? image.getHeight() : sb.getHeight();
        // Звідки: картинка в масштабі, що повністю покриває бульбашку (для «cover»-плиток частина за кліпом)
        double cover = Math.max(from.getWidth() / iw, from.getHeight() / ih);
        this.fromImage = centered(from, iw * cover, ih * cover);
        // Куди: вписана в екран (для відео — над панеллю керування)
        double availW = screen.getWidth() - MARGIN * 2;
        double availH = screen.getHeight() - MARGIN * 2 - (video ? VIDEO_BAR : 0);
        double fit = Math.min(availW / iw, availH / ih);
        this.to = new Rectangle2D((screen.getWidth() - iw * fit) / 2, MARGIN + (availH - ih * fit) / 2, iw * fit, ih * fit);

        backdrop.setStyle("-fx-background-color: rgba(0,0,0,0.94);");
        backdrop.setOpacity(0);
        backdrop.setOnMouseClicked(e -> close());

        flyer.setImage(image);
        flyer.setPreserveRatio(false);
        flyer.setSmooth(true);
        flyer.setClip(clip);
        flyer.setManaged(false);
        progress.addListener((o, a, b) -> layoutFlyer());

        Button closeBtn = roundButton("M19.28 18.22A0.75 0.75 0 0 1 18.22 19.28L12 13.06L5.78 19.28A0.75 0.75 0 0 1 4.72 18.22L10.94 12L4.72 5.78A0.75 0.75 0 0 1 5.78 4.72L12 10.94L18.22 4.72A0.75 0.75 0 0 1 19.28 5.78L13.06 12Z", 0.8);
        closeBtn.setOnAction(e -> close());
        StackPane.setAlignment(closeBtn, Pos.TOP_RIGHT);
        StackPane.setMargin(closeBtn, new Insets(18));
        chrome.getChildren().add(closeBtn);
        chrome.setPickOnBounds(false);
        chrome.setOpacity(0);

        StackPane root = new StackPane(backdrop, layer, chrome);
        layer.getChildren().add(flyer);
        layer.setPickOnBounds(false);
        installSwipeToDismiss();

        Scene scene = new Scene(root, screen.getWidth(), screen.getHeight(), Color.TRANSPARENT);
        for (String css : new String[]{"styles_global.css", "design.css"}) {
            var url = MediaViewer.class.getResource("/edu/linkup/styles/" + css);
            if (url != null) scene.getStylesheets().add(url.toExternalForm());
        }
        scene.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) close();
            else if (e.getCode() == KeyCode.SPACE && player != null) togglePlay();
        });
        stage.initStyle(StageStyle.TRANSPARENT);
        stage.initModality(Modality.APPLICATION_MODAL);
        Window owner = source.getScene() != null ? source.getScene().getWindow() : null;
        if (owner != null) stage.initOwner(owner);
        stage.setX(screen.getMinX());
        stage.setY(screen.getMinY());
        stage.setWidth(screen.getWidth());
        stage.setHeight(screen.getHeight());
        stage.setScene(scene);
        edu.linkup.utils.ThemeManager.getInstance().setScene(scene);   // токени теми (акцент, кольори) для слайдерів і кнопок
        stage.setOnCloseRequest(e -> { e.consume(); close(); });
        layoutFlyer();
    }

    // ═══════════════════════════ публічне API ═══════════════════════════

    /** Відкрити фото з бульбашки {@code source} (зазвичай її ImageView). */
    public static void showImage(Image image, Node source) {
        if (image == null || source == null || source.getScene() == null) return;
        new MediaViewer(source, image, false).open(null);
    }

    /**
     * Відкрити відео: летить кадр-прев'ю, після прильоту — плеєр на тому ж місці.
     *
     * @param url    адреса або file: URI відео
     * @param poster кадр-прев'ю з бульбашки (може бути ще не завантажений)
     */
    public static void showVideo(String url, Image poster, Node source) {
        if (url == null || source == null || source.getScene() == null) return;
        Image p = poster != null && !poster.isError() && poster.getWidth() > 0 ? poster
                : new javafx.scene.image.WritableImage(16, 9);   // прев'ю ще немає — летить порожня рамка 16:9
        MediaViewer v = new MediaViewer(source, p, true);
        v.open(url);
    }

    // ═══════════════════════════ відкриття / закриття ═══════════════════════════

    private void open(String videoUrl) {
        stage.show();
        // Джерело ховаємо, лише коли копія вже на екрані точно поверх нього — без мигання
        javafx.application.Platform.runLater(() -> {
            source.setVisible(false);
            animateTo(1, OPEN, () -> { if (videoUrl != null) startVideo(videoUrl); });
            fade(backdrop, 1, Motion.T_MEDIUM);
            fade(chrome, 1, Motion.T_MEDIUM);
        });
        stage.getScene().getRoot().requestFocus();
    }

    private void close() {
        if (closing) return;
        closing = true;
        if (player != null) {
            // Летить поточний кадр відео, а не прев'ю з початку
            Image frame = mediaView.snapshot(null, null);
            flyer.setImage(frame);
            flyer.setVisible(true);
            mediaView.setVisible(false);
            player.pause();
        }
        fade(chrome, 0, Motion.T_FAST);
        fade(backdrop, 0, CLOSE);
        animateTo(0, CLOSE, () -> {
            source.setVisible(true);          // спершу оригінал у чаті під копією…
            if (player != null) player.dispose();
            stage.close();                    // …і лише тоді закриваємо — передача без мигання
        });
    }

    private void animateTo(double target, Duration d, Runnable after) {
        if (anim != null) anim.stop();
        anim = new Timeline(new KeyFrame(d, new KeyValue(progress, target, EASE)));
        anim.setOnFinished(e -> { if (after != null) after.run(); });
        anim.play();
    }

    /** Геометрія летючої картинки для поточного progress (і зсуву від змаху). */
    private void layoutFlyer() {
        double t = progress.get();
        double x = lerp(fromImage.getMinX(), to.getMinX(), t);
        double y = lerp(fromImage.getMinY(), to.getMinY(), t) + dragY;
        double w = lerp(fromImage.getWidth(), to.getWidth(), t);
        double h = lerp(fromImage.getHeight(), to.getHeight(), t);
        flyer.setLayoutX(x);
        flyer.setLayoutY(y);
        flyer.setFitWidth(Math.max(1, w));
        flyer.setFitHeight(Math.max(1, h));

        // Кліп у координатах картинки: від видимої в бульбашці частини до всієї картинки
        double cx = lerp(from.getMinX() - fromImage.getMinX(), 0, t);
        double cy = lerp(from.getMinY() - fromImage.getMinY(), 0, t);
        double cw = lerp(from.getWidth(), w, t);
        double ch = lerp(from.getHeight(), h, t);
        clip.setX(cx);
        clip.setY(cy);
        clip.setWidth(Math.max(1, cw));
        clip.setHeight(Math.max(1, ch));
        double arc = lerp(sourceArc, 0, t) * 2;
        clip.setArcWidth(arc);
        clip.setArcHeight(arc);
    }

    // ═══════════════════════════ змах униз ═══════════════════════════

    private void installSwipeToDismiss() {
        double[] start = new double[1];
        flyer.setOnMousePressed(e -> start[0] = e.getScreenY() - dragY);
        flyer.setOnMouseDragged(e -> {
            if (closing || progress.get() < 1) return;
            dragY = Math.max(-80, e.getScreenY() - start[0]);
            backdrop.setOpacity(Math.max(0.15, 1 - Math.abs(dragY) / 420));
            layoutFlyer();
        });
        flyer.setOnMouseReleased(e -> {
            if (closing) return;
            if (dragY > DISMISS_DISTANCE) { close(); return; }
            // Повернути на місце
            DoubleProperty dy = new SimpleDoubleProperty(dragY);
            dy.addListener((o, a, b) -> { dragY = b.doubleValue(); layoutFlyer(); });
            new Timeline(new KeyFrame(Motion.T_BASE, new KeyValue(dy, 0, Motion.EASE_OUT))).play();
            fade(backdrop, 1, Motion.T_BASE);
        });
        // Клік по самій картинці не закриває (тло — закриває)
        flyer.setOnMouseClicked(e -> { if (player != null && Math.abs(dragY) < 2) togglePlay(); e.consume(); });
    }

    // ═══════════════════════════ відео ═══════════════════════════

    private SVGPath playIcon;
    private Slider progressBar;
    private Label time;

    private void startVideo(String url) {
        try {
            player = new MediaPlayer(new Media(url));
        } catch (Exception e) {
            System.err.println("[video] не вдалося відкрити: " + e.getMessage());
            return;
        }
        mediaView = new MediaView(player);
        mediaView.setPreserveRatio(true);
        mediaView.setManaged(false);
        mediaView.setLayoutX(to.getMinX());
        mediaView.setLayoutY(to.getMinY());
        mediaView.setFitWidth(to.getWidth());
        mediaView.setFitHeight(to.getHeight());
        mediaView.setOpacity(0);
        mediaView.setOnMouseClicked(e -> togglePlay());
        layer.getChildren().add(mediaView);
        chrome.getChildren().add(controls());

        player.setOnReady(() -> {
            // Кадр відео може мати інші пропорції, ніж прев'ю — підганяємо під справжні
            double vw = player.getMedia().getWidth(), vh = player.getMedia().getHeight();
            if (vw > 0 && vh > 0) {
                double availW = screen.getWidth() - MARGIN * 2, availH = screen.getHeight() - MARGIN * 2 - VIDEO_BAR;
                double fit = Math.min(availW / vw, availH / vh);
                to = new Rectangle2D((screen.getWidth() - vw * fit) / 2, MARGIN + (availH - vh * fit) / 2, vw * fit, vh * fit);
                mediaView.setLayoutX(to.getMinX());
                mediaView.setLayoutY(to.getMinY());
                mediaView.setFitWidth(to.getWidth());
                mediaView.setFitHeight(to.getHeight());
                // Назад полетить кадр у цих пропорціях
                double cover = Math.max(from.getWidth() / vw, from.getHeight() / vh);
                fromImage = centered(from, vw * cover, vh * cover);
            }
            player.play();
            updatePlayIcon();
            FadeTransition in = new FadeTransition(Motion.T_MEDIUM, mediaView);
            in.setToValue(1);
            in.setOnFinished(e -> flyer.setVisible(false));
            in.play();
        });
        player.setOnEndOfMedia(() -> { player.seek(Duration.ZERO); player.pause(); updatePlayIcon(); });
        player.statusProperty().addListener((o, a, b) -> updatePlayIcon());
        player.currentTimeProperty().addListener((o, a, b) -> {
            Duration total = player.getTotalDuration();
            if (total == null || total.toMillis() <= 0) return;
            if (!progressBar.isValueChanging()) progressBar.setValue(b.toMillis() / total.toMillis() * 100);
            time.setText(format(b.toMillis()) + " / " + format(total.toMillis()));
        });
    }

    /** Панель керування: ▶/❚❚, прогрес (клік і перетягування), час, гучність. */
    private Node controls() {
        Button play = roundButton("M20.25 4.5L20.25 19.5A1.5 1.5 0 0 1 18.75 21L15 21A1.5 1.5 0 0 1 13.5 19.5L13.5 4.5A1.5 1.5 0 0 1 15 3L18.75 3A1.5 1.5 0 0 1 20.25 4.5ZM9 3L5.25 3A1.5 1.5 0 0 0 3.75 4.5L3.75 19.5A1.5 1.5 0 0 0 5.25 21L9 21A1.5 1.5 0 0 0 10.5 19.5L10.5 4.5A1.5 1.5 0 0 0 9 3Z", 0.85);
        playIcon = (SVGPath) play.getGraphic();
        play.setOnAction(e -> togglePlay());

        progressBar = new Slider(0, 100, 0);
        progressBar.getStyleClass().add("video-progress-slider");
        HBox.setHgrow(progressBar, Priority.ALWAYS);
        Runnable seek = () -> {
            if (player != null && player.getTotalDuration() != null)
                player.seek(player.getTotalDuration().multiply(progressBar.getValue() / 100));
        };
        progressBar.valueChangingProperty().addListener((o, was, now) -> { if (!now) seek.run(); });
        progressBar.setOnMouseReleased(e -> seek.run());   // клік по доріжці

        time = new Label("00:00 / 00:00");
        time.getStyleClass().add("video-time-label");
        time.setMinWidth(Region.USE_PREF_SIZE);

        Slider volume = new Slider(0, 1, 0.8);
        volume.getStyleClass().add("video-player-volume-slider");
        volume.setPrefWidth(96);
        player.volumeProperty().bind(volume.valueProperty());

        HBox bar = new HBox(14, play, progressBar, time, icon("M14.58 2.33A0.75 0.75 0 0 0 13.79 2.41L7.24 7.5L3 7.5A1.5 1.5 0 0 0 1.5 9L1.5 15A1.5 1.5 0 0 0 3 16.5L7.24 16.5L13.79 21.59A0.75 0.75 0 0 0 15 21L15 3A0.75 0.75 0 0 0 14.58 2.33ZM3 9L6.75 9L6.75 15L3 15ZM13.5 19.47L8.25 15.38L8.25 8.62L13.5 4.53ZM18.56 9.52A3.75 3.75 0 0 1 18.56 14.48A0.75 0.75 0 0 1 17.44 13.49A2.25 2.25 0 0 0 17.44 10.51A0.75 0.75 0 0 1 18.56 9.52ZM23.25 12A7.49 7.49 0 0 1 21.34 17A0.75 0.75 0 0 1 20.22 16A6 6 0 0 0 20.22 8A0.75 0.75 0 1 1 21.34 7A7.48 7.48 0 0 1 23.25 12Z", 0.8), volume);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.getStyleClass().add("media-viewer-bar");
        bar.setMaxWidth(Math.min(760, screen.getWidth() - 80));
        bar.setMaxHeight(Region.USE_PREF_SIZE);
        StackPane.setAlignment(bar, Pos.BOTTOM_CENTER);
        StackPane.setMargin(bar, new Insets(0, 0, 26, 0));
        return bar;
    }

    private void togglePlay() {
        if (player == null) return;
        if (player.getStatus() == MediaPlayer.Status.PLAYING) player.pause(); else player.play();
    }

    private void updatePlayIcon() {
        if (playIcon == null || player == null) return;
        boolean playing = player.getStatus() == MediaPlayer.Status.PLAYING;
        playIcon.setContent(playing ? "M20.25 4.5L20.25 19.5A1.5 1.5 0 0 1 18.75 21L15 21A1.5 1.5 0 0 1 13.5 19.5L13.5 4.5A1.5 1.5 0 0 1 15 3L18.75 3A1.5 1.5 0 0 1 20.25 4.5ZM9 3L5.25 3A1.5 1.5 0 0 0 3.75 4.5L3.75 19.5A1.5 1.5 0 0 0 5.25 21L9 21A1.5 1.5 0 0 0 10.5 19.5L10.5 4.5A1.5 1.5 0 0 0 9 3Z" : "M22.5 12A1.48 1.48 0 0 1 21.79 13.27L8.28 21.53A1.5 1.5 0 0 1 6.76 21.56A1.49 1.49 0 0 1 6 20.26L6 3.74A1.49 1.49 0 0 1 6.76 2.44A1.5 1.5 0 0 1 8.28 2.47L21.79 10.73A1.48 1.48 0 0 1 22.5 12Z");
    }

    // ═══════════════════════════ дрібниці ═══════════════════════════

    private static Button roundButton(String svg, double scale) {
        Button b = new Button();
        b.setGraphic(icon(svg, scale));
        b.getStyleClass().add("media-viewer-btn");
        b.setFocusTraversable(false);
        return b;
    }

    private static SVGPath icon(String svg, double scale) {
        SVGPath p = new SVGPath();
        p.setContent(svg);
        p.setScaleX(scale);
        p.setScaleY(scale);
        p.setFill(Color.WHITE);
        return p;
    }

    private static void fade(Node n, double to, Duration d) {
        FadeTransition f = new FadeTransition(d, n);
        f.setToValue(to);
        f.setInterpolator(Motion.EASE_OUT);
        f.play();
    }

    private static Rectangle2D centered(Rectangle2D box, double w, double h) {
        return new Rectangle2D(box.getMinX() + (box.getWidth() - w) / 2, box.getMinY() + (box.getHeight() - h) / 2, w, h);
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private static String format(double millis) {
        int s = (int) (millis / 1000);
        return String.format("%02d:%02d", s / 60, s % 60);
    }
}
