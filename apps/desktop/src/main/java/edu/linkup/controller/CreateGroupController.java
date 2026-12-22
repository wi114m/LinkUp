package edu.linkup.controller;

import edu.linkup.utils.Squircle;
import edu.linkup.model.User;
import edu.linkup.utils.LanguageManager;
import edu.linkup.utils.SupabaseService;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.ImagePattern;
import javafx.stage.FileChooser;

import java.io.File;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;

public class CreateGroupController implements Initializable {

    @FXML private StackPane rootPane;
    @FXML private Squircle avatarCircle;
    @FXML private TextField groupNameField;
    @FXML private VBox usersContainer;
    @FXML private Button btnCreate;
    @FXML private Label lblHeader;
    @FXML private Label lblGroupName;
    @FXML private Label lblParticipants;
    @FXML private Button btnCancel;

    private final SupabaseService supabaseService = new SupabaseService();
    private User currentUser;
    private Runnable onGroupCreatedCallback;
    private Runnable onCloseCallback; // 🔥 Додано колбек для закриття
    private File selectedAvatarFile;
    private final List<String> selectedUserIds = new ArrayList<>();

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        applyTranslations();
        LanguageManager.getInstance().addLanguageChangeListener(this::applyTranslations);
    }

    private void applyTranslations() {
        LanguageManager lang = LanguageManager.getInstance();
        if (lblHeader != null) lblHeader.setText(lang.getString("create_group.title"));
        if (lblGroupName != null) lblGroupName.setText(lang.getString("create_group.name_label"));
        if (groupNameField != null) groupNameField.setPromptText(lang.getString("create_group.name_prompt"));
        if (lblParticipants != null) lblParticipants.setText(lang.getString("create_group.participants_label"));
        if (btnCancel != null) btnCancel.setText(lang.getString("create_group.btn_cancel"));

        if (btnCreate != null) {
            if (btnCreate.isDisabled()) {
                btnCreate.setText(lang.getString("create_group.btn_creating"));
            } else {
                btnCreate.setText(lang.getString("create_group.btn_create"));
            }
        }
    }

    // 🔥 Оновлено сигнатуру: тепер приймаємо ще й onClose
    public void setSetup(User currentUser, Runnable onGroupCreated, Runnable onClose) {
        this.currentUser = currentUser;
        this.onGroupCreatedCallback = onGroupCreated;
        this.onCloseCallback = onClose;
        loadUsers();
    }

    private void loadUsers() {
        Platform.runLater(() -> {
            usersContainer.getChildren().clear();
            usersContainer.getChildren().add(new Label(LanguageManager.getInstance().getString("create_group.loading_contacts")));
        });

        new Thread(() -> {
            try {
                List<User> users = supabaseService.getOtherUsers(currentUser.getEmail());
                Platform.runLater(() -> {
                    usersContainer.getChildren().clear();
                    if (users.isEmpty()) {
                        usersContainer.getChildren().add(new Label(LanguageManager.getInstance().getString("create_group.no_contacts")));
                        return;
                    }
                    for (User u : users) {
                        if (u.getId() != null && u.getId().equals(currentUser.getId())) continue;
                        usersContainer.getChildren().add(createUserItem(u));
                    }
                });
            } catch (Exception e) {
                Platform.runLater(() -> usersContainer.getChildren().add(new Label(LanguageManager.getInstance().getString("create_group.error_loading"))));
            }
        }).start();
    }

    private HBox createUserItem(User u) {
        HBox box = new HBox(12);
        box.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        box.getStyleClass().add("user-item");
        box.setStyle("-fx-padding: 8 12; -fx-background-radius: 8; -fx-cursor: hand;");

        CheckBox checkBox = new CheckBox();
        checkBox.setMouseTransparent(true);

        Squircle ava = new Squircle(18);
        if (u.getAvatarUrl() != null && !u.getAvatarUrl().isEmpty()) {
            Image img = new Image(u.getAvatarUrl(), 36, 36, true, true, true);
            img.progressProperty().addListener((obs, oldVal, newVal) -> {
                if (newVal.doubleValue() == 1.0 && !img.isError()) ava.setFill(new ImagePattern(img));
            });
        } else {
            int hash = u.getEmail().hashCode();
            ava.setFill(javafx.scene.paint.Color.rgb(Math.abs(hash % 200) + 55, Math.abs((hash / 100) % 200) + 55, Math.abs((hash / 200) % 200) + 55));
        }

        VBox info = new VBox(2);
        Label nameLabel = new Label(u.getFullName());
        // 🔥 ВИПРАВЛЕНО: замість "white" використовуємо адаптивний колір теми
        nameLabel.setStyle("-fx-text-fill: -fx-text-primary; -fx-font-weight: bold; -fx-font-size: 13px;");

        Label emailLabel = new Label(u.getEmail());
        emailLabel.setStyle("-fx-text-fill: -fx-text-muted; -fx-font-size: 11px;");
        info.getChildren().addAll(nameLabel, emailLabel);

        box.getChildren().addAll(checkBox, ava, info);

        box.setOnMouseClicked(e -> {
            boolean newState = !checkBox.isSelected();
            checkBox.setSelected(newState);
            if (newState) {
                if (u.getId() != null && !selectedUserIds.contains(u.getId())) selectedUserIds.add(u.getId());
                box.getStyleClass().add("user-item-selected");
                // 🔥 Тло виділення адаптивне (напівпрозорий акцент)
                box.setStyle("-fx-padding: 8 12; -fx-background-radius: 8; -fx-background-color: -fx-bg-secondary; -fx-cursor: hand;");
            } else {
                selectedUserIds.remove(u.getId());
                box.getStyleClass().remove("user-item-selected");
                box.setStyle("-fx-padding: 8 12; -fx-background-radius: 8; -fx-background-color: transparent; -fx-cursor: hand;");
            }
        });

        return box;
    }

    @FXML
    protected void onChooseAvatar() {
        try {
            FileChooser fc = new FileChooser();
            fc.setTitle(LanguageManager.getInstance().getString("create_group.avatar_prompt"));
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Images", "*.png", "*.jpg", "*.jpeg"));

            File f = fc.showOpenDialog(rootPane.getScene().getWindow());
            if (f != null) {
                this.selectedAvatarFile = f;
                avatarCircle.setFill(new ImagePattern(new Image(f.toURI().toString())));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @FXML
    protected void onCreate() {
        String name = groupNameField.getText().trim();
        if (name.isEmpty()) {
            groupNameField.setStyle("-fx-border-color: -fx-danger; -fx-border-width: 1; -fx-border-radius: 8;");
            new Thread(() -> {
                try { Thread.sleep(1500); } catch (Exception e){}
                Platform.runLater(() -> groupNameField.setStyle(""));
            }).start();
            return;
        }

        if (selectedUserIds.isEmpty()) return;

        btnCreate.setDisable(true);
        btnCreate.setText(LanguageManager.getInstance().getString("create_group.btn_creating"));

        new Thread(() -> {
            boolean success = supabaseService.createGroupChat(name, selectedUserIds, selectedAvatarFile, currentUser.getId());
            Platform.runLater(() -> {
                if (success) {
                    if (onGroupCreatedCallback != null) onGroupCreatedCallback.run();
                    closeWindow();
                } else {
                    btnCreate.setDisable(false);
                    btnCreate.setText(LanguageManager.getInstance().getString("create_group.btn_create"));
                }
            });
        }).start();
    }

    @FXML
    protected void onCancel() {
        closeWindow();
    }

    private void closeWindow() {
        // 🔥 Тепер ми просто викликаємо колбек, який прибере це вікно з головного екрану
        if (onCloseCallback != null) {
            onCloseCallback.run();
        }
    }
}