package edu.linkup.controller.chat;

import javafx.geometry.VPos;
import javafx.scene.control.TextArea;
import javafx.scene.input.Clipboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.text.Text;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/**
 * Поле повідомлення: росте разом із текстом до {@link #MAX_LINES} рядків.
 * Enter — надіслати, Shift+Enter — новий рядок, ↑ у порожньому полі — редагувати останнє своє,
 * Ctrl+V — ще й файли та зображення.
 */
public class ChatInput extends TextArea {

    static final int MAX_LINES = 7;
    /** Відступ тексту згори й знизу; той самий у design.css (.chat-message-field .content). */
    private static final double PAD = 7;

    private final Text ruler = new Text();
    private Runnable onSend = () -> { };
    private BooleanSupplier onEditLast = () -> false;
    private BooleanSupplier onCancel = () -> false;
    private Predicate<Clipboard> onPaste = c -> false;

    public ChatInput() {
        setWrapText(true);
        setPrefRowCount(1);
        ruler.setTextOrigin(VPos.TOP);
        textProperty().addListener((o, a, b) -> requestLayout());
        promptTextProperty().addListener((o, a, b) -> requestLayout());
        fontProperty().addListener((o, a, b) -> requestLayout());
        widthProperty().addListener((o, a, b) -> { if (lines(b.doubleValue()) != lines(a.doubleValue())) javafx.application.Platform.runLater(this::requestLayout); });
        // Обробник доданий раніше за скін: спожита подія до стандартної вставки рядка не дійде.
        // Підказки згадок і команд ловлять Enter/стрілки ще раніше, фільтром.
        addEventHandler(KeyEvent.KEY_PRESSED, this::key);
    }

    public void setOnSend(Runnable r) { onSend = r; }
    /** Повертає true, якщо редагування почалось. */
    public void setOnEditLast(BooleanSupplier r) { onEditLast = r; }
    /** Повертає true, якщо було що скасувати (відповідь, редагування). */
    public void setOnCancel(BooleanSupplier r) { onCancel = r; }
    /** Повертає true, якщо вміст буфера забрано (файли, зображення). */
    public void setOnPaste(Predicate<Clipboard> r) { onPaste = r; }

    private void key(KeyEvent e) {
        if (e.isConsumed()) return;
        KeyCode k = e.getCode();
        boolean plain = !e.isShiftDown() && !e.isControlDown() && !e.isAltDown() && !e.isMetaDown();
        if (k == KeyCode.ENTER) {
            e.consume();
            if (e.isShiftDown() && !e.isControlDown()) replaceSelection("\n");
            else if (!e.isShiftDown() && !e.isAltDown()) onSend.run();
        } else if (k == KeyCode.UP && plain && getText().isEmpty()) {
            if (onEditLast.getAsBoolean()) e.consume();
        } else if (k == KeyCode.ESCAPE && plain) {
            if (onCancel.getAsBoolean()) e.consume();
        } else if (k == KeyCode.TAB && !e.isControlDown() && !e.isAltDown()) {
            e.consume();   // Tab переводить фокус, а не вставляє табуляцію
            fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "\t", "\t", KeyCode.TAB, e.isShiftDown(), true, false, false));
        }
    }

    @Override public void paste() {
        if (isEditable() && !isDisabled() && onPaste.test(Clipboard.getSystemClipboard())) return;
        super.paste();
    }

    private double textHeight(String s, double width) {
        ruler.setFont(getFont());
        ruler.setWrappingWidth(Math.max(0, width));
        ruler.setText(s);
        return ruler.getLayoutBounds().getHeight();
    }

    private int lines(double width) {
        double w = width - snappedLeftInset() - snappedRightInset();
        if (w <= 0) return 1;
        String s = getText() == null || getText().isEmpty() ? " " : getText();
        return (int) Math.max(1, Math.min(MAX_LINES, Math.round(textHeight(s, w) / textHeight("X", 0))));
    }

    @Override protected double computePrefHeight(double width) {
        double h = Math.ceil(textHeight("X", 0) * lines(width > 0 ? width : getWidth()));
        return snappedTopInset() + h + PAD * 2 + 1 + snappedBottomInset();
    }

    @Override protected double computeMinHeight(double width) { return computePrefHeight(width); }
    @Override protected double computeMaxHeight(double width) { return computePrefHeight(width); }
    @Override protected double computeMinWidth(double height) { return 40; }
    @Override protected double computePrefWidth(double height) { return 40; }
}
