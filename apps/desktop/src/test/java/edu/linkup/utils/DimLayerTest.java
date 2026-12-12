package edu.linkup.utils;

import javafx.animation.Interpolator;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.effect.ColorAdjust;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DimLayerTest {

    @BeforeAll
    static void boot() { Fx.start(); }

    private static Region island(Color c, double w) {
        Region r = new Region();
        r.setBackground(new Background(new BackgroundFill(c, new CornerRadii(18), Insets.EMPTY)));
        r.setPrefSize(w, 200);
        return r;
    }

    private record Ui(Stage stage, StackPane root, HBox islands, DimLayer dim) {}

    private static Ui ui() {
        HBox islands = new HBox(20, island(Color.web("#4a90d9"), 150), island(Color.web("#e8a33d"), 200));
        islands.setPadding(new Insets(10));
        StackPane root = new StackPane(islands);
        root.setBackground(new Background(new BackgroundFill(Color.web("#7fbf7f"), null, null)));
        DimLayer dim = new DimLayer(islands);
        root.getChildren().add(dim);
        Stage stage = new Stage();
        stage.setScene(new Scene(root, 420, 240));
        stage.show();
        root.applyCss();
        root.layout();
        return new Ui(stage, root, islands, dim);
    }

    @Test
    void islandsModeCoversEachIslandWithItsCorners() throws Exception {
        Fx.run(() -> {
            Ui u = ui();
            u.dim.animateTo(DimLayer.Mode.ISLANDS, 0.15, Duration.millis(1), Interpolator.LINEAR);
            assertTrue(u.dim.isVisible());
            assertEquals(2, u.dim.getChildren().size());
            Region first = (Region) u.dim.getChildren().get(0);
            assertEquals(10, first.getLayoutX(), 0.5);
            assertEquals(150, first.getWidth(), 0.5);
            assertEquals(18, first.getBackground().getFills().get(0).getRadii().getTopLeftHorizontalRadius(), 0.01);
            assertTrue(u.dim.isMouseTransparent());
            u.stage.close();
        });
    }

    @Test
    void hidesItselfAfterFadingOut() throws Exception {
        DimLayer dim = Fx.call(() -> {
            Ui u = ui();
            u.dim.animateTo(DimLayer.Mode.FULL, 0.25, Duration.millis(1), Interpolator.LINEAR);
            u.dim.animateTo(DimLayer.Mode.FULL, 0, Duration.millis(30), Interpolator.LINEAR);
            return u.dim;
        });
        Fx.waitUntil("шар сховався", () -> !dim.isVisible() && dim.getChildren().isEmpty());
        Fx.run(() -> assertEquals(0, dim.getOpacity(), 1e-9));
    }

    /** Чорний шар з непрозорістю k має давати ті самі пікселі, що ColorAdjust brightness −k. */
    @Test
    void looksLikeTheOldColorAdjust() throws Exception {
        Fx.run(() -> {
            Ui u = ui();
            u.islands.setEffect(new ColorAdjust(0, 0, -0.15, 0));
            WritableImage before = u.root.snapshot(new SnapshotParameters(), null);
            u.islands.setEffect(null);
            u.dim.animateTo(DimLayer.Mode.ISLANDS, 0.15, Duration.millis(1), Interpolator.LINEAR);
            u.dim.setOpacity(0.15);   // кінцевий стан без очікування анімації
            WritableImage after = u.root.snapshot(new SnapshotParameters(), null);
            int[][] pts = {{80, 110}, {290, 110}, {165, 110}, {5, 5}, {100, 15}};
            for (int[] p : pts) {
                Color a = before.getPixelReader().getColor(p[0], p[1]);
                Color b = after.getPixelReader().getColor(p[0], p[1]);
                String at = " у точці " + p[0] + "," + p[1];
                assertEquals(a.getRed(), b.getRed(), 2.5 / 255, "R" + at);
                assertEquals(a.getGreen(), b.getGreen(), 2.5 / 255, "G" + at);
                assertEquals(a.getBlue(), b.getBlue(), 2.5 / 255, "B" + at);
            }
            u.stage.close();
        });
    }

    @Test
    void pulseFollowsManualOverride() {
        System.clearProperty("javafx.animation.pulse");
        System.setProperty("linkup.pulse", "144");
        try {
            edu.linkup.Launcher.configurePulse();
            assertEquals("144", System.getProperty("javafx.animation.pulse"));
            System.clearProperty("javafx.animation.pulse");
            System.setProperty("linkup.pulse", "30");    // нижче 60 не опускаємось
            edu.linkup.Launcher.configurePulse();
            assertNull(System.getProperty("javafx.animation.pulse"));
        } finally {
            System.clearProperty("linkup.pulse");
            System.clearProperty("javafx.animation.pulse");
        }
    }
}
