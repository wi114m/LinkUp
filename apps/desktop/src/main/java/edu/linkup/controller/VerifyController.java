package edu.linkup.controller;

import edu.linkup.utils.LanguageManager;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.net.URL;
import java.util.ResourceBundle;

public class VerifyController implements Initializable {

    @FXML private StackPane rootPane;
    @FXML private VBox contentCard;
    @FXML private HBox otpContainer;

    // 🔥 Новий елемент для перекладу
    @FXML private Label lblTitle;

    @FXML private Label infoLabel;
    @FXML private Label errorLabel;
    @FXML private Button confirmBtn;
    @FXML private SVGPath successIcon;
    @FXML private Label resendTimerLabel;
    @FXML private Button resendBtn;
    @FXML private Button changeEmailBtn;

    private Timeline resendTimer;
    private int resendLeft;
    private boolean closing;

    private String email;
    private AuthController parentController;

    private final TextField[] codeCells = new TextField[6];

    private static final Interpolator ELASTIC_POP = edu.linkup.utils.Motion.SPRING;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        setupButtonAnimations();
        setupOTPFields();

        // 🔥 Підключаємо локалізацію
        applyTranslations();
        LanguageManager.getInstance().addLanguageChangeListener(this::applyTranslations);
    }

    // 🔥 Метод перекладу
    private void applyTranslations() {
        LanguageManager lang = LanguageManager.getInstance();

        if (lblTitle != null) lblTitle.setText(lang.getString("verify.title"));
        if (confirmBtn != null) confirmBtn.setText(lang.getString("verify.btn_confirm"));
        if (changeEmailBtn != null) changeEmailBtn.setText(edu.linkup.utils.I18n.tr("verify.change_email", "Змінити пошту"));
        if (resendBtn != null) resendBtn.setText(edu.linkup.utils.I18n.tr("verify.resend", "Надіслати код ще раз"));
        updateResendLabel();

        // Динамічний переклад тексту з поштою (якщо пошта вже задана)
        if (infoLabel != null && email != null) {
            infoLabel.setText(String.format(lang.getString("verify.info_sent"), email));
        }

        // Очищаємо текст помилки при зміні мови, щоб він не зависав на старій
        if (errorLabel != null && !errorLabel.getText().isEmpty()) {
            errorLabel.setText("");
        }
    }

    public void setData(String email, AuthController parent) {
        setData(email, parent, 60);
    }

    public void setData(String email, AuthController parent, int resendSeconds) {
        this.email = email;
        this.parentController = parent;
        startResendCountdown(resendSeconds);
        rootPane.setOnKeyPressed(e -> { if (e.getCode() == KeyCode.ESCAPE) onChangeEmail(); });

        // Встановлюємо динамічний текст
        infoLabel.setText(String.format(LanguageManager.getInstance().getString("verify.info_sent"), email));

        contentCard.setScaleX(0.7);
        contentCard.setScaleY(0.7);
        contentCard.setOpacity(0);

        FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, contentCard);
        fade.setToValue(1);

        ScaleTransition scale = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, contentCard);
        scale.setToX(1);
        scale.setToY(1);
        scale.setInterpolator(ELASTIC_POP);

        new ParallelTransition(fade, scale).play();

        Platform.runLater(() -> codeCells[0].requestFocus());
    }

    // ─────────────────────────── повторна відправка / зміна пошти ───────────────────────────

    private void startResendCountdown(int seconds) {
        if (resendTimer != null) resendTimer.stop();
        resendLeft = Math.max(0, seconds);
        showResendButton(resendLeft == 0, false);
        updateResendLabel();
        if (resendLeft == 0) return;
        resendTimer = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            resendLeft--;
            updateResendLabel();
            if (resendLeft <= 0) {
                resendTimer.stop();
                showResendButton(true, true);
            }
        }));
        resendTimer.setCycleCount(Animation.INDEFINITE);
        resendTimer.play();
    }

    private void updateResendLabel() {
        if (resendTimerLabel == null) return;
        String time = String.format("%d:%02d", resendLeft / 60, resendLeft % 60);
        resendTimerLabel.setText(edu.linkup.utils.I18n.f("verify.resend_in", "Надіслати код повторно можна через {0}", time));
    }

    /** Таймер ↔ кнопка «Надіслати ще раз» з плавною заміною. */
    private void showResendButton(boolean button, boolean animate) {
        javafx.scene.Node show = button ? resendBtn : resendTimerLabel;
        javafx.scene.Node hide = button ? resendTimerLabel : resendBtn;
        hide.setVisible(false);
        hide.setManaged(false);
        show.setVisible(true);
        show.setManaged(true);
        if (animate) {
            show.setOpacity(0);
            show.setTranslateY(6);
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, show);
            f.setToValue(1);
            TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, show);
            t.setToY(0);
            t.setInterpolator(ELASTIC_POP);
            new ParallelTransition(f, t).play();
        } else {
            show.setOpacity(1);
            show.setTranslateY(0);
        }
    }

    @FXML
    protected void onResend() {
        if (parentController == null || email == null) return;
        resendBtn.setDisable(true);
        resendBtn.setText(edu.linkup.utils.I18n.tr("auth.sending_code", "Відправка коду…"));
        parentController.resendVerificationCode(email, ok -> {
            resendBtn.setDisable(false);
            resendBtn.setText(edu.linkup.utils.I18n.tr("verify.resend", "Надіслати код ще раз"));
            if (ok) {
                // Новий код — старі цифри вже не підходять
                for (TextField c : codeCells) { c.setEditable(true); c.setDisable(false); c.clear(); }
                errorLabel.setStyle("-fx-text-fill: -fx-ios-green; -fx-font-size: 13px; -fx-font-weight: bold;");
                errorLabel.setText(edu.linkup.utils.I18n.tr("verify.resent", "Новий код надіслано"));
                PauseTransition p = new PauseTransition(Duration.seconds(3));
                p.setOnFinished(e -> {
                    if (errorLabel.getText().equals(edu.linkup.utils.I18n.tr("verify.resent", "Новий код надіслано"))) errorLabel.setText("");
                    errorLabel.setStyle("-fx-text-fill: -fx-danger; -fx-font-size: 13px; -fx-font-weight: bold;");
                });
                p.play();
                codeCells[0].requestFocus();
                startResendCountdown(60);
            } else {
                errorLabel.setStyle("-fx-text-fill: -fx-danger; -fx-font-size: 13px; -fx-font-weight: bold;");
                errorLabel.setText(edu.linkup.utils.I18n.tr("verify.resend_error", "Не вдалося надіслати код. Спробуйте ще раз"));
            }
        });
    }

    /** Закриває вікно (картка стискається) і повертає до введення пошти. */
    @FXML
    protected void onChangeEmail() {
        if (closing) return;
        closing = true;
        if (resendTimer != null) resendTimer.stop();
        ScaleTransition shrink = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, contentCard);
        shrink.setToX(0.85);
        shrink.setToY(0.85);
        shrink.setInterpolator(edu.linkup.utils.Motion.EASE_IN);
        FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_BASE, contentCard);
        fade.setToValue(0);
        ParallelTransition out = new ParallelTransition(shrink, fade);
        out.setOnFinished(e -> {
            ((Stage) rootPane.getScene().getWindow()).close();
            if (parentController != null) parentController.onVerifyChangeEmail();
        });
        out.play();
    }

    // логіка комірок

    private void setupOTPFields() {
        otpContainer.getChildren().clear();

        boolean isDark = edu.linkup.utils.ThemeManager.getInstance().isDarkMode();
        String accentHex = edu.linkup.utils.ThemeManager.getInstance().getCurrentAccent();
        if (accentHex == null) accentHex = edu.linkup.utils.Design.ACCENT;

        String textColor = edu.linkup.utils.Design.of(isDark).ink();
        String borderNormal = edu.linkup.utils.Design.of(isDark).line();

        String baseStyle = "-fx-background-color: transparent; -fx-border-color: " + borderNormal +
                "; -fx-border-width: 2; -fx-border-radius: 12; -fx-font-size: 32px; " +
                "-fx-font-weight: bold; -fx-text-fill: " + textColor +
                "; -fx-text-inner-color: " + textColor + "; -fx-padding: 0;";

        String focusedStyle = "-fx-background-color: transparent; -fx-border-color: " + accentHex +
                "; -fx-border-width: 2; -fx-border-radius: 12; -fx-font-size: 32px; " +
                "-fx-font-weight: bold; -fx-text-fill: " + textColor +
                "; -fx-text-inner-color: " + textColor + "; -fx-padding: 0;";

        for (int i = 0; i < 6; i++) {
            TextField cell = new TextField();
            cell.setPrefWidth(50);
            cell.setPrefHeight(65);
            cell.setAlignment(Pos.CENTER);
            cell.setStyle(baseStyle);

            final int index = i;

            cell.focusedProperty().addListener((obs, oldVal, newVal) -> {
                if (errorLabel.getText().isEmpty()) {
                    cell.setStyle(newVal ? focusedStyle : baseStyle);
                }
            });

            cell.textProperty().addListener((obs, oldVal, newVal) -> {
                if (newVal.length() > 1) {
                    String digits = newVal.replaceAll("[^\\d]", "");
                    Platform.runLater(() -> {
                        cell.setText("");
                        for (int j = 0; j < digits.length() && (index + j) < 6; j++) {
                            codeCells[index + j].setText(String.valueOf(digits.charAt(j)));
                            animateCellPop(codeCells[index + j]);
                        }

                        int nextFocus = Math.min(index + digits.length(), 5);
                        codeCells[nextFocus].requestFocus();

                        if (index + digits.length() >= 6) onConfirm();
                    });
                    return;
                }

                if (!newVal.matches("\\d*")) {
                    cell.setText(newVal.replaceAll("[^\\d]", ""));
                    return;
                }

                if (cell.getText().length() == 1) {
                    animateCellPop(cell);
                    if (index < 5) {
                        codeCells[index + 1].requestFocus();
                    } else {
                        onConfirm();
                    }
                }

                if (!errorLabel.getText().isEmpty()) {
                    errorLabel.setText("");
                    for (TextField c : codeCells) c.setStyle(baseStyle);
                    cell.setStyle(focusedStyle);
                }
            });

            cell.setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.BACK_SPACE && cell.getText().isEmpty() && index > 0) {
                    codeCells[index - 1].requestFocus();
                    codeCells[index - 1].setText("");
                }
            });

            codeCells[i] = cell;
            otpContainer.getChildren().add(cell);
        }
    }

    private void animateCellPop(TextField cell) {
        ScaleTransition st = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, cell);
        st.setFromX(1.0); st.setFromY(1.0);
        st.setToX(1.15); st.setToY(1.15);
        st.setAutoReverse(true);
        st.setCycleCount(2);
        st.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);
        st.play();
    }

    // підтвердження

    @FXML
    protected void onConfirm() {
        LanguageManager lang = LanguageManager.getInstance();

        for (TextField cell : codeCells) cell.setEditable(false);
        StringBuilder sb = new StringBuilder();
        for (TextField cell : codeCells) sb.append(cell.getText());
        String enteredCode = sb.toString();

        if (enteredCode.length() < 6) {
            errorLabel.setStyle("-fx-text-fill: -fx-danger; -fx-font-size: 13px; -fx-font-weight: bold;");
            errorLabel.setText(lang.getString("verify.error_length"));
            shakeError();
            return;
        }

        confirmBtn.setDisable(true);

        // Виклик у фоновому потоці — verifyCode() робить HTTP-запит до Edge Function
        new Thread(() -> {
            boolean isValid = edu.linkup.utils.EmailService.getInstance().verifyCode(email, enteredCode);

            Platform.runLater(() -> {
                confirmBtn.setDisable(false);

                if (isValid) {
                    animateSuccessAndClose();
                } else {
                    errorLabel.setStyle("-fx-text-fill: -fx-danger; -fx-font-size: 13px; -fx-font-weight: bold;");
                    errorLabel.setText(lang.getString("verify.error_wrong"));
                    shakeError();
                }
            });
        }).start();
    }

    private void animateSuccessAndClose() {
        confirmBtn.setDisable(true);

        String successStyle = "-fx-background-color: transparent; -fx-border-color: -fx-ios-green; -fx-border-width: 2; -fx-border-radius: 12; -fx-font-size: 32px; -fx-font-weight: bold; -fx-text-fill: -fx-ios-green; -fx-text-inner-color: -fx-ios-green; -fx-padding: 0;";

        for (TextField cell : codeCells) {
            cell.setDisable(true);
        }

        for (int i = 0; i < codeCells.length; i++) {
            TextField cell = codeCells[i];

            PauseTransition cellDelay = new PauseTransition(Duration.millis(i * 100));
            cellDelay.setOnFinished(e -> {
                cell.setStyle(successStyle);

                ScaleTransition pop = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, cell);
                pop.setFromX(1.0); pop.setFromY(1.0);
                pop.setToX(1.15); pop.setToY(1.15);
                pop.setAutoReverse(true);
                pop.setCycleCount(2);
                pop.play();
            });
            cellDelay.play();
        }

        PauseTransition iconDelay = new PauseTransition(Duration.millis(700));
        iconDelay.setOnFinished(e -> {
            successIcon.setVisible(true);
            successIcon.setOpacity(0);
            successIcon.setScaleX(0.5);
            successIcon.setScaleY(0.5);

            FadeTransition showCheck = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, successIcon);
            showCheck.setToValue(1);
            ScaleTransition scaleCheck = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, successIcon);
            scaleCheck.setToX(2.5);
            scaleCheck.setToY(2.5);
            scaleCheck.setInterpolator(ELASTIC_POP);

            new ParallelTransition(showCheck, scaleCheck).play();
        });
        iconDelay.play();

        PauseTransition closeDelay = new PauseTransition(Duration.millis(1800));
        closeDelay.setOnFinished(e -> {
            ScaleTransition shrink = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, contentCard);
            shrink.setToX(0.8);
            shrink.setToY(0.8);
            FadeTransition fadeOut = new FadeTransition(edu.linkup.utils.Motion.T_BASE, contentCard);
            fadeOut.setToValue(0);

            if (resendTimer != null) resendTimer.stop();
            ParallelTransition closeAnim = new ParallelTransition(shrink, fadeOut);
            closeAnim.setOnFinished(evt -> {
                Stage currentStage = (Stage) confirmBtn.getScene().getWindow();
                currentStage.close();

                if (parentController != null) {
                    Platform.runLater(() -> parentController.handleVerificationSuccess(email));
                }
            });
            closeAnim.play();
        });
        closeDelay.play();
    }

    private void shakeError() {
        // для нової спроби
        for (TextField cell : codeCells) cell.setEditable(true);

        boolean isDark = edu.linkup.utils.ThemeManager.getInstance().isDarkMode();
        String errorBg = "-lu-danger-soft";
        String errorStyle = "-fx-background-color: " + errorBg + "; -fx-border-color: -fx-danger; -fx-border-width: 2; -fx-border-radius: 12; -fx-font-size: 32px; -fx-font-weight: bold; -fx-text-fill: -fx-danger; -fx-text-inner-color: -fx-danger; -fx-padding: 0;";

        for (int i = 0; i < codeCells.length; i++) {
            TextField cell = codeCells[i];

            PauseTransition delay = new PauseTransition(Duration.millis(i * 50));
            delay.setOnFinished(e -> {
                cell.setStyle(errorStyle);

                TranslateTransition shake = new TranslateTransition(edu.linkup.utils.Motion.T_PRESS, cell);
                shake.setByX(5);
                shake.setCycleCount(5);
                shake.setAutoReverse(true);
                shake.setOnFinished(ev -> cell.setTranslateX(0));
                shake.play();
            });
            delay.play();
        }
    }

    private void setupButtonAnimations() {
        confirmBtn.setOnMouseEntered(e -> {
            ScaleTransition st = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, confirmBtn);
            st.setToX(1.05); st.setToY(1.05); edu.linkup.utils.Motion.playExclusive(st);
        });
        confirmBtn.setOnMouseExited(e -> {
            ScaleTransition st = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, confirmBtn);
            st.setToX(1.0); st.setToY(1.0); edu.linkup.utils.Motion.playExclusive(st);
        });
    }
}