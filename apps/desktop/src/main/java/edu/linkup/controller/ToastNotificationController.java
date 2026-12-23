package edu.linkup.controller;

import javafx.animation.*;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.util.Duration;

public class ToastNotificationController {
    @FXML private StackPane rootPane;
    @FXML private HBox toastCard;
    @FXML private Label lblTitle, lblMessage, lblLetter;

    private String chatId;

    public void setData(String title, String message, String chatId) {
        this.chatId = chatId;
        toastCard.setStyle(edu.linkup.utils.Design.rootStyle(edu.linkup.utils.ThemeManager.getInstance().isDarkMode(), edu.linkup.utils.ThemeManager.getInstance().getCurrentAccent()));
        lblTitle.setText(title);
        edu.linkup.utils.LuIcons.decorate(lblMessage);   // «🔒 …», «🎤 …» → векторні іконки LinkUp
        lblMessage.setText(message);
        if (!title.isEmpty()) {
            lblLetter.setText(title.substring(0, 1).toUpperCase());
        }

        // 🔥 АНІМАЦІЯ ПОЯВИ ЗБОКУ (ПРАВОРУЧ)
        // Початковий стан: зміщуємо вправо на 100 пікселів та робимо прозорим
        toastCard.setTranslateX(100);
        toastCard.setOpacity(0);

        // Створюємо паралельну анімацію: рух + прозорість
        ParallelTransition show = new ParallelTransition();

        // Рух (зробили швидше - 250мс замість 400мс)
        TranslateTransition translate = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, toastCard);
        translate.setToX(0);

        // Прозорість
        FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_BASE, toastCard);
        fade.setToValue(1.0);

        show.getChildren().addAll(translate, fade);

        // Додаємо невеликий ефект інерції (EASE_OUT) для плавності зупинки
        translate.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);

        show.play();

        // Автоматичне закриття через 5 секунд (або 4, якщо хочеш ще швидше)
        PauseTransition delay = new PauseTransition(Duration.seconds(5));
        delay.setOnFinished(e -> closeToast());
        delay.play();
    }

    @FXML
    private void onToastClicked(javafx.scene.input.MouseEvent event) {
        System.out.println("1. [TOAST] Клік відбувся! Передаю chatId: " + chatId);
        edu.linkup.utils.NotificationManager.getInstance().handleToastClick(chatId);
        hideFast();
    }

    @FXML
    private void closeToast() {
        FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, rootPane);
        fade.setToValue(0);
        fade.setOnFinished(e -> ((Stage) rootPane.getScene().getWindow()).close());
        fade.play();
    }

    public void hideFast() {
        // Зменшуємо картку до 80% і розчиняємо
        javafx.animation.ScaleTransition scale = new javafx.animation.ScaleTransition(edu.linkup.utils.Motion.T_BASE, toastCard);
        scale.setToX(0.8);
        scale.setToY(0.8);

        javafx.animation.FadeTransition fade = new javafx.animation.FadeTransition(edu.linkup.utils.Motion.T_BASE, rootPane);
        fade.setToValue(0);

        javafx.animation.ParallelTransition pt = new javafx.animation.ParallelTransition(scale, fade);
        pt.setOnFinished(e -> {
            Stage stage = (Stage) rootPane.getScene().getWindow();
            if (stage != null) stage.close();
        });
        pt.play();
    }
}
