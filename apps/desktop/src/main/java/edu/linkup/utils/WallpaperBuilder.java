package edu.linkup.utils;

import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.ImagePattern;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;

public class WallpaperBuilder {

    // Кешуємо обидва патерни, щоб зміна теми відбувалася миттєво
    private static ImagePattern cachedDarkPattern;
    private static ImagePattern cachedLightPattern;

    // ==========================================================
    // 1. ГЛОБАЛЬНИЙ ФОН (Динамічний градієнт + Дудли)
    // ==========================================================
    /** Стандартний фон у стилі iOS (без «дудлів»). false — повернути старий градієнт із візерунком. */
    private static final boolean IOS_PLAIN = !Boolean.getBoolean("linkup.legacyAurora");

    public static void applyAuroraBackground(Pane targetPane) {
        if (targetPane == null) return;
        targetPane.getChildren().clear();
        targetPane.setEffect(null);

        boolean isDark = true;
        try {
            // Зчитуємо поточну тему з менеджера тем
            isDark = ThemeManager.getInstance().isDarkMode();
        } catch (Exception e) {
            System.out.println("[WallpaperBuilder] Не вдалося визначити тему, використовується темна за замовчуванням");
        }

        // Стиль iOS 18: спокійний системний фон без візерунка (як у Повідомленнях).
        // Ледь помітний вертикальний перелив, щоб матове скло панелей не виглядало «плоскою плямою».
        if (IOS_PLAIN) {
            LinearGradient ios = isDark
                    ? new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                        new Stop(0, Color.web("#0a0a0c")), new Stop(1, Color.web("#000000")))
                    : new LinearGradient(0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                        new Stop(0, Color.web("#f5f5fa")), new Stop(1, Color.web("#ececf2")));
            targetPane.setBackground(new Background(new BackgroundFill(ios, CornerRadii.EMPTY, javafx.geometry.Insets.EMPTY)));
            return;
        }

        LinearGradient gradient;
        BackgroundFill patternFill;

        if (isDark) {
            // 🔥 ТЕМНА ТЕМА: Глибокий космос + світлі дудли
            gradient = new LinearGradient(
                    0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.web("#0d0f24")),
                    new Stop(0.5, Color.web("#1a1c3d")),
                    new Stop(1, Color.web("#25183e"))
            );

            if (cachedDarkPattern == null) {
                cachedDarkPattern = new ImagePattern(generateSvgPattern(Color.web("#ffffff", 0.08)), 0, 0, 250, 250, false);
            }
            patternFill = new BackgroundFill(cachedDarkPattern, CornerRadii.EMPTY, javafx.geometry.Insets.EMPTY);

        } else {
            // ☀️ СВІТЛА ТЕМА: Повітряний градієнт + темні дудли
            gradient = new LinearGradient(
                    0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.web("#e0eafc")),
                    new Stop(0.5, Color.web("#cfdef3")),
                    new Stop(1, Color.web("#eef2f3"))
            );

            if (cachedLightPattern == null) {
                // Збільшили прозорість з 0.05 до 0.15
                cachedLightPattern = new ImagePattern(generateSvgPattern(Color.web("#000000", 0.15)), 0, 0, 250, 250, false);
            }
            patternFill = new BackgroundFill(cachedLightPattern, CornerRadii.EMPTY, javafx.geometry.Insets.EMPTY);
        }

        BackgroundFill gradientFill = new BackgroundFill(gradient, CornerRadii.EMPTY, javafx.geometry.Insets.EMPTY);

        // Накладаємо градієнт, а поверх нього - дудли відповідної теми
        targetPane.setBackground(new Background(gradientFill, patternFill));
    }

    // Додано параметр doodleColor для генерації світлих або темних іконок
    private static Image generateSvgPattern(Color doodleColor) {
        Canvas canvas = new Canvas(250, 250);
        GraphicsContext gc = canvas.getGraphicsContext2D();

        gc.setFill(doodleColor);

        drawDoodle(gc, "M2.01 21L23 12 2.01 3 2 10l15 2-15 2z", 25, 25, 1.3, -15);
        drawDoodle(gc, "M19.35 10.04C18.67 6.59 15.64 4 12 4 9.11 4 6.6 5.64 5.35 8.04 2.34 8.36 0 14c0 3.31 2.69 6 6 6h13c2.76 0 5-2.24 5-5 0-2.64-2.05-4.78-4.65-4.96z", 130, 15, 1.4, 10);
        drawDoodle(gc, "M12 3v10.55c-.59-.34-1.27-.55-2-.55-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4V7h4V3h-6z", 210, 60, 1.3, 25);
        drawDoodle(gc, "M12 17.27L18.18 21l-1.64-7.03L22 9.24l-7.19-.61L12 2 9.19 8.63 2 9.24l5.46 4.73L5.82 21z", 70, 90, 1.1, 45);
        drawDoodle(gc, "M12 21.35l-1.45-1.32C5.4 15.36 2 12.28 2 8.5 2 5.42 4.42 3 7.5 3c1.74 0 3.41.81 4.5 2.09C13.09 3.81 14.76 3 16.5 3 19.58 3 22 5.42 22 8.5c0 3.78-3.4 6.86-8.55 11.54L12 21.35z", 25, 150, 1.2, -20);
        drawDoodle(gc, "M20 2H4c-1.1 0-2 .9-2 2v18l4-4h14c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2z", 150, 100, 1.3, 15);
        drawDoodle(gc, "M7 2v11h3v9l7-12h-4l4-8z", 90, 170, 1.2, -10);
        drawDoodle(gc, "M20 3H4v10c0 2.21 1.79 4 4 4h6c2.21 0 4-1.79 4-4v-3h2c1.11 0 2-.89 2-2V5c0-1.11-.89-2-2-2zm0 5h-2V5h2v3zM4 19h16v2H4z", 200, 180, 1.2, -25);
        drawDoodle(gc, "M17 8C8 10 5.9 16.17 3.82 21.34l1.89.66l.95-2.3c.48.17.98.3 1.34.3 5.1 0 10.9-4.1 12-12z", 35, 210, 1.3, 30);

        SnapshotParameters params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        return canvas.snapshot(params, null);
    }

    private static void drawDoodle(GraphicsContext gc, String svgPath, double x, double y, double scale, double rotateAngle) {
        gc.save();
        gc.translate(x, y);
        gc.scale(scale, scale);
        gc.translate(12, 12);
        gc.rotate(rotateAngle);
        gc.translate(-12, -12);
        gc.beginPath();
        gc.appendSVGPath(svgPath);
        gc.fill();
        gc.restore();
    }

    // ==========================================================
    // ПРЕ-ІНІЦІАЛІЗАЦІЯ (Викликати до завантаження FXML)
    // ==========================================================
    public static void preloadWallpapers() {
        // Генеруємо малюнки у кеш заздалегідь для обох тем
        if (cachedDarkPattern == null) {
            cachedDarkPattern = new ImagePattern(generateSvgPattern(Color.web("#ffffff", 0.08)), 0, 0, 250, 250, false);
        }
        if (cachedLightPattern == null) {
            // Збільшили прозорість з 0.05 до 0.15
            cachedLightPattern = new ImagePattern(generateSvgPattern(Color.web("#000000", 0.15)), 0, 0, 250, 250, false);
        }
        System.out.println("[WallpaperBuilder] Шпалери (світлі та темні) успішно закешовані до запуску UI.");
    }

    // ==========================================================
    // СТАРІ МЕТОДИ (Залишені для сумісності, адаптовані під новий генератор)
    // ==========================================================
    public static StackPane createChatWallpaper() {
        StackPane root = new StackPane();
        root.setStyle("-fx-background-color: #4b6cb7; -fx-background-radius: 15;");

        Pane circlesPane = new Pane();
        Circle tlCircle = new Circle(120, Color.web("#ffffff", 0.04));
        tlCircle.setCenterX(0); tlCircle.setCenterY(0);

        Circle blCircle = new Circle(180, Color.web("#ffffff", 0.04));
        blCircle.setCenterX(0); blCircle.layoutYProperty().bind(root.heightProperty());

        Circle trCircle = new Circle(100, Color.web("#ffffff", 0.03));
        trCircle.layoutXProperty().bind(root.widthProperty()); trCircle.setCenterY(0);

        Circle brCircle1 = new Circle(160, Color.web("#ffffff", 0.03));
        brCircle1.layoutXProperty().bind(root.widthProperty()); brCircle1.layoutYProperty().bind(root.heightProperty());

        Circle brCircle2 = new Circle(90, Color.TRANSPARENT);
        brCircle2.setStroke(Color.web("#ffffff", 0.04)); brCircle2.setStrokeWidth(2);
        brCircle2.layoutXProperty().bind(root.widthProperty().subtract(60));
        brCircle2.layoutYProperty().bind(root.heightProperty().subtract(30));

        circlesPane.getChildren().addAll(tlCircle, blCircle, trCircle, brCircle1, brCircle2);

        Rectangle clipRect = new Rectangle();
        clipRect.widthProperty().bind(root.widthProperty());
        clipRect.heightProperty().bind(root.heightProperty());
        clipRect.setArcWidth(30); clipRect.setArcHeight(30);
        root.setClip(clipRect);

        root.getChildren().add(circlesPane);
        return root;
    }

    public static void applyChatDoodleBackground(Pane targetPane) {
        if (targetPane == null) return;
        targetPane.setEffect(null);

        Color bgColor = Color.web("#2b2854");
        if (cachedDarkPattern == null) {
            cachedDarkPattern = new ImagePattern(generateSvgPattern(Color.web("#ffffff", 0.08)), 0, 0, 250, 250, false);
        }

        CornerRadii radii = new CornerRadii(0, 0, 18, 0, false);
        BackgroundFill solidFill = new BackgroundFill(bgColor, radii, javafx.geometry.Insets.EMPTY);
        BackgroundFill patternFill = new BackgroundFill(cachedDarkPattern, radii, javafx.geometry.Insets.EMPTY);

        targetPane.setBackground(new Background(solidFill, patternFill));
    }

    public static Pane getDoodleOverlay() {
        Pane doodlePane = new Pane();
        if (cachedDarkPattern == null) {
            cachedDarkPattern = new ImagePattern(generateSvgPattern(Color.web("#ffffff", 0.08)), 0, 0, 250, 250, false);
        }

        BackgroundFill patternFill = new BackgroundFill(cachedDarkPattern, new CornerRadii(18), javafx.geometry.Insets.EMPTY);
        doodlePane.setBackground(new Background(patternFill));
        doodlePane.setMouseTransparent(true);

        return doodlePane;
    }
}