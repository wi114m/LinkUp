package com.linkup.linkupmobile.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.View;

import com.linkup.linkupmobile.R;

/**
 * Локальні налаштування пристрою (як SessionManager на десктопі):
 * сповіщення і оформлення. Зберігаються одразу, без кнопки "Зберегти".
 */
public final class AppPrefs {

    private static final String FILE = "lu_settings";

    public static final String NOTIFY = "notify_enabled";
    public static final String NOTIFY_SOUND = "notify_sound";
    public static final String UI_SOUNDS = "ui_sounds";
    public static final String NOTIFY_VIBRATE = "notify_vibrate";
    public static final String NOTIFY_PREVIEW = "notify_preview";
    public static final String TEXT_SIZE = "chat_text_size";   // sp, 13..20
    public static final String DOODLES = "bg_doodles";

    public static final int TEXT_SIZE_DEFAULT = 15;

    private AppPrefs() { }

    private static SharedPreferences p(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static boolean bool(Context c, String key, boolean def) { return p(c).getBoolean(key, def); }

    public static void put(Context c, String key, boolean v) { p(c).edit().putBoolean(key, v).apply(); }

    public static int textSize(Context c) { return p(c).getInt(TEXT_SIZE, TEXT_SIZE_DEFAULT); }

    /** Реакція на подвійний тап по повідомленню (як "Швидка реакція" в Telegram). */
    public static String quickReaction(Context c) { return p(c).getString("quick_reaction", "👍"); }

    public static void setQuickReaction(Context c, String emoji) { p(c).edit().putString("quick_reaction", emoji).apply(); }

    public static void setTextSize(Context c, int sp) { p(c).edit().putInt(TEXT_SIZE, sp).apply(); }

    public static boolean notifyEnabled(Context c) { return bool(c, NOTIFY, true); }
    public static boolean notifySound(Context c) { return bool(c, NOTIFY_SOUND, true); }
    /** Тихі звуки в чаті: надіслано, нове повідомлення, реакція. */
    public static boolean uiSounds(Context c) { return bool(c, UI_SOUNDS, true); }
    public static boolean notifyVibrate(Context c) { return bool(c, NOTIFY_VIBRATE, true); }
    public static boolean notifyPreview(Context c) { return bool(c, NOTIFY_PREVIEW, true); }
    public static boolean doodles(Context c) { return bool(c, DOODLES, false); }

    /** Мелодія сповіщень: LinkUp Sound 1..9 (ті самі звуки, що й на десктопі). */
    public static int melody(Context c) { return Math.max(1, Math.min(9, p(c).getInt("notify_melody", 1))); }

    public static void setMelody(Context c, int n) { p(c).edit().putInt("notify_melody", n).apply(); }

    public static int melodyRes(Context c, int n) {
        return c.getResources().getIdentifier("lu_nf_" + n, "raw", c.getPackageName());
    }

    /** Візерунок фону (view з id luDoodles із view_lu_background). */
    public static void applyDoodles(View root) {
        if (root == null) return;
        View d = root.findViewById(R.id.luDoodles);
        View wp = root.findViewById(R.id.luWallpaper);
        boolean underWallpaper = wp != null && wp.getVisibility() == View.VISIBLE; // шпалери (свої чи з теми) — без дудлів поверх
        if (d != null) d.setVisibility(doodles(root.getContext()) && !underWallpaper ? View.VISIBLE : View.INVISIBLE);
    }
}
