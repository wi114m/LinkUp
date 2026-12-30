package com.linkup.linkupmobile.ui.chat;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import androidx.constraintlayout.widget.ConstraintLayout;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.Motion;

import java.util.ArrayList;
import java.util.List;

/**
 * Тимчасовий рядок у шапці чату (пошук, вибір повідомлень): з'являється на місці «назад · аватар · ім'я · кнопки»,
 * а ті плавно ховаються. Фон шапки лишається той самий.
 */
final class HeaderBar {

    private HeaderBar() { }

    /** Порожній рядок, вирівняний по висоті з аватаром шапки (спершу схований). */
    static LinearLayout create(ConstraintLayout header, int anchorId) {
        Context c = header.getContext();
        LinearLayout bar = new LinearLayout(c);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setVisibility(View.GONE);
        ConstraintLayout.LayoutParams lp = new ConstraintLayout.LayoutParams(0, ConstraintLayout.LayoutParams.WRAP_CONTENT);
        lp.startToStart = ConstraintLayout.LayoutParams.PARENT_ID;
        lp.endToEnd = ConstraintLayout.LayoutParams.PARENT_ID;
        lp.topToTop = anchorId;
        lp.bottomToBottom = anchorId;
        header.addView(bar, lp);
        return bar;
    }

    /** Кругла кнопка-іконка (як «назад» у шапці). */
    static ImageView icon(Context c, int res, float rotation, String desc, View.OnClickListener click) {
        float d = c.getResources().getDisplayMetrics().density;
        ImageView iv = new ImageView(c);
        iv.setImageResource(res);
        iv.setRotation(rotation);
        iv.setColorFilter(c.getColor(R.color.lu_text_primary));
        int p = Math.round(10 * d);
        iv.setPadding(p, p, p, p);
        iv.setBackgroundResource(R.drawable.lu_btn_round_icon);
        iv.setContentDescription(desc);
        iv.setOnClickListener(click);
        iv.setLayoutParams(new LinearLayout.LayoutParams(Math.round(42 * d), Math.round(42 * d)));
        return iv;
    }

    /** Показати рядок замість звичайної шапки (або повернути шапку). */
    static void swap(ConstraintLayout header, View bar, boolean show) {
        int[] ids = {R.id.btnBack, R.id.avatarWrapper, R.id.chatHeaderTitleBlock, R.id.chatCallButtons};
        float d = header.getResources().getDisplayMetrics().density;
        @SuppressWarnings("unchecked")
        List<View> hidden = bar.getTag() instanceof List ? (List<View>) bar.getTag() : new ArrayList<>();
        bar.setTag(hidden);
        if (show) {
            for (int id : ids) {
                View v = header.findViewById(id);
                if (v == null || v.getVisibility() != View.VISIBLE || hidden.contains(v)) continue; // схованих і так не видно
                hidden.add(v);
                v.animate().cancel();
                v.animate().alpha(0f).translationY(-6 * d).setDuration(Motion.FAST)
                        .withEndAction(() -> { if (hidden.contains(v)) v.setVisibility(View.INVISIBLE); }).start();
            }
        } else {
            for (View v : hidden) {
                v.animate().cancel();
                v.setVisibility(View.VISIBLE);
                v.animate().alpha(1f).translationY(0f).setDuration(Motion.NORMAL).setInterpolator(Motion.DECEL).start();
            }
            hidden.clear();
        }
        bar.animate().cancel();
        if (show) {
            bar.setVisibility(View.VISIBLE);
            bar.setAlpha(0f);
            bar.setTranslationY(8 * d);
            bar.animate().alpha(1f).translationY(0f).setDuration(Motion.NORMAL).setInterpolator(Motion.DECEL).start();
        } else {
            bar.animate().alpha(0f).translationY(8 * d).setDuration(Motion.FAST)
                    .withEndAction(() -> bar.setVisibility(View.GONE)).start();
        }
    }
}
