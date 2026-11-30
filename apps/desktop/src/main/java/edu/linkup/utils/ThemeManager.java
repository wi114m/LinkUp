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

    /** systemBlue з iOS. */
    public static final String DEFAULT_ACCENT = "#007AFF";
    private static final String LEGACY_DEFAULT_ACCENT = "#6c5ce7";

    private boolean isDarkMode = false;
    private String currentAccent = DEFAULT_ACCENT;

    // 🔥 Використовуємо Set (колекцію) для збереження ВСІХ активних вікон додатку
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
        if (java.util.Objects.equals(this.customBackgroundPath, path)) return;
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

    // 🔥 Реєструємо сцену в список активних вікон і відразу застосовуємо до неї тему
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

    public void setDarkMode(boolean darkMode) {
        this.isDarkMode = darkMode;
        applyTheme();
        saveSettings();
    }

    public void setAccentColor(String colorHex) {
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

        // Базові змінні для обох тем
        StringBuilder styleBuilder = new StringBuilder();
        styleBuilder.append("-fx-accent: ").append(currentAccent).append(";\n");
        styleBuilder.append("-fx-accent-light: ").append(currentAccent).append(";\n");
        styleBuilder.append("-fx-accent-glow: ").append(currentAccent).append("66;\n");

        // Палітра iOS 18 (systemBackground / secondarySystemBackground / label / secondaryLabel / separator / fill)
        styleBuilder.append("-fx-accent-soft: ").append(currentAccent).append("24;\n");
        if (isDarkMode) {
            styleBuilder.append("-fx-bg-primary: #1c1c1e;\n")
                    .append("-fx-bg-secondary: #000000;\n")
                    .append("-fx-bg-elevated: #2c2c2e;\n")
                    .append("-fx-bg-glass: rgba(28, 28, 30, 0.90);\n")
                    .append("-fx-bg-glass-heavy: rgba(28, 28, 30, 0.96);\n")
                    .append("-fx-text-primary: #ffffff;\n")
                    .append("-fx-text-secondary: #98989f;\n")
                    .append("-fx-text-muted: #8d8d93;\n")
                    .append("-fx-text-inverted: #000000;\n")
                    .append("-fx-divider-color: rgba(84, 84, 88, 0.45);\n")
                    .append("-fx-shadow-color: rgba(0, 0, 0, 0.5);\n")
                    .append("-fx-separator-color: rgba(84, 84, 88, 0.65);\n")
                    .append("-fx-ios-fill: rgba(118, 118, 128, 0.24);\n")
                    .append("-fx-ios-fill-hover: rgba(118, 118, 128, 0.32);\n")
                    .append("-fx-bubble-in: #26252a;\n")
                    .append("-fx-ios-green: #30d158;\n")
                    .append("-fx-danger: #ff453a;\n")
                    .append("-fx-glass-item: rgba(118, 118, 128, 0.24);\n")
                    .append("-fx-glass-item-hover: rgba(118, 118, 128, 0.32);\n");
        } else {
            styleBuilder.append("-fx-bg-primary: #ffffff;\n")
                    .append("-fx-bg-secondary: #f2f2f7;\n")
                    .append("-fx-bg-elevated: #ffffff;\n")
                    .append("-fx-bg-glass: rgba(255, 255, 255, 0.90);\n")
                    .append("-fx-bg-glass-heavy: rgba(255, 255, 255, 0.96);\n")
                    .append("-fx-text-primary: #000000;\n")
                    .append("-fx-text-secondary: #6c6c70;\n")   // secondaryLabel, ≥4.5:1 на білому
                    .append("-fx-text-muted: #6c6c70;\n")
                    .append("-fx-text-inverted: #ffffff;\n")
                    .append("-fx-divider-color: rgba(60, 60, 67, 0.18);\n")
                    .append("-fx-shadow-color: rgba(0, 0, 0, 0.08);\n")
                    .append("-fx-separator-color: rgba(60, 60, 67, 0.29);\n")
                    .append("-fx-ios-fill: rgba(118, 118, 128, 0.12);\n")
                    .append("-fx-ios-fill-hover: rgba(118, 118, 128, 0.20);\n")
                    .append("-fx-bubble-in: #e9e9eb;\n")
                    .append("-fx-ios-green: #34c759;\n")
                    .append("-fx-danger: #ff3b30;\n")
                    .append("-fx-glass-item: rgba(118, 118, 128, 0.12);\n")
                    .append("-fx-glass-item-hover: rgba(118, 118, 128, 0.20);\n");
        }

        // Встановлюємо інлайн стиль
        root.setStyle(styleBuilder.toString());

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
                props.setProperty("accent_color", currentAccent);
                props.setProperty("custom_bg_path", customBackgroundPath != null ? customBackgroundPath : "");

                // 🔥 АДАПТАЦІЯ: Зберігаємо блюр та історію (через кому)
                props.setProperty("bg_blur", String.valueOf(bgBlur));
                props.setProperty("recent_bgs", String.join(",", recentBackgrounds));

                try (FileOutputStream out = new FileOutputStream(CONFIG_FILE)) {
                    props.store(out, "LinkUp Theme Settings");
                    System.out.println("🎨 Тему збережено: Dark=" + isDarkMode + ", Accent=" + currentAccent);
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

            String darkVal = props.getProperty("dark_mode", "false");
            this.isDarkMode = Boolean.parseBoolean(darkVal);
            this.currentAccent = props.getProperty("accent_color", DEFAULT_ACCENT);
            // Старий фіолетовий за замовчуванням → системний синій iOS (свідомо обраний колір не чіпаємо)
            if (LEGACY_DEFAULT_ACCENT.equalsIgnoreCase(this.currentAccent)) this.currentAccent = DEFAULT_ACCENT;

            String bgPath = props.getProperty("custom_bg_path", "");
            this.customBackgroundPath = bgPath.isEmpty() ? null : bgPath;

            // 🔥 АДАПТАЦІЯ: Зчитуємо блюр та розпаршуємо історію фонів
            this.bgBlur = Double.parseDouble(props.getProperty("bg_blur", "0.0"));
            String recentStr = props.getProperty("recent_bgs", "");
            this.recentBackgrounds.clear();
            if (!recentStr.isEmpty()) {
                for (String s : recentStr.split(",")) {
                    if (!s.trim().isEmpty()) this.recentBackgrounds.add(s.trim());
                }
            }

            System.out.println("📂 Тему завантажено! Колір: " + currentAccent + ", Фон: " + customBackgroundPath + ", Блюр: " + bgBlur);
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