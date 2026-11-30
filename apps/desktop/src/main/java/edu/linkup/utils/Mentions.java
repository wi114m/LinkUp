package edu.linkup.utils;

import edu.linkup.model.User;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.TranslateTransition;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.Tooltip;
import javafx.scene.effect.DropShadow;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Popup;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Згадки ~тег, як @username у Telegram:
 * <ul>
 *   <li>{@link #richText} — текст повідомлення з клікабельними ~тегами (і посиланнями);
 *       згадка мене підсвічена «пігулкою».</li>
 *   <li>{@link Autocomplete} — підказки учасників під час набору «~…» у полі вводу
 *       (стрілки/Enter/Tab/Esc, клік мишкою).</li>
 * </ul>
 */
public final class Mentions {

    /** Той самий шаблон, що й на сервері (_shared/mentions.ts). */
    public static final Pattern MENTION = Pattern.compile("(^|[^\\p{L}\\p{N}_~])~([\\p{L}\\p{N}_.\\-]{2,32})");
    private static final Pattern URL = Pattern.compile("(?i)\\bhttps?://[^\\s<>\"]+");
    private static final Pattern TOKEN = Pattern.compile("(?:^|\\s)~([\\p{L}\\p{N}_.\\-]{0,32})$");

    private Mentions() {}

    /** Чи є в тексті ~теги або посилання (тоді потрібен «багатий» рендер). */
    public static boolean hasRich(String text) {
        if (text == null || text.isEmpty()) return false;
        return (text.indexOf('~') >= 0 && MENTION.matcher(text).find()) || (text.contains("://") && URL.matcher(text).find());
    }

    private record Span(int start, int end, String kind, String value) {}

    /**
     * Текст з клікабельними ~тегами й посиланнями.
     * @param isMe     чи тег належить мені (підсвітити)
     * @param onTag    клік по тегу (без «~», нижній регістр)
     * @param onUrl    клік по посиланню
     */
    public static TextFlow richText(String text, double fontSize, Color textColor, Color linkColor, boolean onAccentBubble,
                                    Predicate<String> isMe, Consumer<String> onTag, Consumer<String> onUrl) {
        List<Span> spans = new ArrayList<>();
        Matcher m = MENTION.matcher(text);
        while (m.find()) {
            int s = m.start(2) - 1, e = m.end(2);
            String tag = m.group(2);
            // «~void.» — крапка/дефіс у кінці не частина тегу
            while (tag.length() > 2 && (tag.endsWith(".") || tag.endsWith("-"))) { tag = tag.substring(0, tag.length() - 1); e--; }
            spans.add(new Span(s, e, "tag", tag.toLowerCase(Locale.ROOT)));
        }
        Matcher u = URL.matcher(text);
        while (u.find()) {
            int s = u.start(), e = u.end();
            String url = u.group();
            while (!url.isEmpty() && ".,!?;:)".indexOf(url.charAt(url.length() - 1)) >= 0) { url = url.substring(0, url.length() - 1); e--; }
            final int fs = s, fe = e;
            if (spans.stream().noneMatch(sp -> sp.start < fe && fs < sp.end)) spans.add(new Span(s, e, "url", url));
        }
        spans.sort(Comparator.comparingInt(Span::start));

        Font regular = Font.font("Segoe UI", fontSize);
        Font bold = Font.font("Segoe UI", FontWeight.BOLD, fontSize);
        TextFlow flow = new TextFlow();
        flow.getStyleClass().add("message-text-rich");
        int pos = 0;
        for (Span sp : spans) {
            if (sp.start < pos) continue;
            if (sp.start > pos) flow.getChildren().add(plain(text.substring(pos, sp.start), regular, textColor));
            String shown = text.substring(sp.start, sp.end);
            if (sp.kind.equals("tag")) {
                boolean me = isMe != null && isMe.test(sp.value);
                Label chip = new Label(shown);
                chip.setFont(bold);
                chip.getStyleClass().add(me ? "mention-me" : "mention-link");
                Color c = onAccentBubble ? Color.WHITE : linkColor;
                chip.setTextFill(c);
                chip.setStyle(me
                        ? "-fx-background-color: " + rgba(c, onAccentBubble ? 0.22 : 0.16) + "; -fx-background-radius: 6; -fx-padding: 0 4 0 4;"
                        : "-fx-padding: 0;" + (onAccentBubble ? " -fx-underline: true;" : ""));
                chip.setCursor(Cursor.HAND);
                chip.setOnMouseEntered(e -> chip.setUnderline(true));
                chip.setOnMouseExited(e -> chip.setUnderline(onAccentBubble && !me));
                chip.setOnMouseClicked(e -> { e.consume(); if (onTag != null) onTag.accept(sp.value); });
                chip.setTranslateY(fontSize * 0.18);   // вирівняти базову лінію Label з Text
                flow.getChildren().add(chip);
            } else {
                Text t = new Text(shown);
                t.setFont(regular);
                t.setFill(onAccentBubble ? Color.WHITE : linkColor);
                t.setUnderline(true);
                t.setCursor(Cursor.HAND);
                t.getStyleClass().add("message-url");
                Tooltip.install(t, new Tooltip(sp.value));
                t.setOnMouseClicked(e -> { e.consume(); if (onUrl != null) onUrl.accept(sp.value); });
                flow.getChildren().add(t);
            }
            pos = sp.end;
        }
        if (pos < text.length()) flow.getChildren().add(plain(text.substring(pos), regular, textColor));
        flow.setLineSpacing(1);
        return flow;
    }

    private static Text plain(String s, Font f, Color c) {
        Text t = new Text(s);
        t.setFont(f);
        t.setFill(c);
        return t;
    }

    private static String rgba(Color c, double a) {
        return String.format(Locale.ROOT, "rgba(%d,%d,%d,%.2f)", (int) (c.getRed() * 255), (int) (c.getGreen() * 255), (int) (c.getBlue() * 255), a);
    }

    // ═════════════════════════ Підказки в полі вводу ═════════════════════════

    /** Підказки учасників при наборі «~…». */
    public static final class Autocomplete {
        private static final int MAX_ROWS = 6;
        private static final double ROW_H = 46;

        private final TextInputControl input;
        private final Supplier<List<User>> candidates;
        private final BiConsumer<User, Circle> avatarLoader;
        private final Popup popup = new Popup();
        private final VBox list = new VBox(2);
        private final ScrollPane scroll = new ScrollPane(list);
        /** Фон і тінь — окремим шаром: ефект на батьківському вузлі розмиває текст (растеризує весь вміст). */
        private final javafx.scene.layout.Region cardBg = new javafx.scene.layout.Region();
        private final StackPane card = new StackPane(cardBg, scroll);
        private final List<User> shown = new ArrayList<>();
        private int selected = 0;
        private int tokenStart = -1;
        private boolean suppress;

        public Autocomplete(TextInputControl input, Supplier<List<User>> candidates, BiConsumer<User, Circle> avatarLoader) {
            this.input = input;
            this.candidates = candidates;
            this.avatarLoader = avatarLoader;
            popup.setAutoHide(true);
            popup.setHideOnEscape(false);
            scroll.setFitToWidth(true);
            scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
            scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent; -fx-padding: 0;");
            list.setPadding(new Insets(6));
            popup.getContent().add(card);

            input.textProperty().addListener((o, a, b) -> javafx.application.Platform.runLater(this::refresh));
            input.caretPositionProperty().addListener((o, a, b) -> { if (popup.isShowing()) javafx.application.Platform.runLater(this::refresh); });
            input.focusedProperty().addListener((o, a, f) -> { if (!f) hide(); });
            input.addEventFilter(KeyEvent.KEY_PRESSED, this::onKey);
        }

        public boolean isShowing() { return popup.isShowing(); }

        public void hide() {
            tokenStart = -1;
            if (popup.isShowing()) popup.hide();
        }

        private void onKey(KeyEvent e) {
            if (!popup.isShowing() || shown.isEmpty()) return;
            KeyCode k = e.getCode();
            if (k == KeyCode.DOWN) { select(selected + 1); ensureVisible(selected); e.consume(); }
            else if (k == KeyCode.UP) { select(selected - 1); ensureVisible(selected); e.consume(); }
            else if ((k == KeyCode.ENTER && !e.isShiftDown()) || k == KeyCode.TAB) { insert(shown.get(selected)); e.consume(); }
            else if (k == KeyCode.ESCAPE) { hide(); e.consume(); }
        }

        private void refresh() {
            if (suppress) return;
            String text = input.getText();
            if (text == null || text.isEmpty() || !input.isFocused()) { hide(); return; }
            int caret = Math.min(input.getCaretPosition(), text.length());
            Matcher m = TOKEN.matcher(text.substring(0, caret));
            if (!m.find()) { hide(); return; }
            String query = m.group(1).toLowerCase(Locale.ROOT);
            tokenStart = caret - query.length() - 1;

            List<User> pool = candidates.get();
            List<User> res = new ArrayList<>();
            if (pool != null) {
                for (User u : pool) {
                    if (u.getLinkTag() == null || u.getLinkTag().isBlank()) continue;   // без тегу згадати не можна
                    if (rank(u, query) < 3) res.add(u);
                }
            }
            res.sort(Comparator.comparingInt((User u) -> rank(u, query)).thenComparing(u -> u.getLinkTag().toLowerCase(Locale.ROOT)));
            if (res.isEmpty()) { hide(); return; }
            // уже повністю набраний єдиний тег з пробілом не показуємо
            if (res.size() == 1 && res.get(0).getLinkTag().equalsIgnoreCase(query) && text.length() > caret && Character.isWhitespace(text.charAt(caret))) { hide(); return; }
            render(res.size() > 20 ? res.subList(0, 20) : res, query);
        }

        /** 0 — тег починається з запиту, 1 — ім'я починається, 2 — містить, 3 — не підходить. */
        private static int rank(User u, String q) {
            if (q.isEmpty()) return 0;
            String tag = u.getLinkTag().toLowerCase(Locale.ROOT);
            String name = ((u.getFirstName() == null ? "" : u.getFirstName()) + " " + (u.getLastName() == null ? "" : u.getLastName())).toLowerCase(Locale.ROOT).trim();
            if (tag.startsWith(q)) return 0;
            if (name.startsWith(q) || name.contains(" " + q)) return 1;
            if (tag.contains(q) || name.contains(q)) return 2;
            return 3;
        }

        private void render(List<User> users, String query) {
            boolean dark = ThemeManager.getInstance().isDarkMode();
            Color accent = ProfileDecor.parse(ThemeManager.getInstance().getCurrentAccent(), Color.web("#6c5ce7"));
            cardBg.setStyle("-fx-background-color: " + (dark ? "rgba(26,28,46,0.97)" : "rgba(255,255,255,0.98)") + ";"
                    + "-fx-background-radius: 16; -fx-border-radius: 16; -fx-border-width: 1;"
                    + "-fx-border-color: " + (dark ? "rgba(255,255,255,0.10)" : "rgba(0,0,0,0.08)") + ";");
            cardBg.setEffect(new DropShadow(24, Color.rgb(0, 0, 0, dark ? 0.45 : 0.18)));
            BotCommands.stylePopupScroll(popup, scroll, card);
            String text = dark ? "#ffffff" : "#2d3436", muted = dark ? "#9aa3c0" : "#636e72";

            shown.clear();
            shown.addAll(users);
            list.getChildren().clear();
            for (int i = 0; i < users.size(); i++) {
                User u = users.get(i);
                Circle ava = new Circle(15, accent.deriveColor(0, 0.6, 1.1, 0.5));
                Label ini = new Label(initials(u));
                ini.setStyle("-fx-text-fill: white; -fx-font-size: 11px; -fx-font-weight: bold;");
                Circle photo = new Circle(15, Color.TRANSPARENT);
                if (avatarLoader != null && u.getAvatarUrl() != null && !u.getAvatarUrl().isBlank()) avatarLoader.accept(u, photo);
                StackPane avatar = new StackPane(ava, ini, photo);

                String full = ((u.getFirstName() == null ? "" : u.getFirstName()) + " " + (u.getLastName() == null ? "" : u.getLastName())).trim();
                Label name = new Label(full.isEmpty() ? "~" + u.getLinkTag() : full);
                name.setStyle("-fx-text-fill: " + text + "; -fx-font-size: 13px; -fx-font-weight: bold;");
                Label tag = new Label("~" + u.getLinkTag());
                String aura = u.getAuraColor() != null ? u.getAuraColor() : ProfileDecor.hex(accent);
                tag.setStyle("-fx-text-fill: " + aura + "; -fx-font-size: 12px; -fx-font-weight: bold;");
                VBox texts = new VBox(0, name, tag);
                HBox.setHgrow(texts, Priority.ALWAYS);
                HBox row = new HBox(10, avatar, texts);
                row.setAlignment(Pos.CENTER_LEFT);
                row.setPadding(new Insets(5, 10, 5, 8));
                row.setMinHeight(ROW_H - 4);
                row.setCursor(Cursor.HAND);
                final int idx = i;
                row.setOnMouseEntered(e -> highlight(idx));
                row.setOnMouseClicked(e -> insert(u));
                row.getProperties().put("dark", dark);
                list.getChildren().add(row);
            }
            Label hint = new Label(I18n.tr("mention.hint", "↑↓ вибрати · Enter вставити · Esc закрити"));
            hint.setStyle("-fx-text-fill: " + muted + "; -fx-font-size: 10.5px; -fx-padding: 2 8 2 8;");
            list.getChildren().add(hint);
            select(Math.min(selected, users.size() - 1));
            if (selected < 0) select(0);

            double w = Math.round(Math.max(240, Math.min(320, input.getWidth())));
            double h = Math.min(users.size(), MAX_ROWS) * ROW_H + 34;
            card.setPrefSize(w, h);
            card.setMinSize(w, h);
            card.setMaxSize(w, h);
            scroll.setPrefViewportHeight(h - 2);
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

        private void insert(User u) {
            String text = input.getText();
            int caret = Math.min(input.getCaretPosition(), text.length());
            if (tokenStart < 0 || tokenStart > caret) { hide(); return; }
            String before = text.substring(0, tokenStart);
            String after = text.substring(caret);
            String ins = "~" + u.getLinkTag() + (after.startsWith(" ") ? "" : " ");
            suppress = true;
            input.setText(before + ins + after);
            input.positionCaret(before.length() + ins.length() + (after.startsWith(" ") ? 1 : 0));
            suppress = false;
            hide();
        }

        private static String initials(User u) {
            String f = u.getFirstName() != null && !u.getFirstName().isBlank() ? u.getFirstName().substring(0, 1) : "";
            String l = u.getLastName() != null && !u.getLastName().isBlank() ? u.getLastName().substring(0, 1) : "";
            String s = (f + l).toUpperCase();
            return s.isEmpty() ? "~" : s;
        }
    }

    /** Порожній вузол-заглушка (щоб не тягнути Region у виклики). */
    static Region spacer() { return new Region(); }
}
