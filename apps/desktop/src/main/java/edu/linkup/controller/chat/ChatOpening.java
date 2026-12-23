package edu.linkup.controller.chat;

import edu.linkup.utils.Motion;
import edu.linkup.utils.Shots;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.Rectangle;

/**
 * Одна колонка: чат розгортається зі свого рядка над затемненим списком, а «назад» складається туди ж.
 * Летить лише фон чату з обрізанням, тож текст не масштабується й не мерехтить.
 */
public final class ChatOpening {

    private static final double DIM = 0.32, RADIUS = 14;

    private static Motion.Run running;

    private ChatOpening() { }

    /** Знімок списку, зроблений до перемикання. */
    public static final class From {
        ImageView list;
        double x, y, w, h;
    }

    /** row — рядок чату; null — чат відкрили не зі списку (пошук, сповіщення), тоді він піднімається знизу. */
    public static From capture(Region column, Node row) {
        finish();
        if (Motion.reduced() || !column.isVisible()) return null;
        From f = new From();
        f.list = Shots.of(column);
        if (f.list == null) return null;
        Bounds c = column.localToScene(column.getLayoutBounds());
        Bounds b = row == null || row.getScene() == null ? null : row.localToScene(row.getLayoutBounds());
        if (b == null || b.getMaxY() < c.getMinY() || b.getMinY() > c.getMaxY()) {
            f.x = c.getMinX() + 24;
            f.y = c.getMinY() + c.getHeight() * 0.5;
            f.w = c.getWidth() - 48;
            f.h = 64;
        } else {
            f.x = b.getMinX();
            f.y = b.getMinY();
            f.w = b.getWidth();
            f.h = b.getHeight();
        }
        return f;
    }

    /** pane — колонка чату, яку щойно показали; back — колір тла вікна. */
    public static void open(Pane root, Region pane, From f, Color back) {
        if (f == null || !(pane.getParent() instanceof Pane parent)) return;
        parent.applyCss();
        parent.layout();
        if (pane.getWidth() <= 0) return;
        Rectangle dim = new Rectangle(pane.getWidth(), pane.getHeight(), Color.BLACK);
        Rectangle plate = new Rectangle();   // тло чату може бути напівпрозорим
        plate.setFill(back);
        Pane under = new Pane(f.list, dim, plate);
        under.setManaged(false);
        under.setMouseTransparent(true);
        under.relocate(pane.getLayoutX(), pane.getLayoutY());
        parent.getChildren().add(parent.getChildren().indexOf(pane), under);

        Rectangle clip = new Rectangle();
        Node oldClip = pane.getClip();
        pane.setClip(clip);
        Point2D at = pane.sceneToLocal(f.x, f.y);
        running = Motion.run(Motion.T_SLOW.toMillis() + 40, ms -> {
            double p = ms / (Motion.T_SLOW.toMillis() + 40), k = Motion.EASE_IN_OUT.interpolate(0.0, 1.0, p);
            frame(clip, at, f, pane, k);
            copy(clip, plate);
            pane.setOpacity(SendMorph.clamp(p / 0.35));
            plate.setOpacity(SendMorph.clamp(p / 0.25));
            dim.setOpacity(DIM * k);
        }, () -> pane.getScene() != null, () -> {
            running = null;
            pane.setClip(oldClip);
            pane.setOpacity(1);
            parent.getChildren().remove(under);
        });
    }

    /** Знімок чату складається в рядок над списком, який уже знову на екрані. */
    public static void close(Pane root, ImageView chat, Node row, Region column, Color back) {
        finish();
        if (chat == null || Motion.reduced()) return;
        column.getParent().applyCss();
        column.getParent().layout();
        Point2D origin = root.sceneToLocal(column.localToScene(0, 0));
        From f = new From();
        Bounds b = row == null || row.getScene() == null ? null : row.localToScene(row.getLayoutBounds());
        boolean known = b != null && b.getMinY() < column.localToScene(column.getLayoutBounds()).getMaxY();
        Point2D at = known ? column.sceneToLocal(b.getMinX(), b.getMinY()) : new Point2D(24, column.getHeight() * 0.5);
        f.w = known ? b.getWidth() : column.getWidth() - 48;
        f.h = known ? b.getHeight() : 64;

        Rectangle dim = new Rectangle(column.getWidth(), column.getHeight(), Color.BLACK);
        Rectangle clip = new Rectangle();
        Rectangle plate = new Rectangle();
        plate.setFill(back);
        chat.setClip(clip);
        Pane layer = new Pane(dim, plate, chat);
        layer.setManaged(false);
        layer.setMouseTransparent(true);
        layer.relocate(origin.getX(), origin.getY());
        root.getChildren().add(layer);
        double total = Motion.T_BASE.toMillis() + 20;
        running = Motion.run(total, ms -> {
            double p = ms / total, k = 1 - Motion.EASE_IN_OUT.interpolate(0.0, 1.0, p);
            frame(clip, at, f, column, k);
            copy(clip, plate);
            chat.setOpacity(1 - SendMorph.clamp((p - 0.35) / 0.5));
            plate.setOpacity(1 - SendMorph.clamp((p - 0.55) / 0.45));
            dim.setOpacity(DIM * k);
        }, () -> column.getScene() != null, () -> {
            running = null;
            root.getChildren().remove(layer);
        });
    }

    public static void finish() {
        if (running != null) running.finish();
    }

    /** k = 0 — рядок списку, 1 — уся колонка. */
    private static void frame(Rectangle r, Point2D at, From f, Region full, double k) {
        r.setX(SendMorph.lerp(at.getX(), 0, k));
        r.setY(SendMorph.lerp(at.getY(), 0, k));
        r.setWidth(SendMorph.lerp(f.w, full.getWidth(), k));
        r.setHeight(SendMorph.lerp(f.h, full.getHeight(), k));
        r.setArcWidth(SendMorph.lerp(RADIUS * 2, 0, k));
        r.setArcHeight(SendMorph.lerp(RADIUS * 2, 0, k));
    }

    private static void copy(Rectangle a, Rectangle b) {
        b.setX(a.getX());
        b.setY(a.getY());
        b.setWidth(a.getWidth());
        b.setHeight(a.getHeight());
        b.setArcWidth(a.getArcWidth());
        b.setArcHeight(a.getArcHeight());
    }

    /** Суцільний колір тла вузла або запасний. */
    public static Color background(Region r, Color fallback) {
        if (r.getBackground() == null || r.getBackground().getFills().isEmpty()) return fallback;
        Paint p = r.getBackground().getFills().get(0).getFill();
        return p instanceof Color c && c.getOpacity() > 0.95 ? c : fallback;
    }
}
