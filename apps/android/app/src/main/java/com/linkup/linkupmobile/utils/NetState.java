package com.linkup.linkupmobile.utils;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;

import java.util.concurrent.CopyOnWriteArrayList;

/** Чи є в телефона інтернет (для черги без мережі й рядка «Немає з'єднання»). Слухачі — на головному потоці. */
public final class NetState {

    private NetState() { }

    public interface Listener { void onNet(boolean online); }

    private static final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean online = true;
    private static ConnectivityManager cm;

    public static void init(Context ctx) {
        if (cm != null) return;
        cm = (ConnectivityManager) ctx.getApplicationContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return;
        online = check();
        try {
            cm.registerDefaultNetworkCallback(new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(Network n) { update(); }
                @Override public void onLost(Network n) { update(); }
                @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities c) { update(); }
            });
        } catch (Exception ignored) { } // рідкісні прошивки без дозволу — тоді вважаємо, що мережа є
    }

    private static boolean check() {
        if (cm == null) return true;
        try {
            Network n = cm.getActiveNetwork();
            NetworkCapabilities c = n != null ? cm.getNetworkCapabilities(n) : null;
            return c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Exception e) {
            return true;
        }
    }

    private static void update() {
        MAIN.post(() -> {
            boolean now = check();
            if (now == online) return;
            online = now;
            for (Listener l : listeners) l.onNet(now);
        });
    }

    public static boolean online() { return online; }

    public static void add(Listener l) { listeners.addIfAbsent(l); }

    public static void remove(Listener l) { listeners.remove(l); }
}
