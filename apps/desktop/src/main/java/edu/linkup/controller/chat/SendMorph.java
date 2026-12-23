package edu.linkup.controller.chat;

import edu.linkup.utils.Motion;
import edu.linkup.utils.Shots;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextInputControl;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Text;

/**
 * Надсилання, як на телефоні: слова просто в полі вводу стають бульбашкою, вона пружно летить на своє місце,
 * а сусідні повідомлення розступаються. Голосове так само виростає з панелі запису, файл — зі скріпки.
 * Летять знімки; справжня бульбашка весь цей час уже стоїть у стрічці, прозора.
 */
public final class SendMorph {

    /** За цей час пружина вже стоїть, мс. */
    private static final double TOTAL = 600;
    /** Спершу бульбашка набирає колір на місці і лише тоді відривається. */
    private static final double LIFT_OFF = 60;
    private static final double PAD_X = 12, PAD_Y = 8, RADIUS = 16;

    private static Motion.Run running;

    private SendMorph() { }

    /** Звідки летимо. Знімати до того, як поле очистять або панель сховають. */
    public static final class Start {
        double x, y, w, h;
        double textX, textY, fontSize;
        boolean words;
        Color fill;
        ImageView ghost;
        double ghostX, ghostY;
        RowWave wave;

        /** Звичайна поява: летіти нізвідки, але рядки розступляться. */
        public static Start none() { return new Start(); }

        /** Чи є форма, з якої виростає бульбашка. */
        public boolean flies() { return w > 0; }

        /** Слова в полі вводу. */
        public static Start words(TextInputControl input, Color fallback) {
            if (Motion.reduced() || input.getScene() == null) return null;
            Text text = null;
            for (Node n : input.lookupAll(".text"))
                if (n instanceof Text t && t.getText() != null && !t.getText().isBlank() && t.getText().equals(input.getText())) text = t;
            if (text == null) return null;
            Bounds field = input.localToScene(input.getLayoutBounds());
            Bounds b = text.localToScene(text.getLayoutBounds());
            if (b.getHeight() > field.getHeight() + 2) return shape(input.getParent(), fallback);   // довгий текст прокручено: летить уся капсула
            Start s = new Start();
            s.words = true;
            s.textX = Math.max(field.getMinX(), b.getMinX());   // довгий рядок прокручено вліво — видно лише кінець
            s.textY = b.getMinY();
            s.fontSize = input.getFont().getSize();
            s.x = s.textX - PAD_X;
            s.y = s.textY - PAD_Y;
            s.w = Math.min(field.getMaxX(), b.getMaxX()) + PAD_X - s.x;
            s.h = b.getHeight() + PAD_Y * 2;
            s.fill = solid(input.getParent(), fallback);
            s.ghost = Shots.of(input);
            s.ghostX = field.getMinX();
            s.ghostY = field.getMinY();
            return s;
        }

        /** Готова форма: панель запису, скріпка. */
        public static Start shape(Node node, Color fallback) {
            if (Motion.reduced() || node == null || node.getScene() == null || !node.isVisible()) return null;
            Bounds b = node.localToScene(node.getLayoutBounds());
            if (b.getWidth() < 1) return null;
            Start s = new Start();
            s.x = b.getMinX();
            s.y = b.getMinY();
            s.w = b.getWidth();
            s.h = b.getHeight();
            s.fill = solid(node, fallback);
            s.ghost = Shots.of(node);
            s.ghostX = s.x;
            s.ghostY = s.y;
            return s;
        }

        /** Де зараз стоять рядки (викликати просто перед вставкою нового). */
        public Start rows(VBox list, ScrollPane scroll) {
            wave = new RowWave(list, scroll);
            return this;
        }
    }

    /**
     * @param root вікно, над яким летить бульбашка
     * @param row  рядок нового повідомлення, уже вставлений і розкладений
     */
    public static void run(Pane root, HBox row, Start s) {
        if (running != null) running.finish();
        if (s == null || Motion.reduced() || row == null || row.getScene() == null || row.getChildren().isEmpty()) return;
        if (!s.flies()) {
            s.wave.start();
            running = Motion.run(TOTAL, s.wave::frame, () -> row.getScene() != null, () -> { running = null; s.wave.end(); });
            return;
        }
        if (!(row.getChildren().get(row.getChildren().size() - 1) instanceof VBox bubble) || bubble.getWidth() <= 0) return;

        Node words = s.words ? wordsOf(bubble) : null;
        ImageView text = words == null ? null : Shots.of(words);
        if (text != null) words.setOpacity(0);
        ImageView rest = Shots.of(bubble);
        if (text != null) words.setOpacity(1);
        if (rest == null) return;
        Color accent = bubble.getBackground() == null ? null : color(bubble);
        boolean bare = accent == null;   // стікер чи картка без бульбашки
        Node glyphs = text == null ? null : words.lookup(".text");
        Point2D inWords = glyphs == null || glyphs == words ? Point2D.ZERO
                : words.sceneToLocal(glyphs.localToScene(glyphs.getLayoutBounds().getMinX(), glyphs.getLayoutBounds().getMinY()));
        double sizeK = words instanceof Labeled l && l.getFont().getSize() > 0 ? s.fontSize / l.getFont().getSize() : 1;

        double startW = s.w;
        if (text != null)   // у бульбашці рядки переносяться інакше, ніж у полі, — слова мають уміститись одразу
            startW = Math.max(s.w, Math.min(root.getWidth() - s.x - 8, text.getFitWidth() * sizeK + PAD_X * 2));
        final double w0 = startW;

        Rectangle shape = new Rectangle();
        shape.setManaged(false);
        Rectangle clip = new Rectangle();
        Pane inside = new Pane(rest);
        inside.setManaged(false);
        inside.setClip(clip);
        Pane layer = new Pane(shape, inside);
        layer.setManaged(false);
        layer.setMouseTransparent(true);
        if (s.ghost != null) layer.getChildren().add(s.ghost);
        if (text != null) layer.getChildren().add(text);
        root.getChildren().add(layer);
        bubble.setOpacity(0);
        if (s.wave != null) s.wave.start();

        running = Motion.run(TOTAL, ms -> {
            double t = Math.max(0, ms - LIFT_OFF) / 1000;
            // угору — пружина з легким перельотом, убік — без нього: виходить дуга
            double ky = Motion.spring(t, 15, 0.62), kx = Motion.spring(t, 19, 1);
            // ціль — щокадру: стрічка ще може доїжджати
            Point2D to = root.sceneToLocal(bubble.localToScene(0, 0));
            Point2D at = root.sceneToLocal(s.x, s.y);
            double left = lerp(at.getX(), to.getX(), kx), top = lerp(at.getY(), to.getY(), ky);
            double right = lerp(at.getX() + w0, to.getX() + bubble.getWidth(), kx);
            double bottom = lerp(at.getY() + s.h, to.getY() + bubble.getHeight(), ky);
            double w = Math.max(1, right - left), h = Math.max(1, bottom - top);
            double color = clamp(ms / 80);
            box(shape, left, top, w, h);
            box(clip, left, top, w, h);
            if (bare) shape.setOpacity(1 - color);
            else shape.setFill(s.fill.interpolate(accent, color));

            if (s.ghost != null) {
                double gone = 1 - clamp(ms / (text != null ? 48 : 110));
                s.ghost.setOpacity(gone);
                Point2D g = root.sceneToLocal(s.ghostX, s.ghostY);
                s.ghost.relocate(g.getX() + left - at.getX(), g.getY() + top - at.getY());
            }
            if (text != null) {
                Point2D end = root.sceneToLocal(words.localToScene(inWords));
                Point2D begin = root.sceneToLocal(s.textX, s.textY);
                double k = lerp(sizeK, 1, clamp(ms / 260));
                text.setFitWidth(rest.getFitWidth() <= 0 ? 0 : words.getLayoutBounds().getWidth() * k);
                text.setFitHeight(words.getLayoutBounds().getHeight() * k);
                text.relocate(lerp(begin.getX(), end.getX(), kx) - inWords.getX() * k, lerp(begin.getY(), end.getY(), ky) - inWords.getY() * k);
                text.setOpacity(clamp((ms - 12) / 36));
                // час і цитата тримаються правого нижнього кута й проявляються дорогою
                rest.setOpacity(clamp((ms - 200) / 130) * clamp(1 - (bubble.getWidth() - w) / 10));   // вузька бульбашка — час ще наліз би на слова
                rest.relocate(right - bubble.getWidth(), bottom - bubble.getHeight());
            } else {
                rest.setOpacity(clamp((ms - 90) / 140));
                rest.relocate(bare ? right - bubble.getWidth() : left, (top + bottom - bubble.getHeight()) / 2);
            }
            if (s.wave != null) s.wave.frame(ms);
        }, () -> row.getScene() != null, () -> {
            running = null;
            bubble.setOpacity(1);
            root.getChildren().remove(layer);
            if (s.wave != null) s.wave.end();
        });
    }

    private static Node wordsOf(VBox bubble) {
        for (Node n : bubble.getChildren()) if (n.getProperties().containsKey("adaptive-text")) return n;
        return null;
    }

    private static void box(Rectangle r, double x, double y, double w, double h) {
        r.setX(x);
        r.setY(y);
        r.setWidth(w);
        r.setHeight(h);
        double arc = Math.min(RADIUS * 2, h);
        r.setArcWidth(arc);
        r.setArcHeight(arc);
    }

    /** Колір фону вузла, якщо він майже непрозорий; інакше запасний (поле теми). */
    private static Color solid(Node n, Color fallback) {
        Color c = n instanceof Region r ? color(r) : null;
        return c != null && c.getOpacity() > 0.8 ? c : fallback;
    }

    private static Color color(Region r) {
        if (r.getBackground() == null || r.getBackground().getFills().isEmpty()) return null;
        Paint p = r.getBackground().getFills().get(r.getBackground().getFills().size() - 1).getFill();
        return p instanceof Color c && c.getOpacity() > 0.05 ? c : null;
    }

    static double clamp(double v) { return v < 0 ? 0 : Math.min(1, v); }

    static double lerp(double a, double b, double t) { return a + (b - a) * t; }
}
