package edu.linkup.utils;

import javafx.geometry.Rectangle2D;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Зміна розміру за край: протилежний край не рухається, мінімум дотримано. */
class EdgeResizeTest {

    private static final Rectangle2D R = new Rectangle2D(100, 50, 1000, 700);

    @Test
    void edgesAreFound() {
        assertEquals(-1, EdgeResize.side(0, 1000));
        assertEquals(0, EdgeResize.side(500, 1000));
        assertEquals(1, EdgeResize.side(999, 1000));
    }

    @Test
    void oppositeEdgeStays() {
        assertEquals(new Rectangle2D(100, 50, 1080, 760), EdgeResize.resized(R, 1, 1, 80, 60, 480, 600));
        assertEquals(new Rectangle2D(80, 40, 1020, 710), EdgeResize.resized(R, -1, -1, -20, -10, 480, 600));
    }

    @Test
    void neverBelowMinimum() {
        assertEquals(new Rectangle2D(620, 150, 480, 600), EdgeResize.resized(R, -1, -1, 900, 900, 480, 600));
    }
}
