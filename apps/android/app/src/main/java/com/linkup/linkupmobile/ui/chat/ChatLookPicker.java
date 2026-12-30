package com.linkup.linkupmobile.ui.chat;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.linkup.linkupmobile.utils.ChatLook;
import com.linkup.linkupmobile.utils.DesignConcept;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.Motion;

import java.util.ArrayList;
import java.util.List;

/** «Оформлення чатів» (Налаштування → Оформлення): тло й колір своїх бульбашок для всіх чатів. */
public final class ChatLookPicker {

    private ChatLookPicker() { }

    private static int dp(Activity a, float v) { return Math.round(v * a.getResources().getDisplayMetrics().density); }

    public static void show(Activity a, Runnable applied) {
        final String chat = null;
        final String[] back = {ChatLook.back(a, chat)};
        final int[] bubble = {ChatLook.bubble(a, chat)};
        DesignConcept.Pal p = DesignConcept.pal(a);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(a, 20), dp(a, 6), dp(a, 20), 0);
        // живий попередній перегляд: тло й дві бульбашки
        FrameLayout prev = new FrameLayout(a);
        GradientDrawable pbg = new GradientDrawable();
        pbg.setCornerRadius(dp(a, 16));
        LinearLayout bubbles = new LinearLayout(a);
        bubbles.setOrientation(LinearLayout.VERTICAL);
        bubbles.setPadding(dp(a, 12), dp(a, 12), dp(a, 12), dp(a, 12));
        TextView in = new TextView(a), out = new TextView(a);
        in.setText(L.t("Привіт! Як справи?"));
        out.setText(L.t("Усе чудово 🙂"));
        for (TextView t : new TextView[]{in, out}) { t.setTextSize(14); t.setPadding(dp(a, 12), dp(a, 7), dp(a, 12), dp(a, 7)); }
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(-2, -2), ol = new LinearLayout.LayoutParams(-2, -2);
        ol.gravity = Gravity.END; ol.topMargin = dp(a, 6);
        bubbles.addView(in, il);
        bubbles.addView(out, ol);
        prev.addView(bubbles, new FrameLayout.LayoutParams(-1, -2));
        box.addView(prev, new LinearLayout.LayoutParams(-1, -2));
        Runnable paint = () -> {
            Drawable d = ChatLook.backDrawable(a, back[0]);
            if (d instanceof GradientDrawable) ((GradientDrawable) d).setCornerRadius(dp(a, 16));
            else { pbg.setColor(p.bg); pbg.setStroke(dp(a, 1), p.line); d = pbg; }
            prev.setBackground(d);
            GradientDrawable ib = new GradientDrawable();
            ib.setColor(p.bubbleIn); ib.setCornerRadius(dp(a, 16)); in.setBackground(ib); in.setTextColor(p.ink);
            GradientDrawable ob = new GradientDrawable();
            ob.setColor(bubble[0] != 0 ? bubble[0] : p.accent); ob.setCornerRadius(dp(a, 16)); out.setBackground(ob); out.setTextColor(Color.WHITE);
        };
        List<View> backDots = new ArrayList<>(), bubbleDots = new ArrayList<>();
        Runnable mark = () -> {
            for (View v : backDots) v.setSelected(v.getTag().equals(back[0]));
            for (View v : bubbleDots) v.setSelected((int) v.getTag() == bubble[0]);
            for (View v : backDots) v.animate().scaleX(v.isSelected() ? 1.12f : 1f).scaleY(v.isSelected() ? 1.12f : 1f).setDuration(Motion.FAST).start();
            for (View v : bubbleDots) v.animate().scaleX(v.isSelected() ? 1.12f : 1f).scaleY(v.isSelected() ? 1.12f : 1f).setDuration(Motion.FAST).start();
            for (View v : backDots) v.getForeground().setAlpha(v.isSelected() ? 255 : 0);
            for (View v : bubbleDots) v.getForeground().setAlpha(v.isSelected() ? 255 : 0);
        };
        TextView h1 = new TextView(a);
        h1.setText(L.t("Тло"));
        h1.setTextColor(p.ink2); h1.setTextSize(13); h1.setPadding(0, dp(a, 14), 0, dp(a, 6));
        box.addView(h1);
        LinearLayout r1 = new LinearLayout(a);
        for (String key : ChatLook.BACKS) {
            View dot = new View(a);
            Drawable d = ChatLook.backDrawable(a, key);
            GradientDrawable g = d instanceof GradientDrawable ? (GradientDrawable) d : new GradientDrawable();
            if (!(d instanceof GradientDrawable)) { g.setColor(p.bg); g.setStroke(dp(a, 1), p.line); }
            g.setShape(GradientDrawable.OVAL);
            dot.setBackground(g);
            dot.setForeground(ring(a, p.accent));
            dot.setTag(key);
            dot.setContentDescription(ChatLook.backLabel(key));
            dot.setOnClickListener(v -> { back[0] = key; v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); paint.run(); mark.run(); });
            backDots.add(dot);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(a, 34), dp(a, 34));
            lp.setMarginEnd(dp(a, 8));
            r1.addView(dot, lp);
        }
        box.addView(scrollRow(a, r1));
        TextView h2 = new TextView(a);
        h2.setText(L.t("Мої бульбашки"));
        h2.setTextColor(p.ink2); h2.setTextSize(13); h2.setPadding(0, dp(a, 14), 0, dp(a, 6));
        box.addView(h2);
        LinearLayout r2 = new LinearLayout(a);
        for (int col : ChatLook.BUBBLES) {
            View dot = new View(a);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(col != 0 ? col : p.accent);
            dot.setBackground(g);
            dot.setForeground(ring(a, p.ink));
            dot.setTag(col);
            dot.setOnClickListener(v -> { bubble[0] = col; v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP); paint.run(); mark.run(); });
            bubbleDots.add(dot);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(a, 30), dp(a, 30));
            lp.setMarginEnd(dp(a, 9));
            r2.addView(dot, lp);
        }
        box.addView(scrollRow(a, r2));
        TextView note = new TextView(a);
        note.setText(L.t("Для всіх чатів. Бачите лише ви, на цьому телефоні."));
        note.setTextColor(p.hint); note.setTextSize(12); note.setPadding(0, dp(a, 12), 0, 0);
        box.addView(note);
        paint.run();
        box.post(mark);
        new MaterialAlertDialogBuilder(a)
                .setTitle(L.t("Оформлення чатів"))
                .setView(box)
                .setPositiveButton(L.t("Застосувати"), (d, w) -> {
                    ChatLook.set(a, chat, back[0], bubble[0]);
                    if (applied != null) applied.run();
                })
                .setNegativeButton(L.t("Скасувати"), null)
                .show();
    }

    private static View scrollRow(Activity a, LinearLayout row) {
        row.setPadding(dp(a, 3), dp(a, 3), dp(a, 3), dp(a, 3));
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipToPadding(false);
        // вибраний кружечок трохи більший за решту — не зрізати його краї
        hs.setClipChildren(false);
        row.setClipToPadding(false);
        row.setClipChildren(false);
        hs.addView(row);
        return hs;
    }

    /** Кільце вибраного кружечка. */
    private static Drawable ring(Activity a, int color) {
        GradientDrawable r = new GradientDrawable();
        r.setShape(GradientDrawable.OVAL);
        r.setStroke(dp(a, 2.5f), color);
        r.setAlpha(0);
        return r;
    }

}
