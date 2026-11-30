package com.linkup.linkupmobile.utils;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;

/**
 * Звіт про падіння: якщо застосунок вилетів, причина зберігається на телефоні, а наступного запуску
 * LinkUp пропонує скопіювати її (щоб надіслати розробнику). Жодних даних нікуди не відправляє сам.
 */
public final class CrashLog {

    private static final String FILE = "last_crash.txt";

    private CrashLog() { }

    public static void install(Context c) {
        final Context app = c.getApplicationContext();
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                StringWriter sw = new StringWriter();
                PrintWriter pw = new PrintWriter(sw);
                pw.println("LinkUp " + version(app) + " · Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ") · "
                        + Build.MANUFACTURER + " " + Build.MODEL);
                pw.println("Thread: " + t.getName());
                e.printStackTrace(pw);
                pw.flush();
                try (FileOutputStream out = new FileOutputStream(new File(app.getFilesDir(), FILE))) {
                    out.write(sw.toString().getBytes(StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) { }
            if (prev != null) prev.uncaughtException(t, e);
        });
    }

    private static String version(Context c) {
        try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (Exception e) { return "?"; }
    }

    /** Показати звіт про минуле падіння (якщо є) і видалити його. */
    public static void offer(Activity a) {
        File f = new File(a.getFilesDir(), FILE);
        if (!f.exists()) return;
        String text;
        try {
            byte[] b = java.nio.file.Files.readAllBytes(f.toPath());
            text = new String(b, StandardCharsets.UTF_8);
        } catch (Exception e) {
            text = null;
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
        if (text == null || text.isEmpty()) return;
        final String report = text.length() > 6000 ? text.substring(0, 6000) : text;
        String head = report.split("\n").length > 2 ? report.split("\n")[2] : report;
        com.linkup.linkupmobile.utils.Glass.dialog(new AlertDialog.Builder(a)
                .setTitle(L.t("LinkUp минулого разу закрився з помилкою"))
                .setMessage(L.t("Скопіюйте звіт і надішліть розробнику — так помилку виправлять швидше.") + "\n\n" + head)
                .setPositiveButton(L.t("Скопіювати звіт"), (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("LinkUp crash", report));
                    Toast.makeText(a, L.t("Звіт скопійовано"), Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(L.t("Закрити"), null)
                .show());
    }
}
