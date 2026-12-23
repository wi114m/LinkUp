package edu.linkup.controller.chat;

import edu.linkup.utils.UpdateManager;
import edu.linkup.utils.EdgeFunctionClient;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.TextArea;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.VBox;

import static edu.linkup.utils.I18n.tr;

/** Скарга на повідомлення, людину, чат, історію або звернення про сам застосунок. */
public final class ReportSheet {

    /** Ключ перекладу і текст, який побачать модератори (завжди українською). */
    record Reason(String key, String uk) { }

    private static final Reason SPAM = new Reason("report.r_spam", "Спам або реклама"),
            ABUSE = new Reason("report.r_abuse", "Образа або агресія"),
            FRAUD = new Reason("report.r_fraud", "Шахрайство / фішинг"),
            BAD = new Reason("report.r_content", "Неприйнятний контент"),
            FAKE = new Reason("report.r_fake", "Видає себе за іншу людину"),
            OTHER = new Reason("report.r_other", "Інше");
    static final Reason[] CONTENT = {SPAM, ABUSE, FRAUD, BAD, OTHER};
    static final Reason[] PERSON = {SPAM, ABUSE, FRAUD, FAKE, BAD, OTHER};
    static final Reason[] APP = {
            new Reason("report.a_broken", "Щось не працює"),
            new Reason("report.a_crash", "Застосунок закривається або гальмує"),
            new Reason("report.a_design", "Проблема з дизайном"),
            new Reason("report.a_idea", "Пропозиція"), OTHER};

    private static final int MAX_DETAILS = 700;

    private final Sheets.Host host;
    private final String target;
    private final Object[] ids;

    private ReportSheet(Sheets.Host host, String target, Object... ids) {
        this.host = host;
        this.target = target;
        this.ids = ids;
    }

    public static void message(Sheets.Host h, String chatId, String messageId) {
        new ReportSheet(h, "message", "chatId", chatId, "messageId", messageId)
                .show(tr("report.t_message", "Скарга на повідомлення"), CONTENT, null);
    }

    /** @param block дія «також заблокувати» або null */
    public static void user(Sheets.Host h, String userId, Runnable block) {
        new ReportSheet(h, "user", "userId", userId).show(tr("report.t_user", "Скарга на користувача"), PERSON, block);
    }

    public static void chat(Sheets.Host h, String chatId, boolean channel) {
        new ReportSheet(h, "chat", "chatId", chatId)
                .show(channel ? tr("report.t_channel", "Скарга на канал") : tr("report.t_group", "Скарга на групу"), CONTENT, null);
    }

    public static void story(Sheets.Host h, String storyId) {
        new ReportSheet(h, "story", "storyId", storyId).show(tr("report.t_story", "Скарга на історію"), CONTENT, null);
    }

    public static void app(Sheets.Host h) {
        new ReportSheet(h, "app").show(tr("report.t_app", "Проблема із застосунком"), APP, null);
    }

    private void show(String title, Reason[] reasons, Runnable block) {
        boolean app = "app".equals(target);
        VBox body = Sheets.body(title);
        body.getChildren().add(Sheets.caption(app ? tr("report.what", "Що сталося?") : tr("report.reason", "Причина")));
        ToggleGroup group = new ToggleGroup();
        VBox list = new VBox(4);
        for (Reason r : reasons) {
            ToggleButton b = new ToggleButton(tr(r.key(), r.uk()));
            b.setUserData(r);
            b.setToggleGroup(group);
            b.setMaxWidth(Double.MAX_VALUE);
            b.setAlignment(Pos.CENTER_LEFT);
            b.getStyleClass().add("report-reason");
            list.getChildren().add(b);
        }
        TextArea details = Sheets.field(new TextArea(), app ? tr("report.app_hint", "Що ви робили і що пішло не так?")
                : tr("report.details_hint", "Додайте пояснення, якщо потрібно"), MAX_DETAILS);
        details.setPrefRowCount(3);
        details.setWrapText(true);
        body.getChildren().addAll(list, Sheets.caption(tr("report.details", "Подробиці")), details);
        CheckBox also = block == null ? null : Sheets.check(tr("report.block_too", "Також заблокувати"), false);
        if (also != null) body.getChildren().add(also);
        body.getChildren().add(Sheets.note(app
                ? tr("report.app_note", "Разом зі зверненням надішлемо версію застосунку й Windows.")
                : tr("report.note", "Скаргу побачать лише модератори LinkUp.")));

        Button cancel = Sheets.cancel(), send = Sheets.button(tr("common.send", "Надіслати"), app ? "lu-dialog-primary" : "lu-dialog-danger");
        send.disableProperty().bind(group.selectedToggleProperty().isNull());
        body.getChildren().add(Sheets.row(cancel, send));
        Runnable close = host.sheet(body, 380);
        cancel.setOnAction(e -> close.run());
        send.setOnAction(e -> {
            if (group.getSelectedToggle() == null) return;
            String text = text((Reason) group.getSelectedToggle().getUserData(), details.getText(), app);
            boolean blockToo = also != null && also.isSelected();
            send.disableProperty().unbind();
            send.setDisable(true);
            submit(text, error -> {
                if (error != null) {
                    send.setDisable(false);
                    host.toast(error);
                    return;
                }
                close.run();
                host.toast(app ? tr("report.app_sent", "Дякуємо! Звернення надіслано") : tr("report.sent", "Скаргу надіслано"));
                if (blockToo) block.run();
            });
        });
    }

    static String text(Reason reason, String details, boolean app) {
        StringBuilder s = new StringBuilder(reason.uk());
        if (details != null && !details.isBlank()) s.append('\n').append(details.trim());
        if (app) s.append("\nLinkUp Desktop ").append(UpdateManager.CURRENT_VERSION).append(" · ")
                .append(System.getProperty("os.name")).append(' ').append(System.getProperty("os.version"));
        return s.toString();
    }

    private void submit(String reason, java.util.function.Consumer<String> done) {
        Object[] params = new Object[ids.length + 4];
        System.arraycopy(ids, 0, params, 0, ids.length);
        params[ids.length] = "target";
        params[ids.length + 1] = target;
        params[ids.length + 2] = "reason";
        params[ids.length + 3] = reason;
        Thread t = new Thread(() -> {
            String error = null;
            try {
                EdgeFunctionClient.action("chat-actions", "report", params);
            } catch (EdgeFunctionClient.EdgeFunctionException e) {
                error = e.status == 429 ? tr("report.too_many", "Забагато скарг поспіль. Спробуйте пізніше.") : failed();
            } catch (Exception e) {
                error = failed();
            }
            String result = error;
            Platform.runLater(() -> done.accept(result));
        }, "report");
        t.setDaemon(true);
        t.start();
    }

    private static String failed() { return tr("create_group.err_generic", "Не вдалося. Спробуйте ще раз."); }
}
