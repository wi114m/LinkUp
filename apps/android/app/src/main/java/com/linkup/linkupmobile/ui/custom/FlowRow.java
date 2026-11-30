package com.linkup.linkupmobile.ui.custom;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;

/** Рядок, що переносить дітей на наступну лінію (чипи реакцій). alignEnd — притискати до правого краю. */
public class FlowRow extends ViewGroup {

    private int gap;
    private boolean alignEnd;

    public FlowRow(Context c) { this(c, null); }

    public FlowRow(Context c, AttributeSet a) {
        super(c, a);
        gap = Math.round(5 * c.getResources().getDisplayMetrics().density);
        setClipChildren(false);
    }

    public void setAlignEnd(boolean end) {
        if (alignEnd != end) { alignEnd = end; requestLayout(); }
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int max = MeasureSpec.getSize(wSpec);
        if (MeasureSpec.getMode(wSpec) == MeasureSpec.UNSPECIFIED) max = Integer.MAX_VALUE;
        int lineW = 0, lineH = 0, w = 0, h = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View c = getChildAt(i);
            if (c.getVisibility() == GONE) continue;
            measureChild(c, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            int cw = c.getMeasuredWidth(), ch = c.getMeasuredHeight();
            if (lineW > 0 && lineW + gap + cw > max) {
                w = Math.max(w, lineW);
                h += lineH + gap;
                lineW = 0;
                lineH = 0;
            }
            lineW += (lineW > 0 ? gap : 0) + cw;
            lineH = Math.max(lineH, ch);
        }
        w = Math.max(w, lineW);
        h += lineH;
        setMeasuredDimension(resolveSize(w, wSpec), resolveSize(h, hSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int width = r - l;
        int y = 0, i = 0, n = getChildCount();
        while (i < n) {
            // набираємо лінію
            int lineW = 0, lineH = 0, start = i;
            while (i < n) {
                View c = getChildAt(i);
                if (c.getVisibility() == GONE) { i++; continue; }
                int cw = c.getMeasuredWidth();
                if (lineW > 0 && lineW + gap + cw > width) break;
                lineW += (lineW > 0 ? gap : 0) + cw;
                lineH = Math.max(lineH, c.getMeasuredHeight());
                i++;
            }
            int x = alignEnd ? width - lineW : 0;
            for (int k = start; k < i; k++) {
                View c = getChildAt(k);
                if (c.getVisibility() == GONE) continue;
                c.layout(x, y, x + c.getMeasuredWidth(), y + c.getMeasuredHeight());
                x += c.getMeasuredWidth() + gap;
            }
            y += lineH + gap;
        }
    }
}
