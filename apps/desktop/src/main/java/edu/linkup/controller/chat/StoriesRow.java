package edu.linkup.controller.chat;

import edu.linkup.utils.Squircle;
import edu.linkup.utils.Stories;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;

import java.util.ArrayList;
import java.util.List;

import static edu.linkup.utils.I18n.tr;

/** Рядок історій над списком чатів: моя (з плюсом) і людей, з якими є особистий чат. */
public final class StoriesRow {

    public interface Host {
        void avatar(Squircle target, String userId, String name, String avatarUrl);
        String myId();
        String myName();
        String myAvatar();
        void open(List<Stories.Author> authors, int index);
        void add();
    }

    private static final String PLUS = "M21 12A0.75 0.75 0 0 1 20.25 12.75L12.75 12.75L12.75 20.25A0.75 0.75 0 0 1 11.25 20.25L11.25 12.75L3.75 12.75A0.75 0.75 0 0 1 3.75 11.25L11.25 11.25L11.25 3.75A0.75 0.75 0 0 1 12.75 3.75L12.75 11.25L20.25 11.25A0.75 0.75 0 0 1 21 12Z";
    private static final long EVERY_MS = 60_000;

    private final HBox items = new HBox(4);
    private final Host host;
    private List<Stories.Author> authors = List.of();
    private long asked;
    private boolean busy;

    public StoriesRow(StackPane slot, Host host) {
        this.host = host;
        items.getStyleClass().add("stories-row");
        items.setMinHeight(0);
        slot.getChildren().setAll(sideways(items));
        render();
    }

    /** Горизонтальна стрічка, яку крутить звичайне коліщатко миші. */
    static ScrollPane sideways(HBox content) {
        ScrollPane s = new ScrollPane(content);
        s.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        s.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        s.setFitToHeight(true);
        s.setMinWidth(0);
        s.getStyleClass().add("sideways");
        s.addEventFilter(ScrollEvent.SCROLL, e -> {
            double room = content.getWidth() - s.getViewportBounds().getWidth();
            if (room <= 0) return;
            double by = Math.abs(e.getDeltaX()) > Math.abs(e.getDeltaY()) ? e.getDeltaX() : e.getDeltaY();
            s.setHvalue(Math.max(0, Math.min(1, s.getHvalue() - by * 1.4 / room)));
            e.consume();
        });
        return s;
    }

    public void applyTexts() { render(); }

    /** Свіжа стрічка з сервера; без force — не частіше ніж раз на хвилину. */
    public void refresh(boolean force) {
        long now = System.nanoTime() / 1_000_000;
        if (busy || !force && asked != 0 && now - asked < EVERY_MS) return;
        busy = true;
        asked = now;
        Thread t = new Thread(() -> {
            List<Stories.Author> fresh = null;
            try { fresh = Stories.feed(); }
            catch (Exception e) { System.err.println("[stories] " + e.getMessage()); }
            List<Stories.Author> got = fresh;
            Platform.runLater(() -> {
                busy = false;
                if (got != null) show(got);   // без мережі лишаємо показане
            });
        }, "stories");
        t.setDaemon(true);
        t.start();
    }

    public void show(List<Stories.Author> list) {
        List<Stories.Author> sorted = new ArrayList<>(list);
        // Свої спершу, далі з новими історіями, далі переглянуті; порядок сервера всередині груп
        sorted.sort(java.util.Comparator.comparingInt(a -> a.me() ? 0 : a.allSeen() ? 2 : 1));
        authors = sorted;
        render();
    }

    /** Після перегляду: кільця стають сірими. */
    public void repaint() { render(); }

    private void render() {
        List<Node> out = new ArrayList<>();
        Stories.Author mine = authors.stream().filter(Stories.Author::me).findFirst().orElse(null);
        VBox me = item(host.myId(), tr("story.mine", "Моя історія"), host.myName(), host.myAvatar(), mine == null ? null : mine.allSeen());
        StackPane avatar = (StackPane) me.getChildren().get(0);
        SVGPath plus = new SVGPath();
        plus.setContent(PLUS);
        plus.getStyleClass().add("story-plus-icon");
        plus.setScaleX(0.5);
        plus.setScaleY(0.5);
        StackPane add = new StackPane(plus);
        add.getStyleClass().add("story-plus");
        add.setAccessibleText(tr("story.add", "Додати історію"));
        add.setOnMouseClicked(e -> { e.consume(); host.add(); });
        StackPane.setAlignment(add, Pos.BOTTOM_RIGHT);
        avatar.getChildren().add(add);
        me.setOnMouseClicked(e -> { if (mine == null) host.add(); else host.open(authors, authors.indexOf(mine)); });
        out.add(me);
        for (int i = 0; i < authors.size(); i++) {
            Stories.Author a = authors.get(i);
            if (a.me()) continue;
            int index = i;
            VBox one = item(a.userId(), a.name().split(" ")[0], a.name(), a.avatarUrl(), a.allSeen());
            one.setOnMouseClicked(e -> host.open(authors, index));
            out.add(one);
        }
        items.getChildren().setAll(out);
    }

    /** @param seen null — історій немає, кільця теж */
    private VBox item(String userId, String title, String fullName, String avatarUrl, Boolean seen) {
        Squircle face = new Squircle(23);
        host.avatar(face, userId, fullName, avatarUrl);
        StackPane box = new StackPane(face);
        box.getStyleClass().add("story-ring");
        if (seen != null) box.getStyleClass().add(seen ? "story-ring-seen" : "story-ring-new");
        Label name = new Label(title);
        name.getStyleClass().add("story-name");
        name.setTextOverrun(OverrunStyle.ELLIPSIS);
        name.setMaxWidth(64);
        name.setAlignment(Pos.CENTER);
        VBox v = new VBox(4, box, name);
        v.setAlignment(Pos.TOP_CENTER);
        v.getStyleClass().add("story-item");
        v.setAccessibleText(title);
        return v;
    }
}
