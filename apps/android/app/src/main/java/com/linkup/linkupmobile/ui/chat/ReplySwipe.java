package com.linkup.linkupmobile.ui.chat;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.UiSounds;

/**
 * Свайп повідомлення вліво — відповісти (як у Telegram): бульбашка тягнеться за пальцем із опором,
 * справа з'являється стрілка в колі, на порозі — легка вібрація; відпустили за порогом — режим відповіді.
 * Рядок нікуди не "відлітає": поріг недосяжний, повідомлення завжди повертається на місце.
 */
final class ReplySwipe extends ItemTouchHelper.Callback {

    interface Host {
        boolean canReply(int position);
        void reply(int position);
    }

    private final Host host;
    private final Drawable icon;
    private final Paint circle = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float max, d;
    private boolean armed;
    private int armedPos = RecyclerView.NO_POSITION;

    ReplySwipe(Context c, Host host) {
        this.host = host;
        d = c.getResources().getDisplayMetrics().density;
        max = 72 * d;
        int accent = LuTheme.accent(c);
        Drawable ic = ContextCompat.getDrawable(c, R.drawable.lu_ic_reply);
        icon = ic != null ? ic.mutate() : null;
        if (icon != null) icon.setTint(accent);
        circle.setColor(ColorUtils.setAlphaComponent(accent, 0x26));
    }

    @Override
    public int getMovementFlags(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder vh) {
        int pos = vh.getBindingAdapterPosition();
        return pos != RecyclerView.NO_POSITION && host.canReply(pos) ? makeMovementFlags(0, ItemTouchHelper.LEFT) : 0;
    }

    @Override
    public boolean onMove(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder a, @NonNull RecyclerView.ViewHolder b) { return false; }

    @Override
    public void onSwiped(@NonNull RecyclerView.ViewHolder vh, int direction) { }

    @Override
    public float getSwipeThreshold(@NonNull RecyclerView.ViewHolder vh) { return Float.MAX_VALUE; }

    @Override
    public float getSwipeEscapeVelocity(float defaultValue) { return Float.MAX_VALUE; }

    @Override
    public boolean isLongPressDragEnabled() { return false; }

    /** Рухаємо лише вміст (бульбашку з фото), а не роздільник дати. */
    private static View target(RecyclerView.ViewHolder vh) {
        View c = vh.itemView.findViewById(R.id.msgContainerLayout);
        return c != null ? c : vh.itemView;
    }

    @Override
    public void onChildDraw(@NonNull Canvas c, @NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder vh,
                            float dX, float dY, int actionState, boolean active) {
        if (actionState != ItemTouchHelper.ACTION_STATE_SWIPE) {
            super.onChildDraw(c, rv, vh, dX, dY, actionState, active);
            return;
        }
        // опір: що далі тягнеш, то повільніше рухається
        float raw = Math.max(0f, -dX);
        float x = max * (1f - (float) Math.exp(-raw / (max * 1.1f)));
        View t = target(vh);
        t.setTranslationX(-x);
        float p = Math.min(1f, x / (max * 0.8f));
        int pos = vh.getBindingAdapterPosition();

        if (active) {
            if (p >= 1f && !armed) {
                armed = true;
                armedPos = pos;
                UiSounds.feedback(rv, HapticFeedbackConstants.KEYBOARD_TAP);
            } else if (p < 0.85f && armed) {
                armed = false;
            }
        } else if (armed && armedPos == pos) {
            armed = false; // відпустили за порогом
            final int at = armedPos;
            armedPos = RecyclerView.NO_POSITION;
            rv.post(() -> host.reply(at));
        }

        if (p > 0.02f && icon != null) {
            float cx = vh.itemView.getRight() - Math.min(x, max) / 2f - 4 * d;
            float cy = t.getTop() + vh.itemView.getTop() + t.getHeight() / 2f;
            float r = 15 * d * (0.6f + 0.4f * p);
            int alpha = Math.round(255 * p);
            circle.setAlpha(Math.round(0x26 * p * (armed ? 1.6f : 1f)));
            c.drawCircle(cx, cy, r, circle);
            int s = Math.round(18 * d * (0.7f + 0.3f * p));
            icon.setBounds(Math.round(cx - s / 2f), Math.round(cy - s / 2f), Math.round(cx + s / 2f), Math.round(cy + s / 2f));
            icon.setAlpha(alpha);
            icon.draw(c);
        }
    }

    @Override
    public void clearView(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder vh) {
        target(vh).setTranslationX(0f);
        super.clearView(rv, vh);
    }
}
