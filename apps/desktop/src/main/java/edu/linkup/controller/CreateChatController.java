package edu.linkup.controller;

import edu.linkup.model.ChatHead;
import edu.linkup.model.User;
import edu.linkup.utils.GlassPane;
import edu.linkup.utils.LanguageManager;
import edu.linkup.utils.SupabaseService;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.layout.*;
import javafx.scene.paint.*;
import javafx.scene.shape.Circle;
import javafx.scene.shape.SVGPath;
import javafx.stage.FileChooser;
import javafx.util.Duration;

import java.io.File;
import java.util.*;
import java.util.function.Consumer;

/**
 * Одне скляне вікно для трьох сценаріїв:
 *  GROUP       — нова група (назва, опис, аватар, мінімум 1 учасник);
 *  CHANNEL     — новий канал (назва, опис, аватар, публічність + @handle, необов'язкові підписники);
 *  ADD_MEMBERS — додати людей до існуючої групи/каналу (лише список).
 */
public class CreateChatController {

    public enum Mode { GROUP, CHANNEL, ADD_MEMBERS }

    @FXML private StackPane rootPane;
    @FXML private StackPane card;
    @FXML private GlassPane glass;
    @FXML private VBox content;

    @FXML private SVGPath headerIcon;
    @FXML private Label lblTitle;
    @FXML private Label lblSubtitle;

    @FXML private HBox identityRow;
    @FXML private StackPane avatarBox;
    @FXML private Circle avatarBg;
    @FXML private Label avatarInitials;
    @FXML private Circle avatarImage;
    @FXML private StackPane avatarHover;
    @FXML private TextField nameField;
    @FXML private TextArea descField;

    @FXML private VBox channelBox;
    @FXML private StackPane switchTrack;
    @FXML private Circle switchKnob;
    @FXML private VBox handleBox;
    @FXML private HBox handleCapsule;
    @FXML private TextField handleField;
    @FXML private Label handleStatus;
    @FXML private Label lblPublicTitle;
    @FXML private Label lblPublicDesc;
    @FXML private Label handleHint;

    @FXML private VBox membersBox;
    @FXML private Label lblMembers;
    @FXML private Label lblSelectedCount;
    @FXML private FlowPane chipsPane;
    @FXML private TextField searchField;
    @FXML private ScrollPane usersScroll;
    @FXML private VBox usersList;

    @FXML private Label errorLabel;
    @FXML private Button btnCancel;
    @FXML private Button btnCreate;

    private static final String ICON_GROUP = "M16 11c1.66 0 2.99-1.34 2.99-3S17.66 5 16 5c-1.66 0-3 1.34-3 3s1.34 3 3 3zm-8 0c1.66 0 2.99-1.34 2.99-3S9.66 5 8 5C6.34 5 5 6.34 5 8s1.34 3 3 3zm0 2c-2.33 0-7 1.17-7 3.5V19h14v-2.5c0-2.33-4.67-3.5-7-3.5zm8 0c-.29 0-.62.02-.97.05 1.16.84 1.97 1.97 1.97 3.45V19h6v-2.5c0-2.33-4.67-3.5-7-3.5z";
    private static final String ICON_CHANNEL = "M18 11v2h4v-2h-4zm-2 6.61c.96.71 2.21 1.65 3.2 2.39.4-.53.8-1.07 1.2-1.6-.99-.74-2.24-1.68-3.2-2.4-.4.54-.8 1.08-1.2 1.61zM20.4 5.6c-.4-.53-.8-1.07-1.2-1.6-.99.74-2.24 1.68-3.2 2.4.4.53.8 1.07 1.2 1.6.96-.72 2.21-1.65 3.2-2.4zM4 9c-1.1 0-2 .9-2 2v2c0 1.1.9 2 2 2h1v4h2v-4h1l5 3V6L8 9H4zm11.5 3c0-1.33-.58-2.53-1.5-3.35v6.69c.92-.81 1.5-2.01 1.5-3.34z";
    private static final String ICON_ADD = "M15 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm-9-2V7H4v3H1v2h3v3h2v-3h3v-2H6zm9 4c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4z";

    private static final Interpolator SPRING = edu.linkup.utils.Motion.SPRING;

    private final SupabaseService supabaseService = new SupabaseService();

    private Mode mode = Mode.GROUP;
    private User me;
    private ChatHead targetChat;
    private Set<String> excludeIds = new HashSet<>();
    private Consumer<String> onDone;
    private Runnable onClose;

    private File avatarFile;
    private boolean isPublic = false;
    private boolean handleOk = false;
    private boolean busy = false;
    private boolean closing = false;

    private final List<User> allUsers = new ArrayList<>();
    private final LinkedHashMap<String, User> selected = new LinkedHashMap<>();
    private final Map<String, HBox> rowsById = new HashMap<>();
    private final PauseTransition handleCheck = new PauseTransition(Duration.millis(450));

    // ───────────────────────── налаштування ─────────────────────────

    public void setup(Mode mode, User me, ChatHead targetChat, Collection<String> excludeIds,
                      Consumer<String> onDone, Runnable onClose) {
        this.mode = mode;
        this.me = me;
        this.targetChat = targetChat;
        if (excludeIds != null) this.excludeIds = new HashSet<>(excludeIds);
        if (me != null && me.getId() != null) this.excludeIds.add(me.getId());
        this.onDone = onDone;
        this.onClose = onClose;

        configureForMode();
        wireInputs();
        updateAvatarPreview();
        updateCreateState();
        loadUsers();
        playEntry();

        rootPane.setOnMouseClicked(e -> { if (e.getTarget() == rootPane && !busy) close(); });
        rootPane.setOnKeyPressed(e -> { if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE && !busy) close(); });
        Platform.runLater(() -> (mode == Mode.ADD_MEMBERS ? searchField : nameField).requestFocus());
    }

    /** Розмитий знімок головного вікна під карткою. */
    public void captureGlass(Node source) {
        if (glass == null || source == null) return;
        Platform.runLater(() -> captureNow(source));
    }

    /**
     * Знімок робиться з картки у кінцевому положенні: на час знімка прибираємо масштаб/зсув
     * вхідної анімації, інакше розмита картинка зміщується відносно скла.
     */
    private void captureNow(Node source) {
        double sx = card.getScaleX(), sy = card.getScaleY(), ty = card.getTranslateY();
        card.setScaleX(1); card.setScaleY(1); card.setTranslateY(0);
        rootPane.applyCss();
        rootPane.layout();
        glass.capture(source, rootPane);
        card.setScaleX(sx); card.setScaleY(sy); card.setTranslateY(ty);
    }

    private static String tr(String key, String fallback) {
        String v = LanguageManager.getInstance().getString(key);
        return (v == null || v.isBlank() || v.equals(key)) ? fallback : v;
    }

    private void configureForMode() {
        switch (mode) {
            case GROUP -> {
                headerIcon.setContent(ICON_GROUP);
                lblTitle.setText(tr("create_group.title_new", "Нова група"));
                lblSubtitle.setText(tr("create_group.subtitle", "Чат для кількох людей"));
                nameField.setPromptText(tr("create_group.name_prompt_new", "Назва групи"));
                lblMembers.setText(tr("create_group.members", "Учасники"));
                btnCreate.setText(tr("create_group.btn_create", "Створити"));
            }
            case CHANNEL -> {
                headerIcon.setContent(ICON_CHANNEL);
                lblTitle.setText(tr("channel.create.title_new", "Новий канал"));
                lblSubtitle.setText(tr("channel.create.subtitle_new", "Публікації для ваших підписників"));
                nameField.setPromptText(tr("channel.name.prompt_new", "Назва каналу"));
                lblMembers.setText(tr("channel.invite", "Запросити підписників (необов'язково)"));
                btnCreate.setText(tr("channel.btn.create", "Створити"));
                channelBox.setVisible(true);
                channelBox.setManaged(true);
            }
            case ADD_MEMBERS -> {
                headerIcon.setContent(ICON_ADD);
                boolean channel = targetChat != null && targetChat.isChannel();
                lblTitle.setText(channel ? tr("chat_info.add_subscribers", "Додати підписників") : tr("chat_info.add_members", "Додати учасників"));
                lblSubtitle.setText(targetChat != null ? targetChat.getName() : "");
                identityRow.setVisible(false);
                identityRow.setManaged(false);
                lblMembers.setText(tr("chat_info.choose_people", "Оберіть людей"));
                btnCreate.setText(tr("chat_info.btn_add", "Додати"));
            }
        }
        btnCancel.setText(tr("create_group.btn_cancel", "Скасувати"));
        descField.setPromptText(tr("channel.desc.title", "Опис (необов'язково)"));
        searchField.setPromptText(tr("create_group.search_people", "Пошук людей"));
        lblPublicTitle.setText(tr("channel.public_title", "Публічний канал"));
        lblPublicDesc.setText(tr("channel.public_desc", "Його можна знайти в пошуку за @адресою"));
        if (handleHint.getText() == null || handleHint.getText().startsWith("4"))
            handleHint.setText(tr("channel.handle_rules", "4–32 символи: латиниця, цифри, _"));
    }

    private void wireInputs() {
        nameField.textProperty().addListener((o, a, b) -> {
            if (b != null && b.length() > 100) nameField.setText(b.substring(0, 100));
            updateAvatarPreview();
            hideError();
            updateCreateState();
        });
        searchField.textProperty().addListener((o, a, b) -> renderUsers());

        avatarBox.setOnMouseEntered(e -> fade(avatarHover, 1));
        avatarBox.setOnMouseExited(e -> fade(avatarHover, 0));

        if (handleField != null) {
            handleField.setTextFormatter(new TextFormatter<String>(ch -> {
                String t = ch.getText();
                if (t != null && !t.isEmpty()) {
                    String clean = t.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "");
                    ch.setText(clean);
                }
                return ch;
            }));
            handleField.textProperty().addListener((o, a, b) -> {
                handleOk = false;
                setHandleState("cc-checking", b == null || b.isBlank() ? "" : "…");
                updateCreateState();
                handleCheck.setOnFinished(ev -> checkHandle());
                handleCheck.playFromStart();
            });
            handleField.focusedProperty().addListener((o, a, f) -> {
                if (f) handleCapsule.getStyleClass().add("cc-focused");
                else handleCapsule.getStyleClass().remove("cc-focused");
            });
        }
        searchField.focusedProperty().addListener((o, a, f) -> {
            Node cap = searchField.getParent();
            if (f) cap.getStyleClass().add("cc-focused"); else cap.getStyleClass().remove("cc-focused");
        });
    }

    // ───────────────────────── аватар ─────────────────────────

    @FXML
    protected void onChooseAvatar() {
        FileChooser fc = new FileChooser();
        fc.setTitle(tr("create_group.avatar_prompt", "Оберіть зображення"));
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Images", "*.png", "*.jpg", "*.jpeg", "*.webp"));
        File f = fc.showOpenDialog(rootPane.getScene().getWindow());
        if (f == null) return;
        avatarFile = f;
        Image img = new Image(f.toURI().toString(), 144, 144, false, true, true);
        img.progressProperty().addListener((o, a, v) -> {
            if (v.doubleValue() >= 1 && !img.isError()) {
                avatarImage.setFill(new ImagePattern(img));
                ScaleTransition pop = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, avatarBox);
                pop.setFromX(0.85); pop.setFromY(0.85);
                pop.setToX(1); pop.setToY(1);
                pop.setInterpolator(SPRING);
                pop.play();
            }
        });
    }

    private void updateAvatarPreview() {
        String name = nameField.getText() == null ? "" : nameField.getText().trim();
        avatarInitials.setText(initials(name));
        Color base = colorFor(name.isEmpty() ? String.valueOf(mode) : name);
        avatarBg.setFill(new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, base.deriveColor(0, 0.75, 1.25, 1)), new Stop(1, base)));
    }

    static String initials(String name) {
        if (name == null || name.isBlank()) return "";
        String[] p = name.trim().split("\\s+");
        String a = p[0].substring(0, 1);
        String b = p.length > 1 && !p[1].isEmpty() ? p[1].substring(0, 1) : "";
        return (a + b).toUpperCase();
    }

    /** Стабільний колір для імені/ID (палітра у стилі акцентів застосунку). */
    public static Color colorFor(String key) {
        String[] palette = {"#6c5ce7", "#0984e3", "#00b894", "#e17055", "#fd79a8", "#fdcb6e", "#00cec9", "#a29bfe"};
        int h = Math.abs((key == null ? "" : key).hashCode());
        return Color.web(palette[h % palette.length]);
    }

    // ───────────────────────── публічний канал ─────────────────────────

    @FXML
    protected void onTogglePublic() {
        isPublic = !isPublic;
        switchTrack.getStyleClass().remove("cc-switch-on");
        if (isPublic) switchTrack.getStyleClass().add("cc-switch-on");
        TranslateTransition knob = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, switchKnob);
        knob.setToX(isPublic ? 21 : 3);
        knob.setInterpolator(SPRING);
        knob.play();

        if (isPublic) {
            handleBox.setManaged(true);
            handleBox.setVisible(true);
            handleBox.setOpacity(0);
            handleBox.setTranslateY(-6);
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, handleBox);
            f.setToValue(1);
            TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, handleBox);
            t.setToY(0);
            t.setInterpolator(SPRING);
            new ParallelTransition(f, t).play();
            Platform.runLater(handleField::requestFocus);
            if (handleField.getText() == null || handleField.getText().isBlank()) {
                String suggestion = suggestHandle(nameField.getText());
                if (!suggestion.isEmpty()) handleField.setText(suggestion);
            }
        } else {
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, handleBox);
            f.setToValue(0);
            f.setOnFinished(e -> { handleBox.setVisible(false); handleBox.setManaged(false); });
            f.play();
        }
        updateCreateState();
    }

    /** Транслітерація назви в підказку для @handle. */
    private static String suggestHandle(String name) {
        if (name == null) return "";
        String ua = "абвгґдеєжзиіїйклмнопрстуфхцчшщьюя";
        String[] lat = {"a","b","v","h","g","d","e","ie","zh","z","y","i","i","i","k","l","m","n","o","p","r","s","t","u","f","kh","ts","ch","sh","shch","","iu","ia"};
        StringBuilder sb = new StringBuilder();
        for (char c : name.toLowerCase(Locale.ROOT).toCharArray()) {
            int i = ua.indexOf(c);
            if (i >= 0) sb.append(lat[i]);
            else if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) sb.append(c);
            else if (c == ' ' || c == '-' || c == '_') sb.append('_');
        }
        String s = sb.toString().replaceAll("_+", "_").replaceAll("^_|_$", "");
        if (!s.isEmpty() && !Character.isLetter(s.charAt(0))) s = "c" + s;
        return s.length() > 32 ? s.substring(0, 32) : s;
    }

    private void checkHandle() {
        String h = handleField.getText() == null ? "" : handleField.getText().trim();
        if (h.isEmpty()) { setHandleState(null, ""); return; }
        if (!h.matches("^[a-z][a-z0-9_]{3,31}$")) {
            setHandleState("cc-invalid", tr("channel.handle_bad", "Невірний формат"));
            return;
        }
        new Thread(() -> {
            boolean[] r = supabaseService.checkChannelHandle(h, null);
            Platform.runLater(() -> {
                if (!h.equals(handleField.getText().trim())) return;
                handleOk = r[0] && r[1];
                if (!r[0]) setHandleState("cc-invalid", tr("channel.handle_bad", "Невірний формат"));
                else if (!r[1]) setHandleState("cc-invalid", tr("channel.handle_taken", "Зайнято"));
                else setHandleState("cc-valid", tr("channel.handle_free", "Вільно ✓"));
                updateCreateState();
            });
        }, "handle-check").start();
    }

    private void setHandleState(String cls, String text) {
        handleCapsule.getStyleClass().removeAll("cc-checking", "cc-valid", "cc-invalid");
        handleStatus.getStyleClass().removeAll("cc-checking", "cc-valid", "cc-invalid");
        if (cls != null) {
            handleCapsule.getStyleClass().add(cls);
            handleStatus.getStyleClass().add(cls);
        }
        handleStatus.setText(text);
    }

    // ───────────────────────── люди ─────────────────────────

    private void loadUsers() {
        usersList.getChildren().setAll(edu.linkup.utils.Skeleton.list(5, 17).getChildren());
        new Thread(() -> {
            List<User> users;
            try { users = supabaseService.getOtherUsers(me != null ? me.getId() : null); }
            catch (Exception e) { users = new ArrayList<>(); }
            final List<User> res = users;
            Platform.runLater(() -> {
                allUsers.clear();
                for (User u : res) if (u.getId() != null && !excludeIds.contains(u.getId())) allUsers.add(u);
                allUsers.sort(Comparator.comparing(u -> displayName(u).toLowerCase(Locale.ROOT)));
                // Скелети тануть — справжні рядки з'являються каскадом
                javafx.animation.ParallelTransition out = new javafx.animation.ParallelTransition();
                for (Node n : usersList.getChildren()) {
                    javafx.animation.FadeTransition f = new javafx.animation.FadeTransition(edu.linkup.utils.Motion.T_FAST, n);
                    f.setToValue(0);
                    out.getChildren().add(f);
                }
                out.setOnFinished(e -> {
                    renderUsers();
                    int i = 0;
                    for (Node n : usersList.getChildren()) {
                        n.setOpacity(0);
                        n.setTranslateY(6);
                        javafx.animation.FadeTransition f = new javafx.animation.FadeTransition(edu.linkup.utils.Motion.T_BASE, n);
                        f.setToValue(1);
                        javafx.animation.TranslateTransition t = new javafx.animation.TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, n);
                        t.setToY(0);
                        javafx.animation.ParallelTransition p = new javafx.animation.ParallelTransition(f, t);
                        p.setDelay(javafx.util.Duration.millis(25 * Math.min(i++, 12)));
                        p.play();
                    }
                });
                out.play();
            });
        }, "cc-users").start();
    }

    private void renderUsers() {
        String q = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT).replace("~", "");
        List<Node> rows = new ArrayList<>();
        for (User u : allUsers) {
            if (!q.isEmpty()) {
                String hay = (displayName(u) + " " + nz(u.getEmail()) + " " + nz(u.getLinkTag())).toLowerCase(Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            rows.add(rowsById.computeIfAbsent(u.getId(), id -> buildUserRow(u)));
        }
        if (rows.isEmpty()) {
            rows.add(placeholder(allUsers.isEmpty()
                    ? tr("create_group.no_contacts", "Поки немає кого запросити")
                    : tr("create_group.nothing_found", "Нікого не знайдено"), false));
        }
        usersList.getChildren().setAll(rows);
    }

    private HBox buildUserRow(User u) {
        StackPane ava = avatarNode(u, 17);

        Label name = new Label(displayName(u));
        name.getStyleClass().add("cc-row-name");
        Label sub = new Label(u.getLinkTag() != null && !u.getLinkTag().isBlank() ? "~" + u.getLinkTag() : nz(u.getEmail()));
        sub.getStyleClass().add("cc-row-sub");
        VBox texts = new VBox(1, name, sub);
        HBox.setHgrow(texts, Priority.ALWAYS);

        SVGPath tick = new SVGPath();
        tick.setContent("M9 16.17L4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z");
        tick.getStyleClass().add("cc-check-tick");
        tick.setScaleX(0.6);
        tick.setScaleY(0.6);
        tick.setOpacity(0);
        StackPane check = new StackPane(tick);
        check.getStyleClass().add("cc-check");
        check.setMinSize(22, 22);
        check.setMaxSize(22, 22);

        HBox row = new HBox(12, ava, texts, check);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("cc-row");
        row.setOnMouseClicked(e -> toggleUser(u));
        return row;
    }

    private void toggleUser(User u) {
        boolean nowSelected = !selected.containsKey(u.getId());
        if (nowSelected) selected.put(u.getId(), u); else selected.remove(u.getId());
        HBox row = rowsById.get(u.getId());
        if (row != null) setRowSelected(row, nowSelected);
        if (nowSelected) addChip(u); else removeChip(u.getId());
        hideError();
        updateCreateState();
    }

    private void setRowSelected(HBox row, boolean on) {
        row.getStyleClass().remove("cc-row-selected");
        if (on) row.getStyleClass().add("cc-row-selected");
        StackPane check = (StackPane) row.getChildren().get(2);
        Node tick = check.getChildren().get(0);
        check.getStyleClass().remove("cc-check-on");
        if (on) check.getStyleClass().add("cc-check-on");
        ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, check);
        s.setFromX(on ? 0.7 : 1); s.setFromY(on ? 0.7 : 1);
        s.setToX(1); s.setToY(1);
        s.setInterpolator(SPRING);
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, tick);
        f.setToValue(on ? 1 : 0);
        new ParallelTransition(s, f).play();
    }

    private void addChip(User u) {
        StackPane ava = avatarNode(u, 9);
        String first = u.getFirstName() != null && !u.getFirstName().isBlank() ? u.getFirstName() : displayName(u);
        Label name = new Label(first);
        name.getStyleClass().add("cc-chip-name");
        SVGPath x = new SVGPath();
        x.setContent("M19 6.41L17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z");
        x.getStyleClass().add("cc-chip-x");
        x.setScaleX(0.45);
        x.setScaleY(0.45);
        HBox chip = new HBox(5, ava, name, new StackPane(x));
        chip.setAlignment(Pos.CENTER_LEFT);
        chip.getStyleClass().add("cc-chip");
        chip.setUserData(u.getId());
        chip.setOnMouseClicked(e -> toggleUser(u));
        chipsPane.getChildren().add(chip);
        chip.setScaleX(0.4);
        chip.setScaleY(0.4);
        ScaleTransition pop = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, chip);
        pop.setToX(1); pop.setToY(1);
        pop.setInterpolator(SPRING);
        pop.play();
    }

    private void removeChip(String userId) {
        for (Node n : new ArrayList<>(chipsPane.getChildren())) {
            if (userId.equals(n.getUserData())) {
                ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, n);
                s.setToX(0.3); s.setToY(0.3);
                FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, n);
                f.setToValue(0);
                ParallelTransition p = new ParallelTransition(s, f);
                p.setOnFinished(e -> chipsPane.getChildren().remove(n));
                p.play();
            }
        }
    }

    private StackPane avatarNode(User u, double r) {
        Circle bg = new Circle(r);
        Color base = colorFor(u.getId());
        bg.setFill(new LinearGradient(0, 0, 1, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, base.deriveColor(0, 0.75, 1.25, 1)), new Stop(1, base)));
        Label ini = new Label(initials(displayName(u)));
        ini.setStyle("-fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: " + Math.round(r * 0.75) + "px;");
        Circle img = new Circle(r);
        img.setFill(Color.TRANSPARENT);
        if (u.getAvatarUrl() != null && !u.getAvatarUrl().isBlank()) {
            Image image = new Image(u.getAvatarUrl(), r * 4, r * 4, true, true, true);
            image.progressProperty().addListener((o, a, v) -> {
                if (v.doubleValue() >= 1 && !image.isError()) img.setFill(new ImagePattern(image));
            });
        }
        StackPane box = new StackPane(bg, ini, img);
        box.setMinSize(r * 2, r * 2);
        box.setMaxSize(r * 2, r * 2);
        return box;
    }

    private Node placeholder(String text, boolean loading) {
        Label l = new Label(text);
        l.getStyleClass().add("cc-placeholder");
        HBox box = new HBox(10);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(24, 10, 24, 10));
        if (loading) {
            ProgressIndicator pi = new ProgressIndicator();
            pi.setMaxSize(18, 18);
            pi.getStyleClass().add("cc-loader");
            box.getChildren().add(pi);
        }
        box.getChildren().add(l);
        return box;
    }

    private static String displayName(User u) {
        String n = u.getFullName();
        if (n != null && !n.isBlank()) return n.trim();
        return u.getEmail() != null ? u.getEmail() : "User";
    }

    private static String nz(String s) { return s == null ? "" : s; }

    // ───────────────────────── стан кнопки ─────────────────────────

    private void updateCreateState() {
        int n = selected.size();
        lblSelectedCount.setText(String.valueOf(n));
        lblSelectedCount.setVisible(n > 0);
        boolean nameOk = mode == Mode.ADD_MEMBERS || (nameField.getText() != null && !nameField.getText().isBlank());
        boolean membersOk = switch (mode) {
            case GROUP, ADD_MEMBERS -> n > 0;
            case CHANNEL -> true;
        };
        boolean handleValid = mode != Mode.CHANNEL || !isPublic || handleOk;
        btnCreate.setDisable(busy || !(nameOk && membersOk && handleValid));
    }

    // ───────────────────────── дія ─────────────────────────

    @FXML
    protected void onCreate() {
        if (busy) return;
        String name = nameField.getText() == null ? "" : nameField.getText().trim();
        if (mode != Mode.ADD_MEMBERS && name.isEmpty()) {
            showError(tr("create_group.err_name", "Вкажіть назву"));
            shake(nameField);
            return;
        }
        if ((mode == Mode.GROUP || mode == Mode.ADD_MEMBERS) && selected.isEmpty()) {
            showError(tr("create_group.err_members", "Оберіть хоча б одну людину"));
            shake(chipsPane.getChildren().isEmpty() ? usersScroll : chipsPane);
            return;
        }

        busy = true;
        updateCreateState();
        String idle = btnCreate.getText();
        btnCreate.setText(tr("create_group.btn_creating", "Зачекайте…"));
        rootPane.setCursor(javafx.scene.Cursor.WAIT);

        final String desc = descField.getText() == null ? null : descField.getText().trim();
        final List<String> ids = new ArrayList<>(selected.keySet());
        final String handle = handleField.getText() == null ? null : handleField.getText().trim();
        final File avatar = avatarFile;

        new Thread(() -> {
            String chatId = null;
            String error = null;
            try {
                switch (mode) {
                    case GROUP -> chatId = supabaseService.createGroup(name, desc, ids, avatar);
                    case CHANNEL -> {
                        String url = avatar != null ? supabaseService.uploadFile(avatar, "channels") : null;
                        chatId = supabaseService.createChannel(name, desc, url, isPublic ? handle : null, isPublic, ids);
                    }
                    case ADD_MEMBERS -> {
                        supabaseService.addChatMembers(targetChat.getChatId(), ids);
                        chatId = targetChat.getChatId();
                    }
                }
            } catch (Exception e) {
                error = humanError(e.getMessage());
            }
            final String id = chatId, err = error;
            Platform.runLater(() -> {
                busy = false;
                rootPane.setCursor(null);
                if (id != null) {
                    if (onDone != null) onDone.accept(id);
                    close();
                } else {
                    btnCreate.setText(idle);
                    updateCreateState();
                    showError(err != null ? err : tr("create_group.err_generic", "Не вдалося. Спробуйте ще раз."));
                    shake(card);
                }
            });
        }, "cc-create").start();
    }

    private static String humanError(String raw) {
        if (raw == null) return null;
        String r = raw.toLowerCase(Locale.ROOT);
        if (r.contains("handle is already taken")) return tr("channel.handle_taken_full", "Ця @адреса вже зайнята");
        if (r.contains("invalid handle")) return tr("channel.handle_bad_full", "Невірна @адреса: 4–32 символи, латиниця, цифри, _");
        if (r.contains("needs a handle")) return tr("channel.handle_required", "Публічному каналу потрібна @адреса");
        if (r.contains("at least one member")) return tr("create_group.err_members", "Оберіть хоча б одну людину");
        if (r.contains("only owner") || r.contains("only channel")) return tr("chat_info.no_rights", "Недостатньо прав");
        return raw;
    }

    private void showError(String text) {
        errorLabel.setText(text);
        if (!errorLabel.isVisible()) {
            errorLabel.setManaged(true);
            errorLabel.setVisible(true);
            errorLabel.setOpacity(0);
            fade(errorLabel, 1);
        }
    }

    private void hideError() {
        if (errorLabel.isVisible()) {
            errorLabel.setVisible(false);
            errorLabel.setManaged(false);
        }
    }

    @FXML
    protected void onCancel() {
        if (!busy) close();
    }

    // ───────────────────────── анімації ─────────────────────────

    private void playEntry() {
        card.setScaleX(0.9);
        card.setScaleY(0.9);
        card.setTranslateY(16);
        card.setOpacity(0);
        ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, card);
        s.setToX(1); s.setToY(1);
        s.setInterpolator(SPRING);
        TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_SLOW, card);
        t.setToY(0);
        t.setInterpolator(SPRING);
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, card);
        f.setToValue(1);
        new ParallelTransition(s, t, f).play();

        int i = 0;
        for (Node n : content.getChildren()) {
            if (!n.isVisible()) continue;
            n.setOpacity(0);
            n.setTranslateY(10);
            FadeTransition nf = new FadeTransition(edu.linkup.utils.Motion.T_BASE, n);
            nf.setToValue(1);
            TranslateTransition nt = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, n);
            nt.setToY(0);
            nt.setInterpolator(SPRING);
            ParallelTransition p = new ParallelTransition(nf, nt);
            p.setDelay(Duration.millis(90 + 45 * i++));
            p.play();
        }
    }

    private void close() {
        if (closing) return;
        closing = true;
        ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, card);
        s.setToX(0.92); s.setToY(0.92);
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, rootPane);
        f.setToValue(0);
        ParallelTransition p = new ParallelTransition(s, f);
        p.setOnFinished(e -> { if (onClose != null) onClose.run(); });
        p.play();
    }

    private static void fade(Node n, double to) {
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, n);
        f.setToValue(to);
        f.play();
    }

    private static void shake(Node n) {
        if (n == null) return;
        TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_PRESS, n);
        t.setFromX(0);
        t.setByX(7);
        t.setCycleCount(6);
        t.setAutoReverse(true);
        t.setOnFinished(e -> n.setTranslateX(0));
        t.play();
    }
}
