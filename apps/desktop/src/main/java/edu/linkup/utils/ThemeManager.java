package edu.linkup.utils;

import javafx.scene.Parent;
import javafx.scene.Scene;
import java.io.*;
import java.util.Collections;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;

public class ThemeManager {
    private static ThemeManager instance;

    /** Світла, темна або як у Windows. */
    public enum Mode { LIGHT, DARK, SYSTEM }

    public static final String DEFAULT_ACCENT = Design.ACCENT;
    /** Попередні кольори за замовчуванням: якщо збережено один із них, користувач акцент не обирав. */
    private static final Set<String> LEGACY_DEFAULT_ACCENTS = Set.of("#6c5ce7", "#007aff");

    private Mode mode = Mode.LIGHT;
    private boolean isDarkMode = false;
    private String currentAccent = DEFAULT_ACCENT;

    // Використовуємо Set (колекцію) для збереження ВСІХ активних вікон додатку
    private final Set<Scene> activeScenes = Collections.synchronizedSet(new HashSet<>());

    private static final String CONFIG_DIR = System.getProperty("user.home") + File.separator + ".linkup";
    private static final String CONFIG_FILE = CONFIG_DIR + File.separator + "theme.properties";
    private Runnable onThemeChanged;
    private String customBackgroundPath = null;
    private final java.util.List<String> recentBackgrounds = new java.util.ArrayList<>();
    private double bgBlur = 0.0;

    private ThemeManager() {
        loadSettings();
    }

    public static ThemeManager getInstance() {
        if (instance == null) {
            instance = new ThemeManager();
        }
        return instance;
    }

    public String getCustomBackgroundPath() {
        return customBackgroundPath;
    }

    public void setCustomBackgroundPath(String path) {
        boolean overPack = pack != null && pack.wallpaper != null && !ownWall;
        if (java.util.Objects.equals(this.customBackgroundPath, path) && !overPack) return;
        ownWall = true;
        this.customBackgroundPath = path;
        saveSettings();
        fireBackgroundChanged();   // тема не змінилась — перемальовуємо лише фон
    }

    private Runnable onBackgroundChanged;

    /** Колбек «змінились шпалери або розмиття» (без перезастосування теми до всіх вікон). */
    public void setOnBackgroundChanged(Runnable callback) { this.onBackgroundChanged = callback; }

    private void fireBackgroundChanged() {
        if (onBackgroundChanged != null) javafx.application.Platform.runLater(onBackgroundChanged);
    }

    // Реєструємо сцену в список активних вікон і відразу застосовуємо до неї тему
    public void setScene(Scene scene) {
        if (scene != null) {
            activeScenes.add(scene);
            applyThemeToScene(scene);

            // Якщо вікно закривається — видаляємо його з пам'яті, щоб не було витоку пам'яті (Memory Leak)
            if (scene.getWindow() != null) {
                scene.getWindow().setOnHidden(e -> activeScenes.remove(scene));
            }
        }
    }

    public boolean isDarkMode() {
        return isDarkMode;
    }

    public String getCurrentAccent() {
        return currentAccent;
    }

    // ── тема з файлу ──

    private ThemePack pack;
    /** Акцент, який повернеться, коли тему з файлу вимкнуть. */
    private String ownAccent = DEFAULT_ACCENT;
    /** Фон чату вибрали вже після теми з картинкою — тоді діє він. */
    private boolean ownWall;

    /** Активна тема з файлу або null. */
    public ThemePack getPack() { return pack; }

    /** Увімкнути тему з файлу; null — повернути звичайні кольори. */
    public void setPack(ThemePack p) {
        ownWall = false;
        usePack(p);
        if (p == null) isDarkMode = mode == Mode.SYSTEM ? systemDark() : mode == Mode.DARK;
        applyTheme();
        saveSettings();
    }

    private void usePack(ThemePack p) {
        if (pack == null) ownAccent = currentAccent;
        pack = p;
        Design.use(p);
        currentAccent = p == null ? ownAccent : p.accent();
        if (p != null) isDarkMode = p.dark;
    }

    /** Фон чату: картинка або колір, розмиття, притлумлення кольором тла, ширина плитки (0 — на весь чат). */
    public record Wall(String path, double blur, double dim, double tile) { }

    /** Що малювати під чатом. Картинка теми важливіша за власні шпалери, а власні — за колір теми. */
    public Wall wall() {
        if (pack != null && pack.wallpaper != null && !ownWall) {
            String file = pack.wallpaperFile();
            if (file != null) return new Wall(file, pack.wallpaper.blur(), pack.wallpaper.dim(), pack.wallpaper.tile());
        }
        if (customBackgroundPath == null && pack != null) return new Wall(pack.chatBackground(), 0, 0, 0);
        return new Wall(customBackgroundPath, bgBlur, 0, 0);
    }

    public Mode getMode() { return mode; }

    public void setMode(Mode mode) {
        this.mode = mode;
        boolean had = pack != null;
        if (had) usePack(null);
        boolean dark = mode == Mode.SYSTEM ? systemDark() : mode == Mode.DARK;
        boolean changed = had || dark != isDarkMode;
        isDarkMode = dark;
        if (changed) applyTheme();
        saveSettings();
    }

    /** Режим «як у системі»: Windows могла змінити тему, поки вікно було неактивне. Читає реєстр, тож лише з фону. */
    public void syncWithSystem() {
        if (mode != Mode.SYSTEM || pack != null) return;
        boolean dark = systemDark();
        javafx.application.Platform.runLater(() -> {
            if (mode != Mode.SYSTEM || pack != null || dark == isDarkMode) return;
            isDarkMode = dark;
            applyTheme();
        });
    }

    /** Чи стоїть у системі темна тема для програм. Не вдалося прочитати — світла. */
    private static boolean systemDark() {
        if (Os.LINUX) {
            String scheme = Os.run(2, null, "gsettings", "get", "org.gnome.desktop.interface", "color-scheme");
            if (scheme != null && scheme.contains("prefer-")) return scheme.contains("prefer-dark");
            String gtk = Os.run(2, null, "gsettings", "get", "org.gnome.desktop.interface", "gtk-theme");
            return gtk != null && gtk.toLowerCase().contains("dark");
        }
        if (!Os.WINDOWS) return false;
        try {
            Process p = new ProcessBuilder("reg", "query",
                    "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize", "/v", "AppsUseLightTheme")
                    .redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes());
            return out.contains("AppsUseLightTheme") && out.trim().endsWith("0x0");
        } catch (IOException e) {
            return false;
        }
    }

    /** Наново застосувати поточну тему до всіх вікон. */
    public void reapply() {
        applyTheme();
    }

    public void setAccentColor(String colorHex) {
        if (pack != null) {   // свій акцент — це вже не тема з файлу
            usePack(null);
            isDarkMode = mode == Mode.SYSTEM ? systemDark() : mode == Mode.DARK;
        }
        this.currentAccent = colorHex;
        applyTheme();
        saveSettings();
    }

    public void setOnThemeChanged(Runnable callback) {
        this.onThemeChanged = callback;
    }

    // Оновлює тему у ВСІХ зареєстрованих вікнах одночасно
    private void applyTheme() {
        // Очищаємо список від снульованих або закритих сцен
        activeScenes.removeIf(scene -> scene == null || scene.getRoot() == null);

        synchronized (activeScenes) {
            for (Scene scene : activeScenes) {
                applyThemeToScene(scene);
            }
        }

        System.out.println("applyTheme: isDark=" + isDarkMode + ", к-сть вікон=" + activeScenes.size());

        if (onThemeChanged != null) {
            javafx.application.Platform.runLater(onThemeChanged);
        }
    }

    // Накладання стилів на конкретну сцену
    private void applyThemeToScene(Scene scene) {
        if (scene == null || scene.getRoot() == null) return;

        Parent root = scene.getRoot();

        root.setStyle(Design.rootStyle(isDarkMode, currentAccent));

        // Перемикаємо CSS класи для теми
        root.getStyleClass().removeAll("theme-dark", "theme-light");
        root.getStyleClass().add(isDarkMode ? "theme-dark" : "theme-light");
    }

    private void saveSettings() {
        new Thread(() -> {
            try {
                File directory = new File(CONFIG_DIR);
                if (!directory.exists()) {
                    directory.mkdirs();
                }

                Properties props = new Properties();
                props.setProperty("dark_mode", String.valueOf(isDarkMode));
                props.setProperty("theme_mode", mode.name());
                props.setProperty("accent_color", pack != null ? ownAccent : currentAccent);
                props.setProperty("theme_pack", pack != null ? pack.id : "");
                props.setProperty("own_wall", String.valueOf(ownWall));
                props.setProperty("custom_bg_path", customBackgroundPath != null ? customBackgroundPath : "");

                // Зберігаємо блюр та історію (через кому)
                props.setProperty("bg_blur", String.valueOf(bgBlur));
                props.setProperty("recent_bgs", String.join(",", recentBackgrounds));

                try (FileOutputStream out = new FileOutputStream(CONFIG_FILE)) {
                    props.store(out, "LinkUp Theme Settings");
                    System.out.println("Тему збережено: Dark=" + isDarkMode + ", Accent=" + currentAccent);
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
        }).start();
    }

    private void loadSettings() {
        File file = new File(CONFIG_FILE);
        if (!file.exists()) {
            return;
        }

        try (FileInputStream in = new FileInputStream(file)) {
            Properties props = new Properties();
            props.load(in);

            // Старі версії знали лише dark_mode
            String m = props.getProperty("theme_mode");
            if (m == null) mode = Boolean.parseBoolean(props.getProperty("dark_mode", "false")) ? Mode.DARK : Mode.LIGHT;
            else try { mode = Mode.valueOf(m); } catch (IllegalArgumentException e) { mode = Mode.LIGHT; }
            isDarkMode = mode == Mode.SYSTEM ? systemDark() : mode == Mode.DARK;
            currentAccent = props.getProperty("accent_color", DEFAULT_ACCENT);
            if (LEGACY_DEFAULT_ACCENTS.contains(currentAccent.toLowerCase())) currentAccent = DEFAULT_ACCENT;

            ownWall = Boolean.parseBoolean(props.getProperty("own_wall", "false"));
            String packId = props.getProperty("theme_pack", "");
            if (!packId.isEmpty()) {
                ThemePack p = ThemePack.find(packId);
                if (p != null) usePack(p);
            }

            String bgPath = props.getProperty("custom_bg_path", "");
            this.customBackgroundPath = bgPath.isEmpty() ? null : bgPath;

            // Зчитуємо блюр та розпаршуємо історію фонів
            this.bgBlur = Double.parseDouble(props.getProperty("bg_blur", "0.0"));
            String recentStr = props.getProperty("recent_bgs", "");
            this.recentBackgrounds.clear();
            if (!recentStr.isEmpty()) {
                for (String s : recentStr.split(",")) {
                    if (!s.trim().isEmpty()) this.recentBackgrounds.add(s.trim());
                }
            }

            System.out.println("Тему завантажено! Колір: " + currentAccent + ", Фон: " + customBackgroundPath + ", Блюр: " + bgBlur);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public java.util.List<String> getRecentBackgrounds() {
        return recentBackgrounds;
    }

    public double getBgBlur() {
        return bgBlur;
    }

    public void setBgBlur(double bgBlur) {
        if (this.bgBlur == bgBlur) return;
        this.bgBlur = bgBlur;
        saveSettings();
        fireBackgroundChanged();
    }

    // Розумне додавання в історію: без дублікатів, максимум 4 елементи
    public void addBackgroundToHistory(String path) {
        if (path == null || path.isEmpty()) return;
        recentBackgrounds.remove(path); // видаляємо старий дублікат, якщо був
        recentBackgrounds.add(0, path); // додаємо на самий початок
        if (recentBackgrounds.size() > 4) {
            recentBackgrounds.remove(recentBackgrounds.size() - 1); // видаляємо 5-й зайвий
        }
        saveSettings();
    }
}