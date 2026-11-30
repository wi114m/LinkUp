package edu.linkup.utils;

import edu.linkup.App;
import edu.linkup.controller.MainController;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.paint.Color;
import javafx.util.Pair;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;

public class ViewPreloader {

    private static CompletableFuture<Pair<Parent, MainController>> mainViewFuture;

    public static synchronized void preload() {
        if (mainViewFuture != null) return;

        mainViewFuture = CompletableFuture.supplyAsync(() -> {
            try {
                // фхмл у фоновому потоці
                FXMLLoader loader = new FXMLLoader(App.class.getResource("/edu/linkup/main-view.fxml"));
                Parent root = loader.load();
                MainController controller = loader.getController();
                return new Pair<>(root, controller);
            } catch (IOException e) {
                e.printStackTrace();
                throw new RuntimeException("Failed to preload main view", e);
            }
        });
    }

    // перехід і метод отримання
    public static synchronized CompletableFuture<Pair<Parent, MainController>> getMainView() {
        if (mainViewFuture == null) {
            System.out.println("⚠️ Preloader was not ready. Starting late load...");
            preload();
        }
        return mainViewFuture;
    }
}