package edu.linkup.controller.chat;

import edu.linkup.utils.MediaPlaceholder;
import edu.linkup.utils.Motion;
import edu.linkup.utils.Squircle;
import edu.linkup.utils.Stories;
import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaView;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.util.Duration;

import java.time.OffsetDateTime;
import java.util.List;

import static edu.linkup.utils.I18n.f;
import static edu.linkup.utils.I18n.tr;

/**
 * Перегляд історій поверх вікна. Клік по правій частині або → — далі, по лівій або ← — назад,
 * пробіл — пауза, Esc або клік поза карткою — закрити.
 */
public final class StoryViewer {

    public interface Host extends Sheets.Host {
        void avatar(Squircle target, String userId, String name, String avatarUrl);
        /** Переглянуто, видалено або закрито: рядок історій треба оновити. */
        void changed(boolean reload);
    }

    /** Заголовок вікна лежить поверх вмісту. */
    private static final double TITLE_BAR = 36;
    private static final Duration PHOTO = Duration.seconds(5);
    private static final String X = "M19.28 18.22A0.75 0.75 0 0 1 18.22 19.28L12 13.06L5.78 19.28A0.75 0.75 0 0 1 4.72 18.22L10.94 12L4.72 5.78A0.75 0.75 0 0 1 5.78 4.72L12 10.94L18.22 4.72A0.75 0.75 0 0 1 19.28 5.78L13.06 12Z";

    private final StackPane root;
    private final Host host;
    private final List<Stories.Author> authors;
    private final StackPane overlay = new StackPane(), card = new StackPane(), media = new StackPane();
    private final HBox bars = new HBox(4), actions = new HBox(8);
    private final Squircle avatar = new Squircle(17);
    private final Label name = new Label(), time = new Label(), caption = new Label();
    private final DoubleProperty progress = new SimpleDoubleProperty();
    private int author, index;
    private Timeline timer;
    private MediaPlayer player;
    private boolean paused, closed;
    /** Номер показу: запізнілі відповіді від попередньої історії ігноруємо. */
    private int turn;

    private StoryViewer(StackPane root, List<Stories.Author> authors, int start, Host host) {
        this.root = root;
        this.authors = authors;
        this.host = host;
        this.author = start;
        this.index = authors.get(start).firstUnseen();
        build();
    }

    public static void open(StackPane root, List<Stories.Author> authors, int start, Host host) {
        if (start < 0 || start >= authors.size()) return;
        StoryViewer v = new StoryViewer(root, authors, start, host);
        root.getChildren().add(v.overlay);
        v.overlay.setOpacity(0);
        FadeTransition in = new FadeTransition(Motion.T_FAST, v.overlay);
        in.setToValue(1);
        in.play();
        v.show();
        Platform.runLater(v.overlay::requestFocus);
    }

    private void build() {
        overlay.getStyleClass().add("story-overlay");
        overlay.setPadding(new javafx.geometry.Insets(TITLE_BAR, 0, 0, 0));
        card.getStyleClass().add("story-card");
        // Картка 9:16, вписана у вікно
        card.maxHeightProperty().bind(javafx.beans.binding.Bindings.min(overlay.heightProperty().subtract(TITLE_BAR + 32),
                overlay.widthProperty().subtract(48).multiply(16 / 9.0)));
        card.maxWidthProperty().bind(card.maxHeightProperty().multiply(9 / 16.0));
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(card.widthProperty());
        clip.heightProperty().bind(card.heightProperty());
        clip.setArcWidth(32);
        clip.setArcHeight(32);
        card.setClip(clip);

        name.getStyleClass().add("story-author");
        time.getStyleClass().add("story-time");
        VBox who = new VBox(0, name, time);
        who.setAlignment(Pos.CENTER_LEFT);
        who.setMinWidth(0);
        HBox.setHgrow(who, Priority.ALWAYS);
        SVGPath x = new SVGPath();
        x.setContent(X);
        x.getStyleClass().add("story-icon");
        x.setScaleX(0.8);
        x.setScaleY(0.8);
        Button close = new Button();
        close.setGraphic(x);
        close.getStyleClass().add("story-close");
        close.setAccessibleText(tr("common.close", "Закрити"));
        close.setFocusTraversable(false);
        close.setOnAction(e -> close());
        HBox head = new HBox(9, avatar, who, close);
        head.setAlignment(Pos.CENTER_LEFT);
        VBox top = new VBox(10, bars, head);
        top.getStyleClass().add("story-top");
        top.setMaxHeight(Region.USE_PREF_SIZE);
        top.setPickOnBounds(false);
        StackPane.setAlignment(top, Pos.TOP_CENTER);

        caption.getStyleClass().add("story-caption");
        caption.setWrapText(true);
        actions.setAlignment(Pos.CENTER);
        VBox bottom = new VBox(10, caption, actions);
        bottom.setAlignment(Pos.BOTTOM_CENTER);
        bottom.getStyleClass().add("story-bottom");
        bottom.setMaxHeight(Region.USE_PREF_SIZE);
        bottom.setPickOnBounds(false);
        StackPane.setAlignment(bottom, Pos.BOTTOM_CENTER);

        media.setMinSize(0, 0);
        media.setOnMouseClicked(e -> { if (e.getX() < media.getWidth() * 0.33) step(-1); else step(1); });
        card.getChildren().addAll(media, top, bottom);
        overlay.getChildren().add(card);
        overlay.setFocusTraversable(true);
        overlay.setOnMouseClicked(e -> { if (e.getTarget() == overlay) close(); });
        overlay.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) close();
            else if (e.getCode() == KeyCode.RIGHT) step(1);
            else if (e.getCode() == KeyCode.LEFT) step(-1);
            else if (e.getCode() == KeyCode.SPACE) pause(!paused);
            else return;
            e.consume();
        });
    }

    private Stories.Story story() { return authors.get(author).stories().get(index); }

    private void show() {
        stop();
        int mine = ++turn;
        paused = false;
        progress.set(0);
        Stories.Author a = authors.get(author);
        Stories.Story s = story();
        host.avatar(avatar, a.userId(), a.name(), a.avatarUrl());
        name.setText(a.me() ? tr("story.mine", "Моя історія") : a.name());
        time.setText(Stories.ago(s.createdAt, OffsetDateTime.now()));
        caption.setText(s.caption == null ? "" : s.caption);
        caption.setVisible(s.caption != null);
        caption.setManaged(s.caption != null);
        drawBars(a);
        drawActions(a, s);
        if (!s.seen) {
            s.seen = true;
            if (!a.me()) background(() -> Stories.view(s.id));
        }

        ProgressIndicator wait = new ProgressIndicator();
        wait.setMaxSize(34, 34);
        media.getChildren().setAll(wait);
        if (s.video) showVideo(s, mine); else showPhoto(s, mine);
    }

    private void showPhoto(Stories.Story s, int mine) {
        Image img = new Image(s.mediaUrl, 1080, 1920, true, true, true);
        Runnable ready = () -> {
            if (mine != turn || closed) return;
            if (img.isError()) { broken(mine); return; }
            ImageView v = new ImageView(img);
            v.setPreserveRatio(true);
            v.fitWidthProperty().bind(card.widthProperty());
            v.fitHeightProperty().bind(card.heightProperty());
            media.getChildren().setAll(v);
            run(PHOTO);
        };
        if (img.getProgress() >= 1 || img.isError()) { ready.run(); return; }
        img.progressProperty().addListener((o, a, b) -> { if (b.doubleValue() >= 1) Platform.runLater(ready); });
        img.errorProperty().addListener((o, a, b) -> { if (b) Platform.runLater(ready); });
    }

    private void showVideo(Stories.Story s, int mine) {
        try {
            MediaPlayer p = new MediaPlayer(new Media(s.mediaUrl));
            player = p;
            MediaView v = new MediaView(p);
            v.setPreserveRatio(true);
            v.fitWidthProperty().bind(card.widthProperty());
            v.fitHeightProperty().bind(card.heightProperty());
            p.setOnReady(() -> {
                if (mine != turn || closed) return;
                media.getChildren().setAll(v);
                p.play();
                if (paused) p.pause();
            });
            p.currentTimeProperty().addListener((o, a, b) -> {
                Duration all = p.getTotalDuration();
                if (mine == turn && all != null && all.toMillis() > 0) progress.set(b.toMillis() / all.toMillis());
            });
            p.setOnEndOfMedia(() -> { if (mine == turn) step(1); });
            p.setOnError(() -> { if (mine == turn && !closed) broken(mine); });
        } catch (Exception e) {
            broken(mine);
        }
    }

    private void broken(int mine) {
        if (mine != turn) return;
        media.getChildren().setAll(MediaPlaceholder.create(240, 180, tr("story.broken", "Не вдалося завантажити")));
        run(PHOTO);
    }

    private void run(Duration d) {
        timer = new Timeline(new KeyFrame(Duration.ZERO, new KeyValue(progress, 0)), new KeyFrame(d, new KeyValue(progress, 1)));
        timer.setOnFinished(e -> step(1));
        timer.play();
        if (paused) timer.pause();
    }

    private void pause(boolean on) {
        if (closed) return;
        paused = on;
        if (timer != null) { if (on) timer.pause(); else if (timer.getStatus() == Animation.Status.PAUSED) timer.play(); }
        if (player != null) { if (on) player.pause(); else player.play(); }
    }

    private void stop() {
        if (timer != null) timer.stop();
        timer = null;
        if (player != null) player.dispose();
        player = null;
    }

    private void step(int by) {
        if (closed) return;
        int next = index + by;
        if (next >= 0 && next < authors.get(author).stories().size()) {
            index = next;
        } else if (author + by >= 0 && author + by < authors.size()) {
            author += by;
            index = by > 0 ? authors.get(author).firstUnseen() : authors.get(author).stories().size() - 1;
        } else if (by > 0) {
            close();
            return;
        }
        show();
    }

    private void drawBars(Stories.Author a) {
        bars.getChildren().clear();
        for (int i = 0; i < a.stories().size(); i++) {
            Region fill = new Region();
            fill.getStyleClass().add("story-bar-fill");
            fill.setMaxWidth(Region.USE_PREF_SIZE);
            StackPane bar = new StackPane(fill);
            bar.setAlignment(Pos.CENTER_LEFT);
            bar.getStyleClass().add("story-bar");
            bar.setMinWidth(0);
            HBox.setHgrow(bar, Priority.ALWAYS);
            if (i < index) fill.prefWidthProperty().bind(bar.widthProperty());
            else if (i == index) fill.prefWidthProperty().bind(bar.widthProperty().multiply(progress));
            else fill.setPrefWidth(0);
            bars.getChildren().add(bar);
        }
    }

    private void drawActions(Stories.Author a, Stories.Story s) {
        actions.getChildren().clear();
        if (a.me()) {
            action(s.views > 0 ? f("story.views", "Переглянули: {0}", s.views) : tr("story.no_views", "Ще ніхто не переглянув"),
                    () -> showViewers(s));
            action(tr("chatmenu.delete_btn", "Видалити"), () -> confirmDelete(s));
        } else {
            action(tr("context.report", "Поскаржитися"), () -> { close(); ReportSheet.story(host, s.id); });
        }
    }

    private void action(String text, Runnable run) {
        Button b = new Button(text);
        b.getStyleClass().add("story-action");
        b.setFocusTraversable(false);
        b.setOnAction(e -> run.run());
        actions.getChildren().add(b);
    }

    private void showViewers(Stories.Story s) {
        if (s.views == 0) return;
        close();
        VBox body = Sheets.body(tr("story.viewers", "Переглянули")), list = new VBox(8);
        list.getChildren().add(Sheets.note("…"));
        Button ok = Sheets.button(tr("common.close", "Закрити"), "lu-dialog-ghost");
        body.getChildren().addAll(Sheets.scroll(list, 320), ok);
        Runnable closeSheet = host.sheet(body, 340);
        ok.setOnAction(e -> closeSheet.run());
        background(() -> {
            List<Stories.Viewer> got = null;
            try { got = Stories.viewers(s.id); } catch (Exception ignored) { }
            List<Stories.Viewer> all = got;
            Platform.runLater(() -> {
                list.getChildren().clear();
                if (all == null) list.getChildren().add(Sheets.note(tr("create_group.err_generic", "Не вдалося. Спробуйте ще раз.")));
                else for (Stories.Viewer v : all) list.getChildren().add(Sheets.label(v.name() == null ? "LinkUp" : v.name(), "sheet-strong"));
            });
        });
    }

    private void confirmDelete(Stories.Story s) {
        close();
        Sheets.confirm(host, tr("story.delete", "Видалити історію?"), tr("story.delete_text", "Її більше ніхто не побачить."),
                tr("chatmenu.delete_btn", "Видалити"), () -> background(() -> {
                    boolean ok = Stories.delete(s.id);
                    Platform.runLater(() -> {
                        if (ok) host.changed(true);
                        else host.toast(tr("create_group.err_generic", "Не вдалося. Спробуйте ще раз."));
                    });
                }));
    }

    private void close() {
        if (closed) return;
        closed = true;
        stop();
        FadeTransition out = new FadeTransition(Motion.T_FAST, overlay);
        out.setToValue(0);
        out.setOnFinished(e -> root.getChildren().remove(overlay));
        out.play();
        host.changed(false);
    }

    private static void background(Runnable r) {
        Thread t = new Thread(r, "story");
        t.setDaemon(true);
        t.start();
    }
}
