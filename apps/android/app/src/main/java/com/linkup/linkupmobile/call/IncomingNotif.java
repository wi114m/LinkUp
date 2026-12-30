package com.linkup.linkupmobile.call;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.service.notification.StatusBarNotification;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.Person;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.L;

/**
 * Вхідний дзвінок, коли застосунок згорнутий чи закритий: повноекранне сповіщення в стилі дзвінка
 * («Відповісти» / «Відхилити»), на заблокованому екрані відкривається сам екран дзвінка.
 * Звук — CallSounds (канал беззвучний, щоб не дзвонило двічі).
 */
public final class IncomingNotif {

    static final int ID = 7302;
    private static final String CHANNEL = "lu_call_incoming";
    static final String ACT_DECLINE = "com.linkup.linkupmobile.call.DECLINE";

    private IncomingNotif() { }

    static void show(Context c, CallManager m) {
        Context app = c.getApplicationContext();
        NotificationManager nm = app.getSystemService(NotificationManager.class);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, L.t("Вхідні дзвінки"), NotificationManager.IMPORTANCE_HIGH);
            ch.setSound(null, null);
            ch.enableVibration(false);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        CallManager.Peer p = m.peer();
        String name = p != null && p.name != null && !p.name.isEmpty() ? p.name : "LinkUp";
        String text = m.isVideo() ? L.t("Вхідний відеодзвінок") : L.t("Вхідний дзвінок");

        Intent screen = new Intent(app, CallActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        PendingIntent full = PendingIntent.getActivity(app, 11, screen,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent answer = PendingIntent.getActivity(app, 12,
                new Intent(screen).putExtra(CallActivity.EXTRA_ACCEPT, true),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent decline = PendingIntent.getBroadcast(app, 13,
                new Intent(app, Decline.class).setAction(ACT_DECLINE),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationCompat.Builder b = new NotificationCompat.Builder(app, CHANNEL)
                .setSmallIcon(R.drawable.lu_ic_notification)
                .setColor(0xFF34C759)
                .setContentTitle(name)
                .setContentText(text)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setAutoCancel(false)
                .setSilent(true)
                .setTimeoutAfter(60_000)
                .setContentIntent(full)
                .setFullScreenIntent(full, true);
        try {
            Person person = new Person.Builder().setName(name).setImportant(true).build();
            b.setStyle(NotificationCompat.CallStyle.forIncomingCall(person, decline, answer));
        } catch (Throwable t) {
            b.addAction(R.drawable.lu_ic_call_end, L.t("Відхилити"), decline);
            b.addAction(R.drawable.lu_ic_phone, L.t("Відповісти"), answer);
        }
        try { NotificationManagerCompat.from(app).notify(ID, b.build()); }
        catch (SecurityException ignored) { } // немає дозволу на сповіщення
    }

    static void cancel(Context c) {
        NotificationManager nm = c.getApplicationContext().getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(ID);
    }

    /** Прибрати й системні сповіщення «Вхідний дзвінок» (режим "notify": їх малює система з тегом call_…). */
    public static void cancelAll(Context c) {
        NotificationManager nm = c.getApplicationContext().getSystemService(NotificationManager.class);
        if (nm == null) return;
        nm.cancel(ID);
        if (Build.VERSION.SDK_INT >= 23) {
            for (StatusBarNotification s : nm.getActiveNotifications()) {
                if (s.getTag() != null && s.getTag().startsWith("call_")) nm.cancel(s.getTag(), s.getId());
            }
        }
    }

    /** «Відхилити» зі шторки. */
    public static class Decline extends BroadcastReceiver {
        @Override
        public void onReceive(Context ctx, Intent intent) {
            CallManager m = CallManager.get(ctx);
            if (m.phase() == CallManager.Phase.INCOMING) m.decline();
            cancel(ctx);
        }
    }
}
