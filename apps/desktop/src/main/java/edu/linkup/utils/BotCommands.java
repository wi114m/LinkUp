package edu.linkup.utils;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.TranslateTransition;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.effect.DropShadow;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Боти в чатах: хто з співрозмовників бот (кеш відповіді bots.info) і меню команд «/» над полем введення.
 */
public final class BotCommands {

    public static final String ROBOT_SVG = "M18.75 4.5L12.75 4.5L12.75 1.5A0.75 0.75 0 0 0 11.25 1.5L11.25 4.5L5.25 4.5A3 3 0 0 0 2.25 7.5L2.25 18A3 3 0 0 0 5.25 21L18.75 21A3 3 0 0 0 21.75 18L21.75 7.5A3 3 0 0 0 18.75 4.5ZM20.25 18A1.5 1.5 0 0 1 18.75 19.5L5.25 19.5A1.5 1.5 0 0 1 3.75 18L3.75 7.5A1.5 1.5 0 0 1 5.25 6L18.75 6A1.5 1.5 0 0 1 20.25 7.5ZM15.38 12.75L8.62 12.75A2.62 2.62 0 0 0 8.62 18L15.38 18A2.62 2.62 0 0 0 15.38 12.75ZM13.12 14.25L13.12 16.5L10.88 16.5L10.88 14.25ZM7.5 15.38A1.12 1.12 0 0 1 8.62 14.25L9.38 14.25L9.38 16.5L8.62 16.5A1.12 1.12 0 0 1 7.5 15.38ZM15.38 16.5L14.62 16.5L14.62 14.25L15.38 14.25A1.12 1.12 0 0 1 15.38 16.5ZM6.75 10.12A1.12 1.12 0 1 1 7.88 11.25A1.12 1.12 0 0 1 6.75 10.12ZM15 10.12A1.12 1.12 0 1 1 16.12 11.25A1.12 1.12 0 0 1 15 10.12Z";

    public record Command(String command, String description) {}

    public record Info(String id, String about, String description, List<Command> commands, boolean enabled,
                       boolean mine, boolean deleted) {}

    /** id → бот (Optional.empty() — точно не бот). */
    private static final Map<String, Optional<Info>> CACHE = new ConcurrentHashMap<>();

    private BotCommands() {}

    /**
     * Тонкий заокруглений скролбар для спливних підказок («/» і «~»). Popup — окрема сцена без стилів застосунку,
     * тому CSS підключається прямо до неї (data:-URI, без окремого файлу).
     */
    private static final String POPUP_CSS = String.join("\n",
            ".lu-pop-scroll, .lu-pop-scroll > .viewport, .lu-pop-scroll .corner { -fx-background-color: transparent; -fx-background: transparent; }",
            ".lu-pop-scroll .scroll-bar:vertical { -fx-background-color: transparent; -fx-pref-width: 10; -fx-padding: 6 3 6 1; }",
            ".lu-pop-scroll .scroll-bar:horizontal { -fx-pref-height: 0; -fx-opacity: 0; }",
            ".lu-pop-scroll .scroll-bar .track, .lu-pop-scroll .scroll-bar .track-background { -fx-background-color: transparent; -fx-border-color: transparent; }",
            ".lu-pop-scroll .scroll-bar .thumb { -fx-background-color: rgba(108,92,231,0.35); -fx-background-radius: 100; -fx-background-insets: 0; }",
            ".lu-pop-scroll .scroll-bar .thumb:hover { -fx-background-color: rgba(108,92,231,0.6); }",
            ".lu-pop-scroll .scroll-bar .thumb:pressed { -fx-background-color: rgba(108,92,231,0.8); }",
            ".lu-pop-dark .lu-pop-scroll .scroll-bar .thumb { -fx-background-color: rgba(255,255,255,0.22); }",
            ".lu-pop-dark .lu-pop-scroll .scroll-bar .thumb:hover { -fx-background-color: rgba(255,255,255,0.4); }",
            ".lu-pop-scroll .increment-button, .lu-pop-scroll .decrement-button { -fx-padding: 0; -fx-pref-height: 0; -fx-pref-width: 0; -fx-background-color: transparent; }",
            ".lu-pop-scroll .increment-arrow, .lu-pop-scroll .decrement-arrow { -fx-shape: \"\"; -fx-padding: 0; }");

    private static final String POPUP_CSS_URI = "data:text/css;base64,"
            + java.util.Base64.getEncoder().encodeToString(POPUP_CSS.getBytes(java.nio.charset.StandardCharsets.UTF_8));

    /** Підключити гарний скролбар до спливного вікна підказок. */
    public static void stylePopupScroll(javafx.stage.Popup popup, ScrollPane scroll, StackPane card) {
        if (!scroll.getStyleClass().contains("lu-pop-scroll")) scroll.getStyleClass().add("lu-pop-scroll");
        if (!popup.getScene().getStylesheets().contains(POPUP_CSS_URI)) popup.getScene().getStylesheets().add(POPUP_CSS_URI);
        card.getStyleClass().remove("lu-pop-dark");
        if (ThemeManager.getInstance().isDarkMode()) card.getStyleClass().add("lu-pop-dark");
    }

    /** Відомо, що це бот (з кешу; без запиту). */
    public static Info cached(String userId) {
        if (userId == null) return null;
        Optional<Info> o = CACHE.get(userId);
        return o == null ? null : o.orElse(null);
    }

    public static boolean isKnown(String userId) { return userId != null && CACHE.containsKey(userId); }

    public static void invalidate(String userId) { if (userId != null) CACHE.remove(userId); }

    /** Забути відомих ботів (не звичайних людей), щоб підтягнути свіжі команди й опис. */
    public static void invalidateBots(Collection<String> ids) {
        for (String id : ids) {
            Optional<Info> o = id == null ? null : CACHE.get(id);
            if (o != null && o.isPresent()) CACHE.remove(id);
        }
    }

    /** Дізнатися (блокуюче) про невідомих ще користувачів. */
    @SuppressWarnings("unchecked")
    public static void fetch(Collection<String> ids) {
        List<String> unknown = new ArrayList<>();
        for (String id : ids) if (id != null && !CACHE.containsKey(id) && !unknown.contains(id)) unknown.add(id);
        if (unknown.isEmpty()) return;
        try {
            Map<String, Object> r = EdgeFunctionClient.action("bots", "info", "ids", unknown);
            if (r.get("bots") instanceof List<?> list) {
                for (Object o : list) {
                    if (!(o instanceof Map<?, ?> m)) continue;
                    List<Command> cmds = new ArrayList<>();
                    if (m.get("commands") instanceof List<?> cl) {
                        for (Object c : cl) {
                            if (c instanceof Map<?, ?> cm && cm.get("command") != null) {
                                cmds.add(new Command(String.valueOf(cm.get("command")),
                                        cm.get("description") == null ? "" : String.valueOf(cm.get("description"))));
                            }
                        }
                    }
                    String id = String.valueOf(m.get("id"));
                    CACHE.put(id, Optional.of(new Info(id, str(m.get("about")), str(m.get("description")), cmds,
                            Boolean.TRUE.equals(m.get("enabled")), Boolean.TRUE.equals(m.get("mine")), false)));
                }
            }
            if (r.get("deleted") instanceof List<?> del) {
                for (Object d : del) {
                    String id = String.valueOf(d);
                    CACHE.put(id, Optional.of(new Info(id, null, null, List.of(), false, false, true)));
                }
            }
            for (String id : unknown) CACHE.putIfAbsent(id, Optional.empty());
        } catch (Exception e) {
            // Старий сервер без функції bots — вважаємо, що ботів немає (не питаємо щоразу)
            if (e instanceof EdgeFunctionClient.EdgeFunctionException ex && ex.status == 404) {
                for (String id : unknown) CACHE.putIfAbsent(id, Optional.empty());
            }
            System.err.println("[bots:info] " + e.getMessage());
        }
    }

    /** Те саме у фоні; done — у потоці JavaFX. */
    public static void lookupAsync(Collection<String> ids, Runnable done) {
        List<String> copy = new ArrayList<>(ids);
        boolean all = copy.stream().allMatch(BotCommands::isKnown);
        if (all) { if (done != null) Platform.runLater(done); return; }
        Thread t = new Thread(() -> {
            fetch(copy);
            if (done != null) Platform.runLater(done);
        }, "bots-info");
        t.setDaemon(true);
        t.start();
    }

    private static String str(Object o) {
        if (o == null) return null;
        String s = o.toString();
        return s.isBlank() ? null : s;
    }

    public static SVGPath robotIcon(double size, Color fill) {
        SVGPath p = new SVGPath();
        p.setContent(ROBOT_SVG);
        p.setFill(fill);
        double k = size / 24.0;
        p.setScaleX(k);
        p.setScaleY(k);
        return p;
    }

    // ═════════════════════ Меню команд «/» ═════════════════════

    /** Пункт меню: команда, опис і (у групі з кількома ботами) тег бота. */
    public record Entry(String command, String description, String botTag) {
        public String insertText(boolean withTag) {
            return "/" + command + (withTag && botTag != null ? "~" + botTag : "");
        }
    }

    private static final Pattern TOKEN = Pattern.compile("^/([A-Za-z0-9_]{0,32})$");

    /** Спливне меню команд, коли повідомлення починається з «/». Вибір — одразу надсилає команду. */
    public static final class Popup {
        private static final int MAX_ROWS = 6;
        private static final double ROW_H = 44;

        private final TextInputControl input;
        private final Supplier<List<Entry>> candidates;
        private final Consumer<String> onPick;
        private final javafx.stage.Popup popup = new javafx.stage.Popup();
        private final VBox list = new VBox(2);
        private final ScrollPane scroll = new ScrollPane(list);
        /** Фон і тінь — окремим шаром: ефект на батьківському вузлі розмиває текст (растеризує весь вміст). */
        private final javafx.scene.layout.Region cardBg = new javafx.scene.layout.Region();
        private final StackPane card = new StackPane(cardBg, scroll);
        private final List<Entry> shown = new ArrayList<>();
        private boolean withTags;
        private int selected = 0;

        public Popup(TextInputControl input, Supplier<List<Entry>> candidates, Consumer<String> onPick) {
            this.input = input;
            this.candidates = candidates;
            this.onPick = onPick;
            popup.setAutoHide(true);
            popup.setHideOnEscape(false);
            scroll.setFitToWidth(true);
            scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent; -fx-padding: 0;");
            list.setPadding(new Insets(6));
            popup.getContent().add(card);
            input.textProperty().addListener((o, a, b) -> Platform.runLater(this::refresh));
            input.focusedProperty().addListener((o, a, f) -> { if (!f) hide(); });
            input.addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        }

        public boolean isShowing() { return popup.isShowing(); }

        public void hide() { if (popup.isShowing()) popup.hide(); }

        /** Кнопка «Меню»: показати всі команди (повторне натискання — сховати). */
        public void toggleAll() {
            if (popup.isShowing()) { hide(); return; }
            List<Entry> pool = candidates.get();
            if (pool == null || pool.isEmpty()) return;
            input.requestFocus();
            withTags = pool.stream().map(Entry::botTag).distinct().count() > 1;
            selected = 0;
            render(pool.size() > 30 ? pool.subList(0, 30) : pool);
            scroll.setVvalue(0);
        }

        private void onKey(KeyEvent e) {
            if (!popup.isShowing() || shown.isEmpty()) return;
            KeyCode k = e.getCode();
            if (k == KeyCode.DOWN) { select(selected + 1); ensureVisible(selected); e.consume(); }
            else if (k == KeyCode.UP) { select(selected - 1); ensureVisible(selected); e.consume(); }
            else if (k == KeyCode.TAB) { complete(shown.get(selected)); e.consume(); }
            else if (k == KeyCode.ENTER && !e.isShiftDown()) { pick(shown.get(selected)); e.consume(); }
            else if (k == KeyCode.ESCAPE) { hide(); e.consume(); }
        }

        private void refresh() {
            String text = input.getText();
            if (text == null || text.isEmpty() || !input.isFocused()) { hide(); return; }
            Matcher m = TOKEN.matcher(text);
            if (!m.find()) { hide(); return; }
            String q = m.group(1).toLowerCase(Locale.ROOT);
            List<Entry> pool = candidates.get();
            if (pool == null || pool.isEmpty()) { hide(); return; }
            long bots = pool.stream().map(Entry::botTag).distinct().count();
            withTags = bots > 1;
            List<Entry> res = new ArrayList<>();
            for (Entry en : pool) if (en.command().startsWith(q)) res.add(en);
            for (Entry en : pool) if (!en.command().startsWith(q) && en.command().contains(q)) res.add(en);
            if (res.isEmpty() || (res.size() == 1 && res.get(0).command().equals(q))) { hide(); return; }
            render(res.size() > 30 ? res.subList(0, 30) : res);
        }

        private void render(List<Entry> entries) {
            boolean dark = ThemeManager.getInstance().isDarkMode();
            Color accent = ProfileDecor.parse(ThemeManager.getInstance().getCurrentAccent(), Color.web(edu.linkup.utils.Design.ACCENT));
            cardBg.setStyle("-fx-background-color: " + Design.of(dark).panel() + ";"
                    + "-fx-background-radius: 12; -fx-border-radius: 12; -fx-border-width: 1;"
                    + "-fx-border-color: " + Design.of(dark).line() + ";");
            cardBg.setEffect(new DropShadow(24, Color.rgb(0, 0, 0, dark ? 0.45 : 0.18)));
            stylePopupScroll(popup, scroll, card);
            String text = Design.of(dark).ink(), muted = Design.of(dark).secondary();

            shown.clear();
            shown.addAll(entries);
            list.getChildren().clear();
            for (int i = 0; i < entries.size(); i++) {
                Entry en = entries.get(i);
                Label cmd = new Label(en.insertText(withTags));
                cmd.setStyle("-fx-text-fill: " + ProfileDecor.hex(accent) + "; -fx-font-size: 13px; -fx-font-weight: bold;");
                cmd.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
                Label desc = new Label(en.description() == null ? "" : en.description());
                desc.setStyle("-fx-text-fill: " + text + "; -fx-font-size: 12.5px;");
                HBox.setHgrow(desc, Priority.ALWAYS);
                desc.setMaxWidth(Double.MAX_VALUE);
                HBox row = new HBox(10, cmd, desc);
                row.setAlignment(Pos.CENTER_LEFT);
                row.setPadding(new Insets(6, 12, 6, 12));
                row.setMinHeight(ROW_H - 6);
                row.setCursor(Cursor.HAND);
                final int idx = i;
                row.setOnMouseEntered(e -> highlight(idx));
                row.setOnMouseClicked(e -> pick(en));
                row.getProperties().put("dark", dark);
                list.getChildren().add(row);
            }
            Label hint = new Label(I18n.tr("bots.cmd_hint", "↑↓ вибрати · Enter надіслати · Tab вставити"));
            hint.setStyle("-fx-text-fill: " + muted + "; -fx-font-size: 10.5px; -fx-padding: 2 8 2 8;");
            list.getChildren().add(hint);
            select(Math.min(selected, entries.size() - 1));
            if (selected < 0) select(0);

            double w = Math.round(Math.max(260, Math.min(420, input.getWidth())));
            double h = Math.min(entries.size(), MAX_ROWS) * ROW_H + 30;
            card.setPrefSize(w, h);
            card.setMinSize(w, h);
            card.setMaxSize(w, h);
            Bounds b = input.localToScreen(input.getBoundsInLocal());
            if (b == null) return;
            double x = b.getMinX(), y = b.getMinY() - h - 10;
            if (!popup.isShowing()) {
                popup.show(input, Math.round(x), Math.round(y));
                card.setOpacity(0);
                card.setTranslateY(8);
                FadeTransition f = new FadeTransition(Motion.T_FAST, card);
                f.setToValue(1);
                TranslateTransition t = new TranslateTransition(Motion.T_BASE, card);
                t.setToY(0);
                t.setInterpolator(edu.linkup.utils.Motion.EMPHASIZED);
                new ParallelTransition(f, t).play();
            } else {
                popup.setX(Math.round(x));
                popup.setY(Math.round(y));
            }
        }

        /** Наведення мишею: лише підсвітити, без прокрутки (інакше список «тікає» з-під курсора). */
        private void highlight(int i) { select(i); }

        /** Прокрутити так, щоб рядок k був видно (лише для клавіатури — не під час наведення мишею). */
        private void ensureVisible(int k) {
            if (k < 0 || k >= list.getChildren().size()) return;
            list.applyCss();
            list.layout();
            double contentH = list.getBoundsInLocal().getHeight();
            double viewH = scroll.getViewportBounds().getHeight();
            if (viewH <= 0 || contentH <= viewH) return;
            javafx.geometry.Bounds r = list.getChildren().get(k).getBoundsInParent();
            double top = scroll.getVvalue() * (contentH - viewH);
            if (r.getMinY() < top) top = r.getMinY() - 6;
            else if (r.getMaxY() > top + viewH) top = r.getMaxY() - viewH + 6;
            scroll.setVvalue(Math.max(0, Math.min(1, top / (contentH - viewH))));
        }

        private void select(int i) {
            if (shown.isEmpty()) return;
            selected = Math.floorMod(i, shown.size());
            for (int k = 0; k < shown.size() && k < list.getChildren().size(); k++) {
                Node row = list.getChildren().get(k);
                boolean dark = Boolean.TRUE.equals(row.getProperties().get("dark"));
                row.setStyle(k == selected
                        ? "-fx-background-color: " + (dark ? "rgba(108,92,231,0.35)" : "rgba(108,92,231,0.14)") + "; -fx-background-radius: 11;"
                        : "-fx-background-color: transparent;");
            }
        }

        private void complete(Entry en) {
            String ins = en.insertText(withTags) + " ";
            input.setText(ins);
            input.positionCaret(ins.length());
            hide();
        }

        private void pick(Entry en) {
            hide();
            onPick.accept(en.insertText(withTags));
        }
    }
}
