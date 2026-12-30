package com.linkup.linkupmobile.ui.chat;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Path;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.SpannableStringBuilder;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.TypefaceSpan;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.core.graphics.ColorUtils;

import com.bumptech.glide.Glide;
import com.linkup.linkupmobile.utils.LetterAvatar;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.MediaInfo;
import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.data.repository.VoiceText;
import com.linkup.linkupmobile.ui.custom.WaveformView;
import com.linkup.linkupmobile.utils.AvatarCrop;
import com.linkup.linkupmobile.utils.Img;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Motion;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/**
 * Малює медіа всередині бульбашки: голосове, аудіо, файл, контакт, дзвінок.
 * Розмітка підставляється в mediaSlot і перевикористовується, якщо тип не змінився.
 */
public final class MediaBinder {

    private static final int WHITE = 0xFFFFFFFF;
    private static final int WHITE_SOFT = 0xD9FFFFFF;
    // Кольори залежать від теми й акценту — оновлюються на кожному bind
    private static int TEXT = 0xFF2D3436;
    private static int HINT = 0xFF8A959B;
    private static int ACCENT = 0xFF7A5CFF;
    private static final int DANGER = 0xFFFF5F57;

    private MediaBinder() { }

    /** Стан слота: яка розмітка зараз усередині + UI для плеєра. */
    private static final class Slot {
        int layout;
        View root;
        VoiceUi voice;
        Runnable tick; // живий відлік капсули
    }

    public static int localSticker(String name) {
        // Вбудовані стікери десктопа (у мобільному поки є кіт)
        if (name != null && name.contains("cat")) return R.drawable.lu_sticker_cat;
        return R.drawable.lu_sticker_cat;
    }

    /** Капсула часу: запечатаний конверт із датою або вже відкритий лист. */
    private static void bindCapsule(FrameLayout slot, Message m, MediaInfo mi, boolean mine, ChatActivity act) {
        unbind(slot);
        slot.removeAllViews();
        Slot s = new Slot();
        s.layout = -7;
        Context cx = slot.getContext();
        float d = cx.getResources().getDisplayMetrics().density;
        int text = mine ? Color.WHITE : TEXT;
        int sub = mine ? 0xD9FFFFFF : HINT;
        int acc = mine ? Color.WHITE : ACCENT;
        ZonedDateTime when = Instant.ofEpochMilli(mi.capsuleAt).atZone(ZoneId.systemDefault());
        String date = when.format(DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm", L.locale()));
        LinearLayout root = new LinearLayout(cx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(Math.round(2 * d), Math.round(2 * d), Math.round(2 * d), Math.round(2 * d));
        if (!mi.capsuleOpen) {
            LinearLayout row = new LinearLayout(cx);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView env = new TextView(cx);
            env.setText("💌");
            env.setTextColor(0xFF000000);
            env.setTextSize(24);
            env.setGravity(Gravity.CENTER);
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(16 * d);
            g.setColor(mine ? 0x33FFFFFF : ColorUtils.setAlphaComponent(ACCENT, 0x22));
            env.setBackground(g);
            row.addView(env, new LinearLayout.LayoutParams(Math.round(48 * d), Math.round(48 * d)));
            LinearLayout col = new LinearLayout(cx);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(Math.round(12 * d), 0, Math.round(4 * d), 0);
            TextView t1 = new TextView(cx);
            t1.setText(L.t("Капсула часу"));
            t1.setTextSize(15.5f);
            t1.setTypeface(LuFont.bold());
            t1.setTextColor(text);
            col.addView(t1);
            TextView t2 = new TextView(cx);
            t2.setText(L.t("Відкриється") + " " + date);
            t2.setTextSize(12.5f);
            t2.setTextColor(sub);
            col.addView(t2);
            TextView t3 = new TextView(cx);
            t3.setText("🔒 " + left(mi.capsuleAt - System.currentTimeMillis()));
            t3.setTextSize(12.5f);
            t3.setTypeface(LuFont.bold());
            t3.setTextColor(acc);
            col.addView(t3);
            row.addView(col, new LinearLayout.LayoutParams(-2, -2));
            root.addView(row);
            root.setOnClickListener(v -> {
                env.animate().rotation(-12f).setDuration(90).withEndAction(() -> env.animate().rotation(12f).setDuration(90)
                        .withEndAction(() -> env.animate().rotation(0f).setDuration(120).start()).start()).start();
                Toast.makeText(cx, L.t("Ще запечатана — відкриється") + " " + date, Toast.LENGTH_SHORT).show();
            });
            if (m.getId() != null) CAPSULE_LOCKED_SEEN.add(m.getId());
            // скоро відкриється — оновимо чат саме в цю мить (і ще раз трохи згодом, якщо годинник сервера відстає)
            long remain = mi.capsuleAt - System.currentTimeMillis();
            if (act != null && remain > 0 && remain < 6 * 3600_000L) {
                slot.postDelayed(act::refreshMessages, remain + 1500);
                slot.postDelayed(act::refreshMessages, remain + 5000);
            }
            // остання година — живий відлік щосекунди; в останні 10 секунд конверт нетерпляче тремтить
            if (remain > 0 && remain < 3600_000L) {
                s.tick = new Runnable() {
                    @Override public void run() {
                        long ms = mi.capsuleAt - System.currentTimeMillis();
                        if (ms > 0) {
                            long sec = (ms + 999) / 1000;
                            t3.setText("🔒 " + String.format(Locale.US, "%d:%02d", sec / 60, sec % 60));
                            if (sec <= 10) shake(env, 5f + (10 - sec));
                            slot.postDelayed(this, Math.max(50, ms - (sec - 1) * 1000));
                        } else if (ms > -30_000) {
                            t3.setText("✨ " + L.t("відкривається…"));
                            shake(env, 14f);
                            slot.postDelayed(this, 900);
                        }
                    }
                };
                slot.post(s.tick);
            }
        } else {
            TextView label = new TextView(cx);
            label.setText("💌 " + L.t("Капсула часу · відкрито") + " " + when.format(
                    DateTimeFormatter.ofPattern("d MMMM yyyy", L.locale())));
            label.setTextSize(12f);
            label.setTypeface(LuFont.bold());
            label.setTextColor(acc);
            root.addView(label);
            TextView body = new TextView(cx);
            body.setText(mi.capsuleText != null ? mi.capsuleText : "");
            body.setTextSize(15.5f);
            body.setTextColor(text);
            body.setTextIsSelectable(false);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
            bl.topMargin = Math.round(4 * d);
            root.addView(body, bl);
            if (m.getId() != null && CAPSULE_LOCKED_SEEN.remove(m.getId())) {
                FrameLayout box = new FrameLayout(cx);
                box.setClipChildren(false);
                box.addView(root, new FrameLayout.LayoutParams(-2, -2));
                TextView env = new TextView(cx);
                env.setText("💌");
                env.setTextColor(0xFF000000);
                env.setTextSize(34);
                env.setGravity(Gravity.CENTER);
                box.addView(env, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
                s.root = box;
                slot.addView(box);
                slot.setTag(s);
                playReveal(box, env, label, body, d);
                return;
            }
        }
        s.root = root;
        slot.addView(root);
        slot.setTag(s);
    }

    /** Капсули, які людина бачила запечатаними в цьому запуску: коли такі відкриються — програємо розкриття. */
    private static final Set<String> CAPSULE_LOCKED_SEEN = new HashSet<>();

    private static void shake(View v, float deg) {
        v.animate().cancel();
        v.animate().rotation(-deg).scaleX(1.06f).scaleY(1.06f).setDuration(80).withEndAction(() ->
                v.animate().rotation(deg).setDuration(110).withEndAction(() ->
                        v.animate().rotation(0f).scaleX(1f).scaleY(1f).setDuration(140).start()).start()).start();
    }

    /**
     * Розкриття капсули: конверт з'являється, хитається, «вибухає» іскрами, а текст проступає з розмиття.
     * ~1.5 с; на Android 12+ текст розмитий і різкішає, на старіших — просто проявляється.
     */
    private static void playReveal(View box, TextView env, View label, TextView body, float d) {
        label.setAlpha(0f);
        body.setAlpha(0f);
        env.setAlpha(0f);
        env.setScaleX(0.4f);
        env.setScaleY(0.4f);
        haptic(box);
        env.animate().alpha(1f).scaleX(1.15f).scaleY(1.15f).setDuration(280).setInterpolator(Motion.POP)
                .withEndAction(() -> env.animate().rotation(-14f).setDuration(90).withEndAction(() ->
                        env.animate().rotation(14f).setDuration(110).withEndAction(() ->
                                env.animate().rotation(0f).setDuration(110).withEndAction(() -> {
                                    haptic(box);
                                    burst(env, d);
                                    env.animate().scaleX(2.4f).scaleY(2.4f).alpha(0f).translationY(-14 * d)
                                            .setDuration(340).setInterpolator(Motion.DECEL).start();
                                    label.setTranslationY(6 * d);
                                    label.animate().alpha(1f).translationY(0f).setStartDelay(60).setDuration(260)
                                            .setInterpolator(Motion.DECEL).start();
                                    revealText(body, d);
                                }).start()).start()).start()).start();
    }

    private static void revealText(TextView body, float d) {
        body.setScaleX(0.96f);
        body.setScaleY(0.96f);
        body.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(80).setDuration(700)
                .setInterpolator(Motion.DECEL).start();
        if (Build.VERSION.SDK_INT >= 31) {
            ValueAnimator va = ValueAnimator.ofFloat(18f * d, 0f);
            va.setStartDelay(80);
            va.setDuration(800);
            va.setInterpolator(Motion.DECEL);
            va.addUpdateListener(a -> {
                float r = (float) a.getAnimatedValue();
                body.setRenderEffect(r < 0.5f ? null : RenderEffect.createBlurEffect(r, r, Shader.TileMode.DECAL));
            });
            va.start();
        }
    }

    /** Іскри з конверта — поверх усього вікна, щоб не обрізалися краями бульбашки. */
    private static void burst(View from, float d) {
        View rv = from.getRootView();
        if (!(rv instanceof ViewGroup) || !from.isAttachedToWindow()) return;
        ViewGroup decor = (ViewGroup) rv;
        int[] loc = new int[2];
        from.getLocationInWindow(loc);
        float cx = loc[0] + from.getWidth() / 2f, cy = loc[1] + from.getHeight() / 2f;
        String[] e = {"✨", "💖", "⭐", "💌", "✨", "💫", "🎉", "✨", "💖", "⭐", "✨", "💫"};
        Random r = new Random();
        for (int i = 0; i < e.length; i++) {
            TextView p = new TextView(from.getContext());
            p.setText(e[i]);
            p.setTextSize(13 + r.nextInt(10));
            p.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
            int w = p.getMeasuredWidth(), h = p.getMeasuredHeight();
            p.layout(0, 0, w, h);
            p.setTranslationX(cx - w / 2f);
            p.setTranslationY(cy - h / 2f);
            p.setScaleX(0.3f);
            p.setScaleY(0.3f);
            decor.getOverlay().add(p);
            double ang = Math.PI * 2 * i / e.length + r.nextFloat() * 0.5;
            float dist = (70 + r.nextInt(80)) * d;
            p.animate().translationXBy((float) (Math.cos(ang) * dist)).translationYBy((float) (Math.sin(ang) * dist) - 40 * d)
                    .scaleX(1f).scaleY(1f).rotation(r.nextInt(140) - 70).alpha(0f)
                    .setDuration(750 + r.nextInt(350)).setInterpolator(Motion.DECEL)
                    .withEndAction(() -> decor.getOverlay().remove(p)).start();
        }
    }

    private static void haptic(View v) {
        try {
            v.performHapticFeedback(Build.VERSION.SDK_INT >= 30
                    ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.VIRTUAL_KEY);
        } catch (Throwable ignored) { }
    }

    private static String left(long ms) {
        if (ms <= 60_000) return L.t("відкривається…");
        long min = ms / 60_000, h = min / 60, days = h / 24;
        if (days >= 2) return L.t("ще днів:") + " " + days;
        if (h >= 1) return L.t("ще годин:") + " " + h;
        return L.t("ще хвилин:") + " " + Math.max(1, min);
    }

    public static void unbind(FrameLayout slot) {
        Object t = slot.getTag();
        if (t instanceof Slot && ((Slot) t).tick != null) { slot.removeCallbacks(((Slot) t).tick); ((Slot) t).tick = null; }
        if (t instanceof Slot && ((Slot) t).voice != null) {
            VoicePlayer.get().bind(null, ((Slot) t).voice); // від'єднуємо UI від плеєра
        }
    }

    public static void bind(FrameLayout slot, Message m, MediaInfo mi, boolean mine, ChatActivity act) {
        Context cx = slot.getContext();
        TEXT = cx.getColor(R.color.lu_text_primary);
        HINT = cx.getColor(R.color.lu_text_hint);
        ACCENT = LuTheme.accent(cx);
        if (mi.type == MediaInfo.Type.CAPSULE) { bindCapsule(slot, m, mi, mine, act); return; }
        if (mi.type == MediaInfo.Type.POLL) { PollView.bind(slot, m, mi.poll, mine, act); return; }
        int layout;
        switch (mi.type) {
            case VOICE:
            case AUDIO: layout = R.layout.media_voice; break;
            case FILE: layout = R.layout.media_file; break;
            case CONTACT: layout = R.layout.media_contact; break;
            default: layout = R.layout.media_call; break;
        }
        Slot s = slot.getTag() instanceof Slot ? (Slot) slot.getTag() : null;
        if (s == null || s.layout != layout) {
            unbind(slot);
            slot.removeAllViews();
            s = new Slot();
            s.layout = layout;
            s.root = LayoutInflater.from(slot.getContext()).inflate(layout, slot, false);
            slot.addView(s.root);
            slot.setTag(s);
        }
        switch (mi.type) {
            case VOICE:
            case AUDIO: bindVoice(s, m, mi, mine, act); break;
            case FILE: bindFile(s.root, mi, mine, act); break;
            case CONTACT: bindContact(s.root, mi, mine, act); break;
            default: bindCall(s.root, mi, mine);
        }
    }

    // Голосове / аудіо

    private static final class VoiceUi implements VoicePlayer.Ui {
        View play;
        ImageView icon;
        ProgressBar loading;
        WaveformView wave;
        TextView duration;
        long totalMs;

        @Override
        public void onState(boolean playing, boolean isLoading, float progress, int positionMs, int durationMs) {
            icon.setImageResource(playing ? R.drawable.lu_ic_pause : R.drawable.lu_ic_play);
            icon.setVisibility(isLoading ? View.INVISIBLE : View.VISIBLE);
            loading.setVisibility(isLoading ? View.VISIBLE : View.GONE);
            wave.setProgress(progress);
            if (positionMs > 0 || playing) {
                duration.setText(MediaInfo.formatDuration(positionMs));
            } else {
                long t = durationMs > 0 ? durationMs : totalMs;
                duration.setText(t > 0 ? MediaInfo.formatDuration(t) : "0:00");
            }
        }
    }

    /** Трек для плеєра: голосове — "Ім'я · Голосове повідомлення", аудіо — назва файлу. null — це не звук. */
    public static VoicePlayer.Track track(Message m, MediaInfo mi, boolean mine, String chatId) {
        if (m == null || mi == null || (mi.type != MediaInfo.Type.VOICE && mi.type != MediaInfo.Type.AUDIO) || mi.url == null) return null;
        boolean audio = mi.type == MediaInfo.Type.AUDIO;
        String who = mine ? L.t("Ви") : (m.getSenderName() != null && !m.getSenderName().trim().isEmpty() ? m.getSenderName() : L.t("Користувач"));
        String id = m.getId() != null ? m.getId() : String.valueOf(mi.url);
        String url = audio ? mi.url : MediaInfo.voicePlayUrl(mi.url);
        String chat = chatId != null ? chatId : m.getChatId();
        return audio
                ? new VoicePlayer.Track(id, url, mi.name != null ? mi.name : L.t("Аудіо"), who, chat, false)
                : new VoicePlayer.Track(id, url, who, L.t("Голосове повідомлення"), chat, true);
    }

    /**
     * Музика: замість кола — квадратна обкладинка з ▶ поверх (як картка треку в iMessage), під назвою — виконавець.
     * Голосові лишаються як були.
     */
    private static void musicLook(VoiceUi ui, boolean audio, MediaInfo mi, TextView title, boolean mine) {
        FrameLayout play = (FrameLayout) ui.play;
        Context cx = play.getContext();
        float d = cx.getResources().getDisplayMetrics().density;
        ImageView art = play.findViewWithTag("art");
        View scrim = play.findViewWithTag("scrim");
        if (audio && art == null) {
            // кути обрізає й сама картинка: у меню повідомлення бульбашка малюється знімком, де обрізка контуром не діє
            art = new ImageView(cx) {
                private final Path clip = new Path();
                @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
                    clip.reset();
                    clip.addRoundRect(0, 0, w, h, 12 * d, 12 * d, Path.Direction.CW);
                }
                @Override protected void onDraw(Canvas c) {
                    int s = c.save();
                    c.clipPath(clip);
                    super.onDraw(c);
                    c.restoreToCount(s);
                }
            };
            art.setTag("art");
            art.setScaleType(ImageView.ScaleType.CENTER_CROP);
            play.addView(art, 0, new FrameLayout.LayoutParams(-1, -1));
            scrim = new View(cx);
            scrim.setTag("scrim");
            GradientDrawable sg = new GradientDrawable();
            sg.setColor(0x40000000);
            sg.setCornerRadius(12 * d);
            scrim.setBackground(sg);
            play.addView(scrim, 1, new FrameLayout.LayoutParams(-1, -1));
            play.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), 12 * d); }
            });
        }
        ViewGroup.LayoutParams lp = play.getLayoutParams();
        int size = Math.round((audio ? 54 : 44) * d);
        if (lp.width != size) { lp.width = lp.height = size; play.setLayoutParams(lp); }
        play.setClipToOutline(audio);
        if (art != null) art.setVisibility(audio ? View.VISIBLE : View.GONE);
        if (scrim != null) scrim.setVisibility(audio ? View.VISIBLE : View.GONE);
        ui.icon.setImageTintList(audio ? ColorStateList.valueOf(WHITE) : null);
        title.setMaxLines(audio ? 2 : 1);
        if (!audio) return;
        play.setBackground(null);
        final ImageView artF = art;
        final String key = mi.url;
        artF.setTag(R.id.voicePlay, key);
        String name = NowPlaying.baseName(mi.name);
        setMusicTitle(title, name, null, mine);
        MusicMeta.load(mi.url, mi.name, info -> {
            if (!key.equals(artF.getTag(R.id.voicePlay))) return; // рядок уже показує інше
            artF.setImageBitmap(info.art);
            setMusicTitle(title, info.title != null ? info.title : name, info.artist, mine);
        });
    }

    private static void setMusicTitle(TextView title, String name, String artist, boolean mine) {
        if (artist == null) { title.setText(name); return; }
        SpannableStringBuilder sb = new SpannableStringBuilder(name).append('\n');
        int st = sb.length();
        sb.append(artist);
        sb.setSpan(new ForegroundColorSpan(mine ? WHITE_SOFT : HINT), st, sb.length(), 0);
        sb.setSpan(new RelativeSizeSpan(0.9f), st, sb.length(), 0);
        if (Build.VERSION.SDK_INT >= 28)
            sb.setSpan(new TypefaceSpan(LuFont.regular()), st, sb.length(), 0);
        title.setText(sb);
    }

    /** «Аа» біля голосового: розпізнати й показати текст під хвилею, ще раз — сховати. */
    private static void bindVoiceText(View r, Message m, MediaInfo mi, boolean voice, boolean mine, ChatActivity act) {
        View btn = r.findViewById(R.id.voiceText);
        TextView out = r.findViewById(R.id.voiceTranscript);
        String id = m.getId();
        boolean can = voice && act != null && act.canTranscribe() && id != null && !id.startsWith("temp_") && !MediaInfo.isLocal(mi.url);
        btn.setVisibility(can ? View.VISIBLE : View.GONE);
        boolean open = can && VoiceText.isOpen(id);
        out.setVisibility(open ? View.VISIBLE : View.GONE);
        if (!can) return;
        boolean loading = VoiceText.isLoading(id);
        int ink = mine ? WHITE : ACCENT;
        ImageView ic = r.findViewById(R.id.voiceTextIcon);
        ProgressBar pb = r.findViewById(R.id.voiceTextLoading);
        ic.setVisibility(loading ? View.INVISIBLE : View.VISIBLE);
        ic.setImageResource(open ? R.drawable.lu_ic_arrow_down : R.drawable.lu_ic_text_size);
        ic.setRotation(open ? 180f : 0f);
        ic.setColorFilter(ink);
        pb.setVisibility(loading ? View.VISIBLE : View.GONE);
        pb.setIndeterminateTintList(ColorStateList.valueOf(ink));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(9 * r.getResources().getDisplayMetrics().density);
        g.setColor((ink & 0x00FFFFFF) | 0x26000000);
        btn.setBackground(g);
        btn.setContentDescription(open ? L.t("Сховати текст") : L.t("Показати текстом"));
        btn.setOnClickListener(v -> act.toggleVoiceText(id));
        if (open) {
            String t = VoiceText.text(id);
            out.setText(t.isEmpty() ? L.t("Слів не почули") : t);
            out.setTextColor(t.isEmpty() ? (mine ? WHITE_SOFT : HINT) : (mine ? WHITE : TEXT));
        }
    }

    private static void bindVoice(Slot s, Message m, MediaInfo mi, boolean mine, ChatActivity act) {
        View r = s.root;
        if (s.voice == null) {
            s.voice = new VoiceUi();
            s.voice.play = r.findViewById(R.id.voicePlay);
            s.voice.icon = r.findViewById(R.id.voicePlayIcon);
            s.voice.loading = r.findViewById(R.id.voiceLoading);
            s.voice.wave = r.findViewById(R.id.voiceWave);
            s.voice.duration = r.findViewById(R.id.voiceDuration);
        }
        VoiceUi ui = s.voice;
        boolean audio = mi.type == MediaInfo.Type.AUDIO;
        TextView title = r.findViewById(R.id.voiceTitle);
        title.setVisibility(audio ? View.VISIBLE : View.GONE);
        if (audio) {
            title.setText(mi.name != null ? mi.name : L.t("Аудіо"));
            title.setTextColor(mine ? WHITE : TEXT);
        }

        ui.play.setBackgroundResource(mine ? R.drawable.lu_media_btn_light : R.drawable.lu_media_btn_accent);
        musicLook(ui, audio, mi, title, mine);
        ui.wave.setColors(mine ? WHITE : ACCENT, mine ? 0x66FFFFFF : (ACCENT & 0x00FFFFFF) | 0x40000000);
        ui.wave.setBars(MediaInfo.waveBars(audio ? null : mi.wave, mi.url, audio ? 34 : 32));
        ui.duration.setTextColor(mine ? WHITE_SOFT : HINT);
        ui.totalMs = mi.durationMs;
        bindVoiceText(r, m, mi, !audio, mine, act);

        final VoicePlayer.Track track = track(m, mi, mine, act != null ? act.currentChatId() : null);
        final String id = track != null ? track.id : String.valueOf(mi.url);
        VoicePlayer vp = VoicePlayer.get();
        vp.bind(id, ui); // відв'язує, якщо цей UI показував інше повідомлення
        if (!vp.isCurrent(id)) ui.onState(false, false, 0f, 0, 0);
        ui.play.setOnClickListener(v -> {
            v.animate().scaleX(0.88f).scaleY(0.88f).setDuration(80)
                    .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL)
                            .setInterpolator(Motion.POP).start()).start();
            if (track != null) VoicePlayer.get().toggle(track, ui);
        });
        ui.wave.setOnSeekListener(f -> {
            if (VoicePlayer.get().isCurrent(id)) VoicePlayer.get().seek(id, f);
            else ui.wave.setProgress(0f);
        });
    }

    // Файл

    private static void bindFile(View r, MediaInfo mi, boolean mine, ChatActivity act) {
        View tile = r.findViewById(R.id.fileIconTile);
        tile.setBackgroundResource(mine ? R.drawable.lu_media_tile_light : R.drawable.lu_media_tile_accent);
        ((TextView) r.findViewById(R.id.fileExt)).setText(MediaInfo.extension(mi.name));
        TextView name = r.findViewById(R.id.fileName);
        name.setText(mi.name != null ? mi.name : L.t("Файл"));
        name.setTextColor(mine ? WHITE : TEXT);
        TextView hint = r.findViewById(R.id.fileHint);
        hint.setTextColor(mine ? WHITE_SOFT : HINT);
        r.setOnClickListener(v -> { if (act != null) act.openFile(mi.url, mi.name); });
        r.setOnLongClickListener(v -> ((View) r.getParent().getParent()).performLongClick());
    }

    // Контакт

    private static void bindContact(View r, MediaInfo mi, boolean mine, ChatActivity act) {
        ImageView av = r.findViewById(R.id.contactAvatar);
        TextView letter = r.findViewById(R.id.contactLetter);
        String name = mi.contactName != null && !mi.contactName.isEmpty() ? mi.contactName : L.t("Користувач");
        letter.setVisibility(View.GONE);
        if (mi.contactAvatar != null && !mi.contactAvatar.isEmpty()) {
            Glide.with(av.getContext()).load(Img.avatar(mi.contactAvatar)).placeholder(LetterAvatar.of(name)).error(LetterAvatar.of(name)).transform(AvatarCrop.get()).into(av);
        } else {
            Glide.with(av.getContext()).clear(av);
            av.setImageDrawable(LetterAvatar.of(name));
        }
        TextView n = r.findViewById(R.id.contactName);
        n.setText(name);
        n.setTextColor(mine ? WHITE : TEXT);
        TextView kind = r.findViewById(R.id.contactKind);
        kind.setText(mi.contactEmail != null && !mi.contactEmail.isEmpty() ? L.t("Контакт · ") + mi.contactEmail : L.t("Контакт"));
        kind.setTextColor(mine ? WHITE_SOFT : HINT);
        r.findViewById(R.id.contactDivider).setBackgroundColor(mine ? 0x33FFFFFF : 0x14000000);
        TextView write = r.findViewById(R.id.contactWrite);
        write.setTextColor(mine ? WHITE : ACCENT);
        write.setOnClickListener(v -> { if (act != null) act.openContact(mi.contactId, name, mi.contactAvatar); });
    }

    // Дзвінок

    private static void bindCall(View r, MediaInfo mi, boolean mine) {
        View bg = r.findViewById(R.id.callIconBg);
        ImageView icon = r.findViewById(R.id.callIcon);
        icon.setImageResource(mi.callVideo ? R.drawable.lu_ic_videocam : R.drawable.lu_ic_phone);
        boolean ok = mi.callOk();
        if (ok) {
            bg.setBackgroundResource(mine ? R.drawable.lu_media_btn_light : R.drawable.lu_media_btn_accent);
            bg.getBackground().mutate();
        } else {
            GradientDrawable red = new GradientDrawable();
            red.setShape(GradientDrawable.OVAL);
            red.setColor(mine ? 0x40FFFFFF : DANGER);
            bg.setBackground(red);
        }
        TextView title = r.findViewById(R.id.callTitle);
        title.setText(mi.callTitle(mine));
        title.setTextColor(mine ? WHITE : (ok ? TEXT : DANGER));
        TextView sub = r.findViewById(R.id.callSub);
        sub.setText(ok && mi.callSeconds > 0 ? MediaInfo.formatDuration(mi.callSeconds * 1000L)
                : (mi.callVideo ? L.t("Відеодзвінок") : L.t("Аудіодзвінок")));
        sub.setTextColor(mine ? WHITE_SOFT : HINT);
    }
}
