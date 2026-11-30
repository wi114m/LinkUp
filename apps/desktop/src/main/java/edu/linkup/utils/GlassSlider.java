package edu.linkup.utils;

import javafx.animation.ScaleTransition;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Insets;
import javafx.scene.Cursor;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.util.Duration;

/**
 * Повзунок для скляних вікон: доріжка, заливка акцентом і круглий бігунок.
 * Завжди вміщається у власні межі (стандартний Slider у склі вилазив за картку).
 */
public class GlassSlider extends Region {

    private static final double THUMB = 18;
    private static final double TRACK = 5;

    private final Region track = new Region();
    private final Region fill = new Region();
    private final Region thumb = new Region();

    private final DoubleProperty min = new SimpleDoubleProperty(0);
    private final DoubleProperty max = new SimpleDoubleProperty(100);
    private final DoubleProperty value = new SimpleDoubleProperty(0);

    private Runnable onRelease;

    public GlassSlider() {
        getStyleClass().add("glass-slider");
        track.getStyleClass().add("glass-slider-track");
        fill.getStyleClass().add("glass-slider-fill");
        thumb.getStyleClass().add("glass-slider-thumb");
        track.setMouseTransparent(true);
        fill.setMouseTransparent(true);
        thumb.setMouseTransparent(true);
        getChildren().addAll(track, fill, thumb);
        setCursor(Cursor.HAND);
        setPadding(new Insets(0));
        setMinHeight(THUMB + 6);
        setPrefHeight(THUMB + 6);
        setMaxHeight(THUMB + 6);
        setPrefWidth(200);

        value.addListener((o, a, b) -> requestLayout());
        min.addListener((o, a, b) -> requestLayout());
        max.addListener((o, a, b) -> requestLayout());

        addEventHandler(MouseEvent.MOUSE_PRESSED, e -> { setFromX(e.getX()); grow(true); });
        addEventHandler(MouseEvent.MOUSE_DRAGGED, e -> setFromX(e.getX()));
        addEventHandler(MouseEvent.MOUSE_RELEASED, e -> {
            grow(false);
            if (onRelease != null) onRelease.run();
        });
    }

    private void setFromX(double x) {
        double w = getWidth() - THUMB;
        if (w <= 0) return;
        double f = Math.max(0, Math.min(1, (x - THUMB / 2) / w));
        value.set(min.get() + f * (max.get() - min.get()));
    }

    private void grow(boolean big) {
        ScaleTransition s = new ScaleTransition(Duration.millis(big ? 140 : 220), thumb);
        s.setToX(big ? 1.2 : 1);
        s.setToY(big ? 1.2 : 1);
        s.setInterpolator(GlassModal.SPRING);
        s.play();
    }

    @Override
    protected void layoutChildren() {
        double w = getWidth(), h = getHeight();
        double range = max.get() - min.get();
        double f = range <= 0 ? 0 : Math.max(0, Math.min(1, (value.get() - min.get()) / range));
        double usable = Math.max(0, w - THUMB);
        double cx = THUMB / 2 + f * usable;
        double ty = (h - TRACK) / 2;

        track.resizeRelocate(THUMB / 2, ty, usable, TRACK);
        fill.resizeRelocate(THUMB / 2, ty, Math.max(0, cx - THUMB / 2), TRACK);
        thumb.resizeRelocate(cx - THUMB / 2, (h - THUMB) / 2, THUMB, THUMB);
    }

    public DoubleProperty valueProperty() { return value; }
    public double getValue() { return value.get(); }
    public void setValue(double v) { value.set(Math.max(min.get(), Math.min(max.get(), v))); }

    public double getMin() { return min.get(); }
    public void setMin(double v) { min.set(v); }
    public double getMax() { return max.get(); }
    public void setMax(double v) { max.set(v); }

    /** Викликається, коли користувач відпустив бігунок (для збереження/важких оновлень). */
    public void setOnRelease(Runnable r) { this.onRelease = r; }
}
