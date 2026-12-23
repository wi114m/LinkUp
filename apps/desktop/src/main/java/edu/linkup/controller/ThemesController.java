package edu.linkup.controller;

import edu.linkup.utils.GlassModal;
import edu.linkup.utils.GlassPane;
import edu.linkup.utils.LanguageManager;
import edu.linkup.utils.ThemeManager;
import edu.linkup.utils.ThemePack;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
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

    private static final String IC_CHECK = "M21.53 7.28L9.53 19.28A0.75 0.75 0 0 1 8.47 19.28L3.22 14.03A0.75 0.75 0 0 1 4.28 12.97L9 17.69L20.47 6.22A0.75 0.75 0 0 1 21.53 7.28Z";
    private static final String IC_PLUS = "M21 12A0.75 0.75 0 0 1 20.25 12.75L12.75 12.75L12.75 20.25A0.75 0.75 0 0 1 11.25 20.25L11.25 12.75L3.75 12.75A0.75 0.75 0 0 1 3.75 11.25L11.25 11.25L11.25 3.75A0.75 0.75 0 0 1 12.75 3.75L12.75 11.25L20.25 11.25A0.75 0.75 0 0 1 21 12Z";

    @FXML private StackPane rootPane;
    @FXML private StackPane card;
    @FXML private GlassPane glass;
    @FXML private VBox      modalContent;
    @FXML private StackPane pageHost;
    @FXML private StackPane btnBack, btnClose;
    @FXML private SVGPath   headerIcon;

    @FXML private FlowPane colorGrid;
    @FXML private Button   btnDark, btnLight, btnSystem;

    @FXML private Pane  previewPane;
    @FXML private HBox  previewBox;
    @FXML private HBox  msgIncoming, typingDots, msgOutgoing;
    @FXML private VBox  previewBubble;
    @FXML private Label lblIncoming, lblOutgoing, lblPreviewStatus;

    @FXML private Label lblTitle, lblSubtitle, lblThemeMode;
    @FXML private Label lblDarkBtnText, lblLightBtnText, lblSystemBtnText, lblAccentColor;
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
    private final Runnable langListener = this::applyTranslations;

    private String selectedBgPath;
    private static final String DEFAULT_AURORA = "DEFAULT_AURORA";

    private final String[] PREDEFINED_BGS = {
            DEFAULT_AURORA, "#18191c", "#000000", "#f1f2f6", "#2c3e50", "#1e272e"
    };

    private final String[] PALETTE = {
            // Фірмовий фіолетовий, далі системні кольори: blue, purple, pink, red, orange, yellow, green, mint, teal, cyan, graphite
            "#7A5CFF", "#007AFF", "#AF52DE", "#FF2D55",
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

        buildThemes();
        updateModeButtons();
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
        lblSystemBtnText.setText(tr("appearance.btn_system", "Системна"));
        lblAccentColor.setText(tr("appearance.accent_color", "Акцентний колір"));
        lblThemes.setText(tr("themes.title", "Теми"));
        btnImportTheme.setText(tr("themes.import", "Додати тему з файлу…"));
        fillThemes();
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
    @FXML protected void setDarkMode()   { setMode(ThemeManager.Mode.DARK); }
    @FXML protected void setLightMode()  { setMode(ThemeManager.Mode.LIGHT); }
    @FXML protected void setSystemMode() { setMode(ThemeManager.Mode.SYSTEM); }

    private void setMode(ThemeManager.Mode mode) {
        ThemeManager tm = ThemeManager.getInstance();
        GlassModal.press(modeButton(mode));
        if (tm.getMode() == mode && tm.getPack() == null) return;
        tm.setMode(mode);
        if (rootPane.getScene() != null) tm.setScene(rootPane.getScene());
        afterThemeChange();
    }

    /** Кольори змінились: оновити позначки, приклад листування і фон головного вікна. */
    private void afterThemeChange() {
        updateModeButtons();
        currentAccentColor = Color.web(ThemeManager.getInstance().getCurrentAccent());
        markSwatchByHex(ThemeManager.getInstance().getCurrentAccent());
        updateInlinePreview(selectedBgPath);
        if (mainController != null) mainController.refreshBackground();
    }

    // =========================================================================
    //  ТЕМИ З ФАЙЛІВ (.lutheme)
    // =========================================================================
    private final Label lblThemes = new Label();
    private final Button btnImportTheme = new Button();
    private final FlowPane themeGrid = new FlowPane(4, 6);

    /** Розділ стоїть одразу після вибору світлої чи темної теми. */
    private void buildThemes() {
        lblThemes.getStyleClass().add("sec-caption");
        btnImportTheme.getStyleClass().add("theme-import");
        btnImportTheme.setMaxWidth(Double.MAX_VALUE);
        btnImportTheme.setOnAction(e -> importTheme());
        VBox box = new VBox(8, themeGrid, btnImportTheme);
        box.getStyleClass().add("sec-card-box");
        mainList.getChildren().addAll(2, java.util.List.of(lblThemes, box));
    }

    private void fillThemes() {
        themeGrid.getChildren().clear();
        java.util.List<ThemePack> all = new java.util.ArrayList<>(ThemePack.builtIn());
        all.addAll(ThemePack.library());
        for (ThemePack t : all) themeGrid.getChildren().add(themeCard(t));
        markTheme();
    }

    private Button themeCard(ThemePack t) {
        edu.linkup.utils.Design.Palette p = t.palette();
        VBox thumb = new VBox(5, bar(46, 7, p.cell(), Pos.CENTER_LEFT), bar(56, 14, p.bubbleIn(), Pos.CENTER_LEFT),
                bar(44, 14, t.bubbleOut(), Pos.CENTER_RIGHT), bar(30, 7, t.accent(), Pos.CENTER_LEFT));
        thumb.setPrefSize(88, 70);
        thumb.setStyle("-fx-background-color: " + t.chatBackground() + "; -fx-background-radius: 9; -fx-padding: 8;");
        Label name = new Label(t.builtIn ? tr("theme." + t.id, t.name) : t.name);
        name.getStyleClass().add("gs-mode-label");
        name.setMaxWidth(88);
        VBox v = new VBox(8, thumb, name);
        v.setAlignment(Pos.CENTER);
        Button b = new Button();
        b.setGraphic(v);
        b.setUserData(t.id);
        b.getStyleClass().add("gs-mode-card");
        b.setAccessibleText(name.getText());
        b.setOnAction(e -> {
            GlassModal.press(b);
            ThemePack now = ThemeManager.getInstance().getPack();
            // Повторний клік по вибраній темі повертає звичайні кольори
            selectTheme(now != null && now.id.equals(t.id) ? null : t);
        });
        if (!t.builtIn) {
            MenuItem delete = new MenuItem(tr("themes.delete", "Видалити тему"));
            delete.setOnAction(e -> deleteTheme(t));
            ContextMenu menu = new ContextMenu(delete);
            menu.getStyleClass().add("context-menu");
            b.setContextMenu(menu);
        }
        return b;
    }

    private static HBox bar(double w, double h, String color, Pos side) {
        Region r = new Region();
        r.setPrefSize(w, h);
        r.setMaxSize(w, h);
        r.setStyle("-fx-background-color: " + color + "; -fx-background-radius: 5;");
        HBox box = new HBox(r);
        box.setAlignment(side);
        return box;
    }

    private void selectTheme(ThemePack t) {
        ThemeManager tm = ThemeManager.getInstance();
        tm.setPack(t);
        if (rootPane.getScene() != null) tm.setScene(rootPane.getScene());
        afterThemeChange();
    }

    private void markTheme() {
        ThemePack now = ThemeManager.getInstance().getPack();
        for (Node n : themeGrid.getChildren()) {
            n.getStyleClass().remove("gs-selected");
            if (now != null && now.id.equals(n.getUserData())) n.getStyleClass().add("gs-selected");
        }
    }

    private void importTheme() {
        javafx.stage.FileChooser fc = new javafx.stage.FileChooser();
        fc.setTitle(tr("themes.import", "Додати тему з файлу…"));
        fc.getExtensionFilters().add(new javafx.stage.FileChooser.ExtensionFilter("LinkUp", "*.lutheme", "*.json"));
        File f = fc.showOpenDialog(rootPane.getScene().getWindow());
        if (f == null) return;
        try {
            ThemePack t = ThemePack.importFile(f.toPath());
            fillThemes();
            selectTheme(t);
        } catch (Exception e) {
            System.err.println("[theme] " + e.getMessage());
            btnImportTheme.setText(tr("themes.bad_file", "Це не файл теми LinkUp"));
            PauseTransition back = new PauseTransition(Duration.seconds(3));
            back.setOnFinished(ev -> btnImportTheme.setText(tr("themes.import", "Додати тему з файлу…")));
            back.play();
        }
    }

    private void deleteTheme(ThemePack t) {
        ThemePack now = ThemeManager.getInstance().getPack();
        if (now != null && now.id.equals(t.id)) selectTheme(null);
        try { t.delete(); } catch (java.io.IOException e) { System.err.println("[theme] " + e.getMessage()); }
        fillThemes();
    }

    private Button modeButton(ThemeManager.Mode mode) {
        return switch (mode) { case DARK -> btnDark; case LIGHT -> btnLight; case SYSTEM -> btnSystem; };
    }

    private void updateModeButtons() {
        for (Button b : new Button[]{btnDark, btnLight, btnSystem}) b.getStyleClass().remove("gs-selected");
        if (ThemeManager.getInstance().getPack() == null) modeButton(ThemeManager.getInstance().getMode()).getStyleClass().add("gs-selected");
        markTheme();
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
        updateModeButtons();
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
                ? "M20.25 3.75L3.75 3.75A1.5 1.5 0 0 0 2.25 5.25L2.25 18.75A1.5 1.5 0 0 0 3.75 20.25L20.25 20.25A1.5 1.5 0 0 0 21.75 18.75L21.75 5.25A1.5 1.5 0 0 0 20.25 3.75ZM20.25 5.25L20.25 14.88L17.81 12.44A1.5 1.5 0 0 0 15.68 12.44L13.81 14.31L9.68 10.19A1.5 1.5 0 0 0 7.56 10.19L3.75 14L3.75 5.25ZM3.75 16.12L8.62 11.25L16.12 18.75L3.75 18.75ZM20.25 18.75L18.25 18.75L14.87 15.38L16.75 13.5L20.25 17L20.25 18.75ZM13.5 9.38A1.12 1.12 0 1 1 14.62 10.5A1.12 1.12 0 0 1 13.5 9.38Z"
                : "M18.82 5.05A9.68 9.68 0 0 0 12 2.25L11.9 2.25A9.75 9.75 0 0 0 2.25 12C2.25 16.03 4.74 19.41 8.75 20.83A3 3 0 0 0 12.75 18A1.5 1.5 0 0 1 14.25 16.5L18.58 16.5A2.98 2.98 0 0 0 21.51 14.17A9.79 9.79 0 0 0 21.75 11.92A9.68 9.68 0 0 0 18.82 5.05ZM20.04 13.84A1.49 1.49 0 0 1 18.58 15L14.25 15A3 3 0 0 0 11.25 18A1.5 1.5 0 0 1 9.25 19.41C5.86 18.22 3.75 15.38 3.75 12A8.25 8.25 0 0 1 11.91 3.75L12 3.75A8.28 8.28 0 0 1 20.25 11.93A8.33 8.33 0 0 1 20.04 13.84ZM13.12 7.12A1.12 1.12 0 1 1 12 6A1.12 1.12 0 0 1 13.12 7.12ZM9 9.38A1.12 1.12 0 1 1 7.88 8.25A1.12 1.12 0 0 1 9 9.38ZM9 14.62A1.12 1.12 0 1 1 7.88 13.5A1.12 1.12 0 0 1 9 14.62ZM17.25 9.38A1.12 1.12 0 1 1 16.12 8.25A1.12 1.12 0 0 1 17.25 9.38Z");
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
                        new javafx.scene.paint.Stop(0, Color.web(edu.linkup.utils.Design.ACCENT)),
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
