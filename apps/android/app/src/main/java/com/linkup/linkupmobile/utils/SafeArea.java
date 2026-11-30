package com.linkup.linkupmobile.utils;

import android.app.Activity;
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * "Безпечна зона" екрана — те, чого інтерфейс не має перекривати: статус-бар (годинник, іконки),
 * виріз камери, навігаційна панель / смужка жестів. Усі екрани й шторки беруть відступи звідси.
 * Якщо телефон помилково повідомляє 0 для видимого статус-бару чи навігації (буває на оболонках
 * виробників) — підставляємо справжні системні розміри, тож елементи не залазять під годинник.
 */
public final class SafeArea {

    private SafeArea() { }

    private static final int TYPES = WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout();

    /** Безпечні відступи з інсетів (null — оцінка з системних розмірів). */
    public static Insets of(@Nullable WindowInsetsCompat wi) {
        Insets b = wi != null ? wi.getInsets(TYPES) : Insets.NONE;
        int top = b.top, bottom = b.bottom;
        boolean statusVisible = wi == null || wi.isVisible(WindowInsetsCompat.Type.statusBars());
        boolean navVisible = wi == null || wi.isVisible(WindowInsetsCompat.Type.navigationBars());
        if (top == 0 && statusVisible) top = sysDimen("status_bar_height");
        // Нижній: оболонки виробників іноді повідомляють 0 при видимих трьох кнопках навігації — тоді
        // беремо справжню висоту панелі. У режимі жестів 0 буває законно (смужку сховано), тож його не чіпаємо.
        if (bottom == 0 && navVisible && (wi == null || threeButtonNav())) bottom = sysDimen("navigation_bar_height");
        return Insets.of(b.left, top, b.right, bottom);
    }

    /** Безпечні відступи для view, що вже на екрані (оверлеї, шторки). */
    public static Insets of(View anyView) {
        return of(anyView != null ? ViewCompat.getRootWindowInsets(anyView) : null);
    }

    /** Відступ знизу з урахуванням клавіатури. */
    public static int bottomWithIme(@Nullable WindowInsetsCompat wi) {
        int ime = wi != null ? wi.getInsets(WindowInsetsCompat.Type.ime()).bottom : 0;
        return Math.max(of(wi).bottom, ime);
    }

    /**
     * Для екранів без власної обробки: корінь розмітки отримує відступи безпечної зони
     * (фон лишається на весь екран, а вміст — у безпечній зоні). Повторний виклик безпечний.
     */
    public static void padRoot(Activity a) {
        ViewGroup content = a.findViewById(android.R.id.content);
        if (content == null || content.getChildCount() == 0) return;
        View root = content.getChildAt(0);
        if (root.getTag(com.linkup.linkupmobile.R.id.lu_safe_area) != null) return;
        final int l = root.getPaddingLeft(), t = root.getPaddingTop(), r = root.getPaddingRight(), btm = root.getPaddingBottom();
        root.setTag(com.linkup.linkupmobile.R.id.lu_safe_area, Boolean.TRUE);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, wi) -> {
            Insets s = of(wi);
            v.setPadding(l + s.left, t + s.top, r + s.right, btm + bottomWithIme(wi));
            return wi;
        });
        ViewCompat.requestApplyInsets(root);
    }

    /** Навігація трьома кнопками (а не жестами): config_navBarInteractionMode == 0. */
    private static boolean threeButtonNav() {
        try {
            Resources r = Resources.getSystem();
            int id = r.getIdentifier("config_navBarInteractionMode", "integer", "android");
            return id > 0 && r.getInteger(id) == 0;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Безпечна зона для view з фіксованими відступами в розмітці (кнопки поверх повноекранного вмісту):
     * до початкових marginTop / marginBottom додаються системні відступи (статус-бар, виріз, навігація).
     */
    public static void marginTop(View v) { margins(v, true); }

    public static void marginBottom(View v) { margins(v, false); }

    private static void margins(View v, boolean top) {
        if (v == null || !(v.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) return;
        ViewGroup.MarginLayoutParams lp0 = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
        final int base = top ? lp0.topMargin : lp0.bottomMargin;
        final int baseL = lp0.leftMargin, baseR = lp0.rightMargin;
        ViewCompat.setOnApplyWindowInsetsListener(v, (view, wi) -> {
            Insets s = of(wi);
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
            if (top) lp.topMargin = base + s.top; else lp.bottomMargin = base + s.bottom;
            lp.leftMargin = baseL + s.left;
            lp.rightMargin = baseR + s.right;
            view.setLayoutParams(lp);
            return wi;
        });
        ViewCompat.requestApplyInsets(v);
    }

    private static int sysDimen(String name) {
        try {
            Resources r = Resources.getSystem();
            int id = r.getIdentifier(name, "dimen", "android");
            return id > 0 ? r.getDimensionPixelSize(id) : 0;
        } catch (Exception e) {
            return 0;
        }
    }
}
