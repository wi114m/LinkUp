package edu.linkup.controller.chat;

import edu.linkup.utils.Motion;
import java.util.IdentityHashMap;
import java.util.Map;
import javafx.scene.Node;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.VBox;

/**
 * Сусідні повідомлення пружно розступаються перед новим рядком. Запам'ятовує, де рядки стояли до вставки,
 * тож нова хвиля підхоплює їх просто з руху, а в короткому чаті (нічого не зсунулось) рядки стоять на місці.
 */
final class RowWave {

    private static final int LIMIT = 24;
    private static RowWave active;

    private final Map<Node, Double> before = new IdentityHashMap<>();
    private final Map<Node, Double> from = new IdentityHashMap<>();
    private final VBox list;

    /** Викликати до вставки нового рядка. */
    RowWave(VBox list, ScrollPane scroll) {
        this.list = list;
        double top = scroll.localToScene(0, 0).getY() - 200;
        for (int i = list.getChildren().size() - 1; i >= 0 && before.size() < LIMIT; i--) {
            Node n = list.getChildren().get(i);
            if (!n.isManaged()) continue;
            double y = n.localToScene(0, 0).getY();
            before.put(n, y);
            if (y < top) break;
        }
    }

    /** Викликати, коли новий рядок уже стоїть на своєму місці. */
    void start() {
        if (active != null && active != this) active.end();
        active = this;
        for (Map.Entry<Node, Double> e : before.entrySet()) {
            Node n = e.getKey();
            if (n.getParent() != list) continue;
            double shift = e.getValue() - n.localToScene(0, 0).getY();
            if (Math.abs(shift) > 0.5 && Math.abs(shift) < 1200) from.put(n, shift);
        }
        frame(0);
    }

    void frame(double ms) {
        if (active != this) return;
        int last = list.getChildren().size() - 1;
        for (Map.Entry<Node, Double> e : from.entrySet()) {
            // дальші рушають першими, ближчі — трохи згодом: стос розтягується, а не налазить сам на себе
            int far = Math.min(7, Math.max(0, last - 1 - list.getChildren().indexOf(e.getKey())));
            double t = Math.max(0, ms - Math.max(0, 4 - far) * 13) / 1000;
            e.getKey().setTranslateY(e.getValue() * (1 - Motion.spring(t, 15, 0.74)));
        }
    }

    void end() {
        if (active != this) return;
        active = null;
        for (Node n : from.keySet()) n.setTranslateY(0);
    }
}
