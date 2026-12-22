package edu.linkup.utils;

import edu.linkup.model.StickerPack;
import edu.linkup.model.StickerPack.Sticker;
import javafx.animation.PauseTransition;
import javafx.animation.ScaleTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import javafx.util.Duration;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Панель стікерів як у Telegram: угорі вкладки (нещодавні + мої набори), нижче — сітка стікерів
 * вибраного набору. Пошук наборів, перегляд і додавання набору, створення власного набору.
 * Бібліотека показується одразу з локального кешу, сервер лише оновлює її.
 */
public class StickerPanel extends VBox {

    /** Що панель бере в головного вікна. */
    public interface Host {
        /** Надіслати стікер у відкритий чат. false — чат не відкрито. */
        boolean send(Sticker sticker);
        void toast(String text);
        /** Скляне модальне вікно; повертає «закрити». */
        Runnable sheet(VBox body, double width);
        Window window();
    }

    private static final String RECENT = "__recent";
    private static final String ICON_CLOCK = "M12 2.25A9.75 9.75 0 1 0 21.75 12A9.76 9.76 0 0 0 12 2.25ZM12 20.25A8.25 8.25 0 1 1 20.25 12A8.26 8.26 0 0 1 12 20.25ZM18 12A0.75 0.75 0 0 1 17.25 12.75L12 12.75A0.75 0.75 0 0 1 11.25 12L11.25 6.75A0.75 0.75 0 0 1 12.75 6.75L12.75 11.25L17.25 11.25A0.75 0.75 0 0 1 18 12Z";
    private static final String ICON_SEARCH = "M21.53 20.47L16.84 15.78A8.26 8.26 0 1 0 15.78 16.84L20.47 21.53A0.75 0.75 0 0 0 21.53 20.47ZM3.75 10.5A6.75 6.75 0 1 1 10.5 17.25A6.76 6.76 0 0 1 3.75 10.5Z";
    private static final String ICON_PLUS = "M21 12A0.75 0.75 0 0 1 20.25 12.75L12.75 12.75L12.75 20.25A0.75 0.75 0 0 1 11.25 20.25L11.25 12.75L3.75 12.75A0.75 0.75 0 0 1 3.75 11.25L11.25 11.25L11.25 3.75A0.75 0.75 0 0 1 12.75 3.75L12.75 11.25L20.25 11.25A0.75 0.75 0 0 1 21 12Z";
    private static final String ICON_MORE = "M12 13.5A1.5 1.5 0 1 1 13.5 12A1.5 1.5 0 0 1 12 13.5ZM13.5 5.62A1.5 1.5 0 1 0 12 7.12A1.5 1.5 0 0 0 13.5 5.62ZM13.5 18.38A1.5 1.5 0 1 0 12 19.88A1.5 1.5 0 0 0 13.5 18.38Z";

    private final Host host;
    private final HBox tabs = new HBox(4);
    private final ScrollPane tabsScroll = new ScrollPane(tabs);
    private final VBox content = new VBox(8);
    private final ScrollPane contentScroll = new ScrollPane(content);
    private final Label status = new Label();
    /** Прев'ю стікерів (LRU): без межі кеш ріс з кожним переглянутим набором. */
    private static final int IMAGE_CACHE_LIMIT = 300;
    private final Map<String, Image> imageCache = new LinkedHashMap<>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Image> eldest) {
            return size() > IMAGE_CACHE_LIMIT;
        }
    };

    private StickerPack.Library library;
    private String selected;          // id набору або RECENT
    private boolean refreshing;

    public StickerPanel(Host host) {
        this.host = host;
        getStyleClass().add("sticker-panel");
        setSpacing(6);
        setPadding(new Insets(8, 10, 8, 10));

        tabs.setAlignment(Pos.CENTER_LEFT);
        tabs.setPadding(new Insets(2));
        tabsScroll.setFitToHeight(true);
        tabsScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        tabsScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        tabsScroll.getStyleClass().add("sticker-scroll");
        tabsScroll.setPannable(true);
        // Колесо миші гортає вкладки горизонтально
        tabsScroll.setOnScroll(e -> {
            double w = tabs.getWidth() - tabsScroll.getViewportBounds().getWidth();
            if (w > 0) tabsScroll.setHvalue(tabsScroll.getHvalue() - e.getDeltaY() / w);
        });
        HBox.setHgrow(tabsScroll, Priority.ALWAYS);

        Button search = iconButton(ICON_SEARCH, tr("stickers.find", "Знайти набори"));
        search.setOnAction(e -> openBrowse());
        Button add = iconButton(ICON_PLUS, tr("stickers.create", "Створити набір"));
        add.setOnAction(e -> openCreate());
        HBox top = new HBox(4, tabsScroll, search, add);
        top.setAlignment(Pos.CENTER_LEFT);

        content.setPadding(new Insets(2, 2, 6, 2));
        contentScroll.setFitToWidth(true);
        contentScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        contentScroll.getStyleClass().add("sticker-scroll");
        VBox.setVgrow(contentScroll, Priority.ALWAYS);

        status.getStyleClass().add("sticker-status");
        status.setManaged(false);
        status.setVisible(false);

        getChildren().addAll(top, status, contentScroll);

        library = StickerService.cached();
        render();
    }

    /** Панель відкрили — показуємо кеш і тихо оновлюємо з сервера. */
    public void onShown() {
        if (library == null) render();
        refresh(null);
    }

    private void refresh(String select) {
        if (refreshing && select == null) return;
        refreshing = true;
        Thread t = new Thread(() -> {
            StickerPack.Library lib = StickerService.refresh();
            Platform.runLater(() -> {
                refreshing = false;
                if (lib != null) library = lib;
                if (select != null) selected = select;
                render();
            });
        }, "stickers-refresh");
        t.setDaemon(true);
        t.start();
    }

    // ─────────────────────── відображення ───────────────────────

    private void render() {
        tabs.getChildren().clear();
        List<StickerPack> packs = library != null ? library.packs : List.of();
        List<Sticker> recent = library != null ? library.recent : List.of();

        if (selected == null || (RECENT.equals(selected) && recent.isEmpty())
                || (!RECENT.equals(selected) && packs.stream().noneMatch(p -> p.getId().equals(selected)))) {
            selected = !recent.isEmpty() ? RECENT : packs.isEmpty() ? null : packs.get(0).getId();
        }

        if (!recent.isEmpty()) {
            SVGPath clock = GlassModal.icon(ICON_CLOCK, "sticker-tab-icon", 1.0);
            tabs.getChildren().add(tab(RECENT, clock, tr("stickers.recent", "Нещодавні")));
        }
        for (StickerPack p : packs) {
            ImageView iv = new ImageView();
            iv.setFitWidth(30);
            iv.setFitHeight(30);
            iv.setPreserveRatio(true);
            iv.setImage(image(StickerService.thumb(p.getThumbUrl(), 96), 60));
            tabs.getChildren().add(tab(p.getId(), iv, p.getTitle()));
        }

        content.getChildren().clear();
        if (library == null) {
            Label l = new Label(tr("stickers.loading", "Завантаження стікерів…"));
            l.getStyleClass().add("sticker-muted");
            content.getChildren().add(centered(l));
            return;
        }
        if (selected == null) { content.getChildren().add(emptyLibrary()); return; }

        if (RECENT.equals(selected)) {
            content.getChildren().addAll(sectionHeader(tr("stickers.recent", "Нещодавні"), null, null), grid(recent, null));
        } else {
            StickerPack p = packs.stream().filter(x -> x.getId().equals(selected)).findFirst().orElse(null);
            if (p == null) return;
            Button addBtn = null;
            if (p.isMine()) {
                addBtn = new Button(tr("stickers.add_stickers", "Додати стікери"));
                addBtn.getStyleClass().add("sticker-link-btn");
                addBtn.setOnAction(e -> pickAndUpload(p));
            }
            content.getChildren().add(sectionHeader(p.getTitle(), addBtn, packMenu(p)));
            if (p.getStickers().isEmpty()) {
                Label l = new Label(p.isMine()
                        ? tr("stickers.pack_empty_mine", "У наборі ще немає стікерів. Додайте PNG, JPG або GIF — прозорий фон збережеться.")
                        : tr("stickers.pack_empty", "У цьому наборі поки немає стікерів."));
                l.getStyleClass().add("sticker-muted");
                l.setWrapText(true);
                content.getChildren().add(l);
            } else {
                content.getChildren().add(grid(p.getStickers(), p));
            }
        }
        contentScroll.setVvalue(0);
    }

    private Button tab(String id, Node graphic, String title) {
        Button b = new Button();
        b.setGraphic(graphic);
        b.getStyleClass().add("sticker-tab");
        if (id.equals(selected)) b.getStyleClass().add("sticker-tab-active");
        Tooltip.install(b, new Tooltip(title));
        b.setOnAction(e -> {
            if (id.equals(selected)) return;
            selected = id;
            render();
        });
        return b;
    }

    private HBox sectionHeader(String title, Node action, ContextMenu menu) {
        Label t = new Label(title);
        t.getStyleClass().add("sticker-section-title");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox h = new HBox(6, t, sp);
        h.setAlignment(Pos.CENTER_LEFT);
        if (action != null) h.getChildren().add(action);
        if (menu != null) {
            Button more = iconButton(ICON_MORE, tr("stickers.more", "Ще"));
            more.setOnAction(e -> menu.show(more, Side.BOTTOM, 0, 0));
            h.getChildren().add(more);
        }
        return h;
    }

    private ContextMenu packMenu(StickerPack p) {
        ContextMenu m = new ContextMenu();
        if (p.isMine()) {
            MenuItem add = new MenuItem(tr("stickers.add_stickers", "Додати стікери"));
            add.setOnAction(e -> pickAndUpload(p));
            MenuItem rename = new MenuItem(tr("stickers.rename", "Перейменувати"));
            rename.setOnAction(e -> openRename(p));
            MenuItem del = new MenuItem(tr("stickers.delete_pack", "Видалити набір"));
            del.setOnAction(e -> confirmDelete(p));
            m.getItems().addAll(add, rename, del);
        } else {
            MenuItem rm = new MenuItem(tr("stickers.remove_pack", "Прибрати з панелі"));
            rm.setOnAction(e -> runAsync(() -> StickerService.uninstall(p.getId()),
                    () -> { host.toast(I18n.f("stickers.removed", "Набір «{0}» прибрано", p.getTitle())); refresh(null); }));
            m.getItems().add(rm);
        }
        return m;
    }

    private FlowPane grid(List<Sticker> stickers, StickerPack pack) {
        FlowPane g = new FlowPane(4, 4);
        g.setAlignment(Pos.TOP_LEFT);
        for (Sticker s : stickers) g.getChildren().add(cell(s, pack, 72, () -> {
            if (host.send(s)) StickerService.markUsed(s);
        }));
        return g;
    }

    private StackPane cell(Sticker s, StickerPack ownPack, double size, Runnable onClick) {
        ImageView iv = new ImageView(image(StickerService.thumb(s.url(), 160), size * 2));
        iv.setFitWidth(size - 8);
        iv.setFitHeight(size - 8);
        iv.setPreserveRatio(true);
        StackPane c = new StackPane(iv);
        c.getStyleClass().add("sticker-cell");
        c.setPrefSize(size, size);
        c.setMinSize(size, size);
        c.setMaxSize(size, size);
        ScaleTransition st = new ScaleTransition(Motion.T_FAST, iv);
        st.setInterpolator(Motion.EASE_OUT);
        c.setOnMouseEntered(e -> { st.stop(); st.setToX(1.08); st.setToY(1.08); st.playFromStart(); });
        c.setOnMouseExited(e -> { st.stop(); st.setToX(1.0); st.setToY(1.0); st.playFromStart(); });
        c.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) onClick.run();
        });
        if (ownPack != null && ownPack.isMine()) {
            ContextMenu m = new ContextMenu();
            MenuItem rm = new MenuItem(tr("stickers.remove_sticker", "Видалити з набору"));
            rm.setOnAction(e -> runAsync(() -> StickerService.removeSticker(s.id()), () -> refresh(null)));
            m.getItems().add(rm);
            c.setOnContextMenuRequested(e -> m.show(c, e.getScreenX(), e.getScreenY()));
        }
        return c;
    }

    private VBox emptyLibrary() {
        Label t = new Label(tr("stickers.empty_title", "Тут будуть ваші стікери"));
        t.getStyleClass().add("sticker-empty-title");
        Label sub = new Label(tr("stickers.empty_sub", "Знайдіть готові набори або зробіть свій із власних картинок."));
        sub.getStyleClass().add("sticker-muted");
        sub.setWrapText(true);
        Button find = new Button(tr("stickers.find", "Знайти набори"));
        find.getStyleClass().add("lu-dialog-primary");
        find.setOnAction(e -> openBrowse());
        Button create = new Button(tr("stickers.create", "Створити набір"));
        create.getStyleClass().add("lu-dialog-ghost");
        create.setOnAction(e -> openCreate());
        HBox actions = new HBox(8, find, create);
        actions.setAlignment(Pos.CENTER);
        VBox box = new VBox(8, t, sub, actions);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(24, 10, 10, 10));
        sub.setMaxWidth(340);
        sub.setStyle("-fx-text-alignment: center;");
        return box;
    }

    // ─────────────────────── перегляд набору ───────────────────────

    /** Відкрити набір за коротким ім'ям (клік по стікеру в чаті). */
    public void openPack(String shortName) {
        if (shortName == null) return;
        runAsync(() -> StickerService.pack(shortName), this::showPackSheet,
                tr("stickers.pack_not_found", "Набір не знайдено"));
    }

    private void showPackSheet(StickerPack p) {
        VBox body = new VBox(12);
        Label title = new Label(p.getTitle());
        title.getStyleClass().add("prem-title");
        title.setWrapText(true);
        Label meta = new Label(I18n.f("stickers.meta", "Стікерів: {0} · додали: {1}", p.getCount(), p.getInstalls()));
        meta.getStyleClass().add("set-muted");

        Runnable[] close = new Runnable[1];
        FlowPane g = new FlowPane(4, 4);
        for (Sticker s : p.getStickers()) g.getChildren().add(cell(s, null, 76, () -> {
            if (host.send(s)) { StickerService.markUsed(s); if (close[0] != null) close[0].run(); }
        }));
        ScrollPane sc = new ScrollPane(g);
        sc.setFitToWidth(true);
        sc.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sc.getStyleClass().add("sticker-scroll");
        sc.setPrefViewportHeight(Math.min(340, Math.max(90, Math.ceil(p.getStickers().size() / 5.0) * 80)));

        Button main = new Button();
        Button cancel = new Button(tr("common.close", "Закрити"));
        cancel.getStyleClass().add("lu-dialog-ghost");
        if (p.isMine()) {
            main.setText(tr("stickers.add_stickers", "Додати стікери"));
            main.getStyleClass().add("lu-dialog-primary");
            main.setOnAction(e -> { close[0].run(); pickAndUpload(p); });
        } else if (p.isInstalled()) {
            main.setText(tr("stickers.remove_pack", "Прибрати з панелі"));
            main.getStyleClass().add("lu-dialog-danger");
            main.setOnAction(e -> { close[0].run(); runAsync(() -> StickerService.uninstall(p.getId()), () -> refresh(null)); });
        } else {
            main.setText(I18n.f("stickers.install", "Додати набір ({0})", p.getCount()));
            main.getStyleClass().add("lu-dialog-primary");
            main.setOnAction(e -> {
                close[0].run();
                runAsync(() -> StickerService.install(p.getId()), () -> {
                    host.toast(I18n.f("stickers.installed", "Набір «{0}» додано", p.getTitle()));
                    refresh(p.getId());
                });
            });
        }
        HBox actions = new HBox(8, main, cancel);
        body.getChildren().addAll(new VBox(2, title, meta), sc, actions);
        close[0] = host.sheet(body, 460);
        cancel.setOnAction(e -> close[0].run());
    }

    // ─────────────────────── пошук наборів ───────────────────────

    private void openBrowse() {
        VBox body = new VBox(12);
        Label title = new Label(tr("stickers.browse_title", "Набори стікерів"));
        title.getStyleClass().add("prem-title");
        TextField q = new TextField();
        q.setPromptText(tr("stickers.search_prompt", "Пошук за назвою"));
        q.getStyleClass().add("lu-dialog-search");
        VBox results = new VBox(6);
        ScrollPane sc = new ScrollPane(results);
        sc.setFitToWidth(true);
        sc.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sc.getStyleClass().add("sticker-scroll");
        sc.setPrefViewportHeight(360);
        Button cancel = new Button(tr("common.close", "Закрити"));
        cancel.getStyleClass().add("lu-dialog-ghost");
        body.getChildren().addAll(title, q, sc, cancel);
        Runnable close = host.sheet(body, 480);
        cancel.setOnAction(e -> close.run());

        int[] gen = {0};
        Runnable load = () -> {
            int my = ++gen[0];
            String query = q.getText().trim();
            Label l = new Label(tr("stickers.searching", "Шукаємо…"));
            l.getStyleClass().add("set-muted");
            results.getChildren().setAll(l);
            Thread t = new Thread(() -> {
                List<StickerPack> found;
                try { found = StickerService.browse(query); } catch (Exception ex) { found = null; }
                List<StickerPack> f = found;
                Platform.runLater(() -> {
                    if (my != gen[0]) return;
                    results.getChildren().clear();
                    if (f == null) { results.getChildren().add(muted(tr("stickers.error", "Не вдалося завантажити набори"))); return; }
                    if (f.isEmpty()) {
                        // Порожній каталог (ще ніхто не опублікував набір) — пропонуємо створити перший,
                        // а не показуємо голе «нічого не знайдено»
                        results.getChildren().add(query.isEmpty()
                                ? emptyCatalog(() -> { close.run(); openCreate(); })
                                : muted(I18n.f("stickers.nothing_for", "За запитом «{0}» нічого не знайдено", query)));
                        return;
                    }
                    for (StickerPack p : f) results.getChildren().add(packRow(p, close));
                });
            }, "stickers-browse");
            t.setDaemon(true);
            t.start();
        };
        PauseTransition debounce = new PauseTransition(Duration.millis(300));
        debounce.setOnFinished(e -> load.run());
        q.textProperty().addListener((o, a, b) -> debounce.playFromStart());
        load.run();
        Platform.runLater(q::requestFocus);
    }

    private VBox emptyCatalog(Runnable onCreate) {
        Label t = new Label(tr("stickers.catalog_empty_title", "Поки що жодного набору"));
        t.getStyleClass().add("sticker-empty-title");
        Label sub = new Label(tr("stickers.catalog_empty_sub", "Створіть перший — його зможуть знайти й додати собі всі користувачі LinkUp."));
        sub.getStyleClass().add("sticker-muted");
        sub.setWrapText(true);
        sub.setMaxWidth(340);
        sub.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        Button create = new Button(tr("stickers.create", "Створити набір"));
        create.getStyleClass().add("lu-dialog-primary");
        create.setOnAction(e -> onCreate.run());
        VBox box = new VBox(8, t, sub, create);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(28, 10, 10, 10));
        return box;
    }

    private HBox packRow(StickerPack p, Runnable closeBrowse) {
        Label t = new Label(p.getTitle());
        t.getStyleClass().add("sticker-row-title");
        Label meta = new Label(I18n.f("stickers.meta", "Стікерів: {0} · додали: {1}", p.getCount(), p.getInstalls()));
        meta.getStyleClass().add("set-muted");
        HBox previews = new HBox(4);
        for (Sticker s : p.getStickers()) {
            ImageView iv = new ImageView(image(StickerService.thumb(s.url(), 96), 80));
            iv.setFitWidth(40);
            iv.setFitHeight(40);
            iv.setPreserveRatio(true);
            previews.getChildren().add(iv);
        }
        VBox info = new VBox(3, t, meta, previews);
        HBox.setHgrow(info, Priority.ALWAYS);
        Button b = new Button(p.isInstalled() ? tr("stickers.added", "Додано") : tr("stickers.add", "Додати"));
        b.getStyleClass().add(p.isInstalled() ? "lu-dialog-ghost" : "lu-dialog-primary");
        b.setDisable(p.isInstalled());
        b.setOnAction(e -> {
            b.setDisable(true);
            runAsync(() -> StickerService.install(p.getId()), () -> {
                b.setText(tr("stickers.added", "Додано"));
                b.getStyleClass().setAll("button", "lu-dialog-ghost");
                p.setInstalled(true);
                refresh(p.getId());
            });
        });
        HBox row = new HBox(10, info, b);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("sticker-pack-row");
        row.setOnMouseClicked(e -> {
            if (e.getTarget() instanceof Node n && isInside(n, b)) return;
            closeBrowse.run();
            openPack(p.getShortName());
        });
        return row;
    }

    // ─────────────────────── свій набір ───────────────────────

    private void openCreate() {
        VBox body = new VBox(12);
        Label title = new Label(tr("stickers.create_title", "Новий набір стікерів"));
        title.getStyleClass().add("prem-title");
        Label hint = new Label(tr("stickers.create_hint", "Назву побачать усі, хто відкриє ваш набір. Потім оберіть картинки: PNG і JPG до 512 px (прозорість зберігається) або GIF до 2 МБ."));
        hint.getStyleClass().add("set-muted");
        hint.setWrapText(true);
        TextField name = new TextField();
        name.setPromptText(tr("stickers.name_prompt", "Назва набору"));
        name.getStyleClass().add("lu-dialog-search");
        Button create = new Button(tr("stickers.create_btn", "Створити й обрати картинки"));
        create.getStyleClass().add("lu-dialog-primary");
        create.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(() -> name.getText() == null || name.getText().isBlank(), name.textProperty()));
        Button cancel = new Button(tr("common.cancel", "Скасувати"));
        cancel.getStyleClass().add("lu-dialog-ghost");
        body.getChildren().addAll(title, hint, name, new HBox(8, create, cancel));
        Runnable close = host.sheet(body, 440);
        cancel.setOnAction(e -> close.run());
        Runnable go = () -> {
            String n = name.getText().trim();
            if (n.isEmpty()) return;
            close.run();
            runAsync(() -> StickerService.create(n), p -> {
                library = StickerService.cached();
                selected = p.getId();
                refresh(p.getId());
                pickAndUpload(p);
            }, tr("stickers.create_error", "Не вдалося створити набір"));
        };
        create.setOnAction(e -> go.run());
        name.setOnAction(e -> go.run());
        Platform.runLater(name::requestFocus);
    }

    private void openRename(StickerPack p) {
        VBox body = new VBox(12);
        Label title = new Label(tr("stickers.rename", "Перейменувати"));
        title.getStyleClass().add("prem-title");
        TextField name = new TextField(p.getTitle());
        name.getStyleClass().add("lu-dialog-search");
        Button save = new Button(tr("common.save", "Зберегти"));
        save.getStyleClass().add("lu-dialog-primary");
        Button cancel = new Button(tr("common.cancel", "Скасувати"));
        cancel.getStyleClass().add("lu-dialog-ghost");
        body.getChildren().addAll(title, name, new HBox(8, save, cancel));
        Runnable close = host.sheet(body, 400);
        cancel.setOnAction(e -> close.run());
        Runnable go = () -> {
            String n = name.getText().trim();
            if (n.isEmpty()) return;
            close.run();
            runAsync(() -> StickerService.rename(p.getId(), n), () -> refresh(null));
        };
        save.setOnAction(e -> go.run());
        name.setOnAction(e -> go.run());
    }

    private void confirmDelete(StickerPack p) {
        VBox body = new VBox(12);
        Label title = new Label(I18n.f("stickers.delete_q", "Видалити набір «{0}»?", p.getTitle()));
        title.getStyleClass().add("prem-title");
        title.setWrapText(true);
        Label sub = new Label(tr("stickers.delete_sub", "Набір зникне в усіх, хто його додав. Уже надіслані стікери в чатах лишаться."));
        sub.getStyleClass().add("set-muted");
        sub.setWrapText(true);
        Button del = new Button(tr("stickers.delete_pack", "Видалити набір"));
        del.getStyleClass().add("lu-dialog-danger");
        Button cancel = new Button(tr("common.cancel", "Скасувати"));
        cancel.getStyleClass().add("lu-dialog-ghost");
        body.getChildren().addAll(title, sub, new HBox(8, del, cancel));
        Runnable close = host.sheet(body, 420);
        cancel.setOnAction(e -> close.run());
        del.setOnAction(e -> { close.run(); runAsync(() -> StickerService.deletePack(p.getId()), () -> refresh(null)); });
    }

    /** Обрати картинки й додати їх у свій набір (по одній: підготовка → сховище LinkUp → набір). */
    public void pickAndUpload(StickerPack p) {
        FileChooser fc = new FileChooser();
        fc.setTitle(tr("file.select_sticker", "Оберіть стікер"));
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(tr("stickers.images", "Картинки"),
                "*.png", "*.jpg", "*.jpeg", "*.gif", "*.bmp"));
        List<File> files = fc.showOpenMultipleDialog(host.window());
        if (files == null || files.isEmpty()) return;
        int room = Math.max(0, 120 - p.getCount());
        List<File> todo = new ArrayList<>(files.subList(0, Math.min(files.size(), room)));
        if (todo.isEmpty()) { host.toast(tr("stickers.full", "У наборі вже 120 стікерів")); return; }

        showStatus(I18n.f("stickers.uploading", "Завантаження {0} з {1}…", 0, todo.size()));
        Thread t = new Thread(() -> {
            int ok = 0, bad = 0;
            for (int i = 0; i < todo.size(); i++) {
                int n = i + 1;
                Platform.runLater(() -> showStatus(I18n.f("stickers.uploading", "Завантаження {0} з {1}…", n, todo.size())));
                try {
                    File ready = StickerService.prepare(todo.get(i));
                    if (ready == null) { bad++; continue; }
                    String url = MediaUploader.getInstance().uploadFile(ready, "stickers");
                    if (url == null) { bad++; continue; }
                    StickerService.addSticker(p.getId(), url, null);
                    ok++;
                } catch (Exception e) {
                    System.err.println("[stickers:upload] " + e.getMessage());
                    bad++;
                }
            }
            int okF = ok, badF = bad;
            Platform.runLater(() -> {
                showStatus(null);
                if (badF > 0) host.toast(I18n.f("stickers.upload_partial", "Додано {0}, не вдалося {1} (формат або розмір)", okF, badF));
                else host.toast(I18n.f("stickers.upload_done", "Додано стікерів: {0}", okF));
                refresh(p.getId());
            });
        }, "stickers-upload");
        t.setDaemon(true);
        t.start();
    }

    // ─────────────────────── дрібниці ───────────────────────

    private void showStatus(String text) {
        boolean on = text != null;
        status.setText(on ? text : "");
        status.setVisible(on);
        status.setManaged(on);
    }

    private Image image(String url, double px) {
        if (url == null) return null;
        String key = url + "@" + (int) px;
        return imageCache.computeIfAbsent(key, k -> new Image(url, px, px, true, true, true));
    }

    private Button iconButton(String path, String tip) {
        Button b = new Button();
        b.setGraphic(GlassModal.icon(path, "sticker-tab-icon", 0.9));
        b.getStyleClass().add("sticker-icon-btn");
        Tooltip.install(b, new Tooltip(tip));
        return b;
    }

    private static Label muted(String text) {
        Label l = new Label(text);
        l.getStyleClass().add("set-muted");
        return l;
    }

    private static StackPane centered(Node n) {
        StackPane s = new StackPane(n);
        s.setPadding(new Insets(30, 0, 0, 0));
        return s;
    }

    private static boolean isInside(Node n, Node parent) {
        for (Node x = n; x != null; x = x.getParent()) if (x == parent) return true;
        return false;
    }

    private static String tr(String key, String fallback) { return I18n.tr(key, fallback); }

    private interface Job { void run() throws Exception; }
    private interface Call<T> { T call() throws Exception; }

    private void runAsync(Job job, Runnable onOk) {
        runAsync(() -> { job.run(); return Boolean.TRUE; }, r -> onOk.run(), tr("stickers.error_generic", "Не вдалося виконати дію"));
    }

    private <T> void runAsync(Call<T> call, java.util.function.Consumer<T> onOk, String errorText) {
        Thread t = new Thread(() -> {
            try {
                T r = call.call();
                Platform.runLater(() -> onOk.accept(r));
            } catch (Exception e) {
                System.err.println("[stickers] " + e.getMessage());
                String m = String.valueOf(e.getMessage());
                String text = m.contains("TOO_MANY_OWNED_PACKS") ? tr("stickers.too_many_owned", "Можна мати до 30 власних наборів")
                        : m.contains("TOO_MANY_PACKS") ? tr("stickers.too_many", "Забагато наборів у панелі")
                        : m.contains("PACK_FULL") ? tr("stickers.full", "У наборі вже 120 стікерів")
                        : errorText;
                Platform.runLater(() -> host.toast(text));
            }
        }, "stickers-job");
        t.setDaemon(true);
        t.start();
    }
}
