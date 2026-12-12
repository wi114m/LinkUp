package edu.linkup.controller.chat;

import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Розшифровка голосового: скелет → текст → згортання, і щоб текст ніколи не обрізався «…». */
class TranscriptRevealTest {

    @BeforeAll
    static void fx() { Fx.start(); }

    private static void settle(VBox root) throws Exception {
        Thread.sleep((long) TranscriptReveal.DURATION.toMillis() + 250);
        Fx.run(() -> { root.applyCss(); root.layout(); });
    }

    @Test
    void loadingThenTextThenCollapse() throws Exception {
        Label text = new Label();
        text.getStyleClass().add("voice-transcript");
        text.setWrapText(true);
        text.setMaxWidth(200);
        TranscriptReveal[] r = new TranscriptReveal[1];
        VBox[] root = new VBox[1];
        Fx.run(() -> {
            r[0] = new TranscriptReveal(text);
            root[0] = new VBox(new Label("player"), r[0].node());
            new Scene(root[0], 300, 300);
            root[0].applyCss();
            root[0].layout();
        });
        Pane wrap = r[0].node();
        assertFalse(Fx.call(wrap::isManaged), "спочатку місця під розшифровку немає");

        Fx.run(() -> r[0].loading());
        settle(root[0]);
        assertTrue(Fx.call(wrap::isManaged));
        assertFalse(Fx.call(text::isVisible), "поки розпізнає — лише скелет");
        assertTrue(Fx.call(() -> wrap.getHeight()) > 10, "під скелет відкрито місце");

        String long_ = "Привіт, мій дорогий друже! Це довга розшифровка, яка точно переноситься на кілька рядків.";
        Fx.run(() -> r[0].show(long_));
        settle(root[0]);
        assertTrue(Fx.call(text::isVisible));
        assertEquals(long_, Fx.call(text::getText));
        double textH = Fx.call(() -> text.getHeight());
        assertTrue(textH > 30, "текст у кілька рядків");
        assertTrue(Fx.call(() -> wrap.getHeight()) >= textH - 0.5, "обгортка вміщає весь текст");
        assertEquals(1.0, Fx.call(text::getOpacity), 1e-6);

        Fx.run(() -> r[0].collapse());
        assertFalse(Fx.call(text::isVisible), "одразу після кліку — вже «згорнуто» (для повторного кліку)");
        settle(root[0]);
        assertFalse(Fx.call(wrap::isManaged), "після анімації місце звільнено");
        assertEquals(0, Fx.call(() -> wrap.getHeight()), 0.5);

        Fx.run(() -> r[0].show("ще раз"));
        settle(root[0]);
        assertTrue(Fx.call(text::isVisible), "розгортається знову");
        assertEquals(1.0, Fx.call(wrap::getOpacity), 1e-6);
    }
}
