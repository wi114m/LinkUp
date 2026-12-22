package edu.linkup.controller;

import edu.linkup.utils.Squircle;
import edu.linkup.model.User;
import edu.linkup.utils.LanguageManager;
import edu.linkup.utils.ThemeManager;
import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.ImagePattern;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

import java.util.function.Consumer;

public class UserProfileController {

    @FXML private StackPane rootPane;
    @FXML private VBox profileCard;

    @FXML private Rectangle bannerRect;
    @FXML private ImageView avatarView;
    @FXML private Circle statusDot;
    @FXML private Squircle defaultAvatarCircle;

    @FXML private Label nameLabel;
    @FXML private Label tagLabel;

    @FXML private Label lblInfoTitle;
    @FXML private Label statusTextLabel;
    @FXML private Label lblStatusDesc;
    @FXML private Label emailDetailLabel;
    @FXML private Label lblEmailDesc;

    // 🔥 Нові елементи кнопок дій
    @FXML private Button btnSendMessage;
    @FXML private Button btnReportUser;
    @FXML private Button btnBlockUser;
    @FXML private Label lblActionMessage;
    @FXML private Label lblActionReport;
    @FXML private Label lblActionBlock;

    private Runnable closeCallback;
    private boolean isUserOnline;
    private User targetUser;
    private MainController mainController;

    // ─── скелети на час завантаження ───
    private boolean loading = false;
    private final java.util.List<javafx.scene.Node> skeletons = new java.util.ArrayList<>();
    private javafx.scene.Node avatarSkel, bannerSkel;

    private void fadeRemove(javafx.scene.Node n) {
        if (n == null) return;
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, n);
        f.setToValue(0);
        f.setOnFinished(e -> { if (n.getParent() instanceof javafx.scene.layout.Pane p) p.getChildren().remove(n); });
        f.play();
    }
    private final javafx.scene.control.Label[] skelLabels = new javafx.scene.control.Label[4];

    /** Вікно відкривається одразу, а поки дані вантажаться — замість тексту «скелети». */
    public void showLoading(Runnable onClose) {
        this.closeCallback = onClose;
        this.loading = true;
        boolean isDark = ThemeManager.getInstance().isDarkMode();
        if (!rootPane.getStyleClass().contains(isDark ? "dark-theme" : "light-theme"))
            rootPane.getStyleClass().add(isDark ? "dark-theme" : "light-theme");
        rootPane.setOnMouseClicked(e -> { if (e.getTarget() == rootPane) closeProfile(); });

        Label[] ls = {nameLabel, tagLabel, statusTextLabel, emailDetailLabel};
        double[][] sz = {{170, 22}, {64, 18}, {90, 13}, {160, 13}};
        for (int i = 0; i < ls.length; i++) {
            Label l = ls[i];
            if (l == null) continue;
            skelLabels[i] = l;
            l.setVisible(true);
            l.setManaged(true);
            l.setGraphic(edu.linkup.utils.Skeleton.bar(sz[i][0], sz[i][1]));
            l.setContentDisplay(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY);
        }
        if (tagLabel != null) tagLabel.setStyle("-fx-padding: 0;");
        statusDot.setVisible(false);
        defaultAvatarCircle.setVisible(false);
        if (defaultAvatarCircle.getParent() instanceof StackPane p) {
            javafx.scene.layout.Region c = edu.linkup.utils.Skeleton.circle(50);
            p.getChildren().add(p.getChildren().indexOf(defaultAvatarCircle) + 1, c);
            avatarSkel = c;
        }
        if (bannerRect.getParent() instanceof StackPane p) {
            javafx.scene.layout.Region b = edu.linkup.utils.Skeleton.bar(bannerRect.getWidth(), bannerRect.getHeight(), 15);
            p.getChildren().add(b);
            bannerSkel = b;
        }
        for (Button b : new Button[]{btnSendMessage, btnReportUser, btnBlockUser}) if (b != null) { b.setDisable(true); b.setOpacity(0.5); }
        applyTranslations();
    }

    /** Прибрати скелети і плавно показати справжній вміст. */
    private void revealFromSkeleton() {
        if (!loading) return;
        loading = false;
        for (javafx.scene.Node n : skeletons) {
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, n);
            f.setToValue(0);
            f.setOnFinished(e -> { if (n.getParent() instanceof javafx.scene.layout.Pane p) p.getChildren().remove(n); });
            f.play();
        }
        skeletons.clear();
        int i = 0;
        for (Label l : skelLabels) {
            if (l == null) continue;
            l.setGraphic(null);
            l.setContentDisplay(javafx.scene.control.ContentDisplay.LEFT);
            l.setOpacity(0);
            l.setTranslateY(4);
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, l);
            f.setToValue(1);
            javafx.animation.TranslateTransition t = new javafx.animation.TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, l);
            t.setToY(0);
            t.setInterpolator(edu.linkup.utils.Motion.EMPHASIZED);
            ParallelTransition p = new ParallelTransition(f, t);
            p.setDelay(Duration.millis(40 * i++));
            p.play();
        }
        for (Button b : new Button[]{btnSendMessage, btnReportUser, btnBlockUser}) {
            if (b == null) continue;
            b.setDisable(false);
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, b);
            f.setToValue(1);
            f.play();
        }
    }

    /** Не вдалося завантажити — лишаємо вікно, але прибираємо скелети. */
    public void showLoadError(String message) {
        revealFromSkeleton();
        fadeRemove(avatarSkel); avatarSkel = null;
        fadeRemove(bannerSkel); bannerSkel = null;
        if (nameLabel != null) nameLabel.setText(message);
        if (tagLabel != null) { tagLabel.setVisible(false); tagLabel.setManaged(false); }
        if (emailDetailLabel != null) emailDetailLabel.setText("—");
    }

    public void setup(User user, boolean isOnline, Runnable onClose) {
        this.closeCallback = onClose;
        this.isUserOnline = isOnline;
        this.targetUser = user;

        // Примусово застосовуємо поточну тему додатку до модального вікна
        boolean isDark = ThemeManager.getInstance().isDarkMode();
        if (!rootPane.getStyleClass().contains(isDark ? "dark-theme" : "light-theme"))
            rootPane.getStyleClass().add(isDark ? "dark-theme" : "light-theme");
        revealFromSkeleton();

        // 1. Текстові дані
        String fName = user.getFirstName() != null ? user.getFirstName() : "User";
        String lName = user.getLastName() != null ? user.getLastName() : "";
        nameLabel.setText((fName + " " + lName).trim());
        emailDetailLabel.setText(user.getEmail());

        // Відображення тегу (Link Tag) в кольорі аури
        if (user.getLinkTag() != null && !user.getLinkTag().trim().isEmpty()) {
            tagLabel.setVisible(true);
            tagLabel.setManaged(true);
            tagLabel.setText("~" + user.getLinkTag());

            String hexColor = user.getAuraColor() != null ? user.getAuraColor() : edu.linkup.utils.Design.ACCENT;
            try {
                tagLabel.setStyle("-fx-background-color: " + hexColor + "33; " +
                        "-fx-text-fill: " + hexColor + "; " +
                        "-fx-border-color: " + hexColor + "; " +
                        "-fx-border-width: 1px; " +
                        "-fx-border-radius: 8; -fx-background-radius: 8; -fx-padding: 3 10;");
            } catch (Exception e) {
                tagLabel.setStyle("-fx-background-color: rgba(108, 92, 231, 0.2); -fx-text-fill: -fx-accent; -fx-border-color: -fx-accent; -fx-border-radius: 8; -fx-background-radius: 8; -fx-padding: 3 10;");
            }
        } else {
            tagLabel.setVisible(false);
            tagLabel.setManaged(false);
        }

        // 2. Завантаження аватара
        if (user.getAvatarUrl() != null && !user.getAvatarUrl().trim().isEmpty()) {
            loadImageSafe(user.getAvatarUrl(),
                    img -> {
                        avatarView.setImage(img);
                        defaultAvatarCircle.setVisible(false);
                        fadeRemove(avatarSkel); avatarSkel = null;
                    },
                    () -> { applyFallbackAvatar(user); fadeRemove(avatarSkel); avatarSkel = null; }
            );
        } else {
            applyFallbackAvatar(user);
            fadeRemove(avatarSkel); avatarSkel = null;
        }

        // 3. Завантаження банера
        if (user.getBannerUrl() != null && !user.getBannerUrl().trim().isEmpty()) {
            loadImageSafe(user.getBannerUrl(),
                    img -> { bannerRect.setFill(new ImagePattern(img)); fadeRemove(bannerSkel); bannerSkel = null; },
                    () -> { fadeRemove(bannerSkel); bannerSkel = null; }
            );
        } else {
            fadeRemove(bannerSkel); bannerSkel = null;
        }

        // Логіка статусу
        if (isOnline) {
            statusDot.setVisible(true);
            statusDot.setFill(Color.valueOf("#00b894"));
            statusTextLabel.setStyle("-fx-text-fill: -fx-ios-green; -fx-font-weight: bold;");
        } else {
            statusDot.setVisible(false);
            statusTextLabel.setStyle("-fx-text-fill: -fx-text-secondary; -fx-font-weight: normal;");
        }

        rootPane.setOnMouseClicked(e -> {
            if (e.getTarget() == rootPane) closeProfile();
        });

        // 🔥 Ініціалізуємо анімацію мікро-попу для кнопок дій
        setupButtonAnimations();

        applyTranslations();
        LanguageManager.getInstance().addLanguageChangeListener(this::applyTranslations);
    }

    // Пов'язуємо з головним контролером, щоб виконувати дії
    public void setMainController(MainController mc) {
        this.mainController = mc;
    }

    // ==========================================
    // 🔥 ОБРОБКА КЛІКІВ ДІЙ
    // ==========================================

    @FXML
    private void onSendMessageClick() {
        closeProfile();
        // Якщо клікнули написати — просимо MainController відкрити приватний чат з цим юзером
        if (mainController != null && targetUser != null) {
            // Створюємо тимчасовий ChatHead або тригеримо існуючий контакт
            Platform.runLater(() -> mainController.openAddContactDialogWithUser(targetUser));
        }
    }

    @FXML
    private void onReportUserClick() {
        // Закриваємо картку профілю і відкриваємо діалог скарги на весь чат
        closeProfile();
        if (mainController != null && targetUser != null) {
            Platform.runLater(() -> mainController.showReportDialogFromProfile(targetUser));
        }
    }

    @FXML
    private void onBlockUserClick() {
        closeProfile();
        if (mainController != null && targetUser != null) {
            Platform.runLater(() -> mainController.showBlockConfirmationDialog(targetUser));
        }
    }

    // ==========================================
    // 🎨 ПРЕМІУМ АНІМАЦІЇ НАВЕДЕННЯ (iOS Style)
    // ==========================================
    private void setupButtonAnimations() {
        Button[] buttons = {btnSendMessage, btnReportUser, btnBlockUser};
        for (Button btn : buttons) {
            if (btn == null) continue;

            ScaleTransition scaleUp = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, btn);
            scaleUp.setToX(1.05); scaleUp.setToY(1.05);
            scaleUp.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);

            ScaleTransition scaleDown = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, btn);
            scaleDown.setToX(1.0); scaleDown.setToY(1.0);
            scaleDown.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);

            btn.setOnMouseEntered(e -> {
                scaleDown.stop();
                edu.linkup.utils.Motion.playExclusive(scaleUp);
                // Мікро-ефект висвітлення фону кнопки при наведенні
                btn.setOpacity(0.9);
            });

            btn.setOnMouseExited(e -> {
                scaleUp.stop();
                edu.linkup.utils.Motion.playExclusive(scaleDown);
                btn.setOpacity(1.0);
            });
        }
    }

    private void applyTranslations() {
        LanguageManager lang = LanguageManager.getInstance();

        if (lblInfoTitle != null) lblInfoTitle.setText(lang.getString("user_profile.info_title"));
        if (lblStatusDesc != null) lblStatusDesc.setText(lang.getString("user_profile.lbl_status"));
        if (lblEmailDesc != null) lblEmailDesc.setText(lang.getString("user_profile.lbl_email"));

        // Локалізація кнопок дій (якщо немає в лангпаці, залишаться дефолтні)
        if (lblActionMessage != null) lblActionMessage.setText(lang.getString("user_profile.action_message"));
        if (lblActionReport != null) lblActionReport.setText(lang.getString("user_profile.action_report"));
        if (lblActionBlock != null) lblActionBlock.setText(lang.getString("user_profile.action_block"));

        if (statusTextLabel != null) {
            statusTextLabel.setText(lang.getString(isUserOnline ? "user_profile.status_online" : "user_profile.status_offline"));
        }
    }

    private void applyFallbackAvatar(User user) {
        avatarView.setImage(null);
        defaultAvatarCircle.setVisible(true);
        int hash = user.getEmail().hashCode();
        defaultAvatarCircle.setFill(Color.rgb(
                Math.abs(hash % 200) + 55,
                Math.abs((hash / 100) % 200) + 55,
                Math.abs((hash / 200) % 200) + 55
        ));
    }

    private void loadImageSafe(String url, Consumer<Image> onSuccess, Runnable onError) {
        try {
            Image img = new Image(url, true);
            if (img.getProgress() == 1.0) {
                if (img.isError()) onError.run();
                else onSuccess.accept(img);
                return;
            }
            img.progressProperty().addListener((obs, old, val) -> {
                if (val.doubleValue() == 1.0) {
                    Platform.runLater(() -> {
                        if (img.isError()) onError.run();
                        else onSuccess.accept(img);
                    });
                }
            });
            img.errorProperty().addListener((obs, old, isErr) -> {
                if (isErr) Platform.runLater(onError);
            });
        } catch (Exception e) {
            Platform.runLater(onError);
        }
    }

    @FXML
    private void closeProfile() {
        FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_BASE, rootPane);
        fade.setToValue(0);

        ScaleTransition scale = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, profileCard);
        scale.setToX(0.85); scale.setToY(0.85);

        ParallelTransition closeAnim = new ParallelTransition(fade, scale);
        closeAnim.setOnFinished(e -> {
            if (closeCallback != null) closeCallback.run();
        });
        closeAnim.play();
    }
}
