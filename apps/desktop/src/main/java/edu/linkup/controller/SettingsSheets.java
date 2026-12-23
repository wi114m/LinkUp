package edu.linkup.controller;

import edu.linkup.model.User;
import edu.linkup.utils.EdgeFunctionClient;
import edu.linkup.utils.I18n;
import edu.linkup.utils.LuIcons;
import edu.linkup.utils.ProfileDecor;
import edu.linkup.utils.UpdateService;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.FileInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Вкладка налаштувань «Оновлення» (скляна картка поверх вікна). */
final class SettingsSheets {

    /** Те, що потрібно від головного вікна. */
    interface Host {
        Runnable show(VBox body, double width);
        void toast(String text);
        User user();
        void userChanged(User u);
        void openEditProfile();
        /** Відкрити чат за id (після «Відкрити чат із ботом»). */
        default void openChat(String chatId) {}
    }

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private SettingsSheets() {}

    private static String tr(String k, String f) { return I18n.tr(k, f); }

    // ───────────────────────── спільне ─────────────────────────

    private static VBox section(String title) {
        VBox box = new VBox(8);
        box.getStyleClass().add("set-section");
        if (title != null) {
            Label t = new Label(title);
            t.getStyleClass().add("set-section-title");
            box.getChildren().add(t);
        }
        return box;
    }

    private static Label text(String s, String cls) {
        Label l = new Label(s);
        l.getStyleClass().add(cls);
        l.setWrapText(true);
        l.setMinHeight(Region.USE_PREF_SIZE);
        return l;
    }

    private static Button button(String text, String cls, Runnable action) {
        Button b = new Button(text);
        b.getStyleClass().add(cls);
        b.setOnAction(e -> action.run());
        return b;
    }

    private static Node iconChip(String icon, String cls, double size) {
        StackPane p = new StackPane(LuIcons.icon(icon, size * 0.5, Color.WHITE));
        p.getStyleClass().addAll("set-chip", cls);
        p.setMinSize(size, size);
        p.setMaxSize(size, size);
        return p;
    }

    private static Region grow() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    private static ScrollPane scroll(VBox content, double height) {
        ScrollPane sp = new ScrollPane(content);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sp.setPrefViewportHeight(height);
        sp.getStyleClass().addAll("lu-dialog-scroll", "set-scroll");
        return sp;
    }

    private static void async(String name, ThrowingRunnable work) {
        Thread t = new Thread(() -> {
            try { work.run(); } catch (Exception e) { System.err.println("[" + name + "] " + e.getMessage()); }
        }, name);
        t.setDaemon(true);
        t.start();
    }

    interface ThrowingRunnable { void run() throws Exception; }

    // ═════════════════════════ ОНОВЛЕННЯ ═════════════════════════

    static void openUpdates(Host host) {
        UpdateService u = UpdateService.get();
        VBox body = new VBox(12);
        body.getStyleClass().add("set-body");

        StackPane logo = new StackPane(LuIcons.icon("link", 20, Color.WHITE));
        logo.getStyleClass().add("upd-logo");
        Label name = new Label("LinkUp Desktop");
        name.getStyleClass().add("prem-title");
        Label ver = new Label(I18n.f("update.current", "Версія {0}", UpdateService.CURRENT_VERSION)
                + (u.betaChannel() ? "  ·  beta" : ""));
        ver.getStyleClass().add("set-muted");
        HBox head = new HBox(14, logo, new VBox(1, name, ver));
        head.setAlignment(Pos.CENTER_LEFT);
        body.getChildren().add(head);

        VBox statusBox = section(null);
        VBox notesBox = new VBox(10);
        VBox notesSection = section(tr("update.whats_new", "Що нового"));
        notesSection.getChildren().add(notesBox);

        CheckBox auto = new CheckBox(tr("update.auto", "Завантажувати оновлення автоматично"));
        auto.getStyleClass().add("lu-dialog-check");
        auto.setSelected(u.autoDownload());
        auto.selectedProperty().addListener((o, a, b) -> u.setAutoDownload(b));
        CheckBox beta = new CheckBox(tr("update.beta", "Отримувати бета-версії"));
        beta.getStyleClass().add("lu-dialog-check");
        beta.setSelected(u.betaChannel());
        beta.selectedProperty().addListener((o, a, b) -> { u.setBetaChannel(b); u.checkAsync(true); });
        VBox prefsBox = section(tr("update.settings", "Налаштування"));
        prefsBox.getChildren().addAll(auto, beta);
        Label last = new Label();
        last.getStyleClass().add("set-muted");
        prefsBox.getChildren().add(last);

        VBox scrollContent = new VBox(12, statusBox, notesSection, prefsBox);
        body.getChildren().add(scroll(scrollContent, 400));

        Consumer<UpdateService> render = s -> {
            renderUpdateStatus(host, s, statusBox);
            List<UpdateService.Release> list = s.changelog();
            if (list.isEmpty()) notesBox.getChildren().setAll(text(tr("update.no_notes", "Опис змін з'явиться з наступною версією."), "set-muted"));
            else UpdateWindowController.fillNotesInto(notesBox, list);
            notesBox.getChildren().forEach(n -> n.getStyleClass().add("set-note"));
            last.setText(s.lastCheck() == null ? "" : I18n.f("update.last_check", "Остання перевірка: {0}", s.lastCheck().format(TIME)));
        };
        u.addListener(render);
        body.sceneProperty().addListener((o, a, b) -> { if (b == null) u.removeListener(render); });
        render.accept(u);
        host.show(body, 430);
        if (u.state() == UpdateService.State.IDLE || u.state() == UpdateService.State.UP_TO_DATE
                || u.state() == UpdateService.State.ERROR) u.checkAsync(true);
    }

    private static void renderUpdateStatus(Host host, UpdateService u, VBox box) {
        box.getChildren().clear();
        UpdateService.Release r = u.latest();
        String icon, chip, title, desc = null;
        HBox actions = new HBox(8);
        actions.setAlignment(Pos.CENTER_LEFT);
        Node extra = null;
        switch (u.state()) {
            case CHECKING -> { icon = "timer"; chip = "set-chip-gray"; title = tr("update.checking", "Перевіряю оновлення…"); }
            case AVAILABLE -> {
                icon = "download"; chip = "set-chip-accent";
                title = I18n.f("update.available", "Доступна версія {0}", r != null ? r.version() : "");
                desc = r != null && r.size() > 0 ? UpdateService.humanSize(r.size()) : null;
                if (u.canInstall()) actions.getChildren().add(button(tr("update.download", "Завантажити"), "lu-dialog-primary", u::downloadAsync));
                else actions.getChildren().add(button(tr("update.btn_open_download", "Завантажити вручну"), "lu-dialog-primary", () -> openUrl(r)));
                if (!u.isForced()) actions.getChildren().add(button(tr("update.skip", "Пропустити версію"), "lu-dialog-ghost", u::skipLatest));
            }
            case DOWNLOADING -> {
                icon = "download"; chip = "set-chip-accent";
                title = I18n.f("update.downloading_v", "Завантажую {0}…", r != null ? r.version() : "");
                ProgressBar bar = new ProgressBar(u.progress() < 0 ? ProgressBar.INDETERMINATE_PROGRESS : u.progress());
                bar.setMaxWidth(Double.MAX_VALUE);
                bar.getStyleClass().add("set-bar");
                extra = new VBox(4, bar, text(UpdateWindowController.progressText(u), "set-muted"));
                actions.getChildren().add(button(tr("update.cancel", "Скасувати"), "lu-dialog-ghost", u::cancelDownload));
            }
            case READY -> {
                icon = "check"; chip = "set-chip-green";
                title = I18n.f("update.ready_v", "Версія {0} готова", r != null ? r.version() : "");
                desc = u.installOnExitScheduled() ? tr("update.on_exit_set", "Встановиться, коли ви закриєте LinkUp")
                        : tr("update.ready_desc", "Завантажено й перевірено — займе кілька секунд");
                actions.getChildren().add(button(tr("update.btn_restart", "Перезапустити й оновити"), "lu-dialog-primary", u::installNow));
                if (!u.installOnExitScheduled()) actions.getChildren().add(button(tr("update.on_exit", "Після закриття"), "lu-dialog-ghost", () -> {
                    u.installOnExit();
                    host.toast(tr("update.on_exit_set", "Встановиться, коли ви закриєте LinkUp"));
                }));
            }
            case INSTALLING -> { icon = "timer"; chip = "set-chip-accent"; title = tr("update.applying", "Застосування оновлення…"); }
            case ERROR -> {
                icon = "warning"; chip = "set-chip-red";
                title = tr("update.error_title", "Не вдалося оновитись");
                desc = tr("update.error", "Не вдалося завантажити. Перевірте з'єднання й спробуйте ще раз.");
                actions.getChildren().add(button(tr("update.btn_retry", "Спробувати ще раз"), "lu-dialog-primary",
                        () -> { if (u.latest() != null) u.downloadAsync(); else u.checkAsync(true); }));
            }
            default -> {
                icon = "check"; chip = "set-chip-green";
                title = tr("update.up_to_date", "У вас остання версія");
                desc = UpdateService.runningJar() != null ? null : tr("update.dev_mode", "Запущено не з LinkUp.jar (IDE) — встановлення оновлень вимкнено");
                actions.getChildren().add(button(tr("update.check_now", "Перевірити ще раз"), "lu-dialog-ghost", () -> u.checkAsync(true)));
            }
        }
        Label t = new Label(title);
        t.getStyleClass().add("prem-status-title");
        VBox texts = new VBox(1, t);
        if (desc != null) texts.getChildren().add(text(desc, "set-muted"));
        HBox top = new HBox(10, iconChip(icon, chip, 34), texts);
        top.setAlignment(Pos.CENTER_LEFT);
        box.getChildren().add(top);
        if (extra != null) box.getChildren().add(extra);
        if (!actions.getChildren().isEmpty()) box.getChildren().add(actions);
    }

    private static void openUrl(UpdateService.Release r) {
        if (r == null) return;
        async("open-download", () -> edu.linkup.utils.Os.browse(URI.create(UpdateService.downloadPage(r))));
    }
}
