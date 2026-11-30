package com.linkup.linkupmobile.utils;

import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;

import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/**
 * Мʼякі краї прокрутки по всьому застосунку: вміст, що їде під шапку чи до низу, плавно тане,
 * а не обрізається рівною лінією. Плюс "вуаль" під статус-баром для екранів, де вміст їде під шапку.
 */
public final class SoftEdges {

    private SoftEdges() { }

    /** Обійти дерево й увімкнути мʼякі краї всім вертикальним прокрутним спискам. tag "lu_hard_edge" — пропустити. */
    public static void apply(View v) {
        if (v == null) return;
        if ("lu_hard_edge".equals(v.getTag())) return;
        // Стрічка повідомлень: нижній край — саме поле вводу; згасання там з'їдало б останню бульбашку
        if (v.getId() == com.linkup.linkupmobile.R.id.messagesRecyclerView) return;
        boolean vertical = v instanceof ScrollView || v instanceof NestedScrollView
                || (v instanceof RecyclerView && isVertical((RecyclerView) v));
        if (vertical && !v.isVerticalFadingEdgeEnabled()) {
            v.setVerticalFadingEdgeEnabled(true);
            v.setFadingEdgeLength(Math.round(22 * v.getResources().getDisplayMetrics().density));
        }
        if (v instanceof ViewGroup && !(v instanceof RecyclerView)) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) apply(g.getChildAt(i));
        }
    }

    private static boolean isVertical(RecyclerView rv) {
        RecyclerView.LayoutManager lm = rv.getLayoutManager();
        if (lm instanceof LinearLayoutManager) return ((LinearLayoutManager) lm).getOrientation() == RecyclerView.VERTICAL;
        return lm == null || lm.canScrollVertically();
    }

    /** Вертикальна вуаль кольором тла: суцільна вгорі (статус-бар, шапка) і прозора внизу. */
    public static GradientDrawable scrim(int bgColor) {
        int a = bgColor & 0x00FFFFFF;
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF000000 | a, 0xF2000000 | a, 0xD9000000 | a, a});
    }

    /**
     * Вуаль під статус-баром для екрана, де вміст прокручується під годинник: вміст тане
     * під статус-баром, а годинник та іконки лишаються читабельними. Повторний виклик лише оновлює висоту.
     */
    public static void statusScrim(android.app.Activity a, int topInset) {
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
            s.setBackground(scrim(a.getColor(com.linkup.linkupmobile.R.color.lu_bg_solid)));
            content.addView(s, new android.widget.FrameLayout.LayoutParams(-1, h, android.view.Gravity.TOP));
        } else if (s.getLayoutParams().height != h) {
            s.getLayoutParams().height = h;
            s.requestLayout();
        }
    }
}
