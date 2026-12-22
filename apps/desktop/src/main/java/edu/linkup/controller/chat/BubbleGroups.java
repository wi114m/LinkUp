package edu.linkup.controller.chat;

import edu.linkup.model.Message;
import edu.linkup.utils.I18n;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Predicate;

/**
 * Пачки повідомлень одного автора: малі кути між сусідами, ім'я в першого, аватар в останнього,
 * дата над першим повідомленням дня. Правила ті самі, що в Android (MessageAdapter.sameGroup).
 */
final class BubbleGroups {

    private static final int GAP_MIN = 5;
    private static final double DATE_SPACE = 40;

    private BubbleGroups() {}

    /** Дані рядка; повідомлення ще без відповіді сервера — моє й сьогоднішнє. */
    private record Item(HBox row, String author, LocalDateTime at) {
        LocalDate day() { return at != null ? at.toLocalDate() : LocalDate.now(); }
    }

    static void apply(List<Node> nodes, Predicate<Message> fromMe) {
        Item prev = null;
        boolean firstInPrev = true;
        for (Node n : nodes) {
            if (!n.isManaged()) continue;   // схований рядок альбому
            Item cur = item(n, fromMe);
            boolean joined = joined(prev, cur);
            if (prev != null) shape(prev, firstInPrev, !joined);
            if (cur != null) {
                boolean newDay = prev == null ? !hasRowBefore(nodes, n) : !prev.day().equals(cur.day());
                date(cur, newDay);
                double top = newDay ? DATE_SPACE : joined ? 0 : 8;
                Insets old = cur.row.getPadding();
                if (old.getTop() != top) cur.row.setPadding(new Insets(top, old.getRight(), old.getBottom(), old.getLeft()));
            }
            // Службовий рядок розриває пачку, але не день
            if (cur != null) { prev = cur; firstInPrev = !joined; }
            else if (prev != null) prev = new Item(prev.row, null, prev.at);
        }
        if (prev != null) shape(prev, firstInPrev, true);
    }

    private static boolean hasRowBefore(List<Node> nodes, Node row) {
        for (Node n : nodes) {
            if (n == row) return false;
            if (n.isManaged() && n.getStyleClass().contains("msg-row")) return true;
        }
        return false;
    }

    private static Item item(Node n, Predicate<Message> fromMe) {
        if (!(n instanceof HBox row) || !row.getStyleClass().contains("msg-row")) return null;
        if (!(row.getUserData() instanceof Message m)) return new Item(row, "me", null);
        return new Item(row, fromMe.test(m) ? "me" : String.valueOf(m.getSenderId()), m.getTimestamp());
    }

    private static boolean joined(Item a, Item b) {
        if (a == null || b == null || a.author == null || !a.author.equals(b.author) || !a.day().equals(b.day())) return false;
        return a.at == null || b.at == null || Math.abs(Duration.between(a.at, b.at).toMinutes()) <= GAP_MIN;
    }

    private static void shape(Item it, boolean first, boolean last) {
        for (Node n : it.row.getChildren()) {
            if ("msg-avatar".equals(n.getId())) n.setVisible(last);
            if (!(n instanceof VBox bubble) || !bubble.getProperties().containsKey("adaptive-bubble")) continue;
            toggle(bubble, "bubble-up", !first);
            toggle(bubble, "bubble-down", !last);
            for (Node c : bubble.getChildren()) {
                if (!c.getStyleClass().contains("msg-sender-name")) continue;
                c.setVisible(first);
                c.setManaged(first);
            }
        }
    }

    private static void toggle(Node n, String css, boolean on) {
        if (on == n.getStyleClass().contains(css)) return;
        if (on) n.getStyleClass().add(css); else n.getStyleClass().remove(css);
    }

    // ── дата ──

    private static void date(Item it, boolean show) {
        Label chip = (Label) it.row.getProperties().get("date-chip");
        if (!show) {
            if (chip != null) {
                it.row.getChildren().remove(chip);
                it.row.getProperties().remove("date-chip");
            }
            return;
        }
        String text = label(it.day());
        if (chip != null) { chip.setText(text); return; }
        Label c = new Label(text);
        c.getStyleClass().add("date-chip");
        c.setManaged(false);   // стоїть над рядком і не зсуває бульбашку
        c.setMouseTransparent(true);
        Runnable center = () -> {
            c.autosize();
            c.relocate(Math.round((it.row.getWidth() - c.getWidth()) / 2), 6);
        };
        it.row.widthProperty().addListener((o, a, b) -> center.run());
        c.textProperty().addListener((o, a, b) -> center.run());
        c.fontProperty().addListener((o, a, b) -> javafx.application.Platform.runLater(center));
        it.row.getProperties().put("date-chip", c);
        it.row.getChildren().add(0, c);
        c.applyCss();
        center.run();
    }

    static String label(LocalDate d) {
        LocalDate today = LocalDate.now();
        if (d.equals(today)) return I18n.tr("common.today", "Сьогодні");
        if (d.equals(today.minusDays(1))) return I18n.tr("common.yesterday", "Вчора");
        String pattern = d.getYear() == today.getYear() ? "d MMMM" : "d MMMM yyyy";
        return d.format(DateTimeFormatter.ofPattern(pattern, I18n.locale()));
    }
}
