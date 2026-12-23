package edu.linkup.controller;

import edu.linkup.utils.I18n;
import edu.linkup.utils.UpdateService;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.function.Consumer;

/** Примусове вікно оновлення: критичне оновлення або версія нижче мінімальної підтримуваної. */
public class UpdateWindowController {

    @FXML private VBox rootBox;
    @FXML private Label lblTitle;
    @FXML private Label lblVersion;
    @FXML private Label lblReason;
    @FXML private Label lblNotesTitle;
    @FXML private VBox notesBox;
    @FXML private Label lblStatus;
    @FXML private ProgressBar progressBar;
    @FXML private VBox progressContainer;
    @FXML private HBox buttonsBox;
    @FXML private Button btnCancel;
    @FXML private Button btnUpdate;

    private UpdateService updates;
    private final Consumer<UpdateService> listener = u -> render();

    public void setup(UpdateService u) {
        this.updates = u;
        rootBox.setStyle(edu.linkup.utils.Design.rootStyle(edu.linkup.utils.ThemeManager.getInstance().isDarkMode(), edu.linkup.utils.ThemeManager.getInstance().getCurrentAccent()));
        u.addListener(listener);
        UpdateService.Release r = u.latest();
        lblTitle.setText(I18n.tr("update.forced_title", "Потрібне оновлення"));
        lblVersion.setText(UpdateService.CURRENT_VERSION + "  →  " + (r != null ? r.version() : "?"));
        boolean critical = u.changelog().stream().anyMatch(UpdateService.Release::critical);
        lblReason.setText(critical
                ? I18n.tr("update.reason_critical", "Важливе оновлення безпеки та стабільності. Продовжити можна після оновлення.")
                : I18n.tr("update.reason_min", "Ця версія більше не підтримується. Оновіть LinkUp, щоб продовжити."));
        lblNotesTitle.setText(I18n.tr("update.whats_new", "Що нового"));
        btnCancel.setText(I18n.tr("update.btn_exit", "Вийти"));
        fillNotes(u);
        render();
    }

    static void fillNotesInto(VBox box, java.util.List<UpdateService.Release> list) {
        box.getChildren().clear();
        for (UpdateService.Release r : list) {
            Label v = new Label("LinkUp " + r.version() + (r.critical() ? "  ·  " + I18n.tr("update.critical", "важливе") : ""));
            v.getStyleClass().add("upd-note-version");
            String notes = r.notes() == null || r.notes().isBlank()
                    ? I18n.tr("update.default_notes", "Містить важливі виправлення та покращення стабільності.") : r.notes().strip();
            Label n = new Label(notes);
            n.getStyleClass().add("upd-note-text");
            n.setWrapText(true);
            n.setMinHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
            box.getChildren().add(new VBox(2, v, n));
        }
    }

    private void fillNotes(UpdateService u) {
        fillNotesInto(notesBox, u.changelog());
    }

    private void render() {
        if (updates == null) return;
        UpdateService.State s = updates.state();
        boolean busy = s == UpdateService.State.DOWNLOADING || s == UpdateService.State.INSTALLING;
        progressContainer.setVisible(busy || s == UpdateService.State.READY || s == UpdateService.State.ERROR);
        progressContainer.setManaged(progressContainer.isVisible());
        btnUpdate.setDisable(busy);
        lblStatus.getStyleClass().remove("upd-status-error");
        switch (s) {
            case DOWNLOADING -> {
                double p = updates.progress();
                progressBar.setProgress(p < 0 ? ProgressBar.INDETERMINATE_PROGRESS : p);
                lblStatus.setText(progressText(updates));
                btnUpdate.setText(I18n.tr("update.downloading", "Завантаження…"));
            }
            case READY -> {
                progressBar.setProgress(1);
                lblStatus.setText(I18n.tr("update.ready", "Завантажено й перевірено. Залишилось перезапустити."));
                btnUpdate.setText(I18n.tr("update.btn_restart", "Перезапустити й оновити"));
            }
            case INSTALLING -> {
                progressBar.setProgress(ProgressBar.INDETERMINATE_PROGRESS);
                lblStatus.setText(I18n.tr("update.applying", "Застосування оновлення…"));
            }
            case ERROR -> {
                progressBar.setProgress(0);
                lblStatus.setText(I18n.tr("update.error", "Не вдалося завантажити. Перевірте з'єднання й спробуйте ще раз."));
                lblStatus.getStyleClass().add("upd-status-error");
                btnUpdate.setText(I18n.tr("update.btn_retry", "Спробувати ще раз"));
            }
            default -> btnUpdate.setText(updates.canInstall()
                    ? I18n.tr("update.btn_update", "Оновити зараз")
                    : I18n.tr("update.btn_open_download", "Завантажити вручну"));
        }
    }

    /** «12.3 / 42.0 МБ · 3.1 МБ/с · ~10 с» */
    static String progressText(UpdateService u) {
        StringBuilder sb = new StringBuilder(UpdateService.humanSize(u.downloaded()));
        if (u.total() > 0) sb.append(" / ").append(UpdateService.humanSize(u.total()));
        if (u.speed() > 0) {
            sb.append("  ·  ").append(UpdateService.humanSize(u.speed())).append("/с");
            if (u.total() > 0) {
                long secs = Math.round((u.total() - u.downloaded()) / u.speed());
                sb.append("  ·  ~").append(secs >= 60 ? (secs / 60) + " хв" : secs + " с");
            }
        }
        return sb.toString();
    }

    @FXML
    protected void onCancel() {
        System.exit(0);
    }

    @FXML
    protected void onUpdate() {
        if (updates == null) return;
        switch (updates.state()) {
            case READY -> updates.installNow();
            case DOWNLOADING, INSTALLING -> { }
            default -> {
                if (!updates.canInstall()) {
                    // запуск не з JAR (IDE) — відкриваємо файл у браузері
                    UpdateService.Release r = updates.latest();
                    if (r != null) new Thread(() -> {
                        try { edu.linkup.utils.Os.browse(java.net.URI.create(UpdateService.downloadPage(r))); } catch (Exception ignored) { }
                    }).start();
                    return;
                }
                updates.downloadAsync();
            }
        }
    }
}
