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
    static final String ICON_NO_IMAGE = "M20.25 3.75L3.75 3.75A1.5 1.5 0 0 0 2.25 5.25L2.25 18.75A1.5 1.5 0 0 0 3.75 20.25L9.75 20.25A0.75 0.75 0 0 0 10.46 19.74L11.85 15.57L15.28 14.2A0.76 0.76 0 0 0 15.7 13.78L17.07 10.35L21.24 8.96A0.75 0.75 0 0 0 21.75 8.25L21.75 5.25A1.5 1.5 0 0 0 20.25 3.75ZM10.54 14.76L9.21 18.75L3.75 18.75L3.75 16.12L8.62 11.25L11.48 14.1L10.97 14.3A0.75 0.75 0 0 0 10.54 14.76ZM20.25 7.71L16.26 9.04A0.75 0.75 0 0 0 15.8 9.47L14.42 12.92L12.99 13.5L9.69 10.19A1.5 1.5 0 0 0 7.56 10.19L3.75 14L3.75 5.25L20.25 5.25ZM21.44 10.8A0.75 0.75 0 0 0 20.76 10.7L18.53 11.44A0.75 0.75 0 0 0 18.07 11.88L16.73 15.23L13.38 16.57A0.75 0.75 0 0 0 12.94 17.03L12.2 19.26A0.75 0.75 0 0 0 12.91 20.25L20.25 20.25A1.5 1.5 0 0 0 21.75 18.75L21.75 11.41A0.75 0.75 0 0 0 21.44 10.8ZM20.25 18.75L13.95 18.75L14.26 17.84L17.59 16.5A0.76 0.76 0 0 0 18 16.09L19.34 12.76L20.25 12.45Z"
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
