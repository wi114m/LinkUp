package edu.linkup.utils;

import javafx.animation.Animation;
import javafx.scene.Node;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Охоронець нескінченних анімацій.
 *
 * Анімація в JavaFX працює (і з'їдає CPU/GPU кожен кадр), доки її явно не зупинили, —
 * навіть якщо вузол давно прибрали зі сцени чи вікно згорнуте. bind(...) прив'язує анімацію до вузла:
 *  - вузол прибрали зі сцени → анімація зупиняється назавжди;
 *  - вікно згорнуте / власник прихований → пауза, потім продовження з того ж місця.
 * Анімації, які код зупинив сам, охоронець не перезапускає.
 */
public final class AnimGuard {

    private AnimGuard() {}

    private static final class Entry {
        final WeakReference<Animation> anim;
        final WeakReference<Node> node;
        final WeakReference<Node> owner;
        boolean pausedByGuard;

        Entry(Animation a, Node n, Node o) {
            anim = new WeakReference<>(a);
            node = new WeakReference<>(n);
            owner = new WeakReference<>(o);
        }
    }

    private static final Set<Entry> ENTRIES = Collections.newSetFromMap(new WeakHashMap<>());
    private static final List<Entry> STRONG = Collections.synchronizedList(new ArrayList<>());
    private static volatile boolean windowVisible = true;

    public static <T extends Animation> T bind(T anim, Node node) {
        return bind(anim, node, null);
    }

    /**
     * @param owner вузол, чия видимість теж має значення (наприклад, заглушка, яку ховають), або null
     */
    public static <T extends Animation> T bind(T anim, Node node, Node owner) {
        if (anim == null || node == null) return anim;
        Entry e = new Entry(anim, node, owner);
        STRONG.add(e);
        ENTRIES.add(e);
        node.sceneProperty().addListener((o, old, sc) -> {
            if (old != null && sc == null) release(e, true);
            else update(e);
        });
        if (owner != null) owner.visibleProperty().addListener((o, a, b) -> update(e));
        // анімація завершилась/зупинена кодом — забуваємо про неї
        anim.statusProperty().addListener((o, a, st) -> {
            if (st == Animation.Status.STOPPED && !e.pausedByGuard) release(e, false);
        });
        update(e);
        return anim;
    }

    private static void release(Entry e, boolean stop) {
        Animation a = e.anim.get();
        if (stop && a != null) safe(a::stop);
        STRONG.remove(e);
        ENTRIES.remove(e);
    }

    private static void update(Entry e) {
        Animation a = e.anim.get();
        Node n = e.node.get();
        if (a == null || n == null) { release(e, false); return; }
        Node owner = e.owner.get();
        boolean shouldRun = windowVisible && n.getScene() != null && (owner == null || owner.isVisible());
        if (!shouldRun) {
            if (a.getStatus() == Animation.Status.RUNNING) {
                e.pausedByGuard = safe(a::pause);
            }
        } else if (e.pausedByGuard && a.getStatus() == Animation.Status.PAUSED) {
            e.pausedByGuard = false;
            safe(a::play);
        }
    }

    /**
     * Анімацію, вкладену в Parallel/SequentialTransition, напряму зупиняти не можна
     * (JavaFX кидає IllegalStateException) — нею керує батьківська анімація, тож просто пропускаємо.
     */
    private static boolean safe(Runnable r) {
        try {
            r.run();
            return true;
        } catch (IllegalStateException ex) {
            return false;
        }
    }

    /** Вікно згорнули/розгорнули — ставимо на паузу або продовжуємо все прив'язане. */
    public static void setWindowVisible(boolean visible) {
        if (windowVisible == visible) return;
        windowVisible = visible;
        List<Entry> copy;
        synchronized (STRONG) { copy = new ArrayList<>(STRONG); }
        for (Entry e : copy) update(e);
        Skeleton.setPaused(!visible);
    }

    public static boolean isWindowVisible() { return windowVisible; }
}
