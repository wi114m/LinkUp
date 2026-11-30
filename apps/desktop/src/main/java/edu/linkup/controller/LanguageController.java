package edu.linkup.controller;

import edu.linkup.utils.GlassModal;
import edu.linkup.utils.GlassPane;
import edu.linkup.utils.LanguageManager;
import edu.linkup.utils.TextGlitchTransition;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Labeled;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;

import java.util.ArrayList;
import java.util.List;

import static edu.linkup.utils.GlassModal.tr;

/** Мова інтерфейсу: скляна картка зі списком мов і живим перекладом прев'ю. */
public class LanguageController {

    private static final String IC_CHECK = "M9 16.17L4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z";

    /** code, назва рідною, назва-підпис, смуги прапора (h — горизонтальні, v — вертикальні). */
    private record Lang(String code, String nativeName, String region, char dir, String... stripes) { }

    private static final Lang[] LANGS = {
            new Lang("uk", "Українська", "Україна", 'h', "#0057B7", "#FFD700"),
            new Lang("en", "English", "United States / UK", 'u', "#B22234", "#FFFFFF", "#3C3B6E"),
            new Lang("de", "Deutsch", "Deutschland", 'h', "#000000", "#DD0000", "#FFCE00"),
            new Lang("pt", "Português", "Portugal / Brasil", 'p', "#006600", "#FF0000"),
            new Lang("es", "Español", "España", 's', "#AA151B", "#F1BF00", "#AA151B"),
            new Lang("fr", "Français", "France", 'v', "#0055A4", "#FFFFFF", "#EF4135"),
            new Lang("it", "Italiano", "Italia", 'v', "#009246", "#FFFFFF", "#CE2B37"),
    };

    @FXML private StackPane rootPane;
    @FXML private StackPane card;
    @FXML private GlassPane glass;
    @FXML private VBox pageList, langList;

    @FXML private Label lblTitle, lblSubtitle, lblSection;
    @FXML private Label lblPreviewTitle, lblPreviewStatus, lblPreviewMsg1, lblPreviewMsg2, lblPreviewInput;

    private MainController mainController;
    private Runnable onCloseAction;
    private boolean closing;
    private final List<HBox> rows = new ArrayList<>();

    public void setup(MainController main, Runnable onClose) {
        this.mainController = main;
        this.onCloseAction = onClose;

        rootPane.setOnMouseClicked(e -> { if (e.getTarget() == rootPane) onClose(); });
        rootPane.setOnKeyPressed(e -> { if (e.getCode() == KeyCode.ESCAPE) onClose(); });
        Platform.runLater(rootPane::requestFocus);

        String current = LanguageManager.getInstance().getCurrentLang();
        buildRows(current);
        applyTexts(false);

        GlassModal.playEntry(card);
        GlassModal.cascade(pageList.getChildren(), 120);
        GlassModal.cascade(rows, 220);
    }

    public void captureGlass(Node source) {
        GlassModal.capture(glass, card, rootPane, source);
    }

    // ───────────────────────── список мов ─────────────────────────

    private void buildRows(String current) {
        langList.getChildren().clear();
        rows.clear();
        for (Lang l : LANGS) {
            Label name = new Label(l.nativeName());
            name.getStyleClass().add("sec-row-title");
            Label region = new Label(l.region());
            region.getStyleClass().add("sec-row-sub");
            VBox text = new VBox(1, name, region);
            HBox.setHgrow(text, Priority.ALWAYS);

            Label code = new Label(l.code().toUpperCase());
            code.getStyleClass().add("gs-lang-code");

            StackPane radio = new StackPane(GlassModal.icon(IC_CHECK, "sec-radio-tick", 0.55));
            radio.getStyleClass().add("sec-radio");
            radio.setMinSize(20, 20);
            radio.setMaxSize(20, 20);

            HBox row = new HBox(12, flag(l), text, code, radio);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("sec-option");
            row.setUserData(l.code());
            row.setOnMouseClicked(e -> {
                GlassModal.press(row);
                select(l.code());
            });
            rows.add(row);
            langList.getChildren().add(row);
        }
        markSelected(current);
    }

    /** Круглий «прапорець» зі смуг — емодзі-прапори на Windows не малюються. */
    private Node flag(Lang l) {
        double s = 30;
        Group g = new Group();
        String[] c = l.stripes();
        switch (l.dir()) {
            case 'h' -> { for (int i = 0; i < c.length; i++) g.getChildren().add(rect(0, s * i / c.length, s, s / c.length + 0.5, c[i])); }
            case 'v' -> { for (int i = 0; i < c.length; i++) g.getChildren().add(rect(s * i / c.length, 0, s / c.length + 0.5, s, c[i])); }
            case 's' -> { // Іспанія: 1 : 2 : 1
                g.getChildren().addAll(rect(0, 0, s, s * 0.25, c[0]), rect(0, s * 0.25, s, s * 0.5, c[1]), rect(0, s * 0.75, s, s * 0.25, c[2]));
            }
            case 'p' -> { // Португалія: 2 : 3 вертикально
                g.getChildren().addAll(rect(0, 0, s * 0.4, s, c[0]), rect(s * 0.4, 0, s * 0.6, s, c[1]));
            }
            default -> { // США: смуги + синій кут
                int n = 7;
                for (int i = 0; i < n; i++) g.getChildren().add(rect(0, s * i / n, s, s / n + 0.5, i % 2 == 0 ? c[0] : c[1]));
                g.getChildren().add(rect(0, 0, s * 0.48, s * 4 / n, c[2]));
            }
        }
        Circle clip = new Circle(s / 2, s / 2, s / 2);
        g.setClip(clip);

        Circle ring = new Circle(s / 2);
        ring.setFill(Color.TRANSPARENT);
        ring.setStroke(Color.web("#80808059"));
        ring.setStrokeWidth(1);

        StackPane holder = new StackPane(g, ring);
        holder.getStyleClass().add("gs-flag");
        return holder;
    }

    private static Rectangle rect(double x, double y, double w, double h, String color) {
        Rectangle r = new Rectangle(x, y, w, h);
        r.setFill(Color.web(color));
        return r;
    }

    private void markSelected(String code) {
        for (HBox row : rows) {
            boolean on = code.equals(row.getUserData());
            row.getStyleClass().remove("sec-option-on");
            if (on) row.getStyleClass().add("sec-option-on");
            Node radio = row.getChildren().get(row.getChildren().size() - 1);
            radio.getStyleClass().remove("sec-radio-on");
            if (on) radio.getStyleClass().add("sec-radio-on");
        }
    }

    private void select(String code) {
        if (code.equals(LanguageManager.getInstance().getCurrentLang())) return;
        LanguageManager.getInstance().setLanguage(code);
        markSelected(code);
        applyTexts(true);
    }

    // ───────────────────────── тексти ─────────────────────────

    private void applyTexts(boolean glitch) {
        LanguageManager lm = LanguageManager.getInstance();
        set(lblTitle, GlassModal.sentence(tr("lang.title", "Мова")), glitch);
        set(lblSubtitle, tr("lang.subtitle", "Мова інтерфейсу застосунку"), glitch);
        set(lblSection, tr("lang.available_section", "Мови інтерфейсу"), glitch);
        set(lblPreviewTitle, tr("appearance.live_preview", "Живий перегляд"), glitch);
        set(lblPreviewStatus, tr("user_profile.status_online", "у мережі"), glitch);
        set(lblPreviewMsg1, lm.getString("appearance.msg_incoming_1"), glitch);
        set(lblPreviewMsg2, lm.getString("appearance.msg_outgoing_1"), glitch);
        set(lblPreviewInput, tr("main.input_prompt", "Повідомлення…"), glitch);
    }

    private static void set(Labeled node, String text, boolean glitch) {
        if (node == null || text == null || text.equals(node.getText())) return;
        if (glitch) new TextGlitchTransition(node, text).play();
        else node.setText(text);
    }

    @FXML protected void onClose() {
        if (closing) return;
        closing = true;
        GlassModal.playClose(card, rootPane, onCloseAction);
    }
}
