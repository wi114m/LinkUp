package edu.linkup.utils;

import edu.linkup.controller.ToastNotificationController;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.media.AudioClip;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Screen;
import java.io.File;
import java.net.URL;

public class NotificationManager {
    private static NotificationManager instance;
    private java.util.function.Consumer<String> onToastClickedHandler;

    // Посилання на поточне сповіщення на екрані
    private ToastNotificationController currentToastController;

    private NotificationManager() {
        // Конструктор тепер не ініціалізує звук заздалегідь,
        // бо звук може змінитися в налаштуваннях під час роботи
    }

    public static NotificationManager getInstance() {
        if (instance == null) instance = new NotificationManager();
        return instance;
    }

    public void setOnToastClickedHandler(java.util.function.Consumer<String> handler) {
        this.onToastClickedHandler = handler;
    }

    public void handleToastClick(String chatId) {
        if (onToastClickedHandler != null && chatId != null) {
            onToastClickedHandler.accept(chatId);
        }
    }

    public void showNotification(String title, String message, String chatId, boolean showPopup, boolean playSound) {
        showNotification(title, message, chatId, showPopup, playSound, false);
    }

    /** bypassFocus — сповіщення, яке не глушить режим фокусу (напр. власні нагадування). */
    public void showNotification(String title, String message, String chatId, boolean showPopup, boolean playSound, boolean bypassFocus) {
        // 0. РЕЖИМ ФОКУСУ: тиша для всіх, крім винятків — пропущене рахуємо для підсумку
        if (!bypassFocus && FocusMode.blocks(chatId)) {
            FocusMode.recordMissed(chatId);
            return;
        }

        // 1. ПЕРЕВІРКА ЗАГАЛЬНИХ НАЛАШТУВАНЬ
        if (!SessionManager.isNotificationsEnabled()) return;

        // 2. ДИНАМІЧНИЙ ЗВУК
        if (playSound && SessionManager.isSoundEnabled()) {
            playDynamicSound();
        }

        // 3. EMAIL ПОВІДОМЛЕННЯ (у фоновому потоці)
        if (SessionManager.isEmailEnabled()) {
            new Thread(() -> {
                SessionManager.SessionData session = SessionManager.loadSession();
                if (session != null && session.email != null) {
                    EmailService.getInstance().sendMissedMessageNotification(
                            session.email,
                            title,
                            message
                    );
                }
            }).start();
        }

        // 4. ВІЗУАЛЬНИЙ TOAST
        if (showPopup) {
            Platform.runLater(() -> {
                try {
                    if (currentToastController != null) {
                        currentToastController.hideFast();
                    }

                    FXMLLoader loader = new FXMLLoader(getClass().getResource("/edu/linkup/toast-notification.fxml"));
                    Scene scene = new Scene(loader.load());
                    scene.setFill(Color.TRANSPARENT);

                    Stage stage = new Stage();
                    stage.initStyle(StageStyle.TRANSPARENT);
                    stage.setAlwaysOnTop(true);
                    stage.setScene(scene);

                    ToastNotificationController controller = loader.getController();
                    controller.setData(title, message, chatId);
                    currentToastController = controller;

                    Rectangle2D screenBounds = Screen.getPrimary().getVisualBounds();
                    stage.setX(screenBounds.getMaxX() - 340);
                    stage.setY(screenBounds.getMaxY() - 100);

                    stage.show();
                } catch (Exception e) { e.printStackTrace(); }
            });
        }
    }

    /**
     * Логіка пошуку та відтворення обраного користувачем звуку
     */
    private void playDynamicSound() {
        try {
            String selectedSound = SessionManager.getSelectedSound();
            String soundUrl;

            if (selectedSound.startsWith("LinkUp Sound")) {
                // Вбудовані звуки: nf_1.mp3, nf_2.mp3...
                int index = Integer.parseInt(selectedSound.replaceAll("\\D+", ""));
                URL resource = getClass().getResource("/edu/linkup/sounds/nf_" + index + ".mp3");

                if (resource != null) {
                    soundUrl = resource.toString();
                } else {
                    // Резервний звук, якщо щось пішло не так
                    soundUrl = getClass().getResource("/edu/linkup/sounds/nf_1.mp3").toString();
                }
            } else {
                // Кастомні звуки з папки .linkup/sounds
                String customPath = System.getProperty("user.home") + File.separator + ".linkup" + File.separator + "sounds" + File.separator + selectedSound;
                File customFile = new File(customPath);

                if (customFile.exists()) {
                    soundUrl = customFile.toURI().toString();
                } else {
                    // Якщо файл видалено користувачем, граємо стандартний
                    URL fallback = getClass().getResource("/edu/linkup/sounds/nf_1.mp3");
                    soundUrl = (fallback != null) ? fallback.toString() : null;
                }
            }

            if (soundUrl != null) {
                AudioClip clip = new AudioClip(soundUrl);
                clip.play();
            }
        } catch (Exception e) {
            System.err.println("[NotificationManager] Помилка відтворення динамічного звуку: " + e.getMessage());
        }
    }
}