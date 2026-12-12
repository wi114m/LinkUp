package edu.linkup.utils;

import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.scene.Group;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.WritableImage;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaView;
import javafx.util.Duration;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Обкладинка відео: кадр JPEG (до 720 px за довшим боком) з локального файлу через JavaFX MediaPlayer
 * + snapshot, потім завантаження через presign з {@code posterFor}. Сервер кладе її поруч із відео
 * під тим самим ім'ям з .jpg. Будь-які помилки мовчки ігноруються — тоді видно заглушку відео.
 */
public final class VideoPoster {

    private VideoPoster() {}

    private static final int MAX_SIDE = 720;

    /** Зробити й завантажити обкладинку у фоні (нічого не повертає й не кидає). */
    public static void makeAndUploadAsync(File localVideo, String videoPublicUrl) {
        if (localVideo == null || !localVideo.isFile() || !MediaUrls.isOurs(videoPublicUrl)) return;
        Thread t = new Thread(() -> {
            File jpg = null;
            try {
                jpg = grab(localVideo).get(15, TimeUnit.SECONDS);
                if (jpg != null) MediaUploader.getInstance().uploadPoster(jpg, videoPublicUrl);
            } catch (Exception e) {
                System.err.println("[poster] " + e.getMessage());
            } finally {
                if (jpg != null) jpg.delete();
            }
        }, "video-poster");
        t.setDaemon(true);
        t.start();
    }

    /** Кадр (~1 с або третина короткого відео) у тимчасовий JPEG; null — не вийшло. */
    static CompletableFuture<File> grab(File video) {
        CompletableFuture<File> out = new CompletableFuture<>();
        Platform.runLater(() -> {
            MediaPlayer player;
            try {
                player = new MediaPlayer(new Media(video.toURI().toString()));
            } catch (Exception e) {
                out.complete(null);
                return;
            }
            MediaView view = new MediaView(player);
            view.setPreserveRatio(true);
            new Scene(new Group(view));   // MediaView малює кадри лише у сцені
            player.setMute(true);
            Runnable finish = () -> { player.dispose(); if (!out.isDone()) out.complete(null); };
            out.orTimeout(12, TimeUnit.SECONDS).whenComplete((f, e) -> Platform.runLater(player::dispose));
            player.setOnError(finish);
            player.setOnReady(() -> {
                double w = player.getMedia().getWidth(), h = player.getMedia().getHeight();
                if (w <= 0 || h <= 0) { finish.run(); return; }
                double scale = Math.min(1, MAX_SIDE / Math.max(w, h));
                view.setFitWidth(Math.round(w * scale));
                view.setFitHeight(Math.round(h * scale));
                double total = player.getTotalDuration() == null ? 0 : player.getTotalDuration().toMillis();
                double at = total > 0 ? Math.min(1000, total / 3) : 0;
                player.currentTimeProperty().addListener((o, a, b) -> {
                    if (out.isDone() || b.toMillis() < at) return;
                    player.pause();
                    // кадр має встигнути намалюватись
                    Platform.runLater(() -> Platform.runLater(() -> {
                        if (out.isDone()) return;
                        try {
                            WritableImage img = view.snapshot(new SnapshotParameters(), null);
                            BufferedImage rgb = toRgb(SwingFXUtils.fromFXImage(img, null));
                            Thread writer = new Thread(() -> {
                                try { out.complete(writeJpeg(rgb)); } catch (Exception e) { out.complete(null); }
                            }, "video-poster-jpeg");
                            writer.setDaemon(true);
                            writer.start();
                        } catch (Exception e) {
                            out.complete(null);
                        }
                    }));
                });
                if (at > 0) player.seek(Duration.millis(at));
                player.play();
            });
        });
        return out;
    }

    private static BufferedImage toRgb(BufferedImage src) {
        BufferedImage rgb = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        var g = rgb.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return rgb;
    }

    private static File writeJpeg(BufferedImage img) throws Exception {
        File f = File.createTempFile("linkup_poster_", ".jpg");
        f.deleteOnExit();
        for (float q : new float[]{0.82f, 0.6f}) {
            ImageWriter w = ImageIO.getImageWritersByFormatName("jpg").next();
            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(f);   // з обрізанням попередньої спроби
                 ImageOutputStream ios = ImageIO.createImageOutputStream(fos)) {
                w.setOutput(ios);
                ImageWriteParam p = w.getDefaultWriteParam();
                p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                p.setCompressionQuality(q);
                w.write(null, new IIOImage(img, null, null), p);
            } finally {
                w.dispose();
            }
            if (f.length() <= MediaUploader.limitFor("image/jpeg", true)) return f;
        }
        f.delete();
        return null;
    }
}
