package edu.linkup.controller.chat;

import edu.linkup.model.Message;
import javafx.event.EventHandler;
import javafx.scene.Node;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;

import java.util.List;

/**
 * Перехід до результату пошуку в стрічці: знайти рядок повідомлення і (для голосового)
 * розгорнути розшифровку в бульбашці. Прокрутку й спалах робить екран чату — тут лише те,
 * що можна перевірити без нього.
 */
public final class SearchJump {

    private SearchJump() {}

    /** Рядок стрічки з повідомленням id (userData рядка — {@link Message}); null — його немає в стрічці. */
    public static Node findRow(List<Node> rows, String messageId) {
        if (messageId == null) return null;
        for (Node node : rows) {
            if (node.getUserData() instanceof Message m && messageId.equals(m.getId())) return node;
        }
        return null;
    }

    /**
     * Розгорнути розшифровку голосового в рядку — так само, як клік по кнопці «в текст».
     * Нічого не робить, якщо в рядку немає голосового або розшифровку вже видно.
     *
     * @return true, якщо кнопку «натиснуто»
     */
    public static boolean expandTranscript(Node row) {
        if (row == null) return false;
        Node transcript = row.lookup(".voice-transcript");
        Node toggle = row.lookup(".voice-transcribe");
        if (transcript == null || toggle == null || transcript.isVisible()) return false;
        EventHandler<? super MouseEvent> click = toggle.getOnMouseClicked();
        if (click == null) return false;
        click.handle(new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
                false, false, false, false, false, false, false, true, false, true, null));
        return true;
    }
}
