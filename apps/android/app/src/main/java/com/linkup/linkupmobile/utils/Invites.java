package com.linkup.linkupmobile.utils;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

import com.android.installreferrer.api.InstallReferrerClient;
import com.android.installreferrer.api.InstallReferrerStateListener;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Запрошення в групу / канал за посиланням.
 *
 * Посилання веде на сторінку LinkUp у Google Play, а код запрошення лежить у параметрі referrer:
 *   https://play.google.com/store/apps/details?id=com.linkup.linkupmobile&referrer=join%3D<код>
 * • LinkUp не встановлено — людина ставить застосунок, Google Play передає referrer («join=<код>»),
 *   ми зберігаємо код і після входу / реєстрації пропонуємо приєднатися;
 * • посилання натиснули в чаті LinkUp — перехоплюємо й одразу показуємо групу;
 * • посилання скопіювали деінде й відкрили LinkUp — помічаємо його в буфері обміну (один раз).
 * Код (38 символів) підписує сервер: підібрати чужий неможливо.
 */
public final class Invites {

    private Invites() { }

    public static final String PKG = "com.linkup.linkupmobile";
    /** Мітка буфера, коли посилання копіюємо самі: свою ж скопійовану лінку не пропонуємо. */
    public static final String CLIP_LABEL = "LinkUp invite";

    private static final String PREFS = "invites";
    private static final String K_PENDING = "pending";
    private static final String K_REF_DONE = "referrer_done";
    private static final String K_CLIP_TS = "clip_ts";
    private static final String K_CLIP_CODE = "clip_code";

    private static final String CODE = "[A-Za-z0-9_-]{38}";
    private static final Pattern IN_LINK = Pattern.compile("join(?:%3[Dd]|=)(" + CODE + ")(?![A-Za-z0-9_-])");
    private static final Pattern IN_REFERRER = Pattern.compile("(?:^|&)join=(" + CODE + ")(?:&|$)");

    private static SharedPreferences p(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String link(String code) {
        return "https://play.google.com/store/apps/details?id=" + PKG + "&referrer=join%3D" + code;
    }

    /** Код із посилання / тексту з посиланням; null — це не запрошення LinkUp. */
    public static String parse(String text) {
        if (text == null || !text.contains(PKG)) return null;
        Matcher m = IN_LINK.matcher(text);
        return m.find() ? m.group(1) : null;
    }

    static String fromReferrer(String referrer) {
        if (referrer == null) return null;
        String r = referrer.trim();
        try { if (r.contains("%")) r = java.net.URLDecoder.decode(r, "UTF-8"); } catch (Exception ignored) { }
        Matcher m = IN_REFERRER.matcher(r);
        return m.find() ? m.group(1) : null;
    }

    // ───────── відкладене запрошення (до кінця входу / реєстрації) ─────────

    public static void setPending(Context c, String code) {
        if (code != null) p(c).edit().putString(K_PENDING, code).apply();
    }

    /** Забрати відкладене запрошення (одноразово). */
    public static String takePending(Context c) {
        SharedPreferences sp = p(c);
        String code = sp.getString(K_PENDING, null);
        if (code != null) sp.edit().remove(K_PENDING).apply();
        return code;
    }

    /**
     * Один раз після встановлення: чи прийшла людина за посиланням-запрошенням (Google Play Install Referrer).
     * Відповідь асинхронна — код просто зберігається, головний екран забере його після входу.
     */
    public static void checkReferrer(Context c) {
        final Context app = c.getApplicationContext();
        if (p(app).getBoolean(K_REF_DONE, false)) return;
        try {
            final InstallReferrerClient rc = InstallReferrerClient.newBuilder(app).build();
            rc.startConnection(new InstallReferrerStateListener() {
                @Override public void onInstallReferrerSetupFinished(int code) {
                    boolean done = code != InstallReferrerClient.InstallReferrerResponse.SERVICE_UNAVAILABLE
                            && code != InstallReferrerClient.InstallReferrerResponse.SERVICE_DISCONNECTED;
                    if (code == InstallReferrerClient.InstallReferrerResponse.OK) {
                        try {
                            String inv = fromReferrer(rc.getInstallReferrer().getInstallReferrer());
                            if (inv != null) setPending(app, inv);
                        } catch (Exception e) {
                            done = false; // спробуємо ще раз при наступному запуску
                        }
                    }
                    if (done) p(app).edit().putBoolean(K_REF_DONE, true).apply();
                    try { rc.endConnection(); } catch (Exception ignored) { }
                }
                @Override public void onInstallReferrerServiceDisconnected() { }
            });
        } catch (Throwable ignored) { } // немає Google Play — без запрошень
    }

    // ───────── буфер обміну ─────────

    public static void copy(Context c, String link) {
        ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) return;
        cm.setPrimaryClip(ClipData.newPlainText(CLIP_LABEL, link));
        String code = parse(link);
        if (code != null) p(c).edit().putString(K_CLIP_CODE, code).apply(); // собі не пропонуємо
    }

    /**
     * Нове запрошення в буфері обміну (кожне пропонуємо лише раз). Вміст буфера читаємо тільки коли там
     * новий текст, схожий на посилання — щоб не показувати системне «LinkUp вставив із буфера» щоразу.
     * Викликати, коли вікно має фокус.
     */
    public static String fromClipboard(Context c) {
        try {
            ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) return null;
            ClipDescription d = cm.getPrimaryClipDescription();
            if (d == null) return null;
            if (d.getLabel() != null && CLIP_LABEL.contentEquals(d.getLabel())) return null;
            if (!d.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) && !d.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)
                    && !d.hasMimeType(ClipDescription.MIMETYPE_TEXT_URILIST)) return null;
            SharedPreferences sp = p(c);
            if (Build.VERSION.SDK_INT >= 26) {
                long ts = d.getTimestamp();
                if (ts != 0 && ts == sp.getLong(K_CLIP_TS, 0)) return null;
                sp.edit().putLong(K_CLIP_TS, ts).apply();
            }
            if (Build.VERSION.SDK_INT >= 31 && d.getClassificationStatus() == ClipDescription.CLASSIFICATION_COMPLETE) {
                try {
                    if (d.getConfidenceScore(android.view.textclassifier.TextClassifier.TYPE_URL) < 0.05f) return null;
                } catch (Exception ignored) { }
            }
            ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return null;
            CharSequence t = clip.getItemAt(0).coerceToText(c);
            String code = parse(t != null ? t.toString() : null);
            if (code == null || code.equals(sp.getString(K_CLIP_CODE, null))) return null;
            sp.edit().putString(K_CLIP_CODE, code).apply();
            return code;
        } catch (Exception e) {
            return null;
        }
    }
}
