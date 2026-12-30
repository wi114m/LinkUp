package com.linkup.linkupmobile.utils;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.linkup.linkupmobile.R;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Мʼякі краї прокрутки по всьому застосунку: вміст, що їде під шапку чи до низу, плавно тане,
 * а не обрізається рівною лінією. Плюс "вуаль" під статус-баром для екранів, де вміст їде під шапку.
 */
public final class SoftEdges {

    /** Списки, які вже під наглядом. */
    private static final Map<View, Boolean> ON = new WeakHashMap<>();

    private SoftEdges() { }

    /** Обійти дерево й увімкнути мʼякі краї всім вертикальним прокрутним спискам. tag "lu_hard_edge" — пропустити. */
    public static void apply(View v) {
        if (v == null) return;
        if ("lu_hard_edge".equals(v.getTag())) return;
        // Стрічка повідомлень: нижній край — саме поле вводу; згасання там з'їдало б останню бульбашку
        if (v.getId() == R.id.messagesRecyclerView) return;
        boolean vertical = v instanceof ScrollView || v instanceof NestedScrollView
                || (v instanceof RecyclerView && isVertical((RecyclerView) v));
        if (vertical && ON.put(v, Boolean.TRUE) == null) {
            v.setFadingEdgeLength(Math.round(22 * v.getResources().getDisplayMetrics().density));
            sync(v);
            // відступи змінюються на ходу (клавіатура, нижня панель)
            v.addOnLayoutChangeListener((x, l, t, r, b, ol, ot, or, ob) -> sync(x));
        }
        if (v instanceof ViewGroup && !(v instanceof RecyclerView)) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) apply(g.getChildAt(i));
        }
    }

    /**
     * Система малює згасання на межі внутрішнього відступу. Якщо вміст видно й у самому відступі
     * (clipToPadding = false), там виходить смуга посеред рядків, тож згасання такому списку не потрібне.
     */
    private static void sync(View v) {
        boolean soft = ((ViewGroup) v).getClipToPadding() || (v.getPaddingTop() == 0 && v.getPaddingBottom() == 0);
        if (v.isVerticalFadingEdgeEnabled() == soft) return;
        v.setVerticalFadingEdgeEnabled(soft);
        v.invalidate();
    }

    private static boolean isVertical(RecyclerView rv) {
        RecyclerView.LayoutManager lm = rv.getLayoutManager();
        if (lm instanceof LinearLayoutManager) return ((LinearLayoutManager) lm).getOrientation() == RecyclerView.VERTICAL;
        return lm == null || lm.canScrollVertically();
    }

    /** Вертикальна вуаль кольором тла: суцільна вгорі (статус-бар, шапка) і прозора внизу. */
    public static GradientDrawable scrim(int bgColor) {
        int a = bgColor & 0x00FFFFFF;
        // суцільна під самою шапкою (~3/4 висоти) і коротке згасання знизу: крізь напівпрозору вуаль
        // текст рядків і аватари просвічували під заголовком і кнопками
        int s = 0xFF000000 | a;
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{s, s, s, s, s, s, s, 0x99000000 | a, a});
    }

    /**
     * Вуаль під статус-баром для екрана, де вміст прокручується під годинник: вміст тане
     * під статус-баром, а годинник та іконки лишаються читабельними. Повторний виклик лише оновлює висоту.
     */
    public static void statusScrim(Activity a, int topInset) {
        ViewGroup content = a.findViewById(android.R.id.content);
        if (content == null) return;
        View s = content.findViewWithTag("lu_status_scrim");
        int h = topInset + Math.round(14 * a.getResources().getDisplayMetrics().density);
        if (s == null) {
            s = new View(a);
            s.setTag("lu_status_scrim");
            s.setClickable(false);
            s.setFocusable(false);
            s.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            s.setBackground(scrim(a.getColor(R.color.lu_bg_solid)));
            content.addView(s, new FrameLayout.LayoutParams(-1, h, Gravity.TOP));
        } else if (s.getLayoutParams().height != h) {
            s.getLayoutParams().height = h;
            s.requestLayout();
        }
    }
}
