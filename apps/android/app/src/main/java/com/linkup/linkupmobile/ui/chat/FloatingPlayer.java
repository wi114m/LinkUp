package com.linkup.linkupmobile.ui.chat;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.linkup.linkupmobile.ui.ConceptTabBar;
import com.linkup.linkupmobile.ui.main.MainActivity;
import com.linkup.linkupmobile.ui.share.ShareActivity;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.RemoteConfig;
import com.linkup.linkupmobile.utils.SafeArea;
import com.linkup.linkupmobile.utils.SoftEdges;

import java.util.WeakHashMap;

/**
 * Глобальний плаваючий міні-плеєр: живе поверх будь-якого екрана застосунку (і поверх профілів, карток, шторок),
 * поки грає голосове чи аудіо. Його можна перетягнути вгору / вниз (прилипає до краю) або змахнути вбік, щоб зупинити.
 * У чаті є свій плеєр над полем вводу, тож там плаваючий зʼявляється лише коли чат перекрито (профіль тощо).
 */
public final class FloatingPlayer {

    /** Екран, що хоче знати про плеєр (відступ під списком, відкриття чату з плеєра). */
    public interface Host {
        /** Висота, яку плеєр займає знизу (0 — схований або вгорі). */
        default void onPlayerSpace(int px) { }
        /** true — тап по назві оброблено (інакше відкриваємо чат через головний екран). */
        default boolean onPlayerOpen(VoicePlayer.Track t) { return false; }
    }

    /** Розмітка-оверлей, над якою в чаті має бути видно плаваючий плеєр (профіль, картки). */
    public static final String OVERLAY_TAG = "lu_overlay";
    public static final String EXTRA_JUMP = "OPEN_JUMP_TO";

    private static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final Interpolator SPRING = Motion.POP;
    private static boolean atTop;
    private static final WeakHashMap<Activity, Floater> attached = new WeakHashMap<>();

    private FloatingPlayer() { }

    public static void install(Application app) {
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(@NonNull Activity a, @Nullable Bundle b) { }
            @Override public void onActivityStarted(@NonNull Activity a) { attach(a); }
            @Override public void onActivityResumed(@NonNull Activity a) { }
            @Override public void onActivityPaused(@NonNull Activity a) { }
            @Override public void onActivityStopped(@NonNull Activity a) { }
            @Override public void onActivitySaveInstanceState(@NonNull Activity a, @NonNull Bundle b) { }
            @Override public void onActivityDestroyed(@NonNull Activity a) { attached.remove(a); }
        });
    }

    private static boolean excluded(Activity a) {
        String n = a.getClass().getName();
        return a instanceof ShareActivity // короткий вибір чату: плеєр лише закривав би список
                || n.contains(".auth.") || n.endsWith("CallActivity") || n.endsWith("CameraActivity")
                || n.contains("cropper") || n.endsWith("PaymentActivity");
    }

    private static void attach(Activity a) {
        // мʼякі краї прокрутки для всього вікна (після першої розмітки)
        a.getWindow().getDecorView().post(() -> SoftEdges.apply(a.getWindow().getDecorView()));
        if (excluded(a) || attached.containsKey(a)) return;
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        Floater f = new Floater(a, decor);
        attached.put(a, f);
        decor.addView(f, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        decor.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
            @Override public void onChildViewAdded(View parent, View child) {
                // нова шторка / профіль — мʼякі краї прокрутки й плеєр поверх
                if (child != f) f.post(() -> { SoftEdges.apply(child); f.bringToFront(); f.update(); });
            }
            @Override public void onChildViewRemoved(View parent, View child) {
                if (child != f) f.post(f::update);
            }
        });
    }

    /** Оверлей у чаті закрився / відкрився не через decor (напр. змінилась видимість) — перерахувати. */
    public static void refresh(Activity a) {
        Floater f = attached.get(a);
        if (f != null) f.update();
    }

    /** Панель вкладок сховалась / з'явилась — плеєр плавно стає на своє нове місце. */
    public static void settle(Activity a) {
        Floater f = attached.get(a);
        if (f != null && f.getVisibility() == View.VISIBLE) f.place(true);
    }

    // Сам плеєр

    private static final class Floater extends FrameLayout {
        private final Activity act;
        private final ViewGroup decor;
        private final MiniPlayer player;
        private final float d;
        private final int slop;
        private int top, bottom;
        private float downX, downY, startTy;
        private boolean drag, swipe;
        private VelocityTracker vel;
        private boolean playerShown;

        Floater(Activity a, ViewGroup decor) {
            super(a);
            this.act = a;
            this.decor = decor;
            d = a.getResources().getDisplayMetrics().density;
            slop = ViewConfiguration.get(a).getScaledTouchSlop();
            setClipChildren(false);
            setClipToPadding(false);
            setElevation(dp(30));
            setVisibility(GONE);
            player = new MiniPlayer(a);
            player.setElevation(dp(10));
            LayoutParams lp = new LayoutParams(-1, -2);
            lp.leftMargin = lp.rightMargin = dp(12);
            addView(player, lp);
            player.setOnOpen(this::open);
            ViewCompat.setOnApplyWindowInsetsListener(this, (v, wi) -> {
                top = SafeArea.of(wi).top;
                bottom = Math.max(SafeArea.of(wi).bottom, wi.getInsets(WindowInsetsCompat.Type.ime()).bottom);
                place(false);
                return wi;
            });
        }

        private int dp(float v) { return Math.round(v * d); }

        // Стежимо за плеєром самі: поки Floater схований, висота MiniPlayer — 0, тож OnHeight тут не годиться
        private final VoicePlayer.Listener watch = new VoicePlayer.Listener() {
            @Override public void onTrack(VoicePlayer.Track t) {
                boolean now = t != null;
                if (now == playerShown) return;
                playerShown = now;
                if (now) update();
                else postDelayed(() -> { if (!playerShown) update(); }, 320); // дати MiniPlayer доанімувати зникнення
            }
            @Override public void onState(boolean playing, boolean loading, float progress, int positionMs, int durationMs) { }
        };

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            VoicePlayer.get().addListener(watch);
        }

        @Override protected void onDetachedFromWindow() {
            VoicePlayer.get().removeListener(watch);
            super.onDetachedFromWindow();
        }

        /** Чи видно плаваючий плеєр на цьому екрані зараз. */
        private boolean wanted() {
            if (!playerShown || !RemoteConfig.on(RemoteConfig.PLAYER)) return false;
            if (!(act instanceof ChatActivity)) return true;
            for (int i = 0; i < decor.getChildCount(); i++) {
                View c = decor.getChildAt(i);
                if (c != this && OVERLAY_TAG.equals(c.getTag()) && c.getVisibility() == VISIBLE) return true;
            }
            return false;
        }

        void update() {
            boolean w = wanted();
            setVisibility(w ? VISIBLE : GONE);
            if (w) place(false);
            if (act instanceof Host) {
                int h = player.getHeight() > 0 ? player.getHeight() : dp(56);
                ((Host) act).onPlayerSpace(w && !atTop ? h + dp(20) : 0);
            }
        }

        /** Положення: прилипає до низу (над панеллю вкладок або навігацією) або до верху — під шапкою екрана, щоб не закрити її кнопок. */
        private void place(boolean animate) {
            int h = getHeight() > 0 ? getHeight() : dp(64);
            int H = decor.getHeight();
            int tabs = ConceptTabBar.spaceIn(decor);
            float ty = atTop ? -(H - h - top - dp(62)) : -Math.max(bottom + dp(12), tabs > 0 ? tabs + dp(8) : 0);
            if (animate) animate().translationY(ty).setDuration(Motion.SLOW).setInterpolator(SPRING).start();
            else { animate().cancel(); setTranslationY(ty); }
        }

        private void open(VoicePlayer.Track t) {
            if (act instanceof Host && ((Host) act).onPlayerOpen(t)) return;
            if (t.chatId == null) return;
            Intent i = new Intent(act, MainActivity.class);
            i.putExtra(MainActivity.EXTRA_OPEN_CHAT, t.chatId);
            i.putExtra(EXTRA_JUMP, t.id);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            act.startActivity(i);
        }

        // ── Перетягування: вертикально — переставити, вбік — зупинити ──

        private boolean music() {
            VoicePlayer.Track t = VoicePlayer.get().track();
            return t != null && !t.voice;
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX();
                    downY = e.getRawY();
                    startTy = getTranslationY();
                    drag = swipe = false;
                    if (vel != null) vel.recycle();
                    vel = VelocityTracker.obtain();
                    vel.addMovement(e);
                    return false;
                case MotionEvent.ACTION_MOVE:
                    if (vel != null) vel.addMovement(e);
                    float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                    if (Math.abs(dy) > slop * 1.5f && Math.abs(dy) > Math.abs(dx)) { drag = true; return true; }
                    // музика: убік — інший трек (це робить сама капсула); зупинити — змахнути вниз
                    if (!music() && Math.abs(dx) > slop * 1.5f && Math.abs(dx) > Math.abs(dy) * 1.3f) { swipe = true; return true; }
                    return false;
                default:
                    return false;
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (!drag && !swipe) return super.onTouchEvent(e);
            if (vel != null) vel.addMovement(e);
            float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_MOVE:
                    if (drag) setTranslationY(startTy + dy);
                    else {
                        player.setTranslationX(dx);
                        player.setAlpha(1f - Math.min(0.7f, Math.abs(dx) / (getWidth() * 0.8f)));
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    float vx = 0f, vy = 0f;
                    if (vel != null) { vel.computeCurrentVelocity(1000); vx = vel.getXVelocity(); vy = vel.getYVelocity(); vel.recycle(); vel = null; }
                    if (drag && !atTop && dy > dp(40) && music()) { // змахнули вниз — музику зупинено
                        animate().translationY(getHeight()).setDuration(Motion.NORMAL).setInterpolator(EASE)
                                .withEndAction(() -> VoicePlayer.get().stop()).start();
                    } else if (drag) {
                        float center = decor.getHeight() + getTranslationY() - getHeight() / 2f;
                        atTop = vy < -900 * d || (Math.abs(vy) < 900 * d && center < decor.getHeight() / 2f);
                        place(true);
                        update();
                    } else {
                        boolean away = Math.abs(dx) > getWidth() * 0.35f || Math.abs(vx) > 1200 * d;
                        if (away) {
                            float to = Math.signum(dx != 0 ? dx : vx) * getWidth();
                            player.animate().translationX(to).alpha(0f).setDuration(Motion.NORMAL).setInterpolator(EASE).withEndAction(() -> {
                                VoicePlayer.get().stop();
                                player.setTranslationX(0f);
                                player.setAlpha(1f);
                            }).start();
                        } else {
                            player.animate().translationX(0f).alpha(1f).setDuration(Motion.NORMAL).setInterpolator(SPRING).start();
                        }
                    }
                    drag = swipe = false;
                    return true;
            }
            return true;
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            if (changed) place(false);
        }
    }

    @SuppressWarnings("unused")
    private static Context ctx(View v) { return v.getContext(); }
}
