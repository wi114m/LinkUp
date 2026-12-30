package com.linkup.linkupmobile.ui.chat;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;

import java.util.List;

/**
 * Роздільник «Непрочитані повідомлення» над першим непрочитаним (як у Telegram).
 * Тримається за id повідомлення, тож переживає оновлення списку; лишається, поки чат відкритий.
 */
final class UnreadDivider extends RecyclerView.ItemDecoration {

    private final List<Message> list;
    private final String text;
    private final Paint pill = new Paint(Paint.ANTI_ALIAS_FLAG), label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;
    private String messageId;

    UnreadDivider(Context c, List<Message> list) {
        this.list = list;
        this.d = c.getResources().getDisplayMetrics().density;
        this.text = L.t("Непрочитані повідомлення");
        pill.setColor(c.getColor(R.color.lu_card));
        label.setColor(c.getColor(R.color.lu_text_secondary));
        label.setTextSize(12.5f * c.getResources().getDisplayMetrics().scaledDensity);
        label.setTypeface(LuFont.semibold());
        label.setTextAlign(Paint.Align.CENTER);
    }

    void setMessage(String id) { messageId = id; }

    String message() { return messageId; }

    private boolean isTarget(RecyclerView parent, View child) {
        if (messageId == null) return false;
        int pos = parent.getChildAdapterPosition(child);
        return pos >= 0 && pos < list.size() && messageId.equals(list.get(pos).getId());
    }

    @Override
    public void getItemOffsets(@NonNull Rect out, @NonNull View child, @NonNull RecyclerView parent, @NonNull RecyclerView.State s) {
        if (isTarget(parent, child)) out.top = Math.round(36 * d);
    }

    @Override
    public void onDraw(@NonNull Canvas c, @NonNull RecyclerView parent, @NonNull RecyclerView.State s) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (!isTarget(parent, child)) continue;
            float cy = child.getTop() + child.getTranslationY() - 18 * d;
            float w = label.measureText(text) + 28 * d, h = 24 * d, cx = parent.getWidth() / 2f;
            c.drawRoundRect(new RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2), h / 2, h / 2, pill);
            Paint.FontMetrics fm = label.getFontMetrics();
            c.drawText(text, cx, cy - (fm.ascent + fm.descent) / 2, label);
        }
    }
}
