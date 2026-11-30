package edu.linkup.utils;

import edu.linkup.controller.UpdateWindowController;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

/**
 * Вхідна точка оновлень (викликається з екрана входу й головного вікна).
 * Уся логіка — у {@link UpdateService}; тут лише примусове вікно для критичних оновлень.
 */
public class UpdateManager {

    /** Поточна версія клієнта (див. {@link UpdateService#CURRENT_VERSION}). */
    public static final String CURRENT_VERSION = UpdateService.CURRENT_VERSION;

    private static Stage forcedStage;

    public static void checkForUpdates(SupabaseService ignored) {
        UpdateService u = UpdateService.get();
        u.onForced(UpdateManager::showForcedDialog);
        u.start();
    }

    /** Критичне оновлення або версія нижче мінімальної: без оновлення працювати не можна. */
    private static void showForcedDialog(UpdateService u) {
        if (forcedStage != null && forcedStage.isShowing()) return;
        try {
            FXMLLoader loader = new FXMLLoader(UpdateManager.class.getResource("/edu/linkup/update-view.fxml"));
            Parent root = loader.load();
            UpdateWindowController controller = loader.getController();
            controller.setup(u);

            Stage st = new Stage();
            st.initStyle(StageStyle.TRANSPARENT);
            st.initModality(Modality.APPLICATION_MODAL);
            Scene scene = new Scene(root);
            scene.setFill(Color.TRANSPARENT);
            st.setScene(scene);
            st.centerOnScreen();
            st.setOnCloseRequest(e -> System.exit(0));
            forcedStage = st;
            st.show();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
