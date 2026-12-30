package com.linkup.linkupmobile.utils;

import android.R;
import android.app.Activity;
import android.app.Application;
import android.app.LocaleManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.Bundle;
import android.os.LocaleList;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

/**
 * Мова інтерфейсу (як LanguageController на десктопі). Українська — мова вихідних текстів;
 * для інших мов L.t() бере переклад з assets/i18n/{code}.json, а розмітку перекладають
 * ресурси values-{code}. Зміна мови перезапускає застосунок, щоб оновилися всі тексти.
 */
public final class L {

    public static final String[] CODES = {"uk", "en", "de", "pt", "es", "fr", "it"};
    public static final String[] NAMES = {"Українська", "English", "Deutsch", "Português", "Español", "Français", "Italiano"};
    public static final String[] REGIONS = {"Україна", "United Kingdom / United States", "Deutschland", "Portugal / Brasil",
            "España", "France", "Italia"};
    /** Смуги прапорів: true — горизонтальні, false — вертикальні; ваги смуг. */
    public static final boolean[] FLAG_HORIZONTAL = {true, true, true, false, true, false, false};
    public static final int[][] FLAG_COLORS = {
            {0xFF0057B7, 0xFFFFD700},
            {0xFFB22234, 0xFFFFFFFF, 0xFF3C3B6E},
            {0xFF000000, 0xFFDD0000, 0xFFFFCE00},
            {0xFF006600, 0xFFFF0000},
            {0xFFAA151B, 0xFFF1BF00, 0xFFAA151B},
            {0xFF0055A4, 0xFFFFFFFF, 0xFFEF4135},
            {0xFF009246, 0xFFFFFFFF, 0xFFCE2B37}};
    public static final float[][] FLAG_WEIGHTS = {
            {1, 1}, {1, 1, 1}, {1, 1, 1}, {2, 3}, {1, 2, 1}, {1, 1, 1}, {1, 1, 1}};

    private static final String FILE = "lu_settings", KEY = "ui_lang";

    private static String lang = "uk";
    private static Map<String, String> map = Collections.emptyMap();
    private static final Map<String, Map<String, String>> cache = new HashMap<>();
    private static Context app;
    /** Виправлені на сервері тексти: мова → (український текст → заміна); діють поверх вбудованих. */
    private static volatile Map<String, Map<String, String>> remote = Collections.emptyMap();
    private static volatile Map<String, String> over = Collections.emptyMap();

    private L() { }

    /** Нові екрани одразу беруть нові тексти; розмітку (values-xx) це не змінює. */
    static void setRemote(Map<String, Map<String, String>> texts) {
        remote = texts;
        pickRemote();
    }

    private static void pickRemote() {
        Map<String, String> m = remote.get(lang);
        over = m != null ? m : Collections.emptyMap();
    }

    /** Викликається першим у Application.onCreate. */
    public static void init(Context c) {
        app = c.getApplicationContext();
        // Мову ще не обирали — беремо мову телефону (якщо такої немає — англійська)
        String saved = prefs(app).getString(KEY, null);
        // Мову LinkUp обрали в налаштуваннях Android (13+, «Мова застосунку») — вона головна
        String sysPick = appLocale(app);
        if (sysPick != null && !sysPick.equals(saved)) {
            saved = sysPick;
            prefs(app).edit().putString(KEY, sysPick).apply();
        }
        lang = saved != null ? normalize(saved) : systemLang();
        map = load(lang);
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang));
        // Надійно, на всіх версіях Android: AppCompat не завжди застосовує мову до ресурсів, і тоді
        // розмітка бралась мовою системи (Everyone/Notes при обраній українській). Тож ще й самі
        // ставимо мову ресурсам застосунку й кожного вікна — до setContentView.
        Locale.setDefault(locale());
        force(app.getResources());
        if (c.getApplicationContext() instanceof Application) {
            ((Application) c.getApplicationContext()).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                @Override public void onActivityCreated(@NonNull Activity a, Bundle b) { adoptSystemPick(a); force(a.getResources()); }
                @Override public void onActivityStarted(@NonNull Activity a) { }
                @Override public void onActivityResumed(@NonNull Activity a) { }
                @Override public void onActivityPaused(@NonNull Activity a) { }
                @Override public void onActivityStopped(@NonNull Activity a) { }
                @Override public void onActivitySaveInstanceState(@NonNull Activity a, @NonNull Bundle b) { }
                @Override public void onActivityDestroyed(@NonNull Activity a) { }
            });
        }
    }

    /** Мова інтерфейсу для ресурсів (рядки розмітки), якщо вона ще не та. */
    @SuppressWarnings("deprecation")
    private static void force(Resources r) {
        try {
            Configuration cur = r.getConfiguration();
            Locale want = locale();
            if (!cur.getLocales().isEmpty() && cur.getLocales().size() == 1
                    && want.getLanguage().equals(cur.getLocales().get(0).getLanguage())) return;
            Configuration c = new Configuration(cur);
            c.setLocales(new LocaleList(want));
            r.updateConfiguration(c, r.getDisplayMetrics());
        } catch (Exception ignored) { }
    }

    /** Мова, обрана для LinkUp у налаштуваннях Android 13+ (або null). */
    private static String appLocale(Context c) {
        if (Build.VERSION.SDK_INT < 33 || c == null) return null;
        try {
            LocaleManager lm = c.getSystemService(LocaleManager.class);
            LocaleList l = lm != null ? lm.getApplicationLocales() : null;
            if (l == null || l.isEmpty()) return null;
            String code = l.get(0).getLanguage();
            for (String s : CODES) if (s.equals(code)) return s;
        } catch (Exception ignored) { }
        return null;
    }

    /** Мову змінили в налаштуваннях Android, поки LinkUp відкритий: вікна перестворюються — тексти вже новою мовою. */
    private static void adoptSystemPick(Context c) {
        String pick = appLocale(c);
        if (pick == null || pick.equals(lang)) return;
        lang = pick;
        map = load(lang);
        pickRemote();
        prefs(c).edit().putString(KEY, pick).apply();
        Locale.setDefault(locale());
        if (app != null) force(app.getResources());
    }

    /** Переклад українського тексту поточною мовою (без перекладу — сам текст). */
    public static String t(String uk) {
        if (uk == null) return null;
        String fixed = over.get(uk);
        if (fixed != null) return fixed;
        if (map.isEmpty()) return uk;
        String v = map.get(uk);
        return v != null ? v : uk;
    }

    /** Переклад іншою мовою — для живого перегляду до застосування. */
    public static String peek(String code, String uk) {
        Map<String, String> m = load(normalize(code));
        String v = m.get(uk);
        return v != null ? v : uk;
    }

    /** «Повідомлення» в однині (підказка поля, підпис відповіді): українською слово те саме, в інших мовах — ні. */
    public static String message() { return message(lang); }

    public static String message(String code) {
        String one = peek(code, "Повідомлення (одне)");
        return "Повідомлення (одне)".equals(one) ? peek(code, "Повідомлення") : one;
    }

    public static String lang() { return lang; }

    public static int index() {
        for (int i = 0; i < CODES.length; i++) if (CODES[i].equals(lang)) return i;
        return 0;
    }

    public static String name() { return NAMES[index()]; }

    public static Locale locale() { return Locale.forLanguageTag(lang); }

    /** Зберігає мову і перезапускає застосунок із відкритою сторінкою мови. */
    public static void apply(Activity a, String code, Class<?>... stack) {
        code = normalize(code);
        if (code.equals(lang)) return;
        prefs(a).edit().putString(KEY, code).commit();
        if (Build.VERSION.SDK_INT >= 33) { // щоб і в налаштуваннях Android стояла ця сама мова
            try {
                LocaleManager lm = a.getSystemService(LocaleManager.class);
                if (lm != null) lm.setApplicationLocales(new LocaleList(Locale.forLanguageTag(code)));
            } catch (Exception ignored) { }
        }
        AppLock.skipNextColdStart(a);
        Intent[] intents = new Intent[stack.length];
        for (int i = 0; i < stack.length; i++) {
            intents[i] = new Intent(a, stack[i]);
            if (i == 0) intents[i].addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        }
        if (intents.length > 0) intents[intents.length - 1].putExtra("lu_open_page", "language");
        a.startActivities(intents);
        a.overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
        // Новий процес: статичні тексти, формати дат і ресурси — вже новою мовою
        Runtime.getRuntime().exit(0);
    }

    /** Перша з мов телефону, яку ми підтримуємо; інакше англійська. */
    public static String systemLang() {
        try {
            LocaleList ll = Resources.getSystem().getConfiguration().getLocales();
            for (int i = 0; i < ll.size(); i++) {
                String code = ll.get(i).getLanguage();
                for (String s : CODES) if (s.equals(code)) return s;
            }
        } catch (Exception ignored) { }
        return "en";
    }

    private static String normalize(String c) {
        if (c != null) for (String s : CODES) if (s.equals(c)) return s;
        return "en";
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    private static synchronized Map<String, String> load(String code) {
        if ("uk".equals(code) || app == null) return Collections.emptyMap();
        Map<String, String> m = cache.get(code);
        if (m != null) return m;
        m = new HashMap<>();
        try (InputStream in = app.getAssets().open("i18n/" + code + ".json")) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            JSONObject o = new JSONObject(new String(bo.toByteArray(), StandardCharsets.UTF_8));
            for (Iterator<String> it = o.keys(); it.hasNext(); ) {
                String k = it.next();
                m.put(k, o.getString(k));
            }
        } catch (Exception e) {
            Log.w("LinkUpI18n", "no translations for " + code, e);
        }
        cache.put(code, m);
        return m;
    }
}
