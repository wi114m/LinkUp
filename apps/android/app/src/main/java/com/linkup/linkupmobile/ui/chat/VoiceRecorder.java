package com.linkup.linkupmobile.ui.chat;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.ColorUtils;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Голосові як у Telegram: кнопка-мікрофон, коли поле порожнє. Затиснути — запис (таймер, червона крапка,
 * кільце рівня гучності), відпустити — надіслати, змахнути вліво — скасувати, змахнути вгору — зафіксувати
 * запис "без рук" (тоді — кнопки "Скасувати" і "Надіслати").
 */
public final class VoiceRecorder {

    public interface Host {
        /** Готовий запис: файл .m4a, тривалість і хвиля (hex, як на десктопі). */
        void onVoiceReady(File file, long durationMs, String wave);
        /** Потрібен дозвіл на мікрофон. */
        void requestMicPermission();
        boolean hasMicPermission();
    }

    private static final long MIN_MS = 700;
    private static final long MAX_MS = 15 * 60_000;
    private static final PathInterpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final android.view.animation.Interpolator SPRING = com.linkup.linkupmobile.utils.Motion.POP;

    private final ChatActivity a;
    private final ImageView mic;
    private final View capsule;
    private final Host host;
    private final float d;
    private final int accent, danger = 0xFFE5484D;
    private final Handler h = new Handler(Looper.getMainLooper());

    private MediaRecorder rec;
    private File file;
    private long startedAt;
    private boolean recording, locked, lockedThisGesture;
    private final List<Integer> levels = new ArrayList<>();

    private FrameLayout overlay;
    private LinearLayout panel;
    private View dot, halo;
    private TextView timer, hint;
    private LinearLayout lockPill;
    private float downX, downY;

    public VoiceRecorder(ChatActivity a, ImageView mic, View capsule, Host host) {
        this.a = a;
        this.mic = mic;
        this.capsule = capsule;
        this.host = host;
        this.d = a.getResources().getDisplayMetrics().density;
        this.accent = LuTheme.accent(a);
    }

    private int dp(float v) { return Math.round(v * d); }

    public boolean isRecording() { return recording; }

    /** Дотики по кнопці в режимі мікрофона. true — оброблено. */
    @SuppressLint("ClickableViewAccessibility")
    public boolean onTouch(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (recording) { lockedThisGesture = false; return true; } // тап по "надіслати" у зафіксованому записі
                if (!host.hasMicPermission()) { host.requestMicPermission(); return true; }
                downX = e.getRawX();
                downY = e.getRawY();
                start();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!recording || locked) return true;
                float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                // змах вліво — до скасування; вгору — до фіксації
                float cancelP = Math.min(1f, Math.max(0f, -dx / dp(130)));
                float lockP = Math.min(1f, Math.max(0f, -dy / dp(90)));
                if (panel != null) {
                    hint.setTranslationX(Math.min(0f, dx * 0.6f));
                    hint.setAlpha(1f - cancelP * 0.8f);
                }
                if (lockPill != null) lockPill.setTranslationY(-dp(14) * lockP);
                mic.setTranslationX(Math.min(0f, dx * 0.35f));
                mic.setTranslationY(Math.min(0f, dy * 0.35f));
                if (cancelP >= 1f) cancel(true);
                else if (lockP >= 1f) lock();
                return true;
            case MotionEvent.ACTION_UP:
                if (!recording) return true;
                if (!locked) stopAndSend();
                else if (lockedThisGesture) lockedThisGesture = false; // палець відпустили після фіксації — пишемо далі
                else stopAndSend();
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (recording && !locked) cancel(false);
                return true;
        }
        return true;
    }

    // ═════════════ Запис ═════════════

    @SuppressWarnings("deprecation")
    private void start() {
        try {
            file = new File(a.getCacheDir(), "voice_" + System.currentTimeMillis() + ".m4a");
            rec = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(a) : new MediaRecorder();
            rec.setAudioSource(MediaRecorder.AudioSource.MIC);
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            rec.setAudioSamplingRate(44100);
            rec.setAudioEncodingBitRate(64000);
            rec.setAudioChannels(1);
            rec.setOutputFile(file.getAbsolutePath());
            rec.prepare();
            rec.start();
        } catch (Exception ex) {
            release();
            Toast.makeText(a, L.t("Не вдалося увімкнути мікрофон"), Toast.LENGTH_SHORT).show();
            return;
        }
        VoicePlayer.get().pause();
        recording = true;
        locked = false;
        levels.clear();
        startedAt = SystemClock.elapsedRealtime();
        com.linkup.linkupmobile.utils.UiSounds.feedback(mic, HapticFeedbackConstants.LONG_PRESS);
        mic.animate().scaleX(1.45f).scaleY(1.45f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(SPRING).start();
        showPanel();
        h.post(tick);
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!recording) return;
            long ms = SystemClock.elapsedRealtime() - startedAt;
            int amp = 0;
            try { amp = rec != null ? rec.getMaxAmplitude() : 0; } catch (Exception ignored) { }
            levels.add(amp);
            if (timer != null) timer.setText(fmt(ms));
            if (halo != null) {
                float lvl = (float) Math.sqrt(Math.min(1f, amp / 24000f));
                float s = 1f + 0.55f * lvl;
                halo.animate().scaleX(s).scaleY(s).setDuration(90).start();
            }
            if (dot != null) dot.setAlpha(((ms / 500) % 2 == 0) ? 1f : 0.25f);
            if (ms >= MAX_MS) { stopAndSend(); return; }
            h.postDelayed(this, 80);
        }
    };

    private void lock() {
        if (locked) return;
        locked = true;
        lockedThisGesture = true;
        com.linkup.linkupmobile.utils.UiSounds.feedback(mic, HapticFeedbackConstants.KEYBOARD_TAP);
        mic.animate().translationX(0f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        // кнопка стає "надіслати", підказка — "Скасувати"
        mic.setImageResource(R.drawable.lu_ic_send);
        hint.setTranslationX(0f);
        hint.setAlpha(1f);
        hint.setText(L.t("Скасувати"));
        hint.setTextColor(danger);
        hint.setOnClickListener(v -> cancel(true));
        if (lockPill != null) {
            ((ImageView) lockPill.getChildAt(0)).setColorFilter(accent);
            lockPill.animate().alpha(0f).translationY(-dp(20)).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        }
    }

    private void stopAndSend() {
        long ms = SystemClock.elapsedRealtime() - startedAt;
        boolean ok = stopRecorder();
        finishUi(false);
        if (!ok || ms < MIN_MS) {
            if (file != null) file.delete();
            Toast.makeText(a, L.t("Утримуйте кнопку, щоб записати голосове"), Toast.LENGTH_SHORT).show();
            return;
        }
        com.linkup.linkupmobile.utils.UiSounds.feedback(mic, HapticFeedbackConstants.KEYBOARD_TAP);
        host.onVoiceReady(file, ms, wave());
    }

    /** Скасувати запис (змах вліво, "Скасувати", вихід з чату). */
    public void cancel(boolean animate) {
        if (!recording) return;
        stopRecorder();
        if (file != null) file.delete();
        if (animate) com.linkup.linkupmobile.utils.UiSounds.feedback(mic, HapticFeedbackConstants.LONG_PRESS);
        finishUi(true);
    }

    private boolean stopRecorder() {
        recording = false;
        h.removeCallbacks(tick);
        boolean ok = true;
        try { if (rec != null) rec.stop(); } catch (Exception ex) { ok = false; }
        release();
        return ok;
    }

    private void release() {
        try { if (rec != null) rec.release(); } catch (Exception ignored) { }
        rec = null;
    }

    /** Хвиля: 50 стовпчиків, кожен — шістнадцяткова цифра 0..f (формат десктопа). */
    private String wave() {
        int bars = 50, n = levels.size();
        StringBuilder sb = new StringBuilder(bars);
        if (n == 0) return "";
        for (int i = 0; i < bars; i++) {
            int from = (int) ((long) i * n / bars), to = Math.max(from + 1, (int) ((long) (i + 1) * n / bars));
            int mx = 0;
            for (int j = from; j < Math.min(to, n); j++) mx = Math.max(mx, levels.get(j));
            int v = Math.round(15f * (float) Math.sqrt(Math.min(1f, mx / 22000f)));
            sb.append(Character.forDigit(Math.max(1, Math.min(15, v)), 16));
        }
        return sb.toString();
    }

    private static String fmt(long ms) {
        long s = ms / 1000, cs = (ms % 1000) / 100;
        return String.format(Locale.ROOT, "%d:%02d,%d", s / 60, s % 60, cs);
    }

    // ═════════════ Панель запису ═════════════

    private void showPanel() {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        overlay = new FrameLayout(a);
        int[] c = new int[2];
        capsule.getLocationInWindow(c);

        panel = new LinearLayout(a);
        panel.setGravity(Gravity.CENTER_VERTICAL);
        panel.setPadding(dp(18), 0, dp(14), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(a.getColor(R.color.lu_card));
        bg.setCornerRadius(capsule.getHeight() / 2f);
        bg.setStroke(Math.max(1, dp(1)), a.getColor(R.color.lu_card_edge));
        panel.setBackground(bg);
        panel.setElevation(dp(4));

        dot = new View(a);
        GradientDrawable dg = new GradientDrawable();
        dg.setShape(GradientDrawable.OVAL);
        dg.setColor(danger);
        dot.setBackground(dg);
        panel.addView(dot, new LinearLayout.LayoutParams(dp(10), dp(10)));

        timer = new TextView(a);
        timer.setTextSize(16);
        timer.setTypeface(LuFont.semibold());
        timer.setTextColor(a.getColor(R.color.lu_text_primary));
        timer.setText("0:00,0");
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.setMarginStart(dp(10));
        panel.addView(timer, tl);

        hint = new TextView(a);
        hint.setText(L.t("‹  Змахніть, щоб скасувати"));
        hint.setTextSize(14);
        hint.setTypeface(LuFont.semibold());
        hint.setTextColor(a.getColor(R.color.lu_text_secondary));
        hint.setGravity(Gravity.CENTER);
        hint.setSingleLine(true);
        panel.addView(hint, new LinearLayout.LayoutParams(0, -2, 1f));

        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(capsule.getWidth(), capsule.getHeight());
        pl.leftMargin = c[0];
        pl.topMargin = c[1];
        overlay.addView(panel, pl);

        // кільце рівня гучності під мікрофоном
        int[] m = new int[2];
        mic.getLocationInWindow(m);
        int ms = mic.getWidth();
        halo = new View(a);
        GradientDrawable hg = new GradientDrawable();
        hg.setShape(GradientDrawable.OVAL);
        hg.setColor(ColorUtils.setAlphaComponent(accent, 0x33));
        halo.setBackground(hg);
        int hs = Math.round(ms * 1.9f);
        FrameLayout.LayoutParams hl = new FrameLayout.LayoutParams(hs, hs);
        hl.leftMargin = m[0] + ms / 2 - hs / 2;
        hl.topMargin = m[1] + ms / 2 - hs / 2;
        overlay.addView(halo, hl);

        // пігулка "замок" над мікрофоном
        lockPill = new LinearLayout(a);
        lockPill.setOrientation(LinearLayout.VERTICAL);
        lockPill.setGravity(Gravity.CENTER_HORIZONTAL);
        lockPill.setPadding(0, dp(10), 0, dp(10));
        GradientDrawable lg = new GradientDrawable();
        lg.setColor(a.getColor(R.color.lu_card));
        lg.setCornerRadius(dp(20));
        lg.setStroke(Math.max(1, dp(1)), a.getColor(R.color.lu_card_edge));
        lockPill.setBackground(lg);
        lockPill.setElevation(dp(6));
        ImageView li = new ImageView(a);
        li.setImageResource(R.drawable.lu_ic_lock);
        li.setColorFilter(a.getColor(R.color.lu_text_secondary));
        lockPill.addView(li, new LinearLayout.LayoutParams(dp(20), dp(20)));
        ImageView ar = new ImageView(a);
        ar.setImageResource(R.drawable.lu_ic_chevron);
        ar.setRotation(-90);
        ar.setColorFilter(a.getColor(R.color.lu_text_hint));
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(dp(16), dp(16));
        al.topMargin = dp(4);
        lockPill.addView(ar, al);
        FrameLayout.LayoutParams kl = new FrameLayout.LayoutParams(dp(40), -2);
        kl.leftMargin = m[0] + ms / 2 - dp(20);
        kl.topMargin = m[1] - dp(110);
        overlay.addView(lockPill, kl);

        decor.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        // мікрофон — поверх кільця
        mic.setElevation(dp(12));
        mic.setTranslationZ(dp(12));
        overlay.setTranslationZ(dp(10));

        panel.setAlpha(0f);
        panel.setTranslationX(dp(40));
        panel.animate().alpha(1f).translationX(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(EASE).start();
        halo.setScaleX(0.6f);
        halo.setScaleY(0.6f);
        lockPill.setAlpha(0f);
        lockPill.setTranslationY(dp(24));
        lockPill.animate().alpha(1f).translationY(0f).setStartDelay(120).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(SPRING).start();
    }

    private void finishUi(boolean canceled) {
        mic.animate().cancel();
        mic.animate().scaleX(1f).scaleY(1f).translationX(0f).translationY(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(EASE).start();
        mic.setTranslationZ(0f);
        mic.setImageResource(R.drawable.lu_ic_mic);
        FrameLayout o = overlay;
        overlay = null;
        if (o == null) return;
        if (canceled && panel != null) {
            // запис "летить у кошик": панель зсувається вліво й гасне
            panel.animate().translationX(-dp(60)).alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        } else if (panel != null) {
            panel.animate().alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).start();
        }
        if (halo != null) halo.animate().alpha(0f).scaleX(0.5f).scaleY(0.5f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).start();
        if (lockPill != null) lockPill.animate().alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).start();
        o.postDelayed(() -> {
            ViewGroup p = (ViewGroup) o.getParent();
            if (p != null) p.removeView(o);
        }, 230);
        panel = null;
        halo = null;
        lockPill = null;
        dot = null;
        timer = null;
    }

    @SuppressWarnings("unused")
    private static int dpS(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
    @SuppressWarnings("unused")
    private static final int TRANSPARENT = Color.TRANSPARENT;
}
