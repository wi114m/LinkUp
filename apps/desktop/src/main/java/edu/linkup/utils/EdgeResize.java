package edu.linkup.utils;

import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;

import java.util.function.BooleanSupplier;

/** Зміна розміру вікна без системної рамки за його краї. На Windows це робить {@link NativeWindow}. */
public final class EdgeResize {

    private static final double EDGE = 6;

    private final Stage stage;
    private final BooleanSupplier locked;
    private int dx, dy;               // який край тягнуть: -1, 0 або 1
    private double pressX, pressY;
    private Rectangle2D start;
    private Cursor shown;

    private EdgeResize(Stage stage, BooleanSupplier locked) {
        this.stage = stage;
        this.locked = locked;
    }

    /** @param locked коли розмір міняти не можна (вікно розгорнуте) */
    public static void install(Stage stage, BooleanSupplier locked) {
        EdgeResize r = new EdgeResize(stage, locked);
        Scene s = stage.getScene();
        s.addEventFilter(MouseEvent.MOUSE_MOVED, r::moved);
        s.addEventFilter(MouseEvent.MOUSE_PRESSED, r::pressed);
        s.addEventFilter(MouseEvent.MOUSE_DRAGGED, r::dragged);
        s.addEventFilter(MouseEvent.MOUSE_RELEASED, r::released);
    }

    static int side(double pos, double size) {
        return pos < EDGE ? -1 : pos >= size - EDGE ? 1 : 0;
    }

    /** Новий прямокутник вікна; протилежний край стоїть на місці, менше за мінімум не стискаємо. */
    static Rectangle2D resized(Rectangle2D r, int dx, int dy, double mx, double my, double minW, double minH) {
        double w = Math.max(minW, r.getWidth() + dx * mx), h = Math.max(minH, r.getHeight() + dy * my);
        return new Rectangle2D(dx < 0 ? r.getMaxX() - w : r.getMinX(), dy < 0 ? r.getMaxY() - h : r.getMinY(), w, h);
    }

    private void moved(MouseEvent e) {
        boolean on = !locked.getAsBoolean();
        Cursor c = on ? cursor(side(e.getSceneX(), stage.getWidth()), side(e.getSceneY(), stage.getHeight())) : null;
        if (c == shown) return;
        shown = c;
        stage.getScene().setCursor(c);
    }

    private void pressed(MouseEvent e) {
        if (e.getButton() != MouseButton.PRIMARY || locked.getAsBoolean()) return;
        dx = side(e.getSceneX(), stage.getWidth());
        dy = side(e.getSceneY(), stage.getHeight());
        if (dx == 0 && dy == 0) return;
        pressX = e.getScreenX();
        pressY = e.getScreenY();
        start = new Rectangle2D(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight());
        e.consume();
    }

    private void dragged(MouseEvent e) {
        if (start == null) return;
        Rectangle2D r = resized(start, dx, dy, e.getScreenX() - pressX, e.getScreenY() - pressY, stage.getMinWidth(), stage.getMinHeight());
        if (dx < 0) stage.setX(r.getMinX());
        if (dy < 0) stage.setY(r.getMinY());
        if (dx != 0) stage.setWidth(r.getWidth());
        if (dy != 0) stage.setHeight(r.getHeight());
        e.consume();
    }

    private void released(MouseEvent e) {
        if (start == null) return;
        start = null;
        e.consume();
    }

    private static Cursor cursor(int dx, int dy) {
        if (dx == 0 && dy == 0) return null;
        if (dx == 0) return dy < 0 ? Cursor.N_RESIZE : Cursor.S_RESIZE;
        if (dy == 0) return dx < 0 ? Cursor.W_RESIZE : Cursor.E_RESIZE;
        return dx < 0 ? (dy < 0 ? Cursor.NW_RESIZE : Cursor.SW_RESIZE) : (dy < 0 ? Cursor.NE_RESIZE : Cursor.SE_RESIZE);
    }
}
