package edu.linkup.utils;

import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.scene.paint.Paint;
import javafx.scene.shape.Rectangle;

/**
 * Квадрат із заокругленими кутами для аватарів. Задається центром і «радіусом» (половиною сторони),
 * тож замінює {@code Circle} без зміни розмітки навколо.
 */
public class Squircle extends Rectangle {

    private final DoubleProperty radius = new SimpleDoubleProperty(this, "radius");
    private final DoubleProperty centerX = new SimpleDoubleProperty(this, "centerX");
    private final DoubleProperty centerY = new SimpleDoubleProperty(this, "centerY");

    public Squircle() {
        this(0);
    }

    public Squircle(double radius) {
        this(0, 0, radius);
    }

    public Squircle(double radius, Paint fill) {
        this(radius);
        setFill(fill);
    }

    public Squircle(double centerX, double centerY, double radius) {
        xProperty().bind(this.centerX.subtract(this.radius));
        yProperty().bind(this.centerY.subtract(this.radius));
        widthProperty().bind(this.radius.multiply(2));
        heightProperty().bind(this.radius.multiply(2));
        // arcWidth — діаметр кута, тому подвійна частка сторони
        arcWidthProperty().bind(this.radius.multiply(4 * Design.AVATAR_CORNER));
        arcHeightProperty().bind(this.radius.multiply(4 * Design.AVATAR_CORNER));
        setSmooth(true);
        this.centerX.set(centerX);
        this.centerY.set(centerY);
        this.radius.set(radius);
    }

    public double getRadius() { return radius.get(); }
    public void setRadius(double v) { radius.set(v); }
    public DoubleProperty radiusProperty() { return radius; }

    public double getCenterX() { return centerX.get(); }
    public void setCenterX(double v) { centerX.set(v); }
    public DoubleProperty centerXProperty() { return centerX; }

    public double getCenterY() { return centerY.get(); }
    public void setCenterY(double v) { centerY.set(v); }
    public DoubleProperty centerYProperty() { return centerY; }
}
