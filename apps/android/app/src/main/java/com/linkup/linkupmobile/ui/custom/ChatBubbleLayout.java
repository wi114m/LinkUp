package com.linkup.linkupmobile.ui.custom;

import android.content.Context;
import android.text.Layout;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/**
 * Бульбашка повідомлення. Діти: [шапка tag="head" (переслано / відповідь, необов'язкова)],
 * [медіа-слот (необов'язковий)], текст, час/статус.
 * - Якщо час влазить у кінець останнього рядка тексту — ставимо його туди (як у Telegram),
 *   інакше переносимо нижче праворуч.
 * - Медіа без тексту: якщо в медіа tag="overlay" (голосове) — час накладається в правий нижній кут,
 *   інакше — окремим рядком під медіа.
 */
public class ChatBubbleLayout extends ViewGroup {

    private final int gap;
    private final int metaGapV;

    public ChatBubbleLayout(Context context) { this(context, null); }

    public ChatBubbleLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
        float d = context.getResources().getDisplayMetrics().density;
        gap = Math.round(8 * d);
        metaGapV = Math.round(2 * d);
    }

    /** Шапка над вмістом: "Переслано від…" і цитата відповіді. */
    private View head() {
        View v = getChildCount() > 0 ? getChildAt(0) : null;
        return v != null && "head".equals(v.getTag()) ? v : null;
    }
    private int off() { return head() != null ? 1 : 0; }
    /** Кнопки бота під вмістом (tag="kb", остання дитина, необов'язкова). */
    private View kb() {
        View v = getChildCount() > 0 ? getChildAt(getChildCount() - 1) : null;
        return v != null && "kb".equals(v.getTag()) ? v : null;
    }
    /** Прев'ю посилання під текстом (tag="link", одразу після часу, необов'язкове). */
    private View link() {
        for (int i = getChildCount() - 1; i >= 0; i--) if ("link".equals(getChildAt(i).getTag())) return getChildAt(i);
        return null;
    }
    private int count() { return getChildCount() - off() - (kb() != null ? 1 : 0) - (link() != null ? 1 : 0); }
    private View media() { return count() >= 3 ? getChildAt(off()) : null; }
    private View text() { return getChildAt(off() + (count() >= 3 ? 1 : 0)); }
    private View meta() { return getChildAt(off() + (count() >= 3 ? 2 : 1)); }

    /** Медіа з tag="overlay" (саме або перша дитина слота) — час накладається поверх. */
    private static boolean isOverlay(View media) {
        if ("overlay".equals(media.getTag())) return true;
        return media instanceof ViewGroup && ((ViewGroup) media).getChildCount() > 0
                && "overlay".equals(((ViewGroup) media).getChildAt(0).getTag());
    }

    private static boolean shown(View v) { return v != null && v.getVisibility() != GONE; }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        if (count() < 2) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
            return;
        }
        View media = media(), text = text(), meta = meta();
        int padH = getPaddingLeft() + getPaddingRight();
        int padV = getPaddingTop() + getPaddingBottom();
        int maxW = MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED
                ? Integer.MAX_VALUE / 2 : MeasureSpec.getSize(widthMeasureSpec);
        int avail = Math.max(0, maxW - padH);

        meta.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        int metaW = meta.getMeasuredWidth(), metaH = meta.getMeasuredHeight();

        int mediaW = 0, mediaH = 0;
        if (shown(media)) {
            media.measure(MeasureSpec.makeMeasureSpec(avail, MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            mediaW = media.getMeasuredWidth();
            mediaH = media.getMeasuredHeight();
        }

        int w, h;
        if (!shown(text)) {
            if (shown(media)) {
                if (isOverlay(media)) {
                    w = Math.max(mediaW, metaW);
                    h = Math.max(mediaH, metaH);
                } else {
                    w = Math.max(mediaW, metaW);
                    h = mediaH + metaGapV + metaH;
                }
            } else {
                w = metaW;
                h = metaH;
            }
        } else {
            text.measure(MeasureSpec.makeMeasureSpec(avail, MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            int textW = text.getMeasuredWidth(), textH = text.getMeasuredHeight();
            float lastLine = textW;
            if (text instanceof TextView) {
                Layout l = ((TextView) text).getLayout();
                if (l != null && l.getLineCount() > 0) {
                    lastLine = l.getLineWidth(l.getLineCount() - 1) + text.getPaddingLeft() + text.getPaddingRight();
                }
            }
            int lineAvail = Math.max(avail, mediaW);
            if (shown(link())) { // під прев'ю час іде окремим рядком
                w = Math.max(textW, metaW);
                h = textH;
            } else if (lastLine + gap + metaW <= avail) {
                w = Math.max(textW, (int) Math.ceil(lastLine) + gap + metaW);
                h = Math.max(textH, metaH);
            } else {
                w = Math.max(textW, metaW);
                h = textH + metaH;
            }
            w = Math.min(Math.max(w, mediaW), lineAvail);
            if (shown(media)) h += mediaH + gap / 2;
            View lk = link();
            if (shown(lk)) {
                int cap = Math.min(avail, Math.round(270 * getResources().getDisplayMetrics().density));
                lk.measure(MeasureSpec.makeMeasureSpec(cap, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                w = Math.min(Math.max(w, lk.getMeasuredWidth()), avail);
                lk.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                h += gap / 2 + lk.getMeasuredHeight() + metaGapV + metaH;
            }
        }
        // ширину задали явно (підпис під фото — на всю ширину картки)
        if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.EXACTLY) w = Math.max(w, avail);
        View kb = kb();
        boolean hasKb = shown(kb);
        if (hasKb) {
            // кнопки — не вужчі за 220dp (або всю доступну ширину), ряди ділять ширину порівну
            kb.measure(MeasureSpec.makeMeasureSpec(avail, MeasureSpec.AT_MOST), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            int minKb = Math.round(220 * getResources().getDisplayMetrics().density);
            w = Math.min(Math.max(w, Math.max(kb.getMeasuredWidth(), minKb)), avail);
        }
        View head = head();
        if (shown(head)) {
            head.measure(MeasureSpec.makeMeasureSpec(avail, MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            w = Math.min(Math.max(w, head.getMeasuredWidth()), avail);
            // шапка — на всю ширину бульбашки
            head.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            h += head.getMeasuredHeight() + (shown(media) || shown(text) ? gap / 2 : metaGapV);
        }
        if (hasKb) {
            kb.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            h += gap / 2 + kb.getMeasuredHeight();
        }
        setMeasuredDimension(Math.min(w + padH, maxW), h + padV);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        if (count() < 2) return;
        View media = media(), text = text(), meta = meta(), head = head();
        int left = getPaddingLeft(), top = getPaddingTop();
        int right = getMeasuredWidth() - getPaddingRight();
        int bottom = getMeasuredHeight() - getPaddingBottom();

        int y = top;
        if (shown(head)) {
            head.layout(left, y, left + head.getMeasuredWidth(), y + head.getMeasuredHeight());
            y += head.getMeasuredHeight() + (shown(media) || shown(text) ? gap / 2 : metaGapV);
        }
        if (shown(media)) {
            media.layout(left, y, left + media.getMeasuredWidth(), y + media.getMeasuredHeight());
            y += media.getMeasuredHeight() + (shown(text) ? gap / 2 : 0);
        }
        if (shown(text)) {
            text.layout(left, y, left + text.getMeasuredWidth(), y + text.getMeasuredHeight());
            View lk = link();
            if (shown(lk)) {
                int ly = y + text.getMeasuredHeight() + gap / 2;
                lk.layout(left, ly, left + lk.getMeasuredWidth(), ly + lk.getMeasuredHeight());
            }
        }
        View kb = kb();
        if (shown(kb)) {
            int kh = kb.getMeasuredHeight();
            kb.layout(left, bottom - kh, left + kb.getMeasuredWidth(), bottom);
            bottom -= kh + gap / 2;
        }
        int mw = meta.getMeasuredWidth(), mh = meta.getMeasuredHeight();
        meta.layout(right - mw, bottom - mh, right, bottom);
    }
}
