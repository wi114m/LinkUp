package edu.linkup;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.animation.FadeTransition;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

import java.io.IOException;
import java.util.prefs.Preferences;

public class App extends Application {

    private static Stage currentStage;

    @Override
    public void start(Stage stage) throws IOException {
        edu.linkup.utils.Design.loadFonts();

        try {
            Image appIcon = new Image(App.class.getResourceAsStream("images/icon.png"));
            stage.getIcons().add(appIcon);
        } catch (Exception e) {
            System.out.println("Не вдалося завантажити іконку: " + e.getMessage());
        }

        currentStage = stage;
        edu.linkup.utils.SingleInstance.setOnShow(() -> Platform.runLater(App::bringToFront));

        // Якщо сервер відхилив сесію (прострочена, відкликана, бан) — повертаємо на екран входу
        edu.linkup.utils.EdgeFunctionClient.setOnSessionInvalid(() -> Platform.runLater(App::forceRelogin));

        Preferences prefs = Preferences.userNodeForPackage(App.class);
        boolean hasRunBefore = prefs.getBoolean("hasRunBefore", false);

        // -Dlinkup.intro=true — показати інтро ще раз (для перевірки)
        if (!hasRunBefore || Boolean.getBoolean("linkup.intro")) {
            System.out.println("Перший запуск: Показуємо інтро...");
            showSplashWindow(stage);
            prefs.putBoolean("hasRunBefore", true);
        } else {
            openMainWindow();
        }
    }

    /** Програму запустили ще раз: показати вже відкрите вікно. */
    private static void bringToFront() {
        Runnable open = edu.linkup.utils.Tray.opener();
        if (open != null) { open.run(); return; }
        for (javafx.stage.Window w : javafx.stage.Window.getWindows()) {
            if (!(w instanceof Stage st) || !st.isShowing()) continue;
            st.setIconified(false);
            st.toFront();
            st.requestFocus();
            return;
        }
    }

    private void showSplashWindow(Stage stage) throws IOException {
        // Інтро грає у вікні того ж розміру й на тому ж місці, що й вікно входу (800×600, centerOnScreen),
        // тож наприкінці вікно входу просто проявляється поверх нього
        FXMLLoader fxmlLoader = new FXMLLoader(App.class.getResource("splash-view.fxml"));
        Scene scene = new Scene(fxmlLoader.load(), 800, 600);
        scene.setFill(Color.TRANSPARENT);
        stage.initStyle(StageStyle.TRANSPARENT);
        stage.setTitle("LinkUp Messenger");
        stage.setScene(scene);
        stage.centerOnScreen();
        stage.show();
    }

    public static void openMainWindow() {
        Stage oldStage = currentStage;
        edu.linkup.utils.WallpaperBuilder.preloadWallpapers();

        edu.linkup.utils.SessionManager.SessionData session0 = edu.linkup.utils.SessionManager.loadSession();
        // Головне вікно — звичайне вікно Windows без системної шапки (див. NativeWindow);
        // вікно входу лишається прозорим
        Stage newStage = session0 != null ? createMainStage() : newAuthStage();

        edu.linkup.utils.SessionManager.SessionData session = session0;

        if (session != null) {
            try {
                FXMLLoader fxmlLoader = new FXMLLoader(App.class.getResource("main-view.fxml"));
                Parent root = fxmlLoader.load();
                Scene scene = new Scene(root, 1000, 700);
                scene.setFill(mainWindowFill());

                // 💡 АНТИ-ГЛІТЧ: Робимо корінь повністю прозорим перед показом
                root.setOpacity(0);

                newStage.setScene(scene);
                edu.linkup.controller.MainController mc = fxmlLoader.getController();
                mc.setStage(newStage);
                // Ім'я, аватар і чати — одразу з локального кешу, ще до відповіді сервера
                mc.previewFromCache();

                newStage.centerOnScreen();
                newStage.show();

                // 💡 Плавна поява вже ПІСЛЯ того, як ОС відмалювала геометрію вікна
                FadeTransition fadeIn = new FadeTransition(edu.linkup.utils.Motion.T_SLOW, root);
                fadeIn.setToValue(1.0);
                fadeIn.setOnFinished(e -> {
                    // Закриваємо Сплеш-вікно ТІЛЬКИ коли нове вікно вже проявилося на 100%
                    if (oldStage != null && oldStage.isShowing() && oldStage != newStage) {
                        oldStage.close();
                    }
                });
                fadeIn.play();

                currentStage = newStage;

                Thread resume = new Thread(() -> {
                    // Вхід лише за збереженим токеном сесії (сервер перевіряє його і термін дії).
                    // Без мережі сесію не скидаємо: показуємо збережені чати й повторюємо спробу.
                    edu.linkup.utils.SupabaseService supabaseService = new edu.linkup.utils.SupabaseService();
                    long delay = 3000;
                    while (true) {
                        try {
                            edu.linkup.model.User user = supabaseService.resumeSession(session.token);
                            Platform.runLater(() -> {
                                if (user != null && !user.isBanned()) {
                                    // Запуск із збереженою сесією: якщо увімкнено код-пароль — спершу екран блокування
                                    edu.linkup.controller.MainController.lockOnStart = true;
                                    mc.setUserData(user);
                                } else {
                                    handleInvalidSession(newStage);
                                }
                            });
                            return;
                        } catch (edu.linkup.utils.SupabaseService.OfflineException e) {
                            Platform.runLater(mc::showOfflineNotice);
                        } catch (Exception e) {
                            e.printStackTrace();
                            Platform.runLater(() -> handleInvalidSession(newStage));
                            return;
                        }
                        try { Thread.sleep(delay); } catch (InterruptedException ie) { return; }
                        delay = Math.min(delay * 2, 30_000);
                        if (!newStage.isShowing() && currentStage != newStage) return; // вікно вже закрили
                    }
                }, "linkup-resume");
                resume.setDaemon(true);
                resume.start();

            } catch (IOException e) {
                e.printStackTrace();
                handleInvalidSession(newStage);
            }
        } else {
            loadAuthView(newStage, oldStage);
        }
    }

    /** Закриває всі вікна і відкриває екран входу з чистою сесією. */
    public static void forceRelogin() {
        edu.linkup.utils.SupabaseService.setCurrentUserId(null);
        edu.linkup.utils.SessionManager.clearSession();

        java.util.List<javafx.stage.Window> open = new java.util.ArrayList<>(javafx.stage.Window.getWindows());
        Stage authStage = newAuthStage();
        loadAuthView(authStage, null);
        for (javafx.stage.Window w : open) {
            if (w != authStage) w.hide();
        }
    }

    private static void handleInvalidSession(Stage stage) {
        edu.linkup.utils.SessionManager.clearSession();
        if (stage.getStyle() == StageStyle.TRANSPARENT) {
            loadAuthView(stage, null);
        } else {
            // Головне вікно не прозоре — вхід відкриваємо в окремому вікні, а це закриється після появи входу
            loadAuthView(newAuthStage(), stage);
        }
    }

    /** Головне вікно месенджера: без системної шапки, з рідними анімаціями Windows (NativeWindow). */
    public static Stage createMainStage() {
        Stage st = new Stage();
        st.initStyle(StageStyle.UNDECORATED);
        st.setTitle("LinkUp Messenger");
        st.setMinWidth(480);
        st.setMinHeight(600);
        try {
            st.getIcons().add(new Image(App.class.getResourceAsStream("images/icon.png")));
        } catch (Exception e) {
            System.out.println("Не вдалося завантажити іконку: " + e.getMessage());
        }
        return st;
    }

    /** Прозоре вікно входу. */
    public static Stage newAuthStage() {
        Stage st = new Stage();
        st.initStyle(StageStyle.TRANSPARENT);
        st.setResizable(false);
        st.setTitle("LinkUp Messenger");
        try {
            st.getIcons().add(new Image(App.class.getResourceAsStream("images/icon.png")));
        } catch (Exception ignored) { }
        return st;
    }

    /** Колір під інтерфейсом головного вікна (видно лише мить до першого кадру). */
    public static Color mainWindowFill() {
        boolean dark = false;
        try { dark = edu.linkup.utils.ThemeManager.getInstance().isDarkMode(); } catch (Throwable ignored) { }
        return Color.web(edu.linkup.utils.Design.of(dark).bg());
    }

    public static void setCurrentStage(Stage stage) { currentStage = stage; }

    public static void loadAuthView(Stage newStage, Stage oldStage) {
        try {
            FXMLLoader fxmlLoader = new FXMLLoader(App.class.getResource("auth-view.fxml"));
            Parent root = fxmlLoader.load();
            Scene scene = new Scene(root, 800, 600);
            scene.setFill(Color.TRANSPARENT);

            // 💡 АНТИ-ГЛІТЧ: Ховаємо до рендеру
            root.setOpacity(0);

            newStage.setScene(scene);
            newStage.centerOnScreen();

            if (!newStage.isShowing()) {
                newStage.show();
            }

            // Плавна поява авторизації
            FadeTransition fadeIn = new FadeTransition(edu.linkup.utils.Motion.T_SLOW, root);
            fadeIn.setToValue(1.0);
            fadeIn.setOnFinished(e -> {
                if (oldStage != null && oldStage.isShowing() && oldStage != newStage) {
                    oldStage.close();
                }
            });
            fadeIn.play();

            currentStage = newStage;
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static void main(String[] args) {
        edu.linkup.utils.MemoryManager.ensureLauncherExists();
        launch();
    }
}