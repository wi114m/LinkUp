package edu.linkup.controller;

import edu.linkup.model.User;
import edu.linkup.utils.EmailService;
import edu.linkup.utils.LanguageManager;
import edu.linkup.utils.SupabaseService;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.io.*;
import java.net.URL;
import java.util.ResourceBundle;
import java.util.function.Consumer;

public class ChangeEmailController implements Initializable {

    // фхмл
    @FXML private StackPane root;
    @FXML private VBox contentCard;
    @FXML private StackPane iconContainer;
    @FXML private VBox step1Box;
    @FXML private VBox step2Box;
    @FXML private TextField newEmailField;
    @FXML private TextField codeField;
    @FXML private Button sendBtn;
    @FXML private Button verifyBtn;

    // 🔥 Нові елементи для локалізації
    @FXML private Label lblHeader;
    @FXML private Label lblInstructions;
    @FXML private Label lblCodeSent;
    @FXML private Button btnCancel;

    // бд
    private User currentUser;
    private Consumer<String> onSuccessCallback;
    private String generatedCode;
    private String pendingEmail;
    private Node backgroundNode;

    // інші сервіси
    private final EmailService emailService = EmailService.getInstance();
    private final SupabaseService supabaseService = new SupabaseService();
    private static final java.security.SecureRandom SECURE_RANDOM = new java.security.SecureRandom();

    private static final Interpolator ELASTIC_POP = edu.linkup.utils.Motion.SPRING;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        edu.linkup.utils.EmailInputHelper.install(newEmailField);
        setupButtonHover(sendBtn);
        setupButtonHover(verifyBtn);
        setupIconAnimation();

        // 🔥 Підключаємо локалізацію
        applyTranslations();
        LanguageManager.getInstance().addLanguageChangeListener(this::applyTranslations);
    }

    public void setup(User user, Node backgroundToBlur, Consumer<String> callback) {
        this.currentUser = user;
        this.backgroundNode = backgroundToBlur;
        this.onSuccessCallback = callback;

        applyBlurToBackground(true);
        animateEntry();
    }

    // 🔥 Метод перекладу
    private void applyTranslations() {
        LanguageManager lang = LanguageManager.getInstance();

        if (lblHeader != null) lblHeader.setText(lang.getString("change_email.title"));
        if (lblInstructions != null) lblInstructions.setText(lang.getString("change_email.subtitle"));
        if (lblCodeSent != null) lblCodeSent.setText(lang.getString("change_email.msg_sent"));
        if (btnCancel != null) btnCancel.setText(lang.getString("change_email.btn_cancel"));

        // Оновлюємо текст кнопок тільки якщо вони не в процесі завантаження
        if (sendBtn != null && !sendBtn.isDisabled()) {
            sendBtn.setText(lang.getString("change_email.btn_send"));
        }
        if (verifyBtn != null && !verifyBtn.isDisabled()) {
            verifyBtn.setText(lang.getString("change_email.btn_verify"));
        }
    }

    // анімки

    private void setupIconAnimation() {
        iconContainer.setScaleX(0); iconContainer.setScaleY(0);
        ScaleTransition pop = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, iconContainer);
        pop.setToX(1); pop.setToY(1);
        pop.setInterpolator(ELASTIC_POP);

        TranslateTransition floatAnim = new TranslateTransition(Duration.seconds(2), iconContainer);
        floatAnim.setByY(-4);
        floatAnim.setAutoReverse(true);
        floatAnim.setCycleCount(Animation.INDEFINITE);
        floatAnim.setInterpolator(edu.linkup.utils.Motion.EASE_IN_OUT);
        edu.linkup.utils.AnimGuard.bind(floatAnim, iconContainer);

        pop.setOnFinished(e -> floatAnim.play());
        pop.play();
    }

    private void animateEntry() {
        contentCard.setScaleX(0.7); contentCard.setScaleY(0.7); contentCard.setOpacity(0);
        FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, contentCard);
        fade.setToValue(1);
        ScaleTransition scale = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, contentCard);
        scale.setToX(1); scale.setToY(1);
        scale.setInterpolator(ELASTIC_POP);
        new ParallelTransition(fade, scale).play();
    }

    private void animateExit() {
        applyBlurToBackground(false);
        ScaleTransition shrink = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, contentCard);
        shrink.setToX(0.8); shrink.setToY(0.8);
        FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_BASE, root);
        fade.setToValue(0);
        ParallelTransition exit = new ParallelTransition(shrink, fade);
        exit.setOnFinished(e -> {
            if (root.getParent() instanceof Pane p) {
                p.getChildren().remove(root);
            }
        });
        exit.play();
    }

    private void animateStepSwitch() {
        TranslateTransition slideOut = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, step1Box);
        slideOut.setByX(-50);
        FadeTransition fadeOut = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, step1Box);
        fadeOut.setToValue(0);

        ParallelTransition out = new ParallelTransition(slideOut, fadeOut);
        out.setOnFinished(e -> {
            step1Box.setVisible(false);
            step2Box.setVisible(true);
            step2Box.setOpacity(0);
            step2Box.setTranslateX(50);

            TranslateTransition slideIn = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, step2Box);
            slideIn.setToX(0); slideIn.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);
            FadeTransition fadeIn = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, step2Box);
            fadeIn.setToValue(1);

            new ParallelTransition(slideIn, fadeIn).play();
        });
        out.play();
    }

    // кніпки

    @FXML
    protected void onSendCode() {
        String email = edu.linkup.utils.EmailInputHelper.fixLayout(newEmailField.getText()).trim().toLowerCase();
        if (!isValidEmail(email) || email.equalsIgnoreCase(currentUser.getEmail()))

        this.pendingEmail = email;

        sendBtn.setDisable(true);
        sendBtn.setText(LanguageManager.getInstance().getString("change_email.btn_sending")); // 🔥 Динамічний переклад

        new Thread(() -> {
            try {
                emailService.sendVerificationEmail(email);
                Platform.runLater(() -> {
                    sendBtn.setDisable(false);
                    sendBtn.setText(LanguageManager.getInstance().getString("change_email.btn_send")); // 🔥 Динамічний переклад
                    animateStepSwitch();
                });
            } catch (Exception e) {
                e.printStackTrace();
                Platform.runLater(() -> {
                    sendBtn.setDisable(false);
                    sendBtn.setText(LanguageManager.getInstance().getString("change_email.btn_error")); // 🔥 Динамічний переклад
                    shakeCard();
                });
            }
        }).start();
    }

    private boolean isValidEmail(String email) {
        if (email == null || email.isBlank() || email.length() > 254) return false;
        return email.matches("^[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}$");
    }

    @FXML
    protected void onVerifyCode() {
        String inputCode = codeField.getText().trim();
        if (inputCode.length() != 6 || pendingEmail == null) {
            shakeCard();
            codeField.setStyle("-fx-border-color: #ff7675; -fx-background-color: #fff5f5;");
            return;
        }
        verifyBtn.setDisable(true);
        verifyBtn.setText(LanguageManager.getInstance().getString("change_email.btn_saving")); // 🔥 Динамічний переклад
        new Thread(() -> {
            // Код перевіряє сервер; квиток доводить, що ми маємо доступ до НОВОЇ пошти
            boolean success = false;
            if (emailService.verifyCode(pendingEmail, inputCode)) {
                edu.linkup.utils.EmailService.Verification v = emailService.takeVerification(pendingEmail);
                success = v != null && supabaseService.updateUserEmail(pendingEmail, v.ticket());
            }
            boolean ok = success;
            Platform.runLater(() -> {
                if (ok) {
                    updateLocalSession(pendingEmail);
                    onSuccessCallback.accept(pendingEmail);
                    animateExit();
                } else {
                    verifyBtn.setDisable(false);
                    verifyBtn.setText(LanguageManager.getInstance().getString("change_email.btn_error")); // 🔥 Динамічний переклад
                    shakeCard();
                    codeField.setStyle("-fx-border-color: #ff7675; -fx-background-color: #fff5f5;");
                }
            });
        }).start();
    }

    @FXML
    protected void onCancel() {
        animateExit();
    }

    // інші методи

    private void applyBlurToBackground(boolean enable) {
        if (backgroundNode == null) return;
        GaussianBlur blur = new GaussianBlur(0);
        if (enable) {
            backgroundNode.setEffect(blur);
            new Timeline(new KeyFrame(Duration.millis(300), new KeyValue(blur.radiusProperty(), 15))).play();
        } else {
            GaussianBlur existingBlur = (GaussianBlur) backgroundNode.getEffect();
            if (existingBlur != null) {
                Timeline timeline = new Timeline(new KeyFrame(Duration.millis(300), new KeyValue(existingBlur.radiusProperty(), 0)));
                timeline.setOnFinished(e -> backgroundNode.setEffect(null));
                timeline.play();
            }
        }
    }

    private void updateLocalSession(String newEmail) {
        edu.linkup.utils.SessionManager.SessionData session =
                edu.linkup.utils.SessionManager.loadSession();

        if (session != null) {
            edu.linkup.utils.SessionManager.saveSession(newEmail, session.token);
        }
    }

    private void shakeCard() {
        TranslateTransition tt = new TranslateTransition(edu.linkup.utils.Motion.T_PRESS, contentCard);
        tt.setByX(5); tt.setCycleCount(5); tt.setAutoReverse(true);
        tt.play();
    }

    private void setupButtonHover(Button btn) {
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