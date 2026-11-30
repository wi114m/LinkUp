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

    private static final String IC_DESKTOP = "M20 3H4c-1.1 0-2 .9-2 2v11c0 1.1.9 2 2 2h6v2H8v2h8v-2h-2v-2h6c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm0 13H4V5h16v11z";
    private static final String IC_MAIL = "M20 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zm0 4l-8 5-8-5V6l8 5 8-5v2z";
    private static final String IC_SOUND = "M3 9v6h4l5 5V4L7 9H3zm13.5 3c0-1.77-1.02-3.29-2.5-4.03v8.05c1.48-.73 2.5-2.25 2.5-4.02zM14 3.23v2.06c2.89.86 5 3.54 5 6.71s-2.11 5.85-5 6.71v2.06c4.01-.91 7-4.49 7-8.77s-2.99-7.86-7-8.77z";
    private static final String IC_NOTE = "M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z";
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

    public void captureGlass(Node source) {
        GlassModal.capture(glass, card, rootPane, source);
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
