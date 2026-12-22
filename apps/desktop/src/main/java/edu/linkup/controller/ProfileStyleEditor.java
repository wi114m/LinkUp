package edu.linkup.controller;

import edu.linkup.utils.Squircle;
import edu.linkup.model.ProfileStyle;
import edu.linkup.model.User;
import edu.linkup.utils.LanguageManager;
import edu.linkup.utils.LuIcons;
import edu.linkup.utils.ProfileDecor;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Панель «Оформлення профілю» всередині картки редагування. Попередній перегляд — сама шапка картки
 * (банер з ефектом, аватар з рамкою) і рядок імені вгорі панелі; кожна зміна одразу йде в onPreview.
 */
final class ProfileStyleEditor {

    record Preset(String name, String from, String to) {}

    static final List<Preset> GRADIENTS = List.of(
            new Preset("aurora", "#a29bfe", "#00cec9"),
            new Preset("sunset", "#fd79a8", "#fdcb6e"),
            new Preset("fire", "#ff7675", "#fab1a0"),
            new Preset("ocean", "#74b9ff", "#0984e3"),
            new Preset("mint", "#55efc4", "#00b894"),
            new Preset("candy", "#e84393", "#a29bfe"),
            new Preset("gold", "#f6d365", "#fda085"),
            new Preset("frost", "#dfe6e9", "#81ecec"));

    static final List<String> ACCENTS = List.of("#6c5ce7", "#00b894", "#0984e3", "#e84393", "#e17055", "#fdcb6e", "#00cec9", "#2d3436");

    private final User user;
    private final ProfileStyle style;
    private final Consumer<ProfileStyle> onPreview;

    private final VBox root = new VBox(10);
    private final Label namePreview = new Label();
    private final HBox nameRow = new HBox(6);
    private final VBox linksBox = new VBox(6);
    private final Button saveBtn = new Button();
    private final Button backBtn = new Button();
    private final Label errorLabel = new Label();

    private final List<Runnable> refreshers = new ArrayList<>();

    ProfileStyleEditor(User user, ProfileStyle initial, Consumer<ProfileStyle> onPreview) {
        this.user = user;
        this.style = initial != null ? initial.copy() : new ProfileStyle();
        this.onPreview = onPreview;
        build();
    }

    Node node() { return root; }
    ProfileStyle style() { return style; }
    Button saveButton() { return saveBtn; }
    Button backButton() { return backBtn; }

    void showError(String text) {
        errorLabel.setText(text);
        errorLabel.setVisible(text != null && !text.isBlank());
        errorLabel.setManaged(errorLabel.isVisible());
    }

    private static String tr(String key, String fallback) {
        String v = LanguageManager.getInstance().getString(key);
        return (v == null || v.isBlank() || v.equals(key)) ? fallback : v;
    }

    // ───────────────────────── побудова ─────────────────────────

    private void build() {
        root.getStyleClass().add("ps-root");
        root.setPadding(new Insets(4, 22, 20, 22));

        // Рядок імені (попередній перегляд)
        namePreview.getStyleClass().add("ps-name-preview");
        String full = user.getFullName() == null || user.getFullName().isBlank() ? "LinkUp" : user.getFullName().trim();
        namePreview.setText(full);
        nameRow.setAlignment(Pos.CENTER);
        nameRow.getStyleClass().add("ps-name-row");
        root.getChildren().add(nameRow);


        VBox sections = new VBox(12);
        sections.getChildren().addAll(
                section(tr("profile_style.name_color", "Колір імені"), gradientPicker()),
                section(tr("profile_style.name_font", "Шрифт імені"), fontPicker()),
                section(tr("profile_style.frame", "Рамка аватара"), framePicker()),
                section(tr("profile_style.banner_effect", "Ефект банера"), effectPicker()),
                section(tr("profile_style.emoji_status", "Емодзі-статус"), emojiPicker()),
                section(tr("profile_style.accent", "Акцент картки"), accentPicker()),
                section(tr("profile_style.links", "Посилання в профілі"), linksEditor()));

        Label gifNote = wrapLabel(tr("profile_style.gif_note",
                "Рухомі аватар і банер — обери GIF у полі аватара чи банера."), "ps-note");
        sections.getChildren().add(gifNote);

        ScrollPane scroll = new ScrollPane(sections);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setPrefViewportHeight(360);
        scroll.setMaxHeight(400);
        scroll.getStyleClass().add("ps-scroll");
        root.getChildren().add(scroll);

        errorLabel.getStyleClass().add("ps-error");
        errorLabel.setWrapText(true);
        showError(null);
        root.getChildren().add(errorLabel);

        backBtn.setText(tr("profile_style.back", "Назад"));
        backBtn.getStyleClass().add("ep-ghost-btn");
        Button reset = new Button(tr("profile_style.reset", "Скинути"));
        reset.getStyleClass().add("ep-ghost-btn");
        reset.setOnAction(e -> resetAll());
        saveBtn.setText(tr("profile_style.save", "Зберегти оформлення"));
        saveBtn.getStyleClass().add("ep-primary-btn");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox actions = new HBox(8, reset, sp, backBtn, saveBtn);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.getStyleClass().add("ep-actions");
        root.getChildren().add(actions);

        refreshAll();
    }

    private static Label wrapLabel(String text, String cls) {
        Label l = new Label(text);
        l.setWrapText(true);
        l.getStyleClass().add(cls);
        l.setMinHeight(Region.USE_PREF_SIZE);
        return l;
    }

    private VBox section(String title, Node content) {
        Label t = new Label(title);
        t.getStyleClass().add("ep-caption");
        VBox box = new VBox(7, t, content);
        box.getStyleClass().add("ps-section");
        return box;
    }

    private void changed() {
        refreshAll();
        showError(null);
        onPreview.accept(style);
    }

    private void refreshAll() {
        for (Runnable r : refreshers) r.run();
        // ім'я + емодзі + значок
        ProfileDecor.styleName(namePreview, style, null);
        nameRow.getChildren().setAll(namePreview);
        Color[] pal = ProfileDecor.palette(style, user.getAuraColor());
        Node st = ProfileDecor.emojiStatus(style.getEmojiStatus(), 20, pal[0]);
        if (st != null) nameRow.getChildren().add(st);
    }

    private void resetAll() {
        style.setGradient(null, null);
        style.setNameFont(null);
        style.setFrame(null);
        style.setBannerEffect(null);
        style.setEmojiStatus(null);
        style.setAccent(null);
        style.getLinks().clear();
        rebuildLinks();
        changed();
    }

    // ───────────────────────── чіпи ─────────────────────────

    private StackPane chip(Node content, String tip, Runnable onClick, java.util.function.BooleanSupplier selected) {
        StackPane c = new StackPane(content);
        c.getStyleClass().add("ps-chip");
        if (tip != null) Tooltip.install(c, new Tooltip(tip));
        c.setOnMouseClicked(e -> { onClick.run(); changed(); });
        refreshers.add(() -> {
            c.getStyleClass().remove("ps-on");
            if (selected.getAsBoolean()) c.getStyleClass().add("ps-on");
        });
        return c;
    }

    private Node noneGlyph(double size) {
        StackPane p = LuIcons.icon("close", size);
        p.getStyleClass().add("ps-none-icon");
        return p;
    }

    private FlowPane flow() {
        FlowPane f = new FlowPane(7, 7);
        f.setPrefWrapLength(400);
        return f;
    }

    private Node gradientPicker() {
        FlowPane f = flow();
        f.getChildren().add(chip(noneGlyph(14), tr("profile_style.none", "Без оформлення"),
                () -> style.setGradient(null, null), () -> !style.hasGradient()));
        for (Preset p : GRADIENTS) {
            Region sw = new Region();
            sw.getStyleClass().add("ps-swatch");
            sw.setStyle("-fx-background-color: linear-gradient(to right, " + p.from() + ", " + p.to() + ");");
            f.getChildren().add(chip(sw, null, () -> style.setGradient(p.from(), p.to()),
                    () -> style.hasGradient() && p.from().equalsIgnoreCase(style.getGradientFrom()) && p.to().equalsIgnoreCase(style.getGradientTo())));
        }
        // свій градієнт
        ColorPicker a = new ColorPicker(Color.web("#a29bfe")), b = new ColorPicker(Color.web("#00cec9"));
        for (ColorPicker cp : new ColorPicker[]{a, b}) {
            cp.getStyleClass().addAll("ep-color-picker", "ps-picker");
            cp.setOnAction(e -> { style.setGradient(ProfileDecor.hex(a.getValue()), ProfileDecor.hex(b.getValue())); changed(); });
        }
        if (style.hasGradient()) {
            a.setValue(ProfileDecor.parse(style.getGradientFrom(), a.getValue()));
            b.setValue(ProfileDecor.parse(style.getGradientTo(), b.getValue()));
        }
        Label own = new Label(tr("profile_style.custom", "Свій:"));
        own.getStyleClass().add("ps-mini-caption");
        HBox custom = new HBox(6, own, a, b);
        custom.setAlignment(Pos.CENTER_LEFT);
        custom.getStyleClass().add("ps-custom");
        return new VBox(8, f, custom);
    }

    private Node fontPicker() {
        FlowPane f = flow();
        String[] names = {
                tr("profile_style.font_default", "Звичайний"), tr("profile_style.font_rounded", "Сучасний"),
                tr("profile_style.font_serif", "Класичний"), tr("profile_style.font_mono", "Код"),
                tr("profile_style.font_display", "Футуризм")};
        for (int i = 0; i < ProfileStyle.FONTS.size(); i++) {
            String id = ProfileStyle.FONTS.get(i);
            Label l = new Label(names[i]);
            l.getStyleClass().add("ps-font-sample");
            String fam = ProfileDecor.fontFamily(id);
            if (fam != null) l.setStyle("-fx-font-family: '" + fam + "';");
            StackPane c = chip(l, null, () -> style.setNameFont(id), () -> style.getNameFont().equals(id));
            c.getStyleClass().add("ps-chip-wide");
            f.getChildren().add(c);
        }
        return f;
    }

    private Node framePicker() {
        FlowPane f = flow();
        String[] names = {
                tr("profile_style.none", "Без оформлення"), tr("profile_style.frame_glow", "Сяйво"),
                tr("profile_style.frame_neon", "Неон"), tr("profile_style.frame_rainbow", "Веселка"),
                tr("profile_style.frame_aurora", "Аврора"), tr("profile_style.frame_orbit", "Орбіта"),
                tr("profile_style.frame_pulse", "Пульс")};
        for (int i = 0; i < ProfileStyle.FRAMES.size(); i++) {
            String id = ProfileStyle.FRAMES.get(i);
            StackPane mini = new StackPane();
            mini.setPrefSize(40, 40);
            mini.setMinSize(40, 40);
            mini.setMaxSize(40, 40);
            refreshers.add(() -> {
                Color[] pal = ProfileDecor.palette(style, user.getAuraColor());
                Squircle face = new Squircle(11, pal[0].deriveColor(0, 0.5, 1.2, 0.55));
                Node fr = ProfileDecor.frame(id, 11, pal[0], pal[1]);
                if (fr == null) { mini.getChildren().setAll(face, noneGlyph(10)); return; }
                fr.setScaleX(0.85);
                fr.setScaleY(0.85);
                mini.getChildren().setAll(face, fr);
            });
            f.getChildren().add(chip(mini, names[i], () -> style.setFrame(id), () -> style.getFrame().equals(id)));
        }
        return f;
    }

    private Node effectPicker() {
        FlowPane f = flow();
        String[] names = {
                tr("profile_style.none", "Без оформлення"), tr("profile_style.fx_stars", "Зорі"),
                tr("profile_style.fx_snow", "Сніг"), tr("profile_style.fx_bubbles", "Бульбашки"),
                tr("profile_style.fx_sparkles", "Іскри"), tr("profile_style.fx_aurora", "Північне сяйво")};
        for (int i = 0; i < ProfileStyle.EFFECTS.size(); i++) {
            String id = ProfileStyle.EFFECTS.get(i);
            Node icon = id.equals("none") ? noneGlyph(13) : LuIcons.icon(ProfileDecor.effectIcon(id), 15);
            icon.getStyleClass().add("ps-chip-icon");
            Label l = new Label(names[i], icon);
            l.setGraphicTextGap(6);
            l.getStyleClass().add("ps-chip-label");
            StackPane c = chip(l, null, () -> style.setBannerEffect(id), () -> style.getBannerEffect().equals(id));
            c.getStyleClass().add("ps-chip-wide");
            f.getChildren().add(c);
        }
        return f;
    }

    private Node emojiPicker() {
        FlowPane f = flow();
        f.getChildren().add(chip(noneGlyph(14), tr("profile_style.none", "Без оформлення"),
                () -> style.setEmojiStatus(null), () -> style.getEmojiStatus() == null));
        for (String e : ProfileDecor.statusChoices()) {
            StackPane holder = new StackPane();
            refreshers.add(() -> {
                Node n = ProfileDecor.emojiStatus(e, 22, ProfileDecor.palette(style, user.getAuraColor())[0]);
                holder.getChildren().setAll(n);
            });
            f.getChildren().add(chip(holder, null, () -> style.setEmojiStatus(e), () -> e.equals(style.getEmojiStatus())));
        }
        return f;
    }

    private Node accentPicker() {
        FlowPane f = flow();
        f.getChildren().add(chip(noneGlyph(14), tr("profile_style.accent_aura", "Як аура"),
                () -> style.setAccent(null), () -> style.getAccent() == null));
        for (String c : ACCENTS) {
            Circle dot = new Circle(11, Color.web(c));
            f.getChildren().add(chip(dot, null, () -> style.setAccent(c), () -> c.equalsIgnoreCase(style.getAccent())));
        }
        ColorPicker cp = new ColorPicker(ProfileDecor.parse(style.getAccent(), Color.web("#6c5ce7")));
        cp.getStyleClass().addAll("ep-color-picker", "ps-picker");
        cp.setOnAction(e -> { style.setAccent(ProfileDecor.hex(cp.getValue())); changed(); });
        f.getChildren().add(cp);
        return f;
    }

    // ───────────────────────── посилання ─────────────────────────

    private Node linksEditor() {
        rebuildLinks();
        return linksBox;
    }

    private void rebuildLinks() {
        linksBox.getChildren().clear();
        List<ProfileStyle.Link> links = style.getLinks();
        for (int i = 0; i < links.size(); i++) {
            final int idx = i;
            ProfileStyle.Link l = links.get(i);
            TextField title = new TextField(l.title());
            title.setPromptText(tr("profile_style.link_title", "Назва"));
            title.getStyleClass().add("ep-field");
            title.setPrefWidth(120);
            TextField url = new TextField(l.url());
            url.setPromptText("https://");
            url.getStyleClass().add("ep-field");
            HBox.setHgrow(url, Priority.ALWAYS);
            Runnable commit = () -> {
                String t = title.getText() == null ? "" : title.getText().trim();
                String u = url.getText() == null ? "" : url.getText().trim();
                if (!u.isEmpty() && !u.matches("(?i)^https?://.*")) u = "https://" + u;
                if (idx < links.size()) links.set(idx, new ProfileStyle.Link(t, u));
                onPreview.accept(style);
            };
            title.textProperty().addListener((o, a, b) -> commit.run());
            url.focusedProperty().addListener((o, was, now) -> { if (!now) { commit.run(); url.setText(links.get(idx).url()); } });
            url.textProperty().addListener((o, a, b) -> { if (url.isFocused()) commit.run(); });
            StackPane del = LuIcons.icon("close", 14);
            del.getStyleClass().add("ps-link-del");
            del.setOnMouseClicked(e -> { links.remove(idx); rebuildLinks(); changed(); });
            HBox row = new HBox(6, title, url, del);
            row.setAlignment(Pos.CENTER_LEFT);
            linksBox.getChildren().add(row);
        }
        if (links.size() < ProfileStyle.MAX_LINKS) {
            Button add = new Button(tr("profile_style.add_link", "Додати посилання"), LuIcons.icon("link", 14));
            add.getStyleClass().add("ep-small-btn");
            add.setOnAction(e -> {
                links.add(new ProfileStyle.Link("", ""));
                rebuildLinks();
                // фокус на назву нового рядка
                Node last = linksBox.getChildren().get(Math.max(0, linksBox.getChildren().size() - 2));
                if (last instanceof HBox h && !h.getChildren().isEmpty()) h.getChildren().get(0).requestFocus();
            });
            linksBox.getChildren().add(add);
        }
    }

    /** Порожні посилання перед збереженням прибираємо. */
    void cleanLinks() {
        style.getLinks().removeIf(l -> l.title() == null || l.title().isBlank() || l.url() == null || l.url().isBlank()
                || !l.url().matches("(?i)^https?://[^\\s]+\\.[^\\s]+.*"));
    }
}
