package com.linkup.linkupmobile.ui.chat;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.ui.custom.FlowRow;
import com.linkup.linkupmobile.ui.custom.LuVector;
import com.linkup.linkupmobile.utils.LuTheme;

import java.util.List;

/** Чипи реакцій під бульбашкою (як на десктопі): векторна емодзі LinkUp + кількість; моя — в акценті. */
public final class ReactionChips {

    public interface Host {
        void onReactionClick(Message m, String emoji, View from);
    }

    private ReactionChips() { }

    /** popEmoji — щойно поставлена реакція: її чип "вистрибує". */
    public static void bind(FlowRow row, Message m, boolean mine, String popEmoji, Host host) {
        if (row == null) return;
        List<Message.Reaction> rs = m.getReactions();
        row.setAlignEnd(mine);
        if (rs.isEmpty()) {
            row.removeAllViews();
            row.setVisibility(View.GONE);
            return;
        }
        row.setVisibility(View.VISIBLE);
        Context c = row.getContext();
        float d = c.getResources().getDisplayMetrics().density;
        // перевикористовуємо наявні чипи, щоб не блимало
        while (row.getChildCount() > rs.size()) row.removeViewAt(row.getChildCount() - 1);
        for (int i = 0; i < rs.size(); i++) {
            Message.Reaction r = rs.get(i);
            LinearLayout chip;
            if (i < row.getChildCount()) chip = (LinearLayout) row.getChildAt(i);
            else {
                chip = make(c, d);
                row.addView(chip);
            }
            fill(chip, r, d);
            chip.setOnClickListener(v -> { if (host != null) host.onReactionClick(m, r.emoji, v); });
            chip.setOnLongClickListener(v -> {
                if (r.who.isEmpty()) return false;
                String text = String.join(", ", r.who);
                if (r.count > r.who.size()) text += " +" + (r.count - r.who.size());
                Toast.makeText(c, text, Toast.LENGTH_SHORT).show();
                return true;
            });
            if (r.emoji.equals(popEmoji)) pop(chip);
        }
    }

    private static LinearLayout make(Context c, float d) {
        LinearLayout chip = new LinearLayout(c);
        chip.setOrientation(LinearLayout.HORIZONTAL);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setPadding(Math.round(7 * d), 0, Math.round(9 * d), 0);
        chip.setMinimumHeight(Math.round(26 * d));
        ImageView iv = new ImageView(c);
        iv.setId(R.id.lu_reaction_icon);
        chip.addView(iv, new LinearLayout.LayoutParams(Math.round(17 * d), Math.round(17 * d)));
        TextView tv = new TextView(c);
        tv.setId(R.id.lu_reaction_count);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMarginStart(Math.round(4 * d));
        chip.addView(tv, lp);
        return chip;
    }

    private static void fill(LinearLayout chip, Message.Reaction r, float d) {
        Context c = chip.getContext();
        int accent = LuTheme.accent(c);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(13 * d);
        if (r.mine) {
            bg.setColor((accent & 0x00FFFFFF) | 0x2E000000);
            bg.setStroke(Math.round(1.2f * d), (accent & 0x00FFFFFF) | 0xB3000000);
        } else {
            bg.setColor(c.getColor(R.color.lu_g_e6));
            bg.setStroke(Math.max(1, Math.round(0.8f * d)), c.getColor(R.color.lu_e_ff));
        }
        chip.setBackground(bg);
        ImageView iv = chip.findViewById(R.id.lu_reaction_icon);
        Drawable e = LuVector.emoji(c, r.emoji);
        iv.setImageDrawable(e);
        TextView tv = chip.findViewById(R.id.lu_reaction_count);
        tv.setText(String.valueOf(r.count));
        tv.setTextColor(r.mine ? accent : c.getColor(R.color.lu_text_secondary));
    }

    /** Чип "вистрибує" з пружиною. */
    public static void pop(View chip) {
        chip.animate().cancel();
        chip.setScaleX(0.4f);
        chip.setScaleY(0.4f);
        chip.setAlpha(0f);
        chip.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW)
                .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start();
    }
}
