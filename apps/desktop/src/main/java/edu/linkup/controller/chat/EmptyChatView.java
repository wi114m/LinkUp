package edu.linkup.controller.chat;

import edu.linkup.utils.Squircle;
import edu.linkup.utils.Motion;
import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Paint;
import javafx.scene.text.TextAlignment;

import java.util.List;

/**
 * Стан «у чаті ще немає повідомлень» у стилі iMessage: великий аватар співрозмовника, ім'я,
 * короткий підзаголовок, (для груп) кілька підказок і одна дія — привітатися чи надіслати стікер.
 *
 * <p>Клас лише будує вигляд за готовою {@link Model}: що показати (тексти, аватар, дія) вирішує
 * контролер екрана, тож тут немає ні мережі, ні стану чату. Вузол має id {@link #NODE_ID},
 * за яким його знаходять і прибирають, щойно з'являється перше повідомлення.
 */
public final class EmptyChatView {

    /** id кореневого вузла в стрічці повідомлень. */
    public static final String NODE_ID = "empty-chat-placeholder";

    private static final double AVATAR_RADIUS = 40;
    private static final double TEXT_WIDTH = 300;

    /** Який чат порожній — від цього залежить «аватар» (фото чи значок). */
    public enum Kind { PRIVATE, GROUP, CHANNEL, NOTES, BOT }

    /**
     * Що показати.
     *
     * @param kind     тип чату
     * @param title    головний рядок (зазвичай ім'я чату)
     * @param subtitle пояснення під ним; може бути порожнім
     * @param avatar   заливка аватара (фото чату з шапки); null — значок за типом чату
     * @param tips     короткі підказки (для груп і нотаток); може бути порожнім
     * @param action   кнопка чи стікер-привітання під текстом; null — без дії
     */
    public record Model(Kind kind, String title, String subtitle, Paint avatar, List<String> tips, Node action) {
        public Model {
            tips = tips == null ? List.of() : List.copyOf(tips);
        }
    }

    private EmptyChatView() {}

    /** Готовий вузол для стрічки повідомлень (розтягується на всю висоту й центрує вміст). */
    public static VBox build(Model m) {
        VBox column = new VBox(6);
        column.getStyleClass().add("empty-chat");
        column.setAlignment(Pos.CENTER);
        column.setMaxWidth(TEXT_WIDTH + 40);
        column.setMaxHeight(Region.USE_PREF_SIZE);

        Node avatar = avatar(m);
        VBox.setMargin(avatar, new Insets(0, 0, 8, 0));
        column.getChildren().add(avatar);

        column.getChildren().add(centeredLabel(m.title(), "empty-chat-name"));
        if (m.subtitle() != null && !m.subtitle().isBlank()) {
            column.getChildren().add(centeredLabel(m.subtitle(), "empty-chat-sub"));
        }
        if (!m.tips().isEmpty()) {
            VBox tips = new VBox(3);
            tips.setAlignment(Pos.CENTER);
            for (String tip : m.tips()) tips.getChildren().add(centeredLabel(tip, "empty-chat-tip"));
            VBox.setMargin(tips, new Insets(6, 0, 0, 0));
            column.getChildren().add(tips);
        }
        if (m.action() != null) {
            VBox.setMargin(m.action(), new Insets(14, 0, 0, 0));
            column.getChildren().add(m.action());
        }

        VBox root = new VBox(column);
        root.setId(NODE_ID);
        root.setAlignment(Pos.CENTER);
        root.setMaxHeight(Double.MAX_VALUE);
        VBox.setVgrow(root, javafx.scene.layout.Priority.ALWAYS);
        root.setTranslateY(-24);   // оптичний центр трохи вище геометричного
        return root;
    }

    /** М'яка поява (без нескінченних анімацій: порожній чат має бути спокійним). */
    public static void playEntrance(Node root) {
        root.setOpacity(0);
        double baseY = root.getTranslateY();
        root.setTranslateY(baseY + 8);
        FadeTransition fade = new FadeTransition(Motion.T_MEDIUM, root);
        fade.setToValue(1);
        TranslateTransition rise = new TranslateTransition(Motion.T_MEDIUM, root);
        rise.setToY(baseY);
        rise.setInterpolator(Motion.EASE_OUT);
        new ParallelTransition(fade, rise).play();
    }

    /** Кнопка-пігулка «👋 Привітатися». */
    public static Button waveButton(String text, Node emoji, Runnable onTap) {
        Button b = new Button(text);
        b.getStyleClass().add("empty-chat-wave");
        if (emoji != null) {
            b.setGraphic(emoji);
            b.setGraphicTextGap(8);
        }
        b.setOnAction(e -> onTap.run());
        return b;
    }

    /** Основна дія (наприклад «Почати» для бота). */
    public static Button primaryButton(String text, Runnable onTap) {
        Button b = new Button(text);
        b.getStyleClass().addAll("lu-dialog-primary", "empty-chat-primary");
        b.setOnAction(e -> onTap.run());
        return b;
    }

    /** Стікер-привітання: клік надсилає його в чат. */
    public static Node greetingSticker(Image image, String tooltip, Runnable onTap) {
        ImageView iv = new ImageView(image);
        iv.setFitWidth(104);
        iv.setFitHeight(104);
        iv.setPreserveRatio(true);
        StackPane box = new StackPane(iv);
        box.getStyleClass().add("empty-chat-sticker");
        box.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        if (tooltip != null) Tooltip.install(box, new Tooltip(tooltip));
        box.setOnMouseClicked(e -> onTap.run());
        return box;
    }

    // ─────────────────────────── частини ───────────────────────────

    private static Node avatar(Model m) {
        if (m.avatar() != null && m.kind() != Kind.NOTES) {
            Squircle c = new Squircle(AVATAR_RADIUS, m.avatar());
            c.getStyleClass().add("empty-chat-avatar");
            return c;
        }
        // Нотатки або чат без фото — кругла плашка зі значком
        Region icon = new Region();
        icon.getStyleClass().addAll("empty-chat-icon",
                m.kind() == Kind.NOTES ? "empty-chat-icon-notes" : "empty-chat-icon-ghost");
        double s = m.kind() == Kind.NOTES ? 34 : 40;
        icon.setMinSize(s, s);
        icon.setPrefSize(s, s);
        icon.setMaxSize(s, s);
        StackPane badge = new StackPane(icon);
        badge.getStyleClass().add("empty-chat-badge");
        double d = AVATAR_RADIUS * 2;
        badge.setMinSize(d, d);
        badge.setPrefSize(d, d);
        badge.setMaxSize(d, d);
        return badge;
    }

    private static Label centeredLabel(String text, String styleClass) {
        Label l = new Label(text);
        l.getStyleClass().add(styleClass);
        l.setWrapText(true);
        l.setMaxWidth(TEXT_WIDTH);
        l.setAlignment(Pos.CENTER);
        l.setTextAlignment(TextAlignment.CENTER);
        l.setMinHeight(Region.USE_PREF_SIZE);
        return l;
    }
}
