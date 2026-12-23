package edu.linkup.utils;

import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.ImageView;
import javafx.scene.paint.Color;
import javafx.scene.transform.Transform;

/** Чіткі знімки вузлів для анімацій: з урахуванням масштабу екрана (125 %, 150 %…). */
public final class Shots {

    private Shots() { }

    /** Знімок вузла рівно в його межах (без тіні) або null, якщо вузла ще немає на екрані. */
    public static ImageView of(Node node) {
        if (node == null || node.getScene() == null || node.getScene().getWindow() == null) return null;
        double w = node.getLayoutBounds().getWidth(), h = node.getLayoutBounds().getHeight();
        if (w < 1 || h < 1) return null;
        double k = Math.max(1, node.getScene().getWindow().getOutputScaleX());
        SnapshotParameters p = new SnapshotParameters();
        p.setFill(Color.TRANSPARENT);
        p.setTransform(Transform.scale(k, k));
        double x = node.getLayoutX() + node.getLayoutBounds().getMinX() + node.getTranslateX();
        double y = node.getLayoutY() + node.getLayoutBounds().getMinY() + node.getTranslateY();
        p.setViewport(new Rectangle2D(x * k, y * k, Math.ceil(w * k), Math.ceil(h * k)));
        ImageView v = new ImageView(node.snapshot(p, null));
        v.setFitWidth(Math.ceil(w * k) / k);
        v.setFitHeight(Math.ceil(h * k) / k);
        v.setManaged(false);
        v.setMouseTransparent(true);
        return v;
    }
}
