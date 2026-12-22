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
    private static final String IC_LOCK = "M19.5 7.5L16.5 7.5L16.5 5.25A4.5 4.5 0 0 0 7.5 5.25L7.5 7.5L4.5 7.5A1.5 1.5 0 0 0 3 9L3 19.5A1.5 1.5 0 0 0 4.5 21L19.5 21A1.5 1.5 0 0 0 21 19.5L21 9A1.5 1.5 0 0 0 19.5 7.5ZM9 5.25A3 3 0 0 1 15 5.25L15 7.5L9 7.5ZM19.5 19.5L4.5 19.5L4.5 9L19.5 9L19.5 19.5Z";
    private static final String IC_BACKSPACE = "M20.25 3.75L6.42 3.75A1.51 1.51 0 0 0 5.14 4.48L0.86 11.61A0.75 0.75 0 0 0 0.86 12.39L5.14 19.52A1.51 1.51 0 0 0 6.42 20.25L20.25 20.25A1.5 1.5 0 0 0 21.75 18.75L21.75 5.25A1.5 1.5 0 0 0 20.25 3.75ZM20.25 18.75L6.42 18.75L2.37 12L6.42 5.25L20.25 5.25ZM9.97 13.72L11.69 12L9.97 10.28A0.75 0.75 0 0 1 11.03 9.22L12.75 10.94L14.47 9.22A0.75 0.75 0 0 1 15.53 10.28L13.81 12L15.53 13.72A0.75 0.75 0 0 1 14.47 14.78L12.75 13.06L11.03 14.78A0.75 0.75 0 0 1 9.97 13.72Z";
    private static final String IC_CHECK = "M21.53 7.28L9.53 19.28A0.75 0.75 0 0 1 8.47 19.28L3.22 14.03A0.75 0.75 0 0 1 4.28 12.97L9 17.69L20.47 6.22A0.75 0.75 0 0 1 21.53 7.28Z";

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

        getChildren().addAll(background, shade, card);

        addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        sceneProperty().addListener((o, a, s) -> {
            if (s != null) Platform.runLater(() -> {
                applyCss();
                layout();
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
        Squircle ring = new Squircle(r + 4);
        ring.getStyleClass().add("lock-avatar-ring");
        Squircle bg = new Squircle(r);
        bg.setFill(new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web(edu.linkup.utils.Design.ACCENT)), new Stop(1, Color.web(edu.linkup.utils.Design.ACCENT))));
        Label ini = new Label(name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase());
        ini.setStyle("-fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 30px;");
        Squircle img = new Squircle(r);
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
