package edu.linkup.controller;

import edu.linkup.utils.Squircle;
import edu.linkup.utils.LanguageManager;
import edu.linkup.utils.ThemeManager;
import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.ImagePattern;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import java.io.File;

public class CreateChannelController {

    @FXML private StackPane rootPane;
    @FXML private VBox modalContent;

    @FXML private Label lblTitle, lblSubtitle, lblNameTitle, lblDescTitle, lblError;
    @FXML private TextField txtChannelName;
    @FXML private TextArea txtChannelDesc;
    @FXML private Button btnCreate, btnCancel;

    // 🔥 Нові елементи для аватарки
    @FXML private Squircle avatarCircle;
    @FXML private Label lblAvatarIcon, lblAvatarHint;
    private File selectedAvatarFile = null;

    // 🔥 Новий інтерфейс для передачі 3-х параметрів замість BiConsumer
    public interface ChannelCreateCallback {
        void onCreate(String name, String description, File avatarFile);
    }

    private ChannelCreateCallback onCreateAction;
    private Runnable onCancelAction;

    public void setup(ChannelCreateCallback onCreate, Runnable onCancel) {
        this.onCreateAction = onCreate;
        this.onCancelAction = onCancel;

        Platform.runLater(() -> {
            Scene scene = rootPane.getScene();
            if (scene != null) {
                ThemeManager.getInstance().setScene(scene);
            }

            // 🔥 НАДІЙНЕ РІШЕННЯ: Дописуємо прозорий фон до поточних змінних теми,
            // щоб глобальні стилі програми не могли його перефарбувати
            String currentStyle = rootPane.getStyle();
            rootPane.setStyle(currentStyle + "; -fx-background-color: transparent;");

            txtChannelName.requestFocus();
        });

        lblError.setVisible(false);
        applyTranslations();
        LanguageManager.getInstance().addLanguageChangeListener(this::applyTranslations);
        playEntryAnimation();
    }

    @FXML
    private void onSelectAvatar() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(edu.linkup.utils.I18n.tr("channel.avatar.chooser", "Оберіть аватар для каналу"));
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter(edu.linkup.utils.I18n.tr("file.images", "Зображення"), "*.png", "*.jpg", "*.jpeg")
        );

        File file = chooser.showOpenDialog(rootPane.getScene().getWindow());
        if (file != null) {
            selectedAvatarFile = file;
            // Показуємо картинку в кружечку
            Image image = new Image(file.toURI().toString());
            avatarCircle.setFill(new ImagePattern(image));
            lblAvatarIcon.setVisible(false); // Ховаємо іконку фотоапарата
        }
    }

    @FXML
    private void onCreate() {
        String name = txtChannelName.getText().trim();
        String desc = txtChannelDesc.getText().trim();

        if (name.isEmpty()) {
            lblError.setText(LanguageManager.getInstance().getString("channel.error.empty_name"));
            lblError.setVisible(true);
            shakeNode(txtChannelName);
            return;
        }

        // Передаємо назву, опис ТА файл аватарки
        if (onCreateAction != null) {
            onCreateAction.onCreate(name, desc, selectedAvatarFile);
        }
        closeModal();
    }

    @FXML
    private void onCancel() {
        if (onCancelAction != null) onCancelAction.run();
        closeModal();
    }

    private void applyTranslations() {
        LanguageManager lang = LanguageManager.getInstance();
        lblTitle.setText(lang.getString("channel.create.title"));
        lblSubtitle.setText(lang.getString("channel.create.subtitle"));
        lblNameTitle.setText(lang.getString("channel.name.title"));
        txtChannelName.setPromptText(lang.getString("channel.name.prompt"));
        lblDescTitle.setText(lang.getString("channel.desc.title"));
        txtChannelDesc.setPromptText(lang.getString("channel.desc.prompt"));
        btnCreate.setText(lang.getString("channel.btn.create"));
        btnCancel.setText(lang.getString("channel.btn.cancel"));

        String hint = lang.getString("channel.avatar.hint");
        if (hint == null || hint.equals("channel.avatar.hint") || hint.isEmpty()) {
            lblAvatarHint.setText(edu.linkup.utils.I18n.tr("channel.avatar.hint", "Натисніть, щоб обрати фото"));
        } else {
            lblAvatarHint.setText(hint);
        }
    }

    private void setupRoundedCorners() {
        if (modalContent == null) return;

        javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle();
        clip.widthProperty().bind(modalContent.widthProperty());
        clip.heightProperty().bind(modalContent.heightProperty());

        // Радіус заокруглення (в CSS у нас 20, тому розмір дуги = 40)
        clip.setArcWidth(40);
        clip.setArcHeight(40);

        modalContent.setClip(clip);
    }

    private void closeModal() {
        FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_BASE, rootPane);
        fade.setToValue(0);
        ScaleTransition scale = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, modalContent);
        scale.setToX(0.9); scale.setToY(0.9);
        ParallelTransition pt = new ParallelTransition(fade, scale);
        pt.setOnFinished(e -> {
            if (rootPane.getScene() != null && rootPane.getScene().getWindow() != null) {
                rootPane.getScene().getWindow().hide();
            }
        });
        pt.play();
    }

    private void playEntryAnimation() {
        rootPane.setOpacity(0);
        modalContent.setScaleX(0.9);
        modalContent.setScaleY(0.9);
        FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, rootPane);
        fade.setToValue(1.0);
        ScaleTransition scale = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, modalContent);
        scale.setToX(1.0); scale.setToY(1.0);
        scale.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);
        new ParallelTransition(fade, scale).play();
    }

    private void shakeNode(javafx.scene.Node node) {
        javafx.animation.TranslateTransition tt = new javafx.animation.TranslateTransition(edu.linkup.utils.Motion.T_PRESS, node);
        tt.setByX(10f);
        tt.setCycleCount(4);
        tt.setAutoReverse(true);
        tt.playFromStart();
    }
}