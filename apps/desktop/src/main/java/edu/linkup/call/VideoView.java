package edu.linkup.call;

import dev.onvoid.webrtc.media.FourCC;
import dev.onvoid.webrtc.media.video.VideoBufferConverter;
import dev.onvoid.webrtc.media.video.VideoFrame;
import dev.onvoid.webrtc.media.video.VideoFrameBuffer;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Відображення відеокадрів WebRTC у JavaFX.
 * Кадр конвертується (I420 → BGRA) у потоці WebRTC, а на екран потрапляє лише найсвіжіший —
 * якщо JavaFX не встигає, проміжні кадри просто пропускаються.
 * Режим «cover»: картинка заповнює всю область і обрізається по краях (як у відеодзвінках).
 *
 * Ідея потрійної буферизації — з VideoView бібліотеки webrtc-java (Apache 2.0).
 */
public class VideoView extends Region {

    private final Canvas canvas = new Canvas();
    private final Rectangle clip = new Rectangle();

    private final BooleanProperty mirrored = new SimpleBooleanProperty(this, "mirrored");
    private final ReadOnlyBooleanWrapper hasFrame = new ReadOnlyBooleanWrapper(this, "hasFrame", false);
    private double cornerRadius = 0;
    private boolean cover = true;

    private final Object convertLock = new Object();
    private final Object lock = new Object();
    private Pixels back, ready;
    private boolean scheduled;

    // лише в потоці JavaFX
    private Pixels shown;
    private WritableImage image;
    private int rotation;

    public VideoView() {
        getChildren().add(canvas);
        setMinSize(0, 0);
        setPrefSize(640, 360);
        setClip(clip);
        mirrored.addListener((o, a, b) -> draw());
        setMouseTransparent(true);
    }

    public void setCornerRadius(double r) {
        cornerRadius = r;
        requestLayout();
    }

    /** true — заповнити область (обрізаючи), false — вписати повністю. */
    public void setCover(boolean cover) {
        this.cover = cover;
        draw();
    }

    public BooleanProperty mirroredProperty() { return mirrored; }
    public void setMirrored(boolean m) { mirrored.set(m); }

    /** Чи є що показати (прийшов хоч один кадр після останнього clear()). */
    public ReadOnlyBooleanProperty hasFrameProperty() { return hasFrame.getReadOnlyProperty(); }

    /** Викликається з потоку WebRTC. Кадр НЕ звільняє — це робить той, хто викликав. */
    public void accept(VideoFrame frame) {
        VideoFrameBuffer buffer = frame.buffer;
        int w = buffer.getWidth();
        int h = buffer.getHeight();
        if (w <= 0 || h <= 0) return;

        synchronized (convertLock) {
            Pixels target = back;
            if (target == null || !target.fits(w, h)) target = new Pixels(w, h);
            try {
                // ARGB у libyuv — це B, G, R, A у пам'яті, тобто BGRA для JavaFX
                target.data.clear();
                VideoBufferConverter.convertFromI420(buffer, target.data, FourCC.ARGB);
                target.data.rewind();
            } catch (Exception e) {
                return;
            }
            target.rotation = frame.rotation;

            synchronized (lock) {
                back = ready;
                ready = target;
                if (scheduled) return;
                scheduled = true;
            }
        }
        Platform.runLater(this::present);
    }

    /** Прибрати картинку (камеру вимкнули / дзвінок завершено). */
    public void clear() {
        synchronized (lock) {
            ready = null;
            back = null;
        }
        shown = null;
        image = null;
        hasFrame.set(false);
        draw();
    }

    @Override
    protected void layoutChildren() {
        canvas.setWidth(getWidth());
        canvas.setHeight(getHeight());
        clip.setWidth(getWidth());
        clip.setHeight(getHeight());
        clip.setArcWidth(cornerRadius * 2);
        clip.setArcHeight(cornerRadius * 2);
        draw();
    }

    private void present() {
        Pixels next;
        synchronized (lock) {
            scheduled = false;
            next = ready;
            if (next == null) return;
            ready = shown;
            shown = next;
        }
        if (image == null || image.getWidth() != next.width || image.getHeight() != next.height) {
            image = new WritableImage(next.width, next.height);
        }
        image.getPixelWriter().setPixels(0, 0, next.width, next.height,
                PixelFormat.getByteBgraPreInstance(), next.data, next.width * 4);
        rotation = next.rotation;
        if (!hasFrame.get()) hasFrame.set(true);
        draw();
    }

    private void draw() {
        GraphicsContext g = canvas.getGraphicsContext2D();
        double width = canvas.getWidth();
        double height = canvas.getHeight();
        g.clearRect(0, 0, width, height);
        if (image == null || width <= 0 || height <= 0) return;

        boolean sideways = rotation == 90 || rotation == 270;
        double iw = sideways ? image.getHeight() : image.getWidth();
        double ih = sideways ? image.getWidth() : image.getHeight();
        double scale = cover ? Math.max(width / iw, height / ih) : Math.min(width / iw, height / ih);

        g.save();
        g.translate(width / 2, height / 2);
        g.scale(mirrored.get() ? -scale : scale, scale);
        g.rotate(rotation);
        g.setImageSmoothing(true);
        g.drawImage(image, -image.getWidth() / 2, -image.getHeight() / 2);
        g.restore();
    }

    private static final class Pixels {
        final int width, height;
        final ByteBuffer data;
        int rotation;

        Pixels(int width, int height) {
            this.width = width;
            this.height = height;
            this.data = ByteBuffer.allocateDirect(width * height * 4).order(ByteOrder.LITTLE_ENDIAN);
        }

        boolean fits(int w, int h) { return width == w && height == h; }
    }
}
