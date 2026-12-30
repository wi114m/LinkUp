package com.linkup.linkupmobile.ui.chat;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.data.model.Poll;
import com.linkup.linkupmobile.data.repository.Polls;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Motion;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Опитування в бульбашці. До голосу — кружечки (або квадратики, якщо відповідей кілька), після —
 * відсотки зі смужками, що виростають на місці кружечків.
 */
final class PollView extends LinearLayout {

    private final float d = getResources().getDisplayMetrics().density;
    private final TextView question, kind, foot, send;
    private final LinearLayout box;
    private final List<Row> rows = new ArrayList<>();
    private String id;
    private boolean results;
    /** Вибране, але ще не надіслане (кілька відповідей). */
    private final Set<Integer> draft = new TreeSet<>();

    PollView(Context c) {
        super(c);
        setOrientation(VERTICAL);
        question = new TextView(c);
        question.setTextSize(15.5f);
        question.setTypeface(LuFont.bold());
        addView(question);
        kind = new TextView(c);
        kind.setTextSize(12.5f);
        kind.setPadding(0, dp(2), 0, dp(6));
        addView(kind);
        box = new LinearLayout(c);
        box.setOrientation(VERTICAL);
        addView(box);
        send = new TextView(c);
        send.setTextSize(14.5f);
        send.setTypeface(LuFont.semibold());
        send.setGravity(Gravity.CENTER);
        send.setText(L.t("Проголосувати"));
        LayoutParams sl = new LayoutParams(-1, dp(40));
        sl.topMargin = dp(6);
        addView(send, sl);
        foot = new TextView(c);
        foot.setTextSize(12.5f);
        foot.setPadding(0, dp(6), dp(8), dp(2));
        addView(foot);
        setPadding(0, dp(2), 0, 0);
        setTag("overlay"); // час — у рядку з кількістю голосів
    }

    /** 252dp, а де бульбашка вужча (вибір повідомлень, малий екран) — скільки є. */
    @Override protected void onMeasure(int w, int h) {
        int max = MeasureSpec.getMode(w) == MeasureSpec.UNSPECIFIED ? Integer.MAX_VALUE : MeasureSpec.getSize(w);
        super.onMeasure(MeasureSpec.makeMeasureSpec(Math.min(max, dp(252)), MeasureSpec.EXACTLY), h);
    }

    private int dp(float v) { return Math.round(v * d); }

    static void bind(FrameLayout slot, Message m, Poll p, boolean mine, ChatActivity act) {
        PollView v = slot.getChildCount() == 1 && slot.getChildAt(0) instanceof PollView ? (PollView) slot.getChildAt(0) : null;
        if (v == null) {
            MediaBinder.unbind(slot);
            slot.removeAllViews();
            slot.setTag(null);
            v = new PollView(slot.getContext());
            slot.addView(v, new FrameLayout.LayoutParams(-2, -2));
        }
        v.set(m, p, mine, act);
    }

    private void set(Message m, Poll p, boolean mine, ChatActivity act) {
        boolean same = m.getId() != null && m.getId().equals(id) && rows.size() == p.options.size();
        if (!same) { draft.clear(); results = false; }
        id = m.getId();
        boolean real = id != null && !id.startsWith("temp_");
        Poll.Result known = real ? Polls.get(id) : null;
        Poll.Result r = known != null ? known : Poll.Result.empty(p.options.size());
        if (real) Polls.request(id, p.options.size());

        Context c = getContext();
        int ink = mine ? 0xFFFFFFFF : c.getColor(R.color.lu_text_primary);
        int soft = mine ? 0xD9FFFFFF : c.getColor(R.color.lu_text_secondary);
        int mark = mine ? 0xFFFFFFFF : LuTheme.accent(c);
        int onMark = mine ? LuTheme.accent(c) : 0xFFFFFFFF;

        question.setText(p.question);
        question.setTextColor(ink);
        kind.setText(r.closed ? L.t("Опитування завершено")
                : (p.anonymous ? L.t("Анонімне опитування") : L.t("Відкрите опитування")) + (p.multi ? " · " + L.t("кілька відповідей") : ""));
        kind.setTextColor(soft);

        boolean show = r.voted() || r.closed;
        boolean animate = same && isLaidOut() && Motion.NORMAL > 0;
        if (show) draft.clear();
        while (rows.size() > p.options.size()) { rows.remove(rows.size() - 1); box.removeViewAt(box.getChildCount() - 1); }
        while (rows.size() < p.options.size()) { Row x = new Row(c); rows.add(x); box.addView(x, new LayoutParams(-1, -2)); }
        int[] pct = r.percents(p.multi);
        OnLongClickListener menu = v -> bubbleLongClick();
        for (int i = 0; i < rows.size(); i++) {
            final int k = i;
            Row row = rows.get(i);
            row.set(p.options.get(i), pct[i], r.mine.contains(i), draft.contains(i), show, p.multi, animate, ink, mark, onMark);
            row.setOnLongClickListener(menu);
            row.setOnClickListener(!real || act == null ? null : v -> {
                if (r.closed || show) { act.showPollVotes(p, r); return; }
                if (p.multi) {
                    if (!draft.remove(k)) draft.add(k);
                    set(m, p, mine, act);
                    return;
                }
                act.votePoll(id, p, Collections.singleton(k));
            });
            row.setClickable(real && act != null);
            row.setContentDescription(p.options.get(i) + (show ? ", " + pct[i] + "%" : "") + (r.mine.contains(i) || draft.contains(i) ? ", " + L.t("Вибрано") : ""));
        }
        results = show;

        send.setVisibility(p.multi && !show ? VISIBLE : GONE);
        send.setAlpha(draft.isEmpty() ? 0.5f : 1f);
        send.setTextColor(onMark);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(14));
        g.setColor(mark);
        send.setBackground(g);
        send.setOnClickListener(draft.isEmpty() || !real || act == null ? null : v -> act.votePoll(id, p, new TreeSet<>(draft)));
        send.setOnLongClickListener(menu);

        foot.setTextColor(soft);
        foot.setText(real && known == null ? "\u00A0" /* ще не знаємо */ : r.voters > 0 ? L.t("Проголосували:") + " " + r.voters : L.t("Голосів ще немає"));
    }

    /** Рядки займають майже всю бульбашку — довге натискання на них відкриває меню повідомлення. */
    private boolean bubbleLongClick() {
        View v = this;
        while (v.getParent() instanceof View) {
            v = (View) v.getParent();
            if (v.getId() == R.id.msgBubble) return v.performLongClick();
        }
        return false;
    }

    private final class Row extends LinearLayout {
        private final TextView pct, text;
        private final ImageView check;
        private final Bar bar;

        Row(Context c) {
            super(c);
            setPadding(0, dp(7), 0, dp(5));
            setMinimumHeight(dp(44));
            FrameLayout left = new FrameLayout(c);
            check = new ImageView(c);
            check.setPadding(dp(4), dp(4), dp(4), dp(4));
            left.addView(check, new FrameLayout.LayoutParams(dp(22), dp(22)));
            pct = new TextView(c);
            pct.setTextSize(13.5f);
            pct.setTypeface(LuFont.bold());
            pct.setSingleLine(true);
            left.addView(pct, new FrameLayout.LayoutParams(-2, dp(22)));
            pct.setGravity(Gravity.CENTER_VERTICAL);
            addView(left, new LayoutParams(dp(42), -2));
            LinearLayout col = new LinearLayout(c);
            col.setOrientation(VERTICAL);
            text = new TextView(c);
            text.setTextSize(15f);
            text.setMinHeight(dp(22));
            text.setGravity(Gravity.CENTER_VERTICAL);
            col.addView(text, new LayoutParams(-1, -2));
            bar = new Bar(c);
            LayoutParams bl = new LayoutParams(-1, dp(5));
            bl.topMargin = dp(5);
            col.addView(bar, bl);
            addView(col, new LayoutParams(0, -2, 1f));
        }

        void set(String option, int percent, boolean chosen, boolean drafted, boolean show, boolean multi, boolean animate, int ink, int mark, int onMark) {
            text.setText(chosen ? option + "  ✓" : option);
            text.setTextColor(ink);
            text.setTypeface(chosen ? LuFont.semibold() : LuFont.regular());
            pct.setText(percent + "%");
            pct.setTextColor(ink);
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(multi ? dp(7) : dp(11));
            if (drafted) g.setColor(mark); else g.setStroke(dp(1.6f), (mark & 0x00FFFFFF) | 0x99000000);
            check.setBackground(g);
            check.setImageResource(drafted ? R.drawable.lu_ic_check : 0);
            check.setColorFilter(onMark);
            bar.set(show ? percent / 100f : 0f, show, chosen, mark, animate);
            float to = show ? 1f : 0f;
            pct.animate().cancel();
            check.animate().cancel();
            if (animate && results != show) {
                pct.animate().alpha(to).setDuration(Motion.NORMAL).start();
                check.animate().alpha(1f - to).scaleX(1f - to * 0.5f).scaleY(1f - to * 0.5f).setDuration(Motion.NORMAL).start();
            } else {
                pct.setAlpha(to);
                check.setAlpha(1f - to);
                check.setScaleX(1f - to * 0.5f);
                check.setScaleY(1f - to * 0.5f);
            }
        }
    }

    /** Смужка результату; мій варіант — яскравий, інші — приглушені. */
    private static final class Bar extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float value;
        private boolean show, chosen;
        private int color;
        private ValueAnimator anim;

        Bar(Context c) { super(c); }

        void set(float to, boolean show, boolean chosen, int color, boolean animate) {
            this.show = show;
            this.chosen = chosen;
            this.color = color;
            if (anim != null) anim.cancel();
            if (animate && Math.abs(to - value) > 0.001f) {
                anim = ValueAnimator.ofFloat(value, to);
                anim.setDuration(420);
                anim.setInterpolator(Motion.DECEL);
                anim.addUpdateListener(x -> { value = (float) x.getAnimatedValue(); invalidate(); });
                anim.start();
            } else value = to;
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            if (!show) return;
            float h = getHeight(), w = getWidth();
            paint.setColor((color & 0x00FFFFFF) | 0x26000000);
            c.drawRoundRect(0, 0, w, h, h / 2, h / 2, paint);
            paint.setColor(chosen ? color : (color & 0x00FFFFFF) | 0x8C000000);
            c.drawRoundRect(0, 0, Math.max(h, w * value), h, h / 2, h / 2, paint);
        }
    }
}
