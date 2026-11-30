package com.linkup.linkupmobile.ui.chat;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.ui.custom.LuVector;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Perf;

import java.util.ArrayList;
import java.util.List;

/**
 * Контекстне меню повідомлення (як у Telegram і на десктопі): бульбашка "піднімається" над розмитим чатом,
 * над нею — панель реакцій (7 + розгортання до повного набору), під нею — картка дій.
 * Усе малюється на окремому шарі поверх вікна; позиції підбираються так, щоб усе вмістилось на екрані.
 */
public final class MessageMenu {

    public static final class Item {
        final int icon;
        final String title;
        final boolean danger;
        final Runnable action;

        public Item(int icon, String title, boolean danger, Runnable action) {
            this.icon = icon;
            this.title = title;
            this.danger = danger;
            this.action = action;
        }
    }

    public interface Host {
        /** Реакцію обрано (меню вже закрилось). */
        void onReact(String emoji);
        /** Розмиття фону чату. */
        void onBlur(boolean on);
        /** Меню закрилось (оригінальний рядок можна показати). */
        void onClosed();
    }

    private static final Interpolator SPRING = com.linkup.linkupmobile.utils.Motion.POP;
    private static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final int BAR_COUNT = 7;

    private final Activity a;
    private final Host host;
    private final float d;
    private FrameLayout root;
    private View dim, clone, bar, menu;
    private float cloneY0, dy;
    private boolean closing;

    private MessageMenu(Activity a, Host host) {
        this.a = a;
        this.host = host;
        this.d = a.getResources().getDisplayMetrics().density;
    }

    /**
     * @param row     увесь рядок повідомлення (з нього робиться знімок)
     * @param bubble  бульбашка (для розташування)
     * @param mine    своє повідомлення — меню праворуч
     * @param myReaction поточна моя реакція (підсвічується) або null
     * @param canReact чи показувати панель реакцій
     */
    public static MessageMenu show(Activity a, View row, View bubble, boolean mine, String myReaction, boolean canReact,
                                   List<Item> items, Host host) {
        MessageMenu m = new MessageMenu(a, host);
        m.build(row, bubble, mine, myReaction, canReact, items);
        return m;
    }

    private int dp(float v) { return Math.round(v * d); }

    private void build(View row, View bubble, boolean mine, String myReaction, boolean canReact, List<Item> items) {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        root = new FrameLayout(a);
        root.setClickable(true);
        root.setOnClickListener(v -> close(null));
        decor.addView(root, new FrameLayout.LayoutParams(-1, -1));

        dim = new View(a);
        dim.setBackgroundColor(Color.BLACK);
        dim.setAlpha(0f);
        root.addView(dim, new FrameLayout.LayoutParams(-1, -1));
        // розмиття — одне й статичне (host.onBlur): раніше тут ще анімувалось розмиття всього вікна кожен кадр → лаги

        // Знімок рядка — він і "піднімається"
        Bitmap bmp = Bitmap.createBitmap(Math.max(1, row.getWidth()), Math.max(1, row.getHeight()), Bitmap.Config.ARGB_8888);
        row.draw(new Canvas(bmp));
        ImageView cl = new ImageView(a);
        cl.setImageBitmap(bmp);
        clone = cl;
        int[] rl = new int[2];
        row.getLocationInWindow(rl);
        root.addView(clone, new FrameLayout.LayoutParams(row.getWidth(), row.getHeight()));
        clone.setX(rl[0]);
        clone.setY(rl[1]);
        cloneY0 = rl[1];

        int[] bl = new int[2];
        bubble.getLocationInWindow(bl);
        float bLeft = bl[0], bTop = bl[1], bRight = bl[0] + bubble.getWidth(), bBottom = bl[1] + bubble.getHeight();
        clone.setPivotX(mine ? bRight - rl[0] : bLeft - rl[0]);
        clone.setPivotY(bTop - rl[1] + bubble.getHeight() / 2f);

        bar = canReact ? buildBar(myReaction) : null;
        menu = buildMenu(items);

        int W = decor.getWidth(), H = decor.getHeight();
        androidx.core.graphics.Insets ins = androidx.core.graphics.Insets.NONE;
        androidx.core.view.WindowInsetsCompat wi = androidx.core.view.ViewCompat.getRootWindowInsets(decor);
        ins = com.linkup.linkupmobile.utils.SafeArea.of(wi);
        float topLimit = ins.top + dp(10), bottomLimit = H - ins.bottom - dp(10);

        int menuW = dp(236);
        menu.measure(View.MeasureSpec.makeMeasureSpec(menuW, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED);
        int menuH = menu.getMeasuredHeight();
        int barW = 0, barH = 0;
        if (bar != null) {
            bar.measure(View.MeasureSpec.makeMeasureSpec(W - dp(24), View.MeasureSpec.AT_MOST), View.MeasureSpec.UNSPECIFIED);
            barW = bar.getMeasuredWidth();
            barH = bar.getMeasuredHeight();
        }
        float gap = dp(8);

        // Зсув бульбашки, щоб панель (зверху) і меню (знизу) вмістились
        float top = bTop - (bar != null ? barH + gap : 0);
        dy = 0;
        if (top < topLimit) dy = topLimit - top;
        float bottom = bBottom + dy + gap + menuH;
        if (bottom > bottomLimit) dy -= (bottom - bottomLimit);
        // дуже висока бульбашка: панель хоча б не вилазить за верх
        if (bTop + dy - (bar != null ? barH + gap : 0) < topLimit && bar != null) dy = topLimit + barH + gap - bTop;
        float lift = -dp(4);

        float side = mine ? bRight : bLeft;
        if (bar != null) {
            root.addView(bar, new FrameLayout.LayoutParams(barW, barH));
            float x = mine ? side - barW : side;
            x = Math.max(dp(12), Math.min(x, W - barW - dp(12)));
            bar.setX(x);
            bar.setY(bTop + dy + lift - gap - barH);
            bar.setPivotX(mine ? barW - dp(24) : dp(24));
            bar.setPivotY(barH);
        }
        root.addView(menu, new FrameLayout.LayoutParams(menuW, menuH));
        float mx = mine ? side - menuW : side;
        mx = Math.max(dp(12), Math.min(mx, W - menuW - dp(12)));
        float my = Math.min(bBottom + dy + lift + gap, bottomLimit - menuH);
        menu.setX(mx);
        menu.setY(my);
        menu.setPivotX(mine ? menuW - dp(20) : dp(20));
        menu.setPivotY(0);

        open(lift);
    }

    // ═════════════ Панель реакцій ═════════════

    private View buildBar(String mine) {
        List<String> all = LuVector.reactions(a);
        LinearLayout pill = new LinearLayout(a);
        pill.setOrientation(LinearLayout.VERTICAL);
        pill.setBackground(glass(dp(26)));
        pill.setElevation(dp(10));
        pill.setPadding(dp(6), dp(5), dp(6), dp(5));
        pill.setClickable(true);

        LinearLayout quick = new LinearLayout(a);
        quick.setGravity(Gravity.CENTER_VERTICAL);
        pill.addView(quick);
        for (int i = 0; i < Math.min(BAR_COUNT, all.size()); i++) quick.addView(cell(all.get(i), all.get(i).equals(mine), dp(42)));

        ImageView expand = new ImageView(a);
        expand.setImageResource(R.drawable.lu_ic_arrow_down);
        expand.setColorFilter(a.getColor(R.color.lu_text_secondary));
        expand.setPadding(dp(7), dp(7), dp(7), dp(7));
        GradientDrawable eb = new GradientDrawable();
        eb.setShape(GradientDrawable.OVAL);
        eb.setColor(a.getColor(R.color.lu_k_14));
        expand.setBackground(eb);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(dp(32), dp(32));
        elp.setMarginStart(dp(2));
        elp.setMarginEnd(dp(2));
        quick.addView(expand, elp);

        GridLayout full = new GridLayout(a);
        full.setColumnCount(Math.min(BAR_COUNT + 1, all.size()));
        full.setVisibility(View.GONE);
        for (String e : all) full.addView(cell(e, e.equals(mine), dp(40)));
        pill.addView(full);

        expand.setOnClickListener(v -> {
            // панель розгортається до повного набору (росте вгору, бо прив'язана знизу до бульбашки)
            float bottomY = pill.getY() + pill.getHeight();
            quick.setVisibility(View.GONE);
            full.setVisibility(View.VISIBLE);
            pill.measure(View.MeasureSpec.makeMeasureSpec(((View) pill.getParent()).getWidth() - dp(24), View.MeasureSpec.AT_MOST),
                    View.MeasureSpec.UNSPECIFIED);
            int nw = pill.getMeasuredWidth(), nh = pill.getMeasuredHeight();
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) pill.getLayoutParams();
            float oldX = pill.getX(), oldW = pill.getWidth();
            lp.width = nw;
            lp.height = nh;
            pill.setLayoutParams(lp);
            float nx = bar.getPivotX() > oldW / 2f ? oldX + oldW - nw : oldX;
            int W = root.getWidth();
            nx = Math.max(dp(12), Math.min(nx, W - nw - dp(12)));
            pill.setX(nx);
            pill.setY(Math.max(dp(30), bottomY - nh));
            for (int i = 0; i < full.getChildCount(); i++) appear(full.getChildAt(i), i * 14L);
        });
        return pill;
    }

    private View cell(String emoji, boolean selected, int size) {
        FrameLayout c = new FrameLayout(a);
        ImageView iv = new ImageView(a);
        iv.setImageDrawable(LuVector.emoji(a, emoji));
        int pad = Math.round(size * 0.14f);
        c.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        iv.setPadding(pad, pad, pad, pad);
        if (selected) {
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor((LuTheme.accent(a) & 0x00FFFFFF) | 0x33000000);
            c.setBackground(g);
        }
        ViewGroup.LayoutParams lp = new ViewGroup.MarginLayoutParams(size, size);
        c.setLayoutParams(lp);
        c.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
                iv.animate().scaleX(1.3f).scaleY(1.3f).translationY(-dp(5)).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).setInterpolator(SPRING).start();
            } else if (e.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL || e.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
                if (e.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL)
                    iv.animate().scaleX(1f).scaleY(1f).translationY(0f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).start();
            }
            return false;
        });
        c.setOnClickListener(v -> {
            iv.animate().scaleX(1.55f).scaleY(1.55f).translationY(-dp(8)).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).setInterpolator(SPRING)
                    .withEndAction(() -> close(() -> host.onReact(emoji))).start();
        });
        return c;
    }

    // ═════════════ Картка дій ═════════════

    private View buildMenu(List<Item> items) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(glass(dp(18)));
        box.setElevation(dp(12));
        box.setPadding(0, dp(6), 0, dp(6));
        box.setClickable(true);
        int text = a.getColor(R.color.lu_text_primary), red = 0xFFFF5F57;
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            if (i > 0 && it.danger && !items.get(i - 1).danger) {
                View div = new View(a);
                div.setBackgroundColor(a.getColor(R.color.lu_divider));
                LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.7f)));
                dl.setMargins(dp(14), dp(4), dp(14), dp(4));
                box.addView(div, dl);
            }
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(16), 0, dp(16), 0);
            TypedValue tv = new TypedValue();
            a.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
            row.setBackgroundResource(tv.resourceId);
            ImageView ic = new ImageView(a);
            ic.setImageResource(it.icon);
            ic.setColorFilter(it.danger ? red : text);
            row.addView(ic, new LinearLayout.LayoutParams(dp(20), dp(20)));
            TextView t = new TextView(a);
            t.setText(it.title);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            t.setTextColor(it.danger ? red : text);
            t.setTypeface(com.linkup.linkupmobile.utils.LuFont.semibold());
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
            tl.setMarginStart(dp(14));
            row.addView(t, tl);
            row.setOnClickListener(v -> close(it.action));
            box.addView(row, new LinearLayout.LayoutParams(-1, dp(46)));
        }
        return box;
    }

    private GradientDrawable glass(int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(radius);
        g.setColor(a.getColor(R.color.lu_g_fa));
        g.setStroke(Math.max(1, dp(0.8f)), a.getColor(R.color.lu_e_ff));
        return g; // непрозора панель — без «плям» з-під неї
    }

    // ═════════════ Анімації ═════════════

    private void open(float lift) {
        host.onBlur(true);
        dim.animate().alpha(com.linkup.linkupmobile.utils.LuTheme.isDark(a) ? 0.4f : 0.18f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        clone.animate().y(cloneY0 + dy + lift).scaleX(1.03f).scaleY(1.03f)
                .setDuration(Perf.isLowEnd(a) ? 240 : 320).setInterpolator(SPRING).start();
        if (bar != null) {
            // позиція панелі задана через setY (= translationY), тож анімуємо саме y, а не translationY → 0
            float barY = bar.getY();
            bar.setAlpha(0f);
            bar.setScaleX(0.5f);
            bar.setScaleY(0.5f);
            bar.setY(barY + dp(10));
            bar.animate().alpha(1f).scaleX(1f).scaleY(1f).y(barY).setStartDelay(40)
                    .setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SPRING).start();
            ViewGroup quick = (ViewGroup) ((ViewGroup) bar).getChildAt(0);
            for (int i = 0; i < quick.getChildCount(); i++) appear(quick.getChildAt(i), 70 + i * 28L);
        }
        menu.setAlpha(0f);
        menu.setScaleX(0.6f);
        menu.setScaleY(0.6f);
        menu.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(30).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(SPRING).start();
        ViewGroup items = (ViewGroup) menu;
        for (int i = 0; i < items.getChildCount(); i++) {
            View c = items.getChildAt(i);
            c.setAlpha(0f);
            c.setTranslationY(-dp(6));
            c.animate().alpha(1f).translationY(0f).setStartDelay(80 + i * 26L).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(EASE).start();
        }
    }

    private void appear(View v, long delay) {
        v.setAlpha(0f);
        v.setScaleX(0.3f);
        v.setScaleY(0.3f);
        v.setTranslationY(dp(10));
        v.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setStartDelay(delay)
                .setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SPRING).start();
    }

    /** Закриває меню; after — дія після закриття (або null). */
    public void close(Runnable after) {
        if (closing) return;
        closing = true;
        host.onBlur(false);
        dim.animate().alpha(0f).setStartDelay(0).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        if (bar != null) bar.animate().alpha(0f).scaleX(0.85f).scaleY(0.85f).setStartDelay(0).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).start();
        menu.animate().alpha(0f).scaleX(0.85f).scaleY(0.85f).setStartDelay(0).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).start();
        clone.animate().y(cloneY0).scaleX(1f).scaleY(1f).setStartDelay(0).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(EASE)
                .withEndAction(() -> {
                    ViewGroup parent = (ViewGroup) root.getParent();
                    if (parent != null) parent.removeView(root);
                    host.onClosed();
                    if (after != null) after.run();
                }).start();
    }

    public boolean isOpen() { return !closing && root != null && root.getParent() != null; }

    /** Порожній список пунктів для заповнення. */
    public static List<Item> list() { return new ArrayList<>(); }
}
