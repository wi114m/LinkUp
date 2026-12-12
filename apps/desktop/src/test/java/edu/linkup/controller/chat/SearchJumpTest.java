package edu.linkup.controller.chat;

import edu.linkup.model.Message;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** Перехід до знайденого повідомлення: пошук рядка в стрічці й розгортання розшифровки. */
class SearchJumpTest {

    @BeforeAll
    static void fx() { Fx.start(); }

    private static HBox row(String id) {
        HBox row = new HBox();
        row.getStyleClass().add("msg-row");
        row.setUserData(new Message(id, "c1", "u1", null, "текст", LocalDateTime.now(), true, null, null, false));
        return row;
    }

    /** Рядок із голосовим, зібраний як у MainController.createVoicePlayer: кнопка «в текст» і схована розшифровка. */
    private static HBox voiceRow(String id, AtomicInteger clicks) {
        HBox row = row(id);
        StackPane toggle = new StackPane();
        toggle.getStyleClass().add("voice-transcribe");
        Label transcript = new Label();
        transcript.getStyleClass().add("voice-transcript");
        transcript.setVisible(false);
        toggle.setOnMouseClicked(e -> { clicks.incrementAndGet(); transcript.setVisible(true); e.consume(); });
        row.getChildren().add(new VBox(new HBox(toggle), transcript));
        return row;
    }

    @Test
    void findsRowByMessageId() throws Exception {
        Fx.run(() -> {
            HBox a = row("a"), b = row("b");
            List<Node> rows = List.of(new Label("дата"), a, b);
            assertSame(b, SearchJump.findRow(rows, "b"));
            assertSame(a, SearchJump.findRow(rows, "a"));
            assertNull(SearchJump.findRow(rows, "немає"), "повідомлення поза стрічкою");
            assertNull(SearchJump.findRow(rows, null));
        });
    }

    @Test
    void expandsTranscriptOnceLikeAClick() throws Exception {
        Fx.run(() -> {
            AtomicInteger clicks = new AtomicInteger();
            HBox row = voiceRow("v1", clicks);
            assertTrue(SearchJump.expandTranscript(row));
            assertEquals(1, clicks.get());
            assertTrue(row.lookup(".voice-transcript").isVisible());
            // уже розгорнуто — повторний перехід не згортає розшифровку
            assertFalse(SearchJump.expandTranscript(row));
            assertEquals(1, clicks.get());
        });
    }

    @Test
    void textRowHasNoTranscriptToExpand() throws Exception {
        Fx.run(() -> {
            assertFalse(SearchJump.expandTranscript(row("t1")));
            assertFalse(SearchJump.expandTranscript(null));
        });
    }
}
