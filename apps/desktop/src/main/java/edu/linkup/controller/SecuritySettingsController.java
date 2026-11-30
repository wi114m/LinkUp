package edu.linkup.controller;

import edu.linkup.model.User;
import edu.linkup.utils.AppLockManager;
import edu.linkup.utils.EdgeFunctionClient;
import edu.linkup.utils.GlassPane;
import edu.linkup.utils.LanguageManager;
import edu.linkup.utils.SupabaseService;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.layout.*;
import javafx.scene.paint.*;
import javafx.scene.shape.Circle;
import javafx.scene.shape.SVGPath;
import javafx.util.Duration;

import java.net.URL;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Consumer;

/**
 * Вікно "Конфіденційність і безпека".
 * Головна сторінка — список розділів зі станом; кожен розділ відкривається окремою сторінкою зі зсувом:
 *  • Хмарний пароль (другий крок входу після коду з пошти, скидання — через 7 днів)
 *  • Код-пароль (PIN при запуску і після бездіяльності)
 *  • Активні сеанси (завершення окремого пристрою або всіх інших)
 *  • Останній візит і онлайн (усі / мої контакти / ніхто)
 *  • Заблоковані користувачі
 */
public class SecuritySettingsController implements Initializable {

    @FXML private StackPane rootPane;
    @FXML private StackPane card;
    @FXML private GlassPane glass;
    @FXML private VBox modalContent;
    @FXML private StackPane btnBack;
    @FXML private SVGPath headerIcon;
    @FXML private Label lblTitle;
    @FXML private Label lblSubtitle;
    @FXML private StackPane pageHost;
    @FXML private Label flashLabel;

    // ── Іконки ──
    private static final String IC_SHIELD = "M12 1L3 5v6c0 5.55 3.84 10.74 9 12 5.16-1.26 9-6.45 9-12V5l-9-4zm0 10.99h7c-.53 4.12-3.28 7.79-7 8.94V12H5V6.3l7-3.11v8.8z";
    private static final String IC_KEY = "M12.65 10C11.83 7.67 9.61 6 7 6c-3.31 0-6 2.69-6 6s2.69 6 6 6c2.61 0 4.83-1.67 5.65-4H17v4h4v-4h2v-4H12.65zM7 14c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2z";
    private static final String IC_LOCK = "M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zm-6 9c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2zm3.1-9H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z";
    private static final String IC_DEVICES = "M4 6h18V4H4c-1.1 0-2 .9-2 2v11H0v3h14v-3H4V6zm19 2h-6c-.55 0-1 .45-1 1v10c0 .55.45 1 1 1h6c.55 0 1-.45 1-1V9c0-.55-.45-1-1-1zm-1 9h-4v-7h4v7z";
    private static final String IC_MONITOR = "M21 2H3c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h7v2H8v2h8v-2h-2v-2h7c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm0 14H3V4h18v12z";
    private static final String IC_PHONE = "M16 1H8C6.34 1 5 2.34 5 4v16c0 1.66 1.34 3 3 3h8c1.66 0 3-1.34 3-3V4c0-1.66-1.34-3-3-3zm-2 20h-4v-1h4v1zm3.25-3H6.75V4h10.5v14z";
    private static final String IC_EYE = "M12 4.5C7 4.5 2.73 7.61 1 12c1.73 4.39 6 7.5 11 7.5s9.27-3.11 11-7.5c-1.73-4.39-6-7.5-11-7.5zM12 17c-2.76 0-5-2.24-5-5s2.24-5 5-5 5 2.24 5 5-2.24 5-5 5zm0-8c-1.66 0-3 1.34-3 3s1.34 3 3 3 3-1.34 3-3-1.34-3-3-3z";
    private static final String IC_EYE_OFF = "M12 7c2.76 0 5 2.24 5 5 0 .65-.13 1.26-.36 1.83l2.92 2.92c1.51-1.26 2.7-2.89 3.43-4.75-1.73-4.39-6-7.5-11-7.5-1.4 0-2.74.25-3.98.7l2.16 2.16C10.74 7.13 11.35 7 12 7zM2 4.27l2.28 2.28.46.46C3.08 8.3 1.78 10.02 1 12c1.73 4.39 6 7.5 11 7.5 1.55 0 3.03-.3 4.38-.84l.42.42L19.73 22 21 20.73 3.27 3 2 4.27zM7.53 9.8l1.55 1.55c-.05.21-.08.43-.08.65 0 1.66 1.34 3 3 3 .22 0 .44-.03.65-.08l1.55 1.55c-.67.33-1.41.53-2.2.53-2.76 0-5-2.24-5-5 0-.79.2-1.53.53-2.2zm4.31-.78l3.15 3.15.02-.16c0-1.66-1.34-3-3-3l-.17.01z";
    private static final String IC_BLOCK = "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zM4 12c0-4.42 3.58-8 8-8 1.85 0 3.55.63 4.9 1.69L5.69 16.9C4.63 15.55 4 13.85 4 12zm8 8c-1.85 0-3.55-.63-4.9-1.69L18.31 7.1C19.37 8.45 20 10.15 20 12c0 4.42-3.58 8-8 8z";
    private static final String IC_CHEVRON = "M10 6L8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z";
    private static final String IC_CHECK = "M9 16.17L4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z";
    private static final String IC_INFO = "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm1 15h-2v-6h2v6zm0-8h-2V7h2v2z";
    private static final String IC_WARN = "M1 21h22L12 2 1 21zm12-3h-2v-2h2v2zm0-4h-2v-4h2v4z";
    private static final String IC_MAIL = "M20 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zm0 4l-8 5-8-5V6l8 5 8-5v2z";

    private static final Interpolator SPRING = edu.linkup.utils.Motion.SPRING;
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm");

    private final SupabaseService supabaseService = new SupabaseService();

    private Runnable onCloseCallback;
    private Runnable onLockNow;
    private User me;
    private SupabaseService.SecurityStatus status;
    private Integer sessionsCount;
    private Integer blockedCount;

    /** Стек сторінок: [0] — головна. Кожен запис: вузол сторінки + шапка. */
    private record Page(Node node, String title, String subtitle, String icon, Runnable refresh) { }
    private final Deque<Page> pages = new ArrayDeque<>();
    private boolean closing = false;

    @Override
    public void initialize(URL location, ResourceBundle resources) { }

    /** Сумісність зі старим викликом. */
    public void setup(Runnable onCloseCallback) {
        setup(null, onCloseCallback, null);
    }

    public void setup(User me, Runnable onCloseCallback, Runnable onLockNow) {
        this.me = me;
        this.onCloseCallback = onCloseCallback;
        this.onLockNow = onLockNow;

        rootPane.setOnMouseClicked(e -> { if (e.getTarget() == rootPane) closeSettings(); });
        rootPane.setOnKeyPressed(e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                if (pages.size() > 1) onBack(); else closeSettings();
            }
        });

        Page main = new Page(buildMainPage(), tr("security.title", "Конфіденційність і безпека"),
                tr("security.subtitle", "Захист акаунта та приватність"), IC_SHIELD, null);
        pages.push(main);
        pageHost.getChildren().setAll(main.node());
        applyHeader(main, false);
        playEntry();
        reloadStatus();
    }

    /** Розмитий знімок головного вікна (знімаємо з картки в кінцевому положенні). */
    public void captureGlass(Node source) {
        if (glass == null || source == null) return;
        Platform.runLater(() -> {
            double sx = card.getScaleX(), sy = card.getScaleY(), ty = card.getTranslateY();
            card.setScaleX(1); card.setScaleY(1); card.setTranslateY(0);
            rootPane.applyCss();
            rootPane.layout();
            glass.capture(source, rootPane);
            card.setScaleX(sx); card.setScaleY(sy); card.setTranslateY(ty);
        });
    }

    private static String tr(String key, String fallback) {
        String v = LanguageManager.getInstance().getString(key);
        return (v == null || v.isBlank() || v.equals(key)) ? fallback : v;
    }

    // ═════════════════════════════ дані ═════════════════════════════

    private void reloadStatus() {
        new Thread(() -> {
            SupabaseService.SecurityStatus st = null;
            int sc = -1, bc = -1;
            try { st = supabaseService.getSecurityStatus(); } catch (Exception e) { System.err.println("[security-status] " + e.getMessage()); }
            try { sc = supabaseService.getSessions().size(); } catch (Exception ignored) { }
            try { bc = supabaseService.getBlockedUsers().size(); } catch (Exception ignored) { }
            final SupabaseService.SecurityStatus fst = st;
            final int fsc = sc, fbc = bc;
            Platform.runLater(() -> {
                if (fst != null) status = fst;
                sessionsCount = fsc >= 0 ? fsc : null;
                blockedCount = fbc >= 0 ? fbc : null;
                refreshMainPage();
            });
        }, "security-status").start();
    }

    // ═════════════════════════════ головна ═════════════════════════════

    private VBox mainList;
    private ScrollPane mainScroll;

    private Node buildMainPage() {
        mainList = new VBox(18);
        mainList.getStyleClass().add("sec-page");
        fillMainList();
        mainScroll = scroll(mainList);
        return mainScroll;
    }

    private void refreshMainPage() {
        if (mainList == null) return;
        fillMainList();
        if (pages.size() == 1) cascade(mainList.getChildren(), 0);
    }

    private void fillMainList() {
        mainList.getChildren().clear();

        boolean loaded = status != null;
        String tfText = !loaded ? "…" : status.twoFactorEnabled()
                ? (status.twoFactorResetAt() != null ? tr("security.tf_reset_pending", "Заплановано скидання") : tr("security.on", "Увімкнено"))
                : tr("security.off", "Вимкнено");
        String tfCls = !loaded ? null : status.twoFactorEnabled() ? (status.twoFactorResetAt() != null ? "sec-state-warn" : "sec-state-on") : "sec-state-off";

        String pinText = !loaded ? "…" : status.appLockEnabled()
                ? tr("security.on", "Увімкнено") + " · " + autoLockText(AppLockManager.getAutoLockMinutes(myId()))
                : tr("security.off", "Вимкнено");
        String pinCls = !loaded ? null : status.appLockEnabled() ? "sec-state-on" : "sec-state-off";

        String sessText = sessionsCount == null ? "…" : sessionsCount + " " + plural(sessionsCount,
                tr("security.device_1", "пристрій"), tr("security.device_2", "пристрої"), tr("security.device_5", "пристроїв"));
        String privText = !loaded ? "…" : privacyLabel(status.lastSeenPrivacy());
        String blockedText = blockedCount == null ? "…" : blockedCount == 0 ? tr("security.nobody_blocked", "Нікого")
                : blockedCount + " " + plural(blockedCount, tr("security.user_1", "користувач"), tr("security.user_2", "користувачі"), tr("security.user_5", "користувачів"));

        VBox login = section(tr("security.section_login", "Вхід і захист"),
                navRow(IC_KEY, "sec-chip-violet", tr("security.cloud_password", "Хмарний пароль"), tfText, tfCls, this::openTwoFactorPage),
                navRow(IC_LOCK, "sec-chip-blue", tr("security.passcode", "Код-пароль"), pinText, pinCls, this::openPinPage),
                navRow(IC_DEVICES, "sec-chip-green", tr("security.sessions", "Активні сеанси"), sessText, null, this::openSessionsPage));

        VBox privacy = section(tr("security.section_privacy", "Приватність"),
                navRow(IC_EYE, "sec-chip-orange", tr("security.last_seen", "Останній візит і онлайн"), privText, null, this::openPrivacyPage),
                navRow(IC_BLOCK, "sec-chip-red", tr("security.blocked", "Заблоковані"), blockedText, null, this::openBlockedPage));

        Node tip = infoCard(IC_MAIL, tr("security.tip_title", "Вхід завжди через пошту"),
                tr("security.tip_text", "Кожен новий вхід підтверджується кодом з вашої пошти. Хмарний пароль додає другий крок — тоді доступу до пошти недостатньо, щоб увійти."),
                "sec-info");

        mainList.getChildren().addAll(login, privacy, tip);
    }

    // ═════════════════════════════ хмарний пароль ═════════════════════════════

    private void openTwoFactorPage() {
        push(tr("security.cloud_password", "Хмарний пароль"), tr("security.tf_sub", "Другий крок під час входу"), IC_KEY, this::buildTwoFactorPage);
    }

    private Node buildTwoFactorPage() {
        VBox page = new VBox(14);
        page.getStyleClass().add("sec-page");
        if (status == null) { page.getChildren().add(loading()); return scroll(page); }

        if (!status.twoFactorEnabled()) {
            page.getChildren().add(hero(IC_KEY, "sec-chip-violet",
                    tr("security.tf_off_title", "Додатковий захист входу"),
                    tr("security.tf_off_text", "Після коду з пошти LinkUp попросить цей пароль на кожному новому пристрої. Не використовуйте той самий пароль, що й від пошти.")));

            PwField pw = new PwField(tr("security.tf_new", "Новий пароль (мінімум 6 символів)"));
            PwField pw2 = new PwField(tr("security.tf_repeat", "Повторіть пароль"));
            TextField hint = field(tr("security.tf_hint", "Підказка (необов'язково)"));
            Label msg = message();
            Button enable = primary(tr("security.tf_enable", "Увімкнути хмарний пароль"));
            enable.setOnAction(e -> {
                String a = pw.getText(), b = pw2.getText(), h = hint.getText() == null ? "" : hint.getText().trim();
                if (a.length() < 6) { error(msg, tr("security.err_short", "Мінімум 6 символів")); shake(pw); return; }
                if (!a.equals(b)) { error(msg, tr("security.err_mismatch", "Паролі не збігаються")); shake(pw2); return; }
                if (!h.isEmpty() && h.equalsIgnoreCase(a)) { error(msg, tr("security.err_hint", "Підказка не може збігатися з паролем")); shake(hint); return; }
                run(enable, () -> supabaseService.enableTwoFactor(a, h.isEmpty() ? null : h), () -> {
                    flash(tr("security.tf_enabled", "Хмарний пароль увімкнено"), true);
                    reloadAndRefresh();
                }, msg);
            });
            page.getChildren().addAll(card(pw, pw2, hint), msg, enable);
        } else {
            page.getChildren().add(statusCard(IC_CHECK, "sec-state-card-on",
                    tr("security.tf_on_title", "Хмарний пароль увімкнено"),
                    status.twoFactorHint() != null
                            ? tr("security.tf_hint_is", "Підказка") + ": " + status.twoFactorHint()
                            : tr("security.tf_on_text", "LinkUp попросить його після коду з пошти на новому пристрої.")));

            if (status.twoFactorResetAt() != null) {
                Button cancel = ghost(tr("security.tf_cancel_reset", "Скасувати скидання"));
                Label msg = message();
                cancel.setOnAction(e -> run(cancel, supabaseService::cancelTwoFactorReset, () -> {
                    flash(tr("security.tf_reset_cancelled", "Скидання скасовано"), true);
                    reloadAndRefresh();
                }, msg));
                VBox warn = new VBox(10, infoCard(IC_WARN, tr("security.tf_reset_title", "Заплановано скидання пароля"),
                        tr("security.tf_reset_text", "Хтось запросив скидання під час входу. Пароль буде вимкнено") + " "
                                + status.twoFactorResetAt().format(DATE_TIME_FMT) + ". "
                                + tr("security.tf_reset_hint", "Якщо це були не ви — скасуйте."), "sec-warn"), cancel, msg);
                page.getChildren().add(warn);
            }

            // Зміна пароля
            PwField cur = new PwField(tr("security.tf_current", "Поточний пароль"));
            PwField nw = new PwField(tr("security.tf_new", "Новий пароль (мінімум 6 символів)"));
            PwField nw2 = new PwField(tr("security.tf_repeat", "Повторіть пароль"));
            TextField hint = field(tr("security.tf_hint_new", "Нова підказка (необов'язково)"));
            if (status.twoFactorHint() != null) hint.setText(status.twoFactorHint());
            Label changeMsg = message();
            Button change = primary(tr("security.tf_change", "Змінити пароль"));
            change.setOnAction(e -> {
                if (cur.getText().isEmpty()) { error(changeMsg, tr("security.err_current", "Введіть поточний пароль")); shake(cur); return; }
                if (nw.getText().length() < 6) { error(changeMsg, tr("security.err_short", "Мінімум 6 символів")); shake(nw); return; }
                if (!nw.getText().equals(nw2.getText())) { error(changeMsg, tr("security.err_mismatch", "Паролі не збігаються")); shake(nw2); return; }
                String h = hint.getText() == null ? "" : hint.getText().trim();
                run(change, () -> supabaseService.changeTwoFactor(cur.getText(), nw.getText(), h), () -> {
                    flash(tr("security.tf_changed", "Пароль змінено"), true);
                    reloadAndRefresh();
                }, changeMsg);
            });
            VBox changeBox = collapsible(tr("security.tf_change", "Змінити пароль"), IC_KEY, new VBox(10, card(cur, nw, nw2, hint), changeMsg, change));

            // Вимкнення
            PwField off = new PwField(tr("security.tf_current", "Поточний пароль"));
            Label offMsg = message();
            Button disable = danger(tr("security.tf_disable", "Вимкнути хмарний пароль"));
            disable.setOnAction(e -> {
                if (off.getText().isEmpty()) { error(offMsg, tr("security.err_current", "Введіть поточний пароль")); shake(off); return; }
                run(disable, () -> supabaseService.disableTwoFactor(off.getText()), () -> {
                    flash(tr("security.tf_disabled", "Хмарний пароль вимкнено"), true);
                    reloadAndRefresh();
                }, offMsg);
            });
            VBox offBox = collapsible(tr("security.tf_disable_short", "Вимкнути"), IC_BLOCK, new VBox(10, card(off), offMsg, disable));

            page.getChildren().addAll(changeBox, offBox,
                    infoCard(IC_INFO, tr("security.tf_forgot_title", "Забули пароль?"),
                            tr("security.tf_forgot_text", "На екрані входу натисніть «Забули пароль?» — його буде скинуто через 7 днів, якщо за цей час ніхто не введе правильний пароль."),
                            "sec-info"));
        }
        return scroll(page);
    }

    // ═════════════════════════════ код-пароль ═════════════════════════════

    private void openPinPage() {
        push(tr("security.passcode", "Код-пароль"), tr("security.pin_sub", "PIN для відкриття LinkUp"), IC_LOCK, this::buildPinPage);
    }

    private Node buildPinPage() {
        VBox page = new VBox(14);
        page.getStyleClass().add("sec-page");
        if (status == null) { page.getChildren().add(loading()); return scroll(page); }

        if (!status.appLockEnabled()) {
            page.getChildren().add(hero(IC_LOCK, "sec-chip-blue",
                    tr("security.pin_off_title", "Замок на застосунок"),
                    tr("security.pin_off_text", "LinkUp попросить PIN під час запуску та після бездіяльності. Навіть якщо хтось сяде за ваш комп'ютер, чати залишаться закритими.")));
            TextField pin = pinField(tr("security.pin_new", "Новий PIN (4–8 цифр)"));
            TextField pin2 = pinField(tr("security.pin_repeat", "Повторіть PIN"));
            Label msg = message();
            Button enable = primary(tr("security.pin_enable", "Увімкнути код-пароль"));
            enable.setOnAction(e -> {
                String a = pin.getText(), b = pin2.getText();
                if (!a.matches("\\d{4,8}")) { error(msg, tr("security.err_pin_format", "PIN — від 4 до 8 цифр")); shake(pin); return; }
                if (!a.equals(b)) { error(msg, tr("security.err_pin_mismatch", "PIN-коди не збігаються")); shake(pin2); return; }
                run(enable, () -> supabaseService.setAppLockPin(a, null), () -> {
                    if (me != null) me.setAppLockEnabled(true);
                    flash(tr("security.pin_enabled", "Код-пароль увімкнено"), true);
                    reloadAndRefresh();
                }, msg);
            });
            page.getChildren().addAll(card(pin, pin2), msg, enable);
        } else {
            page.getChildren().add(statusCard(IC_CHECK, "sec-state-card-on",
                    tr("security.pin_on_title", "Код-пароль увімкнено"),
                    tr("security.pin_on_text", "PIN знадобиться під час запуску LinkUp і після бездіяльності.")));

            // Автоблокування
            HBox options = new HBox(6);
            options.getStyleClass().add("sec-segmented");
            int current = AppLockManager.getAutoLockMinutes(myId());
            ToggleGroup group = new ToggleGroup();
            for (int m : AppLockManager.AUTOLOCK_OPTIONS) {
                ToggleButton b = new ToggleButton(autoLockText(m));
                b.getStyleClass().add("sec-segment");
                b.setToggleGroup(group);
                b.setSelected(m == current);
                b.setMaxWidth(Double.MAX_VALUE);
                HBox.setHgrow(b, Priority.ALWAYS);
                b.setOnAction(e -> {
                    if (!b.isSelected()) { b.setSelected(true); return; }
                    AppLockManager.setAutoLockMinutes(myId(), m);
                    flash(tr("security.autolock_saved", "Автоблокування") + ": " + autoLockText(m), true);
                    refreshMainPage();
                });
                options.getChildren().add(b);
            }
            VBox autoLock = new VBox(8, caption(tr("security.autolock", "Автоблокування після бездіяльності")), options);

            Button lockNow = ghost(tr("security.lock_now", "Заблокувати зараз"));
            lockNow.setGraphic(icon(IC_LOCK, "sec-btn-icon", 0.65));
            lockNow.setOnAction(e -> {
                if (onLockNow == null) return;
                closeSettings();
                PauseTransition p = new PauseTransition(Duration.millis(260));
                p.setOnFinished(ev -> onLockNow.run());
                p.play();
            });
            lockNow.setMaxWidth(Double.MAX_VALUE);

            boolean fresh = status.freshSession();
            // Зміна PIN
            TextField cur = pinField(tr("security.pin_current", "Поточний PIN"));
            TextField nw = pinField(tr("security.pin_new", "Новий PIN (4–8 цифр)"));
            TextField nw2 = pinField(tr("security.pin_repeat", "Повторіть PIN"));
            Label changeMsg = message();
            Button change = primary(tr("security.pin_change", "Змінити PIN"));
            change.setOnAction(e -> {
                if (!fresh && cur.getText().isEmpty()) { error(changeMsg, tr("security.err_pin_current", "Введіть поточний PIN")); shake(cur); return; }
                if (!nw.getText().matches("\\d{4,8}")) { error(changeMsg, tr("security.err_pin_format", "PIN — від 4 до 8 цифр")); shake(nw); return; }
                if (!nw.getText().equals(nw2.getText())) { error(changeMsg, tr("security.err_pin_mismatch", "PIN-коди не збігаються")); shake(nw2); return; }
                String c = cur.getText().isEmpty() ? null : cur.getText();
                run(change, () -> supabaseService.setAppLockPin(nw.getText(), c), () -> {
                    flash(tr("security.pin_changed", "PIN змінено"), true);
                    reloadAndRefresh();
                }, changeMsg);
            });
            VBox changeContent = fresh ? new VBox(10, card(nw, nw2), freshNote(), changeMsg, change)
                                       : new VBox(10, card(cur, nw, nw2), changeMsg, change);
            VBox changeBox = collapsible(tr("security.pin_change", "Змінити PIN"), IC_LOCK, changeContent);

            // Вимкнення
            TextField off = pinField(tr("security.pin_current", "Поточний PIN"));
            Label offMsg = message();
            Button disable = danger(tr("security.pin_disable", "Вимкнути код-пароль"));
            disable.setOnAction(e -> {
                if (!fresh && off.getText().isEmpty()) { error(offMsg, tr("security.err_pin_current", "Введіть поточний PIN")); shake(off); return; }
                String c = off.getText().isEmpty() ? null : off.getText();
                run(disable, () -> supabaseService.disableAppLock(c), () -> {
                    if (me != null) me.setAppLockEnabled(false);
                    flash(tr("security.pin_disabled", "Код-пароль вимкнено"), true);
                    reloadAndRefresh();
                }, offMsg);
            });
            VBox offContent = fresh ? new VBox(10, freshNote(), offMsg, disable) : new VBox(10, card(off), offMsg, disable);
            VBox offBox = collapsible(tr("security.tf_disable_short", "Вимкнути"), IC_BLOCK, offContent);

            page.getChildren().addAll(autoLock, lockNow, changeBox, offBox,
                    infoCard(IC_INFO, tr("security.pin_forgot_title", "Забули PIN?"),
                            tr("security.pin_forgot_text", "На екрані блокування натисніть «Вийти» і увійдіть знову через пошту — протягом 15 хвилин після входу PIN можна змінити без старого. Після 10 невдалих спроб LinkUp виходить з усіх сеансів."),
                            "sec-info"));
        }
        return scroll(page);
    }

    private Node freshNote() {
        Label l = new Label(tr("security.pin_fresh", "Ви щойно увійшли через пошту — старий PIN не потрібен."));
        l.getStyleClass().add("sec-note");
        l.setWrapText(true);
        return l;
    }

    // ═════════════════════════════ сеанси ═════════════════════════════

    private void openSessionsPage() {
        push(tr("security.sessions", "Активні сеанси"), tr("security.sessions_sub", "Пристрої, де ви увійшли"), IC_DEVICES, this::buildSessionsPage);
    }

    private Node buildSessionsPage() {
        VBox page = new VBox(14);
        page.getStyleClass().add("sec-page");
        page.getChildren().add(loading());
        new Thread(() -> {
            List<SupabaseService.DeviceSession> list;
            String err = null;
            try { list = supabaseService.getSessions(); } catch (Exception e) { list = List.of(); err = e.getMessage(); }
            final List<SupabaseService.DeviceSession> res = list;
            final String ferr = err;
            Platform.runLater(() -> fillSessions(page, res, ferr));
        }, "sessions").start();
        return scroll(page);
    }

    private void fillSessions(VBox page, List<SupabaseService.DeviceSession> list, String err) {
        page.getChildren().clear();
        if (err != null) { page.getChildren().add(infoCard(IC_WARN, tr("security.err_load", "Не вдалося завантажити"), err, "sec-warn")); return; }

        SupabaseService.DeviceSession current = list.stream().filter(SupabaseService.DeviceSession::current).findFirst().orElse(null);
        List<SupabaseService.DeviceSession> others = list.stream().filter(s -> !s.current()).toList();

        if (current != null) {
            page.getChildren().add(section(tr("security.this_device", "Цей пристрій"), sessionRow(current, page)));
        }
        if (!others.isEmpty()) {
            Node[] rows = others.stream().map(s -> sessionRow(s, page)).toArray(Node[]::new);
            page.getChildren().add(section(tr("security.other_sessions", "Інші сеанси"), rows));

            Button all = danger(tr("security.terminate_others", "Завершити всі інші сеанси"));
            Label msg = message();
            final boolean[] armed = {false};
            all.setOnAction(e -> {
                if (!armed[0]) {
                    armed[0] = true;
                    all.setText(tr("security.confirm_terminate", "Натисніть ще раз, щоб підтвердити"));
                    PauseTransition reset = new PauseTransition(Duration.seconds(3));
                    reset.setOnFinished(ev -> { armed[0] = false; all.setText(tr("security.terminate_others", "Завершити всі інші сеанси")); });
                    reset.play();
                    return;
                }
                run(all, supabaseService::logoutOtherSessions, () -> {
                    flash(tr("security.others_terminated", "Інші сеанси завершено"), true);
                    sessionsCount = 1;
                    refreshMainPage();
                    Page top = pages.peek();
                    if (top != null && top.refresh() != null) top.refresh().run();
                }, msg);
            });
            page.getChildren().addAll(all, msg);
        } else {
            page.getChildren().add(infoCard(IC_CHECK, tr("security.only_this", "Лише цей пристрій"),
                    tr("security.only_this_text", "Ви не входили в LinkUp на інших пристроях."), "sec-info"));
        }
        cascade(page.getChildren(), 0);
    }

    private Node sessionRow(SupabaseService.DeviceSession s, VBox page) {
        String info = s.deviceInfo() != null ? s.deviceInfo() : "LinkUp";
        boolean phone = info.toLowerCase().contains("qr") || info.toLowerCase().contains("android") || info.toLowerCase().contains("ios");
        StackPane chip = chip(phone ? IC_PHONE : IC_MONITOR, s.current() ? "sec-chip-green" : "sec-chip-gray");

        String name = info.replaceFirst("^LinkUp Desktop · ", "").replaceFirst("^LinkUp Desktop", "LinkUp Desktop");
        Label title = new Label(name);
        title.getStyleClass().add("sec-row-title");
        title.setMinWidth(0);
        String when = s.current() ? tr("security.online_now", "в мережі зараз")
                : tr("security.last_active", "активність") + ": " + relative(s.lastUsedAt());
        String since = s.createdAt() != null ? " · " + tr("security.signed_in", "вхід") + " " + s.createdAt().format(DATE_FMT) : "";
        Label sub = new Label(when + since);
        sub.getStyleClass().addAll("sec-row-sub", s.current() ? "sec-state-on" : "sec-row-sub");
        VBox texts = new VBox(2, title, sub);
        texts.setMinWidth(0);
        HBox.setHgrow(texts, Priority.ALWAYS);

        HBox row = new HBox(12, chip, texts);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("sec-row");
        if (!s.current()) {
            Button end = new Button(tr("security.terminate", "Завершити"));
            end.getStyleClass().add("sec-small-danger");
            end.setOnAction(e -> {
                end.setDisable(true);
                new Thread(() -> {
                    String err = null;
                    try { supabaseService.revokeSession(s.id()); } catch (Exception ex) { err = ex.getMessage(); }
                    final String ferr = err;
                    Platform.runLater(() -> {
                        if (ferr != null) { end.setDisable(false); flash(ferr, false); return; }
                        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, row);
                        f.setToValue(0);
                        f.setOnFinished(ev -> {
                            if (row.getParent() instanceof Pane p) p.getChildren().remove(row);
                            if (sessionsCount != null) sessionsCount = Math.max(1, sessionsCount - 1);
                            refreshMainPage();
                        });
                        f.play();
                        flash(tr("security.session_terminated", "Сеанс завершено"), true);
                    });
                }, "revoke-session").start();
            });
            row.getChildren().add(end);
        } else {
            Label badge = new Label(tr("security.current", "поточний"));
            badge.getStyleClass().add("sec-badge");
            row.getChildren().add(badge);
        }
        return row;
    }

    // ═════════════════════════════ приватність ═════════════════════════════

    private void openPrivacyPage() {
        push(tr("security.last_seen", "Останній візит і онлайн"), tr("security.privacy_sub", "Хто бачить, що ви в мережі"), IC_EYE, this::buildPrivacyPage);
    }

    private Node buildPrivacyPage() {
        VBox page = new VBox(14);
        page.getStyleClass().add("sec-page");
        if (status == null) { page.getChildren().add(loading()); return scroll(page); }

        page.getChildren().add(hero(IC_EYE, "sec-chip-orange",
                tr("security.privacy_title", "Хто бачить ваш онлайн"),
                tr("security.privacy_text", "Від цього залежить, чи бачать інші позначку «у мережі» у вашому профілі, шапці чату та списку учасників.")));

        VBox options = new VBox(4);
        options.getStyleClass().add("sec-card-box");
        String[][] values = {
                {"everybody", tr("security.priv_everybody", "Усі"), tr("security.priv_everybody_d", "Будь-хто в LinkUp")},
                {"contacts", tr("security.priv_contacts", "Мої контакти"), tr("security.priv_contacts_d", "Лише ті, з ким у вас є особистий чат")},
                {"nobody", tr("security.priv_nobody", "Ніхто"), tr("security.priv_nobody_d", "Ніхто не бачитиме, що ви в мережі")},
        };
        List<HBox> rows = new ArrayList<>();
        for (String[] v : values) {
            SVGPath tick = icon(IC_CHECK, "sec-radio-tick", 0.55);
            StackPane radio = new StackPane(tick);
            radio.getStyleClass().add("sec-radio");
            radio.setMinSize(22, 22);
            radio.setMaxSize(22, 22);
            Label t = new Label(v[1]);
            t.getStyleClass().add("sec-row-title");
            Label d = new Label(v[2]);
            d.getStyleClass().add("sec-row-sub");
            VBox texts = new VBox(1, t, d);
            HBox.setHgrow(texts, Priority.ALWAYS);
            HBox row = new HBox(12, texts, radio);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("sec-option");
            row.setUserData(v[0]);
            rows.add(row);
            options.getChildren().add(row);
        }
        Consumer<String> select = value -> {
            for (HBox r : rows) {
                boolean on = value.equals(r.getUserData());
                r.getStyleClass().remove("sec-option-on");
                Node radio = r.getChildren().get(1);
                radio.getStyleClass().remove("sec-radio-on");
                if (on) { r.getStyleClass().add("sec-option-on"); radio.getStyleClass().add("sec-radio-on"); }
            }
        };
        select.accept(status.lastSeenPrivacy());
        for (HBox r : rows) {
            r.setOnMouseClicked(e -> {
                String value = (String) r.getUserData();
                if (value.equals(status.lastSeenPrivacy())) return;
                String prev = status.lastSeenPrivacy();
                select.accept(value);
                ScaleTransition pop = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, r.getChildren().get(1));
                pop.setFromX(0.7); pop.setFromY(0.7); pop.setToX(1); pop.setToY(1);
                pop.setInterpolator(SPRING);
                pop.play();
                new Thread(() -> {
                    String err = null;
                    try { supabaseService.setLastSeenPrivacy(value); } catch (Exception ex) { err = ex.getMessage(); }
                    final String ferr = err;
                    Platform.runLater(() -> {
                        if (ferr != null) { select.accept(prev); flash(tr("security.err_save", "Не вдалося зберегти"), false); return; }
                        status = withPrivacy(status, value);
                        flash(tr("security.saved", "Збережено"), true);
                        refreshMainPage();
                    });
                }, "set-privacy").start();
            });
        }
        page.getChildren().addAll(options, infoCard(IC_INFO, tr("security.privacy_note_title", "Як це працює"),
                tr("security.privacy_note", "Налаштування застосовується на сервері: приховані статуси не потрапляють навіть у відповіді для інших застосунків."),
                "sec-info"));
        return scroll(page);
    }

    private static SupabaseService.SecurityStatus withPrivacy(SupabaseService.SecurityStatus s, String v) {
        return new SupabaseService.SecurityStatus(s.twoFactorEnabled(), s.twoFactorHint(), s.twoFactorResetAt(),
                s.appLockEnabled(), v, s.freshSession());
    }

    // ═════════════════════════════ заблоковані ═════════════════════════════

    private void openBlockedPage() {
        push(tr("security.blocked", "Заблоковані"), tr("security.blocked_sub", "Вони не можуть вам писати"), IC_BLOCK, this::buildBlockedPage);
    }

    private Node buildBlockedPage() {
        VBox page = new VBox(14);
        page.getStyleClass().add("sec-page");
        page.getChildren().add(loading());
        new Thread(() -> {
            List<User> users = supabaseService.getBlockedUsers();
            Platform.runLater(() -> fillBlocked(page, users));
        }, "blocked-list").start();
        return scroll(page);
    }

    private void fillBlocked(VBox page, List<User> users) {
        page.getChildren().clear();
        if (users.isEmpty()) {
            page.getChildren().add(hero(IC_CHECK, "sec-chip-green",
                    tr("security.blocked_empty", "Список порожній"),
                    tr("security.blocked_empty_text", "Заблокувати людину можна з її профілю — натисніть на ім'я в шапці чату.")));
            cascade(page.getChildren(), 0);
            return;
        }
        VBox list = new VBox(4);
        list.getStyleClass().add("sec-card-box");
        for (User u : users) list.getChildren().add(blockedRow(u, list, page));
        page.getChildren().add(list);
        cascade(page.getChildren(), 0);
    }

    private Node blockedRow(User u, VBox list, VBox page) {
        String name = u.getFullName() != null && !u.getFullName().isBlank() ? u.getFullName() : nz(u.getEmail());
        StackPane ava = avatar(u, name, 18);
        Label t = new Label(name);
        t.getStyleClass().add("sec-row-title");
        Label s = new Label(u.getLinkTag() != null && !u.getLinkTag().isBlank() ? "~" + u.getLinkTag() : nz(u.getEmail()));
        s.getStyleClass().add("sec-row-sub");
        VBox texts = new VBox(1, t, s);
        HBox.setHgrow(texts, Priority.ALWAYS);
        texts.setMinWidth(0);
        Button unblock = new Button(tr("security.unblock", "Розблокувати"));
        unblock.getStyleClass().add("sec-small-btn");
        HBox row = new HBox(12, ava, texts, unblock);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("sec-row");
        unblock.setOnAction(e -> {
            unblock.setDisable(true);
            new Thread(() -> {
                boolean ok = supabaseService.unblockUser(myId(), u.getId());
                Platform.runLater(() -> {
                    if (!ok) { unblock.setDisable(false); flash(tr("security.err_save", "Не вдалося зберегти"), false); return; }
                    flash(name + " " + tr("security.unblocked", "розблоковано"), true);
                    FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, row);
                    f.setToValue(0);
                    f.setOnFinished(ev -> {
                        list.getChildren().remove(row);
                        blockedCount = list.getChildren().size();
                        refreshMainPage();
                        if (list.getChildren().isEmpty()) fillBlocked(page, List.of());
                    });
                    f.play();
                });
            }, "unblock").start();
        });
        return row;
    }

    // ═════════════════════════════ навігація ═════════════════════════════

    private void push(String title, String subtitle, String icon, java.util.function.Supplier<Node> builder) {
        Node node = builder.get();
        final Page[] self = new Page[1];
        Runnable refresh = () -> {
            Node fresh = builder.get();
            Page old = self[0];
            Page np = new Page(fresh, old.title(), old.subtitle(), old.icon(), old.refresh());
            pages.pop();
            pages.push(np);
            self[0] = np;
            pageHost.getChildren().setAll(fresh);
            if (fresh instanceof ScrollPane sp && sp.getContent() instanceof Pane p) cascade(p.getChildren(), 0);
        };
        Page page = new Page(node, title, subtitle, icon, refresh);
        self[0] = page;
        Node from = pages.peek() != null ? pages.peek().node() : null;
        pages.push(page);
        slide(from, node, true);
        applyHeader(page, true);
        if (node instanceof ScrollPane sp && sp.getContent() instanceof Pane p) cascade(p.getChildren(), 120);
    }

    @FXML
    protected void onBack() {
        if (pages.size() <= 1) return;
        Page leaving = pages.pop();
        Page target = pages.peek();
        if (target.node() == mainScroll) fillMainList();
        slide(leaving.node(), target.node(), false);
        applyHeader(target, true);
    }

    /** Після зміни на сервері: оновити стан і перебудувати поточну сторінку. */
    private void reloadAndRefresh() {
        new Thread(() -> {
            SupabaseService.SecurityStatus st = null;
            try { st = supabaseService.getSecurityStatus(); } catch (Exception ignored) { }
            final SupabaseService.SecurityStatus fst = st;
            Platform.runLater(() -> {
                if (fst != null) status = fst;
                refreshMainPage();
                Page top = pages.peek();
                if (top != null && top.refresh() != null) top.refresh().run();
            });
        }, "security-reload").start();
    }

    private void slide(Node from, Node to, boolean forward) {
        double w = Math.max(pageHost.getWidth(), 440);
        if (!pageHost.getChildren().contains(to)) pageHost.getChildren().add(to);
        to.setTranslateX(forward ? w * 0.35 : -w * 0.35);
        to.setOpacity(0);
        TranslateTransition in = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, to);
        in.setToX(0);
        in.setInterpolator(edu.linkup.utils.Motion.EMPHASIZED);
        FadeTransition fin = new FadeTransition(edu.linkup.utils.Motion.T_BASE, to);
        fin.setToValue(1);
        ParallelTransition all = new ParallelTransition(in, fin);
        if (from != null && from != to) {
            TranslateTransition out = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, from);
            out.setToX(forward ? -w * 0.25 : w * 0.25);
            out.setInterpolator(edu.linkup.utils.Motion.EASE_IN_OUT);
            FadeTransition fout = new FadeTransition(edu.linkup.utils.Motion.T_FAST, from);
            fout.setToValue(0);
            all.getChildren().addAll(out, fout);
            all.setOnFinished(e -> { pageHost.getChildren().remove(from); from.setTranslateX(0); from.setOpacity(1); });
        }
        all.play();
    }

    private void applyHeader(Page p, boolean animate) {
        boolean sub = pages.size() > 1;
        Runnable apply = () -> {
            lblTitle.setText(p.title());
            lblSubtitle.setText(p.subtitle());
            headerIcon.setContent(p.icon());
        };
        if (!animate) { apply.run(); }
        else {
            FadeTransition out = new FadeTransition(edu.linkup.utils.Motion.T_FAST, lblTitle.getParent());
            out.setToValue(0);
            out.setOnFinished(e -> {
                apply.run();
                FadeTransition in = new FadeTransition(edu.linkup.utils.Motion.T_FAST, lblTitle.getParent());
                in.setToValue(1);
                in.play();
            });
            out.play();
        }
        if (sub != btnBack.isVisible()) {
            btnBack.setVisible(sub);
            btnBack.setManaged(sub);
            if (sub) {
                btnBack.setScaleX(0.5); btnBack.setScaleY(0.5);
                ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, btnBack);
                s.setToX(1); s.setToY(1);
                s.setInterpolator(SPRING);
                s.play();
            }
        }
    }

    // ═════════════════════════════ будівельні блоки ═════════════════════════════

    private ScrollPane scroll(Pane content) {
        ScrollPane sp = new ScrollPane(content);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sp.getStyleClass().add("sec-scroll");
        return sp;
    }

    private VBox section(String title, Node... rows) {
        VBox box = new VBox(4);
        box.getStyleClass().add("sec-card-box");
        box.getChildren().addAll(rows);
        VBox wrap = new VBox(7, caption(title), box);
        return wrap;
    }

    private Label caption(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("sec-caption");
        return l;
    }

    private HBox navRow(String iconPath, String chipClass, String title, String state, String stateClass, Runnable action) {
        StackPane chip = chip(iconPath, chipClass);
        Label t = new Label(title);
        t.getStyleClass().add("sec-row-title");
        Label s = new Label(state);
        s.getStyleClass().add("sec-row-sub");
        if (stateClass != null) s.getStyleClass().add(stateClass);
        VBox texts = new VBox(2, t, s);
        HBox.setHgrow(texts, Priority.ALWAYS);
        SVGPath chev = icon(IC_CHEVRON, "sec-chevron", 0.9);
        HBox row = new HBox(14, chip, texts, chev);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().addAll("sec-row", "sec-row-nav");
        row.setOnMouseClicked(e -> action.run());
        row.setOnMouseEntered(e -> {
            TranslateTransition tt = new TranslateTransition(edu.linkup.utils.Motion.T_FAST, chev);
            tt.setToX(3);
            edu.linkup.utils.Motion.playExclusive(tt);
        });
        row.setOnMouseExited(e -> {
            TranslateTransition tt = new TranslateTransition(edu.linkup.utils.Motion.T_FAST, chev);
            tt.setToX(0);
            edu.linkup.utils.Motion.playExclusive(tt);
        });
        return row;
    }

    private StackPane chip(String iconPath, String chipClass) {
        StackPane chip = new StackPane(icon(iconPath, "sec-chip-icon", 0.72));
        chip.getStyleClass().addAll("sec-chip", chipClass);
        chip.setMinSize(36, 36);
        chip.setMaxSize(36, 36);
        return chip;
    }

    private static SVGPath icon(String path, String cls, double scale) {
        SVGPath p = new SVGPath();
        p.setContent(path);
        p.getStyleClass().add(cls);
        p.setScaleX(scale);
        p.setScaleY(scale);
        return p;
    }

    private Node hero(String iconPath, String chipClass, String title, String text) {
        StackPane chip = new StackPane(icon(iconPath, "sec-chip-icon", 1.25));
        chip.getStyleClass().addAll("sec-chip", "sec-hero-chip", chipClass);
        chip.setMinSize(64, 64);
        chip.setMaxSize(64, 64);
        Label t = new Label(title);
        t.getStyleClass().add("sec-hero-title");
        t.setWrapText(true);
        t.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        Label d = new Label(text);
        d.getStyleClass().add("sec-hero-text");
        d.setWrapText(true);
        d.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        d.setMinHeight(Region.USE_PREF_SIZE);
        VBox box = new VBox(8, chip, t, d);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(6, 10, 4, 10));
        return box;
    }

    private Node statusCard(String iconPath, String cls, String title, String text) {
        StackPane chip = new StackPane(icon(iconPath, "sec-chip-icon", 0.75));
        chip.getStyleClass().addAll("sec-chip", "sec-chip-green");
        chip.setMinSize(36, 36);
        chip.setMaxSize(36, 36);
        Label t = new Label(title);
        t.getStyleClass().add("sec-row-title");
        Label d = new Label(text);
        d.getStyleClass().add("sec-row-sub");
        d.setWrapText(true);
        d.setMinHeight(Region.USE_PREF_SIZE);
        VBox texts = new VBox(2, t, d);
        HBox.setHgrow(texts, Priority.ALWAYS);
        HBox row = new HBox(12, chip, texts);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().addAll("sec-status-card", cls);
        return row;
    }

    private Node infoCard(String iconPath, String title, String text, String cls) {
        SVGPath ic = icon(iconPath, "sec-info-icon", 0.7);
        StackPane box = new StackPane(ic);
        box.setMinSize(24, 24);
        box.setMaxSize(24, 24);
        Label t = new Label(title);
        t.getStyleClass().add("sec-info-title");
        Label d = new Label(text);
        d.getStyleClass().add("sec-info-text");
        d.setWrapText(true);
        d.setMinHeight(Region.USE_PREF_SIZE);
        VBox texts = new VBox(2, t, d);
        HBox.setHgrow(texts, Priority.ALWAYS);
        texts.setMinWidth(0);
        HBox row = new HBox(10, box, texts);
        row.setAlignment(Pos.TOP_LEFT);
        row.getStyleClass().addAll("sec-info-card", cls);
        return row;
    }

    /** Розгортний блок: заголовок-рядок, під ним вміст (з анімацією висоти). */
    private VBox collapsible(String title, String iconPath, Node content) {
        Label t = new Label(title);
        t.getStyleClass().add("sec-row-title");
        HBox.setHgrow(t, Priority.ALWAYS);
        t.setMaxWidth(Double.MAX_VALUE);
        SVGPath chev = icon(IC_CHEVRON, "sec-chevron", 0.9);
        chev.setRotate(90);
        HBox head = new HBox(12, chip(iconPath, iconPath.equals(IC_BLOCK) ? "sec-chip-red" : "sec-chip-violet"), t, chev);
        head.setAlignment(Pos.CENTER_LEFT);
        head.getStyleClass().addAll("sec-row", "sec-row-nav");

        VBox body = new VBox(content);
        body.setPadding(new Insets(4, 4, 6, 4));
        body.setVisible(false);
        body.setManaged(false);

        VBox box = new VBox(4, head, body);
        box.getStyleClass().add("sec-card-box");
        head.setOnMouseClicked(e -> {
            boolean open = !body.isVisible();
            RotateTransition r = new RotateTransition(edu.linkup.utils.Motion.T_BASE, chev);
            r.setToAngle(open ? 270 : 90);
            r.play();
            if (open) {
                body.setVisible(true);
                body.setManaged(true);
                body.setOpacity(0);
                body.setTranslateY(-6);
                FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, body);
                f.setToValue(1);
                TranslateTransition tt = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, body);
                tt.setToY(0);
                tt.setInterpolator(SPRING);
                new ParallelTransition(f, tt).play();
            } else {
                FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, body);
                f.setToValue(0);
                f.setOnFinished(ev -> { body.setVisible(false); body.setManaged(false); });
                f.play();
            }
        });
        return box;
    }

    private VBox card(Node... fields) {
        VBox box = new VBox(8, fields);
        return box;
    }

    private TextField field(String prompt) {
        TextField f = new TextField();
        f.setPromptText(prompt);
        f.getStyleClass().add("sec-field");
        return f;
    }

    private TextField pinField(String prompt) {
        PasswordField f = new PasswordField();
        f.setPromptText(prompt);
        f.getStyleClass().addAll("sec-field", "sec-pin-field");
        f.setTextFormatter(new TextFormatter<String>(ch -> {
            String next = ch.getControlNewText();
            return next.matches("\\d{0,8}") ? ch : null;
        }));
        return f;
    }

    private Label message() {
        Label l = new Label();
        l.getStyleClass().add("sec-msg");
        l.setWrapText(true);
        l.setVisible(false);
        l.setManaged(false);
        return l;
    }

    private void error(Label msg, String text) {
        msg.getStyleClass().remove("sec-msg-ok");
        if (!msg.getStyleClass().contains("sec-msg-err")) msg.getStyleClass().add("sec-msg-err");
        msg.setText(text);
        msg.setVisible(true);
        msg.setManaged(true);
        msg.setOpacity(0);
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, msg);
        f.setToValue(1);
        f.play();
    }

    private Button primary(String text) {
        Button b = new Button(text);
        b.getStyleClass().add("sec-primary-btn");
        b.setMaxWidth(Double.MAX_VALUE);
        return b;
    }

    private Button ghost(String text) {
        Button b = new Button(text);
        b.getStyleClass().add("sec-ghost-btn");
        return b;
    }

    private Button danger(String text) {
        Button b = new Button(text);
        b.getStyleClass().add("sec-danger-btn");
        b.setMaxWidth(Double.MAX_VALUE);
        return b;
    }

    /** Скелет сторінки: «шапка» з іконкою і текстом + картка з рядками. */
    private Node loading() {
        VBox hero = new VBox(9, edu.linkup.utils.Skeleton.bar(52, 52, 18), edu.linkup.utils.Skeleton.bar(170, 14),
                edu.linkup.utils.Skeleton.bar(230, 10), edu.linkup.utils.Skeleton.bar(150, 10));
        hero.setAlignment(Pos.CENTER);
        hero.setPadding(new Insets(10, 0, 6, 0));
        VBox card = edu.linkup.utils.Skeleton.list(3, 17);
        card.getStyleClass().add("sec-card-box");
        VBox box = new VBox(14, hero, card);
        box.setFillWidth(true);
        return box;
    }

    private StackPane avatar(User u, String name, double r) {
        Circle bg = new Circle(r);
        Color base = CreateChatController.colorFor(u.getId());
        bg.setFill(new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, base.deriveColor(0, 0.75, 1.25, 1)), new Stop(1, base)));
        Label ini = new Label(CreateChatController.initials(name));
        ini.setStyle("-fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: " + Math.round(r * 0.72) + "px;");
        Circle img = new Circle(r);
        img.setFill(Color.TRANSPARENT);
        if (u.getAvatarUrl() != null && !u.getAvatarUrl().isBlank()) {
            Image image = new Image(u.getAvatarUrl(), r * 4, r * 4, true, true, true);
            image.progressProperty().addListener((o, a, v) -> {
                if (v.doubleValue() >= 1 && !image.isError()) img.setFill(new ImagePattern(image));
            });
        }
        StackPane box = new StackPane(bg, ini, img);
        box.setMinSize(r * 2, r * 2);
        box.setMaxSize(r * 2, r * 2);
        return box;
    }

    /** Виконує дію на сервері у фоні: кнопка блокується, помилка показується під формою. */
    private void run(Button btn, ThrowingAction action, Runnable onOk, Label msg) {
        String idle = btn.getText();
        btn.setDisable(true);
        btn.setText(tr("security.wait", "Зачекайте…"));
        if (msg != null) { msg.setVisible(false); msg.setManaged(false); }
        new Thread(() -> {
            String err = null;
            try { action.run(); } catch (Exception e) { err = humanError(e); }
            final String ferr = err;
            Platform.runLater(() -> {
                btn.setDisable(false);
                btn.setText(idle);
                if (ferr == null) onOk.run();
                else {
                    if (msg != null) error(msg, ferr); else flash(ferr, false);
                    shake(btn);
                }
            });
        }, "security-action").start();
    }

    @FunctionalInterface
    private interface ThrowingAction { void run() throws Exception; }

    private static String humanError(Exception e) {
        String m = e.getMessage() == null ? "" : e.getMessage();
        if (m.startsWith("WRONG_PASSWORD")) return tr("security.err_wrong_password", "Невірний пароль");
        if (m.contains("PASSWORD_TOO_SHORT")) return tr("security.err_short", "Мінімум 6 символів");
        if (m.contains("PASSWORD_TOO_LONG")) return tr("security.err_long", "Задовгий пароль");
        if (m.contains("WRONG_PIN")) return tr("security.err_wrong_pin", "Невірний PIN");
        if (m.contains("PIN_REQUIRED")) return tr("security.err_pin_current", "Введіть поточний PIN");
        if (m.contains("PIN must be")) return tr("security.err_pin_format", "PIN — від 4 до 8 цифр");
        if (m.contains("ALREADY_ENABLED")) return tr("security.err_already", "Вже увімкнено");
        if (e instanceof EdgeFunctionClient.EdgeFunctionException) return m;
        return tr("security.err_network", "Немає зв'язку з сервером");
    }

    private void flash(String text, boolean ok) {
        flashLabel.setText(text);
        flashLabel.getStyleClass().removeAll("sec-flash-ok", "sec-flash-err");
        flashLabel.getStyleClass().add(ok ? "sec-flash-ok" : "sec-flash-err");
        flashLabel.setVisible(true);
        flashLabel.setOpacity(0);
        flashLabel.setTranslateY(-6);
        FadeTransition in = new FadeTransition(edu.linkup.utils.Motion.T_FAST, flashLabel);
        in.setToValue(1);
        TranslateTransition up = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, flashLabel);
        up.setToY(-18);
        up.setInterpolator(SPRING);
        FadeTransition out = new FadeTransition(edu.linkup.utils.Motion.T_BASE, flashLabel);
        out.setDelay(Duration.millis(1900));
        out.setToValue(0);
        out.setOnFinished(e -> flashLabel.setVisible(false));
        new SequentialTransition(new ParallelTransition(in, up), out).play();
    }

    private static void shake(Node n) {
        if (n == null) return;
        TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_PRESS, n);
        t.setFromX(0);
        t.setByX(6);
        t.setCycleCount(6);
        t.setAutoReverse(true);
        t.setOnFinished(e -> n.setTranslateX(0));
        t.play();
    }

    private static void cascade(List<Node> nodes, int baseDelay) {
        int i = 0;
        for (Node n : new ArrayList<>(nodes)) {
            n.setOpacity(0);
            n.setTranslateY(10);
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, n);
            f.setToValue(1);
            TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, n);
            t.setToY(0);
            t.setInterpolator(SPRING);
            ParallelTransition p = new ParallelTransition(f, t);
            p.setDelay(Duration.millis(baseDelay + 45 * Math.min(i++, 8)));
            p.play();
        }
    }

    private String myId() {
        return me != null ? me.getId() : SupabaseService.getCurrentUserId();
    }

    private static String autoLockText(int minutes) {
        if (minutes <= 0) return tr("security.autolock_start", "При запуску");
        if (minutes < 60) return minutes + " " + tr("security.min", "хв");
        return (minutes / 60) + " " + tr("security.hour", "год");
    }

    private static String privacyLabel(String v) {
        return switch (v == null ? "everybody" : v) {
            case "contacts" -> tr("security.priv_contacts", "Мої контакти");
            case "nobody" -> tr("security.priv_nobody", "Ніхто");
            default -> tr("security.priv_everybody", "Усі");
        };
    }

    private static String relative(LocalDateTime t) {
        if (t == null) return "—";
        long min = java.time.Duration.between(t, LocalDateTime.now()).toMinutes();
        if (min < 1) return tr("security.just_now", "щойно");
        if (min < 60) return min + " " + tr("security.min_ago", "хв тому");
        if (min < 24 * 60) return (min / 60) + " " + tr("security.hours_ago", "год тому");
        return t.format(DATE_FMT);
    }

    private static String plural(int n, String one, String few, String many) {
        return edu.linkup.utils.I18n.plural(n, one, few, many);
    }

    private static String nz(String s) { return s == null ? "" : s; }

    // ═════════════════════════════ поле пароля з "оком" ═════════════════════════════

    /** Пароль з кнопкою показати/сховати. */
    private static class PwField extends HBox {
        private final PasswordField hidden = new PasswordField();
        private final TextField shown = new TextField();
        private boolean visible = false;

        PwField(String prompt) {
            super(4);
            getStyleClass().add("sec-capsule");
            setAlignment(Pos.CENTER_LEFT);
            hidden.setPromptText(prompt);
            shown.setPromptText(prompt);
            hidden.getStyleClass().add("sec-inner-field");
            shown.getStyleClass().add("sec-inner-field");
            shown.textProperty().bindBidirectional(hidden.textProperty());
            shown.setVisible(false);
            shown.setManaged(false);
            HBox.setHgrow(hidden, Priority.ALWAYS);
            HBox.setHgrow(shown, Priority.ALWAYS);
            SVGPath eye = icon(IC_EYE, "sec-eye-icon", 0.72);
            StackPane eyeBox = new StackPane(eye);
            eyeBox.getStyleClass().add("sec-eye-btn");
            eyeBox.setMinSize(28, 28);
            eyeBox.setMaxSize(28, 28);
            eyeBox.setOnMouseClicked(e -> {
                visible = !visible;
                eye.setContent(visible ? IC_EYE_OFF : IC_EYE);
                shown.setVisible(visible); shown.setManaged(visible);
                hidden.setVisible(!visible); hidden.setManaged(!visible);
                (visible ? shown : hidden).requestFocus();
                (visible ? shown : hidden).end();
            });
            getChildren().addAll(hidden, shown, eyeBox);
            hidden.focusedProperty().addListener((o, a, f) -> focus(f));
            shown.focusedProperty().addListener((o, a, f) -> focus(f));
        }

        private void focus(boolean f) {
            getStyleClass().remove("sec-focused");
            if (f || hidden.isFocused() || shown.isFocused()) getStyleClass().add("sec-focused");
        }

        String getText() { return hidden.getText() == null ? "" : hidden.getText(); }
    }

    // ═════════════════════════════ появa / закриття ═════════════════════════════

    private void playEntry() {
        card.setScaleX(0.92);
        card.setScaleY(0.92);
        card.setTranslateY(16);
        card.setOpacity(0);
        ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, card);
        s.setToX(1); s.setToY(1);
        s.setInterpolator(SPRING);
        TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_SLOW, card);
        t.setToY(0);
        t.setInterpolator(SPRING);
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, card);
        f.setToValue(1);
        new ParallelTransition(s, t, f).play();
        cascade(mainList.getChildren(), 120);
    }

    @FXML
    protected void closeSettings() {
        if (closing) return;
        closing = true;
        ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, card);
        s.setToX(0.93); s.setToY(0.93);
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, rootPane);
        f.setToValue(0);
        ParallelTransition p = new ParallelTransition(s, f);
        p.setOnFinished(e -> { if (onCloseCallback != null) onCloseCallback.run(); });
        p.play();
    }
}
