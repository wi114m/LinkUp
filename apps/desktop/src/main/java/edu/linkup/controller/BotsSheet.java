package edu.linkup.controller;

import edu.linkup.utils.BotCommands;
import edu.linkup.utils.EdgeFunctionClient;
import edu.linkup.utils.I18n;
import edu.linkup.utils.LuIcons;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Налаштування → «Мої боти»: створення ботів, конструктор відповідей (без коду) і Bot API (свій код за токеном).
 * Усе зберігається на сервері (функція bots); токен показується лише один раз.
 */
final class BotsSheet {

    static final String API_BASE = "https://xaamrjtilqulkgnyearz.supabase.co/functions/v1/bot-api/";
    private static final String FN = "bots";
    private static final double SCROLL_H = 430;

    private final SettingsSheets.Host host;
    private final VBox body = new VBox(12);
    private Runnable close = () -> {};

    private BotsSheet(SettingsSheets.Host host) {
        this.host = host;
        body.getStyleClass().add("set-body");
    }

    static void open(SettingsSheets.Host host) {
        BotsSheet s = new BotsSheet(host);
        s.showList();
        s.close = host.show(s.body, 480);
    }

    // ───────────────────────── спільне ─────────────────────────

    private static String tr(String k, String f) { return I18n.tr(k, f); }

    private static VBox section(String title) {
        VBox box = new VBox(8);
        box.getStyleClass().add("set-section");
        if (title != null) {
            Label t = new Label(title);
            t.getStyleClass().add("set-section-title");
            box.getChildren().add(t);
        }
        return box;
    }

    private static Label text(String s, String cls) {
        Label l = new Label(s);
        l.getStyleClass().add(cls);
        l.setWrapText(true);
        l.setMinHeight(Region.USE_PREF_SIZE);
        return l;
    }

    private static Button button(String text, String cls, Runnable action) {
        Button b = new Button(text);
        b.getStyleClass().add(cls);
        b.setOnAction(e -> action.run());
        return b;
    }

    private static TextField field(String value, String prompt) {
        TextField f = new TextField(value == null ? "" : value);
        f.setPromptText(prompt);
        f.getStyleClass().add("lu-dialog-search");
        return f;
    }

    private static TextArea area(String value, String prompt, int rows) {
        TextArea a = new TextArea(value == null ? "" : value);
        a.setPromptText(prompt);
        a.setWrapText(true);
        a.setPrefRowCount(rows);
        a.getStyleClass().add("set-area");
        return a;
    }

    private static CheckBox check(String text, boolean value) {
        CheckBox c = new CheckBox(text);
        c.getStyleClass().add("lu-dialog-check");
        c.setWrapText(true);
        c.setSelected(value);
        return c;
    }

    private static Label fieldLabel(String s) {
        Label l = new Label(s);
        l.getStyleClass().add("set-row-title");
        return l;
    }

    private static Node robotChip(double size, String cls) {
        StackPane p = new StackPane(BotCommands.robotIcon(size * 0.55, Color.WHITE));
        p.getStyleClass().addAll("set-chip", cls);
        p.setMinSize(size, size);
        p.setMaxSize(size, size);
        return p;
    }

    private static Node iconChip(String icon, String cls, double size) {
        StackPane p = new StackPane(LuIcons.icon(icon, size * 0.5, Color.WHITE));
        p.getStyleClass().addAll("set-chip", cls);
        p.setMinSize(size, size);
        p.setMaxSize(size, size);
        return p;
    }

    private static Region grow() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    private static ScrollPane scroll(VBox content) {
        ScrollPane sp = new ScrollPane(content);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sp.setPrefViewportHeight(SCROLL_H);
        sp.setMinViewportHeight(SCROLL_H);
        sp.getStyleClass().addAll("lu-dialog-scroll", "set-scroll");
        return sp;
    }

    private static void copy(String s) {
        ClipboardContent c = new ClipboardContent();
        c.putString(s);
        Clipboard.getSystemClipboard().setContent(c);
    }

    interface Call { Map<String, Object> run() throws Exception; }

    /** Запит у фоні; результат або помилка — у потоці JavaFX. */
    private void call(Call work, Consumer<Map<String, Object>> ok, Consumer<String> fail) {
        Thread t = new Thread(() -> {
            try {
                Map<String, Object> r = work.run();
                Platform.runLater(() -> ok.accept(r));
            } catch (Exception e) {
                String msg = e.getMessage() == null ? "" : e.getMessage();
                Platform.runLater(() -> fail.accept(msg));
            }
        }, "bots-sheet");
        t.setDaemon(true);
        t.start();
    }

    private static String errorText(String code) {
        return switch (code) {
            case "TAG_TAKEN" -> tr("bots.err_tag_taken", "Цей тег уже зайнятий");
            case "BAD_TAG" -> tr("bots.err_tag_bad", "Тег: 2–32 символи — літери, цифри, «_», «.», «-»");
            case "TAG_MUST_END_WITH_BOT" -> tr("bots.err_tag_bot", "Тег бота має закінчуватися на «bot», наприклад weather_bot");
            case "TOO_MANY_BOTS" -> tr("bots.err_too_many", "Можна мати до 20 ботів");
            case "Webhook must use https" -> tr("bots.err_https", "Webhook має бути https://");
            case "Webhook host must be public", "Webhook host does not resolve" ->
                    tr("bots.err_public", "Webhook має вести на публічну адресу в інтернеті");
            default -> code.startsWith("Edge Function") || code.isBlank() || code.contains("Internal")
                    ? tr("bots.err_generic", "Не вдалося зберегти. Перевірте з'єднання й спробуйте ще раз.")
                    : code;
        };
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> maps(Object o) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (o instanceof List<?> l) for (Object x : l) if (x instanceof Map<?, ?> m) out.add((Map<String, Object>) m);
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return o instanceof Map<?, ?> m ? (Map<String, Object>) m : new LinkedHashMap<>();
    }

    private static String s(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v == null ? null : v.toString();
    }

    private static boolean b(Map<String, Object> m, String k) { return Boolean.TRUE.equals(m.get(k)); }

    private HBox header(String title, String subtitle, Runnable back) {
        HBox head = new HBox(12);
        head.setAlignment(Pos.CENTER_LEFT);
        if (back != null) {
            Button bb = button("←", "set-mini-btn", back);
            bb.setStyle("-fx-font-size: 14px; -fx-padding: 4 11;");
            head.getChildren().add(bb);
        }
        head.getChildren().add(robotChip(42, "set-chip-accent"));
        Label t = new Label(title);
        t.getStyleClass().add("prem-title");
        VBox texts = new VBox(1, t);
        if (subtitle != null) texts.getChildren().add(text(subtitle, "set-muted"));
        HBox.setHgrow(texts, Priority.ALWAYS);
        head.getChildren().add(texts);
        return head;
    }

    // ═════════════════════════ СПИСОК ═════════════════════════

    private void showList() {
        VBox listBox = section(tr("bots.my_bots", "Мої боти"));
        listBox.getChildren().add(text(tr("bots.loading", "Завантаження…"), "set-muted"));

        VBox safety = section(tr("bots.safety_title", "Безпека"));
        safety.getChildren().addAll(
                text("• " + tr("bots.safety_1", "Токен показується лише раз; на сервері зберігається тільки його відбиток."), "set-muted"),
                text("• " + tr("bots.safety_2", "Бот бачить лише нові повідомлення в чатах, куди його додали. У групах — тільки /команди, згадки ~бота й відповіді йому."), "set-muted"),
                text("• " + tr("bots.safety_3", "Секретні чати й пошта користувачів ботам недоступні. Писати першим бот не може."), "set-muted"),
                text("• " + tr("bots.safety_4", "Ліміти на повідомлення, webhook — лише https на публічну адресу."), "set-muted"));

        Button create = button(tr("bots.create", "Створити бота"), "lu-dialog-primary", this::showCreate);
        create.setMaxWidth(Double.MAX_VALUE);

        VBox content = new VBox(12, listBox, create, safety);
        body.getChildren().setAll(
                header(tr("bots.title", "Мої боти"), tr("bots.subtitle", "Боти без коду в конструкторі або зі своїм кодом через Bot API"), null),
                scroll(content));

        call(() -> EdgeFunctionClient.action(FN, "list"), r -> {
            List<Map<String, Object>> bots = maps(r.get("bots"));
            listBox.getChildren().remove(1, listBox.getChildren().size());
            if (bots.isEmpty()) {
                listBox.getChildren().add(text(tr("bots.empty", "У вас ще немає ботів. Створіть першого — це займе хвилину."), "set-muted"));
            }
            for (Map<String, Object> bot : bots) listBox.getChildren().add(botRow(bot));
        }, err -> {
            listBox.getChildren().remove(1, listBox.getChildren().size());
            listBox.getChildren().add(text(tr("bots.err_load", "Не вдалося завантажити ботів. Можливо, сервер ще не оновлено."), "set-error"));
        });
    }

    private Node botRow(Map<String, Object> bot) {
        Label name = new Label(s(bot, "name"));
        name.getStyleClass().add("set-row-title");
        Label tag = new Label("~" + s(bot, "tag"));
        tag.getStyleClass().add("set-row-value");
        List<String> modes = new ArrayList<>();
        if (!b(bot, "enabled")) modes.add(tr("bots.state_off", "вимкнено"));
        else {
            if (b(bot, "useBuilder")) modes.add(tr("bots.state_builder", "конструктор"));
            if (s(bot, "webhookUrl") != null) modes.add("webhook");
            else if (s(bot, "lastApiAt") != null) modes.add("API");
        }
        Label state = text(String.join(" · ", modes), "set-muted");
        VBox texts = new VBox(1, name, new HBox(8, tag, state));
        HBox row = new HBox(12, robotChip(36, b(bot, "enabled") ? "set-chip-accent" : "set-chip-gray"), texts, grow(),
                new Label("›"));
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("lu-pick-row");
        row.setOnMouseClicked(e -> showEditor(bot, 0));
        return row;
    }

    // ═════════════════════════ СТВОРЕННЯ ═════════════════════════

    private void showCreate() {
        TextField name = field("", tr("bots.name_prompt", "Назва, наприклад «Погода»"));
        TextField tag = field("", tr("bots.tag_prompt", "тег, наприклад weather_bot"));
        TextField about = field("", tr("bots.about_prompt", "Коротко про бота (необов'язково)"));
        Label err = text("", "set-error");
        err.setManaged(false);
        err.setVisible(false);

        Button create = button(tr("bots.create_btn", "Створити"), "lu-dialog-primary", () -> {});
        create.setOnAction(e -> {
            create.setDisable(true);
            err.setVisible(false);
            err.setManaged(false);
            call(() -> EdgeFunctionClient.action(FN, "create", "name", name.getText().trim(),
                            "tag", tag.getText().trim().replaceFirst("^~", ""), "about", about.getText().trim()),
                    r -> showToken(s(r, "token"), true, () -> showEditor(map(r.get("bot")), 0)),
                    msg -> {
                        create.setDisable(false);
                        err.setText(errorText(msg));
                        err.setVisible(true);
                        err.setManaged(true);
                    });
        });
        Button cancel = button(tr("common.cancel", "Скасувати"), "lu-dialog-ghost", this::showList);
        HBox actions = new HBox(8, create, cancel);

        VBox form = section(null);
        form.getChildren().addAll(
                fieldLabel(tr("bots.name", "Назва")), name,
                fieldLabel(tr("bots.tag", "Тег (~)")), tag,
                text(tr("bots.tag_hint", "Тег має закінчуватися на «bot». За ним бота знаходять і згадують: ~weather_bot"), "set-muted"),
                fieldLabel(tr("bots.about", "Про бота")), about,
                err, actions);
        body.getChildren().setAll(header(tr("bots.new", "Новий бот"), null, this::showList), scroll(new VBox(12, form)));
        Platform.runLater(name::requestFocus);
    }

    // ═════════════════════════ ТОКЕН ═════════════════════════

    private void showToken(String token, boolean created, Runnable done) {
        TextField tf = field(token, "");
        tf.setEditable(false);
        tf.setStyle("-fx-font-family: 'Consolas', 'Menlo', monospace; -fx-font-size: 12px;");
        Button copyBtn = button(tr("bots.copy", "Копіювати"), "lu-dialog-ghost", () -> {});
        copyBtn.setOnAction(e -> {
            copy(token);
            copyBtn.setText(tr("bots.copied", "Скопійовано ✓"));
        });
        Button ok = button(tr("bots.token_saved", "Я зберіг токен"), "lu-dialog-primary", done);

        VBox box = section(null);
        HBox top = new HBox(10, iconChip("key", "set-chip-accent", 34),
                new VBox(1, fieldLabel(created ? tr("bots.created", "Бота створено!") : tr("bots.token_new", "Новий токен")),
                        text(tr("bots.token_once", "Збережіть токен зараз — більше ми його не покажемо."), "set-muted")));
        top.setAlignment(Pos.CENTER_LEFT);
        box.getChildren().addAll(top, tf, new HBox(8, copyBtn), text(
                tr("bots.token_warn", "Хто має токен, той керує ботом. Не публікуйте його й не вставляйте в код, який бачать інші. Якщо токен витік — згенеруйте новий: старий одразу перестане працювати."),
                "set-muted"), ok);
        body.getChildren().setAll(header(tr("bots.token_title", "Токен бота"), null, null), scroll(new VBox(12, box)));
    }

    // ═════════════════════════ РЕДАКТОР ═════════════════════════

    private void showEditor(Map<String, Object> bot, int tab) {
        String[] titles = {tr("bots.tab_main", "Основне"), tr("bots.tab_builder", "Конструктор"), tr("bots.tab_api", "Bot API")};
        HBox tabs = new HBox(6);
        VBox content = new VBox(12);
        for (int i = 0; i < titles.length; i++) {
            final int idx = i;
            Button t = button(titles[i], i == tab ? "lu-dialog-primary" : "lu-dialog-ghost", () -> showEditor(bot, idx));
            t.setStyle("-fx-padding: 7 14;");
            tabs.getChildren().add(t);
        }
        switch (tab) {
            case 1 -> builderTab(bot, content);
            case 2 -> apiTab(bot, content);
            default -> mainTab(bot, content);
        }
        body.getChildren().setAll(header(s(bot, "name"), "~" + s(bot, "tag"), this::showList), tabs, scroll(content));
    }

    /** Зберегти зміни (update) і перемалювати вкладку. */
    private void save(Map<String, Object> bot, int tab, Button btn, Label err, Object... kv) {
        btn.setDisable(true);
        if (err != null) { err.setVisible(false); err.setManaged(false); }
        Object[] args = new Object[kv.length + 2];
        args[0] = "botId";
        args[1] = s(bot, "id");
        System.arraycopy(kv, 0, args, 2, kv.length);
        call(() -> EdgeFunctionClient.action(FN, "update", args), r -> {
            BotCommands.invalidate(s(bot, "id"));
            host.toast(tr("bots.saved", "Збережено"));
            showEditor(map(r.get("bot")), tab);
        }, msg -> {
            btn.setDisable(false);
            if (err != null) {
                err.setText(errorText(msg));
                err.setVisible(true);
                err.setManaged(true);
            } else host.toast(errorText(msg));
        });
    }

    private static Label errLabel() {
        Label l = text("", "set-error");
        l.setVisible(false);
        l.setManaged(false);
        return l;
    }

    // ── Основне ──
    private void mainTab(Map<String, Object> bot, VBox content) {
        TextField name = field(s(bot, "name"), tr("bots.name", "Назва"));
        TextField about = field(s(bot, "about"), tr("bots.about_prompt", "Коротко про бота (необов'язково)"));
        TextArea desc = area(s(bot, "description"), tr("bots.desc_prompt", "Що вміє бот — це побачать у порожньому чаті перед «Почати»"), 3);
        CheckBox enabled = check(tr("bots.enabled", "Бот увімкнений"), b(bot, "enabled"));
        CheckBox privacy = check(tr("bots.privacy", "Режим приватності: у групах бот отримує лише /команди, згадки ~бота й відповіді йому"), b(bot, "privacy"));
        Label err = errLabel();
        Button saveBtn = button(tr("bots.save", "Зберегти"), "lu-dialog-primary", () -> {});
        saveBtn.setOnAction(e -> save(bot, 0, saveBtn, err,
                "name", name.getText().trim(), "about", about.getText().trim(), "description", desc.getText().trim(),
                "enabled", enabled.isSelected(), "privacy", privacy.isSelected()));

        VBox form = section(null);
        form.getChildren().addAll(fieldLabel(tr("bots.name", "Назва")), name, fieldLabel(tr("bots.about", "Про бота")), about,
                fieldLabel(tr("bots.desc", "Опис")), desc, enabled, privacy, err, saveBtn);

        Button openChat = button(tr("bots.open_chat", "Відкрити чат із ботом"), "lu-dialog-ghost", () -> {});
        openChat.setOnAction(e -> {
            openChat.setDisable(true);
            call(() -> EdgeFunctionClient.action(FN, "start", "botId", s(bot, "id")), r -> {
                close.run();
                host.openChat(s(r, "chatId"));
            }, msg -> { openChat.setDisable(false); host.toast(errorText(msg)); });
        });
        Label groupsHint = text(tr("bots.groups_hint", "Щоб додати бота в групу, відкрийте групу → «Додати учасників» і знайдіть ~") + s(bot, "tag"), "set-muted");
        VBox use = section(tr("bots.use", "Використання"));
        use.getChildren().addAll(openChat, groupsHint);

        Button del = button(tr("bots.delete", "Видалити бота"), "lu-dialog-ghost", () -> {});
        del.setOnAction(e -> {
            if (!"confirm".equals(del.getUserData())) {
                del.setUserData("confirm");
                del.getStyleClass().setAll("button", "lu-dialog-danger");
                del.setText(tr("bots.delete_confirm", "Точно видалити? Бот зникне з усіх чатів"));
                return;
            }
            del.setDisable(true);
            call(() -> EdgeFunctionClient.action(FN, "delete", "botId", s(bot, "id")), r -> {
                BotCommands.invalidate(s(bot, "id"));
                host.toast(tr("bots.deleted", "Бота видалено"));
                showList();
            }, msg -> { del.setDisable(false); host.toast(errorText(msg)); });
        });
        VBox danger = section(null);
        danger.getChildren().add(del);
        content.getChildren().addAll(form, use, danger);
    }

    // ── Конструктор ──
    private record CmdRow(TextField cmd, TextField desc, TextArea reply, TextArea buttons, Node node) {}
    private record KwRow(TextField match, ChoiceBox<String> mode, TextArea reply, TextArea buttons, Node node) {}

    private static final List<String> KW_MODES = List.of("contains", "exact", "starts");

    private static String modeLabel(String m) {
        return switch (m) {
            case "exact" -> tr("bots.kw_mode_exact", "дорівнює");
            case "starts" -> tr("bots.kw_mode_starts", "починається з");
            default -> tr("bots.kw_mode_contains", "містить");
        };
    }

    /** Поле «Кнопки» під відповіддю (згорнуте, поки порожнє). */
    private static TextArea buttonsArea(String value) {
        TextArea a = area(value, tr("bots.buttons_prompt", "Кнопки (необов'язково): Погода -> /weather | Сайт -> https://…"), 1);
        a.setStyle("-fx-font-size: 12px;");
        return a;
    }

    private void builderTab(Map<String, Object> bot, VBox content) {
        Map<String, Object> rules = map(bot.get("rules"));
        CheckBox use = check(tr("bots.use_builder", "Відповідати за правилами конструктора"), b(bot, "useBuilder"));
        TextArea start = area(s(rules, "start"), tr("bots.start_prompt", "Привітання на /start, наприклад: Привіт, {name}! Я вмію…"), 3);
        TextArea startButtons = buttonsArea(s(rules, "start_buttons"));
        TextArea fallback = area(s(rules, "fallback"), tr("bots.fallback_prompt", "Якщо нічого не підійшло (лише в особистому чаті). Порожньо — мовчати."), 2);
        TextArea fallbackButtons = buttonsArea(s(rules, "fallback_buttons"));

        // Команди: меню «/» (commands) + відповіді конструктора (rules.commands)
        Map<String, Map<String, Object>> replies = new LinkedHashMap<>();
        for (Map<String, Object> c : maps(rules.get("commands"))) replies.put(s(c, "command"), c);
        Map<String, String> descs = new LinkedHashMap<>();
        for (Map<String, Object> c : maps(bot.get("commands"))) descs.put(s(c, "command"), s(c, "description"));
        List<String> names = new ArrayList<>(descs.keySet());
        for (String k : replies.keySet()) if (!names.contains(k)) names.add(k);
        names.remove("start");

        VBox cmdBox = new VBox(8);
        List<CmdRow> cmdRows = new ArrayList<>();
        Consumer<String[]> addCmd = v -> {
            TextField c = field(v[0], "command");
            c.setPrefWidth(130);
            c.setMinWidth(130);
            TextField d = field(v[1], tr("bots.cmd_desc", "Опис у меню"));
            HBox.setHgrow(d, Priority.ALWAYS);
            TextArea r = area(v[2], tr("bots.cmd_reply", "Відповідь (порожньо — обробляє ваш код)"), 2);
            TextArea btns = buttonsArea(v[3]);
            Label slash = new Label("/");
            slash.getStyleClass().add("set-row-value");
            VBox node = new VBox(6);
            Button rm = button("✕", "set-mini-btn", () -> {});
            HBox line = new HBox(6, slash, c, d, rm);
            line.setAlignment(Pos.CENTER_LEFT);
            node.getChildren().addAll(line, r, btns);
            node.setPadding(new Insets(0, 0, 6, 0));
            CmdRow row = new CmdRow(c, d, r, btns, node);
            rm.setOnAction(e -> { cmdRows.remove(row); cmdBox.getChildren().remove(node); });
            cmdRows.add(row);
            cmdBox.getChildren().add(node);
        };
        for (String n : names) {
            Map<String, Object> rr = replies.getOrDefault(n, Map.of());
            addCmd.accept(new String[]{n, descs.getOrDefault(n, ""), s(rr, "reply"), s(rr, "buttons")});
        }

        VBox kwBox = new VBox(8);
        List<KwRow> kwRows = new ArrayList<>();
        Consumer<String[]> addKw = v -> {
            TextField m = field(v[0], tr("bots.kw_match", "Слово або фраза"));
            HBox.setHgrow(m, Priority.ALWAYS);
            ChoiceBox<String> mode = new ChoiceBox<>(javafx.collections.FXCollections.observableArrayList(KW_MODES));
            mode.setConverter(new javafx.util.StringConverter<>() {
                @Override public String toString(String o) { return o == null ? "" : modeLabel(o); }
                @Override public String fromString(String str) { return str; }
            });
            mode.setValue(KW_MODES.contains(v[2]) ? v[2] : "contains");
            TextArea r = area(v[1], tr("bots.kw_reply", "Відповідь"), 2);
            TextArea btns = buttonsArea(v[3]);
            Button rm = button("✕", "set-mini-btn", () -> {});
            HBox line = new HBox(6, mode, m, rm);
            line.setAlignment(Pos.CENTER_LEFT);
            VBox node = new VBox(6, line, r, btns);
            node.setPadding(new Insets(0, 0, 6, 0));
            KwRow row = new KwRow(m, mode, r, btns, node);
            rm.setOnAction(e -> { kwRows.remove(row); kwBox.getChildren().remove(node); });
            kwRows.add(row);
            kwBox.getChildren().add(node);
        };
        for (Map<String, Object> k : maps(rules.get("keywords"))) {
            String mode = s(k, "mode") != null ? s(k, "mode") : b(k, "exact") ? "exact" : "contains";
            addKw.accept(new String[]{s(k, "match"), s(k, "reply"), mode, s(k, "buttons")});
        }

        Label err = errLabel();
        Button saveBtn = button(tr("bots.save", "Зберегти"), "lu-dialog-primary", () -> {});
        saveBtn.setOnAction(e -> {
            List<Map<String, Object>> menu = new ArrayList<>();
            List<Map<String, Object>> ruleCmds = new ArrayList<>();
            menu.add(Map.of("command", "start", "description", descs.getOrDefault("start", tr("bots.start_desc", "Почати"))));
            for (CmdRow r : cmdRows) {
                String c = r.cmd().getText().trim().replaceFirst("^/", "").toLowerCase();
                if (c.isEmpty()) continue;
                menu.add(Map.of("command", c, "description", r.desc().getText().trim()));
                if (!r.reply().getText().isBlank()) {
                    ruleCmds.add(Map.of("command", c, "reply", r.reply().getText().trim(), "buttons", r.buttons().getText().trim()));
                }
            }
            List<Map<String, Object>> kws = new ArrayList<>();
            for (KwRow r : kwRows) {
                if (r.match().getText().isBlank() || r.reply().getText().isBlank()) continue;
                kws.add(Map.of("match", r.match().getText().trim(), "reply", r.reply().getText().trim(),
                        "mode", r.mode().getValue(), "buttons", r.buttons().getText().trim()));
            }
            Map<String, Object> newRules = new LinkedHashMap<>();
            newRules.put("start", start.getText().trim());
            newRules.put("start_buttons", startButtons.getText().trim());
            newRules.put("fallback", fallback.getText().trim());
            newRules.put("fallback_buttons", fallbackButtons.getText().trim());
            newRules.put("commands", ruleCmds);
            newRules.put("keywords", kws);
            save(bot, 1, saveBtn, err, "useBuilder", use.isSelected(), "commands", menu, "rules", newRules);
        });

        VBox head = section(null);
        head.getChildren().addAll(use, text(tr("bots.builder_hint",
                "Конструктор відповідає сам, без сервера й коду. У тексті можна писати {name} — ім'я співрозмовника, {tag} — його ~тег, {bot} — назву бота. Поки ваш код (Bot API) на зв'язку, конструктор мовчить, щоб не було подвійних відповідей, і знову вмикається, коли код зупинено."), "set-muted"));
        VBox tips = section(tr("bots.tips_section", "Підказки"));
        tips.getChildren().addAll(
                text("• " + tr("bots.tip_vars", "Змінні: {name}, {tag}, {bot}, {args} — текст після команди (/weather Київ → «Київ»), {text} — усе повідомлення, {date}, {time}."), "set-muted"),
                text("• " + tr("bots.tip_variants", "Кілька варіантів відповіді розділіть рядком «---» — бот вибиратиме випадковий."), "set-muted"),
                text("• " + tr("bots.tip_buttons", "Кнопки: кожен рядок — ряд кнопок, кнопки в ряду через «|». «Текст -> /команда» запускає правило команди, «Текст -> слово» — правило ключового слова, «Текст -> https://…» відкриває посилання."), "set-muted"));
        VBox startBox = section(tr("bots.start_section", "Привітання (/start)"));
        startBox.getChildren().addAll(start, startButtons);
        VBox cmds = section(tr("bots.commands_section", "Команди"));
        cmds.getChildren().addAll(cmdBox, button(tr("bots.add_command", "+ Команда"), "set-mini-btn", () -> addCmd.accept(new String[]{"", "", "", ""})));
        VBox kw = section(tr("bots.keywords_section", "Ключові слова"));
        kw.getChildren().addAll(text(tr("bots.keywords_hint2", "Відповідь, якщо повідомлення містить слово, дорівнює йому або починається з нього."), "set-muted"),
                kwBox, button(tr("bots.add_keyword", "+ Слово"), "set-mini-btn", () -> addKw.accept(new String[]{"", "", "contains", ""})));
        VBox fb = section(tr("bots.fallback_section", "Інакше"));
        fb.getChildren().addAll(fallback, fallbackButtons);
        content.getChildren().addAll(head, tips, startBox, cmds, kw, fb, err, saveBtn);
    }

    // ── Bot API ──
    private void apiTab(Map<String, Object> bot, VBox content) {
        // Токен
        VBox tokenBox = section(tr("bots.token_section", "Токен"));
        Label hint = new Label("••••••••" + (s(bot, "tokenHint") == null ? "" : s(bot, "tokenHint")));
        hint.getStyleClass().add("set-row-text");
        hint.setStyle("-fx-font-family: 'Consolas', 'Menlo', monospace;");
        Button regen = button(tr("bots.regen", "Згенерувати новий"), "set-mini-btn", () -> {});
        regen.setOnAction(e -> {
            if (!"confirm".equals(regen.getUserData())) {
                regen.setUserData("confirm");
                regen.setText(tr("bots.regen_confirm", "Старий перестане працювати. Точно?"));
                return;
            }
            regen.setDisable(true);
            call(() -> EdgeFunctionClient.action(FN, "token", "botId", s(bot, "id")),
                    r -> showToken(s(r, "token"), false, () -> showEditor(bot, 2)),
                    msg -> { regen.setDisable(false); host.toast(errorText(msg)); });
        });
        HBox tokenLine = new HBox(10, hint, grow(), regen);
        tokenLine.setAlignment(Pos.CENTER_LEFT);
        tokenBox.getChildren().addAll(tokenLine,
                text(tr("bots.token_hint", "Повний токен показується лише при створенні. Загубили — згенеруйте новий."), "set-muted"));

        // Адреса API
        VBox endpoint = section(tr("bots.endpoint", "Адреса API"));
        Label url = new Label(API_BASE + "<method>");
        url.getStyleClass().add("set-row-text");
        url.setStyle("-fx-font-family: 'Consolas', 'Menlo', monospace; -fx-font-size: 11.5px;");
        url.setWrapText(true);
        Button copyUrl = button(tr("bots.copy", "Копіювати"), "set-mini-btn", () -> { copy(API_BASE); host.toast(tr("bots.copied", "Скопійовано ✓")); });
        endpoint.getChildren().addAll(new HBox(10, url, grow(), copyUrl), text(tr("bots.endpoint_hint2", "Заголовок Authorization: Bot <токен>. Методи: getMe, getUpdates, sendMessage, editMessageText, editMessageReplyMarkup, deleteMessage, answerCallbackQuery, getChat, setMyCommands, getMyCommands, setWebhook, deleteWebhook, getWebhookInfo. Кнопки: reply_markup = {\"inline_keyboard\": [[{\"text\": \"Так\", \"callback_data\": \"yes\"}]]}."), "set-muted"));

        // Webhook
        VBox hook = section(tr("bots.webhook", "WEBHOOK"));
        TextField hookUrl = field(s(bot, "webhookUrl"), "https://example.com/linkup-bot");
        TextField hookSecret = field("", b(bot, "webhookSecretSet")
                ? tr("bots.secret_set", "Секрет задано — введіть новий, щоб змінити")
                : tr("bots.secret_prompt", "Секрет (необов'язково, 8–128 символів)"));
        Label err = errLabel();
        Button saveHook = button(tr("bots.save", "Зберегти"), "lu-dialog-primary", () -> {});
        saveHook.setOnAction(e -> {
            List<Object> kv = new ArrayList<>(List.of("webhookUrl", hookUrl.getText().trim()));
            if (hookUrl.getText().isBlank()) { kv.add("webhookSecret"); kv.add(""); }   // вимкнули webhook — секрет теж
            else if (!hookSecret.getText().isBlank()) { kv.add("webhookSecret"); kv.add(hookSecret.getText().trim()); }
            save(bot, 2, saveHook, err, kv.toArray());
        });
        hook.getChildren().addAll(text(tr("bots.webhook_hint",
                "Без webhook ваш код забирає події через getUpdates. З webhook — LinkUp сам надсилає POST з подією на вашу адресу (лише https, таймаут 5 с), а секрет приходить у заголовку X-LinkUp-Bot-Secret."), "set-muted"),
                hookUrl, hookSecret, err, saveHook);
        if (s(bot, "webhookError") != null) {
            hook.getChildren().add(text(tr("bots.webhook_error", "Остання помилка доставки: ") + s(bot, "webhookError"), "set-error"));
        }
        Object pending = bot.get("pendingUpdates");
        if (pending instanceof Number n && n.intValue() > 0) {
            hook.getChildren().add(text(I18n.f("bots.pending", "Подій у черзі: {0}", n.intValue()), "set-muted"));
        }

        // Приклади
        VBox examples = section(tr("bots.examples", "Приклад"));
        String py = """
                # pip install requests
                import requests, time
                TOKEN = "ВАШ_ТОКЕН"
                API = "%s"
                H = {"Authorization": "Bot " + TOKEN}

                offset = 0
                while True:
                    r = requests.post(API + "getUpdates", json={"offset": offset, "timeout": 25}, headers=H, timeout=35).json()
                    for u in r.get("result", []):
                        offset = u["update_id"] + 1
                        m = u["message"]
                        requests.post(API + "sendMessage", headers=H, json={
                            "chat_id": m["chat"]["id"],
                            "text": "Ви написали: " + m["text"],
                            "reply_to_message_id": m["message_id"]})
                """.formatted(API_BASE);
        TextArea code = area(py, "", 12);
        code.setEditable(false);
        code.setStyle("-fx-font-family: 'Consolas', 'Menlo', monospace; -fx-font-size: 11.5px;");
        String curl = "curl -H \"Authorization: Bot <токен>\" " + API_BASE + "getMe";
        Button copyPy = button(tr("bots.copy_python", "Копіювати Python"), "set-mini-btn", () -> { copy(py); host.toast(tr("bots.copied", "Скопійовано ✓")); });
        Button copyCurl = button(tr("bots.copy_curl", "Копіювати curl"), "set-mini-btn", () -> { copy(curl); host.toast(tr("bots.copied", "Скопійовано ✓")); });
        examples.getChildren().addAll(code, new HBox(8, copyPy, copyCurl));

        content.getChildren().addAll(tokenBox, endpoint, hook, examples);
    }
}
