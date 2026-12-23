package edu.linkup.controller.chat;

import javafx.embed.swing.SwingFXUtils;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.File;

import static org.junit.jupiter.api.Assertions.*;

class ChatInputTest {

    @BeforeAll static void fx() { Fx.start(); }

    private static ChatInput shown() {
        ChatInput in = new ChatInput();
        HBox.setHgrow(in, Priority.ALWAYS);
        StackPane root = new StackPane(new HBox(in));
        new Scene(root, 300, 400);
        root.applyCss();
        root.layout();
        return in;
    }

    private static void press(ChatInput in, KeyCode k, boolean shift) {
        in.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", k, shift, false, false, false));
    }

    @Test void enterSendsAndShiftEnterBreaksLine() throws Exception {
        Fx.run(() -> {
            ChatInput in = shown();
            int[] sent = {0};
            in.setOnSend(() -> sent[0]++);
            in.setText("один");
            in.end();
            press(in, KeyCode.ENTER, true);
            assertEquals("один\n", in.getText());
            assertEquals(0, sent[0]);
            press(in, KeyCode.ENTER, false);
            assertEquals("один\n", in.getText(), "Enter не вставляє рядок");
            assertEquals(1, sent[0]);
        });
    }

    @Test void enterTakenByHintsDoesNotSend() throws Exception {
        Fx.run(() -> {
            ChatInput in = shown();
            int[] sent = {0};
            in.setOnSend(() -> sent[0]++);
            in.addEventFilter(KeyEvent.KEY_PRESSED, KeyEvent::consume);   // так роблять підказки згадок і команд
            press(in, KeyCode.ENTER, false);
            assertEquals(0, sent[0]);
        });
    }

    @Test void upEditsOnlyFromEmptyField() throws Exception {
        Fx.run(() -> {
            ChatInput in = shown();
            int[] edits = {0};
            in.setOnEditLast(() -> { edits[0]++; return true; });
            in.setText("чернетка");
            press(in, KeyCode.UP, false);
            assertEquals(0, edits[0]);
            in.clear();
            press(in, KeyCode.UP, false);
            assertEquals(1, edits[0]);
        });
    }

    @Test void growsUpToLimit() throws Exception {
        Fx.run(() -> {
            ChatInput in = shown();
            double one = in.prefHeight(300);
            in.setText("а\n");
            assertTrue(in.prefHeight(300) > one * 1.3, "порожній новий рядок теж видно");
            in.setText("а\nб\nв");
            double three = in.prefHeight(300);
            in.setText("а\n".repeat(40));
            double many = in.prefHeight(300);
            assertTrue(three > one * 1.6, one + " → " + three);
            in.setText("а\n".repeat(80));
            assertEquals(many, in.prefHeight(300));
            in.setText("слово ".repeat(30));
            assertTrue(in.prefHeight(300) > one, "довгий рядок переноситься");
        });
    }

    @Test void editableTextExcludesMediaAndCards() {
        assertTrue(OutboxView.isEditableText("Привіт\nсвіте"));
        assertFalse(OutboxView.isEditableText("IMAGE:https://x/y.png"));
        assertFalse(OutboxView.isEditableText("VOICE:https://x/y.m4a|7000|44"));
        assertFalse(OutboxView.isEditableText("POLL:{\"q\":\"?\"}"));
    }

    @Test void screenshotWithZeroAlphaStaysVisible() throws Exception {
        WritableImage shot = new WritableImage(4, 4);
        int[] px = new int[16];
        java.util.Arrays.fill(px, 0x00336699);
        shot.getPixelWriter().setPixels(0, 0, 4, 4, PixelFormat.getIntArgbPreInstance(), px, 0, 4);
        File f = FileDrop.save(shot);
        Image back = SwingFXUtils.toFXImage(javax.imageio.ImageIO.read(f), null);
        assertEquals(0xFF336699, back.getPixelReader().getArgb(1, 1));
    }
}
