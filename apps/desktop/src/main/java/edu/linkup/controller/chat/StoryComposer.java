package edu.linkup.controller.chat;

import edu.linkup.utils.I18n;
import edu.linkup.utils.MediaContent;
import edu.linkup.utils.MediaUploader;
import edu.linkup.utils.Stories;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaView;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;

import static edu.linkup.utils.I18n.tr;

/** Нова історія: вибір файлу, перегляд, підпис, публікація. */
public final class StoryComposer {

    private StoryComposer() { }

    public static void open(Sheets.Host host, Window window, Runnable published) {
        FileChooser fc = new FileChooser();
        fc.setTitle(tr("story.add", "Додати історію"));
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(tr("story.files", "Фото й відео"),
                "*.jpg", "*.jpeg", "*.png", "*.mp4", "*.m4v"));
        File file = fc.showOpenDialog(window);
        if (file != null) show(host, file, published);
    }

    static void show(Sheets.Host host, File file, Runnable published) {
        boolean video = MediaContent.isVideoFile(file.getName());
        if (video && file.length() > Stories.MAX_VIDEO_BYTES) {
            host.toast(tr("story.too_big", "Відео більше за 15 МБ. Оберіть коротше або стисніть його"));
            return;
        }
        VBox body = Sheets.body(tr("story.new", "Нова історія"));
        StackPane preview = new StackPane();
        preview.getStyleClass().add("story-preview");
        preview.setPrefHeight(330);
        Button cancel = Sheets.cancel(), go = Sheets.button(tr("story.publish", "Опублікувати"), "lu-dialog-primary");
        MediaPlayer[] player = new MediaPlayer[1];
        if (video) {
            go.setDisable(true);   // доки не знаємо тривалість
            try {
                MediaPlayer p = player[0] = new MediaPlayer(new Media(file.toURI().toString()));
                p.setMute(true);
                p.setCycleCount(MediaPlayer.INDEFINITE);
                MediaView v = new MediaView(p);
                v.setPreserveRatio(true);
                v.setFitHeight(330);
                v.setFitWidth(330);
                preview.getChildren().add(v);
                p.setOnReady(() -> {
                    p.play();
                    if (p.getTotalDuration().toSeconds() > Stories.MAX_VIDEO_SECONDS)
                        host.toast(tr("story.too_long", "Відео в історії — не довше за хвилину"));
                    else go.setDisable(false);
                });
                p.setOnError(() -> host.toast(tr("story.bad_video", "Не вдалося прочитати відео")));
            } catch (Exception e) {
                host.toast(tr("story.bad_video", "Не вдалося прочитати відео"));
                return;
            }
        } else {
            ImageView v = new ImageView(new Image(file.toURI().toString(), 660, 660, true, true, true));
            v.setPreserveRatio(true);
            v.setFitHeight(330);
            v.setFitWidth(330);
            preview.getChildren().add(v);
        }
        // Вікно закривають і кліком поза карткою: плеєр зупиняємо, щойно картка зникла
        preview.sceneProperty().addListener((o, a, b) -> { if (b == null && player[0] != null) { player[0].dispose(); player[0] = null; } });

        TextField caption = Sheets.field(new TextField(), tr("story.caption", "Додати підпис…"), Stories.MAX_CAPTION);
        body.getChildren().addAll(preview, caption,
                Sheets.note(tr("story.note", "24 години її бачитимуть люди, з якими у вас є особистий чат.")), Sheets.row(cancel, go));
        Runnable close = host.sheet(body, 380);
        cancel.setOnAction(e -> close.run());
        go.setOnAction(e -> {
            go.setDisable(true);
            caption.setDisable(true);
            go.setText(tr("story.publishing", "Публікуємо…"));
            String text = caption.getText();
            MediaUploader.Progress progress = (sent, total) -> Platform.runLater(() -> {
                if (total > 0) go.setText(I18n.f("story.progress", "Публікуємо… {0}%", Math.min(99, sent * 100 / total)));
            });
            Thread t = new Thread(() -> {
                String error = Stories.publish(file, video, text, progress);
                Platform.runLater(() -> {
                    if (error == null) {
                        close.run();
                        host.toast(tr("story.published", "Історію опубліковано"));
                        published.run();
                        return;
                    }
                    host.toast(error);
                    go.setText(tr("story.publish", "Опублікувати"));
                    go.setDisable(false);
                    caption.setDisable(false);
                });
            }, "story-publish");
            t.setDaemon(true);
            t.start();
        });
    }
}
