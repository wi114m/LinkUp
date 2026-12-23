package edu.linkup.controller.chat;

import edu.linkup.utils.Motion;
import edu.linkup.utils.Shots;
import java.util.ArrayList;
import java.util.List;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Rectangle;

/**
 * Політ фото з вікна надсилання в бульбашку: кадр відривається від прев'ю, невеликою дугою летить на свою плитку,
 * дорогою набуваючи її розміру й заокруглення. Поки бульбашка готується, кадри чекають там, де були.
 */
final class MediaFlight {

    private static final double TOTAL = 600, STAGGER = 35;

    private final Pane root;
    private final Pane layer = new Pane();
    private final List<Thumb> thumbs = new ArrayList<>();
    private Motion.Run running;

    private static final class Thumb {
        final ImageView view = new ImageView();
        final Rectangle clip = new Rectangle();
        Image image;
        boolean visible;   // false — прев'ю було за краєм стрічки, кадр виринає біля плитки
        double cx, cy, w, h;

        /** Кадр «по центру з обрізанням» у прямокутнику w×h. */
        void place(double x, double y, double tw, double th, double radius) {
            double iw = image.getWidth(), ih = image.getHeight(), s = Math.max(tw / iw, th / ih);
            double vw = Math.min(iw, tw / s), vh = Math.min(ih, th / s);
            view.setViewport(new Rectangle2D((iw - vw) / 2, (ih - vh) / 2, vw, vh));
            view.setFitWidth(tw);
            view.setFitHeight(th);
            view.relocate(x - tw / 2, y - th / 2);
            clip.setWidth(tw);
            clip.setHeight(th);
            clip.setArcWidth(radius * 2);
            clip.setArcHeight(radius * 2);
        }
    }

    private MediaFlight(Pane root) {
        this.root = root;
        layer.setManaged(false);
        layer.setMouseTransparent(true);
    }

    /** Зняти кадри з прев'ю; viewport — видима частина стрічки мініатюр або null. */
    static MediaFlight capture(Pane root, List<? extends Node> previews, Node viewport) {
        if (Motion.reduced() || root == null) return null;
        MediaFlight f = new MediaFlight(root);
        Bounds seen = viewport == null ? null : viewport.localToScene(viewport.getLayoutBounds());
        for (Node n : previews) {
            ImageView shot = Shots.of(n);
            if (shot == null) return null;
            Bounds b = n.localToScene(n.getLayoutBounds());
            Thumb t = new Thumb();
            t.image = shot.getImage();
            Point2D c = root.sceneToLocal(b.getCenterX(), b.getCenterY());
            t.cx = c.getX();
            t.cy = c.getY();
            t.w = b.getWidth();
            t.h = b.getHeight();
            t.visible = seen == null || seen.contains(b.getCenterX(), b.getCenterY());
            t.view.setImage(t.image);
            t.view.setManaged(false);
            t.view.setClip(t.clip);
            t.view.setOpacity(t.visible ? 1 : 0);
            t.place(t.cx, t.cy, t.w, t.h, 10);
            f.thumbs.add(t);
            f.layer.getChildren().add(t.view);
        }
        root.getChildren().add(f.layer);
        return f;
    }

    /** Чат уже інший або бульбашки не буде. */
    void cancel() {
        if (running != null) running.finish();
        root.getChildren().remove(layer);
    }

    /**
     * @param bubble бульбашка (прозора, поки кадри в дорозі)
     * @param tiles  плитки в тому ж порядку, що й прев'ю
     * @param images чіткіші копії кадрів (null — летить знімок прев'ю)
     */
    void fly(Node bubble, List<? extends Node> tiles, List<Image> images, RowWave wave) {
        int n = Math.min(tiles.size(), thumbs.size());
        for (int i = 0; i < thumbs.size(); i++) {
            Thumb t = thumbs.get(i);
            if (i >= n) { t.view.setVisible(false); continue; }
            Image sharp = i < images.size() ? images.get(i) : null;
            if (sharp != null && !sharp.isError() && sharp.getWidth() > 0) {
                t.image = sharp;
                t.view.setImage(sharp);
            }
        }
        // шар міг опинитися під вікном, що саме зникає
        layer.toFront();
        bubble.setOpacity(0);
        if (wave != null) wave.start();
        double end = TOTAL + STAGGER * Math.max(0, n - 1);
        running = Motion.run(end + 90, ms -> {
            for (int i = 0; i < n; i++) {
                Thumb t = thumbs.get(i);
                double sec = Math.max(0, ms - STAGGER * i) / 1000;
                double k = Motion.spring(sec, 17, 1), ky = Motion.spring(sec, 14, 0.68);
                Node tile = tiles.get(i);
                Bounds b = tile.localToScene(tile.getLayoutBounds());
                Point2D c = root.sceneToLocal(b.getCenterX(), b.getCenterY());
                double w0 = t.visible ? t.w : b.getWidth() * 0.6, h0 = t.visible ? t.h : b.getHeight() * 0.6;
                double x0 = t.visible ? t.cx : c.getX(), y0 = t.visible ? t.cy : c.getY() + b.getHeight() * 0.5;
                t.place(SendMorph.lerp(x0, c.getX(), k), SendMorph.lerp(y0, c.getY(), ky),
                        SendMorph.lerp(w0, b.getWidth(), k), SendMorph.lerp(h0, b.getHeight(), k), SendMorph.lerp(10, n > 1 ? 4 : 9, k));
                if (!t.visible) t.view.setOpacity(SendMorph.clamp(sec * 10));
            }
            bubble.setOpacity(SendMorph.clamp((ms - end + 180) / 160));   // раніше визирала б з-під кадрів
            layer.setOpacity(1 - SendMorph.clamp((ms - end) / 90));
            if (wave != null) wave.frame(ms);
        }, () -> bubble.getScene() != null, () -> {
            running = null;
            bubble.setOpacity(1);
            root.getChildren().remove(layer);
            if (wave != null) wave.end();
        });
    }
}
