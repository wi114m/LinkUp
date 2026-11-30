package edu.linkup.utils;

import javafx.scene.image.Image;
import javafx.scene.image.ImageView;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Набір реакцій (як у Telegram). Малюються власними векторними емодзі LinkUp ({@link LuEmoji});
 * JavaFX на Windows малює системні емодзі чорно-білими, тому системні не використовуємо.
 * Набір має збігатися з ALLOWED_REACTIONS у функції messages.
 */
public final class Reactions {

    private Reactions() { }

    /** емодзі → назва файлу в /edu/linkup/images/reactions/. Порядок = порядок у панелі. */
    private static final Map<String, String> FILES = new LinkedHashMap<>();
    static {
        FILES.put("👍", "1f44d");
        FILES.put("❤️", "2764-fe0f");
        FILES.put("🔥", "1f525");
        FILES.put("😂", "1f602");
        FILES.put("😢", "1f622");
        FILES.put("🎉", "1f389");
        FILES.put("👎", "1f44e");
        FILES.put("🥰", "1f970");
        FILES.put("👏", "1f44f");
        FILES.put("😁", "1f601");
        FILES.put("🤔", "1f914");
        FILES.put("🤯", "1f92f");
        FILES.put("😱", "1f631");
        FILES.put("🤩", "1f929");
        FILES.put("🙏", "1f64f");
        FILES.put("💯", "1f4af");
    }

    /** Реакція на подвійний клік. */
    public static final String QUICK = "👍";
    /** Скільки реакцій видно в панелі до розгортання. */
    public static final int BAR_COUNT = 7;

    private static final Map<String, Image> CACHE = new HashMap<>();

    public static List<String> all() { return List.copyOf(FILES.keySet()); }

    public static boolean supported(String emoji) { return emoji != null && FILES.containsKey(emoji); }

    public static Image image(String emoji) {
        String file = FILES.get(emoji);
        if (file == null) return null;
        // Власні векторні емодзі LinkUp (у стилі додатка); PNG Twemoji — лише запасний варіант
        Image own = LuEmoji.image(emoji, 96);
        if (own != null) return own;
        return CACHE.computeIfAbsent(emoji, e -> {
            var in = Reactions.class.getResourceAsStream("/edu/linkup/images/reactions/" + file + ".png");
            return in == null ? null : new Image(in, 64, 64, true, true);
        });
    }

    public static ImageView view(String emoji, double size) {
        ImageView iv = new ImageView(image(emoji));
        iv.setFitWidth(size);
        iv.setFitHeight(size);
        iv.setPreserveRatio(true);
        iv.setSmooth(true);
        return iv;
    }
}
