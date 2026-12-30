package com.linkup.linkupmobile.utils;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Чи видно зараз LinkUp на екрані, і коли його згортають. */
public final class AppVisible {

    public interface Listener {
        /** Останній екран іде на паузу: система ще вважає застосунок активним (можна запускати службу). */
        default void onLeaving() { }
        /** Жодного екрана не видно. */
        default void onHidden() { }
    }

    private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();
    private static int resumed, started;

    private AppVisible() { }

    public static boolean active() { return resumed > 0; }

    public static void listen(Listener l) { LISTENERS.add(l); }

    public static void install(Application app) {
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityStarted(@NonNull Activity a) { started++; }
            @Override public void onActivityResumed(@NonNull Activity a) { resumed++; }
            @Override public void onActivityPaused(@NonNull Activity a) {
                if (--resumed <= 0) { resumed = 0; for (Listener l : LISTENERS) l.onLeaving(); }
            }
            @Override public void onActivityStopped(@NonNull Activity a) {
                if (--started <= 0) { started = 0; for (Listener l : LISTENERS) l.onHidden(); }
            }
            @Override public void onActivityCreated(@NonNull Activity a, @Nullable Bundle b) { }
            @Override public void onActivitySaveInstanceState(@NonNull Activity a, @NonNull Bundle b) { }
            @Override public void onActivityDestroyed(@NonNull Activity a) { }
        });
    }
}
