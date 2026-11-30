package edu.linkup.utils;

import javafx.scene.image.Image;

import java.util.function.Consumer;

/**
 * Надійне «картинка готова» для фонового завантаження {@link Image}.
 *
 * <p>Чому не просто {@code progressProperty() == 1.0}: JavaFX виставляє progress = 1.0 <b>раніше</b>,
 * ніж стають відомі width/height. Обробник рахував пропорцію як 0/0 = NaN, кліп і контейнер отримували
 * висоту NaN — фото в бульбашці зникало (лишався тільки підпис). Крім того, якщо картинка вже була
 * в кеші й завантажилась до підписки, слухач progress не спрацьовував узагалі — вічний спінер.
 *
 * <p>Тут колбек викликається рівно один раз: коли progress = 1 і розміри > 0 (або одразу, якщо вже так),
 * чи {@code onError} — якщо завантаження не вдалося.
 */
public final class MediaLoad {

    private MediaLoad() {}

    public static void whenReady(Image img, Consumer<Image> onReady, Runnable onError) {
        if (img == null) { if (onError != null) onError.run(); return; }
        Runnable check = new Runnable() {
            private boolean done;
            @Override public void run() {
                if (done) return;
                if (img.isError()) {
                    done = true;
                    if (onError != null) onError.run();
                } else if (img.getProgress() >= 1.0 && img.getWidth() > 0 && img.getHeight() > 0) {
                    done = true;
                    if (onReady != null) onReady.accept(img);
                }
            }
        };
        img.progressProperty().addListener((o, a, b) -> check.run());
        img.widthProperty().addListener((o, a, b) -> check.run());
        img.heightProperty().addListener((o, a, b) -> check.run());
        img.errorProperty().addListener((o, a, b) -> check.run());
        check.run();
    }

    /**
     * Розмір медіа в бульбашці, як у iMessage: не ширше maxW і не вище maxH, пропорції зберігаються
     * (високі скріншоти стають вужчими, а не розтягують стрічку на весь екран).
     */
    public static double[] fit(double w, double h, double maxW, double maxH) {
        if (!(w > 0) || !(h > 0)) return new double[]{maxW, maxW};
        double s = Math.min(maxW / w, maxH / h);
        return new double[]{Math.round(w * s), Math.round(h * s)};
    }
}
