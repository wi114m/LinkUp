package com.linkup.linkupmobile.service;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;
import android.os.SystemClock;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.L;

/** Сповіщення з прогресом для великих вкладень (від 3 МБ): видно, скільки лишилось, навіть якщо вийти з чату. */
public final class UploadNotif {

    private static final String CHANNEL = "lu_uploads";
    public static final long MIN_BYTES = 3L * 1024 * 1024;

    private final Context c;
    private final int id;
    private final String name;
    private long lastAt;
    private int lastPct = -1;

    public UploadNotif(Context ctx, String name) {
        this.c = ctx.getApplicationContext();
        this.id = (int) (SystemClock.elapsedRealtime() & 0x7fffffff);
        this.name = name;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = c.getSystemService(NotificationManager.class);
            if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
                NotificationChannel ch = new NotificationChannel(CHANNEL, L.t("Надсилання файлів"), NotificationManager.IMPORTANCE_LOW);
                ch.setShowBadge(false);
                nm.createNotificationChannel(ch);
            }
        }
        progress(0, 1);
    }

    private NotificationCompat.Builder base() {
        return new NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.lu_ic_notification)
                .setColor(0xFF4E6FB8)
                .setContentTitle(name)
                .setOnlyAlertOnce(true)
                .setSilent(true);
    }

    /** Будь-який потік; оновлює не частіше ніж 4 рази на секунду. */
    public void progress(long sent, long total) {
        int pct = total > 0 ? (int) Math.min(100, sent * 100 / total) : 0;
        long now = SystemClock.elapsedRealtime();
        if (pct == lastPct || (now - lastAt < 250 && pct < 100)) return;
        lastPct = pct;
        lastAt = now;
        post(base().setContentText(L.t("Надсилаємо…") + " " + pct + "%")
                .setProgress(100, pct, total <= 0).setOngoing(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS));
    }

    public void done() {
        try { NotificationManagerCompat.from(c).cancel(id); } catch (Exception ignored) { }
    }

    public void failed(String why) {
        post(base().setContentText(L.t("Не вдалося надіслати") + (why != null ? ": " + why : ""))
                .setProgress(0, 0, false).setOngoing(false).setAutoCancel(true));
    }

    private void post(NotificationCompat.Builder b) {
        try { NotificationManagerCompat.from(c).notify(id, b.build()); } catch (SecurityException ignored) { }
    }
}
