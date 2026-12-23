package edu.linkup.controller.chat;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.PathElement;
import javafx.scene.text.Text;

/**
 * Де стоїть час повідомлення: у рядку з текстом, якщо є місце; на фото й відео — темною плашкою
 * в куті; під іншим вмістом без бульбашки — такою ж плашкою нижче.
 */
final class BubbleMeta {

    static final String ID = "msg-meta";
    private static final double GAP = 10;
    private static final Text PROBE = new Text();

    private BubbleMeta() {}

    /** Викликати, коли бульбашка зібрана або змінила вигляд (альбом). */
    static void place(VBox bubble, boolean mine) {
        HBox meta = metaOf(bubble);
        if (meta == null) return;
        // VBox у JavaFX 17 тримає −1 за службову мітку. «Від'ємний відступ + найменша висота часу» міг дати
        // рівно −1 (−32 + 24 + 7), і стиснута бульбашка зациклювала розкладку. З нульовою найменшою висотою
        // сума завжди далека від −1, а сама бульбашка не стискається.
        meta.setMinHeight(0);
        bubble.setMinHeight(Region.USE_PREF_SIZE);
        boolean bare = !bubble.getStyleClass().contains(MessageRenderer.SENT)
                && !bubble.getStyleClass().contains(MessageRenderer.RECEIVED);
        meta.getStyleClass().remove("meta-pill");
        if (bare) {
            meta.getStyleClass().add("meta-pill");
            meta.setMaxWidth(Region.USE_PREF_SIZE);
            bubble.setAlignment(mine ? Pos.TOP_RIGHT : Pos.TOP_LEFT);
            boolean overMedia = bubble.lookup("#" + MessageRenderer.MEDIA_ID) != null;
            meta.setMouseTransparent(overMedia);
            VBox.setMargin(meta, overMedia ? new Insets(-32, 7, 7, 7) : Insets.EMPTY);
            return;
        }
        meta.setMaxWidth(Double.MAX_VALUE);
        meta.setMouseTransparent(false);
        bubble.setAlignment(Pos.TOP_LEFT);
        Label text = textOf(bubble);
        if (text == null) { VBox.setMargin(meta, new Insets(-2, 0, 0, 0)); return; }
        if (text.getProperties().putIfAbsent("inline-time", Boolean.TRUE) == null) {
            Runnable fit = () -> fit(text, meta, bubble);
            text.fontProperty().addListener((o, a, b) -> fit.run());
            text.textProperty().addListener((o, a, b) -> fit.run());
            text.maxWidthProperty().addListener((o, a, b) -> fit.run());
            // Ширина часу відома лише після застосування стилів
            meta.widthProperty().addListener((o, a, b) -> { if (a.doubleValue() == 0) Platform.runLater(fit); });
        }
        fit(text, meta, bubble);
    }

    private static void fit(Label text, HBox meta, VBox bubble) {
        double avail = text.getMaxWidth();
        double need = Math.ceil(meta.prefWidth(-1)) + GAP;
        PROBE.setFont(text.getFont());
        PROBE.setText(text.getText());
        PROBE.setWrappingWidth(avail);
        double end = 0;
        for (PathElement e : PROBE.caretShape(PROBE.getText().length(), true)) {
            if (e instanceof MoveTo m) end = Math.max(end, m.getX());
            else if (e instanceof LineTo l) end = Math.max(end, l.getX());
        }
        boolean inline = end + need <= avail;
        text.setMinWidth(inline ? Math.ceil(end + need) : Region.USE_COMPUTED_SIZE);
        double up = inline ? -(Math.ceil(meta.prefHeight(-1)) + bubble.getSpacing() - 2) : -3;
        VBox.setMargin(meta, new Insets(up, 0, 0, 0));
    }

    static HBox metaOf(VBox bubble) {
        for (Node n : bubble.getChildren()) if (n instanceof HBox h && ID.equals(h.getId())) return h;
        return null;
    }

    private static Label textOf(VBox bubble) {
        for (Node n : bubble.getChildren())
            if (n instanceof Label l && l.getProperties().containsKey("adaptive-text")) return l;
        return null;
    }
}
