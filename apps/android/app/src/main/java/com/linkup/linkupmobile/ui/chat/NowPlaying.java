package com.linkup.linkupmobile.ui.chat;

import android.R;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.Interpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.core.graphics.PathParser;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.linkup.linkupmobile.data.api.MediaInfo;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.Perf;

import java.util.List;

/**
 * Повний плеєр музики, як в Apple Music: картка виростає з капсули міні-плеєра, обкладинка окремо перелітає
 * з мініатюри у велику, екран позаду відступає вглиб і темнішає. Картку можна стягнути пальцем униз.
 * На паузі обкладинка стискається, у «Далі» — зменшується в куток, а під нею з'являється список треків чату.
 * Фон — розмиті плями з кольорів обкладинки, повільно пливуть, поки грає.
 */
public final class NowPlaying implements VoicePlayer.Listener {

    public interface OnJump { void jump(VoicePlayer.Track t); }

    /** Крива аркушів iOS: швидкий старт, довге м'яке доїжджання. */
    private static final Interpolator IOS = new PathInterpolator(0.32f, 0.72f, 0f, 1f);
    private static final long OPEN_MS = 520, CLOSE_MS = 440;

    private static NowPlaying current;

    public static boolean isOpen() { return current != null; }

    /** Відкрити з міні-плеєра: capsule — його капсула, thumb — мініатюра обкладинки в ній (звідки летить). */
    public static void open(Activity a, View capsule, View thumb, OnJump jump) {
        if (current != null || a == null || a.isFinishing()) return;
        VoicePlayer.Track t = VoicePlayer.get().track();
        if (t == null || t.voice) return;
        current = new NowPlaying(a, capsule, thumb, jump);
        current.build();
    }

    public static void closeIfOpen() { if (current != null) current.close(); }

    private final Activity act;
    private final View capsule, thumb;
    private final OnJump jump;
    private final float d;
    private final ViewGroup decor;
    private final View content;

    private FrameLayout overlay, card, column;
    private View dim, grab;
    private ImageView art;
    private View[] blobs = new View[3];
    private TextView title, artist, miniTitle, miniArtist, tPos, tLeft;
    private Bar seek, volume;
    private Glyph play, prevB, nextB, queueB;
    private LinearLayout bigTitle, queueList;
    private ScrollView queueScroll;
    private LinearLayout miniBox;

    private int W, H, cardTop, S, artLeft, artTop;
    private float k = 0f;           // 0 — згорнуто, 1 — відкрито (тягнемо вниз — менше)
    private float drag = 0f;
    private boolean queueMode, closing, wasPlaying, seeking;
    private VoicePlayer.Track shown;
    private int base = 0xFF1A1633, c1 = 0xFF7A5CFF, c2 = 0xFFB9A8FF;
    private ValueAnimator drift, colorAnim;
    private OnBackPressedCallback back;
    private boolean lightBars;
    private int dir = 1;
    private float revealL, revealT, revealR, revealB, revealRad;
    private EqView eq;

    private NowPlaying(Activity a, View capsule, View thumb, OnJump jump) {
        this.act = a;
        this.capsule = capsule;
        this.thumb = thumb;
        this.jump = jump;
        this.d = a.getResources().getDisplayMetrics().density;
        this.decor = (ViewGroup) a.getWindow().getDecorView();
        this.content = a.findViewById(R.id.content);
    }

    private int dp(float v) { return Math.round(v * d); }

    // Побудова

    @SuppressLint("ClickableViewAccessibility")
    private void build() {
        W = decor.getWidth();
        H = decor.getHeight();
        int top = 0;
        if (decor.getRootWindowInsets() != null) top = decor.getRootWindowInsets().getSystemWindowInsetTop();
        cardTop = top + dp(10);
        int cardH = H - cardTop;
        S = Math.min(W - dp(64), cardH - dp(46) - dp(420));
        S = Math.max(S, dp(180));
        artLeft = (W - S) / 2;
        artTop = cardTop + dp(46);

        overlay = new FrameLayout(act);
        overlay.setClickable(true);
        overlay.setElevation(dp(40)); // над плаваючим міні-плеєром (30dp), інакше він лежить поверх кнопок
        overlay.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        dim = new View(act);
        dim.setBackgroundColor(Color.BLACK);
        dim.setAlpha(0f);
        overlay.addView(dim, new FrameLayout.LayoutParams(-1, -1));

        // ── Картка ──
        card = new FrameLayout(act);
        card.setClipToOutline(true);
        card.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(Math.round(revealL), Math.round(revealT), Math.round(revealR), Math.round(revealB), revealRad);
            }
        });
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(-1, cardH);
        clp.topMargin = cardTop;
        overlay.addView(card, clp);
        View bg = new View(act);
        bg.setTag("bg");
        card.addView(bg, new FrameLayout.LayoutParams(-1, -1));
        int[][] spots = {{-dp(130), -dp(70), dp(400)}, {W - dp(220), dp(250), dp(360)}, {-dp(60), cardH - dp(260), dp(440)}};
        for (int i = 0; i < 3; i++) {
            View b = new View(act);
            FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(spots[i][2], spots[i][2]);
            bl.leftMargin = spots[i][0];
            bl.topMargin = spots[i][1];
            card.addView(b, bl);
            blobs[i] = b;
        }

        column = new FrameLayout(act); // усе, що з'являється в картці (крім обкладинки)
        card.addView(column, new FrameLayout.LayoutParams(-1, -1));

        grab = new View(act); // тут картку тягнуть униз
        column.addView(grab, new FrameLayout.LayoutParams(-1, dp(46) + S + dp(16)));
        grab.setOnTouchListener(this::onDrag);

        View handle = new View(act);
        GradientDrawable hb = new GradientDrawable();
        hb.setCornerRadius(dp(3));
        hb.setColor(0x66FFFFFF);
        handle.setBackground(hb);
        FrameLayout.LayoutParams hl = new FrameLayout.LayoutParams(dp(36), dp(5), Gravity.CENTER_HORIZONTAL);
        hl.topMargin = dp(8);
        column.addView(handle, hl);
        handle.setContentDescription(L.t("Згорнути плеєр"));
        handle.setOnClickListener(v -> close());

        // ── Компактна назва (режим «Далі») ──
        miniBox = new LinearLayout(act);
        miniBox.setOrientation(LinearLayout.VERTICAL);
        miniTitle = text(17, LuFont.bold(), 0xFFFFFFFF);
        miniArtist = text(15, LuFont.regular(), 0x99FFFFFF);
        miniBox.addView(miniTitle);
        miniBox.addView(miniArtist);
        FrameLayout.LayoutParams ml = new FrameLayout.LayoutParams(-1, -2);
        ml.leftMargin = dp(24) + dp(64) + dp(14);
        ml.rightMargin = dp(24);
        ml.topMargin = dp(36);
        column.addView(miniBox, ml);
        miniBox.setAlpha(0f);

        // ── Нижня частина: назва, перемотка, кнопки, гучність ──
        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(32), 0, dp(32), 0);
        col.setClipToPadding(false);
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(-1, -2);
        cl.topMargin = dp(46) + S + dp(26);
        column.addView(col, cl);

        bigTitle = new LinearLayout(act);
        bigTitle.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout names = new LinearLayout(act);
        names.setOrientation(LinearLayout.VERTICAL);
        title = text(21, LuFont.bold(), 0xFFFFFFFF);
        artist = text(19, LuFont.regular(), 0x99FFFFFF);
        names.addView(title);
        names.addView(artist);
        bigTitle.addView(names, new LinearLayout.LayoutParams(0, -2, 1f));
        Glyph more = new Glyph(act, Glyph.MORE, true);
        more.setCircle(0x29FFFFFF);
        more.setContentDescription(L.t("Ще"));
        bigTitle.addView(more, new LinearLayout.LayoutParams(dp(34), dp(34)));
        more.setOnClickListener(this::menu);
        col.addView(bigTitle, new LinearLayout.LayoutParams(-1, dp(58)));

        seek = new Bar(act);
        seek.setContentDescription(L.t("Позиція в треку"));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, dp(24));
        sl.topMargin = dp(18);
        sl.leftMargin = sl.rightMargin = -dp(Bar.GROW);
        col.addView(seek, sl);
        seek.listener = new Bar.Listener() {
            @Override public void start() { seeking = true; }
            @Override public void move(float f) { showTimes(Math.round(f * VoicePlayer.get().durationMs()), VoicePlayer.get().durationMs()); }
            @Override public void end(float f) { seeking = false; VoicePlayer.get().seekMs(Math.round(f * VoicePlayer.get().durationMs())); }
        };
        LinearLayout times = new LinearLayout(act);
        tPos = text(12, LuFont.semibold(), 0x8CFFFFFF);
        tLeft = text(12, LuFont.semibold(), 0x8CFFFFFF);
        tLeft.setGravity(Gravity.END);
        times.addView(tPos, new LinearLayout.LayoutParams(0, -2, 1f));
        times.addView(tLeft, new LinearLayout.LayoutParams(0, -2, 1f));
        col.addView(times);

        LinearLayout ctrls = new LinearLayout(act);
        ctrls.setGravity(Gravity.CENTER);
        prevB = new Glyph(act, Glyph.PREV, true);
        play = new Glyph(act, Glyph.PLAY, true);
        nextB = new Glyph(act, Glyph.NEXT, true);
        prevB.setContentDescription(L.t("Попередній трек"));
        nextB.setContentDescription(L.t("Наступний трек"));
        play.setContentDescription(L.t("Грати"));
        ctrls.addView(prevB, new LinearLayout.LayoutParams(dp(72), dp(72)));
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(dp(88), dp(88));
        pl.leftMargin = pl.rightMargin = dp(30);
        ctrls.addView(play, pl);
        ctrls.addView(nextB, new LinearLayout.LayoutParams(dp(72), dp(72)));
        LinearLayout.LayoutParams ctl = new LinearLayout.LayoutParams(-1, -2);
        ctl.topMargin = dp(10);
        col.addView(ctrls, ctl);
        prevB.setOnClickListener(v -> { press(v); dir = -1; VoicePlayer.get().prev(); });
        nextB.setOnClickListener(v -> { press(v); dir = 1; VoicePlayer.get().next(); });
        play.setOnClickListener(v -> { press(v); VoicePlayer.get().togglePause(); });

        LinearLayout vol = new LinearLayout(act);
        vol.setGravity(Gravity.CENTER_VERTICAL);
        Glyph lo = new Glyph(act, Glyph.SPEAKER, true);
        lo.setAlpha(0.6f);
        Glyph hi = new Glyph(act, Glyph.SPEAKER_HI, true);
        hi.setAlpha(0.6f);
        volume = new Bar(act);
        volume.setContentDescription(L.t("Гучність"));
        vol.addView(lo, new LinearLayout.LayoutParams(dp(24), dp(24)));
        LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(0, dp(24), 1f);
        vl.leftMargin = vl.rightMargin = dp(12 - Bar.GROW);
        vol.addView(volume, vl);
        vol.addView(hi, new LinearLayout.LayoutParams(dp(24), dp(24)));
        LinearLayout.LayoutParams vll = new LinearLayout.LayoutParams(-1, -2);
        vll.topMargin = dp(14);
        col.addView(vol, vll);
        AudioManager am = (AudioManager) act.getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            int mx = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            volume.setProgress(am.getStreamVolume(AudioManager.STREAM_MUSIC) / (float) mx);
            volume.listener = new Bar.Listener() {
                @Override public void move(float f) { try { am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(f * mx), 0); } catch (Exception ignored) { } }
                @Override public void end(float f) { move(f); }
            };
        }

        LinearLayout row = new LinearLayout(act);
        row.setGravity(Gravity.CENTER_VERTICAL);
        Glyph toMsg = new Glyph(act, Glyph.CHAT, false);
        toMsg.setContentDescription(L.t("Показати повідомлення в чаті"));
        toMsg.setAlpha(0.75f);
        toMsg.setOnClickListener(v -> { VoicePlayer.Track t = shown; close(); if (jump != null && t != null) jump.jump(t); });
        queueB = new Glyph(act, Glyph.QUEUE, false);
        queueB.setContentDescription(L.t("Далі"));
        queueB.setAlpha(0.75f);
        queueB.setOnClickListener(v -> setQueueMode(!queueMode));
        row.addView(toMsg, new LinearLayout.LayoutParams(dp(48), dp(48)));
        row.addView(new View(act), new LinearLayout.LayoutParams(0, 1, 1f));
        row.addView(queueB, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
        rl.topMargin = dp(18);
        col.addView(row, rl);

        // ── «Далі»: список треків чату ──
        queueScroll = new ScrollView(act);
        queueScroll.setVerticalScrollBarEnabled(false);
        queueScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        queueList = new LinearLayout(act);
        queueList.setOrientation(LinearLayout.VERTICAL);
        queueScroll.addView(queueList);
        FrameLayout.LayoutParams ql = new FrameLayout.LayoutParams(-1, dp(46) + S + dp(26) + dp(58) - dp(116));
        ql.topMargin = dp(116);
        column.addView(queueScroll, ql);
        queueScroll.setAlpha(0f);
        queueScroll.setVisibility(View.INVISIBLE);

        // ── Обкладинка: окремо над карткою, щоб вільно літати ──
        art = new ImageView(act);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.setClipToOutline(true);
        art.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), artRadius); }
        });
        FrameLayout.LayoutParams al = new FrameLayout.LayoutParams(S, S);
        al.leftMargin = artLeft;
        al.topMargin = artTop;
        overlay.addView(art, al);
        art.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);

        decor.addView(overlay, new FrameLayout.LayoutParams(-1, -1));

        // ── Система: «назад», світлі значки статус-бару ──
        WindowInsetsControllerCompat wic = WindowCompat.getInsetsController(act.getWindow(), decor);
        lightBars = wic.isAppearanceLightStatusBars();
        wic.setAppearanceLightStatusBars(false);
        if (act instanceof ComponentActivity) {
            back = new OnBackPressedCallback(true) {
                @Override public void handleOnBackPressed() { if (queueMode) setQueueMode(false); else close(); }
            };
            ((ComponentActivity) act).getOnBackPressedDispatcher().addCallback(back);
        }

        shown = VoicePlayer.get().track();
        bindTrack(shown, false);
        VoicePlayer.get().addListener(this);
        wasPlaying = VoicePlayer.get().isPlaying();
        applyArtState(false);
        startDrift();
        overlay.post(this::animateOpen);
    }

    private TextView text(float sp, Typeface tf, int color) {
        TextView t = new TextView(act);
        t.setTextSize(sp);
        t.setTypeface(tf);
        t.setTextColor(color);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    // Відкриття / закриття

    private float artRadius;

    /** Прямокутник мініатюри в капсулі (у координатах вікна) або null. */
    private RectF thumbRect() {
        if (thumb == null || !thumb.isAttachedToWindow() || !thumb.isShown() || thumb.getWidth() == 0) return null;
        int[] l = new int[2];
        thumb.getLocationInWindow(l);
        return new RectF(l[0], l[1], l[0] + thumb.getWidth(), l[1] + thumb.getHeight());
    }

    private RectF capsuleRect() {
        if (capsule == null || !capsule.isAttachedToWindow() || !capsule.isShown() || capsule.getWidth() == 0) return null;
        int[] l = new int[2];
        capsule.getLocationInWindow(l);
        return new RectF(l[0], l[1], l[0] + capsule.getWidth() * capsule.getScaleX(), l[1] + capsule.getHeight() * capsule.getScaleY());
    }

    private void animateOpen() {
        final RectF cap = capsuleRect(), th = thumbRect();
        if (thumb != null) thumb.setAlpha(0f);
        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(OPEN_MS);
        va.setInterpolator(IOS);
        va.addUpdateListener(an -> { k = (float) an.getAnimatedValue(); frame(cap, th); });
        va.start();
        column.setAlpha(0f);
        column.setTranslationY(dp(60));
        column.animate().alpha(1f).translationY(0f).setStartDelay(110).setDuration(380).setInterpolator(IOS).start();
    }

    /** Один кадр розгортання: k — 0 (капсула) … 1 (картка). */
    private void frame(RectF cap, RectF th) {
        float full = 1f;
        float cw = card.getWidth() > 0 ? card.getWidth() : W, ch = card.getHeight() > 0 ? card.getHeight() : H - cardTop;
        // межі картки ростуть із капсули
        float l0 = 0, t0 = ch, r0 = cw, b0 = ch, rad0 = dp(28);
        if (cap != null) { l0 = cap.left; t0 = cap.top - cardTop; r0 = cap.right; b0 = cap.bottom - cardTop; }
        revealL = lerp(l0, 0, k);
        revealT = lerp(t0, 0, k);
        revealR = lerp(r0, cw, k);
        revealB = lerp(b0, ch + dp(30), k);
        revealRad = lerp(rad0, dp(22), k);
        card.invalidateOutline();
        card.setTranslationY(drag);
        card.findViewWithTag("bg").setAlpha(Math.min(1f, k * 2.5f));
        for (View b : blobs) b.setAlpha(Math.min(1f, k * 1.6f));
        dim.setAlpha(0.45f * k);
        // екран позаду відступає вглиб
        if (content != null) {
            float s = 1f - 0.07f * k;
            content.setPivotX(W / 2f);
            content.setPivotY(0f);
            content.setScaleX(s);
            content.setScaleY(s);
            content.setTranslationY(dp(34) * k);
            contentRadius = dp(22) * k;
            if (content.getOutlineProvider() != contentOutline) {
                content.setOutlineProvider(contentOutline);
                content.setClipToOutline(true);
            }
            content.invalidateOutline();
        }
        // обкладинка: з мініатюри — у велику (або в куток у «Далі»)
        RectF to = targetArt();
        RectF from = th != null ? th : new RectF(W / 2f - dp(20), H, W / 2f + dp(20), H + dp(40));
        float x = lerp(from.left, to.left, k), y = lerp(from.top, to.top, k), w = lerp(from.width(), to.width(), k);
        placeArt(x, y + drag, w);
        float radSmall = dp(8), radBig = queueMode ? dp(8) : dp(10);
        float rNow = lerp(radSmall, radBig, k);
        artRadius = rNow * S / Math.max(1f, w);
        art.invalidateOutline();
        art.setAlpha(th != null || k > 0.05f ? 1f : k * 20f);
        if (full == 0) return;
    }

    private float contentRadius;
    private final ViewOutlineProvider contentOutline = new ViewOutlineProvider() {
        @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), contentRadius); }
    };

    /** Де обкладинка в цьому стані (вікно). */
    private RectF targetArt() {
        if (queueMode) return new RectF(dp(24), cardTop + dp(28), dp(24) + dp(64), cardTop + dp(28) + dp(64));
        return new RectF(artLeft, artTop, artLeft + S, artTop + S);
    }

    /** Поставити обкладинку лівим верхнім кутом у x,y шириною w (масштабом від повного розміру S). */
    private void placeArt(float x, float y, float w) {
        float sc = w / S;
        art.setPivotX(0f);
        art.setPivotY(0f);
        art.setTranslationX(x - artLeft);
        art.setTranslationY(y - artTop);
        art.setScaleX(sc * pauseScale);
        art.setScaleY(sc * pauseScale);
        // пауза стискає від центру — компенсуємо зсув
        float shift = w * (1f - pauseScale) / 2f;
        art.setTranslationX(x - artLeft + shift);
        art.setTranslationY(y - artTop + shift);
    }

    private float pauseScale = 1f;

    public void close() {
        if (closing) return;
        closing = true;
        if (back != null) back.remove();
        VoicePlayer.get().removeListener(this);
        final RectF cap = capsuleRect(), th = thumbRect();
        final float from = k, drag0 = drag;
        column.animate().alpha(0f).setStartDelay(0).setDuration(160).start();
        if (cap == null) {
            // капсули немає (плеєр зупинили) — картка просто їде вниз
            card.animate().translationY(H).setDuration(CLOSE_MS).setInterpolator(IOS).start();
            art.animate().translationYBy(H).alpha(0f).setDuration(CLOSE_MS).setInterpolator(IOS).start();
        }
        ValueAnimator va = ValueAnimator.ofFloat(1f, 0f);
        va.setDuration(CLOSE_MS);
        va.setInterpolator(IOS);
        va.addUpdateListener(an -> {
            float f = (float) an.getAnimatedValue();
            k = from * f;
            drag = drag0 * f;
            if (cap != null) { RectF c2 = capsuleRect(), t2 = thumbRect(); frame(c2 != null ? c2 : cap, t2 != null ? t2 : th); }
            else {
                dim.setAlpha(0.45f * k);
                if (content != null) {
                    float s = 1f - 0.07f * k;
                    content.setScaleX(s);
                    content.setScaleY(s);
                    content.setTranslationY(dp(34) * k);
                    contentRadius = dp(22) * k;
                    content.invalidateOutline();
                }
            }
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) { finish(); }
        });
        va.start();
    }

    private void finish() {
        stopDrift();
        if (colorAnim != null) colorAnim.cancel();
        if (content != null) {
            content.setScaleX(1f);
            content.setScaleY(1f);
            content.setTranslationY(0f);
            content.setClipToOutline(false);
            content.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        }
        if (thumb != null) thumb.setAlpha(1f);
        WindowCompat.getInsetsController(act.getWindow(), decor).setAppearanceLightStatusBars(lightBars);
        decor.removeView(overlay);
        if (current == this) current = null;
    }

    // Тягнемо вниз

    private float downY, startDrag;
    private VelocityTracker vt;

    private boolean onDrag(View v, MotionEvent e) {
        if (closing) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downY = e.getRawY();
                startDrag = drag;
                vt = VelocityTracker.obtain();
                vt.addMovement(e);
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (vt != null) vt.addMovement(e);
                float dy = e.getRawY() - downY + startDrag;
                drag = dy > 0 ? dy : dy * 0.15f; // вгору — лише трохи пружинить
                k = Math.max(0f, 1f - Math.max(0f, drag) / (H * 0.9f));
                frame(capsuleRect(), thumbRect());
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                float vy = 0f;
                if (vt != null) { vt.addMovement(e); vt.computeCurrentVelocity(1000); vy = vt.getYVelocity(); vt.recycle(); vt = null; }
                if (drag > dp(130) || (drag > dp(24) && vy > 1100 * d / 2.75f)) close();
                else springBack();
                return true;
            }
        }
        return false;
    }

    private void springBack() {
        final float d0 = drag, k0 = k;
        ValueAnimator va = ValueAnimator.ofFloat(1f, 0f);
        va.setDuration(380);
        va.setInterpolator(IOS);
        va.addUpdateListener(an -> {
            float f = (float) an.getAnimatedValue();
            drag = d0 * f;
            k = 1f - (1f - k0) * f;
            frame(capsuleRect(), thumbRect());
        });
        va.start();
    }

    // «Далі»

    private void setQueueMode(boolean on) {
        if (on == queueMode || closing) return;
        final RectF a0 = targetArt();
        queueMode = on;
        final RectF a1 = targetArt();
        if (on) fillQueue();
        queueB.setCircle(on ? 0xD9FFFFFF : 0);
        queueB.setColor(on ? base : 0xFFFFFFFF);
        queueB.setAlpha(on ? 1f : 0.75f);
        // обкладинка — у куток (і назад), пауза в «Далі» не стискає
        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(500);
        va.setInterpolator(IOS);
        final float p0 = pauseScale, p1 = on ? 1f : (VoicePlayer.get().isPlaying() ? 1f : 0.78f);
        va.addUpdateListener(an -> {
            float f = (float) an.getAnimatedValue();
            pauseScale = lerp(p0, p1, f);
            float w = lerp(a0.width(), a1.width(), f);
            placeArt(lerp(a0.left, a1.left, f), lerp(a0.top, a1.top, f) + drag, w);
            float r = on ? lerp(dp(10), dp(8), f) : lerp(dp(8), dp(10), f);
            artRadius = r * S / Math.max(1f, w);
            art.invalidateOutline();
        });
        va.start();
        art.animate().cancel();
        art.setElevation(on ? dp(6) : (VoicePlayer.get().isPlaying() ? dp(24) : dp(8)));
        bigTitle.animate().alpha(on ? 0f : 1f).translationY(on ? -dp(20) : 0f).setDuration(on ? 200 : 360).setStartDelay(on ? 0 : 120).setInterpolator(IOS).start();
        miniBox.animate().alpha(on ? 1f : 0f).translationY(on ? 0f : dp(14)).setDuration(on ? 360 : 180).setStartDelay(on ? 120 : 0).setInterpolator(IOS).start();
        if (on) queueScroll.setVisibility(View.VISIBLE);
        queueScroll.setTranslationY(on ? dp(40) : 0f);
        queueScroll.animate().alpha(on ? 1f : 0f).translationY(on ? 0f : dp(30)).setDuration(on ? 400 : 180).setStartDelay(on ? 100 : 0).setInterpolator(IOS)
                .withEndAction(() -> { if (!queueMode) queueScroll.setVisibility(View.INVISIBLE); }).start();
        bigTitle.setEnabled(!on);
        grab.getLayoutParams().height = on ? dp(112) : dp(46) + S + dp(16);
        grab.requestLayout();
    }

    private void fillQueue() {
        queueList.removeAllViews();
        eq = null;
        TextView head = text(17, LuFont.bold(), 0xFFFFFFFF);
        head.setText(L.t("Далі з цього чату"));
        head.setPadding(dp(24), dp(4), dp(24), dp(8));
        queueList.addView(head);
        List<VoicePlayer.Track> all = VoicePlayer.get().upNext();
        int cur = -1;
        for (int i = 0; i < all.size(); i++) if (VoicePlayer.get().isCurrent(all.get(i).id)) cur = i;
        for (int i = 0; i < all.size(); i++) {
            final VoicePlayer.Track t = all.get(i);
            LinearLayout r = new LinearLayout(act);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(dp(24), dp(8), dp(24), dp(8));
            r.setMinimumHeight(dp(60));
            r.setAlpha(cur >= 0 && i < cur ? 0.45f : 1f);
            ImageView a = new ImageView(act);
            a.setScaleType(ImageView.ScaleType.CENTER_CROP);
            a.setClipToOutline(true);
            a.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(6)); }
            });
            r.addView(a, new LinearLayout.LayoutParams(dp(44), dp(44)));
            LinearLayout tx = new LinearLayout(act);
            tx.setOrientation(LinearLayout.VERTICAL);
            TextView n = text(15, LuFont.semibold(), 0xFFFFFFFF);
            TextView s = text(13, LuFont.regular(), 0x99FFFFFF);
            n.setText(baseName(t.title));
            s.setText(t.subtitle != null ? t.subtitle : "");
            tx.addView(n);
            tx.addView(s);
            LinearLayout.LayoutParams txl = new LinearLayout.LayoutParams(0, -2, 1f);
            txl.leftMargin = dp(12);
            txl.rightMargin = dp(10);
            r.addView(tx, txl);
            if (i == cur) {
                eq = new EqView(act);
                eq.setPlaying(VoicePlayer.get().isPlaying());
                r.addView(eq, new LinearLayout.LayoutParams(dp(16), dp(16)));
            }
            MusicMeta.load(t.url, t.title, info -> {
                a.setImageBitmap(info.art);
                if (info.title != null) n.setText(info.title);
                if (info.artist != null) s.setText(info.artist);
            });
            r.setContentDescription(n.getText());
            r.setOnClickListener(v -> { dir = 1; VoicePlayer.get().playTrack(t); });
            queueList.addView(r);
        }
    }

    // Трек і стан

    public static String baseName(String name) {
        if (name == null) return L.t("Аудіо");
        int dot = name.lastIndexOf('.');
        return dot > 0 && name.length() - dot <= 5 ? name.substring(0, dot) : name;
    }

    private void bindTrack(VoicePlayer.Track t, boolean animate) {
        if (t == null) return;
        String fbTitle = baseName(t.title), fbArtist = t.subtitle != null ? t.subtitle : "";
        Runnable setTexts = () -> {
            title.setText(fbTitle);
            artist.setText(fbArtist);
            miniTitle.setText(fbTitle);
            miniArtist.setText(fbArtist);
        };
        if (animate) {
            title.animate().alpha(0f).setDuration(150).withEndAction(() -> { setTexts.run(); title.animate().alpha(1f).setDuration(260).start(); }).start();
        } else setTexts.run();
        final VoicePlayer.Track want = t;
        MusicMeta.load(t.url, t.title, info -> {
            if (shown != want) return;
            if (info.title != null) { title.setText(info.title); miniTitle.setText(info.title); }
            if (info.artist != null) { artist.setText(info.artist); miniArtist.setText(info.artist); }
            setArt(info.art, animate);
            setColors(info.base, info.c1, info.c2, animate);
        });
        if (queueMode) fillQueue();
    }

    private Bitmap shownArt;

    private void setArt(Bitmap b, boolean animate) {
        if (b == shownArt) return;
        shownArt = b;
        if (!animate || art.getDrawable() == null) { art.setImageBitmap(b); return; }
        // стара обкладинка йде вбік, нова приїжджає з іншого
        float dx = dp(46) * dir;
        art.animate().cancel();
        float bx = art.getTranslationX();
        art.animate().translationX(bx - dx).alpha(0f).setDuration(170).setInterpolator(new PathInterpolator(0.4f, 0f, 1f, 1f)).withEndAction(() -> {
            art.setImageBitmap(b);
            art.setTranslationX(bx + dx);
            art.animate().translationX(bx).alpha(1f).setDuration(420).setInterpolator(IOS).start();
        }).start();
    }

    private void setColors(int nb, int n1, int n2, boolean animate) {
        if (colorAnim != null) colorAnim.cancel();
        final int ob = base, o1 = c1, o2 = c2;
        if (!animate) { base = nb; c1 = n1; c2 = n2; paintColors(); return; }
        ArgbEvaluator ev = new ArgbEvaluator();
        colorAnim = ValueAnimator.ofFloat(0f, 1f);
        colorAnim.setDuration(800);
        colorAnim.addUpdateListener(an -> {
            float f = (float) an.getAnimatedValue();
            base = (int) ev.evaluate(f, ob, nb);
            c1 = (int) ev.evaluate(f, o1, n1);
            c2 = (int) ev.evaluate(f, o2, n2);
            paintColors();
        });
        colorAnim.start();
    }

    private void paintColors() {
        card.findViewWithTag("bg").setBackgroundColor(base);
        int[] cs = {c1, c2, darker(c1)};
        float[] al = {0.55f, 0.4f, 0.9f};
        for (int i = 0; i < 3; i++) {
            GradientDrawable g = new GradientDrawable();
            g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            g.setGradientRadius(blobs[i].getLayoutParams().width / 2f);
            int c = cs[i];
            g.setColors(new int[]{(c & 0xFFFFFF) | (Math.round(255 * al[i]) << 24), (c & 0xFFFFFF) | (Math.round(110 * al[i]) << 24), c & 0xFFFFFF});
            blobs[i].setBackground(g);
        }
        if (queueMode) queueB.setColor(base);
    }

    private static int darker(int c) {
        float[] h = new float[3];
        Color.colorToHSV(c, h);
        h[2] *= 0.55f;
        return Color.HSVToColor(h);
    }

    @Override
    public void onTrack(VoicePlayer.Track t) {
        if (closing) return;
        if (t == null) { close(); return; }
        if (t.voice) { close(); return; }
        if (shown != null && shown.id.equals(t.id)) return;
        shown = t;
        bindTrack(t, true);
    }

    @Override
    public void onState(boolean playing, boolean loading, float pr, int pos, int dur) {
        if (closing) return;
        if (!seeking) {
            seek.setProgress(pr);
            showTimes(pos, dur);
        }
        if (playing != wasPlaying) {
            wasPlaying = playing;
            applyArtState(true);
            if (eq != null) eq.setPlaying(playing);
            if (playing) startDrift(); else stopDrift();
        }
    }

    private void showTimes(int pos, int dur) {
        tPos.setText(MediaInfo.formatDuration(pos));
        tLeft.setText(dur > 0 ? "-" + MediaInfo.formatDuration(Math.max(0, dur - pos)) : "");
    }

    /** Грає — обкладинка на повний зріст із глибокою тінню; пауза — стискається, тінь майже зникає. */
    private void applyArtState(boolean animate) {
        boolean p = VoicePlayer.get().isPlaying();
        play.setKind(p ? Glyph.PAUSE : Glyph.PLAY);
        play.setContentDescription(L.t(p ? "Пауза" : "Грати"));
        float to = queueMode || p ? 1f : 0.78f;
        float elev = queueMode ? dp(6) : (p ? dp(24) : dp(8));
        if (!animate) { pauseScale = to; art.setElevation(elev); return; }
        ValueAnimator va = ValueAnimator.ofFloat(pauseScale, to);
        va.setDuration(p ? 620 : 420);
        va.setInterpolator(p ? new PathInterpolator(0.34f, 1.35f, 0.64f, 1f) : IOS);
        va.addUpdateListener(an -> {
            pauseScale = (float) an.getAnimatedValue();
            RectF r = targetArt();
            placeArt(r.left, r.top + drag, r.width());
        });
        va.start();
        art.animate().translationZ(0f).setDuration(1).start();
        ValueAnimator e = ValueAnimator.ofFloat(art.getElevation(), elev);
        e.setDuration(420);
        e.addUpdateListener(an -> art.setElevation((float) an.getAnimatedValue()));
        e.start();
    }

    // Фон, що пливе

    private void startDrift() {
        if (drift != null || !ValueAnimator.areAnimatorsEnabled() || Perf.isVeryLow(act)) return;
        drift = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2));
        drift.setDuration(16000);
        drift.setRepeatCount(ValueAnimator.INFINITE);
        drift.setInterpolator(new LinearInterpolator());
        final float start = driftPhase;
        drift.addUpdateListener(an -> {
            float t = start + (float) an.getAnimatedValue();
            driftPhase = t;
            blobs[0].setTranslationX(dp(50) * (float) Math.sin(t));
            blobs[0].setTranslationY(dp(60) * (float) Math.cos(t * 0.8f));
            blobs[1].setTranslationX(-dp(60) * (float) Math.cos(t * 0.7f));
            blobs[1].setTranslationY(dp(40) * (float) Math.sin(t * 1.3f));
            blobs[2].setTranslationX(dp(40) * (float) Math.cos(t * 1.1f));
            blobs[2].setTranslationY(-dp(50) * (float) Math.sin(t * 0.6f));
            float s = 1f + 0.12f * (float) Math.sin(t * 0.5f);
            blobs[0].setScaleX(s);
            blobs[0].setScaleY(s);
        });
        drift.start();
    }

    private float driftPhase;

    private void stopDrift() {
        if (drift != null) { drift.cancel(); drift = null; }
    }

    // Меню «Ще»

    private void menu(View anchor) {
        PopupMenu pm = new PopupMenu(act, anchor);
        pm.getMenu().add(0, 1, 0, L.t("Показати повідомлення в чаті"));
        pm.getMenu().add(0, 2, 1, L.t("Зупинити й закрити"));
        pm.setOnMenuItemClickListener(it -> {
            VoicePlayer.Track t = shown;
            if (it.getItemId() == 1) { close(); if (jump != null && t != null) jump.jump(t); }
            else VoicePlayer.get().stop();
            return true;
        });
        pm.show();
    }

    private static void press(View v) {
        v.animate().cancel();
        v.animate().scaleX(0.82f).scaleY(0.82f).setDuration(90).withEndAction(() ->
                v.animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(new PathInterpolator(0.34f, 1.5f, 0.64f, 1f)).start()).start();
    }

    private static float lerp(float a, float b, float f) { return a + (b - a) * f; }

    // Дрібні види

    /** Значок, намальований контуром за SVG-шляхом (без окремих ресурсів). */
    static final class Glyph extends View {
        static final int PLAY = 0, PAUSE = 1, PREV = 2, NEXT = 3, MORE = 4, QUEUE = 5, CHAT = 6, SPEAKER = 7, SPEAKER_HI = 8;
        private static final String[] PATHS = {
                "M7.5,4.5v15l12,-7.5z",
                "M6,4.5h4v15h-4zM14,4.5h4v15h-4z",
                "M12,6v12L3.5,12zM21,6v12l-8.5,-6z",
                "M12,6v12l8.5,-6zM3,6v12l8.5,-6z",
                "M5,10a2,2 0 1,0 0.01,0zM12,10a2,2 0 1,0 0.01,0zM19,10a2,2 0 1,0 0.01,0z",
                "M4,6h16M4,12h16M4,18h9",
                "M4,5h16v11H9l-5,4z",
                "M4,9h4l5,-4v14l-5,-4H4z",
                "M4,9h4l5,-4v14l-5,-4H4zM16,9a4,4 0 0,1 0,6M18.5,6.5a7.5,7.5 0 0,1 0,11"};
        private int kind;
        private final boolean filled;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), circle = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Path path;
        private int circleColor;

        Glyph(Context c, int kind, boolean filled) {
            super(c);
            this.filled = filled;
            p.setColor(Color.WHITE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            setKind(kind);
            setFocusable(true);
            setClickable(true);
        }

        void setKind(int k) {
            kind = k;
            path = PathParser.createPathFromPathData(PATHS[k]);
            invalidate();
        }

        void setColor(int c) { p.setColor(c); invalidate(); }

        void setCircle(int c) { circleColor = c; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (circleColor != 0) { circle.setColor(circleColor); c.drawCircle(w / 2f, h / 2f, Math.min(w, h) / 2f, circle); }
            float box = circleColor != 0 ? Math.min(w, h) * 0.5f : Math.min(w, h) * (kind <= NEXT ? 0.62f : 0.55f);
            float sc = box / 24f;
            c.save();
            c.translate((w - box) / 2f, (h - box) / 2f);
            c.scale(sc, sc);
            boolean stroke = kind == QUEUE || kind == CHAT || kind == SPEAKER_HI;
            p.setStyle(filled && !stroke ? Paint.Style.FILL : (stroke ? Paint.Style.STROKE : Paint.Style.FILL));
            p.setStrokeWidth(2.1f);
            if (kind == SPEAKER_HI) {
                // корпус динаміка — суцільний, хвилі — контуром
                Paint f = new Paint(p);
                f.setStyle(Paint.Style.FILL);
                c.drawPath(PathParser.createPathFromPathData(PATHS[SPEAKER]), f);
            }
            c.drawPath(path, p);
            if (kind == QUEUE) {
                Paint f = new Paint(p);
                f.setStyle(Paint.Style.FILL);
                c.drawPath(PathParser.createPathFromPathData("M16,15v6l5,-3z"), f);
            }
            c.restore();
        }
    }

    /** Повзунок без бігунка, як в Apple Music: тонкий, під пальцем товщає. */
    static final class Bar extends View {
        interface Listener {
            default void start() { }
            void move(float f);
            void end(float f);
        }

        Listener listener;
        private float progress, thick = 0f;
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        /** Запас з боків, dp: у спокої смуга рівно під назвою, під пальцем розходиться на нього (ряд ширший на стільки ж). */
        static final int GROW = 8;
        private final float d;
        private ValueAnimator thickAnim;
        private boolean down;

        Bar(Context c) {
            super(c);
            d = c.getResources().getDisplayMetrics().density;
            track.setColor(0x38FFFFFF);
            fill.setColor(0xC0FFFFFF);
            setFocusable(true);
        }

        void setProgress(float f) {
            if (down) return;
            progress = Math.max(0f, Math.min(1f, f));
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            // у спокої — тонка й трохи вужча; під пальцем товщає й розходиться до країв, лишаючись круглою
            float h = (6 + 4 * thick) * d, w = getWidth(), y = (getHeight() - h) / 2f;
            float in = GROW * d * (1f - thick);
            float l = in, r = w - in;
            track.setAlpha(Math.round(0x38 + 0x18 * thick));
            fill.setAlpha(Math.round(0xC0 + 0x3F * thick));
            c.drawRoundRect(l, y, r, y + h, h / 2f, h / 2f, track);
            float x = l + (r - l) * progress;
            if (x > l) {
                c.save();
                c.clipRect(l, y, x, y + h);
                c.drawRoundRect(l, y, r, y + h, h / 2f, h / 2f, fill);
                c.restore();
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    down = true;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    setThick(1f);
                    if (listener != null) listener.start();
                    // fallthrough
                case MotionEvent.ACTION_MOVE:
                    progress = Math.max(0f, Math.min(1f, (e.getX() - GROW * d) / Math.max(1f, getWidth() - 2 * GROW * d)));
                    if (e.getActionMasked() == MotionEvent.ACTION_DOWN) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    invalidate();
                    if (listener != null) listener.move(progress);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    down = false;
                    setThick(0f);
                    if (listener != null) listener.end(progress);
                    return true;
            }
            return false;
        }

        private void setThick(float to) {
            if (thickAnim != null) thickAnim.cancel();
            thickAnim = ValueAnimator.ofFloat(thick, to);
            thickAnim.setDuration(250);
            thickAnim.setInterpolator(IOS);
            thickAnim.addUpdateListener(an -> { thick = (float) an.getAnimatedValue(); invalidate(); });
            thickAnim.start();
        }
    }

    /** Три стовпчики еквалайзера біля треку, що грає; на паузі завмирають. */
    static final class EqView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private ValueAnimator va;
        private float t;

        EqView(Context c) {
            super(c);
            p.setColor(Color.WHITE);
        }

        void setPlaying(boolean on) {
            if (on && va == null && ValueAnimator.areAnimatorsEnabled()) {
                va = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2));
                va.setDuration(1100);
                va.setRepeatCount(ValueAnimator.INFINITE);
                va.setInterpolator(new LinearInterpolator());
                va.addUpdateListener(an -> { t = (float) an.getAnimatedValue(); invalidate(); });
                va.start();
            } else if (!on && va != null) { va.cancel(); va = null; }
        }

        @Override protected void onDetachedFromWindow() { setPlaying(false); super.onDetachedFromWindow(); }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), bw = w / 5f;
            for (int i = 0; i < 3; i++) {
                float f = 0.3f + 0.7f * (0.5f + 0.5f * (float) Math.sin(t * (1 + i * 0.37f) + i * 2.1f));
                float x = i * bw * 2;
                c.drawRoundRect(x, h * (1 - f), x + bw, h, bw / 2f, bw / 2f, p);
            }
        }
    }
}
