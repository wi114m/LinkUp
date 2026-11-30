package com.linkup.linkupmobile.call;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.L;

import java.lang.ref.WeakReference;

/**
 * Дзвінок, поки вікно згорнуте:
 *  • foreground-сервіс тримає мікрофон і камеру, коли застосунок у фоні (без нього Android глушить мікрофон);
 *  • сповіщення в стилі дзвінка — з таймером, кнопкою «Завершити» і поверненням у дзвінок;
 *  • зелена плашка «Повернутися до дзвінка» вгорі будь-якого екрана застосунку.
 */
public class CallService extends Service {

    private static final String CHANNEL = "lu_call_ongoing";
    private static final int ID = 7301;
    private static final String ACT_HANGUP = "com.linkup.linkupmobile.call.HANGUP";

    private static boolean running;

    // ═════════════ Керування ззовні (CallManager) ═════════════

    /** Оновити стан: запустити сервіс / оновити сповіщення / прибрати все, якщо дзвінка вже немає. */
    public static void sync(Context c) {
        Context app = c.getApplicationContext();
        CallManager m = CallManager.get(app);
        CallPill.refresh();
        if (!m.busy() || m.phase() == CallManager.Phase.INCOMING) { stop(app); return; }
        if (running) {
            // сервіс уже на передньому плані — лише оновлюємо сповіщення (повторний старт із фону заборонений)
            try {
                NotificationManager nm = app.getSystemService(NotificationManager.class);
                if (nm != null) nm.notify(ID, build(app, m));
            } catch (Throwable ignored) { }
            return;
        }
        try {
            ContextCompat.startForegroundService(app, new Intent(app, CallService.class));
        } catch (Throwable ignored) { } // напр., старт із фону на Android 12+: дзвінок працює, просто без сповіщення
    }

    public static void stop(Context c) {
        CallPill.refresh();
        if (!running) return;
        running = false;
        try { c.getApplicationContext().stopService(new Intent(c.getApplicationContext(), CallService.class)); } catch (Throwable ignored) { }
    }

    // ═════════════ Сервіс ═════════════

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        CallManager m = CallManager.get(this);
        if (intent != null && ACT_HANGUP.equals(intent.getAction())) {
            if (m.busy()) m.hangup();
            running = false;
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            Notification n = build(this, m);
            if (Build.VERSION.SDK_INT >= 29) {
                int type = 0;
                if (granted(Manifest.permission.RECORD_AUDIO)) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
                if (m.isVideo() && granted(Manifest.permission.CAMERA)) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;
                if (type != 0) startForeground(ID, n, type); else startForeground(ID, n);
            } else {
                startForeground(ID, n);
            }
            running = true;
        } catch (Throwable t) {
            running = false;
            stopSelf();
            return START_NOT_STICKY;
        }
        if (!m.busy()) { running = false; stopSelf(); }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        super.onDestroy();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        // застосунок змахнули з недавніх — дзвінок коректно завершуємо, а не лишаємо "висіти"
        CallManager m = CallManager.get(this);
        if (m.busy()) m.hangup();
        running = false;
        stopSelf();
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    private boolean granted(String p) {
        return ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED;
    }

    private static Notification build(Context c, CallManager m) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26 && nm != null && nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, L.t("Поточний дзвінок"), NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            ch.setSound(null, null);
            nm.createNotificationChannel(ch);
        }
        CallManager.Peer p = m.peer();
        String name = p != null && p.name != null && !p.name.isEmpty() ? p.name : "LinkUp";
        String text;
        switch (m.phase()) {
            case ACTIVE: text = m.reconnecting() ? L.t("Відновлюємо з'єднання…") : (m.isVideo() ? L.t("Відеодзвінок") : L.t("Голосовий дзвінок")); break;
            case CONNECTING: text = L.t("З'єднання…"); break;
            default: text = L.t("Виклик…"); break;
        }
        PendingIntent open = PendingIntent.getActivity(c, 1, openIntent(c),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent hang = PendingIntent.getService(c, 2, new Intent(c, CallService.class).setAction(ACT_HANGUP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder b = new NotificationCompat.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.lu_ic_notification)
                .setColor(0xFF34C759)
                .setColorized(true)
                .setContentTitle(name)
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE);
        if (m.phase() == CallManager.Phase.ACTIVE && m.connectedAt() > 0) {
            b.setUsesChronometer(true).setWhen(m.connectedAt()).setShowWhen(true);
        }
        try {
            androidx.core.app.Person person = new androidx.core.app.Person.Builder().setName(name).setImportant(true).build();
            b.setStyle(NotificationCompat.CallStyle.forOngoingCall(person, hang));
        } catch (Throwable t) {
            b.addAction(R.drawable.lu_ic_call_end, L.t("Завершити"), hang);
        }
        return b.build();
    }

    static Intent openIntent(Context c) {
        return new Intent(c, CallActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
    }

    // ═════════════ Плашка «Повернутися до дзвінка» ═════════════

    /** Зелена капсула вгорі екрана, поки дзвінок згорнуто. Показ/прибирання — з життєвого циклу активностей. */
    public static final class CallPill {
        private static final String TAG = "lu_call_pill";
        private static WeakReference<Activity> current = new WeakReference<>(null);
        private static final Handler H = new Handler(Looper.getMainLooper());
        private static final Runnable TICK = new Runnable() {
            @Override public void run() {
                Activity a = current.get();
                if (a == null) return;
                if (!update(a)) return;
                H.postDelayed(this, 1000);
            }
        };

        private CallPill() { }

        static void onResumed(Activity a) {
            current = new WeakReference<>(a);
            refresh();
        }

        static void onPaused(Activity a) {
            if (current.get() == a) H.removeCallbacks(TICK);
        }

        static void refresh() {
            H.removeCallbacks(TICK);
            Activity a = current.get();
            if (a == null || a.isFinishing() || a.isDestroyed()) return;
            if (update(a)) H.postDelayed(TICK, 1000);
        }

        /** true — плашка показана (тікаємо далі). */
        private static boolean update(Activity a) {
            ViewGroup content = a.findViewById(android.R.id.content);
            if (content == null) return false;
            View old = content.findViewWithTag(TAG);
            CallManager m = CallManager.get(a);
            boolean show = !(a instanceof CallActivity) && m.busy() && m.phase() != CallManager.Phase.INCOMING;
            if (!show) {
                if (old != null) old.animate().alpha(0f).translationY(-old.getHeight()).setDuration(com.linkup.linkupmobile.utils.Motion.FAST)
                        .withEndAction(() -> { if (old.getParent() instanceof ViewGroup) ((ViewGroup) old.getParent()).removeView(old); }).start();
                return false;
            }
            TextView t;
            if (old instanceof TextView) {
                t = (TextView) old;
            } else {
                float d = a.getResources().getDisplayMetrics().density;
                t = new TextView(a);
                t.setTag(TAG);
                t.setTextColor(0xFFFFFFFF);
                t.setTextSize(13.5f);
                t.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
                t.setGravity(Gravity.CENTER);
                t.setSingleLine(true);
                t.setPadding(Math.round(16 * d), Math.round(8 * d), Math.round(16 * d), Math.round(8 * d));
                GradientDrawable g = new GradientDrawable();
                g.setColor(0xFF2FB457);
                g.setCornerRadius(20 * d);
                t.setBackground(g);
                t.setElevation(10 * d);
                t.setOnClickListener(v -> a.startActivity(openIntent(a)));
                int top = 0;
                androidx.core.view.WindowInsetsCompat ins = androidx.core.view.ViewCompat.getRootWindowInsets(content);
                if (ins != null) top = ins.getInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars()).top;
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
                lp.topMargin = top + Math.round(6 * d);
                content.addView(t, lp);
                t.setAlpha(0f);
                t.setTranslationY(-20 * d);
                t.animate().alpha(1f).translationY(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
            }
            String s = "📞  " + L.t("Повернутися до дзвінка");
            if (m.phase() == CallManager.Phase.ACTIVE && m.connectedAt() > 0) {
                long sec = Math.max(0, (System.currentTimeMillis() - m.connectedAt()) / 1000);
                s += String.format(java.util.Locale.US, "  ·  %d:%02d", sec / 60, sec % 60);
            }
            t.setText(s);
            t.bringToFront();
            return true;
        }
    }
}
