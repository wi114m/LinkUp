package edu.linkup.controller.chat;

import edu.linkup.utils.Poll;
import edu.linkup.utils.Polls;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static edu.linkup.utils.I18n.tr;

/** Вікно «Нове опитування». Новий рядок для варіанта з'являється сам, щойно заповнено останній. */
public final class PollEditor {

    private PollEditor() { }

    /** @param send отримує готове повідомлення «POLL:…» */
    public static void open(Sheets.Host host, Consumer<String> send) {
        VBox body = Sheets.body(tr("poll.new", "Нове опитування"));
        TextField question = Sheets.field(new TextField(), tr("poll.question", "Запитання"), Poll.MAX_QUESTION);
        VBox options = new VBox(6);
        CheckBox multi = Sheets.check(tr("poll.multi", "Кілька відповідей"), false);
        CheckBox anonymous = Sheets.check(tr("poll.anonymous", "Анонімне голосування"), true);
        Button cancel = Sheets.cancel(), ok = Sheets.button(tr("common.send", "Надіслати"), "lu-dialog-primary");

        Runnable validate = () -> ok.setDisable(Poll.encode(question.getText(), texts(options), false, false) == null);
        question.textProperty().addListener((o, a, b) -> validate.run());
        addOption(options, validate);
        addOption(options, validate);
        validate.run();

        body.getChildren().addAll(question, Sheets.caption(tr("poll.options", "Варіанти відповіді")),
                Sheets.scroll(options, 250), multi, anonymous, Sheets.row(cancel, ok));
        Runnable close = host.sheet(body, 380);
        Platform.runLater(() -> Platform.runLater(question::requestFocus));
        cancel.setOnAction(e -> close.run());
        ok.setOnAction(e -> {
            String content = Poll.encode(question.getText(), texts(options), multi.isSelected(), anonymous.isSelected());
            if (content == null) return;
            ok.setDisable(true);
            Polls.check(err -> {
                if (err != null) {
                    ok.setDisable(false);
                    host.toast(PollCard.errorText(err));
                    return;
                }
                close.run();
                send.accept(content);
            });
        });
    }

    private static void addOption(VBox options, Runnable validate) {
        int n = options.getChildren().size();
        if (n >= Poll.MAX_OPTIONS) return;
        TextField f = Sheets.field(new TextField(), tr("poll.option", "Варіант") + " " + (n + 1), Poll.MAX_OPTION);
        f.textProperty().addListener((o, a, b) -> {
            if (!b.isBlank() && options.getChildren().get(options.getChildren().size() - 1) == f) addOption(options, validate);
            validate.run();
        });
        f.setOnKeyPressed(e -> {
            int next = options.getChildren().indexOf(f) + 1;
            if (e.getCode() == KeyCode.ENTER && next < options.getChildren().size()) {
                options.getChildren().get(next).requestFocus();
                e.consume();
            }
        });
        options.getChildren().add(f);
    }

    private static List<String> texts(VBox options) {
        List<String> out = new ArrayList<>();
        options.getChildren().forEach(n -> out.add(((TextField) n).getText()));
        return out;
    }
}
