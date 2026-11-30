package edu.linkup.controller;

import edu.linkup.model.User;
import edu.linkup.utils.LanguageManager;
import edu.linkup.utils.SupabaseService;
import edu.linkup.utils.ThemeManager;
import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.TranslateTransition;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.net.URL;
import java.util.ResourceBundle;
import java.util.function.Consumer;

public class AddContactController implements Initializable {

    // фхмл
    @FXML private StackPane rootPane;
    @FXML private VBox contentCard;

    @FXML private Label lblTitle;
    @FXML private Label lblSubtitle;

    @FXML private TextField emailField;
    @FXML private Label errorLabel;
    @FXML private Button btnAdd;
    @FXML private Button btnCancel;

    // бд і інші сервіси
    private final SupabaseService supabaseService = new SupabaseService();
    private User currentUser;
    private Consumer<User> onContactAddedCallback;

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        setupEntryAnimation();
        setupValidationListeners();

        // 🔥 Підключаємо локалізацію
        applyTranslations();
        LanguageManager.getInstance().addLanguageChangeListener(this::applyTranslations);
    }

    // переклад!!
    private void applyTranslations() {
        LanguageManager lang = LanguageManager.getInstance();

        if (lblTitle != null) lblTitle.setText(lang.getString("add_contact.title"));
        if (lblSubtitle != null) lblSubtitle.setText(lang.getString("add_contact.subtitle"));
        if (emailField != null) emailField.setPromptText(lang.getString("add_contact.prompt"));
        if (btnCancel != null) btnCancel.setText(lang.getString("add_contact.btn_cancel"));

        if (btnAdd != null) {
            if (btnAdd.isDisabled()) {
                btnAdd.setText(lang.getString("add_contact.btn_searching"));
            } else {
                btnAdd.setText(lang.getString("add_contact.btn_add"));
            }
        }

        hideError();
    }


    public void setSetup(User currentUser, Consumer<User> onContactAdded) {
        this.currentUser = currentUser;
        this.onContactAddedCallback = onContactAdded;
    }

    // кнопки

    @FXML
    protected void onAdd() {
        String email = emailField.getText().trim();

        if (!validateInput(email)) return;

        setLoadingState(true);

        // пошук та створення в одному фоновому потоці
        new Thread(() -> performAddContactTask(email)).start();
    }

    @FXML
    protected void onCancel() {
        closeWindow();
    }

    // логіка

    private void performAddContactTask(String email) {
        // пошук користувача
        User foundUser = supabaseService.findUserByEmail(email);

        if (foundUser == null) {
            handleError(LanguageManager.getInstance().getString("add_contact.error_not_found"));
            return;
        }

        // створення або отримання чату
        String chatId = supabaseService.createPrivateChatIfNotExists(currentUser.getId(), foundUser.getId());

        Platform.runLater(() -> {
            if (chatId != null) {
                System.out.println("[AddContact] Chat initialized successfully.");
                if (onContactAddedCallback != null) {
                    onContactAddedCallback.accept(foundUser);
                }
                closeWindow();
            } else {
                showError(LanguageManager.getInstance().getString("add_contact.error_chat_creation"));
                setLoadingState(false);
            }
        });
    }

    private boolean validateInput(String email) {
        LanguageManager lang = LanguageManager.getInstance();

        if (!isValidEmail(email)) {
            showError(lang.getString("add_contact.error_invalid_email"));
            return false;
        }
        if (email.equalsIgnoreCase(currentUser.getEmail())) {
            showError(lang.getString("add_contact.error_self_add"));
            return false;
        }
        return true;
    }

    private boolean isValidEmail(String email) {
        if (email == null || email.isBlank() || email.length() > 254) return false;
        return email.matches("^[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}$");
    }

    // юай доп

    private void setupEntryAnimation() {
        rootPane.setOpacity(0);
        contentCard.setScaleX(0.8);
        contentCard.setScaleY(0.8);

        Platform.runLater(() -> {
            if (rootPane.getScene() != null) {
                ThemeManager.getInstance().setScene(rootPane.getScene());
            }

            FadeTransition ft = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, rootPane);
            ft.setToValue(1);

            ScaleTransition st = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, contentCard);
            st.setToX(1); st.setToY(1);

            new ParallelTransition(ft, st).play();
        });
    }

    private void setupValidationListeners() {
        emailField.textProperty().addListener((o) -> hideError());
    }

    private void setLoadingState(boolean isLoading) {
        Platform.runLater(() -> {
            LanguageManager lang = LanguageManager.getInstance();
            btnAdd.setDisable(isLoading);
            btnCancel.setDisable(isLoading);
            emailField.setDisable(isLoading);

            btnAdd.setText(isLoading ? lang.getString("add_contact.btn_searching") : lang.getString("add_contact.btn_add"));
        });
    }

    private void handleError(String message) {
        Platform.runLater(() -> {
            showError(message);
            setLoadingState(false);
        });
    }

    private void showError(String text) {
        errorLabel.setText(text);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);

        TranslateTransition shake = new TranslateTransition(edu.linkup.utils.Motion.T_PRESS, contentCard);
        shake.setByX(10);
        shake.setCycleCount(4);
        shake.setAutoReverse(true);
        shake.play();
    }

    private void hideError() {
        if (errorLabel != null) {
            errorLabel.setVisible(false);
            errorLabel.setManaged(false);
        }
    }

    private void closeWindow() {
        Stage stage = (Stage) rootPane.getScene().getWindow();
        stage.close();
    }
}