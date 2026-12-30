package com.linkup.linkupmobile.ui;

import android.content.res.Resources;
import android.os.Build;
import android.os.Bundle;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.theme.ThemePack;
import com.linkup.linkupmobile.utils.theme.ThemeRuntime;

/**
 * Базовий екран LinkUp: підключає тему з файлу (кольори з коду й з XML, фон вікна).
 * Без активної теми поводиться точно як AppCompatActivity.
 */
public class LuActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        // тестовий редизайн: світлу / темну тему змінили — взяти палітру під неї (перебудує й інші вікна)
        if (ThemeRuntime.conceptStale(this)) ThemeRuntime.reload(this);
        ThemeRuntime.installFactory(this); // до super.onCreate: фабрика view має стати раніше за AppCompat-ову
        super.onCreate(savedInstanceState);
        // «Як у системі»: справжню світлість вікна AppCompat ставить лише в super.onCreate — звіряємо ще раз,
        // інакше тло було темним, а текст лишався з попередньої світлої палітри
        if (ThemeRuntime.conceptStale(this)) ThemeRuntime.reload(this);
        ThemeRuntime.onCreated(this);
        createdGen = ThemeRuntime.generation();
        syncStartingWindow();
    }

    private int createdGen;

    @Override
    public void onContentChanged() {
        super.onContentChanged();
        // шпалери теми з "where": "all" — на тлі кожного екрана з view_lu_background (чат ставить свої сам)
        ThemePack.Wallpaper w = LuTheme.themeWallpaper();
        if (w != null && w.everywhere()) LuTheme.applyThemeWallpaper(findViewById(android.R.id.content), false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // тему змінили, поки цей екран був під іншим, — перебудувати його з новими кольорами
        if (createdGen != ThemeRuntime.generation()) {
            createdGen = ThemeRuntime.generation();
            recreate();
        }
    }

    /** Перебудувати цей екран з поточною темою зараз (тема змінилась на ньому ж). */
    public void recreateForTheme() {
        createdGen = ThemeRuntime.generation();
        recreate();
    }

    private static int startSynced; // generation + 1, для якої стартове вікно вже узгоджене

    private static final int[] START_COLORS = {0x000000, 0x0D0E12, 0x17181C, 0x1A1F2E, 0x221C18,
            0xFFFFFF, 0xF2F2F5, 0xE9E4DD, 0xE4EAE6, 0xDDE3EC};
    private static final int[] START_STYLES = {
            R.style.Theme_LinkUpMobile_StartBlack, R.style.Theme_LinkUpMobile_StartInk,
            R.style.Theme_LinkUpMobile_StartGraphite, R.style.Theme_LinkUpMobile_StartNavy,
            R.style.Theme_LinkUpMobile_StartCocoa, R.style.Theme_LinkUpMobile_StartWhite,
            R.style.Theme_LinkUpMobile_StartMist, R.style.Theme_LinkUpMobile_StartCeramic,
            R.style.Theme_LinkUpMobile_StartSage, R.style.Theme_LinkUpMobile_StartSky};

    /** Стартовий стиль, чий фон найближчий до фону теми (стиль не можна створити на льоту — лише обрати). */
    private static int nearestStart(int bg) {
        int best = 0;
        long bestD = Long.MAX_VALUE;
        for (int i = 0; i < START_COLORS.length; i++) {
            int c = START_COLORS[i];
            long dr = ((c >> 16) & 0xFF) - ((bg >> 16) & 0xFF), dg = ((c >> 8) & 0xFF) - ((bg >> 8) & 0xFF), db = (c & 0xFF) - (bg & 0xFF);
            long dist = 3 * dr * dr + 4 * dg * dg + 2 * db * db;
            if (dist < bestD) { bestD = dist; best = i; }
        }
        return START_STYLES[best];
    }

    /**
     * Стартове вікно система малює ще до нашого коду — зі статичного стилю. На Android 13+ можна
     * заздалегідь сказати, яким стилем малювати наступний запуск: тоном, найближчим до фону теми.
     */
    private void syncStartingWindow() {
        if (startSynced == ThemeRuntime.generation() + 1 || Build.VERSION.SDK_INT < 33) return;
        startSynced = ThemeRuntime.generation() + 1;
        try {
            Integer bg = ThemeRuntime.active() != null ? ThemeRuntime.value("background") : null;
            int style = bg == null ? Resources.ID_NULL : nearestStart(bg);
            getSplashScreen().setSplashScreenTheme(style);
        } catch (Throwable ignored) { }
    }

    @Override
    public Resources getResources() {
        return ThemeRuntime.resources(super.getResources());
    }
}
