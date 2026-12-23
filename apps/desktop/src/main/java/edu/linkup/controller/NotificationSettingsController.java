package edu.linkup.controller;

import edu.linkup.utils.GlassModal;
import edu.linkup.utils.GlassPane;
import edu.linkup.utils.LanguageManager;
import edu.linkup.utils.SessionManager;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.*;
import javafx.scene.media.AudioClip;
import javafx.util.Duration;

import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static edu.linkup.utils.GlassModal.tr;

/**
 * Сповіщення: на ПК, на пошту, звук і вибір мелодії. Скляна картка, як у безпеці;
 * кожна зміна зберігається одразу (без кнопки «Зберегти»).
 */
public class NotificationSettingsController {

    private static final String IC_DESKTOP = "M21.75 15.75L21 15.75L21 6.75A2.25 2.25 0 0 0 18.75 4.5L5.25 4.5A2.25 2.25 0 0 0 3 6.75L3 15.75L2.25 15.75A0.75 0.75 0 0 0 1.5 16.5L1.5 18A2.25 2.25 0 0 0 3.75 20.25L20.25 20.25A2.25 2.25 0 0 0 22.5 18L22.5 16.5A0.75 0.75 0 0 0 21.75 15.75ZM4.5 6.75A0.75 0.75 0 0 1 5.25 6L18.75 6A0.75 0.75 0 0 1 19.5 6.75L19.5 15.75L4.5 15.75ZM21 18A0.75 0.75 0 0 1 20.25 18.75L3.75 18.75A0.75 0.75 0 0 1 3 18L3 17.25L21 17.25ZM14.25 8.25A0.75 0.75 0 0 1 13.5 9L10.5 9A0.75 0.75 0 0 1 10.5 7.5L13.5 7.5A0.75 0.75 0 0 1 14.25 8.25Z";
    private static final String IC_MAIL = "M21 4.5L3 4.5A0.75 0.75 0 0 0 2.25 5.25L2.25 18A1.5 1.5 0 0 0 3.75 19.5L20.25 19.5A1.5 1.5 0 0 0 21.75 18L21.75 5.25A0.75 0.75 0 0 0 21 4.5ZM19.07 6L12 12.48L4.93 6ZM20.25 18L3.75 18L3.75 6.96L11.49 14.05A0.75 0.75 0 0 0 12.51 14.05L20.25 6.96L20.25 18Z";
    private static final String IC_SOUND = "M14.58 2.33A0.75 0.75 0 0 0 13.79 2.41L7.24 7.5L3 7.5A1.5 1.5 0 0 0 1.5 9L1.5 15A1.5 1.5 0 0 0 3 16.5L7.24 16.5L13.79 21.59A0.75 0.75 0 0 0 15 21L15 3A0.75 0.75 0 0 0 14.58 2.33ZM3 9L6.75 9L6.75 15L3 15ZM13.5 19.47L8.25 15.38L8.25 8.62L13.5 4.53ZM18.56 9.52A3.75 3.75 0 0 1 18.56 14.48A0.75 0.75 0 0 1 17.44 13.49A2.25 2.25 0 0 0 17.44 10.51A0.75 0.75 0 0 1 18.56 9.52ZM23.25 12A7.49 7.49 0 0 1 21.34 17A0.75 0.75 0 0 1 20.22 16A6 6 0 0 0 20.22 8A0.75 0.75 0 1 1 21.34 7A7.48 7.48 0 0 1 23.25 12Z";
    private static final String IC_NOTE = "M19.96 1.66A0.75 0.75 0 0 0 19.32 1.52L7.32 4.52A0.75 0.75 0 0 0 6.75 5.25L6.75 15.57A3.38 3.38 0 1 0 8.25 18.38L8.25 10.34L18.75 7.71L18.75 12.57A3.38 3.38 0 1 0 20.25 15.38L20.25 2.25A0.75 0.75 0 0 0 19.96 1.66ZM4.88 20.25A1.88 1.88 0 1 1 6.75 18.38A1.88 1.88 0 0 1 4.88 20.25ZM8.25 8.79L8.25 5.84L18.75 3.21L18.75 6.16ZM16.88 17.25A1.88 1.88 0 1 1 18.75 15.38A1.88 1.88 0 0 1 16.88 17.25Z";
    private static final String IC_TRAY = "M5.25 3A2.25 2.25 0 0 0 3 5.25L3 18.75A2.25 2.25 0 0 0 5.25 21L18.75 21A2.25 2.25 0 0 0 21 18.75L21 5.25A2.25 2.25 0 0 0 18.75 3ZM5.25 4.5L18.75 4.5A0.75 0.75 0 0 1 19.5 5.25L19.5 13.5L16.5 13.5A1.5 1.5 0 0 0 15 15A3 3 0 0 1 9 15A1.5 1.5 0 0 0 7.5 13.5L4.5 13.5L4.5 5.25A0.75 0.75 0 0 1 5.25 4.5ZM4.5 15L7.5 15A4.5 4.5 0 0 0 16.5 15L19.5 15L19.5 18.75A0.75 0.75 0 0 1 18.75 19.5L5.25 19.5A0.75 0.75 0 0 1 4.5 18.75Z";
    private static final String DEFAULT_SOUND = "LinkUp Sound 1";
    private static final int SOUND_COUNT = 9;

    @FXML private StackPane rootPane;
    @FXML private StackPane card;
    @FXML private GlassPane glass;
    @FXML private VBox pageList;
    @FXML private Label lblTitle, lblSubtitle, flashLabel;

    private boolean isDesktopEnabled;
    private boolean isEmailEnabled;
    private boolean isSoundEnabled;
    private String selectedSoundName;

    private Runnable onCloseAction;
    private boolean closing;
    private final Runnable langListener = this::rebuild;

    private VBox soundGridBox;
    private final List<Label> soundChips = new ArrayList<>();
    private AudioClip currentClip;
    private SequentialTransition flashAnim;

    public void setup(Runnable onClose) {
        this.onCloseAction = onClose;

        rootPane.setOnMouseClicked(e -> { if (e.getTarget() == rootPane) onClose(); });
        rootPane.setOnKeyPressed(e -> { if (e.getCode() == KeyCode.ESCAPE) onClose(); });
        Platform.runLater(rootPane::requestFocus);

        SessionManager.SessionData data = SessionManager.loadSession();
        if (data != null) {
            isDesktopEnabled = data.notificationsEnabled;
            isSoundEnabled = data.soundEnabled;
            isEmailEnabled = data.emailNotificationsEnabled;
            selectedSoundName = data.selectedSound;
        } else {
            isDesktopEnabled = true;
            isSoundEnabled = true;
            isEmailEnabled = false;
        }
        if (selectedSoundName == null || !selectedSoundName.matches("LinkUp Sound [1-9]")) selectedSoundName = DEFAULT_SOUND;

        rebuild();
        LanguageManager.getInstance().addLanguageChangeListener(langListener);

        GlassModal.playEntry(card);
        GlassModal.cascade(pageList.getChildren(), 120);
    }

    // ───────────────────────── побудова ─────────────────────────

    private void rebuild() {
        lblTitle.setText(GlassModal.sentence(tr("notifications.title", "Сповіщення")));
        lblSubtitle.setText(tr("notifications.subtitle", "Як LinkUp повідомляє про нове"));

        pageList.getChildren().clear();
        soundChips.clear();

        // Куди надсилати
        VBox channels = box();
        channels.getChildren().addAll(
                switchRow(IC_DESKTOP, "sec-chip-violet",
                        tr("notifications.desktop_title", "Сповіщення на ПК"),
                        tr("notifications.desktop_desc", "Спливаючі повідомлення на робочому столі"),
                        isDesktopEnabled, v -> { isDesktopEnabled = v; save(); }),
                switchRow(IC_MAIL, "sec-chip-blue",
                        tr("notifications.email_title", "Сповіщення на пошту"),
                        tr("notifications.email_desc", "Листи про пропущені події"),
                        isEmailEnabled, v -> { isEmailEnabled = v; save(); }));
        if (edu.linkup.utils.Tray.supported()) channels.getChildren().add(
                switchRow(IC_TRAY, "sec-chip-violet",
                        tr("tray.setting", "Працювати у фоні"),
                        tr("tray.setting_desc", "Хрестик ховає LinkUp у трей, а не закриває"),
                        edu.linkup.utils.Tray.enabled(), edu.linkup.utils.Tray::setEnabled));

        // Звук
        VBox sound = box();
        sound.getChildren().add(switchRow(IC_SOUND, "sec-chip-orange",
                tr("notifications.sound_title", "Звук сповіщень"),
                tr("notifications.sound_desc", "Програвати звук при нових повідомленнях"),
                isSoundEnabled, v -> {
                    isSoundEnabled = v;
                    setSoundGridEnabled(v, true);
                    save();
                }));

        GridPane grid = new GridPane();
        grid.setHgap(6);
        grid.setVgap(6);
        for (int c = 0; c < 3; c++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(100.0 / 3);
            grid.getColumnConstraints().add(cc);
        }
        String word = tr("notifications.sound_n", "Звук");
        for (int i = 1; i <= SOUND_COUNT; i++) {
            String name = "LinkUp Sound " + i;
            Label chip = new Label(word + " " + i, GlassModal.icon(IC_NOTE, "gs-sound-icon", 0.55));
            chip.getStyleClass().add("gs-sound-chip");
            chip.setGraphicTextGap(2);
            chip.setMaxWidth(Double.MAX_VALUE);
            chip.setAlignment(Pos.CENTER);
            chip.setUserData(name);
            if (name.equals(selectedSoundName)) chip.getStyleClass().add("gs-selected");
            chip.setOnMouseClicked(e -> {
                if (!isSoundEnabled) return;
                GlassModal.press(chip);
                selectSound(name);
            });
            soundChips.add(chip);
            grid.add(chip, (i - 1) % 3, (i - 1) / 3);
        }
        Label hint = new Label(tr("notifications.select_sound", "Оберіть мелодію — вона одразу прозвучить"));
        hint.getStyleClass().add("sec-row-sub");
        soundGridBox = new VBox(8, hint, grid);
        soundGridBox.setPadding(new javafx.geometry.Insets(4, 10, 10, 10));
        sound.getChildren().add(soundGridBox);
        setSoundGridEnabled(isSoundEnabled, false);

        pageList.getChildren().addAll(
                caption(tr("notifications.section_channels", "Куди надсилати"), false), channels,
                caption(tr("notifications.section_sound", "Звук"), true), sound);
    }

    private static VBox box() {
        VBox b = new VBox(2);
        b.getStyleClass().add("sec-card-box");
        return b;
    }

    private static Label caption(String text, boolean gap) {
        Label l = new Label(text);
        l.getStyleClass().add("sec-caption");
        if (gap) l.setStyle("-fx-padding: 8 0 0 6;");
        return l;
    }

    private HBox switchRow(String iconPath, String chipClass, String title, String sub, boolean on, Consumer<Boolean> onChange) {
        StackPane chip = new StackPane(GlassModal.icon(iconPath, "sec-chip-icon", 0.72));
        chip.getStyleClass().addAll("sec-chip", chipClass);
        chip.setMinSize(36, 36);
        chip.setMaxSize(36, 36);

        Label t = new Label(title);
        t.getStyleClass().add("sec-row-title");
        Label s = new Label(sub);
        s.getStyleClass().add("sec-row-sub");
        s.setWrapText(true);
        VBox text = new VBox(1, t, s);
        HBox.setHgrow(text, Priority.ALWAYS);

        StackPane sw = pillSwitch(on);
        HBox row = new HBox(12, chip, text, sw);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().addAll("sec-row", "sec-row-nav");
        row.setOnMouseClicked(e -> {
            boolean v = !sw.getStyleClass().contains("gs-on");
            setSwitch(sw, v, true);
            onChange.accept(v);
        });
        return row;
    }

    /** Перемикач-«пігулка» з пружним бігунком. */
    private static StackPane pillSwitch(boolean on) {
        Region thumb = new Region();
        thumb.getStyleClass().add("gs-switch-thumb");
        StackPane sw = new StackPane(thumb);
        sw.getStyleClass().add("gs-switch");
        StackPane.setAlignment(thumb, Pos.CENTER_LEFT);
        StackPane.setMargin(thumb, new javafx.geometry.Insets(0, 0, 0, 3));
        setSwitch(sw, on, false);
        return sw;
    }

    private static void setSwitch(StackPane sw, boolean on, boolean animate) {
        Node thumb = sw.getChildren().get(0);
        sw.getStyleClass().remove("gs-on");
        if (on) sw.getStyleClass().add("gs-on");
        double x = on ? 18 : 0;
        if (!animate) { thumb.setTranslateX(x); return; }
        TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, thumb);
        t.setToX(x);
        t.setInterpolator(GlassModal.SPRING);
        ScaleTransition squash = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, thumb);
        squash.setToX(1.25);
        squash.setAutoReverse(true);
        squash.setCycleCount(2);
        new ParallelTransition(t, squash).play();
    }

    private void setSoundGridEnabled(boolean enabled, boolean animate) {
        if (soundGridBox == null) return;
        double target = enabled ? 1.0 : 0.45;
        if (animate) {
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, soundGridBox);
            f.setToValue(target);
            f.play();
        } else {
            soundGridBox.setOpacity(target);
        }
        soundGridBox.setMouseTransparent(!enabled);
    }

    // ───────────────────────── дії ─────────────────────────

    private void selectSound(String name) {
        selectedSoundName = name;
        for (Label c : soundChips) {
            c.getStyleClass().remove("gs-selected");
            if (name.equals(c.getUserData())) c.getStyleClass().add("gs-selected");
        }
        play(name);
        save();
    }

    private void play(String name) {
        try {
            int index = Integer.parseInt(name.replaceAll("\\D+", ""));
            URL res = getClass().getResource("/edu/linkup/sounds/nf_" + index + ".mp3");
            if (res == null) return;
            if (currentClip != null) currentClip.stop();
            currentClip = new AudioClip(res.toString());
            currentClip.play();
        } catch (Exception e) {
            System.err.println("[sound] " + e.getMessage());
        }
    }

    private void save() {
        SessionManager.updateSettings(isDesktopEnabled, isSoundEnabled, isEmailEnabled, selectedSoundName);
        flash(tr("notifications.saved", "Збережено"));
    }

    private void flash(String text) {
        flashLabel.setText(text);
        flashLabel.getStyleClass().remove("sec-flash-ok");
        flashLabel.getStyleClass().add("sec-flash-ok");
        flashLabel.setVisible(true);
        if (flashAnim != null) flashAnim.stop();
        flashLabel.setOpacity(0);
        flashLabel.setTranslateY(-6);
        FadeTransition in = new FadeTransition(edu.linkup.utils.Motion.T_FAST, flashLabel);
        in.setToValue(1);
        TranslateTransition up = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, flashLabel);
        up.setToY(-18);
        up.setInterpolator(GlassModal.SPRING);
        FadeTransition out = new FadeTransition(edu.linkup.utils.Motion.T_BASE, flashLabel);
        out.setToValue(0);
        flashAnim = new SequentialTransition(new ParallelTransition(in, up), new PauseTransition(Duration.millis(1100)), out);
        flashAnim.setOnFinished(e -> flashLabel.setVisible(false));
        flashAnim.play();
    }

    @FXML
    private void onClose() {
        if (closing) return;
        closing = true;
        LanguageManager.getInstance().removeLanguageChangeListener(langListener);
        GlassModal.playClose(card, rootPane, onCloseAction);
    }
}
