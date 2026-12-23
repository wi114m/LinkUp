package edu.linkup.utils;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.prefs.Preferences;

public class LanguageManager {
    private static LanguageManager instance;
    private ResourceBundle bundle;
    private final Preferences prefs;
    private final List<Runnable> listeners = new ArrayList<>();

    private LanguageManager() {
        prefs = Preferences.userNodeForPackage(LanguageManager.class);
        // Мова, яку користувач вибрав минулого разу; на першому запуску — мова системи
        String lang = prefs.get("app_lang", systemLanguage());
        loadBundle(lang);
    }

    public static LanguageManager getInstance() {
        if (instance == null) {
            instance = new LanguageManager();
        }
        return instance;
    }

    public void setLanguage(String langCode) {
        prefs.put("app_lang", langCode);
        loadBundle(langCode);
        notifyListeners(); // Кажемо всім оновити UI
    }

    public String getCurrentLang() {
        return prefs.get("app_lang", systemLanguage());
    }

    private static final java.util.Set<String> SUPPORTED = java.util.Set.of("uk", "en", "de", "es", "fr", "it", "pt");

    /** Мова інтерфейсу Windows, якщо LinkUp має для неї переклад (російська й білоруська → українська), інакше англійська. */
    public static String systemLanguage() {
        String l = Locale.getDefault(Locale.Category.DISPLAY).getLanguage();
        if (l.equals("ru") || l.equals("be")) return "uk";
        return SUPPORTED.contains(l) ? l : "en";
    }

    // 🔥 ПОВЕРНУЛИ ПРОСТИЙ МЕТОД 🔥
    // У Java 9+ цей метод автоматично читає .properties у UTF-8,
    // якщо твій файл збережений у UTF-8 (що ми налаштували в IDE).
    private void loadBundle(String langCode) {
        Locale locale = new Locale(langCode);
        bundle = ResourceBundle.getBundle("bundles.messages", locale);
    }

    // Метод для отримання перекладу
    public String getString(String key) {
        try {
            String own = bundle.getString(key);
            String lang = bundle.getLocale().getLanguage();
            if (!RemoteConfig.hasTexts(lang)) return own;
            // Текст, виправлений на сервері; там ключ — український рядок
            String fixed = RemoteConfig.text(lang, ukrainian().getString(key));
            return fixed != null ? fixed : own;
        } catch (Exception e) {
            return key; // Якщо забули перекласти, покаже сам ключ
        }
    }

    private static ResourceBundle ukrainian() {
        return ResourceBundle.getBundle("bundles.messages", new Locale("uk"));
    }

    // Підписка на оновлення мови
    public void addLanguageChangeListener(Runnable listener) {
        listeners.add(listener);
    }

    /** Відписка (вікна налаштувань відписуються при закритті, щоб не накопичуватись). */
    public void removeLanguageChangeListener(Runnable listener) {
        listeners.remove(listener);
    }

    private void notifyListeners() {
        // Копія: слухач може відписатися/підписатися просто під час сповіщення
        for (Runnable r : new ArrayList<>(listeners)) {
            r.run();
        }
    }

    // 🔥 МЕТОД ДЛЯ ПЕРЕМИКАННЯ МОВИ (ДОДАЙ ЦЕ)
    public void toggleLanguage() {
        String current = getCurrentLang();
        // Якщо зараз українська - ставимо англійську. Інакше - українську.
        if ("uk".equals(current)) {
            setLanguage("en");
        } else {
            setLanguage("uk");
        }
    }
}