package edu.linkup.controller.chat;

import edu.linkup.model.ChatHead;
import edu.linkup.utils.ChatFolders;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;
import java.util.function.Consumer;

import static edu.linkup.utils.I18n.tr;

/** Створення і зміна папки: назва, типи чатів, фільтри й окремі чати. */
public final class FolderSheet {

    private FolderSheet() { }

    /**
     * @param source  наявна папка або null — нова
     * @param saved   отримує готову папку
     * @param deleted папку видалено
     */
    public static void open(Sheets.Host host, ChatFolders.Folder source, List<ChatHead> chats,
                            Consumer<ChatFolders.Folder> saved, Runnable deleted) {
        ChatFolders.Folder f = source == null ? new ChatFolders.Folder() : source.copy();
        VBox body = Sheets.body(source == null ? tr("folder.new", "Нова папка") : tr("folder.title", "Папка"));
        TextField name = Sheets.field(new TextField(f.name), tr("folder.name", "Назва папки"), ChatFolders.MAX_NAME);

        HBox types = new HBox(6, type(f, "private", tr("filter.private", "Особисті")),
                type(f, "group", tr("filter.groups", "Групи")), type(f, "channel", tr("filter.channels", "Канали")));
        CheckBox unread = Sheets.check(tr("folder.unread_only", "Лише непрочитані"), f.unreadOnly);
        CheckBox unmuted = Sheets.check(tr("folder.unmuted_only", "Без вимкнених сповіщень"), f.skipMuted);

        VBox list = new VBox(2);
        for (ChatHead c : chats) {
            if (c.getChatId() == null || c.isArchived()) continue;
            CheckBox box = Sheets.check(c.getName(), f.chats.contains(c.getChatId()));
            box.setMaxWidth(Double.MAX_VALUE);
            box.getStyleClass().add("folder-chat");
            box.selectedProperty().addListener((o, a, b) -> { if (b) f.chats.add(c.getChatId()); else f.chats.remove(c.getChatId()); });
            list.getChildren().add(box);
        }

        Button cancel = Sheets.cancel(), ok = Sheets.button(tr("common.save", "Зберегти"), "lu-dialog-primary");
        ok.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(() -> name.getText().isBlank(), name.textProperty()));
        body.getChildren().addAll(name, Sheets.caption(tr("folder.types", "Додати всі чати")), types,
                Sheets.caption(tr("folder.among", "Серед них показувати")), unread, unmuted,
                Sheets.caption(tr("folder.chats", "Окремі чати — видно завжди")), Sheets.scroll(list, 190));
        Button delete = source == null ? null : Sheets.button(tr("folder.delete", "Видалити папку"), "sheet-danger-link");
        if (delete != null) body.getChildren().add(delete);
        body.getChildren().add(Sheets.row(cancel, ok));

        Runnable close = host.sheet(body, 380);
        cancel.setOnAction(e -> close.run());
        ok.setOnAction(e -> {
            f.name = name.getText().trim();
            f.unreadOnly = unread.isSelected();
            f.skipMuted = unmuted.isSelected();
            close.run();
            saved.accept(f);
        });
        if (delete != null) delete.setOnAction(e -> {
            close.run();
            confirmDelete(host, deleted);
        });
    }

    public static void confirmDelete(Sheets.Host host, Runnable deleted) {
        Sheets.confirm(host, tr("folder.delete", "Видалити папку") + "?", tr("folder.delete_text", "Чати залишаться на місці."),
                tr("chatmenu.delete_btn", "Видалити"), deleted);
    }

    private static ToggleButton type(ChatFolders.Folder f, String type, String title) {
        ToggleButton b = new ToggleButton(title);
        b.setSelected(f.types.contains(type));
        b.setMaxWidth(Double.MAX_VALUE);
        b.setAlignment(Pos.CENTER);
        b.getStyleClass().add("folder-type");
        HBox.setHgrow(b, Priority.ALWAYS);
        b.selectedProperty().addListener((o, a, on) -> { if (on) f.types.add(type); else f.types.remove(type); });
        return b;
    }
}
