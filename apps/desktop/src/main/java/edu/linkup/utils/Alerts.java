package edu.linkup.utils;

import javafx.animation.*;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.CacheHint;
import javafx.scene.Group;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.util.Duration;

public class Alerts {

    // Перелік типів сповіщень з прив'язаними кольорами та іконками (Material Design)
    public enum AlertType {
        SUCCESS("#34C759", "M21.53 7.28L9.53 19.28A0.75 0.75 0 0 1 8.47 19.28L3.22 14.03A0.75 0.75 0 0 1 4.28 12.97L9 17.69L20.47 6.22A0.75 0.75 0 0 1 21.53 7.28Z"),
        ERROR("#FF3B30", "M12 2.25A9.75 9.75 0 1 0 21.75 12A9.76 9.76 0 0 0 12 2.25ZM12 20.25A8.25 8.25 0 1 1 20.25 12A8.26 8.26 0 0 1 12 20.25ZM11.25 12.75L11.25 7.5A0.75 0.75 0 0 1 12.75 7.5L12.75 12.75A0.75 0.75 0 0 1 11.25 12.75ZM13.12 16.12A1.12 1.12 0 1 1 12 15A1.12 1.12 0 0 1 13.12 16.12Z"),
        WARNING("#FF9500", "M22.2 17.63L14 3.4L14 3.4A2.32 2.32 0 0 0 10 3.4L1.8 17.63A2.2 2.2 0 0 0 1.8 19.86A2.28 2.28 0 0 0 3.8 21L20.2 21A2.28 2.28 0 0 0 22.2 19.86A2.2 2.2 0 0 0 22.2 17.63ZM20.9 19.11A0.8 0.8 0 0 1 20.2 19.5L3.8 19.5A0.8 0.8 0 0 1 3.1 19.11A0.71 0.71 0 0 1 3.1 18.38L11.3 4.14A0.82 0.82 0 0 1 12.7 4.14L20.9 18.38A0.71 0.71 0 0 1 20.9 19.11ZM11.25 13.5L11.25 9.75A0.75 0.75 0 0 1 12.75 9.75L12.75 13.5A0.75 0.75 0 0 1 11.25 13.5ZM13.12 16.88A1.12 1.12 0 1 1 12 15.75A1.12 1.12 0 0 1 13.12 16.88Z"),
        INFO("#7A5CFF", "M12 2.25A9.75 9.75 0 1 0 21.75 12A9.76 9.76 0 0 0 12 2.25ZM12 20.25A8.25 8.25 0 1 1 20.25 12A8.26 8.26 0 0 1 12 20.25ZM13.5 16.5A0.75 0.75 0 0 1 12.75 17.25A1.5 1.5 0 0 1 11.25 15.75L11.25 12A0.75 0.75 0 0 1 11.25 10.5A1.5 1.5 0 0 1 12.75 12L12.75 15.75A0.75 0.75 0 0 1 13.5 16.5ZM10.5 7.88A1.12 1.12 0 1 1 11.62 9A1.12 1.12 0 0 1 10.5 7.88Z");

        public final String colorHex;
        public final String svgPath;

        AlertType(String colorHex, String svgPath) {
            this.colorHex = colorHex;
            this.svgPath = svgPath;
        }
    }

    private static final Interpolator SMOOTH = edu.linkup.utils.Motion.EASE_OUT;

    /**
     * 1. М'який Toast для швидких повідомлень (самознищується)
     */
    public static void showToast(StackPane rootStack, String message, AlertType type) {
        if (rootStack == null) return;

        Platform.runLater(() -> {
            HBox toastCard = new HBox(12);
            toastCard.setAlignment(Pos.CENTER_LEFT);
            toastCard.setPadding(new Insets(12, 20, 12, 16));

            // Дизайн під темну/світлу тему з кольоровим акцентом
            toastCard.setStyle(
                    "-fx-background-color: -fx-bg-elevated;" +
                            "-fx-background-radius: 12;" +
                            "-fx-border-radius: 12;" +
                            "-fx-border-color: " + "-fx-divider-color;" +
                            "-fx-border-width: 1;"
            );
            toastCard.setEffect(new DropShadow(15, Color.color(0, 0, 0, 0.3)));
            toastCard.setMaxWidth(Region.USE_PREF_SIZE);
            toastCard.setMaxHeight(Region.USE_PREF_SIZE);

            // Іконка
            SVGPath icon = new SVGPath();
            icon.setContent(type.svgPath);
            icon.setFill(Color.web(type.colorHex));
            icon.setScaleX(1.2); icon.setScaleY(1.2);

            // Текст
            Label textLabel = new Label(message);
            textLabel.setWrapText(true);
            textLabel.setMaxWidth(350);
            textLabel.setStyle("-fx-text-fill: -fx-text-primary; -fx-font-size: 14px; -fx-font-weight: bold;");

            toastCard.getChildren().addAll(icon, textLabel);

            // Позиціонування внизу екрану
            StackPane.setAlignment(toastCard, Pos.BOTTOM_CENTER);
            StackPane.setMargin(toastCard, new Insets(0, 0, 85, 0));

            toastCard.setOpacity(0);
            toastCard.setTranslateY(25);
            rootStack.getChildren().add(toastCard);

            // Анімації
            FadeTransition fadeIn = new FadeTransition(edu.linkup.utils.Motion.T_BASE, toastCard);
            fadeIn.setToValue(1.0);
            TranslateTransition slideUp = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, toastCard);
            slideUp.setToY(0);
            slideUp.setInterpolator(SMOOTH);

            PauseTransition delay = new PauseTransition(Duration.millis(2500)); // Висить 2.5 секунди

            FadeTransition fadeOut = new FadeTransition(edu.linkup.utils.Motion.T_BASE, toastCard);
            fadeOut.setToValue(0.0);
            TranslateTransition slideDown = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, toastCard);
            slideDown.setToY(15);

            SequentialTransition anim = new SequentialTransition(
                    new ParallelTransition(fadeIn, slideUp),
                    delay,
                    new ParallelTransition(fadeOut, slideDown)
            );
            anim.setOnFinished(e -> rootStack.getChildren().remove(toastCard));
            anim.play();
        });
    }

    /**
     * 2. Жорстке Модальне Вікно для критичних помилок (потребує натискання "ОК")
     */
    public static void showModal(StackPane rootStack, String title, String message, AlertType type) {
        if (rootStack == null) return;

        Platform.runLater(() -> {
            StackPane overlay = new StackPane();
            overlay.setStyle("-fx-background-color: rgba(0, 0, 0, 0.6);");
            overlay.setOpacity(0);

            VBox card = new VBox(15);
            card.setMaxWidth(360);
            // 🔥 ОСЬ ЦЕЙ РЯДОК ВИПРАВЛЯЄ РОЗТЯГНЕННЯ ПО ВИСОТІ
            card.setMaxHeight(Region.USE_PREF_SIZE);
            card.setAlignment(Pos.CENTER);
            card.setStyle(
                    "-fx-background-color: -fx-bg-elevated;" +
                            "-fx-background-radius: 22;" +
                            "-fx-padding: 30;" +
                            "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.4), 20, 0, 0, 8);" +
                            "-fx-border-color: " + "-fx-divider-color;" +
                            "-fx-border-width: 1;" +
                            "-fx-border-radius: 22;"
            );

            // Велика іконка
            StackPane iconBg = new StackPane();
            iconBg.setMaxSize(60, 60);
            iconBg.setStyle("-fx-background-color: " + type.colorHex + "20; -fx-background-radius: 18;");

            SVGPath icon = new SVGPath();
            icon.setContent(type.svgPath);
            icon.setFill(Color.web(type.colorHex));
            icon.setScaleX(2.0); icon.setScaleY(2.0);
            iconBg.getChildren().add(icon);

            Label titleLabel = new Label(title);
            titleLabel.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: -fx-text-primary;");

            Label descLabel = new Label(message);
            descLabel.setWrapText(true);
            descLabel.setStyle("-fx-font-size: 14px; -fx-text-fill: -fx-text-secondary; -fx-text-alignment: center;");

            edu.linkup.utils.LanguageManager lang = edu.linkup.utils.LanguageManager.getInstance();
            Button btnOk = new Button(lang.getString("alert.btn.ok"));
            btnOk.setStyle(
                    "-fx-background-color: " + type.colorHex + ";" +
                            "-fx-text-fill: white;" +
                            "-fx-font-weight: bold;" +
                            "-fx-background-radius: 12;" +
                            "-fx-cursor: hand;" +
                            "-fx-padding: 10 30;"
            );

            // Анімація кнопки
            btnOk.setOnMouseEntered(e -> btnOk.setOpacity(0.8));
            btnOk.setOnMouseExited(e -> btnOk.setOpacity(1.0));

            card.getChildren().addAll(iconBg, titleLabel, descLabel, btnOk);
            overlay.getChildren().add(card);
            rootStack.getChildren().add(overlay);

            // Анімація появи
            FadeTransition fadeIn = new FadeTransition(edu.linkup.utils.Motion.T_BASE, overlay);
            fadeIn.setToValue(1);

            card.setScaleX(0.8); card.setScaleY(0.8);
            ScaleTransition scaleUp = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, card);
            scaleUp.setToX(1); scaleUp.setToY(1);
            scaleUp.setInterpolator(SMOOTH);

            new ParallelTransition(fadeIn, scaleUp).play();

            // Логіка закриття
            Runnable closeDialog = () -> {
                FadeTransition fadeOut = new FadeTransition(edu.linkup.utils.Motion.T_FAST, overlay);
                fadeOut.setToValue(0);
                fadeOut.setOnFinished(e -> rootStack.getChildren().remove(overlay));
                fadeOut.play();
            };

            btnOk.setOnAction(e -> closeDialog.run());
            // Дозволяємо закрити кліком по темному фону навколо
            overlay.setOnMouseClicked(e -> {
                if (e.getTarget() == overlay) closeDialog.run();
            });
        });
    }

    /**
     * 3. Модальне вікно перепідключення з анімованим Wi-Fi
     */
    public static StackPane showReconnectingModal(Pane rootNode) { // 🔥 Змінено на Pane
        if (rootNode == null) return null;

        StackPane overlay = new StackPane();
        overlay.setStyle("-fx-background-color: rgba(0, 0, 0, 0.85);");
        overlay.setOpacity(0);

        // 🔥 Жорстко розтягуємо на весь екран, навіть якщо це AnchorPane
        overlay.prefWidthProperty().bind(rootNode.widthProperty());
        overlay.prefHeightProperty().bind(rootNode.heightProperty());

        VBox card = new VBox(20);
        card.setMaxWidth(340);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        card.setAlignment(Pos.CENTER);
        card.setStyle(
                "-fx-background-color: -fx-bg-elevated;" +
                        "-fx-background-radius: 22;" +
                        "-fx-padding: 35 30 35 30;" +
                        "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.5), 30, 0, 0, 10);" +
                        "-fx-border-color: -fx-divider-color;" +
                        "-fx-border-width: 1;" +
                        "-fx-border-radius: 22;"
        );

        // 🌟 Розділені SVG контури для анімації Wi-Fi
        SVGPath dot = new SVGPath();
        dot.setContent("M11.9 19h.2"); // Коротка лінія, яка завдяки ROUND linecap стає ідеальним кружечком

        SVGPath mid = new SVGPath();
        mid.setContent("M8 15.5 Q12 11.5 16 15.5"); // Ідеальна математична дуга (Quadratic Bezier)

        SVGPath outer = new SVGPath();
        outer.setContent("M4 11.5 Q12 3.5 20 11.5");

        // Застосовуємо преміум-стиль під сучасні гайдлайни (напр. iOS)
        SVGPath[] paths = {dot, mid, outer};
        for (SVGPath path : paths) {
            path.setFill(Color.TRANSPARENT);
            path.setStroke(Color.web("#FF9500")); // Колір ліній
            path.setStrokeWidth(2.5); // Товщина ліній
            path.setStrokeLineCap(javafx.scene.shape.StrokeLineCap.ROUND); // М'які заокруглені краї!
            path.setOpacity(0.15); // Стартова базова прозорість
        }

        javafx.scene.Group wifiGroup = new javafx.scene.Group(outer, mid, dot);
        wifiGroup.setScaleX(2.2);
        wifiGroup.setScaleY(2.2);

        // 🔥 ОПТИМІЗАЦІЯ АНІМАЦІЇ: Кешуємо вектори як растрові текстури у відеопам'яті
        wifiGroup.setCache(true);
        wifiGroup.setCacheHint(CacheHint.SPEED);

        StackPane iconPane = new StackPane(wifiGroup);
        iconPane.setMinHeight(80);

        // 🔥 Плавна хвильова анімація (Soft Fade) через Interpolator
        Timeline wifiAnim = new Timeline(
                // 0 мс: Всі елементи тьмяні
                new KeyFrame(Duration.ZERO,
                        new KeyValue(dot.opacityProperty(), 0.15, edu.linkup.utils.Motion.EASE_IN_OUT),
                        new KeyValue(mid.opacityProperty(), 0.15, edu.linkup.utils.Motion.EASE_IN_OUT),
                        new KeyValue(outer.opacityProperty(), 0.15, edu.linkup.utils.Motion.EASE_IN_OUT)
                ),
                // 300 мс: Плавно загоряється крапка
                new KeyFrame(Duration.millis(300),
                        new KeyValue(dot.opacityProperty(), 1.0, edu.linkup.utils.Motion.EASE_IN_OUT),
                        new KeyValue(mid.opacityProperty(), 0.15, edu.linkup.utils.Motion.EASE_IN_OUT), // інші тримаємо тьмяними
                        new KeyValue(outer.opacityProperty(), 0.15, edu.linkup.utils.Motion.EASE_IN_OUT)
                ),
                // 600 мс: Плавно підключається середня дуга
                new KeyFrame(Duration.millis(600),
                        new KeyValue(dot.opacityProperty(), 1.0, edu.linkup.utils.Motion.EASE_IN_OUT),
                        new KeyValue(mid.opacityProperty(), 1.0, edu.linkup.utils.Motion.EASE_IN_OUT),
                        new KeyValue(outer.opacityProperty(), 0.15, edu.linkup.utils.Motion.EASE_IN_OUT)
                ),
                // 900 мс: Завершальна дуга
                new KeyFrame(Duration.millis(900),
                        new KeyValue(dot.opacityProperty(), 1.0, edu.linkup.utils.Motion.EASE_IN_OUT),
                        new KeyValue(mid.opacityProperty(), 1.0, edu.linkup.utils.Motion.EASE_IN_OUT),
                        new KeyValue(outer.opacityProperty(), 1.0, edu.linkup.utils.Motion.EASE_IN_OUT)
                ),
                // 1100 мс: Мікро-пауза (всі світяться разом на долю секунди)
                new KeyFrame(Duration.millis(1100),
                        new KeyValue(dot.opacityProperty(), 1.0, edu.linkup.utils.Motion.EASE_IN_OUT),
                        new KeyValue(mid.opacityProperty(), 1.0, edu.linkup.utils.Motion.EASE_IN_OUT),
                        new KeyValue(outer.opacityProperty(), 1.0, edu.linkup.utils.Motion.EASE_IN_OUT)
                ),
                // 1400 мс: М'яке згасання всієї іконки одночасно, щоб почати цикл наново
                new KeyFrame(Duration.millis(1400),
                        new KeyValue(dot.opacityProperty(), 0.15, edu.linkup.utils.Motion.EASE_IN_OUT),
                        new KeyValue(mid.opacityProperty(), 0.15, edu.linkup.utils.Motion.EASE_IN_OUT),
                        new KeyValue(outer.opacityProperty(), 0.15, edu.linkup.utils.Motion.EASE_IN_OUT)
                )
        );
        wifiAnim.setCycleCount(Animation.INDEFINITE);
        AnimGuard.bind(wifiAnim, dot);
        wifiAnim.play();

        edu.linkup.utils.LanguageManager lang = edu.linkup.utils.LanguageManager.getInstance();
        Label titleLabel = new Label(lang.getString("alert.network.title"));
        titleLabel.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: -fx-text-primary;");

        Label descLabel = new Label(lang.getString("alert.network.reconnecting"));
        descLabel.setWrapText(true);
        descLabel.setStyle("-fx-font-size: 14px; -fx-text-fill: -fx-text-secondary; -fx-text-alignment: center;");

        card.getChildren().addAll(iconPane, titleLabel, descLabel);
        overlay.getChildren().add(card);
        overlay.setUserData(wifiAnim); // Зберігаємо для зупинки

        rootNode.getChildren().add(overlay);

        FadeTransition fadeIn = new FadeTransition(edu.linkup.utils.Motion.T_BASE, overlay);
        fadeIn.setToValue(1);
        card.setScaleX(0.8); card.setScaleY(0.8);
        ScaleTransition scaleUp = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, card);
        scaleUp.setToX(1); scaleUp.setToY(1);
        scaleUp.setInterpolator(SMOOTH);
        new ParallelTransition(fadeIn, scaleUp).play();

        return overlay;
    }

    public static void closeReconnectingModal(Pane rootNode, StackPane overlay) { // 🔥 Змінено на Pane
        if (rootNode == null || overlay == null) return;

        if (overlay.getUserData() instanceof Timeline) {
            ((Timeline) overlay.getUserData()).stop();
        }

        FadeTransition fadeOut = new FadeTransition(edu.linkup.utils.Motion.T_FAST, overlay);
        fadeOut.setToValue(0);
        fadeOut.setOnFinished(e -> rootNode.getChildren().remove(overlay));
        fadeOut.play();
    }
}
