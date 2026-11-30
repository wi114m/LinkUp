package com.linkup.linkupmobile.ui.chat;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.core.graphics.ColorUtils;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.MediaInfo;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuTheme;

/**
 * Міні-плеєр (як у Telegram): хто/що грає, ▶/⏸, час, швидкість 1×/1.5×/2×, закрити й тонка смужка прогресу.
 * У чаті стоїть над полем вводу, на головному — плаваючою капсулою знизу.
 * Натискання на назву — перейти до повідомлення (або відкрити чат, де воно).
 */
public final class MiniPlayer extends FrameLayout implements VoicePlayer.Listener {

    public interface OnOpen { void open(VoicePlayer.Track t); }

    /** Висота, яку плеєр зараз займає (0 — схований): щоб список не ховався під ним. */
    public interface OnHeight { void changed(int px); }

    private static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final Interpolator SPRING = com.linkup.linkupmobile.utils.Motion.POP;

    private final float d;
    private final int accent;
    private final ImageView playIcon;
    private final ProgressBar loading;
    private final TextView title, sub, speedChip;
    private final View progress;
    private VoicePlayer.Track shown;
    private boolean visible, wasPlaying;
    private OnOpen onOpen;
    private OnHeight onHeight;
    private int lastSec = -1;
    /** Скільки плеєр "займає" зараз: 0..1 — плавно росте при появі й згортається при зникненні. */
    private float presence;
    private android.animation.ValueAnimator presenceAnim;

    public MiniPlayer(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        accent = LuTheme.accent(c);
        setVisibility(GONE);
        setBackgroundResource(R.drawable.lu_edit_preview);
        setElevation(dp(6));
        // скло вмикаємо, коли плеєр уже у вікні (конструктор далі ще налаштовує тінь)
        post(() -> com.linkup.linkupmobile.utils.Glass.attach(this, null,
                new com.linkup.linkupmobile.utils.Glass.Style(getContext().getColor(R.color.lu_glass_field), getContext().getColor(R.color.lu_card))
                        .blur(20).corners(dp(20)).edge(getContext().getColor(R.color.lu_card_edge), 0),
                on -> {
                    setBackground(on ? com.linkup.linkupmobile.utils.Glass.of(this).drawable() : getContext().getDrawable(R.drawable.lu_edit_preview));
                    setElevation(on ? 0 : dp(6));
                }));
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(20)); }
        });
        setClipToOutline(true);
        setClickable(true);

        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(8), dp(6), dp(9));
        addView(row, new LayoutParams(-1, -2));

        // ▶ / ⏸ — акцентне коло
        FrameLayout btn = new FrameLayout(c);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(accent);
        btn.setBackground(bg);
        playIcon = new ImageView(c);
        playIcon.setImageResource(R.drawable.lu_ic_play);
        btn.addView(playIcon, new LayoutParams(dp(20), dp(20), Gravity.CENTER));
        loading = new ProgressBar(c);
        loading.setIndeterminateTintList(ColorStateList.valueOf(0xFFFFFFFF));
        loading.setVisibility(GONE);
        btn.addView(loading, new LayoutParams(dp(22), dp(22), Gravity.CENTER));
        row.addView(btn, new LinearLayout.LayoutParams(dp(38), dp(38)));
        btn.setOnClickListener(v -> {
            press(v);
            VoicePlayer.get().togglePause();
        });

        // Назва й час
        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        title = new TextView(c);
        title.setTextSize(14);
        title.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
        title.setTextColor(c.getColor(R.color.lu_text_primary));
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(title);
        sub = new TextView(c);
        sub.setTextSize(12);
        sub.setTextColor(c.getColor(R.color.lu_text_secondary));
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(sub);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(dp(11));
        tl.setMarginEnd(dp(6));
        row.addView(texts, tl);
        texts.setOnClickListener(v -> { if (onOpen != null && shown != null) onOpen.open(shown); });

        // Швидкість
        speedChip = new TextView(c);
        speedChip.setTextSize(12);
        speedChip.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
        speedChip.setTextColor(accent);
        speedChip.setGravity(Gravity.CENTER);
        speedChip.setMinWidth(dp(42));
        speedChip.setPadding(dp(8), dp(5), dp(8), dp(5));
        GradientDrawable sbg = new GradientDrawable();
        sbg.setCornerRadius(dp(12));
        sbg.setColor(ColorUtils.setAlphaComponent(accent, 0x22));
        speedChip.setBackground(sbg);
        speedChip.setContentDescription(L.t("Швидкість відтворення"));
        row.addView(speedChip, new LinearLayout.LayoutParams(-2, -2));
        speedChip.setOnClickListener(v -> {
            speedChip.setText(VoicePlayer.speedLabel(VoicePlayer.get().cycleSpeed()));
            v.setScaleX(0.8f);
            v.setScaleY(0.8f);
            v.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(SPRING).start();
        });

        // Закрити
        ImageView close = new ImageView(c);
        close.setImageResource(R.drawable.lu_ic_close_dark);
        close.setPadding(dp(8), dp(8), dp(8), dp(8));
        close.setBackgroundResource(android.R.drawable.list_selector_background);
        close.setContentDescription(L.t("Закрити плеєр"));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(dp(36), dp(36));
        cl.setMarginStart(dp(2));
        row.addView(close, cl);
        close.setOnClickListener(v -> VoicePlayer.get().stop());

        // Смужка прогресу внизу
        progress = new View(c);
        progress.setBackgroundColor(accent);
        progress.setPivotX(0f);
        progress.setScaleX(0f);
        addView(progress, new LayoutParams(-1, dp(2.5f), Gravity.BOTTOM));
    }

    private int dp(float v) { return Math.round(v * d); }

    public void setOnOpen(OnOpen o) { onOpen = o; }

    public void setOnHeight(OnHeight h) { onHeight = h; }

    /** Висота разом із відступом знизу (для списку). */
    public int occupied() {
        if (presence <= 0f || getHeight() == 0) return 0;
        int m = getLayoutParams() instanceof MarginLayoutParams ? ((MarginLayoutParams) getLayoutParams()).bottomMargin : 0;
        return Math.round((getHeight() + m) * presence);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        VoicePlayer.get().addListener(this);
    }

    @Override
    protected void onDetachedFromWindow() {
        VoicePlayer.get().removeListener(this);
        super.onDetachedFromWindow();
    }

    // ═════════════ VoicePlayer.Listener ═════════════

    @Override
    public void onTrack(VoicePlayer.Track t) {
        if (t == null) { hide(); return; }
        boolean changed = shown == null || !t.id.equals(shown.id);
        shown = t;
        lastSec = -1;
        title.setText(t.title != null ? t.title : (t.voice ? L.t("Голосове повідомлення") : L.t("Аудіо")));
        sub.setText(t.subtitle != null ? t.subtitle : "");
        speedChip.setText(VoicePlayer.speedLabel(VoicePlayer.get().speed()));
        if (!visible) show();
        else if (changed) {
            // наступне голосове — назва м'яко змінюється
            title.setAlpha(0f);
            title.setTranslationY(dp(6));
            title.animate().alpha(1f).translationY(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(EASE).start();
        }
    }

    @Override
    public void onState(boolean playing, boolean isLoading, float pr, int positionMs, int durationMs) {
        if (shown == null) return;
        if (playing != wasPlaying) {
            playIcon.setImageResource(playing ? R.drawable.lu_ic_pause : R.drawable.lu_ic_play);
            playIcon.setScaleX(0.6f);
            playIcon.setScaleY(0.6f);
            playIcon.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(SPRING).start();
            wasPlaying = playing;
        }
        playIcon.setVisibility(isLoading ? INVISIBLE : VISIBLE);
        loading.setVisibility(isLoading ? VISIBLE : GONE);
        progress.setScaleX(pr);
        int sec = positionMs / 1000;
        if (sec != lastSec || positionMs == 0) {
            lastSec = sec;
            String time = MediaInfo.formatDuration(positionMs) + (durationMs > 0 ? " / " + MediaInfo.formatDuration(durationMs) : "");
            String s = shown.subtitle != null && !shown.subtitle.isEmpty() ? shown.subtitle + " · " + time : time;
            sub.setText(s);
        }
    }

    // ═════════════ Поява ═════════════

    /**
     * Поява: плеєр виринає знизу з пружинкою, а місце під ним (відступ списку) росте разом з ним.
     * Зникнення — навпаки: плеєр тоне й тане, а список плавно опускається на звільнене місце.
     */
    private void show() {
        visible = true;
        setVisibility(VISIBLE);
        if (getHeight() == 0) { post(this::show); return; } // ще не виміряний — після розмітки
        animatePresence(1f, 360, SPRING);
    }

    private void hide() {
        if (!visible) return;
        visible = false;
        shown = null;
        wasPlaying = false;
        animatePresence(0f, 280, EASE);
    }

    private void animatePresence(float to, long ms, Interpolator interp) {
        if (presenceAnim != null) presenceAnim.cancel();
        animate().cancel();
        final float from = presence;
        final float d = getResources().getDisplayMetrics().density;
        presenceAnim = android.animation.ValueAnimator.ofFloat(0f, 1f);
        presenceAnim.setDuration(ms);
        presenceAnim.setInterpolator(new android.view.animation.LinearInterpolator());
        presenceAnim.addUpdateListener(an -> {
            float f = (float) an.getAnimatedValue();
            float k = interp.getInterpolation(f);
            presence = Math.max(0f, Math.min(1f, from + (to - from) * k));
            float vis = Math.max(0f, Math.min(1f, presence));
            setAlpha(to > 0 ? Math.min(1f, f * 2.2f) : vis);
            setTranslationY((1f - presence) * 22 * d);
            float s = 0.94f + 0.06f * presence;
            setScaleX(s);
            setScaleY(s);
            if (onHeight != null) onHeight.changed(occupied());
        });
        presenceAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            private boolean canceled;
            @Override public void onAnimationCancel(android.animation.Animator an) { canceled = true; }
            @Override public void onAnimationEnd(android.animation.Animator an) {
                if (canceled) return;
                presence = to;
                if (to <= 0f) {
                    setVisibility(GONE);
                    setTranslationY(0f);
                }
                if (onHeight != null) onHeight.changed(occupied());
            }
        });
        presenceAnim.start();
    }

    private static void press(View v) {
        v.animate().scaleX(0.86f).scaleY(0.86f).setDuration(80)
                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(SPRING).start()).start();
    }
}
