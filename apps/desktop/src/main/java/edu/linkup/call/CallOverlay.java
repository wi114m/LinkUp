package edu.linkup.call;

import edu.linkup.utils.Squircle;
import javafx.animation.Animation;
import javafx.animation.AnimationTimer;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.beans.InvalidationListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.ImagePattern;
import javafx.scene.paint.Paint;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

/**
 * Інтерфейс дзвінка:
 *  • картка вхідного дзвінка (у вікні — зі склом; якщо вікно неактивне — окреме вікно поверх усіх);
 *  • повноекранна сцена розмови (темна, з розмитим аватаром або відео співрозмовника, своє відео — у кутку);
 *  • згорнутий дзвінок — плаваюча картка в кутку вікна, щоб можна було переписуватися під час розмови.
 */
public final class CallOverlay implements CallManager.Ui {

    /** Те, що потрібно від головного вікна. */
    public interface Host {
        StackPane root();
        Stage stage();
        Paint initials(String key, String name);
        void toast(String text);
        /** Скляна підкладка для картки у вікні (або null — тоді суцільна). */
        Node glass(double radius);
        /** Висота власної шапки вікна — сцену дзвінка ставимо під неї, щоб вікно можна було рухати й закрити. */
        default double topInset() { return 0; }
    }

    // ── іконки (Material) ──
    public static final String ICON_PHONE = "M20.85 14.86L16.43 12.88L16.42 12.87A1.5 1.5 0 0 0 15 13A0.76 0.76 0 0 0 14.93 13.05L12.64 15C11.2 14.3 9.71 12.82 9 11.39L10.95 9.07C10.97 9.05 10.99 9.03 11.01 9A1.5 1.5 0 0 0 11.13 7.59L11.13 7.58L9.14 3.15A1.5 1.5 0 0 0 7.59 2.26A5.27 5.27 0 0 0 3 7.5C3 14.94 9.06 21 16.5 21A5.27 5.27 0 0 0 21.74 16.41A1.5 1.5 0 0 0 20.85 14.86ZM16.5 19.5A12.01 12.01 0 0 1 4.5 7.5A3.77 3.77 0 0 1 7.77 3.75A0.06 0.06 0 0 0 7.77 3.76L9.74 8.17L7.8 10.49A0.57 0.57 0 0 0 7.75 10.56A1.5 1.5 0 0 0 7.65 12.03C8.5 13.77 10.25 15.51 12.01 16.35A1.5 1.5 0 0 0 13.48 16.25A0.79 0.79 0 0 0 13.55 16.19L15.83 14.25L20.24 16.22L20.24 16.22S20.25 16.22 20.25 16.22A3.77 3.77 0 0 1 16.5 19.5Z";
    public static final String ICON_END = "M22.15 15.17A1.5 1.5 0 0 1 20.43 15.65L15.83 14.02L15.81 14.01A1.5 1.5 0 0 1 14.9 12.92L14.31 10.13L14.31 10.13A7.17 7.17 0 0 0 9.66 10.14L9.1 12.91A1.5 1.5 0 0 1 8.19 14.01L8.16 14.02L3.57 15.65A1.48 1.48 0 0 1 3.03 15.75A1.5 1.5 0 0 1 1.85 15.17C0.23 13.09 0.41 10.33 2.29 8.45C7.55 3.19 16.44 3.19 21.71 8.45L21.71 8.45C23.59 10.32 23.77 13.09 22.15 15.17ZM20.25 18L3.75 18A0.75 0.75 0 0 0 3.75 19.5L20.25 19.5A0.75 0.75 0 0 0 20.25 18Z";
    public static final String ICON_MIC = "M12 16.5A4.5 4.5 0 0 0 16.5 12L16.5 6A4.5 4.5 0 0 0 7.5 6L7.5 12A4.5 4.5 0 0 0 12 16.5ZM9 6A3 3 0 0 1 15 6L15 12A3 3 0 0 1 9 12ZM12.75 19.46L12.75 22.5A0.75 0.75 0 0 1 11.25 22.5L11.25 19.46A7.51 7.51 0 0 1 4.5 12A0.75 0.75 0 0 1 6 12A6 6 0 0 0 18 12A0.75 0.75 0 0 1 19.5 12A7.51 7.51 0 0 1 12.75 19.46Z";
    public static final String ICON_MIC_OFF = "M20.05 20.5L5.05 4A0.75 0.75 0 0 0 3.94 5L7.5 8.91L7.5 12A4.5 4.5 0 0 0 13.98 16.04L15.02 17.19A5.94 5.94 0 0 1 12 18A6.01 6.01 0 0 1 6 12A0.75 0.75 0 0 0 4.5 12A7.51 7.51 0 0 0 11.25 19.46L11.25 22.5A0.75 0.75 0 0 0 12.75 22.5L12.75 19.46A7.39 7.39 0 0 0 16.05 18.32L18.95 21.5A0.75 0.75 0 1 0 20.05 20.49ZM12 15A3 3 0 0 1 9 12L9 10.56L12.91 14.86A3 3 0 0 1 12 15ZM17.39 14.63A5.94 5.94 0 0 0 18 12A0.75 0.75 0 0 1 19.5 12A7.42 7.42 0 0 1 18.74 15.29A0.75 0.75 0 0 1 18.07 15.71A0.74 0.74 0 0 1 17.74 15.64A0.75 0.75 0 0 1 17.39 14.63ZM7.88 4.21A4.5 4.5 0 0 1 16.5 6L16.5 12A4.61 4.61 0 0 1 16.48 12.47A0.75 0.75 0 0 1 15.73 13.14A0.76 0.76 0 0 1 15.65 13.14A0.75 0.75 0 0 1 14.98 12.32C14.99 12.21 15 12.11 15 12L15 6A3 3 0 0 0 9.25 4.8A0.75 0.75 0 1 1 7.88 4.21Z";
    public static final String ICON_CAM = "M23.6 6.84A0.75 0.75 0 0 0 22.83 6.88L19.5 9.1L19.5 6.75A1.5 1.5 0 0 0 18 5.25L3 5.25A1.5 1.5 0 0 0 1.5 6.75L1.5 17.25A1.5 1.5 0 0 0 3 18.75L18 18.75A1.5 1.5 0 0 0 19.5 17.25L19.5 14.91L22.83 17.13A0.75 0.75 0 0 0 23.25 17.25A0.75 0.75 0 0 0 24 16.5L24 7.5A0.75 0.75 0 0 0 23.6 6.84ZM18 17.25L3 17.25L3 6.75L18 6.75L18 17.25ZM22.5 15.1L19.5 13.1L19.5 10.9L22.5 8.91Z";
    public static final String ICON_CAM_OFF = "M23.6 6.84A0.75 0.75 0 0 0 22.83 6.88L19.5 9.1L19.5 6.75A1.5 1.5 0 0 0 18 5.25L10.6 5.25A0.75 0.75 0 0 0 10.6 6.75L18 6.75L18 14.97A0.75 0.75 0 0 0 19.5 14.97L19.5 14.91L22.83 17.13A0.75 0.75 0 0 0 23.25 17.25A0.75 0.75 0 0 0 24 16.5L24 7.5A0.75 0.75 0 0 0 23.6 6.84ZM22.5 15.1L19.5 13.1L19.5 10.9L22.5 8.91ZM5.05 3.25A0.75 0.75 0 1 0 3.94 4.25L4.85 5.25L3 5.25A1.5 1.5 0 0 0 1.5 6.75L1.5 17.25A1.5 1.5 0 0 0 3 18.75L17.12 18.75L18.95 20.75A0.75 0.75 0 1 0 20.05 19.75ZM3 17.25L3 6.75L6.21 6.75L15.76 17.25Z";
    public static final String ICON_MINIMIZE = "M11.47 17.03L3.97 9.53A0.75 0.75 0 0 1 5.03 8.47L12 15.44L18.97 8.47A0.75 0.75 0 0 1 20.03 9.53L12.53 17.03A0.75 0.75 0 0 1 11.47 17.03Z";
    public static final String ICON_EXPAND = "M20.25 4.5L20.25 9A0.75 0.75 0 0 1 18.75 9L18.75 5.25L15 5.25A0.75 0.75 0 0 1 15 3.75L19.5 3.75A0.75 0.75 0 0 1 20.25 4.5ZM9 18.75L5.25 18.75L5.25 15A0.75 0.75 0 0 0 3.75 15L3.75 19.5A0.75 0.75 0 0 0 4.5 20.25L9 20.25A0.75 0.75 0 0 0 9 18.75ZM19.5 14.25A0.75 0.75 0 0 0 18.75 15L18.75 18.75L15 18.75A0.75 0.75 0 0 0 15 20.25L19.5 20.25A0.75 0.75 0 0 0 20.25 19.5L20.25 15A0.75 0.75 0 0 0 19.5 14.25ZM9 3.75L4.5 3.75A0.75 0.75 0 0 0 3.75 4.5L3.75 9A0.75 0.75 0 0 0 5.25 9L5.25 5.25L9 5.25A0.75 0.75 0 0 0 9 3.75Z";
    public static final String ICON_CHEVRON_UP = "M12.53 6.97L20.03 14.47A0.75 0.75 0 0 1 18.97 15.53L12 8.56L5.03 15.53A0.75 0.75 0 0 1 3.97 14.47L11.47 6.97A0.75 0.75 0 0 1 12.53 6.97Z";
    public static final String ICON_CHECK = "M21.53 7.28L9.53 19.28A0.75 0.75 0 0 1 8.47 19.28L3.22 14.03A0.75 0.75 0 0 1 4.28 12.97L9 17.69L20.47 6.22A0.75 0.75 0 0 1 21.53 7.28Z";
    public static final String ICON_LOCK = "M19.5 7.5L16.5 7.5L16.5 5.25A4.5 4.5 0 0 0 7.5 5.25L7.5 7.5L4.5 7.5A1.5 1.5 0 0 0 3 9L3 19.5A1.5 1.5 0 0 0 4.5 21L19.5 21A1.5 1.5 0 0 0 21 19.5L21 9A1.5 1.5 0 0 0 19.5 7.5ZM9 5.25A3 3 0 0 1 15 5.25L15 7.5L9 7.5ZM19.5 19.5L4.5 19.5L4.5 9L19.5 9L19.5 19.5Z";
    public static final String ICON_OUT = "M18.58 6.17L18.58 15.71A0.75 0.75 0 0 1 17.08 15.71L17.08 7.98L6.7 18.36A0.75 0.75 0 0 1 5.64 17.3L16.02 6.92L8.29 6.92A0.75 0.75 0 0 1 8.29 5.42L17.83 5.42A0.75 0.75 0 0 1 18.58 6.17Z";
    public static final String ICON_IN = "M5.42 17.83L5.42 8.29A0.75 0.75 0 0 1 6.92 8.29L6.92 16.02L17.3 5.64A0.75 0.75 0 0 1 18.36 6.7L7.98 17.08L15.71 17.08A0.75 0.75 0 0 1 15.71 18.58L6.17 18.58A0.75 0.75 0 0 1 5.42 17.83Z";
    public static final String ICON_MISSED = "M5.42 17.83L5.42 8.29A0.75 0.75 0 0 1 6.92 8.29L6.92 16.02L17.3 5.64A0.75 0.75 0 0 1 18.36 6.7L7.98 17.08L15.71 17.08A0.75 0.75 0 0 1 15.71 18.58L6.17 18.58A0.75 0.75 0 0 1 5.42 17.83Z";

    private static final Interpolator SPRING = edu.linkup.utils.Motion.EMPHASIZED;
    private static final String CSS = CallOverlay.class.getResource("/edu/linkup/styles/call.css").toExternalForm();

    private final Host host;
    private final CallManager cm = CallManager.get();

    // сцена розмови
    private StackPane screen;
    private StackPane remoteBox, localPip;
    private ImageView bgImage;
    private Squircle avatar, speakRing;
    private Group pulse;
    private Timeline pulseAnim;
    private VBox center;
    private HBox compact;
    private Label nameLabel, statusLabel, compactStatus;
    private HBox remoteMutedChip;
    private Button micBtn, camBtn, endBtn;
    private VBox controlsWrap;
    private VBox cameraMenu;
    private HBox controls;
    private AnimationTimer ticker;
    private long lastMouseMove;
    private boolean controlsShown = true;

    // згорнутий
    private boolean minimized;
    private VBox mini;
    private StackPane miniVideo;
    private Label miniStatus;
    private Button miniMic;

    // вхідний
    private Node incomingCard;
    private Stage incomingStage;
    private Timeline incomingPulse;

    private final InvalidationListener mediaListener = o -> refreshMedia();
    private final InvalidationListener controlsListener = o -> refreshControls();

    public CallOverlay(Host host) {
        this.host = host;
        if (!host.root().getStylesheets().contains(CSS)) host.root().getStylesheets().add(CSS);
        cm.setUi(this);
        cm.remoteCam.addListener(mediaListener);
        cm.camOn.addListener(mediaListener);
        cm.remoteView().hasFrameProperty().addListener(mediaListener);
        cm.localView().hasFrameProperty().addListener(mediaListener);
        cm.micOn.addListener(controlsListener);
        cm.camOn.addListener(controlsListener);
        cm.remoteMic.addListener(controlsListener);
        cm.phase.addListener(controlsListener);
    }

    // ═════════════════════════ CallManager.Ui ═════════════════════════

    @Override
    public void showCall() {
        hideIncoming();
        if (screen != null) {
            if (minimized) expand();
            return;
        }
        buildScreen();
        StackPane root = host.root();
        StackPane.setMargin(screen, new Insets(host.topInset(), 0, 0, 0));
        root.getChildren().add(screen);
        screen.setOpacity(0);
        screen.setScaleX(1.04);
        screen.setScaleY(1.04);
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, screen);
        f.setToValue(1);
        ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, screen);
        s.setToX(1);
        s.setToY(1);
        s.setInterpolator(SPRING);
        new ParallelTransition(f, s).play();

        center.setTranslateY(24);
        center.setOpacity(0);
        TranslateTransition ct = new TranslateTransition(edu.linkup.utils.Motion.T_SLOW, center);
        ct.setToY(0);
        ct.setInterpolator(SPRING);
        FadeTransition cf = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, center);
        cf.setToValue(1);
        ParallelTransition cp = new ParallelTransition(ct, cf);
        cp.setDelay(Duration.millis(80));
        cp.play();

        controlsWrap.setTranslateY(40);
        TranslateTransition bt = new TranslateTransition(edu.linkup.utils.Motion.T_SLOW, controlsWrap);
        bt.setToY(0);
        bt.setInterpolator(SPRING);
        bt.setDelay(Duration.millis(140));
        bt.play();

        screen.requestFocus();
        startTicker();
        refreshMedia();
        refreshControls();
    }

    @Override
    public void showIncoming() {
        hideIncoming();
        CallManager.Peer p = cm.peer();
        Stage stage = host.stage();
        boolean inWindow = stage != null && stage.isFocused() && !stage.isIconified();

        if (!inWindow) {
            try {
                edu.linkup.utils.NotificationManager.getInstance().showNotification(
                        "LinkUp | " + CallManager.tr("call.notify.incoming", "Вхідний дзвінок"),
                        displayName(p), p.chatId(), true, false);
            } catch (Exception ignored) {}
        }

        Node card = buildIncomingCard(!inWindow);
        incomingCard = card;
        if (inWindow) {
            StackPane.setAlignment(card, Pos.TOP_CENTER);
            StackPane.setMargin(card, new Insets(host.topInset() + 14, 0, 0, 0));
            host.root().getChildren().add(card);
            card.setTranslateY(-120);
            card.setOpacity(0);
            TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_SLOW, card);
            t.setToY(0);
            t.setInterpolator(SPRING);
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, card);
            f.setToValue(1);
            new ParallelTransition(t, f).play();
        } else {
            Stage s = new Stage(StageStyle.TRANSPARENT);
            s.setAlwaysOnTop(true);
            s.setTitle("LinkUp");
            if (stage != null) s.getIcons().setAll(stage.getIcons());
            StackPane wrap = new StackPane(card);
            wrap.setPadding(new Insets(18));
            wrap.setStyle("-fx-background-color: transparent;");
            Scene sc = new Scene(wrap, Color.TRANSPARENT);
            sc.getStylesheets().add(CSS);
            s.setScene(sc);
            s.sizeToScene();
            Rectangle2D vb = Screen.getPrimary().getVisualBounds();
            s.setOnShown(e -> {
                s.setX(vb.getMaxX() - s.getWidth() - 8);
                s.setY(vb.getMaxY() - s.getHeight() - 8);
            });
            card.setOpacity(0);
            card.setTranslateY(40);
            s.show();
            TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_SLOW, card);
            t.setToY(0);
            t.setInterpolator(SPRING);
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, card);
            f.setToValue(1);
            new ParallelTransition(t, f).play();
            incomingStage = s;
        }
    }

    @Override
    public void hideIncoming() {
        if (incomingPulse != null) { incomingPulse.stop(); incomingPulse = null; }
        Node card = incomingCard;
        Stage st = incomingStage;
        incomingCard = null;
        incomingStage = null;
        if (card == null) return;
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, card);
        f.setToValue(0);
        ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, card);
        s.setToX(0.94);
        s.setToY(0.94);
        ParallelTransition p = new ParallelTransition(f, s);
        p.setOnFinished(e -> {
            if (st != null) st.close();
            else host.root().getChildren().remove(card);
        });
        p.play();
    }

    @Override
    public void closeCall(String reasonKey) {
        if (screen == null) {
            cm.reset();
            return;
        }
        // Показуємо причину, ховаємо кнопки, і через мить — гасимо сцену
        String reason = statusText();
        statusLabel.setText(reason);
        statusLabel.getStyleClass().add("call-status-ended");
        compactStatus.setText(reason);
        fadeTo(center, 1);
        if (pulseAnim != null) pulseAnim.stop();
        closeCameraMenu();
        FadeTransition cf = new FadeTransition(edu.linkup.utils.Motion.T_BASE, controlsWrap);
        cf.setToValue(0.0);
        cf.play();
        if (minimized && mini != null) miniStatus.setText(CallManager.tr(reasonKey != null ? reasonKey : "call.end.ended", "Дзвінок завершено"));

        PauseTransition hold = new PauseTransition(Duration.millis(minimized ? 1100 : 1400));
        hold.setOnFinished(e -> {
            Node target = minimized && mini != null ? mini : screen;
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, target);
            f.setToValue(0);
            ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, target);
            s.setToX(0.96);
            s.setToY(0.96);
            ParallelTransition p = new ParallelTransition(f, s);
            p.setOnFinished(ev -> teardown());
            p.play();
        });
        hold.play();
    }

    @Override
    public void toast(String text) {
        host.toast(text);
    }

    // ═════════════════════════ сцена розмови ═════════════════════════

    private void buildScreen() {
        CallManager.Peer p = cm.peer();
        String name = displayName(p);

        screen = new StackPane();
        screen.getStyleClass().add("call-screen");
        screen.setFocusTraversable(true);
        screen.setPickOnBounds(true);

        // фон: розмитий аватар поверх градієнта
        Region grad = new Region();
        grad.getStyleClass().add("call-bg-grad");
        bgImage = new ImageView();
        bgImage.setPreserveRatio(false);
        bgImage.setEffect(new GaussianBlur(63));
        bgImage.setOpacity(0);
        bgImage.fitWidthProperty().bind(screen.widthProperty().multiply(1.2));
        bgImage.fitHeightProperty().bind(screen.heightProperty().multiply(1.2));
        bgImage.setManaged(false);
        screen.layoutBoundsProperty().addListener((o, a, b) -> {
            bgImage.setLayoutX(-b.getWidth() * 0.1);
            bgImage.setLayoutY(-b.getHeight() * 0.1);
        });
        Pane bgHolder = new Pane(bgImage);
        bgHolder.setMouseTransparent(true);
        Rectangle bgClip = new Rectangle();
        bgClip.widthProperty().bind(screen.widthProperty());
        bgClip.heightProperty().bind(screen.heightProperty());
        bgHolder.setClip(bgClip);

        // відео співрозмовника
        remoteBox = new StackPane();
        remoteBox.setOpacity(0);
        remoteBox.setMouseTransparent(true);
        VideoView rv = cm.remoteView();
        detach(rv);
        rv.setCornerRadius(0);
        rv.setCover(true);
        remoteBox.getChildren().add(rv);

        Region vignette = new Region();
        vignette.getStyleClass().add("call-vignette");
        vignette.setMouseTransparent(true);

        // центр: аватар, кільця, ім'я, стан
        avatar = new Squircle(64);
        avatar.setFill(host.initials(p.userId() != null ? p.userId() : name, name));
        speakRing = new Squircle(64);
        speakRing.setFill(Color.TRANSPARENT);
        speakRing.setStroke(Color.web("#3ddc84"));
        speakRing.setStrokeWidth(3);
        speakRing.setOpacity(0);
        pulse = new Group();
        for (int i = 0; i < 3; i++) {
            Squircle c = new Squircle(64);
            c.setFill(Color.TRANSPARENT);
            c.setStroke(Color.rgb(255, 255, 255, 0.5));
            c.setStrokeWidth(1.5);
            c.setOpacity(0);
            pulse.getChildren().add(c);
        }
        StackPane avatarStack = new StackPane(pulse, speakRing, avatar);
        avatarStack.setMinSize(260, 260);
        avatarStack.setPrefSize(260, 260);
        avatarStack.setMaxSize(260, 260);
        loadImage(p.avatarUrl(), img -> {
            avatar.setFill(new ImagePattern(img));
            bgImage.setImage(img);
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_SLOW, bgImage);
            f.setToValue(0.55);
            f.play();
        });

        nameLabel = new Label(name);
        nameLabel.getStyleClass().add("call-name");
        statusLabel = new Label();
        statusLabel.getStyleClass().add("call-status");
        remoteMutedChip = chip(ICON_MIC_OFF, CallManager.tr("call.remote_muted", "Мікрофон співрозмовника вимкнено"), true);
        remoteMutedChip.setVisible(false);
        remoteMutedChip.setManaged(false);
        center = new VBox(6, avatarStack, nameLabel, statusLabel, remoteMutedChip);
        VBox.setMargin(remoteMutedChip, new Insets(10, 0, 0, 0));
        center.setAlignment(Pos.CENTER);
        center.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        center.setMouseTransparent(true);
        StackPane.setMargin(center, new Insets(0, 0, 70, 0));

        // верхня панель: «зашифровано» + компактне ім'я (коли відео) + згорнути
        HBox lock = chip(ICON_LOCK, CallManager.tr("call.encrypted", "Зашифровано"), false);
        Label cName = new Label(name);
        cName.getStyleClass().add("call-compact-name");
        compactStatus = new Label();
        compactStatus.getStyleClass().add("call-compact-status");
        compact = new HBox(10, cName, compactStatus);
        compact.setAlignment(Pos.CENTER_LEFT);
        compact.setOpacity(0);
        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        Button minBtn = round(ICON_MINIMIZE, CallManager.tr("call.btn.minimize", "Згорнути"));
        minBtn.setOnAction(e -> minimize());
        HBox topBar = new HBox(12, lock, compact, grow, minBtn);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setPadding(new Insets(16, 18, 0, 18));
        topBar.setMaxHeight(Region.USE_PREF_SIZE);
        StackPane.setAlignment(topBar, Pos.TOP_CENTER);

        // своє відео
        localPip = new StackPane();
        localPip.getStyleClass().add("call-pip");
        localPip.setMinSize(224, 126);
        localPip.setPrefSize(224, 126);
        localPip.setMaxSize(224, 126);
        VideoView lv = cm.localView();
        detach(lv);
        lv.setCornerRadius(16);
        lv.setCover(true);
        localPip.getChildren().add(lv);
        localPip.setOpacity(0);
        localPip.setVisible(false);
        StackPane.setAlignment(localPip, Pos.TOP_RIGHT);
        StackPane.setMargin(localPip, new Insets(70, 18, 0, 0));
        makeDraggable(localPip, screen);

        // кнопки
        micBtn = control(ICON_MIC, "call-btn");
        micBtn.setOnAction(e -> cm.toggleMic());
        camBtn = control(ICON_CAM, "call-btn");
        camBtn.setOnAction(e -> cm.toggleCam());
        endBtn = control(ICON_END, "call-btn", "call-btn-end");
        endBtn.setOnAction(e -> cm.hangup());
        controls = new HBox(22,
                captioned(micBtn, CallManager.tr("call.btn.mic", "Мікрофон")),
                captioned(withCameraPicker(camBtn), CallManager.tr("call.btn.camera", "Камера")),
                captioned(endBtn, CallManager.tr("call.btn.end", "Завершити")));
        controls.setAlignment(Pos.CENTER);
        controls.getStyleClass().add("call-controls");
        controls.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        controlsWrap = new VBox(controls);
        controlsWrap.setAlignment(Pos.BOTTOM_CENTER);
        controlsWrap.setPickOnBounds(false);
        controlsWrap.setMaxHeight(Region.USE_PREF_SIZE);
        StackPane.setAlignment(controlsWrap, Pos.BOTTOM_CENTER);
        StackPane.setMargin(controlsWrap, new Insets(0, 0, 26, 0));

        screen.getChildren().addAll(grad, bgHolder, remoteBox, vignette, center, topBar, localPip, controlsWrap);

        // приховувати кнопки у відеорозмові, коли миша не рухається
        lastMouseMove = System.currentTimeMillis();
        screen.setOnMouseMoved(e -> { lastMouseMove = System.currentTimeMillis(); showControls(true); });
        screen.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                if (cameraMenu != null) closeCameraMenu();
                else minimize();
                e.consume();
            }
            else if (e.getCode() == KeyCode.M && e.isControlDown()) { cm.toggleMic(); e.consume(); }
        });

        startPulse();
    }

    private void startPulse() {
        if (pulseAnim != null) pulseAnim.stop();
        pulseAnim = new Timeline();
        int i = 0;
        for (Node n : pulse.getChildren()) {
            double d = i++ * 700;
            pulseAnim.getKeyFrames().addAll(
                    new KeyFrame(Duration.millis(d), new KeyValue(n.scaleXProperty(), 1), new KeyValue(n.scaleYProperty(), 1), new KeyValue(n.opacityProperty(), 0.55)),
                    new KeyFrame(Duration.millis(d + 2100), new KeyValue(n.scaleXProperty(), 1.9, edu.linkup.utils.Motion.EASE_OUT),
                            new KeyValue(n.scaleYProperty(), 1.9, edu.linkup.utils.Motion.EASE_OUT), new KeyValue(n.opacityProperty(), 0, edu.linkup.utils.Motion.EASE_OUT)));
        }
        pulseAnim.setCycleCount(Animation.INDEFINITE);
        pulseAnim.play();
    }

    private void startTicker() {
        if (ticker != null) return;
        ticker = new AnimationTimer() {
            private long lastText;
            @Override
            public void handle(long now) {
                CallManager.Phase ph = cm.phase.get();
                // кільце «говорить»
                if (speakRing != null) {
                    double lvl = ph == CallManager.Phase.ACTIVE ? cm.remoteLevel() : 0;
                    double target = lvl > 0.22 ? lvl : 0;
                    speakRing.setOpacity(speakRing.getOpacity() * 0.8 + target * 0.2);
                    double sc = 1 + 0.12 * speakRing.getOpacity();
                    speakRing.setScaleX(sc);
                    speakRing.setScaleY(sc);
                }
                if (now - lastText > 250_000_000L) {
                    lastText = now;
                    String st = statusText();
                    if (statusLabel != null && !st.equals(statusLabel.getText())) statusLabel.setText(st);
                    if (compactStatus != null && !st.equals(compactStatus.getText())) compactStatus.setText(st);
                    if (miniStatus != null && !st.equals(miniStatus.getText())) miniStatus.setText(st);
                    // автоприховування кнопок, коли йде відео
                    boolean videoUp = remoteBox != null && remoteBox.getOpacity() > 0.5;
                    if (videoUp && ph == CallManager.Phase.ACTIVE && !minimized
                            && System.currentTimeMillis() - lastMouseMove > 3500) showControls(false);
                }
            }
        };
        ticker.start();
    }

    private String statusText() {
        CallManager.Phase ph = cm.phase.get();
        if (ph == CallManager.Phase.ACTIVE) {
            if (cm.reconnecting.get()) return CallManager.tr("call.status.reconnecting", "Відновлення зв'язку…");
            long s = Math.max(0, (System.currentTimeMillis() - cm.connectedAt.get()) / 1000);
            return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60) : String.format("%02d:%02d", s / 60, s % 60);
        }
        String key = cm.statusKey.get();
        if (key == null || key.isBlank()) return "";
        return CallManager.tr(key, fallbackFor(key));
    }

    private void showControls(boolean show) {
        if (controlsWrap == null || show == controlsShown) return;
        controlsShown = show;
        FadeTransition f = new FadeTransition(Duration.millis(show ? 160 : 400), controlsWrap);
        f.setToValue(show ? 1 : 0);
        f.play();
        screen.setCursor(show ? javafx.scene.Cursor.DEFAULT : javafx.scene.Cursor.NONE);
    }

    /** Що видно: відео співрозмовника / аватар, своє відео. */
    private void refreshMedia() {
        if (screen == null) return;
        boolean remote = cm.remoteCam.get() && cm.remoteView().hasFrameProperty().get();
        boolean local = cm.camOn.get() && cm.localView().hasFrameProperty().get();

        fadeTo(remoteBox, remote ? 1 : 0);
        fadeTo(center, remote ? 0 : 1);
        fadeTo(compact, remote ? 1 : 0);

        if (local && !localPip.isVisible()) {
            localPip.setVisible(true);
            localPip.setScaleX(0.85);
            localPip.setScaleY(0.85);
            ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, localPip);
            s.setToX(1);
            s.setToY(1);
            s.setInterpolator(SPRING);
            s.play();
            fadeTo(localPip, 1);
        } else if (!local && localPip.isVisible()) {
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, localPip);
            f.setToValue(0);
            f.setOnFinished(e -> { if (!(cm.camOn.get() && cm.localView().hasFrameProperty().get())) localPip.setVisible(false); });
            f.play();
        }
        if (!remote) showControls(true);
        refreshMini();
    }

    private void refreshControls() {
        if (micBtn != null) {
            boolean mic = cm.micOn.get();
            setIcon(micBtn, mic ? ICON_MIC : ICON_MIC_OFF);
            micBtn.getStyleClass().remove("call-btn-off");
            if (!mic) micBtn.getStyleClass().add("call-btn-off");
            boolean cam = cm.camOn.get();
            setIcon(camBtn, cam ? ICON_CAM : ICON_CAM_OFF);
            camBtn.getStyleClass().remove("call-btn-off");
            if (!cam) camBtn.getStyleClass().add("call-btn-off");
            boolean showMuted = !cm.remoteMic.get() && cm.phase.get() == CallManager.Phase.ACTIVE;
            remoteMutedChip.setVisible(showMuted);
            remoteMutedChip.setManaged(showMuted);
            boolean ringing = cm.phase.get() == CallManager.Phase.OUTGOING || cm.phase.get() == CallManager.Phase.RINGING
                    || cm.phase.get() == CallManager.Phase.CONNECTING;
            if (pulseAnim != null) {
                if (ringing && pulseAnim.getStatus() != Animation.Status.RUNNING) pulseAnim.play();
                if (!ringing && pulseAnim.getStatus() == Animation.Status.RUNNING) {
                    pulseAnim.stop();
                    for (Node n : pulse.getChildren()) n.setOpacity(0);
                }
            }
        }
        if (miniMic != null) {
            boolean mic = cm.micOn.get();
            setIcon(miniMic, mic ? ICON_MIC : ICON_MIC_OFF);
            miniMic.getStyleClass().remove("call-btn-off");
            if (!mic) miniMic.getStyleClass().add("call-btn-off");
        }
    }

    // ═════════════════════════ вибір камери ═════════════════════════

    /** Кнопка камери з маленькою «стрілкою» для вибору пристрою (якщо камер більше однієї). */
    private Node withCameraPicker(Button cam) {
        if (CallEngine.cameras().size() < 2) return cam;
        Button pick = new Button();
        pick.getStyleClass().setAll("call-cam-pick");
        pick.setGraphic(icon(ICON_CHEVRON_UP, 0.55));
        pick.setAlignment(Pos.CENTER);
        pick.setContentDisplay(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY);
        pick.setFocusTraversable(false);
        Tooltip.install(pick, new Tooltip(CallManager.tr("call.camera.choose", "Вибір камери")));
        pick.setOnAction(e -> { toggleCameraMenu(); e.consume(); });
        StackPane wrap = new StackPane(cam, pick);
        StackPane.setAlignment(pick, Pos.TOP_RIGHT);
        pick.setTranslateX(6);
        pick.setTranslateY(-4);
        wrap.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        return wrap;
    }

    private void toggleCameraMenu() {
        if (cameraMenu != null) { closeCameraMenu(); return; }
        if (screen == null) return;
        String current = cm.currentCameraId();
        java.util.List<dev.onvoid.webrtc.media.video.VideoDevice> cams = CallEngine.cameras();

        Label title = new Label(CallManager.tr("call.camera.choose", "Вибір камери"));
        title.getStyleClass().add("call-menu-title");
        VBox menu = new VBox(2, title);
        menu.getStyleClass().add("call-menu");
        menu.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        menu.setMinWidth(260);
        int i = 0;
        for (dev.onvoid.webrtc.media.video.VideoDevice d : cams) {
            boolean active = d.getDescriptor().equals(current) || (current == null && i == 0);
            i++;
            SVGPath ic = icon(ICON_CAM, 0.75);
            ic.getStyleClass().setAll("call-menu-icon");
            Label name = new Label(d.getName());
            name.getStyleClass().add("call-menu-text");
            name.setMaxWidth(280);
            Region grow = new Region();
            HBox.setHgrow(grow, Priority.ALWAYS);
            SVGPath check = icon(ICON_CHECK, 0.75);
            check.getStyleClass().setAll("call-menu-check");
            check.setVisible(active);
            HBox row = new HBox(10, new Group(ic), name, grow, new Group(check));
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("call-menu-item");
            if (active) row.getStyleClass().add("call-menu-item-active");
            row.setOnMouseClicked(e -> {
                closeCameraMenu();
                if (!active) cm.switchCamera(d);
                e.consume();
            });
            menu.getChildren().add(row);
        }

        // клік поза меню — закрити
        StackPane catcher = new StackPane(menu);
        catcher.setPickOnBounds(true);
        catcher.setOnMouseClicked(e -> { if (e.getTarget() == catcher) closeCameraMenu(); });
        StackPane.setAlignment(menu, Pos.BOTTOM_CENTER);
        StackPane.setMargin(menu, new Insets(0, 0, 136, 0));
        cameraMenu = new VBox(catcher);
        VBox.setVgrow(catcher, Priority.ALWAYS);
        screen.getChildren().add(cameraMenu);

        menu.setOpacity(0);
        menu.setTranslateY(10);
        menu.setScaleX(0.96);
        menu.setScaleY(0.96);
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, menu);
        f.setToValue(1);
        TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, menu);
        t.setToY(0);
        t.setInterpolator(SPRING);
        ScaleTransition sc = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, menu);
        sc.setToX(1);
        sc.setToY(1);
        sc.setInterpolator(SPRING);
        new ParallelTransition(f, t, sc).play();
    }

    private void closeCameraMenu() {
        VBox m = cameraMenu;
        cameraMenu = null;
        if (m == null) return;
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, m);
        f.setToValue(0);
        f.setOnFinished(e -> { if (screen != null) screen.getChildren().remove(m); });
        f.play();
    }

    // ═════════════════════════ згорнутий дзвінок ═════════════════════════

    private void minimize() {
        if (screen == null || minimized || cm.phase.get() == CallManager.Phase.ENDED) return;
        closeCameraMenu();
        minimized = true;
        buildMini();
        StackPane root = host.root();
        StackPane.setAlignment(mini, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(mini, new Insets(0, 22, 22, 0));
        root.getChildren().add(mini);
        mini.setOpacity(0);
        mini.setScaleX(0.8);
        mini.setScaleY(0.8);

        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, screen);
        f.setToValue(0);
        ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, screen);
        s.setToX(0.92);
        s.setToY(0.92);
        ParallelTransition out = new ParallelTransition(f, s);
        out.setOnFinished(e -> {
            screen.setVisible(false);
            // відео співрозмовника переїжджає в міні-картку
            if (miniVideo != null) {
                VideoView rv = cm.remoteView();
                detach(rv);
                rv.setCornerRadius(16);
                miniVideo.getChildren().add(0, rv);
            }
        });
        out.play();

        FadeTransition mf = new FadeTransition(edu.linkup.utils.Motion.T_BASE, mini);
        mf.setToValue(1);
        ScaleTransition ms = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, mini);
        ms.setToX(1);
        ms.setToY(1);
        ms.setInterpolator(SPRING);
        ParallelTransition in = new ParallelTransition(mf, ms);
        in.setDelay(Duration.millis(90));
        in.play();
    }

    private void expand() {
        if (!minimized || screen == null) return;
        minimized = false;
        VideoView rv = cm.remoteView();
        detach(rv);
        rv.setCornerRadius(0);
        remoteBox.getChildren().add(rv);

        Node m = mini;
        mini = null;
        miniVideo = null;
        miniStatus = null;
        miniMic = null;
        if (m != null) {
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, m);
            f.setToValue(0);
            f.setOnFinished(e -> host.root().getChildren().remove(m));
            f.play();
        }
        screen.setVisible(true);
        screen.toFront();
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, screen);
        f.setToValue(1);
        ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, screen);
        s.setToX(1);
        s.setToY(1);
        s.setInterpolator(SPRING);
        new ParallelTransition(f, s).play();
        screen.requestFocus();
        lastMouseMove = System.currentTimeMillis();
        showControls(true);
        refreshMedia();
    }

    private void buildMini() {
        CallManager.Peer p = cm.peer();
        String name = displayName(p);
        mini = new VBox(8);
        mini.getStyleClass().add("call-mini");
        mini.setPadding(new Insets(8, 8, 8, 10));
        mini.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        mini.setPrefWidth(280);

        miniVideo = new StackPane();
        miniVideo.setMinSize(262, 147);
        miniVideo.setPrefSize(262, 147);
        miniVideo.setMaxSize(262, 147);
        miniVideo.setVisible(false);
        miniVideo.setManaged(false);

        Squircle av = new Squircle(18);
        av.setFill(avatar != null ? avatar.getFill() : host.initials(p.userId(), name));
        Label n = new Label(name);
        n.getStyleClass().add("call-mini-name");
        n.setMaxWidth(120);
        miniStatus = new Label(statusText());
        miniStatus.getStyleClass().add("call-mini-status");
        VBox text = new VBox(1, n, miniStatus);
        text.setAlignment(Pos.CENTER_LEFT);
        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        miniMic = control(ICON_MIC, "call-btn");
        miniMic.setOnAction(e -> { cm.toggleMic(); e.consume(); });
        Button end = control(ICON_END, "call-btn", "call-btn-end");
        end.setOnAction(e -> { cm.hangup(); e.consume(); });
        HBox row = new HBox(10, av, text, grow, miniMic, end);
        row.setAlignment(Pos.CENTER_LEFT);
        mini.getChildren().addAll(miniVideo, row);

        Tooltip.install(mini, new Tooltip(CallManager.tr("call.btn.expand", "Розгорнути")));
        final double[] press = new double[4];
        mini.setOnMousePressed(e -> {
            press[0] = e.getSceneX(); press[1] = e.getSceneY();
            press[2] = mini.getTranslateX(); press[3] = mini.getTranslateY();
        });
        mini.setOnMouseDragged(e -> {
            Pane root = host.root();
            double nx = press[2] + e.getSceneX() - press[0];
            double ny = press[3] + e.getSceneY() - press[1];
            double maxX = 0, minX = -(root.getWidth() - mini.getWidth() - 44);
            double maxY = 0, minY = -(root.getHeight() - mini.getHeight() - 44);
            mini.setTranslateX(Math.max(minX, Math.min(maxX, nx)));
            mini.setTranslateY(Math.max(minY, Math.min(maxY, ny)));
        });
        mini.setOnMouseClicked(e -> {
            boolean dragged = Math.abs(e.getSceneX() - press[0]) > 4 || Math.abs(e.getSceneY() - press[1]) > 4;
            if (!dragged && e.getButton() == javafx.scene.input.MouseButton.PRIMARY) expand();
        });
        refreshControls();
        refreshMini();
    }

    private void refreshMini() {
        if (miniVideo == null) return;
        boolean remote = cm.remoteCam.get() && cm.remoteView().hasFrameProperty().get();
        miniVideo.setVisible(remote);
        miniVideo.setManaged(remote);
    }

    // ═════════════════════════ вхідний ═════════════════════════

    private Node buildIncomingCard(boolean external) {
        CallManager.Peer p = cm.peer();
        String name = displayName(p);
        boolean isVideo = cm.video.get();

        Squircle av = new Squircle(26);
        av.setFill(host.initials(p.userId() != null ? p.userId() : name, name));
        loadImage(p.avatarUrl(), img -> av.setFill(new ImagePattern(img)));
        Group rings = new Group();
        for (int i = 0; i < 2; i++) {
            Squircle c = new Squircle(26);
            c.getStyleClass().add("call-ring");
            c.setOpacity(0);
            rings.getChildren().add(c);
        }
        StackPane avStack = new StackPane(rings, av);
        avStack.setMinSize(60, 60);
        avStack.setMaxSize(60, 60);
        incomingPulse = new Timeline();
        int i = 0;
        for (Node c : rings.getChildren()) {
            double d = i++ * 600;
            incomingPulse.getKeyFrames().addAll(
                    new KeyFrame(Duration.millis(d), new KeyValue(c.scaleXProperty(), 1), new KeyValue(c.scaleYProperty(), 1), new KeyValue(c.opacityProperty(), 0.9)),
                    new KeyFrame(Duration.millis(d + 1200), new KeyValue(c.scaleXProperty(), 1.45, edu.linkup.utils.Motion.EASE_OUT),
                            new KeyValue(c.scaleYProperty(), 1.45, edu.linkup.utils.Motion.EASE_OUT), new KeyValue(c.opacityProperty(), 0, edu.linkup.utils.Motion.EASE_OUT)));
        }
        incomingPulse.setCycleCount(Animation.INDEFINITE);
        incomingPulse.play();

        Label n = new Label(name);
        n.getStyleClass().add("call-incoming-name");
        n.setMaxWidth(170);
        Label sub = new Label(CallManager.tr(isVideo ? "call.status.incoming_video" : "call.status.incoming",
                isVideo ? "Вхідний відеодзвінок" : "Вхідний дзвінок"));
        sub.getStyleClass().add("call-incoming-sub");
        VBox text = new VBox(2, n, sub);
        text.setAlignment(Pos.CENTER_LEFT);
        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);

        Button decline = control(ICON_END, "call-btn", "call-btn-end");
        Tooltip.install(decline, new Tooltip(CallManager.tr("call.btn.decline", "Відхилити")));
        decline.setOnAction(e -> cm.decline());
        HBox buttons = new HBox(8, decline);
        if (isVideo && CallEngine.hasCamera()) {
            Button withVideo = control(ICON_CAM, "call-btn", "call-btn-accept");
            Tooltip.install(withVideo, new Tooltip(CallManager.tr("call.btn.accept_video", "Прийняти з відео")));
            withVideo.setOnAction(e -> acceptFromCard(true));
            buttons.getChildren().add(withVideo);
        }
        Button accept = control(ICON_PHONE, "call-btn", "call-btn-accept");
        Tooltip.install(accept, new Tooltip(CallManager.tr("call.btn.accept", "Прийняти")));
        accept.setOnAction(e -> acceptFromCard(false));
        buttons.getChildren().add(accept);
        buttons.setAlignment(Pos.CENTER_RIGHT);

        // «трясемо» зелену кнопку, як справжню слухавку
        Timeline wiggle = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(accept.rotateProperty(), 0)),
                new KeyFrame(Duration.millis(90), new KeyValue(accept.rotateProperty(), -14)),
                new KeyFrame(Duration.millis(180), new KeyValue(accept.rotateProperty(), 12)),
                new KeyFrame(Duration.millis(270), new KeyValue(accept.rotateProperty(), -8)),
                new KeyFrame(Duration.millis(360), new KeyValue(accept.rotateProperty(), 0)),
                new KeyFrame(Duration.millis(1500), new KeyValue(accept.rotateProperty(), 0)));
        wiggle.setCycleCount(Animation.INDEFINITE);
        wiggle.play();
        accept.sceneProperty().addListener((o, a, sc) -> { if (sc == null) wiggle.stop(); });

        HBox row = new HBox(12, avStack, text, grow, buttons);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(12, 14, 12, 14));

        StackPane card = new StackPane();
        card.getStyleClass().add("call-incoming");
        if (external) {
            card.getStyleClass().add("call-incoming-solid");
        } else {
            Node glass = host.glass(24);
            if (glass != null) {
                card.getChildren().add(glass);
                card.getStyleClass().add("settings-panel");
            } else {
                card.getStyleClass().add("call-incoming-solid");
            }
        }
        card.getChildren().add(row);
        card.setPrefWidth(410);
        card.setMaxSize(410, Region.USE_PREF_SIZE);
        return card;
    }

    private void acceptFromCard(boolean withVideo) {
        Stage st = host.stage();
        if (st != null) {
            Runnable open = edu.linkup.utils.Tray.opener();   // вікно могло бути сховане у трей
            if (open != null) open.run();
            if (st.isIconified()) st.setIconified(false);
            st.toFront();
            st.requestFocus();
        }
        cm.accept(withVideo);
    }

    // ═════════════════════════ допоміжне ═════════════════════════

    private void teardown() {
        if (ticker != null) { ticker.stop(); ticker = null; }
        if (pulseAnim != null) { pulseAnim.stop(); pulseAnim = null; }
        detach(cm.remoteView());
        detach(cm.localView());
        if (screen != null) host.root().getChildren().remove(screen);
        if (mini != null) host.root().getChildren().remove(mini);
        screen = null;
        mini = null;
        miniVideo = null;
        miniStatus = null;
        miniMic = null;
        micBtn = camBtn = endBtn = null;
        minimized = false;
        controlsShown = true;
        cm.reset();
    }

    private static void detach(Node n) {
        if (n.getParent() instanceof Pane p) p.getChildren().remove(n);
    }

    private static void fadeTo(Node n, double v) {
        if (n == null || Math.abs(n.getOpacity() - v) < 0.01) return;
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, n);
        f.setToValue(v);
        f.play();
    }

    private static String displayName(CallManager.Peer p) {
        if (p == null) return "";
        if (p.name() != null && !p.name().isBlank()) return p.name();
        if (p.email() != null && p.email().contains("@")) return p.email().split("@")[0];
        return CallManager.tr("common.user", "Користувач");
    }

    private static void loadImage(String url, java.util.function.Consumer<Image> onLoaded) {
        if (url == null || url.isBlank()) return;
        Image img = new Image(url, 256, 256, true, true, true);
        Runnable done = () -> { if (!img.isError()) onLoaded.accept(img); };
        if (img.getProgress() >= 1) done.run();
        else img.progressProperty().addListener((o, a, b) -> {
            if (b.doubleValue() >= 1) javafx.application.Platform.runLater(done);
        });
    }

    public static SVGPath icon(String path, double scale) {
        SVGPath s = new SVGPath();
        s.setContent(path);
        s.getStyleClass().add("call-icon");
        s.setScaleX(scale);
        s.setScaleY(scale);
        return s;
    }

    private static void setIcon(Button b, String path) {
        if (b.getGraphic() instanceof SVGPath s && !path.equals(s.getContent())) s.setContent(path);
    }

    private static Button control(String iconPath, String... classes) {
        Button b = new Button();
        b.getStyleClass().setAll(classes);
        b.setGraphic(icon(iconPath, 1.0));
        b.setAlignment(Pos.CENTER);
        b.setContentDisplay(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY);
        b.setFocusTraversable(false);
        b.setOnMousePressed(e -> {
            ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_PRESS, b);
            s.setToX(0.9);
            s.setToY(0.9);
            edu.linkup.utils.Motion.playExclusive(s);
        });
        b.setOnMouseReleased(e -> {
            ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, b);
            s.setToX(1);
            s.setToY(1);
            s.setInterpolator(SPRING);
            edu.linkup.utils.Motion.playExclusive(s);
        });
        return b;
    }

    private static VBox captioned(Node b, String caption) {
        Label l = new Label(caption);
        l.getStyleClass().add("call-btn-caption");
        VBox v = new VBox(6, b, l);
        v.setAlignment(Pos.CENTER);
        return v;
    }

    private static Button round(String iconPath, String tip) {
        Button b = new Button();
        b.getStyleClass().setAll("call-round");
        b.setGraphic(icon(iconPath, 0.9));
        b.setAlignment(Pos.CENTER);
        b.setContentDisplay(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY);
        b.setFocusTraversable(false);
        Tooltip.install(b, new Tooltip(tip));
        return b;
    }

    private static HBox chip(String iconPath, String text, boolean warn) {
        SVGPath ic = icon(iconPath, 0.6);
        ic.getStyleClass().setAll("call-chip-icon");
        Group g = new Group(ic);
        Label l = new Label(text);
        HBox h = new HBox(4, g, l);
        h.setAlignment(Pos.CENTER_LEFT);
        h.getStyleClass().add("call-chip");
        if (warn) h.getStyleClass().add("call-chip-warn");
        h.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        return h;
    }

    private static void makeDraggable(Region node, Region bounds) {
        final double[] d = new double[4];
        node.setOnMousePressed(e -> {
            d[0] = e.getSceneX(); d[1] = e.getSceneY();
            d[2] = node.getTranslateX(); d[3] = node.getTranslateY();
            e.consume();
        });
        node.setOnMouseDragged(e -> {
            double nx = d[2] + e.getSceneX() - d[0];
            double ny = d[3] + e.getSceneY() - d[1];
            // вузол прив'язаний до правого верхнього кута (відступ 18 / 70)
            double minX = -(bounds.getWidth() - node.getWidth() - 36), maxX = 0;
            double minY = -52, maxY = bounds.getHeight() - node.getHeight() - 70 - 120;
            node.setTranslateX(Math.max(minX, Math.min(maxX, nx)));
            node.setTranslateY(Math.max(minY, Math.min(maxY, ny)));
            e.consume();
        });
    }

    private static String fallbackFor(String key) {
        return switch (key) {
            case "call.status.connecting" -> "З'єднання…";
            case "call.status.ringing" -> "Дзвінок…";
            case "call.status.incoming" -> "Вхідний дзвінок";
            case "call.status.incoming_video" -> "Вхідний відеодзвінок";
            case "call.status.busy" -> "Лінія зайнята";
            case "call.end.ended" -> "Дзвінок завершено";
            case "call.end.canceled" -> "Дзвінок скасовано";
            case "call.end.declined" -> "Дзвінок відхилено";
            case "call.end.no_answer" -> "Немає відповіді";
            case "call.end.busy" -> "Абонент зайнятий";
            case "call.end.missed" -> "Дзвінок пропущено";
            case "call.end.lost" -> "З'єднання втрачено";
            case "call.err.blocked" -> "Неможливо зателефонувати цьому користувачу";
            case "call.err.failed" -> "Не вдалося встановити з'єднання";
            default -> "";
        };
    }
}
