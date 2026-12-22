package edu.linkup.controller.chat;

import edu.linkup.model.Message;
import edu.linkup.model.SearchHit;
import edu.linkup.utils.I18n;
import edu.linkup.utils.SearchText;
import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.TranslateTransition;
import javafx.application.Platform;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.util.Duration;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Результати пошуку в чаті: випадний список під шапкою. Текстові повідомлення шукаємо
 * локально серед завантажених (так працюють і секретні чати — сервер їх не читає), голосові —
 * на сервері в розшифровках ({@code voice → search}). Кожен рядок — автор, дата і фрагмент
 * з підсвіченим словом; клік або Enter — перейти до повідомлення.
 *
 * <p>Модуль не знає {@code MainController}: усе потрібне — через {@link Host}.
 */
public final class ChatSearchResults {

    /** Що модулю потрібно від екрана чату. */
    public interface Host {
        /** Відкритий чат; null — чат не відкрито. */
        String chatId();
        /** Секретний чат: E2E, сервер розшифровок не має — шукаємо лише локально. */
        boolean secretChat();
        /** Повідомлення, які зараз є в стрічці (до них можна перейти). */
        List<Message> loadedMessages();
        /** Підпис автора для рядка: «Ви», ім'я учасника або назва чату. */
        String senderLabel(String senderId, String serverName);
        /** Пошук у розшифровках на сервері. Блокуючий — викликається з фонового потоку. */
        List<SearchHit> searchVoice(String chatId, String query) throws Exception;
        /** Перейти до знайденого повідомлення (панель уже закривається). */
        void open(SearchHit hit);
    }

    /** Голосові сервер шукає від двох символів (менше — забагато збігів і зайве розшифрування). */
    private static final int VOICE_MIN = 2;
    private static final int MAX_ROWS = 60;
    private static final double MAX_LIST = 380;
    private static final String IC_MIC = "M12 16.5A4.5 4.5 0 0 0 16.5 12L16.5 6A4.5 4.5 0 0 0 7.5 6L7.5 12A4.5 4.5 0 0 0 12 16.5ZM9 6A3 3 0 0 1 15 6L15 12A3 3 0 0 1 9 12ZM12.75 19.46L12.75 22.5A0.75 0.75 0 0 1 11.25 22.5L11.25 19.46A7.51 7.51 0 0 1 4.5 12A0.75 0.75 0 0 1 6 12A6 6 0 0 0 18 12A0.75 0.75 0 0 1 19.5 12A7.51 7.51 0 0 1 12.75 19.46Z";
    private static final String IC_TEXT = "M20.25 4.5L3.75 4.5A1.5 1.5 0 0 0 2.25 6L2.25 21A1.49 1.49 0 0 0 3.12 22.36A1.51 1.51 0 0 0 3.75 22.5A1.49 1.49 0 0 0 4.71 22.15L4.72 22.14L7.78 19.5L20.25 19.5A1.5 1.5 0 0 0 21.75 18L21.75 6A1.5 1.5 0 0 0 20.25 4.5ZM3.75 21L3.75 21ZM20.25 18L7.5 18A0.75 0.75 0 0 0 7.01 18.18L3.75 21L3.75 6L20.25 6ZM8.25 10.5A0.75 0.75 0 0 1 9 9.75L15 9.75A0.75 0.75 0 0 1 15 11.25L9 11.25A0.75 0.75 0 0 1 8.25 10.5ZM8.25 13.5A0.75 0.75 0 0 1 9 12.75L15 12.75A0.75 0.75 0 1 1 15 14.25L9 14.25A0.75 0.75 0 0 1 8.25 13.5Z";

    private final StackPane layer;
    private final TextField field;
    private final Host host;

    private final VBox panel = new VBox();
    private final Label status = new Label();
    private final VBox list = new VBox();
    private final ScrollPane scroll = new ScrollPane(list);
    private final PauseTransition debounce = new PauseTransition(Duration.millis(250));

    private final List<SearchHit> hits = new ArrayList<>();
    private final List<Node> rows = new ArrayList<>();
    private int selected = -1;
    private boolean picked;              // людина сама вибрала рядок (стрілками чи мишею)
    private long seq = 0;
    private String shownNeedle = null;   // запит, для якого зараз показано результати
    private boolean showing;
    private ParallelTransition anim;
    /** Висота панелі: вона поза розкладкою шапки (інакше шапка росте й з'їжджає), тож розмір ставимо самі. */
    private final DoubleProperty panelH = new SimpleDoubleProperty(0);
    private Timeline heightAnim;
    private Timeline pulse;
    private final Set<String> shownIds = new HashSet<>();

    /**
     * @param layer StackPane шапки чату — панель кладеться в нього поверх стрічки
     * @param field поле пошуку в шапці (повертаємо йому фокус після кліку по панелі)
     */
    public ChatSearchResults(StackPane layer, TextField field, Host host) {
        this.layer = layer;
        this.field = field;
        this.host = host;

        status.getStyleClass().add("chat-search-status");
        status.setMaxWidth(Double.MAX_VALUE);
        list.getStyleClass().add("chat-search-list");
        scroll.getStyleClass().add("chat-search-scroll");
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setFocusTraversable(false);
        panel.getChildren().addAll(status, scroll);
        panel.getStyleClass().add("chat-search-panel");
        panel.setMaxWidth(400);
        panel.setPrefWidth(400);
        panel.setVisible(false);
        // Панель не бере участі в розкладці шапки: якщо б брала, StackPane шапки виростав би
        // на висоту списку і вся шапка (центрована по вертикалі) з'їжджала вниз під панель.
        panel.setManaged(false);
        panelH.addListener((o, a, h) -> panel.resize(panel.getWidth(), h.doubleValue()));
        // Шапка малюється поверх стрічки, щоб панель, що звисає нижче шапки, не ховалась під повідомленнями
        layer.setViewOrder(-1);
        layer.widthProperty().addListener((o, a, b) -> { if (showing) place(false); });
        // Клік по панелі (зокрема по смузі прокрутки) забирає фокус у поля — повертаємо,
        // щоб ↑/↓/Enter і далі працювали, а поле не закрилося через втрату фокусу.
        panel.addEventFilter(MouseEvent.MOUSE_RELEASED, e -> Platform.runLater(field::requestFocus));
        layer.getChildren().add(panel);
    }

    /** Миша над панеллю: поле втрачає фокус через клік по результату — закривати пошук не треба. */
    public boolean isPointerInside() {
        return showing && panel.isHover();
    }

    public boolean isShowing() { return showing; }

    /** Показано результати саме для цього тексту (а не для попереднього, поки спрацьовує затримка). */
    public boolean isCurrent(String raw) {
        return showing && SearchText.foldQuery(raw).equals(shownNeedle);
    }

    /** Новий запит (з поля). Порожній — сховати. Шукаємо із затримкою, поки людина друкує. */
    public void query(String raw) {
        debounce.stop();
        String q = SearchText.foldQuery(raw);
        if (q.isEmpty()) { hide(); return; }
        debounce.setOnFinished(e -> run(q));
        debounce.playFromStart();
    }

    /** Шукати одразу (Enter до того, як спрацювала затримка). */
    public void flush(String raw) {
        debounce.stop();
        String q = SearchText.foldQuery(raw);
        if (q.isEmpty()) hide(); else run(q);
    }

    /** Перемістити виділення ↑/↓. */
    public void move(int delta) {
        if (hits.isEmpty()) return;
        picked = true;
        select(Math.floorMod(selected + delta, hits.size()));
    }

    /** Відкрити виділений результат (або перший). false — відкривати нічого. */
    public boolean openSelected() {
        if (hits.isEmpty()) return false;
        open(hits.get(Math.max(0, selected)));
        return true;
    }

    /** Сховати панель і забути результати (запит, що ще йде, буде проігноровано). */
    public void hide() {
        debounce.stop();
        seq++;
        shownNeedle = null;
        selected = -1;
        picked = false;
        if (!showing) return;
        showing = false;
        if (anim != null) anim.stop();
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, panel);
        f.setToValue(0);
        TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_FAST, panel);
        t.setToY(-6);
        anim = new ParallelTransition(f, t);
        anim.setOnFinished(e -> panel.setVisible(false));
        setPulse(false);
        shownIds.clear();
        anim.play();
    }

    // ───────────────────────── пошук ─────────────────────────

    private void run(String needle) {
        long my = ++seq;
        String chatId = host.chatId();
        if (chatId == null) { hide(); return; }

        // Новий запит — виділення з першого рядка; той самий (дійшли голосові) — лишаємо, де було
        if (!needle.equals(shownNeedle)) { selected = -1; picked = false; }
        shownNeedle = needle;
        List<SearchHit> local = localHits(needle);
        boolean voice = !host.secretChat() && needle.length() >= VOICE_MIN;
        render(local, voice ? State.LOADING : State.DONE);
        if (!voice) return;

        Thread th = new Thread(() -> {
            List<SearchHit> remote;
            boolean failed = false;
            try { remote = host.searchVoice(chatId, needle); }
            catch (Exception ex) {
                System.err.println("[chat-search:voice] " + ex.getMessage());
                remote = List.of();
                failed = true;
            }
            final List<SearchHit> r = remote;
            final boolean err = failed;
            Platform.runLater(() -> {
                if (my != seq || !chatId.equals(host.chatId())) return;   // запит застарів
                render(merge(local, r), err ? State.VOICE_FAILED : State.DONE);
            });
        }, "chat-search-voice");
        th.setDaemon(true);
        th.start();
    }

    /** Текстові збіги серед завантажених повідомлень (від найновішого). */
    private List<SearchHit> localHits(String needle) {
        List<SearchHit> out = new ArrayList<>();
        List<Message> msgs = host.loadedMessages();
        for (int i = msgs.size() - 1; i >= 0 && out.size() < MAX_ROWS; i--) {
            Message m = msgs.get(i);
            if (m.getId() == null) continue;   // ще надсилається — переходити нікуди
            String text = SearchText.searchable(m.getContent());
            if (text == null) continue;
            List<int[]> found = SearchText.findHits(text, needle);
            if (found.isEmpty()) continue;
            SearchText.Snippet sn = SearchText.snippet(text, found);
            out.add(new SearchHit(m.getId(), SearchHit.Kind.TEXT, m.getSenderId(), m.getSenderName(), m.getTimestamp(),
                    sn.text(), sn.hits(), found.size(), null));
        }
        return out;
    }

    private static List<SearchHit> merge(List<SearchHit> local, List<SearchHit> remote) {
        Map<String, SearchHit> byId = new LinkedHashMap<>();
        for (SearchHit h : local) byId.put(h.messageId(), h);
        for (SearchHit h : remote) byId.putIfAbsent(h.messageId(), h);
        List<SearchHit> all = new ArrayList<>(byId.values());
        all.sort(Comparator.comparing(SearchHit::time, Comparator.nullsLast(Comparator.reverseOrder())));
        return all.size() > MAX_ROWS ? new ArrayList<>(all.subList(0, MAX_ROWS)) : all;
    }

    // ───────────────────────── вигляд ─────────────────────────

    private enum State { LOADING, DONE, VOICE_FAILED }

    private void render(List<SearchHit> found, State state) {
        // Дійшли голосові для того самого запиту: вибраний людиною рядок лишається вибраним,
        // інакше — верхній (найновіший), щоб Enter відкривав найсвіжіший збіг
        String keep = picked && selected >= 0 && selected < hits.size() ? hits.get(selected).messageId() : null;
        hits.clear();
        hits.addAll(found);
        rows.clear();
        list.getChildren().clear();
        for (SearchHit h : hits) {
            Node row = row(h);
            rows.add(row);
            list.getChildren().add(row);
        }
        status.setText(statusText(state));
        boolean empty = hits.isEmpty();
        scroll.setVisible(!empty);
        scroll.setManaged(!empty);

        int idx = 0;
        if (keep != null) for (int i = 0; i < hits.size(); i++) if (hits.get(i).messageId().equals(keep)) { idx = i; break; }
        selected = -1;
        if (!empty) select(idx);
        setPulse(state == State.LOADING);
        boolean wasShowing = showing;
        place(wasShowing);
        show();
        animateNewRows(wasShowing);
    }

    /**
     * Розмір і місце панелі: під островом пошуку, правим краєм — до краю шапки.
     * Висота — за вмістом (до 380 px списку); animate — плавно дорости/зменшитись.
     */
    private void place(boolean animate) {
        double lw = layer.getWidth();
        if (lw <= 0) return;
        double w = Math.min(400, lw - 24);
        panel.applyCss();
        double listH = list.prefHeight(w - 12);
        boolean overflow = listH > MAX_LIST;
        scroll.setVbarPolicy(overflow ? ScrollPane.ScrollBarPolicy.AS_NEEDED : ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setPrefViewportHeight(overflow ? MAX_LIST : listH);
        double h = panel.prefHeight(w);

        Node anchor = field.getParent() != null ? field.getParent() : field;
        Bounds a = layer.sceneToLocal(anchor.localToScene(anchor.getBoundsInLocal()));
        double y = a != null ? a.getMaxY() + 8 : 58;
        panel.relocate(lw - 12 - w, y);

        if (heightAnim != null) heightAnim.stop();
        if (!animate || panel.getHeight() <= 0 || edu.linkup.utils.Motion.reduced()) {
            panel.resize(w, h);
            panelH.set(h);
            return;
        }
        panel.resize(w, panel.getHeight());
        panelH.set(panel.getHeight());
        heightAnim = new Timeline(new KeyFrame(edu.linkup.utils.Motion.T_MEDIUM,
                new KeyValue(panelH, h, edu.linkup.utils.Motion.EMPHASIZED)));
        heightAnim.play();
    }

    /** Нові рядки (яких щойно не було) з'являються по черзі: проявляються й підіймаються на 6 px. */
    private void animateNewRows(boolean wasShowing) {
        Set<String> before = new HashSet<>(shownIds);
        shownIds.clear();
        for (SearchHit h : hits) shownIds.add(h.messageId());
        if (edu.linkup.utils.Motion.reduced()) return;
        int n = 0;
        for (int i = 0; i < rows.size(); i++) {
            if (wasShowing && before.contains(hits.get(i).messageId())) continue;
            Node row = rows.get(i);
            row.setOpacity(0);
            row.setTranslateY(6);
            Duration delay = Duration.millis(Math.min(n++, 8) * 28);
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, row);
            f.setToValue(1);
            TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, row);
            t.setToY(0);
            t.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);
            ParallelTransition p = new ParallelTransition(f, t);
            p.setDelay(delay);
            p.play();
        }
    }

    /** Поки сервер шукає в голосових — підпис ледь «дихає». */
    private void setPulse(boolean on) {
        if (pulse != null) { pulse.stop(); pulse = null; }
        status.setOpacity(1);
        if (!on || edu.linkup.utils.Motion.reduced()) return;
        pulse = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(status.opacityProperty(), 1.0)),
                new KeyFrame(Duration.millis(650), new KeyValue(status.opacityProperty(), 0.45, Interpolator.EASE_BOTH)));
        pulse.setAutoReverse(true);
        pulse.setCycleCount(Animation.INDEFINITE);
        pulse.play();
    }

    private String statusText(State state) {
        int voice = (int) hits.stream().filter(SearchHit::isVoice).count();
        String base;
        if (hits.isEmpty()) {
            base = state == State.LOADING ? tr("search.voice_loading", "Шукаю, зокрема в голосових…")
                    : tr("search.no_results", "Нічого не знайдено");
        } else {
            base = I18n.f("search.found", "Знайдено: {0}", hits.size());
            if (voice > 0) base += " · " + I18n.f("search.found_voice", "голосових: {0}", voice);
            if (state == State.LOADING) base += " · " + tr("search.voice_loading_short", "шукаю в голосових…");
        }
        if (state == State.VOICE_FAILED) base += " · " + tr("search.voice_failed", "голосові зараз недоступні");
        return base;
    }

    private Node row(SearchHit h) {
        SVGPath ic = new SVGPath();
        ic.setContent(h.isVoice() ? IC_MIC : IC_TEXT);
        ic.getStyleClass().add("chat-search-row-icon");
        ic.setScaleX(0.7);
        ic.setScaleY(0.7);
        StackPane badge = new StackPane(ic);
        badge.getStyleClass().addAll("chat-search-row-badge", h.isVoice() ? "chat-search-row-badge-voice" : "chat-search-row-badge-text");
        badge.setMinSize(30, 30);
        badge.setMaxSize(30, 30);

        Label who = new Label(host.senderLabel(h.senderId(), h.sender()));
        who.getStyleClass().add("chat-search-row-name");
        who.setMinWidth(0);
        Label kind = new Label(h.isVoice() ? tr("search.voice_tag", "голосове") : "");
        kind.getStyleClass().add("chat-search-row-kind");
        kind.setVisible(h.isVoice());
        kind.setManaged(h.isVoice());
        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        Label when = new Label(formatTime(h.time()));
        when.getStyleClass().add("chat-search-row-time");
        when.setMinWidth(Region.USE_PREF_SIZE);
        HBox top = new HBox(6, who, kind, grow, when);
        top.setAlignment(Pos.CENTER_LEFT);

        TextFlow text = highlighted(h.snippet(), h.hits());
        text.getStyleClass().add("chat-search-row-snippet");
        text.setMaxWidth(320);

        VBox body = new VBox(2, top, text);
        HBox.setHgrow(body, Priority.ALWAYS);
        HBox row = new HBox(10, badge, body);
        row.setAlignment(Pos.TOP_LEFT);
        row.getStyleClass().add("chat-search-row");
        row.setOnMouseClicked(e -> { e.consume(); open(h); });
        row.setOnMouseEntered(e -> { picked = true; select(rows.indexOf(row)); });
        return row;
    }

    /** Фрагмент: звичайний текст + збіги акцентним кольором і жирним. */
    static TextFlow highlighted(String snippet, List<int[]> ranges) {
        TextFlow flow = new TextFlow();
        int pos = 0;
        for (int[] r : ranges) {
            int s = Math.max(pos, Math.min(r[0], snippet.length()));
            int e = Math.max(s, Math.min(r[1], snippet.length()));
            if (s > pos) flow.getChildren().add(plain(snippet.substring(pos, s)));
            if (e > s) {
                Text mark = new Text(snippet.substring(s, e));
                mark.getStyleClass().add("chat-search-mark");
                flow.getChildren().add(mark);
            }
            pos = e;
        }
        if (pos < snippet.length()) flow.getChildren().add(plain(snippet.substring(pos)));
        return flow;
    }

    private static Text plain(String s) {
        Text t = new Text(s);
        t.getStyleClass().add("chat-search-text");
        return t;
    }

    private void select(int idx) {
        if (idx < 0 || idx >= rows.size()) return;
        if (selected >= 0 && selected < rows.size()) rows.get(selected).getStyleClass().remove("chat-search-row-selected");
        selected = idx;
        Node row = rows.get(idx);
        if (!row.getStyleClass().contains("chat-search-row-selected")) row.getStyleClass().add("chat-search-row-selected");
        ensureVisible(row);
    }

    /** Прокрутити список так, щоб виділений рядок було видно (для ↑/↓). */
    private void ensureVisible(Node row) {
        Platform.runLater(() -> {
            double content = list.getBoundsInLocal().getHeight();
            double view = scroll.getViewportBounds().getHeight();
            if (content <= view || view <= 0) return;
            double top = row.getBoundsInParent().getMinY(), bottom = row.getBoundsInParent().getMaxY();
            double offset = scroll.getVvalue() * (content - view);
            if (top < offset) scroll.setVvalue(top / (content - view));
            else if (bottom > offset + view) scroll.setVvalue((bottom - view) / (content - view));
        });
    }

    private void open(SearchHit h) {
        hide();
        host.open(h);
    }

    private void show() {
        if (showing) return;
        showing = true;
        if (anim != null) anim.stop();
        panel.setVisible(true);
        panel.toFront();
        panel.setOpacity(0);
        panel.setTranslateY(-6);
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, panel);
        f.setToValue(1);
        TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, panel);
        t.setToY(0);
        t.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);
        anim = new ParallelTransition(f, t);
        anim.play();
    }

    private static String formatTime(LocalDateTime t) {
        if (t == null) return "";
        LocalDate d = t.toLocalDate(), today = LocalDate.now();
        if (d.equals(today)) return t.format(DateTimeFormatter.ofPattern("HH:mm"));
        if (d.equals(today.minusDays(1))) return tr("search.yesterday", "Учора");
        if (d.getYear() == today.getYear()) return t.format(DateTimeFormatter.ofPattern("d MMM", I18n.locale()));
        return t.format(DateTimeFormatter.ofPattern("dd.MM.yy"));
    }

    private static String tr(String key, String fallback) {
        return I18n.tr(key, fallback);
    }
}
