package edu.linkup.controller.chat;

import edu.linkup.utils.LuIcons;
import edu.linkup.utils.ServiceContent;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import static edu.linkup.utils.I18n.f;
import static edu.linkup.utils.I18n.tr;

/** Вміст бульбашки для службових форматів ({@link ServiceContent}). Кольори — у design.css (svc-*). */
final class ServiceCards {

    private ServiceCards() {}

    static Node card(String content, edu.linkup.model.Message msg, double maxWidth, Sheets.Host sheets) {
        ServiceContent.Kind kind = ServiceContent.kind(content);
        VBox box = new VBox(6);
        box.setMaxWidth(maxWidth);
        switch (kind) {
            case POLL -> {
                ServiceContent.Poll p = ServiceContent.poll(content);
                if (p == null) return update(box, maxWidth);
                return new PollCard(p, msg, maxWidth, sheets);
            }
            case CAPSULE -> {
                box.getChildren().add(label("💌 " + tr("svc.capsule", "Капсула часу"), "svc-title", maxWidth));
                box.getChildren().add(label(f("svc.capsule_opens", "Відкриється {0}", ServiceContent.capsuleWhen(content)), "svc-hint", maxWidth));
            }
            case CAPSULE_OPEN -> {
                box.getChildren().add(label("💌 " + tr("svc.capsule_open", "Капсула часу · відкрито"), "svc-kind", maxWidth));
                String text = ServiceContent.capsuleText(content);
                if (!text.isBlank()) box.getChildren().add(label(text, "svc-body", maxWidth));
            }
            case MESH -> {
                box.getChildren().add(label(ServiceContent.preview(content), "svc-body", maxWidth));
                box.getChildren().add(label(tr("svc.mesh_hint", "Відкривається лише на телефоні"), "svc-hint", maxWidth));
            }
            case E2E -> box.getChildren().add(label(ServiceContent.preview(content), "svc-body", maxWidth));
            default -> { return update(box, maxWidth); }
        }
        return box;
    }

    /** Службовий рядок без бульбашки. */
    static Node pill(String text) {
        Label l = new Label(text);
        LuIcons.decorate(l);
        l.getStyleClass().add("secret-service-pill");
        return l;
    }

    private static Node update(VBox box, double maxWidth) {
        box.getChildren().setAll(label(tr("svc.update", "Оновіть застосунок"), "svc-title", maxWidth),
                label(tr("svc.update_hint", "Ця версія ще не вміє показувати таке повідомлення"), "svc-hint", maxWidth));
        return box;
    }

    private static Label label(String text, String style, double maxWidth) {
        Label l = new Label(text);
        l.setWrapText(true);
        l.setMinHeight(Region.USE_PREF_SIZE);
        l.setMaxWidth(maxWidth);
        l.getStyleClass().add(style);
        LuIcons.decorate(l);
        return l;
    }
}
