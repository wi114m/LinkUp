package edu.linkup.utils;

import javafx.animation.*;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.shape.SVGPath;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.List;

/**
 * Спільна поведінка скляних вікон налаштувань (безпека, оформлення, мова, сповіщення):
 * пружинна поява/закриття картки, каскад рядків, знімок скла, переклад з запасним текстом.
 */
public final class GlassModal {

    private GlassModal() { }

    /** Пружина з легким перельотом — як у меню налаштувань. */
    public static final Interpolator SPRING = edu.linkup.utils.Motion.SPRING;

    /** Поява картки: трохи знизу, зі збільшенням і пружиною. */
    public static void playEntry(Node card) {
        card.setScaleX(0.92);
        card.setScaleY(0.92);
        card.setTranslateY(16);
        card.setOpacity(0);
        ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, card);
        s.setToX(1); s.setToY(1);
        s.setInterpolator(SPRING);
        TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_SLOW, card);
        t.setToY(0);
        t.setInterpolator(SPRING);
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, card);
        f.setToValue(1);
        // Старт — наступним кроком, ПІСЛЯ знімка скла (capture теж іде через runLater):
        // важкий знімок і розмиття більше не «з'їдають» перші кадри анімації, тож картка не стрибає.
        ParallelTransition p = new ParallelTransition(s, t, f);
        Platform.runLater(p::play);
    }

    /** Закриття: картка трохи зменшується, увесь шар згасає. */
    public static void playClose(Node card, Node root, Runnable after) {
        ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, card);
        s.setToX(0.93); s.setToY(0.93);
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, root);
        f.setToValue(0);
        ParallelTransition p = new ParallelTransition(s, f);
        p.setOnFinished(e -> { if (after != null) after.run(); });
        p.play();
    }

    /** Рядки з'являються по черзі. */
    public static void cascade(List<? extends Node> nodes, int baseDelay) {
        int i = 0;
        for (Node n : new ArrayList<>(nodes)) {
            n.setOpacity(0);
            n.setTranslateY(10);
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, n);
            f.setToValue(1);
            TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, n);
            t.setToY(0);
            t.setInterpolator(SPRING);
            ParallelTransition p = new ParallelTransition(f, t);
            p.setDelay(Duration.millis(baseDelay + 45 * Math.min(i++, 8)));
            p.play();
        }
    }

    /**
     * Знімок того, що під карткою, у скло. Трансформації картки на час знімка скидаються,
     * щоб розмита копія лягла точно під нею.
     */
    public static void capture(GlassPane glass, Node card, Region host, Node source) {
        if (glass == null || card == null || source == null) return;
        Platform.runLater(() -> {
            double sx = card.getScaleX(), sy = card.getScaleY(), ty = card.getTranslateY();
            card.setScaleX(1); card.setScaleY(1); card.setTranslateY(0);
            host.applyCss();
            host.layout();
            glass.capture(source, host);
            card.setScaleX(sx); card.setScaleY(sy); card.setTranslateY(ty);
        });
    }

    /** Переклад із запасним текстом, якщо ключа ще немає в бандлі. */
    public static String tr(String key, String fallback) {
        try {
            String v = LanguageManager.getInstance().getString(key);
            return (v == null || v.isBlank() || v.equals(key)) ? fallback : v;
        } catch (Exception e) {
            return fallback;
        }
    }

    /** «МОВА» → «Мова»: заголовки з бандлів часто капсом, у шапці скла — звичайний регістр. */
    public static String sentence(String s) {
        if (s == null || s.isBlank()) return s;
        if (!s.equals(s.toUpperCase())) return s;
        String low = s.toLowerCase();
        return Character.toUpperCase(low.charAt(0)) + low.substring(1);
    }

    public static SVGPath icon(String path, String styleClass, double scale) {
        SVGPath p = new SVGPath();
        p.setContent(path);
        if (styleClass != null) p.getStyleClass().add(styleClass);
        p.setScaleX(scale);
        p.setScaleY(scale);
        return p;
    }

    /** Легкий «натиск» на клік. */
    public static void press(Node n) {
        ScaleTransition a = new ScaleTransition(edu.linkup.utils.Motion.T_PRESS, n);
        a.setToX(0.94); a.setToY(0.94);
        ScaleTransition b = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, n);
        b.setToX(1); b.setToY(1);
        b.setInterpolator(SPRING);
        new SequentialTransition(a, b).play();
    }
}
