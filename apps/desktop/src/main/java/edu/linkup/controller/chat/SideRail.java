package edu.linkup.controller.chat;

import edu.linkup.model.ChatHead;
import edu.linkup.utils.I18n;
import edu.linkup.utils.Motion;
import javafx.animation.FadeTransition;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;
import javafx.geometry.Pos;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Вузька бічна панель: вкладки, сторінка налаштувань і фільтри списку чатів. */
public final class SideRail {

    public enum Tab { CHATS, CONTACTS, SETTINGS }
    public enum Filter { ALL, PRIVATE, GROUPS, CHANNELS }

    public interface Host {
        /** Змінилась вкладка або фільтр: список треба зібрати наново. */
        void rebuildList();
        void beforeTabChange();
    }

    private static final PseudoClass SELECTED = PseudoClass.getPseudoClass("selected");
    private static final Map<Tab, String[]> ICONS = Map.of(
            Tab.CHATS, new String[]{"M12 2.25A9.75 9.75 0 0 0 3.39 16.58L2.33 19.77A1.5 1.5 0 0 0 4.23 21.67L7.42 20.61A9.75 9.75 0 1 0 12 2.25ZM12 20.25A8.24 8.24 0 0 1 7.87 19.14A0.75 0.75 0 0 0 7.26 19.08L3.75 20.25L4.92 16.74A0.75 0.75 0 0 0 4.86 16.13A8.25 8.25 0 1 1 12 20.25Z", "M21.75 12A9.75 9.75 0 0 1 7.42 20.61L4.23 21.67A1.5 1.5 0 0 1 2.33 19.77L3.39 16.58A9.75 9.75 0 1 1 21.75 12Z"},
            Tab.CONTACTS, new String[]{"M10.99 14.8A5.62 5.62 0 1 0 4.76 14.8A8.98 8.98 0 0 0 0.33 18.34A0.75 0.75 0 1 0 1.59 19.16A7.5 7.5 0 0 1 14.16 19.16A0.75 0.75 0 0 0 15.42 18.34A8.98 8.98 0 0 0 10.99 14.8ZM3.75 10.12A4.12 4.12 0 1 1 7.88 14.25A4.13 4.13 0 0 1 3.75 10.12ZM23.45 19.38A0.75 0.75 0 0 1 22.41 19.16A7.48 7.48 0 0 0 16.12 15.75A0.75 0.75 0 0 1 16.12 14.25A4.12 4.12 0 1 0 14.59 6.29A0.75 0.75 0 1 1 14.04 4.9A5.62 5.62 0 0 1 19.24 14.8A8.98 8.98 0 0 1 23.67 18.34A0.75 0.75 0 0 1 23.45 19.38Z", "M15.42 18.34A0.75 0.75 0 0 1 14.79 19.5L0.96 19.5A0.75 0.75 0 0 1 0.33 18.34A8.98 8.98 0 0 1 4.76 14.8A5.62 5.62 0 1 1 10.99 14.8A8.98 8.98 0 0 1 15.42 18.34ZM23.66 18.33A8.99 8.99 0 0 0 19.24 14.8A5.62 5.62 0 0 0 13.57 5.12A0.38 0.38 0 0 0 13.44 5.68A7.11 7.11 0 0 1 13.78 14.11A0.38 0.38 0 0 0 13.88 14.63A10.53 10.53 0 0 1 16.68 17.52A2.24 2.24 0 0 1 17.02 19.06A0.38 0.38 0 0 0 17.39 19.5L23.05 19.5A0.75 0.75 0 0 0 23.77 18.94A0.77 0.77 0 0 0 23.66 18.33Z"},
            Tab.SETTINGS, new String[]{"M12 7.5A4.5 4.5 0 1 0 16.5 12A4.5 4.5 0 0 0 12 7.5ZM12 15A3 3 0 1 1 15 12A3 3 0 0 1 12 15ZM22.31 10.05A0.75 0.75 0 0 0 21.94 9.54L19.15 7.95L19.13 4.8A0.75 0.75 0 0 0 18.87 4.23A10.49 10.49 0 0 0 15.43 2.29A0.75 0.75 0 0 0 14.82 2.35L12 3.92L9.18 2.34A0.75 0.75 0 0 0 8.57 2.29A10.51 10.51 0 0 0 5.13 4.23A0.75 0.75 0 0 0 4.87 4.8L4.85 7.96L2.06 9.55A0.75 0.75 0 0 0 1.69 10.06A9.98 9.98 0 0 0 1.69 13.95A0.75 0.75 0 0 0 2.06 14.46L4.85 16.05L4.86 19.2A0.75 0.75 0 0 0 5.13 19.77A10.49 10.49 0 0 0 8.57 21.71A0.75 0.75 0 0 0 9.18 21.66L12 20.08L14.82 21.66A0.74 0.74 0 0 0 15.19 21.75A0.76 0.76 0 0 0 15.43 21.71A10.51 10.51 0 0 0 18.87 19.77A0.75 0.75 0 0 0 19.13 19.2L19.15 16.04L21.95 14.45A0.75 0.75 0 0 0 22.31 13.94A9.98 9.98 0 0 0 22.31 10.05ZM20.9 13.32L18.22 14.85A0.75 0.75 0 0 0 17.94 15.13C17.89 15.22 17.83 15.32 17.77 15.42A0.74 0.74 0 0 0 17.66 15.81L17.64 18.83A8.99 8.99 0 0 1 15.26 20.17L12.56 18.67A0.75 0.75 0 0 0 12.2 18.57L12.18 18.57C12.06 18.57 11.95 18.57 11.84 18.57A0.76 0.76 0 0 0 11.45 18.67L8.75 20.18A9 9 0 0 1 6.36 18.84L6.35 15.83A0.75 0.75 0 0 0 6.24 15.43C6.18 15.34 6.12 15.24 6.07 15.14A0.76 0.76 0 0 0 5.79 14.86L3.11 13.33A8.48 8.48 0 0 1 3.11 10.68L5.78 9.15A0.75 0.75 0 0 0 6.06 8.87C6.12 8.78 6.17 8.68 6.23 8.58A0.74 0.74 0 0 0 6.35 8.19L6.36 5.17A8.99 8.99 0 0 1 8.74 3.83L11.44 5.33A0.75 0.75 0 0 0 11.82 5.43C11.94 5.43 12.05 5.43 12.16 5.43A0.76 0.76 0 0 0 12.55 5.33L15.25 3.82A9 9 0 0 1 17.64 5.16L17.65 8.18A0.75 0.75 0 0 0 17.76 8.57C17.82 8.66 17.88 8.76 17.93 8.86A0.76 0.76 0 0 0 18.21 9.14L20.89 10.67A8.48 8.48 0 0 1 20.9 13.32Z", "M22.31 10.05A0.75 0.75 0 0 0 21.94 9.54L19.15 7.95L19.13 4.8A0.75 0.75 0 0 0 18.87 4.23A10.49 10.49 0 0 0 15.43 2.29A0.75 0.75 0 0 0 14.82 2.35L12 3.92L9.18 2.34A0.75 0.75 0 0 0 8.57 2.29A10.49 10.49 0 0 0 5.13 4.23A0.75 0.75 0 0 0 4.87 4.8L4.85 7.96L2.06 9.55A0.75 0.75 0 0 0 1.69 10.06A9.98 9.98 0 0 0 1.69 13.95A0.75 0.75 0 0 0 2.06 14.46L4.85 16.05L4.86 19.21A0.75 0.75 0 0 0 5.13 19.78A10.49 10.49 0 0 0 8.57 21.71A0.75 0.75 0 0 0 9.18 21.66L12 20.08L14.82 21.66A0.74 0.74 0 0 0 15.19 21.75A0.76 0.76 0 0 0 15.43 21.71A10.51 10.51 0 0 0 18.87 19.77A0.75 0.75 0 0 0 19.13 19.2L19.15 16.04L21.95 14.45A0.75 0.75 0 0 0 22.31 13.94A9.98 9.98 0 0 0 22.31 10.05ZM12 15.75A3.75 3.75 0 1 1 15.75 12A3.75 3.75 0 0 1 12 15.75Z"});

    private final Pane chips;
    private final Label title;
    private final Node listPage, settingsPage;
    private final Host host;
    private final Map<Tab, Button> tabs = new EnumMap<>(Tab.class);
    private final Map<Filter, Button> filters = new EnumMap<>(Filter.class);
    private final Label unread = new Label();
    private Tab tab = Tab.CHATS;
    private Filter filter = Filter.ALL;

    public SideRail(Pane tabBox, Pane chips, Label title, Node listPage, Node settingsPage, Host host) {
        this.chips = chips;
        this.title = title;
        this.listPage = listPage;
        this.settingsPage = settingsPage;
        this.host = host;

        unread.getStyleClass().add("rail-unread");
        unread.setMouseTransparent(true);
        unread.setVisible(false);
        for (Tab t : Tab.values()) {
            SVGPath icon = new SVGPath();
            icon.getStyleClass().add("rail-icon");
            StackPane box = new StackPane(icon);
            if (t == Tab.CHATS) {
                StackPane.setAlignment(unread, Pos.TOP_RIGHT);
                unread.setTranslateX(9);
                unread.setTranslateY(-7);
                box.getChildren().add(unread);
            }
            Button b = new Button();
            b.setGraphic(box);
            b.setUserData(icon);
            b.getStyleClass().add("rail-btn");
            b.setFocusTraversable(false);
            b.setOnAction(e -> select(t));
            tabs.put(t, b);
            tabBox.getChildren().add(b);
        }
        for (Filter f : Filter.values()) {
            Button b = new Button();
            b.getStyleClass().add("filter-chip");
            b.setFocusTraversable(false);
            b.setOnAction(e -> {
                if (filter == f) return;
                filter = f;
                paint();
                host.rebuildList();
            });
            filters.put(f, b);
            chips.getChildren().add(b);
        }
        applyTexts();
        paint();
    }

    public Tab tab() { return tab; }

    public void select(Tab t) {
        if (tab == t) return;
        host.beforeTabChange();
        boolean list = t != Tab.SETTINGS;
        tab = t;
        paint();
        if (list) host.rebuildList();
        Node page = list ? listPage : settingsPage;
        page.setOpacity(0);
        FadeTransition f = new FadeTransition(Motion.T_FAST, page);
        f.setToValue(1);
        f.play();
    }

    public void applyTexts() {
        tip(Tab.CHATS, I18n.tr("nav.chats", "Чати"));
        tip(Tab.CONTACTS, I18n.tr("nav.contacts", "Контакти"));
        tip(Tab.SETTINGS, I18n.tr("menu.settings", "Налаштування"));
        filters.get(Filter.ALL).setText(I18n.tr("filter.all", "Усі"));
        filters.get(Filter.PRIVATE).setText(I18n.tr("filter.private", "Особисті"));
        filters.get(Filter.GROUPS).setText(I18n.tr("filter.groups", "Групи"));
        filters.get(Filter.CHANNELS).setText(I18n.tr("filter.channels", "Канали"));
        title.setText(tab == Tab.CONTACTS ? I18n.tr("nav.contacts", "Контакти") : I18n.tr("nav.chats", "Чати"));
    }

    private void tip(Tab t, String text) {
        Tooltip tip = new Tooltip(text);
        tip.setShowDelay(Duration.millis(400));
        tabs.get(t).setTooltip(tip);
        tabs.get(t).setAccessibleText(text);
    }

    private void paint() {
        tabs.forEach((t, b) -> {
            b.pseudoClassStateChanged(SELECTED, t == tab);
            ((SVGPath) b.getUserData()).setContent(ICONS.get(t)[t == tab ? 1 : 0]);
        });
        filters.forEach((f, b) -> b.pseudoClassStateChanged(SELECTED, f == filter));
        listPage.setVisible(tab != Tab.SETTINGS);
        settingsPage.setVisible(tab == Tab.SETTINGS);
        chips.setVisible(tab == Tab.CHATS);
        chips.setManaged(tab == Tab.CHATS);
        title.setText(tab == Tab.CONTACTS ? I18n.tr("nav.contacts", "Контакти") : I18n.tr("nav.chats", "Чати"));
    }

    /** Які чати показати на поточній вкладці і в якому порядку. */
    public List<ChatHead> arrange(List<ChatHead> chats) {
        List<ChatHead> out = new ArrayList<>();
        if (chats == null) return out;
        for (ChatHead c : chats) {
            boolean person = "private".equals(c.getType()) && !c.isNotes() && !c.isSecret();
            if (tab == Tab.CONTACTS ? person : matches(c)) out.add(c);
        }
        if (tab == Tab.CONTACTS) {
            out.sort(Comparator.comparing(c -> c.getName() == null ? "" : c.getName(), String.CASE_INSENSITIVE_ORDER));
        }
        return out;
    }

    private boolean matches(ChatHead c) {
        return switch (filter) {
            case ALL -> true;
            case GROUPS -> c.isGroup();
            case CHANNELS -> c.isChannel();
            case PRIVATE -> !c.isGroup() && !c.isChannel();
        };
    }

    public boolean showsEverything() { return tab == Tab.CHATS && filter == Filter.ALL; }

    /** Кількість непрочитаних біля вкладки «Чати» (без чатів із вимкненим звуком). */
    public void countUnread(List<ChatHead> chats) {
        int n = 0;
        for (ChatHead c : chats) if (!c.isMuted()) n += Math.max(0, c.getUnreadCount());
        unread.setText(n > 99 ? "99+" : String.valueOf(n));
        unread.setVisible(n > 0);
    }

    /**
     * Закріплені чати — окремий блок зі спільним фоном, між рештою рядків тонкі лінії.
     * Рядки перевикористовуються, тож класи виставляємо заново після кожної зміни списку.
     */
    public static void decorateRows(List<Node> nodes) {
        for (int i = 0; i < nodes.size(); i++) {
            Node n = nodes.get(i);
            if (!n.getStyleClass().contains("chat-item")) continue;
            boolean pinned = pinned(n);
            boolean up = i > 0 && pinned(nodes.get(i - 1));
            boolean down = i + 1 < nodes.size() && pinned(nodes.get(i + 1));
            String cls = !pinned ? (i + 1 < nodes.size() ? "row-plain" : "row-last")
                    : up && down ? "pin-mid" : up ? "pin-last" : down ? "pin-first" : "pin-only";
            if (n.getStyleClass().contains(cls)) continue;
            n.getStyleClass().removeAll("row-plain", "row-last", "pin-mid", "pin-last", "pin-first", "pin-only");
            n.getStyleClass().add(cls);
        }
    }

    private static boolean pinned(Node n) {
        return n instanceof HBox && n.getUserData() instanceof ChatHead c && (c.isPinned() || c.isNotes())
                && !n.getStyleClass().contains("contact-row");
    }
}
