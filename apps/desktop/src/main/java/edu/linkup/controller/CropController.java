package edu.linkup.controller;

import edu.linkup.utils.ThemeManager;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Rectangle2D;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Slider;
import javafx.scene.effect.DropShadow;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.Shape;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.net.URL;
import java.util.ResourceBundle;
import java.util.function.Consumer;

public class CropController implements Initializable {

    @FXML private VBox contentCard;
    @FXML private ImageView imageView;
    @FXML private ScrollPane scrollPane;
    @FXML private Pane overlayPane;
    @FXML private StackPane imageContainer; // 🔥 Додано нову ноду
    @FXML private Slider zoomSlider;
    @FXML private Button btnSave;
    @FXML private Button btnCancel;
    @FXML private Label lblTitle;
    @FXML private Label lblInstructions;

    private Consumer<Image> onCropAction;
    private double originalWidth;
    private double originalHeight;
    private boolean isCircular = false;
    private double viewportWidth = 300;
    private double viewportHeight = 300;
    private static final double CANVAS_SIZE = 350;
    private static final double MAX_CROP_SIZE = 320;
    private static final Color MASK_COLOR = Color.rgb(15, 15, 18, 0.78); // 🔥 М'якший преміальний колір маски

    private static final Interpolator EASE_ELASTIC = edu.linkup.utils.Motion.SPRING;
    private static final Interpolator EASE_SMOOTH = edu.linkup.utils.Motion.EASE_OUT;
    private boolean isFirstLayout = true;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        setupButtonAnimations();

        // 🔥 ТВОЯ МАГІЯ: Жорстко обрізаємо картку модалки по контуру, ліквідуючи гострі кути
        Rectangle cardClip = new Rectangle();
        cardClip.widthProperty().bind(contentCard.widthProperty());
        cardClip.heightProperty().bind(contentCard.heightProperty());
        cardClip.setArcWidth(40);  // 40 забезпечує ідеальний радіус у 20px, як у CSS
        cardClip.setArcHeight(40);
        contentCard.setClip(cardClip);

        // Кліпінг для внутрішнього віконця самого фото (теж залишаємо заокругленим)
        Rectangle photoClip = new Rectangle(CANVAS_SIZE, CANVAS_SIZE);
        photoClip.setArcWidth(40);
        photoClip.setArcHeight(40);
        scrollPane.getParent().setClip(photoClip);

        Platform.runLater(() -> {
            if (contentCard.getScene() != null) {
                ThemeManager.getInstance().setScene(contentCard.getScene());
            }
        });

        //ЛОКАЛІЗАЦІЯ
        applyTranslations();
        edu.linkup.utils.LanguageManager.getInstance().addLanguageChangeListener(this::applyTranslations);

        Platform.runLater(() -> {
            if (contentCard.getScene() != null) {
                edu.linkup.utils.ThemeManager.getInstance().setScene(contentCard.getScene());
            }
        });
    }

    private void applyTranslations() {
        edu.linkup.utils.LanguageManager lang = edu.linkup.utils.LanguageManager.getInstance();

        if (lblTitle != null) lblTitle.setText(lang.getString("crop.title"));
        if (lblInstructions != null) lblInstructions.setText(lang.getString("crop.instructions"));
        if (btnCancel != null) btnCancel.setText(lang.getString("crop.btn_cancel"));
        if (btnSave != null) btnSave.setText(lang.getString("crop.btn_save"));
    }

    public void setImage(Image image, double ratio, boolean isCircular, Consumer<Image> onCropAction) {
        this.onCropAction = onCropAction;
        this.imageView.setImage(image);
        this.originalWidth = image.getWidth();
        this.originalHeight = image.getHeight();
        this.isCircular = isCircular;
        this.isFirstLayout = true; // 🔥 Скидаємо прапорець для нового фото

        calculateViewportDimensions(ratio);

        Platform.runLater(() -> {
            drawOverlay();
            setupZoomAndCenter();
            playEntranceAnimation();
        });
    }

    private void calculateViewportDimensions(double ratio) {
        if (ratio > 1) {
            viewportWidth = MAX_CROP_SIZE;
            viewportHeight = MAX_CROP_SIZE / ratio;
        } else {
            viewportHeight = MAX_CROP_SIZE;
            viewportWidth = MAX_CROP_SIZE * ratio;
        }
    }

    private void setupZoomAndCenter() {
        double minZoom = Math.max(viewportWidth / originalWidth, viewportHeight / originalHeight);

        zoomSlider.setMin(minZoom);
        zoomSlider.setMax(minZoom * 5);
        zoomSlider.setValue(minZoom);

        updateImageSize(minZoom);

        // 🔥 100% надійне центрування за допомогою мікропаузи
        Platform.runLater(() -> {
            scrollPane.setHvalue(0.5);
            scrollPane.setVvalue(0.5);

            // Даємо JavaFX 50 мілісекунд на повне завантаження вікна і вирівнюємо ще раз
            PauseTransition pause = new PauseTransition(Duration.millis(50));
            pause.setOnFinished(e -> {
                scrollPane.setHvalue(0.5);
                scrollPane.setVvalue(0.5);
            });
            pause.play();
        });

        zoomSlider.valueProperty().addListener((obs, oldVal, newVal) -> {
            double h = scrollPane.getHvalue();
            double v = scrollPane.getVvalue();

            updateImageSize(newVal.doubleValue());

            // Зберігаємо центр при зумуванні
            scrollPane.setHvalue(h);
            scrollPane.setVvalue(v);
        });
    }

    private void updateImageSize(double zoomFactor) {
        imageView.setFitWidth(originalWidth * zoomFactor);
        imageView.setFitHeight(originalHeight * zoomFactor);
    }

    private void drawOverlay() {
        overlayPane.getChildren().clear();

        double cx = CANVAS_SIZE / 2;
        double cy = CANVAS_SIZE / 2;

        Rectangle outerRect = new Rectangle(0, 0, CANVAS_SIZE, CANVAS_SIZE);
        Shape innerShape;

        // 🔥 ФІКС ЗАОКРУГЛЕННЯ ТА КУТІВ ЛІНІЇ КРОПУ
        if (isCircular) {
            innerShape = new Circle(cx, cy, Math.min(viewportWidth, viewportHeight) / 2);
        } else {
            Rectangle rect = new Rectangle(cx - viewportWidth / 2, cy - viewportHeight / 2, viewportWidth, viewportHeight);
            rect.setArcWidth(24); // Заокруглюємо кути рамки для Банера/Обкладинки!
            rect.setArcHeight(24);
            innerShape = rect;
        }

        Shape mask = Shape.subtract(outerRect, innerShape);
        mask.setFill(MASK_COLOR);
        overlayPane.getChildren().add(mask);

        // Створюємо окремий красивий білий контур
        Shape border;
        if (isCircular) {
            border = new Circle(cx, cy, Math.min(viewportWidth, viewportHeight) / 2);
        } else {
            Rectangle rect = new Rectangle(cx - viewportWidth / 2, cy - viewportHeight / 2, viewportWidth, viewportHeight);
            rect.setArcWidth(24);
            rect.setArcHeight(24);
            border = rect;
        }

        border.setFill(Color.TRANSPARENT);

        // Малюємо неонову лінію під акцент твоєї теми месенджера
        String themeAccent = ThemeManager.getInstance().getCurrentAccent();
        border.setStroke(themeAccent != null ? Color.web(themeAccent) : Color.WHITE);
        border.setStrokeWidth(2.5);
        border.setEffect(new DropShadow(8, Color.BLACK));

        overlayPane.getChildren().add(border);
    }

    @FXML
    protected void onSave() {
        try {
            // 1. Отримуємо головний контейнер кропу (він має фіксований розмір 350x350)
            StackPane cropFrame = (StackPane) overlayPane.getParent();

            // 2. Ховаємо темну маску та фон, щоб зробити ідеальний чистий знімок екрану
            overlayPane.setVisible(false);
            String oldStyle = cropFrame.getStyle();
            cropFrame.setStyle("-fx-background-color: transparent;");

            // 3. Робимо знімок всієї зони 350x350 (Що бачимо на екрані, те й зберігаємо)
            SnapshotParameters params = new SnapshotParameters();
            params.setFill(Color.TRANSPARENT);
            WritableImage fullSnapshot = cropFrame.snapshot(params, null);

            // 4. Повертаємо інтерфейс у попередній стан
            overlayPane.setVisible(true);
            cropFrame.setStyle(oldStyle);

            // 5. Вирізаємо з 350x350 тільки ту частину, яка світилася в нашій світлій рамці
            int startX = (int) Math.round((350.0 - viewportWidth) / 2.0);
            int startY = (int) Math.round((350.0 - viewportHeight) / 2.0);
            int width = (int) Math.round(viewportWidth);
            int height = (int) Math.round(viewportHeight);

            WritableImage croppedRaw = new WritableImage(width, height);
            croppedRaw.getPixelWriter().setPixels(
                    0, 0, width, height,
                    fullSnapshot.getPixelReader(),
                    startX, startY
            );

            // 6. Фінально заокруглюємо форму
            WritableImage finalImage;
            if (isCircular) {
                finalImage = clipToCircle(croppedRaw);
            } else {
                finalImage = clipToRoundedRectangle(croppedRaw, 24);
            }

            if (onCropAction != null) {
                onCropAction.accept(finalImage);
            }
            animateClose();

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private WritableImage clipToCircle(WritableImage source) {
        ImageView clipView = new ImageView(source);
        double minDim = Math.min(source.getWidth(), source.getHeight());
        Circle clip = new Circle(minDim / 2, minDim / 2, minDim / 2);
        clipView.setClip(clip);

        // Огортаємо в StackPane для надійного рендеру в JavaFX
        StackPane wrapper = new StackPane(clipView);
        wrapper.setPrefSize(minDim, minDim);

        SnapshotParameters params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        return wrapper.snapshot(params, null);
    }

    private WritableImage clipToRoundedRectangle(WritableImage source, double radius) {
        ImageView clipView = new ImageView(source);
        Rectangle clip = new Rectangle(source.getWidth(), source.getHeight());
        clip.setArcWidth(radius);
        clip.setArcHeight(radius);
        clipView.setClip(clip);

        StackPane wrapper = new StackPane(clipView);
        wrapper.setPrefSize(source.getWidth(), source.getHeight());

        SnapshotParameters params = new SnapshotParameters();
        params.setFill(Color.TRANSPARENT);
        return wrapper.snapshot(params, null);
    }

    @FXML
    protected void onCancel() {
        animateClose();
    }

    private void animateClose() {
        btnSave.setDisable(true);
        btnCancel.setDisable(true);

        ScaleTransition st = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, contentCard);
        st.setToX(0.9); st.setToY(0.9); st.setInterpolator(EASE_SMOOTH);

        FadeTransition ft = new FadeTransition(edu.linkup.utils.Motion.T_BASE, contentCard);
        ft.setToValue(0); ft.setInterpolator(EASE_SMOOTH);

        ParallelTransition pt = new ParallelTransition(st, ft);
        pt.setOnFinished(e -> ((Stage) imageView.getScene().getWindow()).close());
        pt.play();
    }

    private void playEntranceAnimation() {
        contentCard.setScaleX(0.7); contentCard.setScaleY(0.7); contentCard.setOpacity(0);

        FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, contentCard);
        fade.setToValue(1);

        ScaleTransition scale = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, contentCard);
        scale.setToX(1); scale.setToY(1);
        scale.setInterpolator(EASE_ELASTIC);

        new ParallelTransition(fade, scale).play();
    }

    private void setupButtonAnimations() {
        setupHoverEffect(btnSave);
        setupHoverEffect(btnCancel);
    }

    private void setupHoverEffect(Button btn) {
        btn.setOnMouseEntered(e -> {
            ScaleTransition st = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, btn);
            st.setToX(1.05); st.setToY(1.05); edu.linkup.utils.Motion.playExclusive(st);
        });
        btn.setOnMouseExited(e -> {
            ScaleTransition st = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, btn);
            st.setToX(1.0); st.setToY(1.0); edu.linkup.utils.Motion.playExclusive(st);
        });
    }
}