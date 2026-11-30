package edu.linkup.utils;

import edu.linkup.model.User;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.*;
import javafx.scene.paint.*;
import javafx.scene.shape.Circle;
import javafx.scene.shape.SVGPath;
import javafx.util.Duration;

import java.time.LocalDateTime;

/**
 * Екран блокування (код-пароль). Повністю закриває вікно: фон — власні "аврора"-шпалери,
 * тож чати під ним не видно навіть розмитими. PIN перевіряється лише на сервері.
 *  • цифри — з клавіатури або кнопками; Enter / ✓ — перевірити; Backspace — стерти
 *  • невірний PIN — трясіння і лічильник спроб; після 5 помилок пауза, після 10 сервер завершує сеанси
 *  • "Вийти" — вихід з акаунта (далі вхід через пошту)
 */
public class AppLockOverlay extends StackPane {

    private static final int MAX_LEN = 8;
    private static final String IC_LOCK = "M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z";
    private static final String IC_BACKSPACE = "M22 3H7c-.69 0-1.23.35-1.59.88L0 12l5.41 8.11c.36.53.9.89 1.59.89h15c1.1 0 2-.9 2-2V5c0-1.1-.9-2-2-2zm-3 12.59L17.59 17 14 13.41 10.41 17 9 15.59 12.59 12 9 8.41 10.41 7 14 10.59 17.59 7 19 8.41 15.41 12 19 15.59z";
    private static final String IC_CHECK = "M9 16.17L4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z";

    private static final Interpolator SPRING = edu.linkup.utils.Motion.SPRING;

    private final SupabaseService supabaseService = new SupabaseService();
    private final Runnable onUnlock;
    private final Runnable onLogout;

    private final StringBuilder pin = new StringBuilder();
    private final HBox dots = new HBox(12);
    private final Label hint = new Label();
    private final StackPane card;
    private final GlassPane glass = new GlassPane();
    private final Pane background = new Pane();
    private final VBox keypad = new VBox(10);
    private boolean busy = false;
    private boolean done = false;
    private Timeline countdown;

    public AppLockOverlay(User user, Runnable onUnlock, Runnable onLogout) {
        this.onUnlock = onUnlock;
        this.onLogout = onLogout;
        getStyleClass().add("lock-root");
        setPickOnBounds(true);
        setFocusTraversable(true);

        // Фон: шпалери + затемнення (нічого з-під вікна не просвічує)
        background.prefWidthProperty().bind(widthProperty());
        background.prefHeightProperty().bind(heightProperty());
        try { WallpaperBuilder.applyAuroraBackground(background); } catch (Exception ignored) { }
        Region shade = new Region();
        shade.getStyleClass().add("lock-shade");

        // Аватар і привітання
        String name = user != null && user.getFirstName() != null ? user.getFirstName() : "LinkUp";
        StackPane avatar = avatar(user, name);
        Label title = new Label(name);
        title.getStyleClass().add("lock-title");

        SVGPath lockIcon = new SVGPath();
        lockIcon.setContent(IC_LOCK);
        lockIcon.getStyleClass().add("lock-icon");
        lockIcon.setScaleX(0.6);
        lockIcon.setScaleY(0.6);
        hint.setText(edu.linkup.utils.I18n.tr("lock.enter", "Введіть код-пароль"));
        hint.getStyleClass().add("lock-hint");
        HBox hintRow = new HBox(4, lockIcon, hint);
        hintRow.setAlignment(Pos.CENTER);

        dots.setAlignment(Pos.CENTER);
        dots.setMinHeight(18);
        renderDots();

        buildKeypad();

        Button logout = new Button(edu.linkup.utils.I18n.tr("lock.logout", "Вийти з акаунта"));
        logout.getStyleClass().add("lock-link");
        logout.setOnAction(e -> { if (!done && onLogout != null) onLogout.run(); });

        VBox content = new VBox(14, avatar, title, hintRow, dots, keypad, logout);
        content.setAlignment(Pos.CENTER);
        content.setPadding(new Insets(28, 34, 20, 34));

        card = new StackPane(glass, content);
        card.getStyleClass().add("lock-card");
        card.setMaxSize(330, Region.USE_PREF_SIZE);
        glass.setCornerRadius(30);
        glass.setBlurRadius(40);

        getChildren().addAll(background, shade, card);

        addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        sceneProperty().addListener((o, a, s) -> {
            if (s != null) Platform.runLater(() -> {
                applyCss();
                layout();
                glass.capture(background, card);
                requestFocus();
                playEntry();
            });
        });
    }

    // ───────────────────────── введення ─────────────────────────

    private void onKey(KeyEvent e) {
        if (done) return;
        KeyCode c = e.getCode();
        String t = e.getText();
        if (c.isDigitKey() && t != null && !t.isEmpty() && Character.isDigit(t.charAt(0))) { press(t.charAt(0)); e.consume(); }
        else if (c == KeyCode.BACK_SPACE) { backspace(); e.consume(); }
        else if (c == KeyCode.ENTER) { submit(); e.consume(); }
        else if (c == KeyCode.ESCAPE) { pin.setLength(0); renderDots(); e.consume(); }
    }

    private void press(char d) {
        if (busy || pin.length() >= MAX_LEN) return;
        pin.append(d);
        renderDots();
        Region last = (Region) dots.getChildren().get(pin.length() - 1);
        ScaleTransition pop = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, last);
        pop.setFromX(0.4); pop.setFromY(0.4); pop.setToX(1); pop.setToY(1);
        pop.setInterpolator(SPRING);
        pop.play();
    }

    private void backspace() {
        if (busy || pin.length() == 0) return;
        pin.setLength(pin.length() - 1);
        renderDots();
    }

    private void renderDots() {
        dots.getChildren().clear();
        int shown = Math.max(4, pin.length());
        for (int i = 0; i < shown; i++) {
            Region dot = new Region();
            dot.getStyleClass().add("lock-dot");
            if (i < pin.length()) dot.getStyleClass().add("lock-dot-on");
            dot.setMinSize(13, 13);
            dot.setMaxSize(13, 13);
            dots.getChildren().add(dot);
        }
    }

    private void buildKeypad() {
        String[][] rows = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"⌫", "0", "✓"}};
        for (String[] r : rows) {
            HBox row = new HBox(14);
            row.setAlignment(Pos.CENTER);
            for (String k : r) row.getChildren().add(key(k));
            keypad.getChildren().add(row);
        }
    }

    private Button key(String k) {
        Button b = new Button();
        b.getStyleClass().add("lock-key");
        b.setFocusTraversable(false);
        switch (k) {
            case "⌫" -> {
                b.setGraphic(icon(IC_BACKSPACE, "lock-key-icon", 0.75));
                b.getStyleClass().add("lock-key-flat");
                b.setOnAction(e -> backspace());
            }
            case "✓" -> {
                b.setGraphic(icon(IC_CHECK, "lock-key-icon-accent", 0.9));
                b.getStyleClass().add("lock-key-accent");
                b.setOnAction(e -> submit());
            }
            default -> {
                b.setText(k);
                b.setOnAction(e -> press(k.charAt(0)));
            }
        }
        b.setOnMousePressed(e -> {
            ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_PRESS, b);
            s.setToX(0.88); s.setToY(0.88);
            edu.linkup.utils.Motion.playExclusive(s);
        });
        b.setOnMouseReleased(e -> {
            ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, b);
            s.setToX(1); s.setToY(1);
            s.setInterpolator(SPRING);
            edu.linkup.utils.Motion.playExclusive(s);
        });
        return b;
    }

    // ───────────────────────── перевірка ─────────────────────────

    private void submit() {
        if (busy || done) return;
        if (pin.length() < 4) { shakeDots(edu.linkup.utils.I18n.tr("lock.min4", "Мінімум 4 цифри")); return; }
        busy = true;
        String attempt = pin.toString();
        hint.setText(edu.linkup.utils.I18n.tr("lock.checking", "Перевіряємо…"));
        new Thread(() -> {
            SupabaseService.PinCheck r = null;
            String err = null;
            try { r = supabaseService.verifyPin(attempt); } catch (Exception e) { err = e.getMessage(); }
            final SupabaseService.PinCheck res = r;
            final String ferr = err;
            Platform.runLater(() -> {
                busy = false;
                if (res != null && res.valid()) { unlock(); return; }
                pin.setLength(0);
                renderDots();
                if (res == null) {
                    // SESSION_INVALID обробляє App.forceRelogin (сервер завершив сеанси)
                    shakeDots(ferr != null && ferr.contains("SESSION_INVALID")
                            ? edu.linkup.utils.I18n.tr("lock.too_many_relogin", "Забагато спроб — увійдіть знову через пошту")
                            : edu.linkup.utils.I18n.tr("lock.no_server", "Немає зв'язку з сервером"));
                    return;
                }
                if (res.lockedUntil() != null && res.lockedUntil().isAfter(LocalDateTime.now())) {
                    startCountdown(res.lockedUntil());
                    shakeDots(null);
                    return;
                }
                shakeDots(res.attemptsLeft() > 0 && res.attemptsLeft() <= 5
                        ? edu.linkup.utils.I18n.f("lock.wrong_left", "Невірний PIN. Залишилось спроб: {0}", res.attemptsLeft())
                        : edu.linkup.utils.I18n.tr("lock.wrong", "Невірний PIN"));
            });
        }, "verify-pin").start();
    }

    private void startCountdown(LocalDateTime until) {
        if (countdown != null) countdown.stop();
        keypad.setDisable(true);
        countdown = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            long s = java.time.Duration.between(LocalDateTime.now(), until).getSeconds();
            if (s <= 0) {
                countdown.stop();
                keypad.setDisable(false);
                hint.setText(edu.linkup.utils.I18n.tr("lock.enter", "Введіть код-пароль"));
                hint.getStyleClass().remove("lock-hint-err");
            } else {
                hint.setText(String.format(edu.linkup.utils.I18n.tr("lock.wait", "Забагато спроб. Зачекайте %d:%02d"), s / 60, s % 60));
            }
        }));
        countdown.setCycleCount(Animation.INDEFINITE);
        countdown.play();
        long s = java.time.Duration.between(LocalDateTime.now(), until).getSeconds();
        hint.setText(String.format(edu.linkup.utils.I18n.tr("lock.wait", "Забагато спроб. Зачекайте %d:%02d"), Math.max(0, s) / 60, Math.max(0, s) % 60));
        if (!hint.getStyleClass().contains("lock-hint-err")) hint.getStyleClass().add("lock-hint-err");
    }

    private void shakeDots(String message) {
        if (message != null) {
            hint.setText(message);
            if (!hint.getStyleClass().contains("lock-hint-err")) hint.getStyleClass().add("lock-hint-err");
        }
        for (var n : dots.getChildren()) n.getStyleClass().add("lock-dot-err");
        TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_PRESS, dots);
        t.setFromX(0);
        t.setByX(10);
        t.setCycleCount(8);
        t.setAutoReverse(true);
        t.setOnFinished(e -> {
            dots.setTranslateX(0);
            for (var n : dots.getChildren()) n.getStyleClass().remove("lock-dot-err");
        });
        t.play();
    }

    private void unlock() {
        done = true;
        if (countdown != null) countdown.stop();
        hint.setText(edu.linkup.utils.I18n.tr("lock.welcome", "З поверненням"));
        hint.getStyleClass().remove("lock-hint-err");
        for (var n : dots.getChildren()) n.getStyleClass().add("lock-dot-ok");

        ScaleTransition grow = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, card);
        grow.setToX(1.08); grow.setToY(1.08);
        grow.setInterpolator(edu.linkup.utils.Motion.EASE_IN);
        FadeTransition fadeCard = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, card);
        fadeCard.setToValue(0);
        FadeTransition fadeAll = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, this);
        fadeAll.setDelay(Duration.millis(140));
        fadeAll.setToValue(0);
        ParallelTransition p = new ParallelTransition(grow, fadeCard, fadeAll);
        p.setDelay(Duration.millis(180));
        p.setOnFinished(e -> {
            if (getParent() instanceof Pane parent) parent.getChildren().remove(this);
            if (onUnlock != null) onUnlock.run();
        });
        p.play();
    }

    private void playEntry() {
        setOpacity(0);
        card.setScaleX(0.9);
        card.setScaleY(0.9);
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, this);
        f.setToValue(1);
        ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, card);
        s.setToX(1); s.setToY(1);
        s.setInterpolator(SPRING);
        new ParallelTransition(f, s).play();
    }

    // ───────────────────────── дрібниці ─────────────────────────

    private static SVGPath icon(String path, String cls, double scale) {
        SVGPath p = new SVGPath();
        p.setContent(path);
        p.getStyleClass().add(cls);
        p.setScaleX(scale);
        p.setScaleY(scale);
        return p;
    }

    private static StackPane avatar(User user, String name) {
        double r = 38;
        Circle ring = new Circle(r + 4);
        ring.getStyleClass().add("lock-avatar-ring");
        Circle bg = new Circle(r);
        bg.setFill(new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web("#a29bfe")), new Stop(1, Color.web("#6c5ce7"))));
        Label ini = new Label(name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase());
        ini.setStyle("-fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 30px;");
        Circle img = new Circle(r);
        img.setFill(Color.TRANSPARENT);
        if (user != null && user.getAvatarUrl() != null && !user.getAvatarUrl().isBlank()) {
            Image image = new Image(user.getAvatarUrl(), r * 4, r * 4, true, true, true);
            image.progressProperty().addListener((o, a, v) -> {
                if (v.doubleValue() >= 1 && !image.isError()) img.setFill(new ImagePattern(image));
            });
        }
        StackPane box = new StackPane(ring, bg, ini, img);
        box.setMaxSize((r + 4) * 2, (r + 4) * 2);
        return box;
    }
}
