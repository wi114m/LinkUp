package edu.linkup.controller.chat;

import edu.linkup.utils.I18n;
import edu.linkup.utils.LuIcons;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** Спільні частини невеликих вікон: заголовок, підписи, поля, кнопки. */
public final class Sheets {

    private Sheets() { }

    /** Вікно, у якому показуємо картку. */
    public interface Host {
        /** Показати картку; повертає дію «закрити». */
        Runnable sheet(VBox body, double width);
        void toast(String text);
    }

    static VBox body(String title) {
        Label t = new Label(title);
        t.getStyleClass().add("lu-dialog-title");
        t.setWrapText(true);
        VBox box = new VBox(10, t);
        box.setAlignment(Pos.TOP_LEFT);
        return box;
    }

    static Label caption(String text) { return label(text, "sheet-caption"); }

    static Label note(String text) { return label(text, "sheet-note"); }

    static Label label(String text, String style) {
        Label l = new Label(text);
        l.getStyleClass().add(style);
        l.setWrapText(true);
        l.setMinHeight(Region.USE_PREF_SIZE);
        LuIcons.decorate(l);
        return l;
    }

    static <T extends TextInputControl> T field(T field, String prompt, int max) {
        field.getStyleClass().add("sheet-field");
        field.setPromptText(prompt);
        field.setTextFormatter(new TextFormatter<>(c -> c.getControlNewText().length() <= max ? c : null));
        return field;
    }

    static CheckBox check(String text, boolean on) {
        CheckBox c = new CheckBox(text);
        c.setSelected(on);
        c.getStyleClass().add("lu-dialog-check");
        c.setWrapText(true);
        return c;
    }

    static ScrollPane scroll(Region content, double height) {
        ScrollPane s = new ScrollPane(content);
        s.setFitToWidth(true);
        s.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        s.getStyleClass().addAll("lu-dialog-scroll", "chat-scroll");
        s.setMaxHeight(height);
        content.heightProperty().addListener((o, a, b) -> s.setPrefViewportHeight(Math.min(height, b.doubleValue())));
        s.setPrefViewportHeight(height);
        return s;
    }

    static Button button(String text, String style) {
        Button b = new Button(text);
        b.getStyleClass().add(style);
        b.setMaxWidth(Double.MAX_VALUE);
        return b;
    }

    static Button cancel() { return button(I18n.tr("common.cancel", "Скасувати"), "lu-dialog-ghost"); }

    static HBox row(Button... buttons) {
        HBox h = new HBox(10, buttons);
        for (Button b : buttons) {
            HBox.setHgrow(b, Priority.ALWAYS);
            b.setPrefWidth(120);
        }
        return h;
    }

    /** Запитати ще раз перед дією, яку не скасувати. */
    static void confirm(Host host, String title, String text, String action, Runnable yes) {
        VBox body = body(title);
        Button no = cancel(), ok = button(action, "lu-dialog-danger");
        body.getChildren().addAll(note(text), row(no, ok));
        Runnable close = host.sheet(body, 340);
        no.setOnAction(e -> close.run());
        ok.setOnAction(e -> { close.run(); yes.run(); });
    }
}
