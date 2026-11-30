package edu.linkup.call;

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
import javafx.scene.shape.Circle;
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
    public static final String ICON_PHONE = "M6.62 10.79c1.44 2.83 3.76 5.14 6.59 6.59l2.2-2.2c.27-.27.67-.36 1.02-.24 1.12.37 2.33.57 3.57.57.55 0 1 .45 1 1V20c0 .55-.45 1-1 1-9.39 0-17-7.61-17-17 0-.55.45-1 1-1h3.5c.55 0 1 .45 1 1 0 1.25.2 2.45.57 3.57.11.35.03.74-.25 1.02l-2.2 2.2z";
    public static final String ICON_END = "M12 9c-1.6 0-3.15.25-4.6.72v3.1c0 .39-.23.74-.56.9-.98.49-1.87 1.12-2.66 1.85-.18.18-.43.28-.7.28-.28 0-.53-.11-.71-.29L.29 13.08c-.18-.17-.29-.42-.29-.7 0-.28.11-.53.29-.71C3.34 8.78 7.46 7 12 7s8.66 1.78 11.71 4.67c.18.18.29.43.29.71 0 .28-.11.53-.29.71l-2.48 2.48c-.18.18-.43.29-.71.29-.27 0-.52-.11-.7-.28-.79-.74-1.69-1.36-2.67-1.85-.33-.16-.56-.5-.56-.9v-3.1C15.15 9.25 13.6 9 12 9z";
    public static final String ICON_MIC = "M12 14c1.66 0 2.99-1.34 2.99-3L15 5c0-1.66-1.34-3-3-3S9 3.34 9 5v6c0 1.66 1.34 3 3 3zm5.3-3c0 3-2.54 5.1-5.3 5.1S6.7 14 6.7 11H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c3.28-.48 6-3.3 6-6.72h-1.7z";
    public static final String ICON_MIC_OFF = "M19 11h-1.7c0 .74-.16 1.43-.43 2.05l1.23 1.23c.56-.98.9-2.09.9-3.28zm-4.02.17c0-.06.02-.11.02-.17V5c0-1.66-1.34-3-3-3S9 3.34 9 5v.18l5.98 5.99zM4.27 3L3 4.27l6.01 6.01V11c0 1.66 1.33 3 2.99 3 .22 0 .44-.03.65-.08l1.66 1.66c-.71.33-1.5.52-2.31.52-2.76 0-5.3-2.1-5.3-5.1H5c0 3.41 2.72 6.23 6 6.72V21h2v-3.28c.91-.13 1.77-.45 2.54-.9L19.73 21 21 19.73 4.27 3z";
    public static final String ICON_CAM = "M17 10.5V7c0-.55-.45-1-1-1H4c-.55 0-1 .45-1 1v10c0 .55.45 1 1 1h12c.55 0 1-.45 1-1v-3.5l4 4v-11l-4 4z";
    public static final String ICON_CAM_OFF = "M21 6.5l-4 4V7c0-.55-.45-1-1-1H9.82L21 17.18V6.5zM3.27 2L2 3.27 4.73 6H4c-.55 0-1 .45-1 1v10c0 .55.45 1 1 1h12c.21 0 .39-.08.54-.18L19.73 21 21 19.73 3.27 2z";
    public static final String ICON_MINIMIZE = "M7.41 8.59 12 13.17l4.59-4.58L18 10l-6 6-6-6 1.41-1.41z";
    public static final String ICON_EXPAND = "M7 14H5v5h5v-2H7v-3zm-2-4h2V7h3V5H5v5zm12 7h-3v2h5v-5h-2v3zM14 5v2h3v3h2V5h-5z";
    public static final String ICON_CHEVRON_UP = "M7.41 15.41L12 10.83l4.59 4.58L18 14l-6-6-6 6z";
    public static final String ICON_CHECK = "M9 16.17L4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z";
    public static final String ICON_LOCK = "M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z";
    public static final String ICON_OUT = "M9 5v2h6.59L4 18.59 5.41 20 17 8.41V15h2V5z";
    public static final String ICON_IN = "M20 5.41L18.59 4 7 15.59V9H5v10h10v-2H8.41z";
    public static final String ICON_MISSED = "M19.59 7L12 14.59 6.41 9H11V7H3v8h2v-4.59l7 7 9-9z";

    private static final Interpolator SPRING = edu.linkup.utils.Motion.EMPHASIZED;
    private static final String CSS = CallOverlay.class.getResource("/edu/linkup/styles/call.css").toExternalForm();

    private final Host host;
    private final CallManager cm = CallManager.get();

    // сцена розмови
    private StackPane screen;
    private StackPane remoteBox, localPip;
    private ImageView bgImage;
    private Circle avatar, speakRing;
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
        avatar = new Circle(64);
        avatar.setFill(host.initials(p.userId() != null ? p.userId() : name, name));
        speakRing = new Circle(64);
        speakRing.setFill(Color.TRANSPARENT);
        speakRing.setStroke(Color.web("#3ddc84"));
        speakRing.setStrokeWidth(3);
        speakRing.setOpacity(0);
        pulse = new Group();
        for (int i = 0; i < 3; i++) {
            Circle c = new Circle(64);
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

        Circle av = new Circle(18);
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

        Circle av = new Circle(26);
        av.setFill(host.initials(p.userId() != null ? p.userId() : name, name));
        loadImage(p.avatarUrl(), img -> av.setFill(new ImagePattern(img)));
        Group rings = new Group();
        for (int i = 0; i < 2; i++) {
            Circle c = new Circle(26);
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
