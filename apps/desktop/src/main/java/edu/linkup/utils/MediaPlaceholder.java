package edu.linkup.utils;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;

/**
 * Заглушка зниклого медіа: нейтральний заокруглений прямокутник з дрібною перекресленою іконкою
 * картинки (не розтягнутою на весь блок) і, за потреби, короткою підказкою.
 */
public final class MediaPlaceholder {

    private MediaPlaceholder() {}

    /** Material «hide_image»: картинка, перекреслена навскіс (24×24). */
    static final String ICON_NO_IMAGE = "M21 5c0-1.1-.9-2-2-2H5.83L21 18.17V5zM2.81 2.81 1.39 4.22 3 5.83V19c0 1.1.9 2 2 2h13.17"
            + "l1.61 1.61 1.41-1.41L2.81 2.81zM6 17l3-4 2.25 3 .82-1.1 2.1 2.1H6z";

    public static final double DEFAULT_W = 220, DEFAULT_H = 150;

    /** Готова заглушка заданого розміру. */
    public static StackPane create(double w, double h, String hint) {
        StackPane box = new StackPane();
        fill(box, w, h, hint);
        return box;
    }

    /** Перетворити наявний блок медіа на заглушку (кліп блоку теж підганяється). */
    public static void fill(StackPane box, double w, double h, String hint) {
        box.getStyleClass().add("media-missing");
        box.setStyle("-fx-background-color: rgba(128,128,128,0.16); -fx-background-radius: 16; -fx-cursor: default;");
        box.setMinSize(w, h);
        box.setPrefSize(w, h);
        box.setMaxSize(w, h);
        if (box.getClip() instanceof javafx.scene.shape.Rectangle clip) {
            clip.setWidth(w);
            clip.setHeight(h);
        }
        box.setOnMouseClicked(null);

        SVGPath icon = new SVGPath();
        icon.setContent(ICON_NO_IMAGE);
        icon.setStyle("-fx-fill: rgba(128,128,128,0.85);");
        double s = 26 / 24.0;              // дрібна іконка ~26 px незалежно від розміру блоку
        icon.setScaleX(s);
        icon.setScaleY(s);

        VBox content = new VBox(8, icon);
        content.setAlignment(Pos.CENTER);
        if (hint != null && !hint.isBlank() && h >= 70) {
            Label l = new Label(hint);
            l.setWrapText(true);
            l.setMaxWidth(Math.max(80, w - 28));
            l.setAlignment(Pos.CENTER);
            l.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
            l.setStyle("-fx-text-fill: rgba(128,128,128,0.95); -fx-font-size: 11px;");
            content.getChildren().add(l);
        }
        box.getChildren().setAll(content);
    }
}
