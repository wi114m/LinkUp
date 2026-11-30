package com.linkup.linkupmobile.ui.main;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.HapticFeedbackConstants;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

/**
 * Свайпи рядків у списку чатів (як у Telegram): рядок тягнеться за пальцем, під ним — кольорова дія з іконкою.
 * Вправо — "Прочитано" (якщо є непрочитані) або "Закріпити/Відкріпити"; вліво — "В архів/З архіву".
 * На порозі — легка вібрація; відпустили за порогом — дія, рядок повертається на місце.
 */
final class ChatRowSwipe extends ItemTouchHelper.Callback {

    /** Що показати й зробити для рядка в напрямку (right = true — свайп вправо). null — дії немає. */
    interface Host {
        Action action(int position, boolean right);
        /** Рядок можна перетягувати (закріплений чат). */
        default boolean canDrag(int position) { return false; }
        /** Пересунути from → to; false — туди не можна. */
        default boolean move(int from, int to) { return false; }
        /** Відпустили після перетягування. */
        default void dragEnded() { }
    }

    private boolean dragging;

    static final class Action {
        final String label;
        final int icon, color;
        final Runnable run;

        Action(String label, int icon, int color, Runnable run) {
            this.label = label;
            this.icon = icon;
            this.color = color;
            this.run = run;
        }
    }

    private final Context c;
    private final Host host;
    private final float d;
    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private boolean armed;
    private int armedPos = RecyclerView.NO_POSITION;
    private boolean armedRight;

    ChatRowSwipe(Context c, Host host) {
        this.c = c;
        this.host = host;
        d = c.getResources().getDisplayMetrics().density;
        text.setColor(0xFFFFFFFF);
        text.setTextSize(12.5f * d);
        text.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
        text.setTextAlign(Paint.Align.CENTER);
    }

    @Override
    public int getMovementFlags(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder vh) {
        int pos = vh.getBindingAdapterPosition();
        if (pos == RecyclerView.NO_POSITION) return 0;
        int flags = 0;
        if (host.action(pos, true) != null) flags |= ItemTouchHelper.RIGHT;
        if (host.action(pos, false) != null) flags |= ItemTouchHelper.LEFT;
        int drag = host.canDrag(pos) ? ItemTouchHelper.UP | ItemTouchHelper.DOWN : 0;
        return makeMovementFlags(drag, flags);
    }

    @Override
    public boolean onMove(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder a, @NonNull RecyclerView.ViewHolder b) {
        int from = a.getBindingAdapterPosition(), to = b.getBindingAdapterPosition();
        if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION || !host.canDrag(to)) return false;
        boolean ok = host.move(from, to);
        if (ok) com.linkup.linkupmobile.utils.UiSounds.feedback(rv, HapticFeedbackConstants.CLOCK_TICK);
        return ok;
    }

    @Override
    public void onSelectedChanged(RecyclerView.ViewHolder vh, int state) {
        super.onSelectedChanged(vh, state);
        if (state == ItemTouchHelper.ACTION_STATE_DRAG && vh != null) {
            dragging = true;
            com.linkup.linkupmobile.utils.UiSounds.feedback(vh.itemView, HapticFeedbackConstants.LONG_PRESS);
            vh.itemView.animate().scaleX(1.03f).scaleY(1.03f).translationZ(12 * d)
                    .setDuration(com.linkup.linkupmobile.utils.Motion.FAST).start();
        }
    }

    @Override
    public void onSwiped(@NonNull RecyclerView.ViewHolder vh, int dir) { }

    @Override
    public float getSwipeThreshold(@NonNull RecyclerView.ViewHolder vh) { return Float.MAX_VALUE; }

    @Override
    public float getSwipeEscapeVelocity(float def) { return Float.MAX_VALUE; }

    @Override
    public boolean isLongPressDragEnabled() { return true; } // довге натискання на закріпленому — перетягнути

    @Override
    public void onChildDraw(@NonNull Canvas cv, @NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder vh,
                            float dX, float dY, int state, boolean active) {
        if (state != ItemTouchHelper.ACTION_STATE_SWIPE) {
            super.onChildDraw(cv, rv, vh, dX, dY, state, active);
            return;
        }
        View row = vh.itemView;
        int pos = vh.getBindingAdapterPosition();
        boolean right = dX > 0;
        float max = row.getWidth() * 0.42f;
        // опір: перші сантиметри легко, далі важче
        float x = Math.signum(dX) * max * (1f - (float) Math.exp(-Math.abs(dX) / (max * 1.15f)));
        row.setTranslationX(x);
        float threshold = max * 0.62f;
        float p = Math.min(1f, Math.abs(x) / threshold);

        Action act = pos != RecyclerView.NO_POSITION && Math.abs(x) > 1 ? host.action(pos, right) : null;
        if (active) {
            if (p >= 1f && !armed && act != null) {
                armed = true;
                armedPos = pos;
                armedRight = right;
                com.linkup.linkupmobile.utils.UiSounds.feedback(rv, HapticFeedbackConstants.KEYBOARD_TAP);
            } else if (p < 0.85f && armed) {
                armed = false;
            }
        } else if (armed && armedPos == pos) {
            armed = false;
            final int at = armedPos;
            final boolean dir = armedRight;
            armedPos = RecyclerView.NO_POSITION;
            rv.post(() -> {
                Action a = host.action(at, dir);
                if (a != null) a.run.run();
            });
        }

        if (act == null || Math.abs(x) < 1) return;
        // кольорова підкладка у відкритій частині
        float top = row.getTop() + 4 * d, bottom = row.getBottom() - 4 * d;
        if (right) rect.set(row.getLeft() + 6 * d, top, row.getLeft() + x + 2 * d, bottom);
        else rect.set(row.getRight() + x - 2 * d, top, row.getRight() - 6 * d, bottom);
        bg.setColor(act.color);
        bg.setAlpha(Math.round(255 * Math.min(1f, 0.45f + 0.55f * p)));
        cv.drawRoundRect(rect, 22 * d, 22 * d, bg);

        float cx = right ? row.getLeft() + Math.min(x, max) / 2f + 3 * d : row.getRight() - Math.min(-x, max) / 2f - 3 * d;
        float cy = (top + bottom) / 2f;
        Drawable ic = ContextCompat.getDrawable(c, act.icon);
        if (ic != null) {
            ic = ic.mutate();
            ic.setTint(0xFFFFFFFF);
            int s = Math.round(22 * d * (0.75f + 0.25f * p) * (armed && armedPos == pos ? 1.12f : 1f));
            ic.setBounds(Math.round(cx - s / 2f), Math.round(cy - s / 2f - 8 * d), Math.round(cx + s / 2f), Math.round(cy + s / 2f - 8 * d));
            ic.setAlpha(Math.round(255 * p));
            ic.draw(cv);
        }
        if (Math.abs(x) > 64 * d) {
            text.setAlpha(Math.round(255 * p));
            cv.drawText(act.label, cx, cy + 16 * d, text);
        }
    }

    @Override
    public void clearView(@NonNull RecyclerView rv, @NonNull RecyclerView.ViewHolder vh) {
        vh.itemView.setTranslationX(0f);
        vh.itemView.animate().scaleX(1f).scaleY(1f).translationZ(0f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).start();
        super.clearView(rv, vh);
        if (dragging) {
            dragging = false;
            host.dragEnded();
        }
    }
}
