package edu.linkup.controller.chat;

import edu.linkup.model.Message;
import edu.linkup.utils.I18n;
import edu.linkup.utils.Motion;
import edu.linkup.utils.Poll;
import edu.linkup.utils.Polls;
import edu.linkup.utils.ServiceContent;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static edu.linkup.utils.I18n.tr;

/**
 * Опитування в бульбашці. До голосу — кружечки (або квадратики, якщо відповідей кілька),
 * після — відсотки зі смужками. Клік по результатах відкритого опитування показує, хто за що.
 */
final class PollCard extends VBox implements Polls.View {

    private static final PseudoClass CHOSEN = PseudoClass.getPseudoClass("chosen");
    private static final String CHECK = "M21.53 7.28L9.53 19.28A0.75 0.75 0 0 1 8.47 19.28L3.22 14.03A0.75 0.75 0 0 1 4.28 12.97L9 17.69L20.47 6.22A0.75 0.75 0 0 1 21.53 7.28Z";

    private final ServiceContent.Poll poll;
    private final Sheets.Host sheets;
    private final Label kind = Sheets.label("", "svc-kind"), foot = Sheets.label("", "svc-hint");
    private final Button send = new Button();
    private final List<Row> rows = new ArrayList<>();
    /** Вибране, але ще не надіслане (кілька відповідей). */
    private final Set<Integer> draft = new TreeSet<>();
    private String id;
    private boolean drawn;

    PollCard(ServiceContent.Poll poll, Message m, double maxWidth, Sheets.Host sheets) {
        this.poll = poll;
        this.sheets = sheets;
        double w = Math.min(300, maxWidth);
        setSpacing(4);
        setMinWidth(Math.min(240, w));
        setPrefWidth(w);
        setMaxWidth(w);
        getStyleClass().add("poll-card");
        send.setText(tr("poll.vote", "Проголосувати"));
        send.getStyleClass().add("poll-send");
        send.setMaxWidth(Double.MAX_VALUE);
        send.setOnAction(e -> { if (!draft.isEmpty()) vote(new TreeSet<>(draft)); });
        getChildren().addAll(Sheets.label(poll.question(), "svc-title"), kind);
        for (int i = 0; i < poll.options().size(); i++) {
            Row r = new Row(i);
            rows.add(r);
            getChildren().add(r);
        }
        getChildren().addAll(send, foot);
        if (m != null) attach(m.getId());
        // Щойно надіслане повідомлення отримує id пізніше, ніж рядок у чаті
        setOnMouseEntered(e -> { if (id == null) attach(rowId()); });
        draw();
    }

    private void attach(String messageId) {
        if (messageId == null || sheets == null) return;
        id = messageId;
        Polls.watch(this, id, poll.options().size());
        draw();
    }

    private String rowId() {
        for (Node n = this; n != null; n = n.getParent())
            if (n.getUserData() instanceof Message m) return m.getId();
        return null;
    }

    @Override public void pollChanged() { draw(); }

    private void draw() {
        Poll.Result known = id == null ? null : Polls.get(id);
        Poll.Result r = known != null ? known : Poll.Result.empty(poll.options().size());
        boolean show = r.voted() || r.closed();
        if (show) draft.clear();
        kind.setText(r.closed() ? tr("poll.closed", "Опитування завершено")
                : (poll.anonymous() ? tr("svc.poll_anon", "Анонімне опитування") : tr("svc.poll_open", "Відкрите опитування"))
                + (poll.multi() ? " · " + tr("svc.poll_multi", "кілька відповідей") : ""));
        int[] pct = r.percents(poll.multi());
        for (Row row : rows) row.set(pct[row.index], r.mine().contains(row.index), draft.contains(row.index), show);
        boolean pick = poll.multi() && !show;
        send.setVisible(pick);
        send.setManaged(pick);
        send.setDisable(draft.isEmpty() || id == null);
        foot.setText(id != null && known == null ? " " : r.voters() > 0
                ? I18n.f("poll.voters", "Проголосували: {0}", r.voters()) : tr("poll.no_votes", "Голосів ще немає"));
        drawn = true;
    }

    private void clicked(int i) {
        if (id == null) attach(rowId());
        if (id == null) return;
        Poll.Result r = Polls.get(id);
        if (r != null && (r.voted() || r.closed())) { showVotes(r); return; }
        if (poll.multi()) {
            if (!draft.remove(i)) draft.add(i);
            draw();
        } else vote(Set.of(i));
    }

    private void vote(Set<Integer> pick) {
        Polls.vote(id, poll.options().size(), pick, err -> { if (err != null) sheets.toast(errorText(err)); });
    }

    static String errorText(String err) {
        return switch (err) {
            case Polls.ERR_OFF -> tr("poll.err_off", "Опитування ще не працюють на сервері");
            case Polls.ERR_CLOSED -> tr("poll.closed", "Опитування завершено");
            case Polls.ERR_NET -> tr("poll.err_net", "Немає з'єднання");
            default -> tr("create_group.err_generic", "Не вдалося. Спробуйте ще раз.");
        };
    }

    /** Хто за що проголосував (лише у відкритих). */
    private void showVotes(Poll.Result r) {
        if (poll.anonymous() || r.who() == null || r.voters() == 0) return;
        VBox body = Sheets.body(poll.question()), list = new VBox(10);
        for (int i = 0; i < poll.options().size() && i < r.who().size(); i++) {
            int count = r.counts().get(i);
            if (count == 0) continue;
            List<String> names = r.who().get(i);
            list.getChildren().add(new VBox(2, Sheets.label(poll.options().get(i) + " — " + count, "sheet-strong"),
                    Sheets.note(String.join(", ", names) + (count > names.size() ? " +" + (count - names.size()) : ""))));
        }
        Button ok = Sheets.button(tr("common.close", "Закрити"), "lu-dialog-ghost");
        body.getChildren().addAll(Sheets.scroll(list, 320), ok);
        Runnable close = sheets.sheet(body, 360);
        ok.setOnAction(e -> close.run());
    }

    private final class Row extends HBox {
        final int index;
        private final Label percent = new Label();
        private final StackPane mark = new StackPane();
        private final SVGPath tick = new SVGPath();
        private final Label text;
        private final Region fill = new Region();
        private final StackPane bar = new StackPane(fill);
        private final DoubleProperty value = new SimpleDoubleProperty();
        private Timeline anim;

        Row(int index) {
            super(10);
            this.index = index;
            getStyleClass().add("poll-row");
            setAlignment(Pos.CENTER_LEFT);
            tick.setContent(CHECK);
            tick.getStyleClass().add("poll-tick");
            tick.setScaleX(0.5);
            tick.setScaleY(0.5);
            mark.getChildren().add(tick);
            mark.getStyleClass().addAll("poll-mark", poll.multi() ? "poll-mark-multi" : "poll-mark-one");
            percent.getStyleClass().add("poll-percent");
            StackPane left = new StackPane(mark, percent);
            left.setAlignment(Pos.CENTER_LEFT);
            left.setMinWidth(38);
            left.setMaxWidth(38);
            text = Sheets.label(poll.options().get(index), "poll-text");
            fill.getStyleClass().add("poll-bar-fill");
            fill.setMaxWidth(Region.USE_PREF_SIZE);
            fill.prefWidthProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(
                    () -> Math.max(5, bar.getWidth() * value.get()), bar.widthProperty(), value));
            bar.getStyleClass().add("poll-bar");
            bar.setAlignment(Pos.CENTER_LEFT);
            VBox col = new VBox(4, text, bar);
            HBox.setHgrow(col, Priority.ALWAYS);
            getChildren().addAll(left, col);
            setOnMouseClicked(e -> { if (e.getButton() == MouseButton.PRIMARY && e.isStillSincePress()) { e.consume(); clicked(index); } });
        }

        void set(int pct, boolean mine, boolean drafted, boolean show) {
            percent.setText(pct + "%");
            percent.setVisible(show);
            mark.setVisible(!show);
            tick.setVisible(drafted);
            mark.pseudoClassStateChanged(CHOSEN, drafted);
            text.setText(poll.options().get(index) + (mine ? "  ✓" : ""));
            text.pseudoClassStateChanged(CHOSEN, mine);
            fill.pseudoClassStateChanged(CHOSEN, mine);
            boolean appeared = show && !bar.isVisible();
            bar.setVisible(show);
            double to = show ? pct / 100.0 : 0;
            if (anim != null) anim.stop();
            if (drawn && show && !Motion.reduced() && (appeared || Math.abs(value.get() - to) > 0.001)) {
                anim = new Timeline(new KeyFrame(Motion.T_MEDIUM, new KeyValue(value, to, Motion.EASE_OUT)));
                anim.play();
            } else value.set(to);
        }
    }
}
