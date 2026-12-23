package edu.linkup.controller.chat;

import edu.linkup.utils.GlassModal;
import edu.linkup.utils.I18n;
import edu.linkup.utils.Motion;
import javafx.animation.FadeTransition;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;
import javafx.scene.input.Clipboard;
import javafx.scene.input.DragEvent;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

import static edu.linkup.utils.I18n.tr;

/** Файли в чат мимо кнопки «скріпка»: перетягування з Провідника і вставка з буфера. */
public final class FileDrop {

    public interface Host {
        /** Назва відкритого чату або null, якщо писати в нього не можна. */
        String target();
        /** Файли вибрано; далі — звичайний шлях вкладень із підтвердженням. */
        void files(List<File> files);
        Runnable sheet(VBox body, double width);
    }

    private static final String IC_DOWN = "M12 3A0.75 0.75 0 0 1 12.75 3.75L12.75 13.19L16.22 9.72A0.75 0.75 0 0 1 17.28 10.78L12.53 15.53A0.75 0.75 0 0 1 11.47 15.53L6.72 10.78A0.75 0.75 0 0 1 7.78 9.72L11.25 13.19L11.25 3.75A0.75 0.75 0 0 1 12 3ZM4.5 14.25A0.75 0.75 0 0 1 5.25 15L5.25 18.75L18.75 18.75L18.75 15A0.75 0.75 0 0 1 20.25 15L20.25 19.5A0.75 0.75 0 0 1 19.5 20.25L4.5 20.25A0.75 0.75 0 0 1 3.75 19.5L3.75 15A0.75 0.75 0 0 1 4.5 14.25Z";

    private final StackPane root;
    private final Region area;
    private final Host host;
    private StackPane hint;

    /**
     * @param root корінь вікна, над яким малюється підказка
     * @param area область чату, що приймає файли
     */
    public FileDrop(StackPane root, Region area, Host host) {
        this.root = root;
        this.area = area;
        this.host = host;
        area.addEventHandler(DragEvent.DRAG_OVER, e -> {
            if (!accepts(e)) return;
            e.acceptTransferModes(TransferMode.COPY);
            show();
            e.consume();
        });
        area.setOnDragExited(e -> hide());
        area.addEventHandler(DragEvent.DRAG_DROPPED, e -> {
            hide();
            if (!accepts(e)) return;
            List<File> files = List.copyOf(e.getDragboard().getFiles());
            e.setDropCompleted(true);
            e.consume();
            javafx.application.Platform.runLater(() -> host.files(files));   // спершу відпускаємо Провідник
        });
    }

    private boolean accepts(DragEvent e) {
        return e.getGestureSource() == null && e.getDragboard().hasFiles() && host.target() != null;
    }

    private void show() {
        if (hint != null) return;
        Label title = new Label(tr("drop.title", "Відпустіть, щоб надіслати"));
        title.getStyleClass().add("drop-title");
        Label to = new Label(host.target());
        to.getStyleClass().add("drop-sub");
        VBox text = new VBox(6, GlassModal.icon(IC_DOWN, "drop-icon", 1.5), title, to);
        text.setAlignment(Pos.CENTER);
        VBox.setMargin(title, new javafx.geometry.Insets(12, 0, 0, 0));
        hint = new StackPane(text);
        hint.getStyleClass().add("drop-hint");
        hint.setManaged(false);
        hint.setMouseTransparent(true);
        Bounds b = root.sceneToLocal(area.localToScene(area.getLayoutBounds()));
        hint.resizeRelocate(b.getMinX(), b.getMinY(), b.getWidth(), b.getHeight());
        root.getChildren().add(hint);
        fade(hint, 0, 1, null);
    }

    private void hide() {
        if (hint == null) return;
        Node gone = hint;
        hint = null;
        fade(gone, gone.getOpacity(), 0, () -> root.getChildren().remove(gone));
    }

    private static void fade(Node n, double from, double to, Runnable then) {
        FadeTransition f = new FadeTransition(Motion.T_FAST, n);
        f.setFromValue(from);
        f.setToValue(to);
        if (then != null) f.setOnFinished(e -> then.run());
        f.play();
    }

    /** Вставка з буфера. false — там звичайний текст, хай вставляє поле. */
    public boolean paste(Clipboard c) {
        if (host.target() == null) return false;
        if (c.hasFiles() && !c.getFiles().isEmpty()) {
            host.files(List.copyOf(c.getFiles()));
            return true;
        }
        if (c.hasString() || !c.hasImage()) return false;
        Image image = c.getImage();
        if (image == null) return false;
        try {
            host.files(List.of(save(image)));
            return true;
        } catch (IOException e) {
            System.err.println("[paste] " + e.getMessage());
            return false;
        }
    }

    static File save(Image image) throws IOException {
        int w = (int) image.getWidth(), h = (int) image.getHeight();
        if (w <= 0 || h <= 0 || image.getPixelReader() == null) throw new IOException("no image");
        // Windows часто кладе знімок із нульовою прозорістю в усіх пікселях. Кольори при цьому цілі,
        // але видно їх лише в сирих (premultiplied) даних: звичайне перетворення дало б чорний прямокутник
        int[] raw = new int[w * h];
        image.getPixelReader().getPixels(0, 0, w, h, PixelFormat.getIntArgbPreInstance(), raw, 0, w);
        boolean blank = true;
        for (int p : raw) if (p >>> 24 != 0) { blank = false; break; }
        BufferedImage out = new BufferedImage(w, h, blank ? BufferedImage.TYPE_INT_RGB : BufferedImage.TYPE_INT_ARGB_PRE);
        out.getRaster().setDataElements(0, 0, w, h, raw);

        File dir = Files.createTempDirectory("linkup-paste").toFile();
        File file = new File(dir, "Screenshot " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH-mm-ss")) + ".png");
        dir.deleteOnExit();
        file.deleteOnExit();
        if (!ImageIO.write(out, "png", file)) throw new IOException("png");
        return file;
    }

    /** Перепитати перед надсиланням: кинути файл не туди легко, а повернути — ні. */
    public void confirm(List<File> files, Runnable send) {
        String chat = host.target();
        if (chat == null) return;
        VBox body = new VBox(12);
        Label title = new Label(tr("drop.confirm", "Надіслати файли?"));
        title.getStyleClass().add("lu-dialog-title");
        Label to = new Label(chat);
        to.getStyleClass().add("lu-dialog-text");
        VBox list = new VBox(6);
        for (File f : files.subList(0, Math.min(5, files.size()))) {
            Label name = new Label(f.getName());
            name.getStyleClass().add("drop-file");
            HBox.setHgrow(name, Priority.ALWAYS);
            name.setMaxWidth(Double.MAX_VALUE);
            name.setMinWidth(0);
            Label size = new Label(MediaSender.humanSize(f.length()));
            size.getStyleClass().add("lu-dialog-text");
            size.setMinWidth(Region.USE_PREF_SIZE);
            list.getChildren().add(new HBox(10, name, size));
        }
        if (files.size() > 5) {
            Label more = new Label(I18n.f("drop.more", "і ще {0}", files.size() - 5));
            more.getStyleClass().add("lu-dialog-text");
            list.getChildren().add(more);
        }
        Button cancel = button(tr("common.cancel", "Скасувати"), "lu-dialog-ghost");
        Button ok = button(tr("a11y.send", "Надіслати"), "lu-dialog-primary");
        ok.setDefaultButton(true);
        body.getChildren().addAll(title, to, list, new HBox(10, cancel, ok));
        Runnable close = host.sheet(body, 380);
        cancel.setOnAction(e -> close.run());
        ok.setOnAction(e -> { ok.setDisable(true); close.run(); send.run(); });
    }

    private static Button button(String text, String css) {
        Button b = new Button(text);
        b.getStyleClass().add(css);
        b.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(b, Priority.ALWAYS);
        return b;
    }
}
