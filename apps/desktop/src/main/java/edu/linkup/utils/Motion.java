package edu.linkup.utils;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import javafx.animation.Animation;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.RotateTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.SequentialTransition;
import javafx.animation.Transition;
import javafx.animation.TranslateTransition;
import javafx.scene.Node;
import javafx.util.Duration;

/**
 * Зменшення руху (reduced motion). Декоративні анімації (конфеті, хвилі, гойдання, «дихання» тотема)
 * вимикаються, якщо в Windows вимкнено «Ефекти анімації» (Параметри → Спеціальні можливості → Візуальні ефекти).
 * Анімації, що пояснюють зміну стану (відкриття вікон, поява повідомлень), лишаються.
 *
 * Можна примусово ввімкнути/вимкнути: -Dlinkup.reducedMotion=true|false.
 */
public final class Motion {

    private static volatile boolean reduced;

    // ───────────── Шкала тривалостей (єдина для всього додатка) ─────────────
    // 5 кроків. Підбирати за відстанню/масштабом руху, а не «на око». Значення — як у сучасних
    // месенджерах: короткі, щоб інтерфейс відчувався швидким, але не «стрибав».

    // Ті самі 170 / 230 / 280 мс, що в Android; відгук на натискання — 90 мс.

    /** Натискання, «клік»-відгук, дрібні піктограми. */
    public static final Duration T_PRESS = Duration.millis(90);
    /** Наведення, підсвітка, швидке згасання/поява дрібних елементів. */
    public static final Duration T_FAST = Duration.millis(170);
    /** Стандартна зміна стану: поява рядка, тост, перемикання вмісту. */
    public static final Duration T_BASE = Duration.millis(230);
    /** Панелі, меню, картки. */
    public static final Duration T_MEDIUM = Duration.millis(280);
    /** Великі входи (вікно, чат), святкові моменти. */
    public static final Duration T_SLOW = Duration.millis(280);

    /** Найближчий крок шкали для довільної тривалості (довгі декоративні петлі не чіпаємо). */
    public static Duration step(double ms) {
        if (ms <= 110) return T_PRESS;
        if (ms <= 200) return T_FAST;
        if (ms <= 255) return T_BASE;
        if (ms <= 300) return T_MEDIUM;
        if (ms <= 700) return T_SLOW;
        return Duration.millis(ms);
    }

    /**
     * Тривалість кадру переходу інтерфейсу (меню, панелі, морфінг кнопок).
     * Короткі значення (≤160 мс) не змінюються, довші плавно стискаються (×0.4 понад 160 мс):
     * 260→200, 340→232, 420→264, 480→288. Функція монотонна, тож порядок ключових кадрів
     * в одному Timeline зберігається — змінюється лише загальний темп.
     */
    public static Duration ui(double ms) {
        if (ms <= 160) return Duration.millis(ms);
        return Duration.millis(Math.round(160 + (ms - 160) * 0.4));
    }

    // ───────────── Криві руху ─────────────
    // Стандартні Interpolator.EASE_IN/EASE_OUT/EASE_BOTH у JavaFX майже лінійні (згладжують лише 20% на краях),
    // тож рух виглядав «механічним» і різким на старті/фініші. Ці криві — як у Material/iOS.

    /** Поява, вхід: швидкий старт, м'яке гальмування. */
    public static final Interpolator EASE_OUT = Interpolator.SPLINE(0.05, 0.7, 0.1, 1.0);
    /** Зникнення, вихід: м'який старт, швидкий кінець. */
    public static final Interpolator EASE_IN = Interpolator.SPLINE(0.3, 0.0, 0.8, 0.15);
    /** Переміщення між двома станами (і зворотні «дихальні» петлі). */
    public static final Interpolator EASE_IN_OUT = Interpolator.SPLINE(0.2, 0.0, 0.0, 1.0);
    /** Виразний вхід великих елементів (панелі, картки): дуже швидкий старт, довгий м'який хвіст. */
    public static final Interpolator EMPHASIZED = Interpolator.SPLINE(0.05, 0.7, 0.1, 1.0);
    /**
     * М'яка «пружина» для коротких появ (кнопки, картки, реакції): ледь помітний перельот ~3%.
     * Замінює десяток різних пружин (перельот 8–17% і «желейні» коливання), через які все підстрибувало.
     */
    public static final Interpolator SPRING = new Interpolator() {
        @Override protected double curve(double t) {
            // cubic-bezier(0.3, 1.12, 0.45, 1): SPLINE не дозволяє значень понад 1, тому шукаємо параметр самі
            double lo = 0, hi = 1, u = t;
            for (int i = 0; i < 20; i++) {
                u = (lo + hi) / 2;
                if (bezier(u, 0.3, 0.45) < t) lo = u; else hi = u;
            }
            return bezier(u, 1.12, 1);
        }
    };

    private static double bezier(double u, double p1, double p2) {
        double v = 1 - u;
        return 3 * v * v * u * p1 + 3 * v * u * u * p2 + u * u * u;
    }

    /**
     * Запустити анімацію наведення/перемикання так, щоб вона НЕ змагалась із попередньою на тому ж вузлі
     * (раніше «вхід» і «вихід» наведення грали одночасно й смикали вузол). Попередня зупиняється,
     * нова починається з поточного стану.
     */
    public static void playExclusive(Animation anim) {
        if (anim == null) return;
        java.util.List<Node> targets = new java.util.ArrayList<>();
        collectTargets(anim, targets);
        for (Node n : targets) {
            Object prev = n.getProperties().get(EXCL_KEY);
            if (prev instanceof Animation pa && pa != anim) pa.stop();
            n.getProperties().put(EXCL_KEY, anim);
        }
        anim.stop();
        anim.play();
    }

    private static final String EXCL_KEY = "lu-motion-exclusive";

    private static void collectTargets(Animation a, java.util.List<Node> out) {
        if (a instanceof ParallelTransition pt) {
            if (pt.getNode() != null) out.add(pt.getNode());
            for (Animation c : pt.getChildren()) collectTargets(c, out);
        } else if (a instanceof SequentialTransition st) {
            if (st.getNode() != null) out.add(st.getNode());
            for (Animation c : st.getChildren()) collectTargets(c, out);
        } else if (a instanceof Transition t) {
            Node n = transitionNode(t);
            if (n != null && !out.contains(n)) out.add(n);
        }
    }

    private static Node transitionNode(Transition t) {
        if (t instanceof FadeTransition f) return f.getNode();
        if (t instanceof ScaleTransition s) return s.getNode();
        if (t instanceof TranslateTransition tr) return tr.getNode();
        if (t instanceof RotateTransition r) return r.getNode();
        return null;
    }

    private Motion() {}

    /** Визначити налаштування системи (у фоновому потоці — reg.exe може відповідати ~100 мс). */
    public static void detect() {
        String forced = System.getProperty("linkup.reducedMotion");
        if (forced != null) { reduced = Boolean.parseBoolean(forced); return; }
        if (!System.getProperty("os.name", "").toLowerCase().contains("win")) return;
        Thread t = new Thread(() -> {
            try {
                Process p = new ProcessBuilder("reg", "query", "HKCU\\Control Panel\\Desktop\\WindowMetrics", "/v", "MinAnimate")
                        .redirectErrorStream(true).start();
                StringBuilder out = new StringBuilder();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) out.append(line).append('\n');
                }
                if (p.waitFor(3, TimeUnit.SECONDS)) {
                    // «MinAnimate REG_SZ 0» — анімації вимкнено в системі
                    reduced = out.toString().matches("(?s).*MinAnimate\\s+REG_SZ\\s+0\\s.*");
                }
            } catch (Exception ignored) { }
        }, "motion-detect");
        t.setDaemon(true);
        t.start();
    }

    /** true — користувач просив менше руху: декоративні ефекти не програємо. */
    public static boolean reduced() { return reduced; }
}
