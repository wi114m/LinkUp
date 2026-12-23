package edu.linkup.controller.chat;

import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;

class BubbleMetaTest {

    @BeforeAll static void fx() { Fx.start(); }

    /**
     * Час поверх фото має від'ємний відступ. Якщо «відступ + найменша висота» дає рівно −1, VBox у JavaFX 17
     * сприймає це як службову мітку і в стиснутій бульбашці крутиться вічно: вікно зависає.
     */
    @Test void squeezedMediaBubbleDoesNotHang() throws Exception {
        for (double metaHeight = 14; metaHeight <= 34; metaHeight++) {
            VBox bubble = new VBox();
            StackPane media = new StackPane();
            media.setId(MessageRenderer.MEDIA_ID);
            media.setPrefSize(200, 200);
            media.setMinSize(200, 200);   // фото має сталий розмір і не стискається
            Region time = new Region();
            time.setMinSize(30, metaHeight);
            time.setPrefSize(30, metaHeight);
            HBox meta = new HBox(time);
            meta.setId(BubbleMeta.ID);
            bubble.getChildren().addAll(media, meta);
            BubbleMeta.place(bubble, true);
            bubble.resize(200, 120);   // так буває, поки стрічка ще не набрала висоту
            Thread t = new Thread(bubble::layout, "squeeze");
            t.setDaemon(true);
            t.start();
            t.join(4000);
            assertFalse(t.isAlive(), "розкладка зависла за висоти часу " + metaHeight);
        }
    }
}
