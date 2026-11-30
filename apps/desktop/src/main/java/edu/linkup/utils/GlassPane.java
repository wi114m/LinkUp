package edu.linkup.utils;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Point2D;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.SnapshotParameters;
import javafx.scene.effect.ColorAdjust;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Background;
import javafx.scene.layout.BackgroundFill;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Transform;

/**
 * Шар "матового скла": розмитий знімок того, що лежить під панеллю + тонування + рамка.
 * Додається першою дитиною панелі (під контентом). Перед показом викликати capture(...).
 *
 * Щоб текст на склі не зливався з фоном:
 *  1. Знімок робиться у половинній роздільності — після розтягування й розмиття
 *     дрібні деталі (чужий текст, різкі краї шпалер) повністю зникають, лишаються плавні плями кольору.
 *  2. «Вібрація» (як у macOS/iOS): трохи більше насиченості, менше контрасту і зсув яскравості
 *     до теми — фон під склом стискається в темний (або світлий) діапазон, де текст читається завжди.
 *  3. Адаптивна «підкладка»: міряємо яскравість і строкатість фону саме під панеллю
 *     і, якщо фон заважає, додаємо рівно стільки затемнення/освітлення, скільки треба.
 *     На спокійному фоні скло лишається прозорим і гарним.
 *
 * Швидкодія: знімається лише ділянка під панеллю (з запасом на розмиття), а розмиття й «вібрація»
 * один раз «запікаються» в готову картинку. Далі скло — звичайне зображення без ефектів,
 * тож на великому екрані воно нічого не перераховує на кожному кадрі.
 */
public class GlassPane extends StackPane {

    private static final double SNAP_SCALE = 0.5;

    private final ImageView image = new ImageView();
    private final GaussianBlur blur = new GaussianBlur(32);
    private final ColorAdjust vibrancy = new ColorAdjust();
    private final Region scrim = new Region();
    private final Region tint = new Region();
    private final Region border = new Region();
    private final Rectangle clip = new Rectangle();

    private final DoubleProperty cornerRadius = new SimpleDoubleProperty(this, "cornerRadius", 26);
    private final BooleanProperty adaptive = new SimpleBooleanProperty(this, "adaptive", true);
    /** Наскільки сильно підлаштовуватися під фон (0 — вимкнено, 1 — норма, більше — агресивніше). */
    private final DoubleProperty readability = new SimpleDoubleProperty(this, "readability", 1.0);

    public GlassPane() {
        getStyleClass().add("glass-pane");
        setMouseTransparent(true);
        setPickOnBounds(false);

        image.setManaged(false);
        image.setMouseTransparent(true);
        image.setSmooth(true);
        vibrancy.setInput(blur);

        scrim.getStyleClass().add("glass-scrim");
        scrim.setMouseTransparent(true);
        scrim.setOpacity(0);
        tint.getStyleClass().add("glass-tint");
        border.getStyleClass().add("glass-border");

        getChildren().addAll(image, scrim, tint, border);

        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        setClip(clip);

        cornerRadius.addListener((o, a, b) -> applyRadius());
        applyRadius();
    }

    private void applyRadius() {
        double r = cornerRadius.get();
        clip.setArcWidth(r * 2);
        clip.setArcHeight(r * 2);
        String s = "-fx-background-radius: " + r + "; -fx-border-radius: " + r + ";";
        tint.setStyle(s);
        border.setStyle(s);
    }

    private static boolean darkTheme() {
        try { return ThemeManager.getInstance().isDarkMode(); } catch (Exception e) { return true; }
    }

    /** Знімає source (зазвичай rootStack) і розміщує розмиту копію точно під цією панеллю. */
    public void capture(Node source) {
        capture(source, null);
    }

    /**
     * @param host вузол, який на час знімка стає прозорим (щоб сама панель не потрапила в скло).
     *             Можна null, якщо панель уже невидима/з opacity 0.
     */
    public void capture(Node source, Node host) {
        if (source == null || source.getScene() == null) return;

        // Знімок рахується в координатах батька source (з власними трансформаціями source —
        // напр. збільшенням розмитих шпалер), тож і позицію панелі беремо в цих координатах
        Node space = source.getParent();
        Point2D p = space != null ? space.sceneToLocal(localToScene(0, 0)) : source.sceneToLocal(localToScene(0, 0));
        double w = getWidth() > 0 ? getWidth() : prefWidth(-1);
        double h = getHeight() > 0 ? getHeight() : prefHeight(w);
        if (p == null || w <= 0 || h <= 0) return;

        // Знімаємо лише ділянку під панеллю із запасом на розмиття (а не все вікно)
        javafx.geometry.Bounds sb = space != null ? source.getBoundsInParent() : source.getBoundsInLocal();
        double m = blur.getRadius() * 1.5 + 4;
        double rx = Math.max(sb.getMinX(), p.getX() - m), ry = Math.max(sb.getMinY(), p.getY() - m);
        double rx2 = Math.min(sb.getMaxX(), p.getX() + w + m), ry2 = Math.min(sb.getMaxY(), p.getY() + h + m);
        double rw = rx2 - rx, rh = ry2 - ry;
        if (rw < 2 || rh < 2) return;

        double prevOpacity = 0;
        if (host != null) { prevOpacity = host.getOpacity(); host.setOpacity(0); }

        SnapshotParameters sp = new SnapshotParameters();
        sp.setFill(Color.TRANSPARENT);
        sp.setTransform(Transform.scale(SNAP_SCALE, SNAP_SCALE));
        sp.setViewport(new javafx.geometry.Rectangle2D(
                rx * SNAP_SCALE, ry * SNAP_SCALE, rw * SNAP_SCALE, rh * SNAP_SCALE));
        WritableImage raw = source.snapshot(sp, null);

        if (host != null) host.setOpacity(prevOpacity);

        boolean dark = darkTheme();
        applyVibrancy(dark);

        // «Запікаємо» розмиття й вібрацію в картинку (радіус — у пікселях знімка)
        ImageView bake = new ImageView(raw);
        GaussianBlur gb = new GaussianBlur(Math.min(63, blur.getRadius() * SNAP_SCALE));
        ColorAdjust ca = new ColorAdjust(vibrancy.getHue(), vibrancy.getSaturation(), vibrancy.getBrightness(), vibrancy.getContrast());
        ca.setInput(gb);
        bake.setEffect(ca);
        SnapshotParameters bp = new SnapshotParameters();
        bp.setFill(Color.TRANSPARENT);
        WritableImage baked = bake.snapshot(bp, null);
        // ефект розмиття розширює межі — зсув картинки відносно знімка
        double bx = bake.getBoundsInLocal().getMinX(), by = bake.getBoundsInLocal().getMinY();

        image.setEffect(null);
        image.setImage(baked);
        image.setFitWidth(baked.getWidth() / SNAP_SCALE);
        image.setFitHeight(baked.getHeight() / SNAP_SCALE);
        image.setLayoutX(rx - p.getX() + bx / SNAP_SCALE);
        image.setLayoutY(ry - p.getY() + by / SNAP_SCALE);

        applyScrimRegion(raw, (p.getX() - rx) * SNAP_SCALE, (p.getY() - ry) * SNAP_SCALE, w, h, dark);
    }

    /** Стискаємо фон у «безпечний» діапазон яскравості, зберігаючи колір. */
    private void applyVibrancy(boolean dark) {
        double k = Math.max(0, Math.min(2, readability.get()));
        vibrancy.setSaturation(0.18);
        vibrancy.setContrast(-0.22 * k);
        vibrancy.setBrightness(dark ? -0.14 * k : 0.16 * k);
    }

    /** Міряємо фон під панеллю і додаємо підкладку лише тоді, коли фон заважає читати. */
    private void applyScrimRegion(WritableImage snap, double sx, double sy, double w, double h, boolean dark) {
        double k = Math.max(0, Math.min(2, readability.get()));
        if (!adaptive.get() || k == 0) { scrim.setOpacity(0); return; }

        double[] st = sample(snap, sx, sy, w * SNAP_SCALE, h * SNAP_SCALE);
        if (st == null) { scrim.setOpacity(0); return; }
        double mean = st[0], dev = st[1];

        double amount;
        if (dark) {
            // Світлий або строкатий фон під темним склом → білий текст губиться
            amount = 1.05 * Math.max(0, mean - 0.22) + 0.9 * dev;
        } else {
            // Темний або строкатий фон під світлим склом → темний текст губиться
            amount = 1.05 * Math.max(0, 0.80 - mean) + 0.9 * dev;
        }
        amount = Math.max(0, Math.min(dark ? 0.55 : 0.62, amount * k));

        Color c = dark ? Color.rgb(8, 10, 22) : Color.rgb(250, 251, 255);
        scrim.setBackground(new Background(new BackgroundFill(c, new CornerRadii(cornerRadius.get()), javafx.geometry.Insets.EMPTY)));
        scrim.setOpacity(amount);
    }

    /**
     * Середня відносна яскравість і розкид (0..1) у прямокутнику знімка.
     * Розкид рахуємо між «клітинками» ~ розміру розмиття, а не між пікселями:
     * дрібний текст під склом однаково розмиється, важливі лише великі світлі/темні плями.
     */
    private static double[] sample(WritableImage img, double x, double y, double w, double h) {
        if (img == null) return null;
        PixelReader r = img.getPixelReader();
        if (r == null) return null;
        int iw = (int) img.getWidth(), ih = (int) img.getHeight();
        int x0 = (int) Math.max(0, Math.floor(x)), y0 = (int) Math.max(0, Math.floor(y));
        int x1 = (int) Math.min(iw, Math.ceil(x + w)), y1 = (int) Math.min(ih, Math.ceil(y + h));
        if (x1 - x0 < 4 || y1 - y0 < 4) return null;

        int cell = 12;   // ≈ 24px екрана при SNAP_SCALE = 0.5
        int cols = Math.max(1, (x1 - x0) / cell), rows = Math.max(1, (y1 - y0) / cell);
        double sum = 0, sum2 = 0;
        int cells = 0;
        for (int cy = 0; cy < rows; cy++) {
            for (int cx = 0; cx < cols; cx++) {
                int sx = x0 + cx * cell, sy = y0 + cy * cell;
                double cs = 0;
                int cn = 0;
                for (int yy = sy; yy < Math.min(y1, sy + cell); yy += 3) {
                    for (int xx = sx; xx < Math.min(x1, sx + cell); xx += 3) {
                        int argb = r.getArgb(xx, yy);
                        if (((argb >>> 24) & 0xff) < 13) continue;
                        double rr = ((argb >> 16) & 0xff) / 255.0, gg = ((argb >> 8) & 0xff) / 255.0, bb = (argb & 0xff) / 255.0;
                        cs += 0.2126 * rr + 0.7152 * gg + 0.0722 * bb;
                        cn++;
                    }
                }
                if (cn == 0) continue;
                double l = cs / cn;
                sum += l;
                sum2 += l * l;
                cells++;
            }
        }
        if (cells == 0) return null;
        double mean = sum / cells;
        double dev = Math.sqrt(Math.max(0, sum2 / cells - mean * mean));
        return new double[]{mean, dev};
    }

    // ----- властивості (доступні з FXML) -----
    public double getCornerRadius() { return cornerRadius.get(); }
    public void setCornerRadius(double v) { cornerRadius.set(v); }
    public DoubleProperty cornerRadiusProperty() { return cornerRadius; }

    public double getBlurRadius() { return blur.getRadius(); }
    public void setBlurRadius(double v) { blur.setRadius(v); }
    public DoubleProperty blurRadiusProperty() { return blur.radiusProperty(); }

    public boolean isAdaptive() { return adaptive.get(); }
    public void setAdaptive(boolean v) { adaptive.set(v); }
    public BooleanProperty adaptiveProperty() { return adaptive; }

    public double getReadability() { return readability.get(); }
    public void setReadability(double v) { readability.set(v); }
    public DoubleProperty readabilityProperty() { return readability; }
}
