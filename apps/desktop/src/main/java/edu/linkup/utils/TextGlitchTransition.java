package edu.linkup.utils;

import javafx.animation.Transition;
import javafx.scene.control.Labeled;
import javafx.util.Duration;
import java.util.Random;

public class TextGlitchTransition extends Transition {
    private final Labeled node;
    private final String targetText;

    // Набір символів для "глітчу" (Англійські, українські, цифри та спецсимволи)
    private final String GLITCH_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789@#$%&*<>АБВГДЄЖЗИІЇЙКЛМНОПРСТУФХЦЧШЩЬЮЯ";
    private final Random random = new Random();

    public TextGlitchTransition(Labeled node, String targetText) {
        this.node = node;
        this.targetText = targetText;
        // Тривалість ефекту (350 мілісекунд - оптимально для швидкого і красивого глітчу)
        setCycleDuration(Duration.millis(350));
    }

    @Override
    protected void interpolate(double frac) {
        // Коли анімація завершена (frac == 1.0), гарантовано ставимо фінальний текст
        if (frac == 1.0) {
            node.setText(targetText);
            return;
        }

        int length = targetText.length();
        // Рахуємо, скільки літер вже "розшифровано" (закріплено)
        int lockedChars = (int) (length * frac);

        StringBuilder sb = new StringBuilder();

        // 1. Додаємо вже закріплені правильні літери
        sb.append(targetText.substring(0, lockedChars));

        // 2. Додаємо рандомні символи для решти довжини
        for (int i = lockedChars; i < length; i++) {
            // Зберігаємо пробіли на своїх місцях, щоб текст не "стрибав"
            if (Character.isWhitespace(targetText.charAt(i))) {
                sb.append(" ");
            } else {
                sb.append(GLITCH_CHARS.charAt(random.nextInt(GLITCH_CHARS.length())));
            }
        }

        node.setText(sb.toString());
    }
}