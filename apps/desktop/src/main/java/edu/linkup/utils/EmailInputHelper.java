package edu.linkup.utils;

import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;

import java.util.HashMap;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * Поле для email, яке не ламається через розкладку клавіатури.
 *
 * Якщо користувач друкує на українській/російській розкладці, символи автоматично
 * замінюються тими, що стоять на тій самій клавіші латинської розкладки:
 * "ю" → ".", "б" → ",", Shift+2 (") → "@", "ф" → "a" тощо.
 * Пробіли відкидаються, бо в email їх не буває.
 */
public final class EmailInputHelper {

    private static final Map<Character, Character> LAYOUT = new HashMap<>();
    private static final String EMAIL_REGEX = "^[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}$";

    static {
        String cyr = "йцукенгшщзхїфівапролджєячсмитьбюыэъёґ";
        String lat = "qwertyuiop[]asdfghjkl;'zxcvbnm,.s']`\\";
        for (int i = 0; i < cyr.length(); i++) {
            char c = cyr.charAt(i);
            char l = lat.charAt(i);
            LAYOUT.put(c, l);
            char upper = Character.toUpperCase(c);
            // Для літер — велика латинська; для розділових знаків (ю, б, х, ї, ж, є) — той самий символ
            LAYOUT.put(upper, Character.isLetter(l) ? Character.toUpperCase(l) : l);
        }
        LAYOUT.put('"', '@');  // Shift+2 на українській розкладці
        LAYOUT.put('№', '#');  // Shift+3
    }

    private EmailInputHelper() { }

    /** Перетворює текст, набраний не в тій розкладці. */
    public static String fixLayout(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder(text.length());
        for (char ch : text.toCharArray()) {
            if (Character.isWhitespace(ch)) continue;
            sb.append(LAYOUT.getOrDefault(ch, ch));
        }
        return sb.toString();
    }

    /** Чи є в тексті символи, яких не може бути в email (наприклад, інша розкладка). */
    public static boolean hasForeignChars(String text) {
        if (text == null) return false;
        for (char ch : text.toCharArray()) {
            if (ch > 127) return true;
        }
        return false;
    }

    public static boolean isValid(String email) {
        return email != null && !email.isBlank() && email.length() <= 254 && email.trim().matches(EMAIL_REGEX);
    }

    /** Підключає автовиправлення розкладки до поля. */
    public static void install(TextField field) {
        if (field == null) return;
        UnaryOperator<TextFormatter.Change> filter = change -> {
            if (change.isContentChange()) {
                String added = change.getText();
                String fixed = fixLayout(added);
                if (!fixed.equals(added)) {
                    int caretShift = fixed.length() - added.length();
                    change.setText(fixed);
                    change.setCaretPosition(change.getCaretPosition() + caretShift);
                    change.setAnchor(change.getAnchor() + caretShift);
                }
            }
            return change;
        };
        field.setTextFormatter(new TextFormatter<>(filter));
    }
}
