package edu.linkup.utils;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.prefs.Preferences;

/**
 * Налаштування із сервера: вимикачі, числа, тексти, оголошення. Копія лежить на диску, тож діє
 * з першої секунди й без мережі. Немає ні сервера, ні копії — усе працює, як зібрано.
 */
public final class RemoteConfig {

    private RemoteConfig() { }

    public static final String POLLS = "polls", FOLDERS = "folders", CALLS = "calls";

    private static final long EVERY_MS = 10 * 60_000L, RETRY_MS = 60_000L;
    private static final Path FILE = Path.of(System.getProperty("user.home"), ".linkup", "app-config.json");
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Preferences PREFS = Preferences.userNodeForPackage(RemoteConfig.class);

    private static volatile RemoteRules.Data data = saved();
    private static volatile Runnable onChange;
    private static long askedAt;
    private static String askedFor;

    @SuppressWarnings("unchecked")
    private static RemoteRules.Data saved() {
        try {
            if (Files.isRegularFile(FILE)) return RemoteRules.parse(JSON.readValue(FILE.toFile(), Map.class));
        } catch (Exception e) {
            System.err.println("[app-config] збережена копія: " + e.getMessage());
        }
        return new RemoteRules.Data();
    }

    /**
     * Звірити з сервером: не частіше ніж раз на 10 хвилин, а після зміни сеансу — одразу.
     * Блокує потік на час запиту, тож викликати лише з фону.
     */
    public static synchronized void refresh() {
        long now = System.nanoTime() / 1_000_000;
        String who = EdgeFunctionClient.getSessionToken();
        if (askedAt != 0 && now < askedAt + EVERY_MS && Objects.equals(who, askedFor)) return;
        askedAt = now;
        askedFor = who;
        try {
            Map<String, Object> r = EdgeFunctionClient.action("app-config", "get", "rev", data.rev);
            if (Boolean.TRUE.equals(r.get("same")) || !r.containsKey("rev")) return;
            data = RemoteRules.parse(r);
            Files.createDirectories(FILE.getParent());
            JSON.writeValue(FILE.toFile(), r);
            Runnable l = onChange;
            if (l != null) javafx.application.Platform.runLater(l);
        } catch (Exception e) {
            askedAt = now - EVERY_MS + RETRY_MS;   // діє збережене; спробуємо за хвилину
        }
    }

    /** Прийшли нові налаштування (викликається в потоці JavaFX). */
    public static void setOnChange(Runnable r) { onChange = r; }

    public static boolean on(String flag) { return data.on(flag); }

    /** Скільки можна скасувати надсилання. */
    public static long undoMs() { return (long) data.num("undo_ms", OutboxQueue.UNDO_MS, 1000, 15_000); }

    /** Найбільший розмір GIF і фото «без стиснення», байти. */
    public static long rawImageLimit() { return (long) (data.num("raw_image_mb", 5, 1, 10) * 1_000_000); }

    /** Заміна тексту інтерфейсу або null. Ключ на сервері — український текст, спільний з Android. */
    static String text(String lang, String ukrainian) {
        Map<String, String> m = data.texts.get(lang);
        return m == null ? null : m.get(ukrainian);
    }

    static boolean hasTexts(String lang) { return data.texts.containsKey(lang); }

    /** Оголошення, яке зараз треба показати, або null. */
    public static RemoteRules.Banner banner() {
        RemoteRules.Banner b = data.banner;
        if (b == null || !b.active(Instant.now()) || b.id().equals(PREFS.get("banner_closed", null))) return null;
        return b;
    }

    public static void closeBanner(String id) { PREFS.put("banner_closed", id); }
}
