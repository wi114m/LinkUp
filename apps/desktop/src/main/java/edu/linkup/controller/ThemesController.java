package edu.linkup.controller;

import edu.linkup.utils.GlassModal;
import edu.linkup.utils.GlassPane;
import edu.linkup.utils.LanguageManager;
import edu.linkup.utils.ThemeManager;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import edu.linkup.utils.GlassSlider;
import javafx.scene.effect.DropShadow;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.shape.StrokeType;
import javafx.util.Duration;

import java.io.File;

import static edu.linkup.utils.GlassModal.tr;

/**
 * Оформлення: темна/світла тема, акцентний колір, фон чату (кольори, власні шпалери, розмиття)
 * і живий перегляд. Скляна картка в стилі вікна безпеки.
 */
public class ThemesController {

    private static final String IC_CHECK = "M9 16.17L4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z";
    private static final String IC_PLUS = "M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z";

    @FXML private StackPane rootPane;
    @FXML private StackPane card;
    @FXML private GlassPane glass;
    @FXML private VBox      modalContent;
    @FXML private StackPane pageHost;
    @FXML private StackPane btnBack, btnClose;
    @FXML private SVGPath   headerIcon;

    @FXML private FlowPane colorGrid;
    @FXML private Button   btnDark, btnLight;

    @FXML private Pane  previewPane;
    @FXML private HBox  previewBox;
    @FXML private HBox  msgIncoming, typingDots, msgOutgoing;
    @FXML private VBox  previewBubble;
    @FXML private Label lblIncoming, lblOutgoing, lblPreviewStatus;

    @FXML private Label lblTitle, lblSubtitle, lblThemeMode;
    @FXML private Label lblDarkBtnText, lblLightBtnText, lblAccentColor;
    @FXML private Label lblLivePreview, lblPreviewInput, lblBlurValue;
    @FXML private Label lblBgCaption, lblCustomBgTitle, lblCustomBgSub, lblBgBlurHint;
    @FXML private HBox  btnCustomBg;

    // ── Сторінка «Фон чату» ──
    @FXML private ScrollPane panelMainSettings, panelBackgroundSettings;
    @FXML private VBox       mainList, bgList;
    @FXML private GlassSlider blurSlider;
    @FXML private FlowPane   colorBgsGrid, imageBgsGrid;
    @FXML private VBox       previewChatArea;
    @FXML private Label      lblBgBlur, lblBgColors, lblBgCustom;

    private MainController mainController;
    private Runnable       onCloseAction;
    private boolean        closing;
    private boolean        onBgPage;

    // ── Анімації прев'ю-діалогу ──
    private SequentialTransition dialogueTransition;
    private Animation            typingAnimation;
    private int                  currentDialogueIndex = 0;
    private static final int     MAX_DIALOGUE_STEPS   = 3;

    private Color currentAccentColor;
    private final GaussianBlur previewBlurEffect = new GaussianBlur(0);
    private PauseTransition recaptureDelay;
    private final Runnable langListener = this::applyTranslations;

    private String selectedBgPath;
    private static final String DEFAULT_AURORA = "DEFAULT_AURORA";

    private final String[] PREDEFINED_BGS = {
            DEFAULT_AURORA, "#18191c", "#000000", "#f1f2f6", "#2c3e50", "#1e272e"
    };

    private final String[] PALETTE = {
            // Системні кольори iOS: blue, indigo, purple, pink, red, orange, yellow, green, mint, teal, cyan, graphite
            "#007AFF", "#5856D6", "#AF52DE", "#FF2D55",
            "#FF3B30", "#FF9500", "#FFCC00", "#34C759",
            "#00C7BE", "#30B0C7", "#32ADE6", "#8E8E93"
    };

    // =========================================================================
    //  SETUP
    // =========================================================================
    public void setup(MainController main, Runnable onClose) {
        this.mainController = main;
        this.onCloseAction  = onClose;

        rootPane.setOnMouseClicked(e -> { if (e.getTarget() == rootPane) onClose(); });
        rootPane.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) { if (onBgPage) onBackToThemes(); else onClose(); }
        });

        // Заокруглення живого перегляду
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(previewBox.widthProperty());
        clip.heightProperty().bind(previewBox.heightProperty());
        clip.setArcWidth(40);
        clip.setArcHeight(40);
        previewBox.setClip(clip);

        String currentHex = ThemeManager.getInstance().getCurrentAccent();
        currentAccentColor = Color.web(currentHex != null ? currentHex : edu.linkup.utils.ThemeManager.DEFAULT_ACCENT);

        updateModeButtons(ThemeManager.getInstance().isDarkMode());
        generateColorSwatches();

        String currentBg = ThemeManager.getInstance().getCustomBackgroundPath();
        selectedBgPath = (currentBg == null) ? DEFAULT_AURORA : currentBg;
        blurSlider.setValue(ThemeManager.getInstance().getBgBlur());
        lblBlurValue.setText((int) blurSlider.getValue() + "px");
        previewBlurEffect.setRadius(blurSlider.getValue());
        updateInlinePreview(selectedBgPath);
        if (previewPane != null) previewPane.setEffect(previewBlurEffect);

        // ── Слайдер розмиття: прев'ю миттєво, фон месенджера — не частіше ніж раз на 50 мс ──
        final long[] lastUpdateTime = {0};
        blurSlider.valueProperty().addListener((obs, oldVal, newVal) -> {
            lblBlurValue.setText(newVal.intValue() + "px");
            previewBlurEffect.setRadius(newVal.doubleValue());
            long now = System.currentTimeMillis();
            if (now - lastUpdateTime[0] > 30) {
                lastUpdateTime[0] = now;
                // Під час руху — лише прев'ю на фоні месенджера (без запису налаштувань і перемальовування тем)
                if (mainController != null) mainController.previewWallpaperBlur(newVal.doubleValue());
            }
        });
        blurSlider.setOnRelease(() -> {
            ThemeManager.getInstance().setBgBlur(blurSlider.getValue());   // збереже і перемалює фон
            if (mainController != null) mainController.refreshWallpaper();
            recaptureGlass();
        });

        Platform.runLater(() -> {
            if (rootPane.getScene() != null) ThemeManager.getInstance().setScene(rootPane.getScene());
            rootPane.requestFocus();
        });

        applyTranslations();
        LanguageManager.getInstance().addLanguageChangeListener(langListener);

        GlassModal.playEntry(card);
        GlassModal.cascade(mainList.getChildren(), 120);
        PauseTransition startChat = new PauseTransition(Duration.millis(380));
        startChat.setOnFinished(e -> startConversationLoop());
        startChat.play();
    }

    /** Викликається з MainController після додавання вікна на сцену. */
    public void captureGlass(Node source) {
        GlassModal.capture(glass, card, rootPane, source);
    }

    /** Фон під карткою змінився (тема/шпалери) — оновлюємо скло з невеликою затримкою. */
    private void recaptureGlass() {
        if (recaptureDelay == null) {
            recaptureDelay = new PauseTransition(Duration.millis(90));
            recaptureDelay.setOnFinished(e -> {
                if (rootPane.getParent() != null) captureGlass(rootPane.getParent());
            });
        }
        recaptureDelay.playFromStart();
    }

    // =========================================================================
    //  ЛОКАЛІЗАЦІЯ
    // =========================================================================
    private void applyTranslations() {
        LanguageManager lang = LanguageManager.getInstance();

        lblTitle.setText(GlassModal.sentence(onBgPage ? tr("appearance.bg_title", "Фон чату") : tr("appearance.title", "Оформлення")));
        lblSubtitle.setText(onBgPage ? tr("appearance.bg_subtitle", "Шпалери та розмиття") : tr("appearance.subtitle", "Тема, кольори та фон чату"));
        lblThemeMode.setText(tr("appearance.theme_mode", "Тема"));
        lblDarkBtnText.setText(tr("appearance.btn_dark", "Темна"));
        lblLightBtnText.setText(tr("appearance.btn_light", "Світла"));
        lblAccentColor.setText(tr("appearance.accent_color", "Акцентний колір"));
        lblLivePreview.setText(tr("appearance.live_preview", "Живий перегляд"));
        lblPreviewInput.setText(tr("appearance.input_prompt", "Повідомлення…"));
        if (lblPreviewStatus != null) lblPreviewStatus.setText(tr("user_profile.status_online", "у мережі"));
        lblBgCaption.setText(tr("appearance.chat_section", "Чат"));
        lblCustomBgTitle.setText(tr("appearance.btn_custom_bg", "Фон чату"));
        lblCustomBgSub.setText(tr("appearance.bg_subtitle", "Шпалери, кольори та розмиття"));

        lblBgBlur.setText(tr("appearance.bg_blur", "Розмиття фону"));
        lblBgBlurHint.setText(tr("appearance.bg_blur_hint", "Сила розмиття"));
        lblBgColors.setText(tr("appearance.bg_colors", "Кольори"));
        lblBgCustom.setText(tr("appearance.bg_custom", "Власні шпалери"));

        int step = currentDialogueIndex + 1;
        lblIncoming.setText(lang.getString("appearance.msg_incoming_" + step));
        lblOutgoing.setText(lang.getString("appearance.msg_outgoing_" + step));
    }

    // =========================================================================
    //  ТЕМА
    // =========================================================================
    @FXML protected void setDarkMode()  { setMode(true);  }
    @FXML protected void setLightMode() { setMode(false); }

    private void setMode(boolean isDark) {
        GlassModal.press(isDark ? btnDark : btnLight);
        if (ThemeManager.getInstance().isDarkMode() == isDark) return;
        ThemeManager.getInstance().setDarkMode(isDark);
        if (rootPane.getScene() != null) ThemeManager.getInstance().setScene(rootPane.getScene());
        updateModeButtons(isDark);
        if (mainController != null) mainController.refreshBackground();
        recaptureGlass();
    }

    private void updateModeButtons(boolean isDark) {
        btnDark.getStyleClass().remove("gs-selected");
        btnLight.getStyleClass().remove("gs-selected");
        (isDark ? btnDark : btnLight).getStyleClass().add("gs-selected");
    }

    // =========================================================================
    //  АКЦЕНТНИЙ КОЛІР
    // =========================================================================
    private void generateColorSwatches() {
        colorGrid.getChildren().clear();
        String currentAccent = ThemeManager.getInstance().getCurrentAccent();
        for (String hex : PALETTE) {
            StackPane ring = new StackPane();
            ring.getStyleClass().add("gs-swatch-ring");
            ring.setUserData(hex);

            Button swatch = new Button();
            swatch.getStyleClass().add("gs-swatch");
            swatch.setStyle("-fx-background-color: " + hex + ";");
            SVGPath tick = GlassModal.icon(IC_CHECK, "gs-swatch-tick", 0.62);
            tick.setMouseTransparent(true);
            tick.setVisible(false);

            ring.getChildren().addAll(swatch, tick);
            if (currentAccent != null && currentAccent.equalsIgnoreCase(hex)) markSwatch(ring);

            swatch.setOnAction(e -> {
                GlassModal.press(ring);
                applyColorSmoothly(hex);
            });
            addHoverBounce(swatch, 1.12);
            colorGrid.getChildren().add(ring);
        }
    }

    private void markSwatch(StackPane ring) {
        for (Node n : colorGrid.getChildren()) {
            n.getStyleClass().remove("gs-selected");
            if (n instanceof StackPane sp && sp.getChildren().size() > 1) sp.getChildren().get(1).setVisible(false);
        }
        if (ring == null) return;
        ring.getStyleClass().add("gs-selected");
        ring.getChildren().get(1).setVisible(true);
    }

    private void markSwatchByHex(String hex) {
        StackPane found = null;
        for (Node n : colorGrid.getChildren()) {
            if (n.getUserData() instanceof String s && s.equalsIgnoreCase(hex)) found = (StackPane) n;
        }
        markSwatch(found);
    }

    private void applyColorSmoothly(String targetHex) {
        markSwatchByHex(targetHex);
        ThemeManager.getInstance().setAccentColor(targetHex);
        if (mainController != null) mainController.refreshBackground();

        Color from = currentAccentColor;
        Color to   = Color.web(targetHex);
        Animation anim = new Transition() {
            { setCycleDuration(Duration.millis(350)); }
            @Override protected void interpolate(double f) {
                previewBubble.setStyle("-fx-background-color: " + toHex(from.interpolate(to, f)) + ";");
            }
        };
        anim.setOnFinished(e -> {
            currentAccentColor = to;
            previewBubble.setStyle("");
        });
        anim.play();
        recaptureGlass();
    }

    // =========================================================================
    //  СИМУЛЯЦІЯ ДІАЛОГУ
    // =========================================================================
    private void startConversationLoop() { if (!closing) playNextDialogueStep(); }

    private void playNextDialogueStep() {
        msgIncoming.setOpacity(0); msgIncoming.setTranslateY(10);
        msgOutgoing.setOpacity(0); msgOutgoing.setTranslateY(10);
        typingDots.setOpacity(1);

        if (typingAnimation != null) typingAnimation.stop();
        typingAnimation = createTypingAnimation();
        typingAnimation.play();

        int step = currentDialogueIndex + 1;
        LanguageManager lang = LanguageManager.getInstance();
        lblIncoming.setText(lang.getString("appearance.msg_incoming_" + step));
        lblOutgoing.setText(lang.getString("appearance.msg_outgoing_" + step));

        PauseTransition typingPause = new PauseTransition(Duration.seconds(1.5));
        typingPause.setOnFinished(e -> {
            typingDots.setOpacity(0);
            if (typingAnimation != null) typingAnimation.stop();
        });

        ParallelTransition hideBoth = new ParallelTransition(makeFade(msgIncoming), makeFade(msgOutgoing));

        dialogueTransition = new SequentialTransition(
                typingPause, makeReveal(msgIncoming),
                new PauseTransition(Duration.seconds(1.2)),
                makeReveal(msgOutgoing),
                new PauseTransition(Duration.seconds(3.0)),
                hideBoth);
        dialogueTransition.setOnFinished(e -> {
            currentDialogueIndex = (currentDialogueIndex + 1) % MAX_DIALOGUE_STEPS;
            if (!closing) playNextDialogueStep();
        });
        dialogueTransition.play();
    }

    private ParallelTransition makeReveal(Node node) {
        FadeTransition ft = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, node);
        ft.setToValue(1);
        TranslateTransition tt = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, node);
        tt.setToY(0);
        tt.setInterpolator(GlassModal.SPRING);
        return new ParallelTransition(ft, tt);
    }

    private FadeTransition makeFade(Node node) {
        FadeTransition ft = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, node);
        ft.setToValue(0);
        return ft;
    }

    private Animation createTypingAnimation() {
        ParallelTransition pt = new ParallelTransition();
        typingDots.setCache(true);
        typingDots.setCacheHint(CacheHint.SPEED);
        int i = 0;
        for (Node dot : typingDots.getChildren()) {
            TranslateTransition jump = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, dot);
            jump.setByY(-3);
            jump.setAutoReverse(true);
            jump.setCycleCount(Animation.INDEFINITE);
            jump.setDelay(Duration.millis(i++ * 100L));
            pt.getChildren().add(jump);
        }
        return pt;
    }

    // =========================================================================
    //  НАВІГАЦІЯ ТА ЗАКРИТТЯ
    // =========================================================================
    @FXML protected void onClose() {
        if (closing) return;
        closing = true;
        if (dialogueTransition != null) dialogueTransition.stop();
        if (typingAnimation != null) typingAnimation.stop();
        LanguageManager.getInstance().removeLanguageChangeListener(langListener);
        GlassModal.playClose(card, rootPane, onCloseAction);
    }

    @FXML protected void onSelectCustomBackground() {
        if (onBgPage) return;
        renderBackgroundHistoryInline();
        switchPage(true);
    }

    @FXML protected void onBackToThemes() {
        if (!onBgPage) return;
        switchPage(false);
    }

    /** Перехід між сторінками зі зсувом, як у вікні безпеки. */
    private void switchPage(boolean toBg) {
        onBgPage = toBg;
        Node from = toBg ? panelMainSettings : panelBackgroundSettings;
        Node to   = toBg ? panelBackgroundSettings : panelMainSettings;
        double dir = toBg ? 1 : -1;

        to.setVisible(true);
        to.setManaged(true);
        to.setTranslateX(40 * dir);
        to.setOpacity(0);

        TranslateTransition outT = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, from);
        outT.setToX(-40 * dir);
        FadeTransition outF = new FadeTransition(edu.linkup.utils.Motion.T_FAST, from);
        outF.setToValue(0);
        TranslateTransition inT = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, to);
        inT.setToX(0);
        inT.setInterpolator(GlassModal.SPRING);
        FadeTransition inF = new FadeTransition(edu.linkup.utils.Motion.T_BASE, to);
        inF.setToValue(1);

        ParallelTransition p = new ParallelTransition(outT, outF, inT, inF);
        p.setOnFinished(e -> {
            from.setVisible(false);
            from.setManaged(false);
            from.setTranslateX(0);
            from.setOpacity(1);
        });
        p.play();
        GlassModal.cascade((toBg ? bgList : mainList).getChildren(), 60);

        btnBack.setVisible(toBg);
        btnBack.setManaged(toBg);
        headerIcon.setContent(toBg
                ? "M21 19V5c0-1.1-.9-2-2-2H5c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h14c1.1 0 2-.9 2-2zM8.5 13.5l2.5 3.01L14.5 12l4.5 6H5l3.5-4.5z"
                : "M12 3a9 9 0 0 0 0 18c.83 0 1.5-.67 1.5-1.5 0-.39-.15-.74-.39-1.01-.23-.26-.38-.61-.38-.99 0-.83.67-1.5 1.5-1.5H16c2.76 0 5-2.24 5-5 0-4.42-4.03-8-9-8zm-5.5 9c-.83 0-1.5-.67-1.5-1.5S5.67 9 6.5 9 8 9.67 8 10.5 7.33 12 6.5 12zm3-4C8.67 8 8 7.33 8 6.5S8.67 5 9.5 5s1.5.67 1.5 1.5S10.33 8 9.5 8zm5 0c-.83 0-1.5-.67-1.5-1.5S13.67 5 14.5 5s1.5.67 1.5 1.5S15.33 8 14.5 8zm3 4c-.83 0-1.5-.67-1.5-1.5S16.67 9 17.5 9s1.5.67 1.5 1.5-.67 1.5-1.5 1.5z");
        applyTranslations();
    }

    private void addHoverBounce(Node node, double factor) {
        if (node == null) return;
        ScaleTransition up = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, node);
        up.setToX(factor); up.setToY(factor);
        up.setInterpolator(GlassModal.SPRING);
        ScaleTransition down = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, node);
        down.setToX(1.0); down.setToY(1.0);
        down.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);
        node.setOnMouseEntered(e -> { down.stop(); edu.linkup.utils.Motion.playExclusive(up); });
        node.setOnMouseExited(e -> { up.stop(); edu.linkup.utils.Motion.playExclusive(down); });
    }

    private String toHex(Color c) {
        return String.format("#%02X%02X%02X",
                (int) Math.round(c.getRed() * 255),
                (int) Math.round(c.getGreen() * 255),
                (int) Math.round(c.getBlue() * 255));
    }

    // =========================================================================
    //  ФОН ЧАТУ: КОЛЬОРИ ТА ШПАЛЕРИ
    // =========================================================================
    private void selectBackground(String value, boolean resetBlur) {
        selectedBgPath = value;
        ThemeManager.getInstance().setCustomBackgroundPath(value.equals(DEFAULT_AURORA) ? null : value);
        if (resetBlur) {
            ThemeManager.getInstance().setBgBlur(0);
            blurSlider.setValue(0);
        }
        updateInlinePreview(value);
        renderBackgroundHistoryInline();
        if (mainController != null) mainController.refreshWallpaper();
        recaptureGlass();
    }

    private void renderBackgroundHistoryInline() {
        colorBgsGrid.getChildren().clear();
        imageBgsGrid.getChildren().clear();
        Color accent = Color.web(ThemeManager.getInstance().getCurrentAccent() != null
                ? ThemeManager.getInstance().getCurrentAccent() : ThemeManager.DEFAULT_ACCENT);
        Color idle = Color.web("#8080804d");

        for (String bgVal : PREDEFINED_BGS) {
            Circle swatch = new Circle(19);
            swatch.setStyle("-fx-cursor: hand;");
            if (bgVal.equals(DEFAULT_AURORA)) {
                swatch.setFill(new javafx.scene.paint.LinearGradient(
                        0, 0, 1, 1, true, javafx.scene.paint.CycleMethod.NO_CYCLE,
                        new javafx.scene.paint.Stop(0, Color.web("#6c5ce7")),
                        new javafx.scene.paint.Stop(1, Color.web("#00cec9"))));
            } else {
                swatch.setFill(Color.web(bgVal));
            }
            boolean selected = bgVal.equals(selectedBgPath);
            swatch.setStrokeType(StrokeType.OUTSIDE);
            swatch.setStroke(selected ? accent : idle);
            swatch.setStrokeWidth(selected ? 3 : 1);

            StackPane holder = new StackPane(swatch);
            if (selected) {
                SVGPath tick = GlassModal.icon(IC_CHECK, null, 0.7);
                tick.setFill(bgVal.equals("#f1f2f6") ? Color.web("#2d3436") : Color.WHITE);
                tick.setMouseTransparent(true);
                holder.getChildren().add(tick);
            }
            holder.setOnMouseClicked(e -> selectBackground(bgVal, true));
            addHoverBounce(holder, 1.12);
            colorBgsGrid.getChildren().add(holder);
        }

        for (String path : ThemeManager.getInstance().getRecentBackgrounds()) {
            File file = new File(path);
            if (!file.exists()) continue;

            Image img;
            try { img = new Image(file.toURI().toString(), 160, 160, true, true); }
            catch (Exception ex) { continue; }

            StackPane container = new StackPane();
            container.setPrefSize(64, 64);
            container.setMaxSize(64, 64);
            container.setStyle("-fx-cursor: hand;");

            DropShadow shadow = new DropShadow(6, 0, 3, Color.web("rgba(0,0,0,0.35)"));
            container.setEffect(shadow);

            ImageView iv = new ImageView(img);
            double w = img.getWidth(), h = img.getHeight();
            if (w > 0 && h > 0) {
                double size = Math.min(w, h);
                iv.setViewport(new javafx.geometry.Rectangle2D((w - size) / 2, (h - size) / 2, size, size));
            }
            iv.setFitWidth(64); iv.setFitHeight(64); iv.setSmooth(true);

            Rectangle imgClip = new Rectangle(64, 64);
            imgClip.setArcWidth(24); imgClip.setArcHeight(24);
            iv.setClip(imgClip);

            Rectangle border = new Rectangle(64, 64);
            border.setArcWidth(24); border.setArcHeight(24);
            border.setFill(Color.TRANSPARENT);
            border.setStrokeType(StrokeType.INSIDE);
            boolean sel = path.equals(selectedBgPath);
            border.setStroke(sel ? accent : idle);
            border.setStrokeWidth(sel ? 3 : 1);

            container.getChildren().addAll(iv, border);
            container.setOnMouseClicked(e -> {
                Image full = new Image(file.toURI().toString(), 200, 200, true, true);
                selectBackground(path, false);
                applyColorSmoothly(toHex(extractSmartColor(full)));
            });
            attachThumbnailHover(container, shadow);
            imageBgsGrid.getChildren().add(container);
        }

        StackPane uploadBtn = new StackPane(GlassModal.icon(IC_PLUS, "gs-upload-icon", 1.0));
        uploadBtn.getStyleClass().add("gs-upload-tile");
        uploadBtn.setMinSize(64, 64);
        uploadBtn.setMaxSize(64, 64);
        uploadBtn.setOnMouseClicked(e -> handleInlineUpload());
        addHoverBounce(uploadBtn, 1.06);
        imageBgsGrid.getChildren().add(uploadBtn);
    }

    /** Наведення на мініатюру: легке збільшення, після паузи — велике прев'ю поверх. */
    private void attachThumbnailHover(StackPane container, DropShadow shadow) {
        ScaleTransition expandScale = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, container);
        expandScale.setToX(2.2); expandScale.setToY(2.2);
        expandScale.setInterpolator(GlassModal.SPRING);
        Timeline expandShadow = new Timeline(new KeyFrame(Duration.millis(300),
                new KeyValue(shadow.radiusProperty(), 22, edu.linkup.utils.Motion.EASE_OUT),
                new KeyValue(shadow.offsetYProperty(), 10, edu.linkup.utils.Motion.EASE_OUT)));
        ParallelTransition expand = new ParallelTransition(expandScale, expandShadow);

        ScaleTransition contractScale = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, container);
        contractScale.setToX(1.0); contractScale.setToY(1.0);
        contractScale.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);
        Timeline contractShadow = new Timeline(new KeyFrame(Duration.millis(200),
                new KeyValue(shadow.radiusProperty(), 6, edu.linkup.utils.Motion.EASE_OUT),
                new KeyValue(shadow.offsetYProperty(), 3, edu.linkup.utils.Motion.EASE_OUT)));
        ParallelTransition contract = new ParallelTransition(contractScale, contractShadow);

        ScaleTransition subtle = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, container);
        subtle.setToX(1.08); subtle.setToY(1.08);
        subtle.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);

        PauseTransition hoverTimer = new PauseTransition(Duration.millis(800));
        hoverTimer.setOnFinished(e -> {
            container.setViewOrder(-1.0);
            expand.playFromStart();
        });
        contract.setOnFinished(e -> container.setViewOrder(0.0));

        container.setOnMouseEntered(e -> { contract.stop(); edu.linkup.utils.Motion.playExclusive(subtle); edu.linkup.utils.Motion.playExclusive(hoverTimer); });
        container.setOnMouseExited(e -> { hoverTimer.stop(); expand.stop(); subtle.stop(); edu.linkup.utils.Motion.playExclusive(contract); });
    }

    private void handleInlineUpload() {
        javafx.stage.FileChooser fc = new javafx.stage.FileChooser();
        fc.setTitle(tr("appearance.file_chooser_title", "Оберіть зображення"));
        fc.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("Images", "*.png", "*.jpg", "*.jpeg"));
        File selected = fc.showOpenDialog(rootPane.getScene().getWindow());
        if (selected == null) return;
        try {
            File dir = new File(System.getProperty("user.home") + File.separator + ".linkup");
            if (!dir.exists()) dir.mkdirs();
            String name = selected.getName();
            String ext = name.contains(".") ? name.substring(name.lastIndexOf('.')) : ".png";
            File dest = new File(dir, "chat_wallpaper_" + System.currentTimeMillis() + ext);
            java.nio.file.Files.copy(selected.toPath(), dest.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);

            ThemeManager.getInstance().addBackgroundToHistory(dest.getAbsolutePath());
            selectBackground(dest.getAbsolutePath(), false);
            Image img = new Image(dest.toURI().toString(), 200, 200, true, true);
            applyColorSmoothly(toHex(extractSmartColor(img)));
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }

    /** Середній «живий» колір зображення — для автоматичного акценту під шпалери. */
    private Color extractSmartColor(Image image) {
        if (image == null || image.isError()) return Color.web("#5865F2");
        int w = (int) image.getWidth(), h = (int) image.getHeight();
        javafx.scene.image.PixelReader pr = image.getPixelReader();
        if (pr == null || w == 0 || h == 0) return Color.web("#5865F2");
        double sr = 0, sg = 0, sb = 0; int cnt = 0;
        int sx = Math.max(1, w / 20), sy = Math.max(1, h / 20);
        for (int x = 0; x < w; x += sx)
            for (int y = 0; y < h; y += sy) {
                Color c = pr.getColor(x, y);
                if (c.getSaturation() > 0.25 && c.getBrightness() > 0.25 && c.getBrightness() < 0.85) {
                    sr += c.getRed(); sg += c.getGreen(); sb += c.getBlue(); cnt++;
                }
            }
        if (cnt == 0)
            for (int x = 0; x < w; x += sx)
                for (int y = 0; y < h; y += sy) {
                    Color c = pr.getColor(x, y);
                    sr += c.getRed(); sg += c.getGreen(); sb += c.getBlue(); cnt++;
                }
        return cnt > 0 ? Color.color(sr / cnt, sg / cnt, sb / cnt) : Color.web("#5865F2");
    }

    private void updateInlinePreview(String path) {
        if (previewPane == null) return;
        previewPane.setBackground(null);
        if (path != null && path.startsWith("#")) {
            previewPane.setStyle("-fx-background-color: " + path + ";");
        } else if (path != null && !path.equals(DEFAULT_AURORA) && new File(path).exists()) {
            previewPane.setStyle(
                    "-fx-background-image: url('" + new File(path).toURI() + "');"
                            + "-fx-background-size: cover;"
                            + "-fx-background-position: center;"
                            + "-fx-background-repeat: no-repeat;");
        } else {
            // Прев'ю = справжня «аврора» месенджера (з урахуванням теми), а не окремий градієнт
            previewPane.setStyle("");
            edu.linkup.utils.WallpaperBuilder.applyAuroraBackground(previewPane);
            previewPane.setEffect(previewBlurEffect);   // applyAuroraBackground скидає ефекти
        }
    }
}
