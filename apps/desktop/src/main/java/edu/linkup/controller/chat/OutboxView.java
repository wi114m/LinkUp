package edu.linkup.controller.chat;

import edu.linkup.model.Message;
import edu.linkup.model.OutboxItem;
import edu.linkup.utils.Motion;
import edu.linkup.utils.Outbox;
import edu.linkup.utils.OutboxQueue;
import edu.linkup.utils.SecretVault;
import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.PauseTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.transform.Scale;
import javafx.util.Duration;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import static edu.linkup.utils.I18n.tr;

/**
 * Черга надсилання у стрічці чату: бульбашка з'являється одразу, далі показує стан (чекає мережі, не надіслано),
 * а під полем вводу 5 секунд доступне «Скасувати». Усе — на потоці JavaFX; дані веде {@link Outbox}.
 */
public final class OutboxView implements Outbox.Listener {

    /** Позначка рядка, що ще в черзі. Нові чужі повідомлення стають перед такими рядками. */
    private static final String QUEUED = "outbox-queued";

    public interface Host {
        String currentChatId();
        ObservableList<Node> rows();
        /** Бульбашка з годинником; animate — власна поява (стікери й файли). */
        HBox buildPending(String content, String replyToId, boolean animate);
        /** Прив'язати надіслане повідомлення до показаної бульбашки. */
        void bindSent(HBox row, Message message);
        /** Побудувати рядок надісланого повідомлення заново (файли, стікери). */
        HBox buildSent(Message message);
        void markSent(VBox bubble);
        void markFailed(VBox bubble);
        /** Знову годинник — після «Повторити». */
        void markPending(VBox bubble);
        Message newMessage(String id, String chatId, String content, LocalDateTime at, String replyToId);
        boolean isShown(String messageId);
        /** Прибрати повідомлення зі стрічки, пам'яті й кешу; поллер його більше не покаже. */
        void forget(String messageId);
        /** Відкликати не вдалося — повідомлення знову видно. */
        void restore(String messageId);
        void rowRemoved();
        void stickToBottom();
        TextInputControl input();
        void notifyByEmail(String partnerEmail, String content);
        void toast(String text);
    }

    private final Host host;
    private final Outbox outbox = Outbox.get();
    /** Вміст повідомлень, що ще в дорозі: поллер не показує їх удруге. */
    private final List<String> pendingContents;
    private final Map<String, HBox> rows = new HashMap<>();
    /** Повідомлення альбому, які показує плейсхолдер MediaSender, а не окремі рядки. */
    private final Set<String> external = new HashSet<>();
    private final Map<String, String> emails = new HashMap<>();
    private final Set<String> undone = new HashSet<>();
    /** clientId → вміст, доданий у pendingContents. */
    private final Map<String, String> tracked = new HashMap<>();
    /** clientId → id на сервері для щойно надісланих: «Скасувати» прибирає їх зі стрічки одразу. */
    private final Map<String, String> sentIds = new HashMap<>();

    public OutboxView(Host host, List<String> pendingContents) {
        this.host = host;
        this.pendingContents = pendingContents;
        outbox.addListener(this);
    }

    public void dispose() {
        hideUndo();
        outbox.removeListener(this);
    }

    // ───────────── надсилання ─────────────

    /** Текст (кілька частин, якщо довгий). Повертає показані рядки. partnerEmail — для листа, якщо людина не в мережі. */
    public List<HBox> sendText(String chatId, List<String> parts, String fullText, String replyToId, String partnerEmail) {
        List<HBox> out = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < parts.size(); i++) {
            OutboxItem item = submit(chatId, parts.get(i), i == 0 ? replyToId : null);
            if (item == null) break;
            if (i == 0 && partnerEmail != null) emails.put(item.clientId, partnerEmail);
            ids.add(item.clientId);
            out.add(show(item, false));
        }
        if (ids.isEmpty()) host.input().setText(fullText);
        else offerUndo(ids, fullText);
        return out;
    }

    /** Стікер, файл або голосове (файл уже завантажено). Якщо чат уже інший — лише в чергу. */
    public void send(String chatId, String content, String replyToId, Runnable onDone) {
        send(chatId, content, replyToId, onDone, true);
    }

    /** animate = false — появу малює викликач. Повертає показаний рядок або null. */
    public HBox send(String chatId, String content, String replyToId, Runnable onDone, boolean animate) {
        OutboxItem item = submit(chatId, content, replyToId);
        HBox row = null;
        if (item != null && chatId.equals(host.currentChatId())) {
            row = show(item, animate);
            host.stickToBottom();
        }
        if (onDone != null) onDone.run();
        return row;
    }

    /** Повідомлення альбому: у чергу без власного рядка. */
    public CompletableFuture<String> sendExternal(String clientId, String chatId, String content, String replyToId, java.util.function.Consumer<String> onQueued) {
        if (clientId != null) {   // «Повторити»
            outbox.retry(clientId);
            return outbox.whenSent(clientId);
        }
        try {
            OutboxItem item = outbox.submit(chatId, content, replyToId);
            onQueued.accept(item.clientId);
            Platform.runLater(() -> external.add(item.clientId));
            return outbox.whenSent(item.clientId);
        } catch (Exception e) {
            return CompletableFuture.failedFuture(e);
        }
    }

    private OutboxItem submit(String chatId, String content, String replyToId) {
        try {
            OutboxItem item = outbox.submit(chatId, content, replyToId);
            track(item.clientId, content);
            return item;
        } catch (Exception e) {
            System.err.println("[outbox] " + e.getMessage());
            host.toast(tr("common.send_error", "Помилка відправки"));
            return null;
        }
    }

    private void track(String clientId, String content) {
        if (tracked.putIfAbsent(clientId, content) == null) pendingContents.add(content);
    }

    private void untrack(String clientId) {
        String content = tracked.remove(clientId);
        if (content != null) pendingContents.remove(content);
    }

    private HBox show(OutboxItem item, boolean animate) {
        HBox row = host.buildPending(Outbox.display(item), item.replyToId, animate);
        row.getProperties().put(QUEUED, item.clientId);
        rows.put(item.clientId, row);
        host.rows().add(row);
        applyState(item, row);
        return row;
    }

    // ───────────── відкриття чату ─────────────

    public static boolean isQueued(Node row) { return row.getProperties().containsKey(QUEUED); }

    /** Відкривають інший чат: рядки попереднього більше не наші. */
    public void onChatChanged() {
        hideUndo();
        rows.clear();
        external.clear();
    }

    /** Показати ненадіслане цього чату внизу стрічки (після історії, після перезапуску). Повертає true, якщо щось є. */
    public boolean showQueued(String chatId) {
        boolean any = false;
        for (OutboxItem item : outbox.forChat(chatId)) {
            if (external.contains(item.clientId)) continue;
            any = true;
            HBox row = rows.get(item.clientId);
            if (row != null) {
                host.rows().remove(row);
                host.rows().add(row);
                continue;
            }
            track(item.clientId, Outbox.display(item));
            show(item, false);
        }
        return any;
    }

    // ───────────── стан ─────────────

    @Override public void onState(OutboxItem item) {
        Platform.runLater(() -> {
            HBox row = rows.get(item.clientId);
            if (row != null) refreshNotes(item.chatId);
            if (item.state == OutboxItem.State.FAILED) {
                if (undoIds != null && undoIds.contains(item.clientId)) hideUndo();
                if (row == null && !external.contains(item.clientId)) host.toast(tr("common.send_error", "Помилка відправки"));
            }
        });
    }

    /** Чат надсилає по черзі: якщо найстаріше чекає мережі, чекають і всі за ним. */
    private void refreshNotes(String chatId) {
        for (OutboxItem i : outbox.forChat(chatId)) {
            HBox row = rows.get(i.clientId);
            if (row != null) applyState(i, row);
        }
    }

    private boolean waitsForNetwork(String chatId) {
        for (OutboxItem i : outbox.forChat(chatId)) if (i.waitingNetwork) return true;
        return false;
    }

    private void applyState(OutboxItem item, HBox row) {
        boolean failed = item.state == OutboxItem.State.FAILED;
        boolean waiting = !failed && waitsForNetwork(item.chatId);
        String kind = failed ? "failed" : waiting ? "waiting" : "";
        if (kind.equals(row.getProperties().put("outbox-note", kind))) return;   // без зайвого миготіння
        row.getChildren().removeIf(n -> n.getStyleClass().contains("outbox-note"));
        if (!failed && !waiting) return;

        Label text = new Label(failed ? tr("outbox.failed", "Не надіслано") : tr("outbox.waiting", "чекає інтернету"));
        text.getStyleClass().add(failed ? "outbox-failed" : "outbox-waiting");
        HBox links = new HBox(10);
        links.setAlignment(Pos.CENTER_RIGHT);
        if (failed) {
            links.getChildren().add(link(tr("upload.retry", "Повторити"), () -> {
                host.markPending(bubbleOf(row));
                row.getChildren().remove(0);
                row.getProperties().remove("outbox-note");
                outbox.retry(item.clientId);
            }));
            host.markFailed(bubbleOf(row));
        }
        links.getChildren().add(link(failed ? tr("outbox.delete", "Видалити") : tr("common.cancel", "Скасувати"),
                () -> cancel(item.clientId)));
        VBox note = new VBox(2, text, links);
        note.setAlignment(Pos.CENTER_RIGHT);
        note.setMinWidth(Region.USE_PREF_SIZE);
        note.getStyleClass().add("outbox-note");
        row.getChildren().add(0, note);
    }

    private static Button link(String text, Runnable action) {
        Button b = new Button(text);
        b.getStyleClass().add("outbox-link");
        b.setOnAction(e -> action.run());
        return b;
    }

    private static VBox bubbleOf(HBox row) {
        return (VBox) row.getChildren().get(row.getChildren().size() - 1);
    }

    @Override public void onSent(OutboxItem item, String serverId) {
        Platform.runLater(() -> {
            HBox row = rows.remove(item.clientId);
            String content = Outbox.display(item);
            external.remove(item.clientId);
            untrack(item.clientId);
            if (undone.contains(item.clientId)) { host.forget(serverId); return; }
            if (undoIds != null && undoIds.contains(item.clientId)) sentIds.put(item.clientId, serverId);
            mailLater(item, content);
            if (row == null || !item.chatId.equals(host.currentChatId())) return;

            int index = host.rows().indexOf(row);
            if (index < 0) return;
            if (host.isShown(serverId)) {   // історія з сервера вже принесла це повідомлення
                host.rows().remove(index);
                host.rowRemoved();
                return;
            }
            row.getProperties().remove(QUEUED);
            row.getChildren().removeIf(n -> n.getStyleClass().contains("outbox-note"));
            Message m = host.newMessage(serverId, item.chatId, content,
                    LocalDateTime.ofInstant(Instant.now(), ZoneId.systemDefault()), item.replyToId);
            if (isPlainText(content)) {
                host.markSent(bubbleOf(row));
                host.bindSent(row, m);   // без перебудови: нічого не стрибає
            } else {
                boolean last = index == host.rows().size() - 1;
                host.rows().set(index, host.buildSent(m));
                if (last) host.stickToBottom();
            }
        });
    }

    private static boolean isPlainText(String content) {
        return !content.matches("(?s)^[A-Z][A-Z_0-9]{2,19}:.*") || edu.linkup.utils.ServiceContent.kind(content) != null;
    }

    /** Звичайний текст людини, який можна редагувати: не медіа, не картка й не службове. */
    public static boolean isEditableText(String content) {
        return isPlainText(content) && edu.linkup.utils.ServiceContent.kind(content) == null;
    }

    /** Лист «вам написали» — лише коли відкликати вже пізно, інакше скасований текст пішов би поштою. */
    private void mailLater(OutboxItem item, String content) {
        String email = emails.remove(item.clientId);
        if (email == null || SecretVault.isSecret(item.chatId)) return;
        PauseTransition wait = new PauseTransition(Duration.millis(edu.linkup.utils.RemoteConfig.undoMs() + 500));
        wait.setOnFinished(e -> { if (!undone.contains(item.clientId)) host.notifyByEmail(email, content); });
        wait.play();
    }

    // ───────────── скасування ─────────────

    private void cancel(String clientId) {
        undone.add(clientId);
        HBox row = rows.remove(clientId);
        if (row != null && host.rows().remove(row)) host.rowRemoved();
        String serverId = sentIds.remove(clientId);
        if (serverId != null) host.forget(serverId);
        outbox.undo(clientId);
    }

    @Override public void onWithdrawn(OutboxItem item, String error) {
        Platform.runLater(() -> {
            untrack(item.clientId);
            if (error != null) {
                if (item.serverId != null) host.restore(item.serverId);
                host.toast(tr("outbox.undo_failed", "Не вдалося відкликати повідомлення"));
            } else if (item.serverId != null) {
                host.forget(item.serverId);
            }
        });
    }

    private StackPane undoPill;
    private Animation undoTimer;
    private List<String> undoIds;
    private String undoText;
    private ChangeListener<String> undoTyping;

    /** Кнопка в полі вводу; заливка показує, скільки лишилось часу. */
    private void offerUndo(List<String> clientIds, String text) {
        hideUndo();
        if (!(host.input().getParent() instanceof HBox capsule)) return;
        undoIds = clientIds;
        undoText = text;

        Region left = new Region();
        left.getStyleClass().add("undo-left");
        Scale scale = new Scale(1, 1, 0, 0);
        left.getTransforms().add(scale);
        Label label = new Label(tr("common.cancel", "Скасувати"));
        label.getStyleClass().add("undo-text");
        Button hit = new Button();
        hit.getStyleClass().add("undo-hit");
        hit.setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        hit.setFocusTraversable(false);
        hit.setAccessibleText(tr("outbox.undo_tip", "Скасувати надсилання"));
        hit.setOnAction(e -> undoClicked());
        Tooltip.install(hit, new Tooltip(tr("outbox.undo_tip", "Скасувати надсилання")));

        StackPane pill = new StackPane(left, label, hit);
        pill.getStyleClass().add("undo-pill");
        pill.setMinWidth(Region.USE_PREF_SIZE);
        pill.setMaxHeight(Region.USE_PREF_SIZE);
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(pill.widthProperty());
        clip.heightProperty().bind(pill.heightProperty());
        clip.setArcWidth(24);
        clip.setArcHeight(24);
        pill.setClip(clip);
        undoPill = pill;
        capsule.getChildren().add(capsule.getChildren().indexOf(host.input()) + 1, pill);

        // Почали писати далі — кнопка стискається, щоб не забирати місце в тексту
        undoTyping = (o, a, b) -> {
            boolean empty = b == null || b.isEmpty();
            label.setText(empty ? tr("common.cancel", "Скасувати") : null);
            label.setGraphic(empty ? null : undoIcon());
        };
        host.input().textProperty().addListener(undoTyping);

        Duration time = Duration.millis(edu.linkup.utils.RemoteConfig.undoMs());
        if (Motion.reduced()) {
            undoTimer = new PauseTransition(time);
        } else {
            undoTimer = new Timeline(new KeyFrame(Duration.ZERO, new KeyValue(scale.xProperty(), 1)),
                    new KeyFrame(time, new KeyValue(scale.xProperty(), 0, Interpolator.LINEAR)));
            pill.setOpacity(0);
            FadeTransition fade = new FadeTransition(Motion.T_BASE, pill);
            fade.setDelay(Duration.millis(200));   // коли бульбашка вже відлетіла з поля
            fade.setToValue(1);
            fade.play();
            ScaleTransition pop = new ScaleTransition(Motion.T_BASE, pill);
            pop.setDelay(Duration.millis(200));
            pop.setFromX(0.85);
            pop.setFromY(0.85);
            pop.setToX(1);
            pop.setToY(1);
            pop.setInterpolator(Motion.EASE_OUT);
            pop.play();
        }
        undoTimer.setOnFinished(e -> hideUndo());
        undoTimer.play();
    }

    private static Node undoIcon() {
        SVGPath icon = new SVGPath();
        icon.setContent("M9 14L4 9l5-5M4 9h10.5a5.5 5.5 0 0 1 0 11H11");
        icon.getStyleClass().add("undo-icon");
        return icon;
    }

    private void undoClicked() {
        List<String> ids = undoIds;
        String text = undoText;
        hideUndo();
        if (ids == null) return;
        ids.forEach(this::cancel);
        TextInputControl input = host.input();
        if (input.getText() == null || input.getText().isEmpty()) {
            input.setText(text);
            input.positionCaret(text.length());
        }
        input.requestFocus();
    }

    private void hideUndo() {
        if (undoTimer != null) undoTimer.stop();
        if (undoTyping != null) host.input().textProperty().removeListener(undoTyping);
        if (undoPill != null && undoPill.getParent() instanceof Pane p) p.getChildren().remove(undoPill);
        undoTimer = null;
        undoTyping = null;
        undoPill = null;
        undoIds = null;
        undoText = null;
    }
}
