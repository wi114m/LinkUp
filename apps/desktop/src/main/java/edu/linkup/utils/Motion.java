package edu.linkup.utils;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;
import javafx.animation.Animation;
import javafx.animation.AnimationTimer;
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
 * Рух у додатку: тривалості, криві, пружина й спільний годинник. Якщо в Windows вимкнено «Ефекти анімації»
 * (Параметри → Спеціальні можливості → Візуальні ефекти), анімацій немає: декоративні не запускаються,
 * а переходи стану миттєві.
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
    public static Duration T_PRESS = Duration.millis(90);
    /** Наведення, підсвітка, швидке згасання/поява дрібних елементів. */
    public static Duration T_FAST = Duration.millis(170);
    /** Стандартна зміна стану: поява рядка, тост, перемикання вмісту. */
    public static Duration T_BASE = Duration.millis(230);
    /** Панелі, меню, картки. */
    public static Duration T_MEDIUM = Duration.millis(280);
    /** Великі входи (вікно, чат), святкові моменти. */
    public static Duration T_SLOW = Duration.millis(280);

    /** Період нескінченних петель (крапки набору, індикатор запису); не залежить від налаштувань системи. */
    public static final Duration T_LOOP = Duration.millis(280);

    private static final Duration INSTANT = Duration.millis(1);

    private static void setReduced(boolean on) {
        reduced = on;
        if (on) T_PRESS = T_FAST = T_BASE = T_MEDIUM = T_SLOW = INSTANT;
    }

    /** Нескінченна петля: якщо анімації вимкнено, не запускається. */
    public static void playLoop(Animation a) {
        if (!reduced) a.play();
    }

    /** Найближчий крок шкали для довільної тривалості (довгі декоративні петлі не чіпаємо). */
    public static Duration step(double ms) {
        if (reduced) return ms > 700 ? Duration.millis(ms) : INSTANT;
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
        if (reduced) return INSTANT;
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

    /** Крива аркушів iOS: швидкий старт, довге м'яке доїжджання (плеєр). */
    public static final Interpolator SHEET = Interpolator.SPLINE(0.32, 0.72, 0.0, 1.0);

    /** Загасна пружина 0 → 1: t — секунди, w — частота, z — загасання (1 — без перельоту). */
    public static double spring(double t, double w, double z) {
        if (t <= 0) return 0;
        double e = Math.exp(-z * w * t);
        if (z >= 1) return 1 - e * (1 + w * t);
        double wd = w * Math.sqrt(1 - z * z);
        return 1 - e * (Math.cos(wd * t) + z * w / wd * Math.sin(wd * t));
    }

    /** Анімація, яку веде {@link #run}. */
    public static final class Run {
        private final AnimationTimer timer;
        private final Runnable done;
        private boolean over;

        private Run(double total, DoubleConsumer frame, BooleanSupplier alive, Runnable done) {
            this.done = done;
            timer = new AnimationTimer() {
                private long last;
                private double ms;

                @Override public void handle(long now) {
                    // важкий кадр (вставка рядка, відкриття чату) лише затримує рух, а не «з'їдає» його шматок
                    if (last != 0) ms += Math.min(MAX_STEP_MS, (now - last) / 1e6);
                    last = now;
                    if (ms >= total || !alive.getAsBoolean()) { finish(); return; }
                    frame.accept(ms);
                }
            };
        }

        /** Завершити зараз: одразу кінцевий стан. */
        public void finish() {
            if (over) return;
            over = true;
            timer.stop();
            done.run();
        }
    }

    private static final double MAX_STEP_MS = 24;

    /**
     * Покадрова анімація: frame отримує мілісекунди від 0 до total, done викликається рівно один раз
     * (і тоді, коли вузол зник раніше). Нульовий кадр малюється одразу.
     */
    public static Run run(double total, DoubleConsumer frame, BooleanSupplier alive, Runnable done) {
        Run r = new Run(total, frame, alive, done);
        if (reduced) { r.finish(); return r; }
        frame.accept(0);
        r.timer.start();
        return r;
    }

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
        if (forced != null) { setReduced(Boolean.parseBoolean(forced)); return; }
        if (Os.LINUX) {
            Thread.ofPlatform().daemon().name("motion-detect").start(() -> {
                String on = Os.run(2, null, "gsettings", "get", "org.gnome.desktop.interface", "enable-animations");
                if ("false".equals(on)) javafx.application.Platform.runLater(() -> setReduced(true));
            });
            return;
        }
        if (!Os.WINDOWS) return;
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
                    boolean off = out.toString().matches("(?s).*MinAnimate\\s+REG_SZ\\s+0\\s.*");
                    javafx.application.Platform.runLater(() -> setReduced(off));
                }
            } catch (Exception ignored) { }
        }, "motion-detect");
        t.setDaemon(true);
        t.start();
    }

    /** true — користувач просив менше руху: анімацій немає. */
    public static boolean reduced() { return reduced; }
}
