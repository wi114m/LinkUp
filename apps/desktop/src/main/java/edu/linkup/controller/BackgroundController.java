package edu.linkup.controller;

import edu.linkup.utils.ThemeManager;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.stage.FileChooser;
import javafx.scene.image.Image;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

public class BackgroundController {
    @FXML private StackPane rootPane;
    @FXML private HBox modalContent;
    @FXML private Pane previewPane;
    @FXML private Slider blurSlider;
    @FXML private Label lblBlurValue;
    @FXML private FlowPane historyGrid;

    private MainController mainController;
    private ThemesController themesController;
    private String selectedTemplatePath;
    private final GaussianBlur previewEffect = new GaussianBlur(0);

    private static final String DEFAULT_AURORA = "DEFAULT_AURORA";

    public void setup(MainController main, ThemesController themes) {
        this.mainController = main;
        this.themesController = themes;

        String currentBg = ThemeManager.getInstance().getCustomBackgroundPath();
        selectedTemplatePath = (currentBg == null) ? DEFAULT_AURORA : currentBg;

        blurSlider.setValue(ThemeManager.getInstance().getBgBlur());
        lblBlurValue.setText((int) blurSlider.getValue() + "px");

        previewPane.setEffect(previewEffect);
        previewEffect.radiusProperty().bind(blurSlider.valueProperty());

        blurSlider.valueProperty().addListener((obs, oldVal, newVal) -> {
            lblBlurValue.setText(newVal.intValue() + "px");
        });

        updatePreview(selectedTemplatePath);
        renderHistory();
    }

    private void updatePreview(String path) {
        if (path != null && !path.equals(DEFAULT_AURORA) && new File(path).exists()) {
            String url = new File(path).toURI().toString();
            previewPane.setStyle("-fx-background-image: url('" + url + "');");
        } else {
            // Прев'ю для стокової Аврори — красивий фірмовий градієнт
            previewPane.setStyle("-fx-background-color: linear-gradient(to bottom right, #1e1e2f, #2d3436, #6c5ce7);");
        }
    }

    private void renderHistory() {
        historyGrid.getChildren().clear();

        // 🔥 1. СТВОРЮЄМО КРУЖЕЧОК СТОКОВОЇ АВРОРИ (Перший в списку)
        Circle auroraThumb = new Circle(22);
        auroraThumb.setStyle("-fx-cursor: hand;");

        // Малюємо Аврору градієнтом всередині кружка
        LinearGradient auroraGrad = new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.web(edu.linkup.utils.Design.ACCENT)),
                new Stop(1, Color.web("#00cec9"))
        );
        auroraThumb.setFill(auroraGrad);

        // Підсвітка, якщо вибрано сток
        if (selectedTemplatePath.equals(DEFAULT_AURORA)) {
            auroraThumb.setStroke(Color.web(ThemeManager.getInstance().getCurrentAccent()));
            auroraThumb.setStrokeWidth(3);
        } else {
            auroraThumb.setStroke(Color.web("#72767d"));
            auroraThumb.setStrokeWidth(1);
        }

        auroraThumb.setOnMouseClicked(e -> {
            selectedTemplatePath = DEFAULT_AURORA;
            updatePreview(DEFAULT_AURORA);
            renderHistory();
        });
        historyGrid.getChildren().add(auroraThumb);

        // 2. РЕНДЕРИМО ІНШІ КАСТОМНІ КАРТИНКИ З ІСТОРІЇ
        java.util.List<String> bgs = ThemeManager.getInstance().getRecentBackgrounds();
        for (String path : bgs) {
            File file = new File(path);
            if (!file.exists()) continue;

            Circle thumb = new Circle(22);
            thumb.setStyle("-fx-cursor: hand;");
            try {
                thumb.setFill(new javafx.scene.paint.ImagePattern(new Image(file.toURI().toString())));
            } catch (Exception ex) {
                continue;
            }

            if (path.equals(selectedTemplatePath)) {
                thumb.setStroke(Color.web(ThemeManager.getInstance().getCurrentAccent()));
                thumb.setStrokeWidth(3);
            } else {
                thumb.setStroke(Color.web("#72767d"));
                thumb.setStrokeWidth(1);
            }

            thumb.setOnMouseClicked(e -> {
                selectedTemplatePath = path;
                updatePreview(path);
                renderHistory();
            });

            historyGrid.getChildren().add(thumb);
        }
    }

    @FXML
    protected void onUploadNewImage() throws IOException {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(edu.linkup.utils.I18n.tr("appearance.file_chooser_title", "Оберіть зображення"));
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Images", "*.png", "*.jpg", "*.jpeg"));
        File selectedFile = fileChooser.showOpenDialog(rootPane.getScene().getWindow());

        if (selectedFile != null) {
            try {
                String configDir = System.getProperty("user.home") + File.separator + ".linkup";
                String ext = selectedFile.getName().substring(selectedFile.getName().lastIndexOf("."));
                String timestamp = String.valueOf(System.currentTimeMillis());
                File destFile = new File(configDir + File.separator + "chat_wallpaper_" + timestamp + ext);

                Files.copy(selectedFile.toPath(), destFile.toPath(), StandardCopyOption.REPLACE_EXISTING);

                selectedTemplatePath = destFile.getAbsolutePath();
                updatePreview(selectedTemplatePath);

                ThemeManager.getInstance().addBackgroundToHistory(selectedTemplatePath);
                renderHistory();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        if (selectedFile.length() > 20 * 1024 * 1024) { // 20 MB ліміт
            // показати помилку
            return;
        }
        String mimeType = Files.probeContentType(selectedFile.toPath());
        if (mimeType == null || !mimeType.startsWith("image/")) {
            return;
        }
    }

    @FXML
    protected void onApply() {
        if (selectedTemplatePath.equals(DEFAULT_AURORA)) {
            // 🔥 СКИДАННЯ ДО СТОКУ: занулюємо шлях та блюр
            ThemeManager.getInstance().setCustomBackgroundPath(null);
            ThemeManager.getInstance().setBgBlur(0);
        } else {
            // Збереження кастомної теми
            ThemeManager.getInstance().setCustomBackgroundPath(selectedTemplatePath);
            ThemeManager.getInstance().setBgBlur(blurSlider.getValue());
            ThemeManager.getInstance().addBackgroundToHistory(selectedTemplatePath);

            // Автопідбір кольорів Material You
            Image img = new Image(new File(selectedTemplatePath).toURI().toString());
            Color c = extractSmartColor(img);
            ThemeManager.getInstance().setAccentColor(toHex(c));
        }

        if (mainController != null) {
            mainController.refreshBackground();
        }
        onClose();
    }

    @FXML
    protected void onClose() {
        if (rootPane.getScene() != null && rootPane.getScene().getWindow() != null) {
            ((javafx.stage.Stage) rootPane.getScene().getWindow()).close();
        }
    }

    private Color extractSmartColor(Image image) {
        if (image == null || image.isError()) return Color.web("#5865F2");
        int width = (int) image.getWidth(); int height = (int) image.getHeight();
        javafx.scene.image.PixelReader pr = image.getPixelReader();
        if (pr == null) return Color.web("#5865F2");
        double r=0, g=0, b=0; int count=0;
        int stepX = Math.max(1, width / 20); int stepY = Math.max(1, height / 20);
        for (int x=0; x<width; x+=stepX) {
            for (int y=0; y<height; y+=stepY) {
                Color c = pr.getColor(x, y);
                if (c.getSaturation() > 0.25 && c.getBrightness() > 0.25 && c.getBrightness() < 0.85) {
                    r+=c.getRed(); g+=c.getGreen(); b+=c.getBlue(); count++;
                }
            }
        }
        return count > 0 ? Color.color(r/count, g/count, b/count) : Color.web("#5865F2");
    }

    private String toHex(Color c) {
        return String.format("#%02X%02X%02X", (int)(c.getRed()*255), (int)(c.getGreen()*255), (int)(c.getBlue()*255));
    }
}