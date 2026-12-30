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
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.core.graphics.ColorUtils;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.DesignConcept;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.UiSounds;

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
        /** Готовий запис: файл .m4a, тривалість і хвиля (hex, як на десктопі); from — панель запису, з неї виростає бульбашка. */
        void onVoiceReady(File file, long durationMs, String wave, SendMorph.Start from);
        /** Потрібен дозвіл на мікрофон. */
        void requestMicPermission();
        boolean hasMicPermission();
    }

    private static final long MIN_MS = 700;
    private static final long MAX_MS = 15 * 60_000;
    private static final PathInterpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final Interpolator SPRING = Motion.POP;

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
    private View dot, halo, veil;
    /** Кругла кнопка під пальцем (справжня на час запису прихована). */
    private ImageView knob;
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
                for (View v : new View[]{knob, halo}) {
                    if (v == null) continue;
                    v.setTranslationX(Math.min(0f, dx * 0.35f));
                    v.setTranslationY(Math.min(0f, dy * 0.35f));
                }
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

    // Запис

    @SuppressWarnings("deprecation")
    private void start() {
        try {
            file = new File(a.getCacheDir(), "voice_" + System.currentTimeMillis() + ".m4a");
            rec = Build.VERSION.SDK_INT >= 31 ? new MediaRecorder(a) : new MediaRecorder();
            rec.setAudioSource(MediaRecorder.AudioSource.MIC);
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            // голос, не музика: 16 кГц / 24 кбіт/с — утричі менше за 44,1 кГц / 64 кбіт/с, мова звучить так само
            // (і розпізнавання тексту Whisper працює саме з 16 кГц)
            rec.setAudioSamplingRate(16000);
            rec.setAudioEncodingBitRate(24000);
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
        UiSounds.feedback(mic, HapticFeedbackConstants.LONG_PRESS);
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
                float s = 0.8f + 0.2f * lvl; // кільце росте в межах екрана й не лізе на поле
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
        UiSounds.feedback(mic, HapticFeedbackConstants.KEYBOARD_TAP);
        for (View v : new View[]{knob, halo}) if (v != null) v.animate().translationX(0f).translationY(0f)
                .setDuration(Motion.NORMAL).setInterpolator(SPRING).start();
        // кнопка стає "надіслати", підказка — "Скасувати"
        if (knob != null) knob.setImageResource(R.drawable.lu_ic_send);
        hint.setTranslationX(0f);
        hint.setAlpha(1f);
        hint.setText(L.t("Скасувати"));
        hint.setTextColor(danger);
        hint.setOnClickListener(v -> cancel(true));
        if (lockPill != null) {
            ((ImageView) lockPill.getChildAt(0)).setColorFilter(accent);
            lockPill.animate().alpha(0f).translationY(-dp(20)).setDuration(Motion.NORMAL).start();
        }
        if (veil != null) veil.animate().alpha(0f).setDuration(Motion.NORMAL).start();
    }

    private void stopAndSend() {
        long ms = SystemClock.elapsedRealtime() - startedAt;
        boolean ok = stopRecorder(), send = ok && ms >= MIN_MS;
        if (send && panel != null) panel.setBackground(null); // у політ — лише написи, форму малює сам політ
        SendMorph.Start from = send && panel != null && panel.getWidth() > 0
                ? SendMorph.Start.of(panel, 0, fill(), SendMorph.shot(panel)) : null;
        // панель зникає в тому ж кадрі, де з'являється шар польоту, — він малює її ж
        if (from != null) panel.setVisibility(View.INVISIBLE);
        finishUi(false);
        if (!send) {
            if (file != null) file.delete();
            Toast.makeText(a, L.t("Утримуйте кнопку, щоб записати голосове"), Toast.LENGTH_SHORT).show();
            return;
        }
        UiSounds.feedback(mic, HapticFeedbackConstants.KEYBOARD_TAP);
        host.onVoiceReady(file, ms, wave(), from);
    }

    /** Скасувати запис (змах вліво, "Скасувати", вихід з чату). */
    public void cancel(boolean animate) {
        if (!recording) return;
        stopRecorder();
        if (file != null) file.delete();
        if (animate) UiSounds.feedback(mic, HapticFeedbackConstants.LONG_PRESS);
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

    // Панель запису

    private int fill() { return DesignConcept.pal(a).card; }

    private void showPanel() {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        overlay = new FrameLayout(a);
        int[] c = new int[2];
        capsule.getLocationInWindow(c);

        panel = new LinearLayout(a);
        panel.setGravity(Gravity.CENTER_VERTICAL);
        panel.setPadding(dp(18), 0, dp(14), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill()); // рівно форма поля вводу — воно не визирає з-під кутів
        bg.setCornerRadius(dp(DesignConcept.R_FIELD));
        panel.setBackground(bg);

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
        // низ чату м'яко тоне: замок і кільце не змішуються з бульбашками
        veil = new View(a);
        int page = DesignConcept.pal(a).bg;
        veil.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{page, ColorUtils.setAlphaComponent(page, 0xE6), ColorUtils.setAlphaComponent(page, 0)}));
        FrameLayout.LayoutParams vl = new FrameLayout.LayoutParams(-1, dp(190));
        vl.topMargin = c[1] - dp(190);
        overlay.addView(veil, vl);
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
        // не ширше, ніж від центру кнопки до краю екрана чи до поля вводу
        int cx = m[0] + ms / 2, hs = 2 * Math.min(dp(32), Math.min(a.getWindow().getDecorView().getWidth() - cx, cx - c[0] - capsule.getWidth()) - dp(1));
        int ks = Math.round(hs * 0.8f);
        FrameLayout.LayoutParams hl = new FrameLayout.LayoutParams(hs, hs);
        hl.leftMargin = m[0] + ms / 2 - hs / 2;
        hl.topMargin = m[1] + ms / 2 - hs / 2;
        overlay.addView(halo, hl);
        knob = new ImageView(a);
        GradientDrawable kg = new GradientDrawable();
        kg.setShape(GradientDrawable.OVAL);
        kg.setColor(accent);
        knob.setBackground(kg);
        knob.setImageResource(R.drawable.lu_ic_mic);
        knob.setColorFilter(Color.WHITE);
        int kp = Math.round(ks * 0.25f);
        knob.setPadding(kp, kp, kp, kp);
        FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams(ks, ks);
        nl.leftMargin = cx - ks / 2;
        nl.topMargin = m[1] + ms / 2 - ks / 2;
        overlay.addView(knob, nl);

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
        kl.topMargin = m[1] - dp(92);
        overlay.addView(lockPill, kl);

        decor.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        mic.animate().cancel();
        mic.setAlpha(0f); // замість неї — кругла кнопка; дотики й далі йдуть сюди
        knob.setScaleX(0.4f);
        knob.setScaleY(0.4f);
        knob.animate().scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL).setInterpolator(SPRING).start();
        veil.setAlpha(0f);
        veil.animate().alpha(1f).setDuration(Motion.NORMAL).start();

        // панель лягає на місце поля, а її вміст в'їжджає справа
        panel.setAlpha(0f);
        panel.animate().alpha(1f).setDuration(Motion.FAST).start();
        for (int i = 0; i < panel.getChildCount(); i++) {
            View ch = panel.getChildAt(i);
            ch.setTranslationX(dp(40));
            ch.animate().translationX(0f).setDuration(Motion.NORMAL).setInterpolator(EASE).start();
        }
        halo.setScaleX(0.6f);
        halo.setScaleY(0.6f);
        lockPill.setAlpha(0f);
        lockPill.setTranslationY(dp(24));
        lockPill.animate().alpha(1f).translationY(0f).setStartDelay(120).setDuration(Motion.NORMAL).setInterpolator(SPRING).start();
    }

    private void finishUi(boolean canceled) {
        mic.animate().cancel();
        mic.setImageResource(R.drawable.lu_ic_mic);
        mic.setScaleX(0.6f);
        mic.setScaleY(0.6f);
        mic.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(60).setDuration(Motion.NORMAL).setInterpolator(EASE)
                .withEndAction(() -> mic.animate().setStartDelay(0)).start();
        FrameLayout o = overlay;
        overlay = null;
        if (o == null) return;
        if (canceled && panel != null) {
            // запис "летить у кошик": панель зсувається вліво й гасне
            panel.animate().translationX(-dp(60)).alpha(0f).setDuration(Motion.NORMAL).start();
        } else if (panel != null) {
            panel.animate().alpha(0f).setDuration(Motion.FAST).start();
        }
        if (veil != null) veil.animate().alpha(0f).setDuration(Motion.FAST).start();
        if (knob != null) knob.animate().alpha(0f).scaleX(0.4f).scaleY(0.4f).setDuration(Motion.FAST).start();
        if (halo != null) halo.animate().alpha(0f).scaleX(0.5f).scaleY(0.5f).setDuration(Motion.FAST).start();
        if (lockPill != null) lockPill.animate().alpha(0f).setDuration(Motion.FAST).start();
        o.postDelayed(() -> {
            ViewGroup p = (ViewGroup) o.getParent();
            if (p != null) p.removeView(o);
        }, 230);
        panel = null;
        halo = null;
        veil = null;
        knob = null;
        lockPill = null;
        dot = null;
        timer = null;
    }

    @SuppressWarnings("unused")
    private static int dpS(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
    @SuppressWarnings("unused")
    private static final int TRANSPARENT = Color.TRANSPARENT;
}
