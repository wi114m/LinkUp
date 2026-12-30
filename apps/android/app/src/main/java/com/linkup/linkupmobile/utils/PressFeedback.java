package com.linkup.linkupmobile.utils;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.AbsListView;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import androidx.annotation.NonNull;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringForce;
import androidx.recyclerview.widget.RecyclerView;

import com.linkup.linkupmobile.R;

import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

/**
 * Пружинний натиск по всьому застосунку (як в iOS / Telegram): кнопка, рядок чи картка під пальцем
 * трохи «вдавлюється», а після відпускання пружинить назад із ледь помітним перельотом.
 *
 * Працює для кожного вікна без змін в екранах: перехоплюємо дотики вікна (Window.Callback), знаходимо
 * найглибший клікабельний view під пальцем і анімуємо його масштаб пружиною. Що більший елемент, то
 * менше стискання (великі картки — ледь-ледь, круглі кнопки — помітно). Прокрутка скасовує натиск.
 * Вимкнути для окремого view: {@code view.setTag(R.id.lu_no_press, true)}. Системне «без анімацій» — вимикає все.
 */
public final class PressFeedback {

    private PressFeedback() { }

    private static boolean installed;

    public static void install(Application app) {
        if (installed) return;
        installed = true;
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityPostCreated(@NonNull Activity a, Bundle b) { wrap(a); }
            @Override public void onActivityCreated(@NonNull Activity a, Bundle b) {
                if (Build.VERSION.SDK_INT < 29) a.getWindow().getDecorView().post(() -> wrap(a));
            }
            @Override public void onActivityStarted(@NonNull Activity a) { }
            @Override public void onActivityResumed(@NonNull Activity a) { }
            @Override public void onActivityPaused(@NonNull Activity a) { }
            @Override public void onActivityStopped(@NonNull Activity a) { }
            @Override public void onActivitySaveInstanceState(@NonNull Activity a, @NonNull Bundle b) { }
            @Override public void onActivityDestroyed(@NonNull Activity a) { }
        });
    }

    private static void wrap(Activity a) {
        Window w = a.getWindow();
        Window.Callback orig = w.getCallback();
        if (orig == null || Proxy.isProxyClass(orig.getClass())) return;
        Tracker tracker = new Tracker(a);
        Window.Callback proxy = (Window.Callback) Proxy.newProxyInstance(Window.Callback.class.getClassLoader(),
                new Class<?>[]{Window.Callback.class}, (p, m, args) -> {
                    if ("dispatchTouchEvent".equals(m.getName()) && args != null && args[0] instanceof MotionEvent) {
                        try { tracker.onTouch((MotionEvent) args[0]); } catch (Throwable ignored) { }
                    }
                    try {
                        return m.invoke(orig, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
        w.setCallback(proxy);
    }

    private static boolean animationsOff(Context c) {
        try {
            return Settings.Global.getFloat(c.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Один палець — один натиснутий view. */
    private static final class Tracker {
        private final WeakReference<Activity> act;
        private final int slop;
        private final float screenW;
        private WeakReference<View> pressed;
        private float downX, downY;
        private Runnable pending;
        private boolean started;

        Tracker(Activity a) {
            act = new WeakReference<>(a);
            slop = ViewConfiguration.get(a).getScaledTouchSlop();
            screenW = a.getResources().getDisplayMetrics().widthPixels;
        }

        void onTouch(MotionEvent e) {
            Activity a = act.get();
            if (a == null) return;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    release(false);
                    if (animationsOff(a)) return;
                    View root = a.getWindow().getDecorView();
                    View t = find(root, (int) e.getRawX(), (int) e.getRawY());
                    if (t == null) return;
                    downX = e.getRawX();
                    downY = e.getRawY();
                    pressed = new WeakReference<>(t);
                    started = false;
                    // Трохи чекаємо: якщо в екрана є власна анімація натиску (view.animate() на ACTION_DOWN),
                    // вона за цей час почне змінювати масштаб — тоді не втручаємось. Інакше — наша пружина.
                    final View target = t;
                    final float to = depth(t);
                    pending = () -> {
                        pending = null;
                        if (pressed == null || pressed.get() != target) return;
                        if (target.getScaleX() != 1f && target.getTag(R.id.lu_spring_sx) == null) {
                            pressed = null; // своя анімація
                            return;
                        }
                        started = true;
                        press(target, to);
                    };
                    root.postDelayed(pending, 40);
                    break;
                }
                case MotionEvent.ACTION_MOVE: {
                    View t = pressed != null ? pressed.get() : null;
                    if (t == null) return;
                    // палець поїхав (прокрутка, свайп) — натиск скасовується без «відскоку»
                    if (Math.abs(e.getRawX() - downX) > slop * 1.5f || Math.abs(e.getRawY() - downY) > slop * 1.5f
                            || !t.isPressed() && !inside(t, e.getRawX(), e.getRawY())) {
                        release(false);
                    }
                    break;
                }
                case MotionEvent.ACTION_UP:
                    release(true);
                    break;
                case MotionEvent.ACTION_CANCEL:
                    release(false);
                    break;
                default:
                    break;
            }
        }

        /** Наскільки стиснути: великі елементи — ледь-ледь. */
        private float depth(View v) {
            float w = v.getWidth();
            if (w > screenW * 0.7f) return 0.982f;
            if (w > screenW * 0.35f) return 0.96f;
            return 0.9f;
        }

        private void release(boolean bounce) {
            View t = pressed != null ? pressed.get() : null;
            pressed = null;
            Runnable p = pending;
            pending = null;
            if (t == null) return;
            if (!started) {
                // натиск ще не почався (швидкий тап): короткий «пульс», якщо view не анімується сам
                if (p != null) t.removeCallbacks(p);
                Activity a = act.get();
                if (a != null) a.getWindow().getDecorView().removeCallbacks(p);
                if (!bounce || (t.getScaleX() != 1f && t.getTag(R.id.lu_spring_sx) == null)) return;
                press(t, Math.max(depth(t), 0.95f));
                t.postDelayed(() -> settle(t, true), 70);
                return;
            }
            settle(t, bounce);
        }

        private static boolean inside(View v, float rx, float ry) {
            int[] p = new int[2];
            v.getLocationOnScreen(p);
            return rx >= p[0] && rx <= p[0] + v.getWidth() && ry >= p[1] && ry <= p[1] + v.getHeight();
        }

        /** Найглибший клікабельний view під точкою (без полів вводу, списків і того, що вже анімується). */
        private View find(View root, int rx, int ry) {
            View hit = deepest(root, rx, ry);
            for (View v = hit; v != null; v = v.getParent() instanceof View ? (View) v.getParent() : null) {
                if (Boolean.TRUE.equals(v.getTag(R.id.lu_no_press))) return null;
                if (v instanceof EditText || v instanceof RecyclerView || v instanceof AbsListView
                        || v instanceof ScrollView || v instanceof HorizontalScrollView) return null;
                if ((v.isClickable() || v.isLongClickable()) && v.isEnabled() && v.getVisibility() == View.VISIBLE) {
                    // у нього своя анімація масштабу (не наша пружина, що ще дозатухає) — не втручаємось
                    if ((v.getScaleX() != 1f || v.getScaleY() != 1f) && v.getTag(R.id.lu_spring_sx) == null) return null;
                    if (v.getWidth() >= screenW * 0.98f && v.getHeight() > v.getResources().getDisplayMetrics().heightPixels * 0.5f) return null;
                    return v;
                }
            }
            return null;
        }

        private static View deepest(View v, int rx, int ry) {
            if (v.getVisibility() != View.VISIBLE || !inside(v, rx, ry)) return null;
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = g.getChildCount() - 1; i >= 0; i--) { // верхні (останні) — першими
                    View r = deepest(g.getChildAt(i), rx, ry);
                    if (r != null) return r;
                }
            }
            return v;
        }
    }

    // Пружини

    private static void press(View v, float to) {
        spring(v, DynamicAnimation.SCALE_X, to, 2200f, SpringForce.DAMPING_RATIO_NO_BOUNCY);
        spring(v, DynamicAnimation.SCALE_Y, to, 2200f, SpringForce.DAMPING_RATIO_NO_BOUNCY);
    }

    private static void settle(View v, boolean bounce) {
        float damping = bounce ? 0.52f : SpringForce.DAMPING_RATIO_NO_BOUNCY;
        spring(v, DynamicAnimation.SCALE_X, 1f, 520f, damping);
        spring(v, DynamicAnimation.SCALE_Y, 1f, 520f, damping);
    }

    private static void spring(View v, DynamicAnimation.ViewProperty prop, float to, float stiffness, float damping) {
        Springs.to(v, prop, to, stiffness, damping); // спільні з рештою застосунку пружини — без двох анімацій на одній властивості
    }
}
