package edu.linkup.controller.chat;

import edu.linkup.utils.EdgeFunctionClient;
import edu.linkup.utils.I18n;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.prefs.Preferences;

/**
 * Сповіщення «Новий вхід в акаунт» — як у Apple ID: коли акаунт відкривають на іншому пристрої,
 * усі інші пристрої показують, де й коли це сталося, і дають одразу завершити той сеанс.
 *
 * <p>Сервер пише подію на кожну нову сесію (auth → security-events). Тут — перевірка при вході
 * й далі раз на 90 секунд; показане запам'ятовується (час сервера), тож одна подія не з'являється двічі.
 */
public final class SignInAlerts {

    /** Що модуль бере в екрана. */
    public interface Host {
        /** Скляне модальне вікно; повертає дію «закрити». */
        Runnable sheet(VBox body, double width);
        void toast(String text);
    }

    private static final Duration PERIOD = Duration.seconds(90);
    private static final long FIRST_LOOKBACK_HOURS = 24;   // перший запуск: входи за останню добу
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM, HH:mm");
    private static final Preferences PREFS = Preferences.userNodeForPackage(SignInAlerts.class).node("security");

    private final Host host;
    private final Deque<Map<String, Object>> queue = new ArrayDeque<>();
    private final Set<String> shown = new HashSet<>();
    private Timeline timer;
    private String userId;
    private boolean sheetOpen;
    private volatile boolean busy;

    public SignInAlerts(Host host) {
        this.host = host;
    }

    /** Почати стежити за входами для цього користувача (null — зупинити). */
    public void bindUser(String userId) {
        if (timer != null) timer.stop();
        queue.clear();
        shown.clear();
        this.userId = userId;
        if (userId == null) return;
        timer = new Timeline(new KeyFrame(PERIOD, e -> check()));
        timer.setCycleCount(Animation.INDEFINITE);
        timer.play();
        check();
    }

    private String sinceKey() { return "signin_since_" + userId; }

    /** Запит подій у фоні; нові — у чергу показу. */
    private void check() {
        if (userId == null || busy) return;
        busy = true;
        String uid = userId;
        String since = PREFS.get(sinceKey(), OffsetDateTime.now().minusHours(FIRST_LOOKBACK_HOURS).toString());
        Thread t = new Thread(() -> {
            try {
                Map<String, Object> r = EdgeFunctionClient.action("auth", "security-events", "since", since);
                Object events = r.get("events");
                Object now = r.get("now");
                Platform.runLater(() -> {
                    if (!uid.equals(userId)) return;   // за цей час вийшли з акаунта
                    if (events instanceof List<?> list) {
                        for (Object o : list) {
                            if (o instanceof Map<?, ?> m && m.get("id") != null && shown.add(String.valueOf(m.get("id")))) {
                                @SuppressWarnings("unchecked") Map<String, Object> ev = (Map<String, Object>) m;
                                queue.add(ev);
                            }
                        }
                    }
                    if (now != null) PREFS.put(sinceKey(), String.valueOf(now));
                    showNext();
                });
            } catch (Exception e) {
                // Немає мережі або сесія завершилась — спробуємо наступного разу
            } finally {
                busy = false;
            }
        }, "signin-alerts");
        t.setDaemon(true);
        t.start();
    }

    /** По одному вікну за раз: наступне — після закриття попереднього. */
    private void showNext() {
        if (sheetOpen || queue.isEmpty()) return;
        Map<String, Object> ev = queue.poll();
        sheetOpen = true;

        String device = ev.get("deviceInfo") != null ? String.valueOf(ev.get("deviceInfo")) : tr("signin.unknown_device", "Невідомий пристрій");
        String when = formatTime(ev.get("createdAt"));
        boolean active = Boolean.TRUE.equals(ev.get("active"));
        String sessionId = ev.get("sessionId") != null ? String.valueOf(ev.get("sessionId")) : null;

        VBox body = new VBox(12);
        Label title = new Label(tr("signin.title", "Новий вхід в акаунт"));
        title.getStyleClass().add("prem-title");
        Label where = new Label(device);
        where.getStyleClass().add("signin-device");
        where.setWrapText(true);
        Label time = new Label(when);
        time.getStyleClass().add("set-muted");
        Label hint = new Label(active
                ? tr("signin.hint_active", "Якщо це були не ви — завершіть цей сеанс і увімкніть хмарний пароль у «Конфіденційність і безпека».")
                : tr("signin.hint_ended", "Цей сеанс уже завершено."));
        hint.getStyleClass().add("set-muted");
        hint.setWrapText(true);

        Button me = new Button(tr("signin.its_me", "Це я"));
        me.getStyleClass().add("lu-dialog-ghost");
        HBox actions = new HBox(8);
        body.getChildren().addAll(title, new VBox(2, where, time), hint, actions);
        Runnable close = host.sheet(body, 420);
        Runnable done = () -> { close.run(); sheetOpen = false; Platform.runLater(this::showNext); };
        me.setOnAction(e -> done.run());

        if (active && sessionId != null) {
            Button notMe = new Button(tr("signin.not_me", "Це не я — завершити сеанс"));
            notMe.getStyleClass().add("lu-dialog-danger");
            notMe.setOnAction(e -> {
                notMe.setDisable(true);
                revoke(sessionId);
                done.run();
            });
            actions.getChildren().addAll(notMe, me);
        } else {
            me.setText(tr("common.ok", "Гаразд"));
            actions.getChildren().add(me);
        }
    }

    private void revoke(String sessionId) {
        Thread t = new Thread(() -> {
            boolean ok = EdgeFunctionClient.actionOk("auth", "revoke-session", "sessionId", sessionId);
            Platform.runLater(() -> host.toast(ok
                    ? tr("signin.revoked", "Сеанс завершено. Радимо увімкнути хмарний пароль.")
                    : tr("signin.revoke_failed", "Не вдалося завершити сеанс — спробуйте в «Активні сеанси».")));
        }, "signin-revoke");
        t.setDaemon(true);
        t.start();
    }

    private static String formatTime(Object iso) {
        try {
            return OffsetDateTime.parse(String.valueOf(iso)).atZoneSameInstant(ZoneId.systemDefault()).format(WHEN);
        } catch (Exception e) {
            return "";
        }
    }

    private static String tr(String key, String fallback) {
        return I18n.tr(key, fallback);
    }
}
