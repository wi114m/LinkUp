package edu.linkup.utils;

import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.util.Duration;

/**
 * Затемнення фону під попапами й вікнами налаштувань.
 *
 * <p>Раніше фон темнішав через {@code ColorAdjust} на всьому {@code mainContent} (і на розмитих
 * шпалерах), а яскравість анімувалась. Ефект на великому контейнері змушує JavaFX на КОЖНОМУ
 * кадрі рендерити весь інтерфейс у позаекранну текстуру, а ефект на шпалерах скидає кеш їхнього
 * розмиття — повноекранний {@code GaussianBlur} рахувався наново щокадру. Поки попап відкритий,
 * те саме платило кожне оновлення чату.
 *
 * <p>Тут — звичайні чорні прямокутники поверх, і анімується лише їхня прозорість (GPU робить це
 * майже даром). Вигляд той самий: {@code brightness = -k} у ColorAdjust — це колір × (1 − k),
 * рівно те, що дає чорний шар із непрозорістю k.
 *
 * <ul>
 *   <li>{@link Mode#ISLANDS} — лише острови (діти {@code islands}) з їхніми заокругленнями;
 *       проміжки зі шпалерами не темнішають — як було з ефектом лише на mainContent;</li>
 *   <li>{@link Mode#FULL} — увесь екран (раніше: mainContent і шпалери разом).</li>
 * </ul>
 * Шар прозорий для миші й сам ховається, коли затемнення знято.
 */
public final class DimLayer extends Pane {

    /** Що затемнювати. */
    public enum Mode { ISLANDS, FULL }

    private final Parent islands;
    private final Region full = new Region();
    private Timeline anim;
    private Mode mode = Mode.FULL;

    /**
     * @param islands контейнер островів (mainContent): його видимі діти-регіони дають форму для {@link Mode#ISLANDS}
     */
    public DimLayer(Parent islands) {
        this.islands = islands;
        getStyleClass().add("dim-layer");
        setMouseTransparent(true);
        setPickOnBounds(false);
        setManaged(true);
        setVisible(false);
        setOpacity(0);
        full.setBackground(new Background(new BackgroundFill(Color.BLACK, CornerRadii.EMPTY, Insets.EMPTY)));
        full.setManaged(false);
        // Форма островів залежить від розміру вікна — перебудовуємо, якщо вікно змінилось під час затемнення
        layoutBoundsProperty().addListener((o, a, b) -> { if (isVisible()) rebuild(); });
    }

    /** Поточна (або цільова) сила затемнення 0..1. */
    public double amount() { return getOpacity(); }

    /**
     * Плавно змінити затемнення. Попередня анімація цього шару зупиняється (останній виклик перемагає).
     *
     * @param mode   що затемнювати (зміна режиму застосовується одразу)
     * @param target сила 0..1 (0 — прибрати; ColorAdjust brightness -0.25 → 0.25)
     */
    public Timeline animateTo(Mode mode, double target, Duration duration, Interpolator interp) {
        if (anim != null) anim.stop();
        if (target > 0 && (!isVisible() || mode != this.mode)) {
            this.mode = mode;
            setVisible(true);
            rebuild();
        }
        anim = new Timeline(new KeyFrame(duration, new KeyValue(opacityProperty(), target, interp)));
        anim.setOnFinished(e -> { if (target <= 0) hideNow(); });
        anim.play();
        return anim;
    }

    /** Прибрати затемнення без анімації (вихід з акаунта тощо). */
    public void hideNow() {
        if (anim != null) anim.stop();
        setOpacity(0);
        setVisible(false);
        getChildren().clear();
    }

    /** Перебудувати чорні форми під поточний режим і розміщення островів. */
    void rebuild() {
        getChildren().clear();
        if (mode == Mode.FULL || islands == null || islands.getScene() == null) {
            full.resizeRelocate(0, 0, Math.max(0, getWidth()), Math.max(0, getHeight()));
            getChildren().add(full);
            return;
        }
        for (Node n : islands.getChildrenUnmodifiable()) {
            if (!n.isVisible() || !(n instanceof Region r)) continue;
            Bounds b = sceneToLocal(r.localToScene(r.getLayoutBounds()));
            if (b == null || b.getWidth() <= 0 || b.getHeight() <= 0) continue;
            Region shape = new Region();
            shape.setManaged(false);
            shape.setBackground(new Background(new BackgroundFill(Color.BLACK, radiiOf(r), Insets.EMPTY)));
            shape.resizeRelocate(b.getMinX(), b.getMinY(), b.getWidth(), b.getHeight());
            getChildren().add(shape);
        }
    }

    /** Заокруглення острова: зі скла острова (GlassPane), інакше з фону (CSS), — щоб кути збігалися. */
    static CornerRadii radiiOf(Region r) {
        if (r instanceof Parent p) {
            for (Node c : p.getChildrenUnmodifiable()) {
                if (c instanceof GlassPane g && g.getCornerRadius() > 0) return new CornerRadii(g.getCornerRadius());
            }
        }
        Background bg = r.getBackground();
        if (bg != null) {
            for (BackgroundFill f : bg.getFills()) {
                if (f.getRadii() != null && !f.getRadii().equals(CornerRadii.EMPTY)) return f.getRadii();
            }
        }
        if (r.getShape() == null && r.getClip() instanceof javafx.scene.shape.Rectangle clip && clip.getArcWidth() > 0) {
            return new CornerRadii(clip.getArcWidth() / 2);
        }
        return new CornerRadii(18);   // радіус островів у темі iOS
    }

    @Override
    protected void layoutChildren() {
        if (mode == Mode.FULL) full.resizeRelocate(0, 0, getWidth(), getHeight());
    }
}
