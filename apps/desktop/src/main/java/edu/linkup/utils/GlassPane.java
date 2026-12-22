package edu.linkup.utils;

import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;

/**
 * Підкладка панелі: рівна поверхня кольору теми з заокругленням і тонкою рамкою.
 * Додається першою дитиною панелі, під вмістом. Кольори — .glass-tint і .glass-border у CSS.
 */
public class GlassPane extends StackPane {

    private final Region tint = new Region();
    private final Region border = new Region();
    private final Rectangle clip = new Rectangle();
    private final DoubleProperty cornerRadius = new SimpleDoubleProperty(this, "cornerRadius", Design.R_PANEL);

    public GlassPane() {
        getStyleClass().add("glass-pane");
        setMouseTransparent(true);
        setPickOnBounds(false);
        tint.getStyleClass().add("glass-tint");
        border.getStyleClass().add("glass-border");
        getChildren().addAll(tint, border);

        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        setClip(clip);
        cornerRadius.addListener((o, a, b) -> applyRadius());
        applyRadius();
    }

    private void applyRadius() {
        double r = cornerRadius.get();
        clip.setArcWidth(r * 2);
        clip.setArcHeight(r * 2);
        String s = "-fx-background-radius: " + r + "; -fx-border-radius: " + r + ";";
        tint.setStyle(s);
        border.setStyle(s);
    }

    public double getCornerRadius() { return cornerRadius.get(); }
    public void setCornerRadius(double v) { cornerRadius.set(v); }
    public DoubleProperty cornerRadiusProperty() { return cornerRadius; }
}
