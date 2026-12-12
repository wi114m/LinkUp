package edu.linkup.controller;

import edu.linkup.model.User;
import edu.linkup.utils.EmailService;
import edu.linkup.utils.LanguageManager;
import edu.linkup.utils.SecurityUtils;
import edu.linkup.utils.SupabaseService;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.SVGPath;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.util.function.Consumer;

public class EditProfileController {

    // фхмл
    @FXML private StackPane rootPane;
    @FXML private VBox modalContent;

    // скляна картка
    @FXML private StackPane editCard;
    @FXML private edu.linkup.utils.GlassPane editGlass;
    @FXML private StackPane bannerBox;
    @FXML private StackPane heroPane;
    @FXML private StackPane avatarHolder;
    @FXML private Circle avatarRing;
    @FXML private HBox identityBox;
    @FXML private Label tagStatusLabel;
    @FXML private VBox formBox;

    // поля профіля
    @FXML private ImageView bannerView;
    @FXML private ImageView avatarView;
    @FXML private StackPane avatarOverlay;
    @FXML private TextField nameField;
    @FXML private TextField surnameField;
    @FXML private TextArea aboutField;
    @FXML private DatePicker birthDatePicker;

    // 🔥 НОВІ ПОЛЯ HEX-ІДЕНТИФІКАЦІЇ
    @FXML private Label tagPrefix; // Значок "~", який буде змінювати колір
    @FXML private TextField linkTagField;
    @FXML private ColorPicker auraColorPicker;

    // пошта
    @FXML private VBox emailQuestionBox;
    @FXML private Label currentEmailLabel;
    @FXML private VBox emailReadOnlyBox;
    @FXML private TextField emailField;

    // локалізація
    @FXML private Button btnChangeBanner;
    @FXML private Label lblName;
    @FXML private Label lblSurname;
    @FXML private Label lblAbout;
    @FXML private Label lblLinkIdentity;
    @FXML private Label lblDob;
    @FXML private Label lblEmail;
    @FXML private Button btnEditEmail;
    @FXML private Label lblEmailCorrect;
    @FXML private Button btnVerifyNow;
    @FXML private Button btnCancel;
    @FXML private Button btnSave;

    // інші
    private User currentUser;
    private MainController mainController;
    private Runnable onCloseAction;

    private File newAvatarFile;
    private File newBannerFile;

    // Оформлення профілю: що зараз намальовано в шапці (збережене або те, що приміряють)
    private edu.linkup.model.ProfileStyle shownStyle;
    private Node frameNode, effectNode;
    private ProfileStyleEditor styleEditor;
    private Label hintPill;
    private static final long MAX_GIF_BYTES = edu.linkup.utils.MediaUploader.limitFor("image/gif", false);   // ліміт сервера на GIF (5 МБ)

    // Пауза для "живої" перевірки унікальності тегу
    private final PauseTransition tagCheckPause = new PauseTransition(Duration.millis(500));
    private boolean isTagValid = true;

    private final SupabaseService supabaseService = new SupabaseService();
    private final EmailService emailService = EmailService.getInstance();

    private static final Interpolator SMOOTH_CURVE = edu.linkup.utils.Motion.EASE_OUT;
    private static final Interpolator ELASTIC_POP = edu.linkup.utils.Motion.SPRING;

    public void setSetup(User user, MainController main, Runnable onCloseAction) {
        this.currentUser = user;
        this.mainController = main;
        this.onCloseAction = onCloseAction;

        fillUserData();
        loadImages();
        setupGlassLook();
        setupDecorButton();
        applyDecor(currentUser.getProfileStyle());
        setupEntryAnimation();
        setupInteractiveAnimations(modalContent);
        setupTagValidation(); // 🔥 Вмикаємо перевірку тегу

        // 🔥 Динамічно фарбуємо префікс "~" при зміні кольору Аури
        if (auraColorPicker != null && tagPrefix != null) {
            auraColorPicker.valueProperty().addListener((obs, oldColor, newColor) -> {
                applyAuraColor(newColor);
                applyDecor(shownStyle);   // рамка/ефект без власних кольорів беруть колір аури
            });
        }

        applyTranslations();
        LanguageManager.getInstance().addLanguageChangeListener(this::applyTranslations);
    }

    private void applyTranslations() {
        LanguageManager lang = LanguageManager.getInstance();

        if (btnChangeBanner != null) btnChangeBanner.setText(lang.getString("edit_profile.btn_change_banner"));
        if (lblName != null) lblName.setText(lang.getString("edit_profile.lbl_name"));
        if (nameField != null) nameField.setPromptText(lang.getString("edit_profile.prompt_name"));
        if (lblSurname != null) lblSurname.setText(lang.getString("edit_profile.lbl_surname"));
        if (surnameField != null) surnameField.setPromptText(lang.getString("edit_profile.prompt_surname"));
        if (lblAbout != null) lblAbout.setText(lang.getString("edit_profile.lbl_about"));
        if (lblLinkIdentity != null) lblLinkIdentity.setText(tr("edit_profile.lbl_link_tag", "Link-тег"));
        if (aboutField != null) aboutField.setPromptText(lang.getString("edit_profile.prompt_about"));
        if (lblDob != null) lblDob.setText(lang.getString("edit_profile.lbl_dob"));
        if (lblEmail != null) lblEmail.setText(lang.getString("edit_profile.lbl_email"));
        if (btnEditEmail != null) btnEditEmail.setText(lang.getString("edit_profile.btn_edit_email"));
        if (lblEmailCorrect != null) lblEmailCorrect.setText(lang.getString("edit_profile.lbl_email_correct"));
        if (btnVerifyNow != null) btnVerifyNow.setText(lang.getString("edit_profile.btn_verify_now"));
        if (btnCancel != null) btnCancel.setText(lang.getString("edit_profile.btn_cancel"));

        if (btnSave != null) {
            if (rootPane.isDisabled()) {
                btnSave.setText(lang.getString("edit_profile.btn_saving"));
            } else {
                btnSave.setText(lang.getString("edit_profile.btn_save"));
            }
        }
    }

    private void fillUserData() {
        nameField.setText(currentUser.getFirstName() != null ? currentUser.getFirstName() : "");
        surnameField.setText(currentUser.getLastName() != null ? currentUser.getLastName() : "");
        if (currentUser.getAboutMe() != null) aboutField.setText(currentUser.getAboutMe());

        if (currentUser.getBirthDateEnc() != null) {
            // Дата приходить із сервера вже розшифрованою (yyyy-MM-dd)
            try {
                birthDatePicker.setValue(LocalDate.parse(currentUser.getBirthDateEnc()));
            } catch (Exception ignored) { }
        }

        currentEmailLabel.setText(currentUser.getEmail());
        emailField.setText(currentUser.getEmail());

        // 🔥 Заповнюємо дані Hex-Ідентифікації
        if (currentUser.getLinkTag() != null) {
            linkTagField.setText(currentUser.getLinkTag());
        }

        Color initialColor = Color.web("#6c5ce7"); // Дефолтний колір
        if (currentUser.getAuraColor() != null) {
            try {
                initialColor = Color.web(currentUser.getAuraColor());
            } catch (Exception ignored) {}
        }

        auraColorPicker.setValue(initialColor);
        applyAuraColor(initialColor);
    }

    // 🔥 ЖИВА ПЕРЕВІРКА ТЕГУ (стан показується рамкою капсули і підписом справа)
    private void setupTagValidation() {
        if (linkTagField == null) return;

        linkTagField.textProperty().addListener((obs, oldVal, newVal) -> {
            String currentTag = currentUser.getLinkTag() != null ? currentUser.getLinkTag() : "";

            if (newVal == null || newVal.trim().isEmpty() || newVal.trim().equalsIgnoreCase(currentTag)) {
                tagCheckPause.stop();
                setTagState(null, "");
                isTagValid = true;
                return;
            }

            setTagState("ep-checking", tr("edit_profile.tag_checking", "Перевіряємо…"));

            tagCheckPause.setOnFinished(e -> {
                String tagToCheck = newVal.trim();
                new Thread(() -> {
                    boolean isAvailable = supabaseService.isLinkTagAvailable(tagToCheck);
                    Platform.runLater(() -> {
                        if (!tagToCheck.equals(linkTagField.getText() == null ? "" : linkTagField.getText().trim())) return;
                        isTagValid = isAvailable;
                        if (isAvailable) setTagState("ep-valid", tr("edit_profile.tag_free", "Вільний ✓"));
                        else {
                            setTagState("ep-invalid", tr("edit_profile.tag_taken", "Вже зайнятий"));
                            shake(identityBox);
                        }
                    });
                }).start();
            });

            tagCheckPause.playFromStart();
        });
    }

    private void setTagState(String capsuleClass, String text) {
        if (identityBox != null) {
            identityBox.getStyleClass().removeAll("ep-checking", "ep-valid", "ep-invalid");
            if (capsuleClass != null) identityBox.getStyleClass().add(capsuleClass);
        }
        if (tagStatusLabel != null) {
            tagStatusLabel.setText(text);
            tagStatusLabel.getStyleClass().removeAll("ep-status-ok", "ep-status-bad", "ep-status-wait");
            if ("ep-valid".equals(capsuleClass)) tagStatusLabel.getStyleClass().add("ep-status-ok");
            else if ("ep-invalid".equals(capsuleClass)) tagStatusLabel.getStyleClass().add("ep-status-bad");
            else if ("ep-checking".equals(capsuleClass)) tagStatusLabel.getStyleClass().add("ep-status-wait");
        }
    }

    private static String tr(String key, String fallback) {
        String v = LanguageManager.getInstance().getString(key);
        return (v == null || v.isBlank() || v.equals(key)) ? fallback : v;
    }

    /** Колір аури: префікс "~" і кільце навколо аватара. */
    private void applyAuraColor(Color c) {
        if (c == null) return;
        String hex = toHexString(c);
        if (tagPrefix != null) tagPrefix.setStyle("-fx-text-fill: " + hex + ";");
        if (avatarRing != null) {
            avatarRing.setStyle("-fx-stroke: " + hex + "; -fx-effect: dropshadow(gaussian, " + hex + "88, 14, 0.2, 0, 0);");
        }
    }

    // ───────────── скляний вигляд ─────────────

    private void setupGlassLook() {
        // Банер заокруглений лише зверху (низ ховається під формою)
        if (bannerBox != null) {
            javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle();
            clip.setArcWidth(52);
            clip.setArcHeight(52);
            clip.widthProperty().bind(bannerBox.widthProperty());
            clip.heightProperty().bind(bannerBox.heightProperty().add(40));
            bannerBox.setClip(clip);
        }
        if (bannerView != null && bannerBox != null) {
            bannerView.fitWidthProperty().bind(bannerBox.widthProperty());
        }

        // Капсула тегу "світиться", коли поле у фокусі (:focus-within у JavaFX 17 ненадійний)
        if (linkTagField != null && identityBox != null) {
            linkTagField.focusedProperty().addListener((o, was, now) -> {
                if (now) identityBox.getStyleClass().add("ep-focused");
                else identityBox.getStyleClass().remove("ep-focused");
            });
        }
        if (birthDatePicker != null) birthDatePicker.setEditable(false);

        // Клік по порожньому фону поза карткою — закрити
        rootPane.setOnMouseClicked(e -> {
            if (e.getTarget() == rootPane && !rootPane.isDisabled()) closeWindow();
        });
    }

    /** Викликає MainController після додавання вікна в сцену: розмитий знімок під карткою. */
    public void captureGlass(Node source) {
        if (editGlass == null || source == null) return;
        Platform.runLater(() -> {
            // Знімок з картки в кінцевому положенні (без масштабу/зсуву вхідної анімації)
            Node card = editCard != null ? editCard : modalContent;
            double sx = card.getScaleX(), sy = card.getScaleY(), ty = card.getTranslateY();
            double rx = rootPane.getScaleX(), ry = rootPane.getScaleY();   // MainController теж масштабує вікно при появі
            card.setScaleX(1); card.setScaleY(1); card.setTranslateY(0);
            rootPane.setScaleX(1); rootPane.setScaleY(1);
            rootPane.applyCss();
            rootPane.layout();
            editGlass.capture(source, rootPane);
            card.setScaleX(sx); card.setScaleY(sy); card.setTranslateY(ty);
            rootPane.setScaleX(rx); rootPane.setScaleY(ry);
        });
    }

    private void shake(Node n) {
        if (n == null) return;
        TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_PRESS, n);
        t.setFromX(0);
        t.setByX(6);
        t.setCycleCount(6);
        t.setAutoReverse(true);
        t.setOnFinished(e -> n.setTranslateX(0));
        t.play();
    }

    private void loadImages() {
        if (currentUser.getAvatarUrl() != null) {
            loadAsyncImage(currentUser.getAvatarUrl(), img -> avatarView.setImage(img));
        }
        if (currentUser.getBannerUrl() != null && !currentUser.getBannerUrl().isEmpty()) {
            loadAsyncImage(currentUser.getBannerUrl(), img -> bannerView.setImage(img));
        }
    }

    private void loadAsyncImage(String url, Consumer<Image> onSuccess) {
        new Thread(() -> {
            try {
                java.net.URL netUrl = new java.net.URL(url);
                try (java.io.InputStream is = netUrl.openStream()) {
                    Image img = new Image(is);
                    if (img.isError()) {
                        System.err.println("Помилка: " + img.getException());
                        return;
                    }
                    Platform.runLater(() -> onSuccess.accept(img));
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();
    }

    // кропи

    @FXML
    protected void onChangeBanner() {
        double ratio = 600.0 / 150.0; // 🔥 Оновлено відповідно до нового дизайну
        initiateImageChange("Select Banner", ratio, false, (file) -> {
            this.newBannerFile = file;
            bannerView.setImage(new Image(file.toURI().toString()));
        });
    }

    @FXML
    protected void onChangeAvatar() {
        initiateImageChange("Select Avatar", 1.0, true, (file) -> {
            this.newAvatarFile = file;
            avatarView.setImage(new Image(file.toURI().toString()));
        });
    }

    private void initiateImageChange(String title, double ratio, boolean isCircular, Consumer<File> onResult) {
        FileChooser fc = new FileChooser();
        fc.setTitle(title);
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Images", "*.png", "*.jpg", "*.jpeg", "*.gif"));

        File f = fc.showOpenDialog(rootPane.getScene().getWindow());
        if (f == null) return;

        if (f.getName().toLowerCase().endsWith(".gif")) {
            // Рухомі аватар/банер: вантажимо як є (локально GIF не обрізати без втрати анімації),
            // по центру його обрізає показ (ProfileDecor), як і раніше для кружечків.
            if (f.length() > MAX_GIF_BYTES) {
                showHint(tr("edit_profile.gif_too_big_5", "GIF завеликий — до 5 МБ"));
                return;
            }
            onResult.accept(f);
            return;
        }
        openCropWindow(f, ratio, isCircular, onResult);
    }

    private void openCropWindow(File sourceFile, double ratio, boolean isCircular, Consumer<File> onCropFinished) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/edu/linkup/crop-view.fxml"));
            Parent view = loader.load();
            CropController controller = loader.getController();

            // Зберігаємо посилання на головне вікно
            javafx.stage.Window ownerWindow = rootPane.getScene().getWindow();

            Stage cropStage = new Stage();
            cropStage.initOwner(ownerWindow);
            cropStage.initModality(Modality.APPLICATION_MODAL);
            cropStage.initStyle(StageStyle.TRANSPARENT);

            Scene scene = new Scene(view);
            scene.setFill(Color.TRANSPARENT);
            cropStage.setScene(scene);

            Image rawImage = new Image(sourceFile.toURI().toString());
            controller.setImage(rawImage, ratio, isCircular, (croppedImage) -> {
                File tempFile = saveImageToTempFile(croppedImage);
                if (tempFile != null) {
                    onCropFinished.accept(tempFile);
                }
            });

            // 🔥 МАГІЯ ЦЕНТРУВАННЯ: Вираховуємо ідеальну позицію відносно мейну
            cropStage.setOnShown(event -> {
                // Знаходимо центр головного вікна
                double centerX = ownerWindow.getX() + ownerWindow.getWidth() / 2.0;
                double centerY = ownerWindow.getY() + ownerWindow.getHeight() / 2.0;

                // Ставимо наше вікно кропу чітко по цьому центру
                cropStage.setX(centerX - cropStage.getWidth() / 2.0);
                cropStage.setY(centerY - cropStage.getHeight() / 2.0);
            });

            cropStage.showAndWait();

        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private File saveImageToTempFile(Image image) {
        try {
            File tempFile = File.createTempFile("cropped_", ".png");
            tempFile.deleteOnExit();
            BufferedImage bImage = SwingFXUtils.fromFXImage(image, null);
            ImageIO.write(bImage, "png", tempFile);
            return tempFile;
        } catch (IOException e) {
            e.printStackTrace();
            return null;
        }
    }

    private static boolean isGif(File f) {
        return f != null && f.getName().toLowerCase().endsWith(".gif");
    }

    // ───────────── Оформлення профілю ─────────────

    /** Кнопка «Оформлення» в лівому верхньому куті банера. */
    private void setupDecorButton() {
        if (heroPane == null) return;
        Button b = new Button(tr("edit_profile.btn_decor", "Оформлення"), edu.linkup.utils.LuIcons.icon("sparkle", 13, Color.WHITE));
        b.setGraphicTextGap(6);
        b.getStyleClass().addAll("ep-banner-btn", "ep-decor-btn");
        b.setOnAction(e -> openStyleEditor());
        StackPane.setAlignment(b, javafx.geometry.Pos.TOP_LEFT);
        StackPane.setMargin(b, new javafx.geometry.Insets(14, 0, 0, 14));
        heroPane.getChildren().add(b);
    }

    /** Намалювати в шапці рамку аватара й ефект банера для стилю s (null — без оформлення). */
    private void applyDecor(edu.linkup.model.ProfileStyle s) {
        shownStyle = s;
        String aura = auraColorPicker != null && auraColorPicker.getValue() != null ? toHexString(auraColorPicker.getValue()) : currentUser.getAuraColor();
        Color[] pal = edu.linkup.utils.ProfileDecor.palette(s, aura);

        if (avatarHolder != null) {
            if (frameNode != null) avatarHolder.getChildren().remove(frameNode);
            frameNode = s == null ? null : edu.linkup.utils.ProfileDecor.frame(s.getFrame(), 46, pal[0], pal[1]);
            if (frameNode != null) avatarHolder.getChildren().add(1, frameNode);
            if (avatarRing != null) avatarRing.setOpacity(frameNode == null ? 1 : 0);
        }
        if (bannerBox != null) {
            if (effectNode != null) bannerBox.getChildren().remove(effectNode);
            double w = bannerBox.getWidth() > 0 ? bannerBox.getWidth() : 480;
            effectNode = s == null ? null : edu.linkup.utils.ProfileDecor.bannerEffect(s.getBannerEffect(), w, 132, pal[0], pal[1]);
            if (effectNode != null) {
                int at = bannerView != null ? bannerBox.getChildren().indexOf(bannerView) + 1 : 1;
                bannerBox.getChildren().add(Math.max(1, at), effectNode);
            }
        }
    }

    private void openStyleEditor() {
        if (styleEditor != null || formBox == null) return;
        edu.linkup.model.ProfileStyle saved = currentUser.getProfileStyle();
        styleEditor = new ProfileStyleEditor(currentUser, saved != null ? saved : shownStyle, this::applyDecor);
        styleEditor.backButton().setOnAction(e -> closeStyleEditor(true));
        styleEditor.saveButton().setOnAction(e -> saveStyle());
        swapPanel(formBox, styleEditor.node());
        applyDecor(styleEditor.style());
    }

    /** revert — повернути збережене оформлення (вийшли без збереження). */
    private void closeStyleEditor(boolean revert) {
        if (styleEditor == null) return;
        Node panel = styleEditor.node();
        styleEditor = null;
        if (revert) applyDecor(currentUser.getProfileStyle());
        swapPanel(panel, formBox);
    }

    private void swapPanel(Node from, Node to) {
        int idx = modalContent.getChildren().indexOf(from);
        if (idx < 0) return;
        FadeTransition out = new FadeTransition(edu.linkup.utils.Motion.T_FAST, from);
        out.setToValue(0);
        out.setOnFinished(e -> {
            modalContent.getChildren().set(idx, to);
            from.setOpacity(1);
            to.setOpacity(0);
            to.setTranslateY(10);
            FadeTransition in = new FadeTransition(edu.linkup.utils.Motion.T_BASE, to);
            in.setToValue(1);
            TranslateTransition up = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, to);
            up.setToY(0);
            up.setInterpolator(SPRING);
            new ParallelTransition(in, up).play();
            if (to instanceof Parent p) setupInteractiveAnimations(p);
        });
        out.play();
    }

    private void saveStyle() {
        ProfileStyleEditor ed = styleEditor;
        if (ed == null) return;
        ed.cleanLinks();
        edu.linkup.model.ProfileStyle draft = ed.style().copy();
        ed.saveButton().setDisable(true);
        new Thread(() -> {
            try {
                edu.linkup.model.ProfileStyle saved = supabaseService.updateProfileStyle(draft);
                Platform.runLater(() -> {
                    currentUser.setProfileStyle(saved);
                    if (mainController != null) mainController.updateUserInfo(currentUser);
                    closeStyleEditor(false);
                    applyDecor(saved);
                });
            } catch (Exception ex) {
                String msg = tr("profile_style.save_failed", "Не вдалося зберегти. Перевір з'єднання.");
                Platform.runLater(() -> {
                    ed.saveButton().setDisable(false);
                    ed.showError(msg);
                });
            }
        }, "profile-style-save").start();
    }

    /** Коротка підказка-пігулка вгорі картки. */
    private void showHint(String text) {
        if (editCard == null) return;
        if (hintPill == null) {
            hintPill = new Label();
            hintPill.getStyleClass().add("ep-hint-pill");
            hintPill.setMouseTransparent(true);
            hintPill.setWrapText(true);
            hintPill.setMaxWidth(380);
            StackPane.setAlignment(hintPill, javafx.geometry.Pos.TOP_CENTER);
            StackPane.setMargin(hintPill, new javafx.geometry.Insets(64, 0, 0, 0));
            editCard.getChildren().add(hintPill);
        }
        hintPill.setText(text);
        hintPill.toFront();
        hintPill.setOpacity(0);
        hintPill.setTranslateY(-6);
        FadeTransition in = new FadeTransition(edu.linkup.utils.Motion.T_BASE, hintPill);
        in.setToValue(1);
        TranslateTransition dn = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, hintPill);
        dn.setToY(0);
        FadeTransition out = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, hintPill);
        out.setToValue(0);
        out.setDelay(Duration.seconds(2.8));
        new javafx.animation.SequentialTransition(new ParallelTransition(in, dn), out).play();
    }

    // 🔥 ДОПОМІЖНИЙ МЕТОД: Конвертує JavaFX Color у HEX String (#RRGGBB)
    private String toHexString(Color color) {
        return String.format("#%02X%02X%02X",
                (int) (color.getRed() * 255),
                (int) (color.getGreen() * 255),
                (int) (color.getBlue() * 255));
    }

    // логіка сейву

    @FXML
    protected void onSave() {
        // Якщо тег зайнятий - відхиляємо збереження
        if (!isTagValid) {
            shake(identityBox);
            btnSave.setText(tr("edit_profile.tag_taken", "Тег уже зайнятий"));
            PauseTransition pt = new PauseTransition(Duration.seconds(2));
            pt.setOnFinished(e -> applyTranslations());
            pt.play();
            return;
        }

        String newName = getTextOrEmpty(nameField);
        String newSurname = getTextOrEmpty(surnameField);
        String about = getTextOrEmpty(aboutField);

        // Збираємо дані тегу та кольору
        String newTag = getTextOrEmpty(linkTagField);
        String newAuraColor = toHexString(auraColorPicker.getValue());

        LocalDate dob = birthDatePicker.getValue();
        // Шифрування дати відбувається на сервері (user-profile:update)
        String encryptedDob = (dob != null) ? dob.toString() : null;

        rootPane.setDisable(true);
        applyTranslations();

        new Thread(() -> performProfileUpdate(newName, newSurname, about, encryptedDob, newTag, newAuraColor)).start();
    }

    private void performProfileUpdate(String name, String surname, String about, String dobEnc, String newTag, String newAuraColor) {
        String avatarUrl = currentUser.getAvatarUrl();
        if (newAvatarFile != null) {
            avatarUrl = supabaseService.uploadFile(newAvatarFile, "avatars");
            if (avatarUrl == null) { uploadFailed(); return; }   // не затираємо старий аватар порожнім
        }

        String bannerUrl = currentUser.getBannerUrl();
        if (newBannerFile != null) {
            bannerUrl = supabaseService.uploadFile(newBannerFile, "banners");
            if (bannerUrl == null) { uploadFailed(); return; }
        }

        // Оновлюємо базові дані
        String error = supabaseService.updateUserProfileError(name, surname, avatarUrl, bannerUrl, dobEnc, about);
        boolean success = error == null;

        // Оновлюємо Hex-Ідентифікацію
        boolean hexSuccess = supabaseService.updateHexIdentity(currentUser.getEmail(), newTag, newAuraColor);

        if (success || hexSuccess) {
            updateLocalUser(name, surname, avatarUrl, bannerUrl, dobEnc, about, newTag, newAuraColor);
            Platform.runLater(() -> {
                mainController.updateUserInfo(currentUser);
                closeWindow();
            });
        } else {
            Platform.runLater(() -> {
                rootPane.setDisable(false);
                applyTranslations();
            });
        }
    }

    /** Фото не завантажилось: пояснення, форма знову доступна, профіль не змінюється. */
    private void uploadFailed() {
        String why = supabaseService.lastUploadError();
        Platform.runLater(() -> {
            rootPane.setDisable(false);
            applyTranslations();
            showHint(why != null ? why : tr("file.upload_error_text", "Не вдалося завантажити файл. Перевірте з'єднання або спробуйте пізніше."));
        });
    }

    private void updateLocalUser(String name, String surname, String avUrl, String bnUrl, String dob, String about, String tag, String color) {
        currentUser.setFirstName(name);
        currentUser.setLastName(surname);
        currentUser.setAvatarUrl(avUrl);
        currentUser.setBannerUrl(bnUrl);
        currentUser.setBirthDateEnc(dob);
        currentUser.setAboutMe(about);

        // Зберігаємо нові Hex-дані локально
        currentUser.setLinkTag(tag);
        currentUser.setAuraColor(color);
    }

    // логіка пошти

    @FXML
    protected void onEmailConfirmed() {
        new Thread(() -> emailService.sendSimpleNotification(currentUser.getEmail(), tr("email.confirm_subject", "Підтвердження"), tr("email.thanks", "Дякуємо!"))).start();
        switchToReadOnlyEmail(currentUser.getEmail());
    }

    @FXML
    protected void onEmailRejected() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/edu/linkup/change-email-view.fxml"));
            StackPane changeView = loader.load();
            ChangeEmailController controller = loader.getController();

            controller.setup(currentUser, modalContent, (newEmail) -> Platform.runLater(() -> {
                currentUser.setEmail(newEmail);
                switchToReadOnlyEmail(newEmail);
            }));

            rootPane.getChildren().add(changeView);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void switchToReadOnlyEmail(String email) {
        if (currentEmailLabel != null) currentEmailLabel.setText(email);
        if (emailQuestionBox != null) {
            emailQuestionBox.setVisible(false);
            emailQuestionBox.setManaged(false);
        }
        emailField.setText(email);
    }

    // юай і анімки

    @FXML
    protected void onCancel() {
        closeWindow();
    }

    private static final Interpolator SPRING = edu.linkup.utils.Motion.SPRING;

    private void setupEntryAnimation() {
        Node card = editCard != null ? editCard : modalContent;
        card.setScaleX(0.92);
        card.setScaleY(0.92);
        card.setTranslateY(14);
        ScaleTransition sc = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, card);
        sc.setToX(1); sc.setToY(1);
        sc.setInterpolator(SPRING);
        TranslateTransition up = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, card);
        up.setToY(0);
        up.setInterpolator(SPRING);
        new ParallelTransition(sc, up).play();

        // Аватар "випірнає" з банера
        Node avatar = avatarRing != null ? avatarRing.getParent() : null;
        if (avatar != null) {
            avatar.setScaleX(0.6);
            avatar.setScaleY(0.6);
            ScaleTransition pop = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, avatar);
            pop.setDelay(Duration.millis(90));
            pop.setToX(1); pop.setToY(1);
            pop.setInterpolator(SPRING);
            pop.play();
        }

        // Каскадна поява рядків форми
        if (formBox != null) {
            int i = 0;
            for (Node n : formBox.getChildren()) {
                if (!n.isVisible()) continue;
                n.setOpacity(0);
                n.setTranslateY(10);
                FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, n);
                f.setToValue(1);
                TranslateTransition s = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, n);
                s.setToY(0);
                s.setInterpolator(SPRING);
                ParallelTransition p = new ParallelTransition(f, s);
                p.setDelay(Duration.millis(120 + 40 * i++));
                p.play();
            }
        }
    }

    private boolean closing = false;

    private void closeWindow() {
        if (closing) return;
        closing = true;
        Node card = editCard != null ? editCard : modalContent;

        ScaleTransition scaleWin = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, card);
        scaleWin.setToX(0.92); scaleWin.setToY(0.92);
        scaleWin.setInterpolator(SMOOTH_CURVE);

        FadeTransition fadeWin = new FadeTransition(edu.linkup.utils.Motion.T_FAST, card);
        fadeWin.setToValue(0);

        ParallelTransition exit = new ParallelTransition(scaleWin, fadeWin);
        exit.setOnFinished(e -> {
            if (onCloseAction != null) onCloseAction.run();
        });
        exit.play();
    }

    private void setupInteractiveAnimations(Parent container) {
        for (Node node : container.getChildrenUnmodifiable()) {
            if (node instanceof Button) {
                applyBounceEffect((Button) node);
            } else if (node instanceof Parent) {
                setupInteractiveAnimations((Parent) node);
            }
        }
    }

    private void applyBounceEffect(Button btn) {
        ScaleTransition scaleUp = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, btn);
        scaleUp.setToX(1.05); scaleUp.setToY(1.05); scaleUp.setInterpolator(ELASTIC_POP);

        ScaleTransition scaleDown = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, btn);
        scaleDown.setToX(1.0); scaleDown.setToY(1.0); scaleDown.setInterpolator(SMOOTH_CURVE);

        btn.setOnMouseEntered(e -> { scaleDown.stop(); edu.linkup.utils.Motion.playExclusive(scaleUp); });
        btn.setOnMouseExited(e -> { scaleUp.stop(); edu.linkup.utils.Motion.playExclusive(scaleDown); });
    }

    @FXML
    protected void showUploadIcon() {
        FadeTransition ft = new FadeTransition(edu.linkup.utils.Motion.T_BASE, avatarOverlay);
        ft.setToValue(1.0); ft.play();
    }

    @FXML
    protected void hideUploadIcon() {
        FadeTransition ft = new FadeTransition(edu.linkup.utils.Motion.T_BASE, avatarOverlay);
        ft.setToValue(0.0); ft.play();
    }

    private String getTextOrEmpty(TextInputControl field) {
        return (field.getText() != null) ? field.getText().trim() : "";
    }
}