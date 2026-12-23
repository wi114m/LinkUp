package edu.linkup.controller.chat;

import static edu.linkup.utils.I18n.tr;

import edu.linkup.utils.Motion;
import java.util.List;
import java.util.function.DoubleConsumer;
import javafx.beans.property.DoubleProperty;
import javafx.beans.value.ChangeListener;
import javafx.collections.MapChangeListener;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.media.MediaPlayer;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.transform.Scale;
import javafx.util.Duration;

/**
 * «Зараз грає»: картка розгортається з міні-плеєра, обкладинка летить із мініатюри у велику. Перемотка, гучність,
 * черга треків цього чату. Esc або клік поза карткою згортає її назад; музика грає далі.
 */
public final class NowPlaying {

    /** Що картка бере в екрана чату. */
    public interface Host {
        MediaPlayer player();
        List<MediaPlayer> tracks();
        String name(MediaPlayer p);
        void play(MediaPlayer p);
        void toggle();
        void skip(int step);
        DoubleProperty volume();
        /** Показати повідомлення з цим треком; false — його немає у відкритому чаті. */
        boolean reveal(MediaPlayer p);
    }

    private static final String PLAY = "M22.5 12A1.48 1.48 0 0 1 21.79 13.27L8.28 21.53A1.5 1.5 0 0 1 6 20.26L6 3.74A1.5 1.5 0 0 1 8.28 2.47L21.79 10.73A1.48 1.48 0 0 1 22.5 12Z";
    private static final String PAUSE = "M20.25 4.5L20.25 19.5A1.5 1.5 0 0 1 18.75 21L15 21A1.5 1.5 0 0 1 13.5 19.5L13.5 4.5A1.5 1.5 0 0 1 15 3L18.75 3A1.5 1.5 0 0 1 20.25 4.5ZM9 3L5.25 3A1.5 1.5 0 0 0 3.75 4.5L3.75 19.5A1.5 1.5 0 0 0 5.25 21L9 21A1.5 1.5 0 0 0 10.5 19.5L10.5 4.5A1.5 1.5 0 0 0 9 3Z";
    private static final String NEXT = "M2.5 6.2v11.6c0 .9 1 1.5 1.8 1L12 13.6v4.2c0 .9 1 1.5 1.8 1l8.6-5.8a1.2 1.2 0 0 0 0-2l-8.6-5.8c-.8-.5-1.8.1-1.8 1v4.2L4.3 5.2c-.8-.5-1.8.1-1.8 1z";
    private static final String PREV = "M21.5 6.2v11.6c0 .9-1 1.5-1.8 1L12 13.6v4.2c0 .9-1 1.5-1.8 1l-8.6-5.8a1.2 1.2 0 0 1 0-2l8.6-5.8c.8-.5 1.8.1 1.8 1v4.2l7.7-5.2c.8-.5 1.8.1 1.8 1z";
    private static final String CHAT = "M4 4h16a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H9l-5 4v-4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2zM4 6v10h2v1.8L8.3 16H20V6z";
    private static final String QUEUE = "M3 5h18v2H3zM3 11h18v2H3zM3 17h11v2H3z";
    private static final String NOTE = "M20 3.2v12.3a3.5 3.5 0 1 1-2-3.1V7.3l-8 1.9v8.8a3.5 3.5 0 1 1-2-3.1V6.4a1 1 0 0 1 .8-1l10-2.4a1 1 0 0 1 1.2.2z";

    private static final double W = 380, SMALL = 56, OPEN_MS = 420, CLOSE_MS = 280;
    private static final String KEY = "now-playing";

    private final StackPane root;
    private final Node capsule;
    private final Node thumb;
    private final Host host;

    private final Pane overlay = new Pane();
    private final Rectangle dim = new Rectangle();
    private final Pane card = new Pane();
    private final Rectangle clip = new Rectangle();
    private final Rectangle base = new Rectangle();
    private final Circle glowA = new Circle(230), glowB = new Circle(200);
    private final Pane column = new Pane();
    private final StackPane art = new StackPane();
    private final Scale artScale = new Scale(1, 1, 0, 0);
    private final Label title = label("np-title"), artist = label("np-artist"), pos = label("np-time"), left = label("np-time");
    private final SVGPath playIcon = icon(PLAY, 1.5);
    private final VBox list = new VBox(2);
    private final ScrollPane listScroll = new ScrollPane(list);
    private final VBox names = new VBox(1, title, artist);
    private final Bar seek = new Bar(), volume = new Bar();
    private final Button queueBtn = button(QUEUE, 0.85, tr("player.queue", "Далі"));

    private final double cardX, cardY, cardH, artSize, artX, artY = 44;
    private MediaPlayer shown;
    private boolean queue, closing;
    private double pausedK = 1, queueK;
    private Motion.Run opening, breathing, switching;

    private final ChangeListener<Duration> onTime = (o, a, b) -> showTime();
    private final ChangeListener<MediaPlayer.Status> onStatus = (o, a, b) -> showStatus(true);
    private final MapChangeListener<String, Object> onMeta = c -> showMeta();

    /** Згорнута картка вже відкрита — нічого не робить. */
    public static void open(StackPane root, Node capsule, Node thumb, Host host) {
        if (host.player() == null || root.getProperties().containsKey(KEY)) return;
        new NowPlaying(root, capsule, thumb, host).show();
    }

    /** Трек змінився або плеєр закрито. */
    public static void refresh(StackPane root) {
        if (root != null && root.getProperties().get(KEY) instanceof NowPlaying np) np.bind(np.host.player());
    }

    private NowPlaying(StackPane root, Node capsule, Node thumb, Host host) {
        this.root = root;
        this.capsule = capsule;
        this.thumb = thumb;
        this.host = host;
        double h = root.getHeight(), w = root.getWidth();
        cardH = Math.min(640, h - 72);
        artSize = Math.max(120, Math.min(W - 72, cardH - 44 - 306));
        artX = (W - artSize) / 2;
        Bounds c = root.sceneToLocal(capsule.localToScene(capsule.getLayoutBounds()));
        cardX = Math.max(12, Math.min(w - W - 12, c.getCenterX() - W / 2));
        cardY = Math.max(48, (h - cardH) / 2 + 12);
        build();
    }

    // ───────────── побудова ─────────────

    private void build() {
        overlay.setManaged(false);
        overlay.resize(root.getWidth(), root.getHeight());
        overlay.getStyleClass().add("np-overlay");
        dim.widthProperty().bind(overlay.widthProperty());
        dim.heightProperty().bind(overlay.heightProperty());
        dim.setOnMouseClicked(e -> close());

        // із запасом: на початку картка ширша за себе саму — вона ще міні-плеєр
        base.setX(-600);
        base.setY(-600);
        base.setWidth(W + 1200);
        base.setHeight(cardH + 1200);
        glowA.setCenterX(40);
        glowA.setCenterY(90);
        glowB.setCenterX(W - 20);
        glowB.setCenterY(cardH - 120);
        card.setManaged(false);
        card.resizeRelocate(cardX, cardY, W, cardH);
        card.setClip(clip);
        card.setFocusTraversable(true);

        names.setPrefWidth(W - 72);
        names.setMaxWidth(W - 72);
        double y = artY + artSize + 20;
        names.relocate(36, y);

        seek.setPrefWidth(W - 72);
        seek.relocate(36, y + 58);
        seek.setAccessibleText(tr("player.position", "Позиція в треку"));
        seek.onDrag = f -> { MediaPlayer p = shown; if (p != null) showTimes(f * total(p), total(p)); };
        seek.onDone = f -> { MediaPlayer p = shown; if (p != null && total(p) > 0) p.seek(Duration.millis(f * total(p))); };
        pos.relocate(36, y + 80);
        left.setPrefWidth(80);
        left.setAlignment(Pos.CENTER_RIGHT);
        left.relocate(W - 36 - 80, y + 80);

        Button prev = button(PREV, 1.25, tr("player.prev", "Попередній трек")), next = button(NEXT, 1.25, tr("player.next", "Наступний трек"));
        Button play = button(PLAY, 1, tr("player.play_pause", "Грати або пауза"));
        play.setGraphic(playIcon);
        play.getStyleClass().add("np-play");
        prev.setOnAction(e -> host.skip(-1));
        next.setOnAction(e -> host.skip(1));
        play.setOnAction(e -> host.toggle());
        HBox controls = new HBox(26, prev, play, next);
        controls.setAlignment(Pos.CENTER);
        controls.setPrefSize(W, 64);
        controls.relocate(0, y + 104);

        volume.setPrefWidth(W - 72);
        volume.setAccessibleText(tr("player.volume", "Гучність"));
        volume.relocate(36, y + 186);
        volume.set(host.volume().get());
        volume.onDrag = f -> host.volume().set(f);
        volume.onDone = f -> host.volume().set(f);

        Button toChat = button(CHAT, 0.85, tr("player.in_chat", "Показати в чаті"));
        toChat.setOnAction(e -> { MediaPlayer p = shown; if (host.reveal(p)) close(); });
        queueBtn.setOnAction(e -> setQueue(!queue));
        toChat.relocate(28, y + 216);
        queueBtn.relocate(W - 28 - 40, y + 216);

        listScroll.setFitToWidth(true);
        listScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        listScroll.getStyleClass().addAll("chat-scroll", "np-list");
        listScroll.resize(W - 40, artSize - 6);
        listScroll.setPrefSize(W - 40, y + 40 - 44 - SMALL - 16);
        listScroll.relocate(20, 44 + SMALL + 16);
        listScroll.setOpacity(0);
        listScroll.setVisible(false);

        column.getChildren().addAll(names, seek, pos, left, controls, volume, toChat, queueBtn, listScroll);
        art.setManaged(false);
        art.setMouseTransparent(true);
        art.resize(artSize, artSize);
        art.getTransforms().add(artScale);
        card.getChildren().addAll(base, glowA, glowB, column, art);
        overlay.getChildren().addAll(dim, card);
        overlay.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) { if (queue) setQueue(false); else close(); e.consume(); }
            else if (e.getCode() == KeyCode.SPACE) { host.toggle(); e.consume(); }
        });
    }

    private void show() {
        root.getProperties().put(KEY, this);
        root.getChildren().add(overlay);
        overlay.applyCss();
        root.widthProperty().addListener(onResize);
        root.heightProperty().addListener(onResize);
        bind(host.player());
        pausedK = playing() ? 1 : 0.8;
        thumb.setOpacity(0);
        card.requestFocus();
        opening = Motion.run(OPEN_MS, ms -> frame(Motion.SHEET.interpolate(0.0, 1.0, ms / OPEN_MS)), this::alive, () -> { opening = null; frame(1); });
    }

    private final ChangeListener<Number> onResize = (o, a, b) -> remove();

    private boolean alive() { return overlay.getScene() != null; }

    // ───────────── рух ─────────────

    private double openK;

    /** k = 0 — міні-плеєр, 1 — картка. */
    private void frame(double k) {
        openK = k;
        Bounds c = card.sceneToLocal(capsule.localToScene(capsule.getLayoutBounds()));
        clip.setX(SendMorph.lerp(c.getMinX(), 0, k));
        clip.setY(SendMorph.lerp(c.getMinY(), 0, k));
        clip.setWidth(SendMorph.lerp(c.getWidth(), W, k));
        clip.setHeight(SendMorph.lerp(c.getHeight(), cardH, k));
        clip.setArcWidth(SendMorph.lerp(40, 44, k));
        clip.setArcHeight(clip.getArcWidth());
        dim.setFill(Color.gray(0, 0.42 * k));
        card.setOpacity(SendMorph.clamp(k * 4));
        column.setOpacity(SendMorph.clamp((k - 0.35) / 0.5));
        column.setTranslateY(36 * (1 - k));
        placeArt();
    }

    private void placeArt() {
        Bounds t = card.sceneToLocal(thumb.localToScene(thumb.getLayoutBounds()));
        double big = artSize * SendMorph.lerp(pausedK, 1, queueK);
        double x1 = SendMorph.lerp(artX + (artSize - big) / 2, 28, queueK), y1 = SendMorph.lerp(artY + (artSize - big) / 2, 40, queueK);
        double s1 = SendMorph.lerp(big, SMALL, queueK);
        double s = SendMorph.lerp(t.getWidth(), s1, openK) / artSize;
        artScale.setX(s);
        artScale.setY(s);
        art.relocate(SendMorph.lerp(t.getMinX(), x1, openK), SendMorph.lerp(t.getMinY(), y1, openK));
    }

    private void close() {
        if (closing) return;
        closing = true;
        if (opening != null) opening.finish();
        if (breathing != null) breathing.finish();
        if (switching != null) switching.finish();
        overlay.setMouseTransparent(true);
        if (!capsule.isVisible()) { remove(); return; }
        Motion.run(CLOSE_MS, ms -> frame(1 - Motion.EASE_IN_OUT.interpolate(0.0, 1.0, ms / CLOSE_MS)), this::alive, this::remove);
    }

    private void remove() {
        closing = true;
        root.getProperties().remove(KEY);
        root.widthProperty().removeListener(onResize);
        root.heightProperty().removeListener(onResize);
        unbind();
        thumb.setOpacity(1);
        root.getChildren().remove(overlay);
    }

    private void setQueue(boolean on) {
        if (closing || queue == on) return;
        queue = on;
        if (switching != null) switching.finish();
        if (on) fillQueue();
        listScroll.setVisible(true);
        queueBtn.getStyleClass().remove("np-on");
        if (on) queueBtn.getStyleClass().add("np-on");
        double from = queueK, namesX = 28 + SMALL + 14, y = artY + artSize + 20;
        double total = Motion.T_SLOW.toMillis() + 40;
        switching = Motion.run(total, ms -> {
            double k = Motion.EASE_IN_OUT.interpolate(0.0, 1.0, ms / total);
            queueK = SendMorph.lerp(from, on ? 1 : 0, k);
            placeArt();
            names.relocate(SendMorph.lerp(36, namesX, queueK), SendMorph.lerp(y, 45, queueK));
            names.setMaxWidth(SendMorph.lerp(W - 72, W - 28 - namesX, queueK));
            names.setPrefWidth(names.getMaxWidth());
            listScroll.setOpacity(SendMorph.clamp((queueK - 0.4) / 0.6));
        }, this::alive, () -> { switching = null; listScroll.setVisible(queue); });
    }

    // ───────────── трек ─────────────

    private void bind(MediaPlayer p) {
        if (closing) return;
        if (p == null) { close(); return; }
        if (p == shown) return;
        unbind();
        shown = p;
        p.currentTimeProperty().addListener(onTime);
        p.statusProperty().addListener(onStatus);
        p.getMedia().getMetadata().addListener(onMeta);
        showMeta();
        showTime();
        showStatus(openK == 1);
        if (queue) fillQueue();
    }

    private void unbind() {
        if (shown == null) return;
        shown.currentTimeProperty().removeListener(onTime);
        shown.statusProperty().removeListener(onStatus);
        shown.getMedia().getMetadata().removeListener(onMeta);
        shown = null;
    }

    private void showMeta() {
        if (shown == null) return;
        Object t = shown.getMedia().getMetadata().get("title"), a = shown.getMedia().getMetadata().get("artist");
        title.setText(t instanceof String s && !s.isBlank() ? s : baseName(host.name(shown)));
        artist.setText(a instanceof String s ? s : "");
        artist.setVisible(!artist.getText().isEmpty());
        artist.setManaged(artist.isVisible());
        Image cover = coverOf(shown);
        art.getChildren().setAll(cover(cover, host.name(shown), artSize, 14));
        Color[] c = cover != null ? colors(cover) : colors(host.name(shown));
        base.setFill(c[0].deriveColor(0, 1, 0.42, 1));
        glowA.setFill(glow(c[0], 0.75));
        glowB.setFill(glow(c[1], 0.6));
    }

    private void showTime() {
        if (shown == null || seek.dragging) return;
        double total = total(shown), now = shown.getCurrentTime().toMillis();
        seek.set(total > 0 ? now / total : 0);
        showTimes(now, total);
    }

    private void showTimes(double now, double total) {
        pos.setText(time(now));
        left.setText(total > 0 ? "-" + time(total - now) : "");
    }

    private boolean playing() { return shown != null && shown.getStatus() == MediaPlayer.Status.PLAYING; }

    /** На паузі обкладинка стискається, коли грає — пружно повертається. */
    private void showStatus(boolean animate) {
        boolean on = playing();
        playIcon.setContent(on ? PAUSE : PLAY);
        if (breathing != null) breathing.finish();
        double from = pausedK, to = on ? 1 : 0.8;
        if (closing || from == to) return;
        if (!animate) { pausedK = to; return; }
        breathing = Motion.run(500, ms -> {
            pausedK = SendMorph.lerp(from, to, Motion.spring(ms / 1000, 15, on ? 0.7 : 1));
            placeArt();
        }, this::alive, () -> { breathing = null; pausedK = to; placeArt(); });
    }

    private void fillQueue() {
        list.getChildren().clear();
        for (MediaPlayer p : host.tracks()) {
            Object t = p.getMedia().getMetadata().get("title");
            Label name = label("np-row-name");
            name.setText(t instanceof String s && !s.isBlank() ? s : baseName(host.name(p)));
            name.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(name, Priority.ALWAYS);
            Label len = label("np-time");
            len.setMinWidth(Region.USE_PREF_SIZE);
            len.setText(total(p) > 0 ? time(total(p)) : "");
            HBox row = new HBox(12, cover(coverOf(p), host.name(p), 38, 7), name, len);
            row.setAlignment(Pos.CENTER_LEFT);
            row.setPadding(new Insets(5, 8, 5, 8));
            row.getStyleClass().add("np-row");
            if (p == shown) row.getStyleClass().add("np-row-on");
            row.setOnMouseClicked(e -> { if (p == shown) host.toggle(); else host.play(p); });
            list.getChildren().add(row);
        }
    }

    // ───────────── обкладинка ─────────────

    public static Image coverOf(MediaPlayer p) {
        return p != null && p.getMedia().getMetadata().get("image") instanceof Image i && !i.isError() && i.getWidth() > 0 ? i : null;
    }

    /** Обкладинка з файлу або кольорова плитка з нотою (колір сталий для кожної назви). */
    public static StackPane cover(Image image, String name, double size, double radius) {
        StackPane box = new StackPane();
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        Rectangle r = new Rectangle(size, size);
        r.setArcWidth(radius * 2);
        r.setArcHeight(radius * 2);
        box.setClip(r);
        if (image != null) {
            ImageView v = new ImageView(image);
            double side = Math.min(image.getWidth(), image.getHeight());
            v.setViewport(new javafx.geometry.Rectangle2D((image.getWidth() - side) / 2, (image.getHeight() - side) / 2, side, side));
            v.setFitWidth(size);
            v.setFitHeight(size);
            box.getChildren().add(v);
            return box;
        }
        Color[] c = colors(name);
        Rectangle fill = new Rectangle(size, size, new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE, new Stop(0, c[0]), new Stop(1, c[1])));
        SVGPath note = icon(NOTE, size / 24 * 0.46);
        note.setFill(Color.gray(1, 0.92));
        box.getChildren().addAll(fill, note);
        return box;
    }

    private static Color[] colors(String name) {
        int h = name == null ? 0 : name.hashCode();
        double hue = Math.floorMod((h ^ (h >>> 15)) * 0x9E3779B1, 360);   // схожі назви — різні кольори
        return new Color[]{Color.hsb(hue, 0.58, 0.82), Color.hsb((hue + 48) % 360, 0.62, 0.66)};
    }

    /** Два середні кольори обкладинки: верхньої й нижньої половини. */
    private static Color[] colors(Image i) {
        if (i.getPixelReader() == null) return colors("");
        Color[] out = new Color[2];
        for (int half = 0; half < 2; half++) {
            double r = 0, g = 0, b = 0;
            int n = 0;
            for (int x = 0; x < 10; x++) for (int y = 0; y < 5; y++, n++) {
                Color c = i.getPixelReader().getColor((int) ((x + 0.5) / 10 * i.getWidth()), (int) ((y + 0.5 + half * 5) / 10 * i.getHeight()));
                r += c.getRed();
                g += c.getGreen();
                b += c.getBlue();
            }
            Color avg = Color.color(r / n, g / n, b / n);
            out[half] = Color.hsb(avg.getHue(), Math.min(0.75, avg.getSaturation() * 1.4), Math.max(0.35, Math.min(0.8, avg.getBrightness())));
        }
        return out;
    }

    private static RadialGradient glow(Color c, double a) {
        return new RadialGradient(0, 0, 0.5, 0.5, 0.5, true, CycleMethod.NO_CYCLE,
                new Stop(0, c.deriveColor(0, 1, 1, a)), new Stop(0.5, c.deriveColor(0, 1, 1, a * 0.45)), new Stop(1, c.deriveColor(0, 1, 1, 0)));
    }

    // ───────────── дрібниці ─────────────

    public static String baseName(String name) {
        if (name == null) return "";
        int dot = name.lastIndexOf('.');
        return dot > 0 && name.length() - dot <= 5 ? name.substring(0, dot) : name;
    }

    private static double total(MediaPlayer p) {
        Duration d = p.getTotalDuration();
        return d == null || d.isUnknown() || d.isIndefinite() ? 0 : d.toMillis();
    }

    static String time(double ms) {
        long s = Math.max(0, Math.round(ms / 1000));
        return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
    }

    private static Label label(String css) {
        Label l = new Label();
        l.getStyleClass().add(css);
        return l;
    }

    private static SVGPath icon(String path, double scale) {
        SVGPath p = new SVGPath();
        p.setContent(path);
        p.setScaleX(scale);
        p.setScaleY(scale);
        p.getStyleClass().add("np-icon");
        return p;
    }

    private static Button button(String path, double scale, String name) {
        Button b = new Button();
        b.setGraphic(icon(path, scale));
        b.getStyleClass().add("np-btn");
        b.setFocusTraversable(false);
        b.setAccessibleText(name);
        b.setTooltip(new Tooltip(name));
        return b;
    }

    /** Смужка без бігунка: тонка, під мишею товщає. */
    private static final class Bar extends Region {
        private static final double H = 20;
        private final Region track = new Region(), fill = new Region();
        private double value;
        boolean dragging;
        DoubleConsumer onDrag = v -> { }, onDone = v -> { };

        Bar() {
            getStyleClass().add("np-bar");
            track.getStyleClass().add("np-bar-track");
            fill.getStyleClass().add("np-bar-fill");
            getChildren().addAll(track, fill);
            setPrefHeight(H);
            hoverProperty().addListener((o, a, b) -> requestLayout());
            setOnMousePressed(e -> { dragging = true; move(e.getX()); });
            setOnMouseDragged(e -> move(e.getX()));
            setOnMouseReleased(e -> { dragging = false; onDone.accept(value); requestLayout(); });
        }

        private void move(double x) {
            set(x / getWidth());
            onDrag.accept(value);
        }

        void set(double v) {
            value = SendMorph.clamp(v);
            requestLayout();
        }

        @Override protected void layoutChildren() {
            double h = isHover() || dragging ? 8 : 5, y = (getHeight() - h) / 2;
            track.resizeRelocate(0, y, getWidth(), h);
            fill.resizeRelocate(0, y, getWidth() * value, h);
        }
    }
}
