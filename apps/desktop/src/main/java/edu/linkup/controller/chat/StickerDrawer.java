package edu.linkup.controller.chat;

import edu.linkup.model.StickerPack;
import edu.linkup.utils.Motion;
import edu.linkup.utils.StickerPanel;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.scene.CacheHint;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.Duration;

/**
 * Висувна панель стікерів над полем вводу: обгортка над {@link StickerPanel} (набори, пошук, свої набори)
 * з анімацією відкриття/закриття.
 *
 * <p>Анімація одна на панель: новий виклик зупиняє попередній і стартує з поточної висоти,
 * тож швидкі кліки по кнопці не «змагаються» між собою (раніше панель смикалась).
 */
public final class StickerDrawer {

    /** Що панель бере в екрана чату. */
    public interface Host {
        /** Надіслати стікер у відкритий чат. false — чат не відкрито. */
        boolean sendSticker(StickerPack.Sticker sticker);
        void toast(String text);
        /** Скляне модальне вікно; повертає дію «закрити». */
        Runnable sheet(VBox body, double width);
        Window window();
    }

    private static final double HEIGHT = 320;

    private final ScrollPane drawer;
    private final StickerPanel panel;
    private Animation anim;
    private boolean open;

    /** @param drawer ScrollPane із FXML (stickerScroll), у який вкладається панель */
    public StickerDrawer(ScrollPane drawer, Host host) {
        this.drawer = drawer;
        this.panel = new StickerPanel(new StickerPanel.Host() {
            @Override public boolean send(StickerPack.Sticker sticker) { return host.sendSticker(sticker); }
            @Override public void toast(String text) { host.toast(text); }
            @Override public Runnable sheet(VBox body, double width) { return host.sheet(body, width); }
            @Override public Window window() { return host.window(); }
        });
        drawer.setContent(panel);
        drawer.setFitToHeight(true);
        drawer.setFitToWidth(true);
        drawer.setMaxHeight(Region.USE_PREF_SIZE);
        drawer.setMinHeight(0);
        drawer.setPrefHeight(0);
        drawer.setOpacity(0);
        drawer.setVisible(false);
        drawer.setManaged(false);
    }

    public boolean isOpen() { return open; }

    public void toggle() {
        if (open) close(); else open();
    }

    public void open() {
        if (open) return;
        open = true;
        panel.onShown();
        drawer.setVisible(true);
        drawer.setManaged(true);
        animateTo(HEIGHT, 1, Motion.T_MEDIUM, Motion.EASE_OUT, null);
    }

    public void close() {
        if (!open) return;
        open = false;
        animateTo(0, 0, Motion.T_BASE, Motion.EASE_IN, () -> {
            drawer.setVisible(false);
            drawer.setManaged(false);
        });
    }

    /** Відкрити набір за коротким ім'ям (клік по стікеру в чаті). */
    public void openPack(String shortName) {
        if (shortName != null) panel.openPack(shortName);
    }

    private void animateTo(double height, double opacity, Duration d, javafx.animation.Interpolator ease, Runnable after) {
        if (anim != null) anim.stop();   // продовжуємо з поточного стану, а не з початку
        // Під час руху висоти панель малюється з кешу — без перерахунку сітки стікерів на кожному кадрі
        drawer.setCache(true);
        drawer.setCacheHint(CacheHint.SPEED);
        Timeline t = new Timeline(new KeyFrame(d,
                new KeyValue(drawer.minHeightProperty(), height, ease),
                new KeyValue(drawer.prefHeightProperty(), height, ease),
                new KeyValue(drawer.opacityProperty(), opacity, ease)));
        t.setOnFinished(e -> {
            drawer.setCache(false);
            if (after != null) after.run();
        });
        anim = t;
        t.play();
    }
}
