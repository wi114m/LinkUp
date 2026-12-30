package com.linkup.linkupmobile.ui.chat;

import android.app.Activity;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.ui.adapters.ChatAdapter;
import com.linkup.linkupmobile.utils.AppPrefs;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.NextUnread;

/**
 * Жест «наступний непрочитаний»: чат дочитано до низу, список тягнуть ще вгору — знизу виїжджає
 * підказка з наступним чатом і смужкою «скільки ще тягнути». Відпустив за порогом — host.go(next).
 */
final class NextChatPull extends RecyclerView.SimpleOnItemTouchListener {

    interface Host {
        String chatId();
        /** Зараз жест не доречний (режим вибору, пошук, відкрите меню...). */
        boolean busy();
        /** Над чим ставити підказку (верх поля вводу), або null — до низу екрана. */
        View anchor();
        void go(Chat next);
    }

    private final Activity a;
    private final RecyclerView rv;
    private final Host host;
    private final NextUnread.Pull pull;
    private final int slop;
    private final float density;

    private float lastY, startY;
    private boolean pulling;
    private Chat next;

    private LinearLayout hint;
    private ImageView avatar;
    private TextView letter, title, sub;
    private View bar;
    private FrameLayout track;

    NextChatPull(Activity a, RecyclerView rv, Host host) {
        this.a = a;
        this.rv = rv;
        this.host = host;
        this.density = a.getResources().getDisplayMetrics().density;
        this.pull = new NextUnread.Pull(110 * density);
        this.slop = ViewConfiguration.get(a).getScaledTouchSlop();
    }

    static boolean enabled(Activity a) { return AppPrefs.bool(a, NextUnread.PREF, true); }

    private int dp(float v) { return Math.round(v * density); }

    @Override
    public boolean onInterceptTouchEvent(@NonNull RecyclerView v, @NonNull MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastY = e.getY();
                pulling = false;
                return false;
            case MotionEvent.ACTION_MOVE:
                // поки є куди гортати вниз — це звичайна прокрутка; рахуємо від моменту, коли дійшли до низу
                if (!enabled(a) || host.busy() || v.canScrollVertically(1) || e.getPointerCount() > 1) {
                    lastY = e.getY();
                    return false;
                }
                if (lastY - e.getY() > slop) {
                    pulling = true;
                    startY = lastY - slop;
                    begin();
                    return true; // далі жест наш, прокрутка й рядки отримають скасування
                }
                if (e.getY() > lastY) lastY = e.getY(); // палець пішов униз — звичайна прокрутка вгору
                return false;
            default:
                return false;
        }
    }

    @Override
    public void onTouchEvent(@NonNull RecyclerView v, @NonNull MotionEvent e) {
        if (!pulling) return;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                float d = (startY - e.getY()) * 0.6f; // з опором, як гумка
                NextUnread.Event ev = pull.move(d);
                if (ev == NextUnread.Event.ARMED) rv.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
                render(ev != NextUnread.Event.NONE);
                break;
            case MotionEvent.ACTION_UP:
                finish(pull.release(next != null));
                break;
            case MotionEvent.ACTION_CANCEL:
                pull.reset();
                finish(NextUnread.Event.CANCEL);
                break;
            default:
                break;
        }
    }

    // підказка

    private void begin() {
        next = NextUnread.next(NextUnread.order(), host.chatId());
        ensureHint();
        place();
        bind();
        hint.animate().cancel();
        hint.setVisibility(View.VISIBLE);
        pull.reset();
        render(true);
    }

    private void finish(NextUnread.Event ev) {
        pulling = false;
        if (ev == NextUnread.Event.GO && next != null) {
            Chat target = next;
            host.go(target);
            return; // чат іде — підказка їде разом із ним
        }
        rv.animate().translationY(0f).setDuration(Motion.NORMAL).setInterpolator(Motion.POP).start();
        if (hint != null)
            hint.animate().alpha(0f).translationY(dp(40)).setDuration(Motion.NORMAL)
                    .withEndAction(() -> { if (!pulling && hint != null) hint.setVisibility(View.GONE); }).start();
    }

    private void render(boolean textChanged) {
        float p = pull.progress();
        rv.setTranslationY(-Math.min(pull.distance(), pull.threshold) * 0.35f);
        hint.setAlpha(Math.min(1f, p * 2.2f));
        hint.setTranslationY((1f - Math.min(1f, p * 1.6f)) * dp(40));
        bar.setScaleX(p);
        bar.setAlpha(pull.armed() ? 1f : 0.55f);
        if (textChanged && next != null)
            sub.setText(pull.armed() ? L.t("Відпустіть, щоб перейти")
                    : L.t("Нових:") + " " + next.getUnreadCount() + "  ·  " + L.t("потягніть ще"));
    }

    private void bind() {
        if (next == null) {
            avatar.setImageResource(R.drawable.lu_ic_check);
            avatar.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            avatar.setPadding(dp(8), dp(8), dp(8), dp(8));
            letter.setVisibility(View.GONE);
            title.setText(L.t("Усе прочитано"));
            sub.setVisibility(View.GONE);
            track.setVisibility(View.GONE);
        } else {
            avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
            avatar.setPadding(0, 0, 0, 0);
            ChatAdapter.bindAvatar(avatar, letter, next);
            title.setText(next.getName());
            sub.setVisibility(View.VISIBLE);
            track.setVisibility(View.VISIBLE);
        }
    }

    /** Над полем вводу (його верх на екрані), посередині. */
    private void place() {
        ViewGroup content = a.findViewById(android.R.id.content);
        View anchor = host.anchor();
        int bottom = dp(16);
        if (anchor != null && anchor.isShown()) {
            int[] ac = new int[2], cc = new int[2];
            anchor.getLocationInWindow(ac);
            content.getLocationInWindow(cc);
            bottom = Math.max(bottom, content.getHeight() - (ac[1] - cc[1]) + dp(10));
        }
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) hint.getLayoutParams();
        lp.bottomMargin = bottom;
        hint.setLayoutParams(lp);
    }

    private void ensureHint() {
        if (hint != null) return;
        hint = new LinearLayout(a);
        hint.setOrientation(LinearLayout.HORIZONTAL);
        hint.setGravity(Gravity.CENTER_VERTICAL);
        hint.setPadding(dp(8), dp(8), dp(18), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(28));
        bg.setColor(a.getColor(R.color.lu_card));
        bg.setStroke(Math.max(1, dp(0.7f)), a.getColor(R.color.lu_card_edge));
        hint.setBackground(bg);
        hint.setElevation(dp(6));
        hint.setVisibility(View.GONE);
        hint.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);

        FrameLayout av = new FrameLayout(a);
        avatar = new ImageView(a);
        avatar.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setOval(0, 0, v.getWidth(), v.getHeight()); }
        });
        avatar.setClipToOutline(true);
        av.addView(avatar, new FrameLayout.LayoutParams(-1, -1));
        letter = new TextView(a);
        letter.setGravity(Gravity.CENTER);
        letter.setTextSize(16);
        letter.setTextColor(a.getColor(R.color.lu_text_primary));
        letter.setTypeface(LuFont.extrabold());
        av.addView(letter, new FrameLayout.LayoutParams(-1, -1));
        hint.addView(av, new LinearLayout.LayoutParams(dp(40), dp(40)));

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
        cl.setMarginStart(dp(12));
        hint.addView(col, cl);
        title = new TextView(a);
        title.setTextSize(15);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setMaxWidth(dp(220));
        title.setTypeface(LuFont.extrabold());
        title.setTextColor(a.getColor(R.color.lu_text_primary));
        col.addView(title);
        sub = new TextView(a);
        sub.setTextSize(12.5f);
        sub.setSingleLine(true);
        sub.setTextColor(a.getColor(R.color.lu_text_secondary));
        col.addView(sub);

        // смужка «скільки ще тягнути»: заповнюється зліва направо, на порозі — повна
        track = new FrameLayout(a);
        GradientDrawable tb = new GradientDrawable();
        tb.setCornerRadius(dp(2));
        tb.setColor(a.getColor(R.color.lu_divider));
        track.setBackground(tb);
        bar = new View(a);
        GradientDrawable fb = new GradientDrawable();
        fb.setCornerRadius(dp(2));
        fb.setColor(a.getColor(R.color.lu_accent));
        bar.setBackground(fb);
        bar.setPivotX(0f);
        bar.setScaleX(0f);
        track.addView(bar, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(dp(120), dp(3));
        tl.topMargin = dp(6);
        col.addView(track, tl);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        ((ViewGroup) a.findViewById(android.R.id.content)).addView(hint, lp);
    }
}
